package com.theveloper.pixelplay.data.recommendation

import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.OnlineSongMapper
import com.theveloper.pixelplay.data.network.netease.NeteaseApiService
import com.theveloper.pixelplay.data.network.qqmusic.QqMusicApiService
import com.theveloper.pixelplay.presentation.online.ExploreCategorySpec
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import timber.log.Timber

@Singleton
class ExploreCategoryArtworkRepository @Inject constructor(
    private val neteaseApiService: NeteaseApiService,
    private val qqMusicApiService: QqMusicApiService
) {
    private data class CacheKey(
        val platform: OnlineBrowsePlatform,
        val categoryKey: String
    )

    private data class CachedArtwork(
        val urls: List<String>,
        val storedAtMs: Long
    )

    private val cache = ConcurrentHashMap<CacheKey, CachedArtwork>()
    private val concurrencySemaphore = Semaphore(3)

    fun getCachedArtwork(platform: OnlineBrowsePlatform): Map<String, List<String>> {
        val now = System.currentTimeMillis()
        return buildMap {
            cache.forEach { (key, entry) ->
                if (key.platform == platform && now - entry.storedAtMs < CACHE_TTL_MS && entry.urls.isNotEmpty()) {
                    put(key.categoryKey, entry.urls)
                }
            }
        }
    }

    fun seedArtwork(platform: OnlineBrowsePlatform, categoryKey: String, urls: List<String>) {
        val clean = urls.filter { it.isNotBlank() }.distinct().take(2)
        if (clean.isEmpty()) return
        cache[CacheKey(platform, categoryKey)] = CachedArtwork(clean, System.currentTimeMillis())
    }

    suspend fun loadCoverArtwork(
        platform: OnlineBrowsePlatform,
        specs: List<ExploreCategorySpec>,
        onUpdate: (Map<String, List<String>>) -> Unit
    ) = withContext(Dispatchers.IO) {
        val currentMap = ConcurrentHashMap<String, List<String>>(getCachedArtwork(platform))
        if (currentMap.isNotEmpty()) {
            onUpdate(currentMap.toMap())
        }

        val now = System.currentTimeMillis()
        val missingSpecs = specs.filter { spec ->
            val cached = cache[CacheKey(platform, spec.key)]
            cached == null || now - cached.storedAtMs >= CACHE_TTL_MS || cached.urls.isEmpty()
        }
        if (missingSpecs.isEmpty()) return@withContext

        coroutineScope {
            missingSpecs.map { spec ->
                async {
                    concurrencySemaphore.withPermit {
                        val urls = runCatching { fetchCoverUrls(platform, spec) }
                            .onFailure { error ->
                                Timber.d(error, "Explore cover fetch skipped platform=%s key=%s", platform, spec.key)
                            }
                            .getOrDefault(emptyList())
                        if (urls.isNotEmpty()) {
                            cache[CacheKey(platform, spec.key)] = CachedArtwork(urls, System.currentTimeMillis())
                            currentMap[spec.key] = urls
                            onUpdate(currentMap.toMap())
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private suspend fun fetchCoverUrls(
        platform: OnlineBrowsePlatform,
        spec: ExploreCategorySpec
    ): List<String> = when (platform) {
        OnlineBrowsePlatform.NETEASE -> {
            val raw = neteaseApiService.getTopPlaylists(
                category = spec.neteaseCategory,
                limit = 2,
                offset = 0
            )
            RecommendationJson.parseNeteasePlaylists(raw)
                .mapNotNull { it.artworkUri?.takeIf(String::isNotBlank) }
                .distinct()
                .take(2)
        }
        OnlineBrowsePlatform.QQ -> {
            val raw = qqMusicApiService.searchPlaylists(
                keyword = spec.qqQuery,
                page = 1,
                pageSize = 2
            )
            RecommendationJson.parseQqSearchPlaylists(raw)
                .mapNotNull { it.artworkUri?.takeIf(String::isNotBlank) }
                .distinct()
                .take(2)
        }
    }

    private companion object {
        const val CACHE_TTL_MS = 30 * 60 * 1000L
    }
}
