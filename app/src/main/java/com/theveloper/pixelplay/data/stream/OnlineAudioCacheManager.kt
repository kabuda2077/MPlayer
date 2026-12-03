@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.theveloper.pixelplay.data.stream

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.SimpleCache
import com.theveloper.pixelplay.di.AppScope
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import java.util.TreeSet
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber

data class CachedAudioCopy(
    val sizeBytes: Long,
    val mimeType: String?,
    val quality: String?
)

@Singleton
class OnlineAudioCacheManager private constructor(
    private val context: Context,
    private val appScope: CoroutineScope?,
    @Suppress("UNUSED_PARAMETER") internalInit: Boolean
) {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @AppScope appScope: CoroutineScope
    ) : this(context, appScope, true)

    constructor(context: Context) : this(context, null, false)

    @Volatile
    var configuredCacheLimitMb: Int = DEFAULT_CACHE_LIMIT_MB
        set(value) {
            field = value.coerceAtLeast(0)
            evictor.maxBytes = field.toLong() * 1024L * 1024L
        }

    private val managementMutex = Mutex()
    private val evictor = DynamicLruCacheEvictor(DEFAULT_CACHE_LIMIT_MB.toLong() * 1024L * 1024L)

    private val cacheDir: File by lazy {
        File(context.cacheDir, MEDIA3_CACHE_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    private val simpleCache: SimpleCache by lazy {
        cleanupLegacyCacheDirsAsync()
        val databaseProvider = StandaloneDatabaseProvider(context.applicationContext)
        SimpleCache(cacheDir, evictor, databaseProvider)
    }

    fun isCacheEnabled(): Boolean = configuredCacheLimitMb > 0

    fun createCacheDataSource(upstreamDataSource: DataSource): CacheDataSource {
        val cache = simpleCache
        val writeSink = if (isCacheEnabled()) {
            CacheDataSink(cache, CacheDataSink.DEFAULT_FRAGMENT_SIZE)
        } else {
            null
        }
        return CacheDataSource(
            cache,
            upstreamDataSource,
            FileDataSource(),
            writeSink,
            CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR,
            null
        )
    }

    fun recordMetadata(cacheKey: String, mimeType: String?, quality: String?) {
        if (!isCacheEnabled()) return
        runCatching {
            val mutations = ContentMetadataMutations()
            mimeType?.takeIf { it.isNotBlank() }?.let { mutations.set(META_MIME_TYPE, it) }
            quality?.takeIf { it.isNotBlank() }?.let { mutations.set(META_QUALITY, it) }
            simpleCache.applyContentMetadataMutations(cacheKey, mutations)
        }.onFailure {
            Timber.w(it, "Failed to persist Media3 cache metadata for key=%s", cacheKey)
        }
    }

    fun isFullyCached(cacheKey: String): Boolean {
        if (!isCacheEnabled()) return false
        return runCatching {
            val cache = simpleCache
            val contentLength = ContentMetadata.getContentLength(cache.getContentMetadata(cacheKey))
            contentLength > 0L && cache.getCachedBytes(cacheKey, 0L, contentLength) >= contentLength
        }.getOrDefault(false)
    }

    fun getCachedMetadata(cacheKey: String): Pair<String?, String?> {
        if (!isCacheEnabled()) return null to null
        return runCatching {
            val meta = simpleCache.getContentMetadata(cacheKey)
            val mime = meta.get(META_MIME_TYPE, null as String?)?.takeIf { it.isNotBlank() }
            val quality = meta.get(META_QUALITY, null as String?)?.takeIf { it.isNotBlank() }
            mime to quality
        }.getOrDefault(null to null)
    }

    suspend fun copyFullyCachedToFile(cacheKey: String, destFile: File): CachedAudioCopy? =
        withContext(Dispatchers.IO) {
            if (!isFullyCached(cacheKey)) return@withContext null
            runCatching {
                val cache = simpleCache
                val meta = cache.getContentMetadata(cacheKey)
                val mime = meta.get(META_MIME_TYPE, null as String?)?.takeIf { it.isNotBlank() }
                val quality = meta.get(META_QUALITY, null as String?)?.takeIf { it.isNotBlank() }

                val readOnlySource = CacheDataSource(
                    cache,
                    null,
                    FileDataSource(),
                    null,
                    CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR,
                    null
                )
                val spec = DataSpec.Builder()
                    .setUri(Uri.parse("mplayer-cache://$cacheKey"))
                    .setKey(cacheKey)
                    .build()

                var totalWritten = 0L
                try {
                    readOnlySource.open(spec)
                    val buffer = ByteArray(DEFAULT_COPY_BUFFER_BYTES)
                    FileOutputStream(destFile).use { out ->
                        while (true) {
                            val read = readOnlySource.read(buffer, 0, buffer.size)
                            if (read == C.RESULT_END_OF_INPUT || read <= 0) break
                            out.write(buffer, 0, read)
                            totalWritten += read
                        }
                    }
                } finally {
                    runCatching { readOnlySource.close() }
                }

                if (totalWritten <= 0L) {
                    destFile.delete()
                    return@withContext null
                }
                CachedAudioCopy(
                    sizeBytes = totalWritten,
                    mimeType = mime,
                    quality = quality
                )
            }.onFailure {
                destFile.delete()
                Timber.w(it, "Failed to copy cached audio from SimpleCache key=%s", cacheKey)
            }.getOrNull()
        }

    suspend fun cleanCacheIfNeeded() {
        val limitBytes = configuredCacheLimitMb.toLong() * 1024L * 1024L
        evictor.maxBytes = limitBytes
        withContext(Dispatchers.IO) {
            managementMutex.withLock {
                if (limitBytes <= 0L) {
                    clearAllLocked()
                } else {
                    evictor.evictToLimit(simpleCache)
                }
            }
        }
    }

    suspend fun clearAll(): Int = withContext(Dispatchers.IO) {
        managementMutex.withLock { clearAllLocked() }
    }

    suspend fun getCacheSizeBytes(): Long = withContext(Dispatchers.IO) {
        runCatching { simpleCache.cacheSpace }.getOrDefault(0L)
    }

    suspend fun getCacheSizeFormatted(): String {
        val bytes = getCacheSizeBytes()
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format("%.2f GB", mb / 1024.0)
        } else {
            String.format("%.1f MB", mb)
        }
    }

    private fun clearAllLocked(): Int {
        var removed = 0
        runCatching {
            val cache = simpleCache
            val keys = cache.keys.toList()
            keys.forEach { key ->
                runCatching {
                    cache.removeResource(key)
                    removed++
                }
            }
        }.onFailure {
            Timber.w(it, "Failed while clearing Media3 SimpleCache")
        }
        return removed
    }

    private fun cleanupLegacyCacheDirsAsync() {
        val cleanup = {
            runCatching {
                listOf(
                    File(context.cacheDir, LEGACY_CACHE_DIR_NAME),
                    File(context.filesDir, LEGACY_CACHE_DIR_NAME)
                ).forEach { legacyDir ->
                    if (legacyDir.exists()) {
                        legacyDir.deleteRecursively()
                    }
                }
            }.onFailure {
                Timber.w(it, "Failed to clean legacy online_audio_cache directories")
            }
        }
        if (appScope != null) {
            appScope.launch(Dispatchers.IO) { cleanup() }
        } else {
            cleanup()
        }
    }

    private class DynamicLruCacheEvictor(initialMaxBytes: Long) : CacheEvictor {
        @Volatile
        var maxBytes: Long = initialMaxBytes

        private val lock = Any()
        private val leastRecentlyUsed = TreeSet<CacheSpan> { lhs, rhs ->
            val diff = lhs.lastTouchTimestamp - rhs.lastTouchTimestamp
            when {
                diff < 0L -> -1
                diff > 0L -> 1
                else -> lhs.compareTo(rhs)
            }
        }
        private var currentSize: Long = 0L

        override fun requiresCacheSpanTouches(): Boolean = true

        override fun onCacheInitialized() = Unit

        override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
            if (length != C.LENGTH_UNSET.toLong()) {
                evictCache(cache, length)
            }
        }

        override fun onSpanAdded(cache: Cache, span: CacheSpan) {
            synchronized(lock) {
                leastRecentlyUsed.add(span)
                currentSize += span.length
            }
            evictCache(cache, 0L)
        }

        override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
            synchronized(lock) {
                if (leastRecentlyUsed.remove(span)) {
                    currentSize -= span.length
                }
            }
        }

        override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
            onSpanRemoved(cache, oldSpan)
            onSpanAdded(cache, newSpan)
        }

        fun evictToLimit(cache: Cache) {
            evictCache(cache, 0L)
        }

        private fun evictCache(cache: Cache, requiredSpace: Long) {
            while (true) {
                val nextToEvict = synchronized(lock) {
                    val limit = maxBytes
                    if (currentSize + requiredSpace <= limit || leastRecentlyUsed.isEmpty()) {
                        null
                    } else {
                        leastRecentlyUsed.first()
                    }
                } ?: break
                runCatching { cache.removeSpan(nextToEvict) }
                    .onFailure {
                        synchronized(lock) {
                            if (leastRecentlyUsed.remove(nextToEvict)) {
                                currentSize -= nextToEvict.length
                            }
                        }
                    }
            }
        }
    }

    companion object {
        const val DEFAULT_CACHE_LIMIT_MB = 512
        private const val MEDIA3_CACHE_DIR_NAME = "media3_online_audio_cache"
        private const val LEGACY_CACHE_DIR_NAME = "online_audio_cache"
        private const val META_MIME_TYPE = "mplayer_mime"
        private const val META_QUALITY = "mplayer_quality"
        private const val DEFAULT_COPY_BUFFER_BYTES = 32 * 1024
    }
}
