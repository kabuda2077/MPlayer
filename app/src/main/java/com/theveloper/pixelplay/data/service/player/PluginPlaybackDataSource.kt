@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.theveloper.pixelplay.data.service.player

import android.content.Context
import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.theveloper.pixelplay.data.plugin.PluginResolveException
import com.theveloper.pixelplay.data.plugin.PluginStreamRequestHeaders
import com.theveloper.pixelplay.data.stream.OnlineAudioCacheManager
import com.theveloper.pixelplay.utils.MediaSourceClassifier
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import timber.log.Timber

/**
 * Routes Media3 playback requests cleanly:
 * - Local files & completed public downloads go straight to [DefaultDataSource].
 * - Online plugin URIs (`netease://`, `qqmusic://`, `kugou://`) go through Media3's native
 *   `CacheDataSource` (`SimpleCache`) keyed by a stable, plugin-init-independent key so
 *   cached audio plays offline on cold start without booting QuickJS, supports byte-range
 *   seeking and chunked streams, and ignores cache write errors on disk-full.
 * - On cache misses, the inner [PluginNetworkDataSource] resolves the stream URL on demand
 *   and transparently invalidates + retries once on HTTP 401/403/404/410 expiration.
 */
class PluginPlaybackDataSource internal constructor(
    private val localFactory: DataSource.Factory,
    private val networkFactory: DataSource.Factory,
    private val sourceResolver: PlaybackSourceGateway,
    private val onlineAudioCacheManager: OnlineAudioCacheManager
) : DataSource {
    private val transferListeners = mutableListOf<TransferListener>()
    private var activeDelegate: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        transferListeners += transferListener
        activeDelegate?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        closeActiveDelegate()
        val canonical = sourceResolver.canonicalize(dataSpec.uri)
        val requiresResolution = MediaSourceClassifier.requiresPlaybackResolution(canonical.toString())

        if (!requiresResolution) {
            return openLocal(dataSpec, dataSpec.uri)
        }

        // 1. Prefer completed user downloads directly from MediaStore without touching cache/plugins.
        val downloadedUri = runResolveBlocking { sourceResolver.checkDownloadedUri(canonical) }
        if (downloadedUri != null) {
            return openLocal(dataSpec, downloadedUri)
        }

        // 2. For online tracks, layer Media3 native SimpleCache in front of PluginNetworkDataSource.
        val cacheKey = sourceResolver.cacheKeyFor(canonical)
        val upstream = PluginNetworkDataSource(
            networkFactory = networkFactory,
            sourceResolver = sourceResolver,
            canonicalUri = canonical
        )

        val delegate: DataSource
        val openSpec: DataSpec
        if (cacheKey != null && onlineAudioCacheManager.isCacheEnabled()) {
            delegate = onlineAudioCacheManager.createCacheDataSource(upstream)
            openSpec = dataSpec.buildUpon()
                .setUri(canonical)
                .setKey(cacheKey)
                .build()
        } else {
            delegate = upstream
            openSpec = dataSpec.buildUpon()
                .setUri(canonical)
                .build()
        }

        transferListeners.forEach(delegate::addTransferListener)
        activeDelegate = delegate
        return try {
            delegate.open(openSpec)
        } catch (error: IOException) {
            closeActiveDelegate()
            throw error
        }
    }

    private fun openLocal(originalSpec: DataSpec, targetUri: Uri): Long {
        val delegate = localFactory.createDataSource()
        transferListeners.forEach(delegate::addTransferListener)
        activeDelegate = delegate
        val localSpec = originalSpec.buildUpon().setUri(targetUri).build()
        return try {
            delegate.open(localSpec)
        } catch (error: IOException) {
            closeActiveDelegate()
            throw error
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val delegate = activeDelegate ?: throw IOException("Data source is not open")
        return delegate.read(buffer, offset, length)
    }

    override fun getUri(): Uri? = activeDelegate?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeDelegate?.responseHeaders ?: emptyMap()

    override fun close() {
        closeActiveDelegate()
    }

    private fun closeActiveDelegate() {
        activeDelegate?.closeQuietly()
        activeDelegate = null
    }

    /**
     * Upstream DataSource invoked by Media3's `CacheDataSource` ONLY when a byte range is
     * missing from `SimpleCache`. Resolves the canonical URI to a live CDN URL and handles
     * inline stale-URL refresh on HTTP 401/403/404/410.
     */
    private class PluginNetworkDataSource(
        private val networkFactory: DataSource.Factory,
        private val sourceResolver: PlaybackSourceGateway,
        private val canonicalUri: Uri
    ) : DataSource {
        private val transferListeners = mutableListOf<TransferListener>()
        private var delegate: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            transferListeners += transferListener
            delegate?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            delegate?.closeQuietly()
            delegate = null
            return openResolved(dataSpec, allowRefresh = true)
        }

        private fun openResolved(dataSpec: DataSpec, allowRefresh: Boolean): Long {
            val resolution = runResolveBlocking {
                sourceResolver.resolve(PlaybackSourceRequest(canonicalUri, forceRemote = true))
            }
            if (!resolution.isResolved || MediaSourceClassifier.requiresPlaybackResolution(resolution.resolvedUri.toString())) {
                throw IOException("No playable audio source resolved for $canonicalUri")
            }

            val requestHeaders = linkedMapOf<String, String>().apply {
                putAll(dataSpec.httpRequestHeaders)
                resolution.requestHeaders.forEach { (name, value) ->
                    if (!name.equals("Range", ignoreCase = true)) put(name, value)
                }
                if (keys.none { it.equals("User-Agent", ignoreCase = true) }) {
                    put("User-Agent", PluginStreamRequestHeaders.DEFAULT_USER_AGENT)
                }
            }
            val resolvedSpec = dataSpec.buildUpon()
                .setUri(resolution.resolvedUri)
                .setHttpRequestHeaders(requestHeaders)
                .build()

            val active = networkFactory.createDataSource().also { ds ->
                transferListeners.forEach(ds::addTransferListener)
                delegate = ds
            }

            return try {
                active.open(resolvedSpec)
            } catch (error: IOException) {
                active.closeQuietly()
                delegate = null
                val responseCode = (error as? HttpDataSource.InvalidResponseCodeException)?.responseCode
                if (allowRefresh && responseCode in STALE_SOURCE_CODES) {
                    Timber.w("Direct stream URL became stale (HTTP %s), resolving once more", responseCode)
                    sourceResolver.invalidate(canonicalUri)
                    openResolved(dataSpec, allowRefresh = false)
                } else {
                    throw error
                }
            }
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val active = delegate ?: throw IOException("Network data source is not open")
            return active.read(buffer, offset, length)
        }

        override fun getUri(): Uri? = delegate?.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            delegate?.responseHeaders ?: emptyMap()

        override fun close() {
            delegate?.closeQuietly()
            delegate = null
        }
    }

    class Factory(
        context: Context,
        okHttpClient: OkHttpClient,
        private val sourceResolver: PlaybackSourceGateway,
        private val onlineAudioCacheManager: OnlineAudioCacheManager
    ) : DataSource.Factory {
        private val networkFactory = OkHttpDataSource.Factory(okHttpClient)
        private val localFactory = DefaultDataSource.Factory(context, networkFactory)

        override fun createDataSource(): DataSource = PluginPlaybackDataSource(
            localFactory = localFactory,
            networkFactory = networkFactory,
            sourceResolver = sourceResolver,
            onlineAudioCacheManager = onlineAudioCacheManager
        )
    }

    private companion object {
        val STALE_SOURCE_CODES = setOf(401, 403, 404, 410)

        fun <T> runResolveBlocking(block: suspend () -> T): T = try {
            runBlocking(Dispatchers.IO) { block() }
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            throw IOException("Interrupted while resolving playback source", error)
        } catch (error: IOException) {
            throw error
        } catch (error: PluginResolveException) {
            throw IOException(error.message, error)
        } catch (error: Exception) {
            throw IOException("Unable to resolve online playback source", error)
        }
    }
}

private fun DataSource.closeQuietly() {
    runCatching { close() }
}
