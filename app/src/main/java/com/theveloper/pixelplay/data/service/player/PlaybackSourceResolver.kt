package com.theveloper.pixelplay.data.service.player

import android.net.Uri
import com.theveloper.pixelplay.data.download.DownloadRepository
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.plugin.PluginAudioSourceResolver
import com.theveloper.pixelplay.data.plugin.PluginResolveException
import com.theveloper.pixelplay.data.plugin.PluginSource
import com.theveloper.pixelplay.data.stream.CloudStreamPlaybackInfoStore
import com.theveloper.pixelplay.data.stream.CloudStreamSecurity
import com.theveloper.pixelplay.data.stream.OnlineAudioCacheManager
import com.theveloper.pixelplay.data.stream.ResolvedStream
import com.theveloper.pixelplay.utils.MediaSourceClassifier
import com.theveloper.pixelplay.utils.PlaybackTrace
import com.theveloper.pixelplay.utils.PlaybackTraceContext
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

data class PlaybackSourceRequest(
    val uri: Uri,
    val song: Song? = null,
    val traceContext: PlaybackTraceContext? = null,
    val forceRemote: Boolean = false
)

data class PlaybackSourceResolution(
    val originalUri: Uri,
    val canonicalUri: Uri,
    val resolvedUri: Uri,
    val requestHeaders: Map<String, String> = emptyMap(),
    val cacheKey: String? = null,
    val source: String? = null,
    val quality: String? = null,
    val mimeType: String? = null,
    val cacheHit: Boolean
) {
    val isResolved: Boolean
        get() = cacheHit || !MediaSourceClassifier.requiresPlaybackResolution(resolvedUri.toString())
}

/** Stable playback boundary for custom online media URIs. */
interface PlaybackSourceGateway {
    suspend fun resolve(request: PlaybackSourceRequest): PlaybackSourceResolution
    fun canonicalize(uri: Uri): Uri
    fun invalidate(uri: Uri): Boolean
    suspend fun checkDownloadedUri(uri: Uri): Uri? = null
    fun cacheKeyFor(uri: Uri): String? = null
    fun recordSongHint(song: Song) = Unit
}

/**
 * Recognizes proxy URLs persisted by older app builds and converts them back to
 * their canonical source URI. New playback never creates a loopback URL.
 */
internal fun canonicalLegacyProxySource(
    scheme: String?,
    host: String?,
    pathSegments: List<String>
): String? {
    if (scheme != "http" && scheme != "https") return null
    if (host?.lowercase() !in LEGACY_PROXY_HOSTS) return null
    if (pathSegments.size < 2) return null

    val route = pathSegments[0]
    val id = pathSegments[1]
    return when (route) {
        "netease" -> id.toLongOrNull()?.let { "netease://$it" }
        "qqmusic", "kugou" -> id.takeIf(String::isNotBlank)?.let { "$route://$it" }
        else -> null
    }
}

private val LEGACY_PROXY_HOSTS = setOf("127.0.0.1", "localhost", "0.0.0.0", "::1")

@Singleton
class PlaybackSourceResolver @Inject constructor(
    private val pluginResolver: PluginAudioSourceResolver,
    private val downloadRepository: DownloadRepository,
    private val onlineAudioCacheManager: OnlineAudioCacheManager,
    private val playbackInfoStore: CloudStreamPlaybackInfoStore
) : PlaybackSourceGateway {
    private data class CachedResolvedStream(
        val stream: ResolvedStream,
        val cachedAtMs: Long
    ) {
        fun isExpired(nowMs: Long): Boolean =
            stream.expireAt?.let { normalizeEpochMillis(it) <= nowMs } == true ||
                nowMs - cachedAtMs >= RESOLVED_STREAM_TTL_MS
    }

    private val resolvedStreams = ConcurrentHashMap<String, CachedResolvedStream>()
    private val resolveLocks = ConcurrentHashMap<String, Mutex>()
    private val canonicalToResolvedCacheKey = ConcurrentHashMap<String, String>()
    private val songHints = object : LinkedHashMap<String, Song>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Song>?): Boolean =
            size > MAX_SONG_HINT_ENTRIES
    }

    override fun recordSongHint(song: Song) {
        val raw = song.contentUriString
        if (raw.isBlank()) return
        val canonical = canonicalize(Uri.parse(raw)).toString()
        if (!MediaSourceClassifier.requiresPlaybackResolution(canonical)) return
        synchronized(songHints) {
            songHints[canonical] = song
        }
    }

    override suspend fun checkDownloadedUri(uri: Uri): Uri? = withContext(Dispatchers.IO) {
        val canonicalString = canonicalize(uri).toString()
        downloadRepository.getCompletedAudio(canonicalString)?.publicUri
            ?.takeIf { it.isNotBlank() }
            ?.let(Uri::parse)
    }

    override fun cacheKeyFor(uri: Uri): String? {
        val canonicalString = canonicalize(uri).toString()
        val source = MediaSourceClassifier.pluginSource(canonicalString) ?: return null
        val platformSongId = MediaSourceClassifier.idPart(canonicalString, source)
            ?.takeIf { validatePlatformId(source, it) }
            ?: return null
        return pluginResolver.cacheKey(source, platformSongId)
    }

    override suspend fun resolve(request: PlaybackSourceRequest): PlaybackSourceResolution =
        withContext(Dispatchers.IO) {
            val canonicalUri = canonicalize(request.uri)
            val canonicalString = canonicalUri.toString()
            request.song?.let { song ->
                synchronized(songHints) {
                    songHints[canonicalString] = song
                }
            }
            val effectiveSong = request.song ?: synchronized(songHints) { songHints[canonicalString] }

            val source = MediaSourceClassifier.pluginSource(canonicalString)
                ?: return@withContext unresolved(request, canonicalUri)
            val platformSongId = MediaSourceClassifier.idPart(canonicalString, source)
                ?.takeIf { validatePlatformId(source, it) }
                ?: return@withContext unresolved(request, canonicalUri)

            downloadRepository.getCompletedAudio(canonicalString)?.publicUri
                ?.takeIf { it.isNotBlank() }
                ?.let(Uri::parse)
                ?.let { downloadedUri ->
                    logResolution("download_hit", request, canonicalUri, downloadedUri)
                    return@withContext PlaybackSourceResolution(
                        originalUri = request.uri,
                        canonicalUri = canonicalUri,
                        resolvedUri = downloadedUri,
                        source = source.lxSource,
                        cacheHit = true
                    )
                }

            val stableCacheKey = pluginResolver.cacheKey(source, platformSongId)
            if (!request.forceRemote && onlineAudioCacheManager.isFullyCached(stableCacheKey)) {
                val (cachedMime, cachedQuality) = onlineAudioCacheManager.getCachedMetadata(stableCacheKey)
                logResolution("audio_cache_hit", request, canonicalUri, canonicalUri)
                return@withContext PlaybackSourceResolution(
                    originalUri = request.uri,
                    canonicalUri = canonicalUri,
                    resolvedUri = canonicalUri,
                    cacheKey = stableCacheKey,
                    source = source.lxSource,
                    quality = cachedQuality,
                    mimeType = cachedMime,
                    cacheHit = true
                )
            }

            val stream = resolveRemote(
                canonicalUri = canonicalUri,
                source = source,
                platformSongId = platformSongId,
                stableCacheKey = stableCacheKey,
                song = effectiveSong,
                traceContext = request.traceContext
            )
            canonicalToResolvedCacheKey[canonicalString] = stream.cacheKeySuffix ?: stableCacheKey

            if (!CloudStreamSecurity.isSafeRemoteStreamUrl(
                    url = stream.url,
                    allowHttpWithoutHostAllowlist = true
                )
            ) {
                throw PluginResolveException.InvalidAudioSource("插件返回了不安全的播放地址")
            }

            onlineAudioCacheManager.recordMetadata(
                cacheKey = stableCacheKey,
                mimeType = stream.mimeType,
                quality = stream.quality
            )

            val resolvedUri = Uri.parse(stream.url)
            logResolution("resolved", request, canonicalUri, resolvedUri)
            PlaybackSourceResolution(
                originalUri = request.uri,
                canonicalUri = canonicalUri,
                resolvedUri = resolvedUri,
                requestHeaders = stream.headers,
                cacheKey = stableCacheKey,
                source = stream.source ?: source.lxSource,
                quality = stream.quality,
                mimeType = stream.mimeType,
                cacheHit = false
            )
        }

    override fun canonicalize(uri: Uri): Uri =
        canonicalLegacyProxySource(uri.scheme, uri.host, uri.pathSegments)?.let(Uri::parse) ?: uri

    override fun invalidate(uri: Uri): Boolean {
        val canonical = canonicalize(uri).toString()
        val source = MediaSourceClassifier.pluginSource(canonical) ?: return false
        val id = MediaSourceClassifier.idPart(canonical, source) ?: return false
        val initialKey = pluginResolver.cacheKey(source, id)
        val finalKey = canonicalToResolvedCacheKey.remove(canonical)
        var removed = resolvedStreams.remove(initialKey) != null
        if (finalKey != null) removed = resolvedStreams.remove(finalKey) != null || removed
        pluginResolver.clearFailureCache(source, id)
        return removed
    }

    private suspend fun resolveRemote(
        canonicalUri: Uri,
        source: PluginSource,
        platformSongId: String,
        stableCacheKey: String,
        song: Song?,
        traceContext: PlaybackTraceContext?
    ): ResolvedStream {
        pruneResolvedStreamsIfNeeded()
        val lock = resolveLocks.getOrPut(stableCacheKey) { Mutex() }
        return lock.withLock {
            val now = System.currentTimeMillis()
            resolvedStreams[stableCacheKey]
                ?.takeUnless { it.isExpired(now) }
                ?.stream
                ?.also { playbackInfoStore.update(canonicalUri.toString(), it) }
                ?: pluginResolver.resolve(
                    source = source,
                    platformSongId = platformSongId,
                    songHint = song,
                    traceContext = traceContext
                ).also { stream ->
                    val cached = CachedResolvedStream(stream, now)
                    resolvedStreams[stableCacheKey] = cached
                    stream.cacheKeySuffix?.let { resolvedStreams[it] = cached }
                    playbackInfoStore.update(canonicalUri.toString(), stream)
                }
        }
    }

    private fun pruneResolvedStreamsIfNeeded() {
        if (resolvedStreams.size < MAX_RESOLVED_CACHE_ENTRIES) return
        val now = System.currentTimeMillis()
        resolvedStreams.entries.removeIf { it.value.isExpired(now) }
        if (resolveLocks.size > MAX_RESOLVED_CACHE_ENTRIES * 2) {
            resolveLocks.entries.removeIf { !it.value.isLocked && !resolvedStreams.containsKey(it.key) }
        }
    }

    private fun unresolved(
        request: PlaybackSourceRequest,
        canonicalUri: Uri
    ): PlaybackSourceResolution = PlaybackSourceResolution(
        originalUri = request.uri,
        canonicalUri = canonicalUri,
        resolvedUri = canonicalUri,
        cacheHit = false
    )

    private fun validatePlatformId(source: PluginSource, id: String): Boolean = when (source) {
        PluginSource.NETEASE -> id.toLongOrNull()?.let(CloudStreamSecurity::validateNeteaseSongId) == true
        PluginSource.QQ_MUSIC -> CloudStreamSecurity.validateQqMusicSongMid(id)
        PluginSource.KUGOU -> CloudStreamSecurity.validateKugouHash(id)
    }

    private fun logResolution(
        stage: String,
        request: PlaybackSourceRequest,
        canonicalUri: Uri,
        resolvedUri: Uri
    ) {
        Timber.tag(PlaybackTrace.LOG_TAG).d(
            "stage=%s requestId=%s mediaId=%s source=%s target=%s",
            stage,
            request.traceContext?.requestId,
            request.traceContext?.mediaId,
            canonicalUri.scheme,
            resolvedUri.scheme
        )
    }

    private companion object {
        const val RESOLVED_STREAM_TTL_MS = 10L * 60L * 1000L
        const val MAX_SONG_HINT_ENTRIES = 256
        const val MAX_RESOLVED_CACHE_ENTRIES = 128

        fun normalizeEpochMillis(value: Long): Long =
            if (value in 1..9_999_999_999L) value * 1_000L else value
    }
}
