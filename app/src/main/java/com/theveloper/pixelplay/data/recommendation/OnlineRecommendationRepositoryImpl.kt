package com.theveloper.pixelplay.data.recommendation

import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.RecommendationPage
import com.theveloper.pixelplay.data.model.RemoteChartDetail
import com.theveloper.pixelplay.data.model.RemoteChartReference
import com.theveloper.pixelplay.data.model.RemotePlaylistDetail
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import com.theveloper.pixelplay.data.model.TransientOnlineSong
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

@Singleton
class OnlineRecommendationRepositoryImpl @Inject constructor(
    neteaseProvider: NeteaseRecommendationProvider,
    qqMusicProvider: QqMusicRecommendationProvider,
    private val cacheStore: RecommendationCacheStore
) : OnlineRecommendationRepository {
    private companion object {
        const val CACHE_TTL_MS = 15 * 60 * 1000L
        const val DETAIL_CACHE_TTL_MS = 10 * 60 * 1000L
        const val MAX_DETAIL_CACHE_ENTRIES = 30
        const val STALE_CACHE_TTL_MS = 24 * 60 * 60 * 1000L
    }

    private data class CachedPage(val page: RecommendationPage, val storedAt: Long)
    private data class CachedDetail<T>(val value: T, val storedAt: Long)

    private val providers: List<OnlineRecommendationProvider> = listOf(neteaseProvider, qqMusicProvider)
    private val cache = ConcurrentHashMap<OnlineBrowsePlatform, CachedPage>()
    private val playlistCache = ConcurrentHashMap<String, CachedDetail<RemotePlaylistDetail>>()
    private val chartCache = ConcurrentHashMap<String, CachedDetail<RemoteChartDetail>>()
    private val sectionCache = ConcurrentHashMap<String, CachedDetail<List<TransientOnlineSong>>>()
    private val refreshMutexes = OnlineBrowsePlatform.entries.associateWith { Mutex() }

    override fun warmupCache() {
        OnlineBrowsePlatform.entries.forEach { platform ->
            if (!cache.containsKey(platform)) {
                cacheStore.read(platform)?.let {
                    cache[platform] = CachedPage(it.page, it.storedAt)
                }
            }
        }
    }

    override fun getCachedPage(platform: OnlineBrowsePlatform): RecommendationPage? =
        cache[platform]?.page

    override suspend fun refresh(
        platform: OnlineBrowsePlatform,
        force: Boolean,
        onPartialPage: suspend (RecommendationPage) -> Unit
    ): Result<RecommendationPage> = withContext(Dispatchers.IO) {
        refreshMutexes.getValue(platform).withLock {
            val now = System.currentTimeMillis()
            val cached = cache[platform] ?: cacheStore.read(platform)?.let {
                CachedPage(it.page, it.storedAt).also { restored -> cache[platform] = restored }
            }
            if (!force && cached != null && now - cached.storedAt < CACHE_TTL_MS) {
                return@withLock Result.success(cached.page)
            }

            val provider = providers.firstOrNull { it.platform == platform }
                ?: return@withLock Result.failure(IllegalStateException("No recommendation provider for $platform"))

            if (cached != null && now - cached.storedAt < STALE_CACHE_TTL_MS) {
                onPartialPage(cached.page.copy(isStale = true))
            }
            var latestPartial: RecommendationPage? = null
            val result = provider.loadHomePage(forceRefresh = force) { page ->
                currentCoroutineContext().ensureActive()
                latestPartial = page
                if (!page.isStale && page.sections.isNotEmpty()) {
                    cache[platform] = CachedPage(page, System.currentTimeMillis())
                    cacheStore.write(page)
                }
                onPartialPage(page)
            }
            currentCoroutineContext().ensureActive()
            result.fold(
                onSuccess = { page ->
                    val freshPage = page.copy(isStale = false)
                    cache[platform] = CachedPage(freshPage, System.currentTimeMillis())
                    cacheStore.write(freshPage)
                    Result.success(freshPage)
                },
                onFailure = { error ->
                    Timber.w(error, "Recommendation refresh failed platform=%s", platform)
                    val fallback = latestPartial ?: cached?.takeIf {
                        now - it.storedAt < STALE_CACHE_TTL_MS
                    }?.page
                    if (fallback != null) Result.success(fallback.copy(isStale = true))
                    else Result.failure(error)
                }
            )
        }
    }

    override suspend fun loadPlaylist(reference: RemotePlaylistReference): Result<RemotePlaylistDetail> {
        val key = "${reference.platform.name}:${reference.remoteId}"
        val now = System.currentTimeMillis()
        playlistCache[key]?.takeIf { now - it.storedAt < DETAIL_CACHE_TTL_MS }?.let {
            return Result.success(it.value)
        }
        return providerFor(reference.platform).fold(
            onSuccess = { provider ->
                provider.loadPlaylist(reference).onSuccess { detail ->
                    trimCacheIfNeeded(playlistCache)
                    playlistCache[key] = CachedDetail(detail, System.currentTimeMillis())
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun loadChart(reference: RemoteChartReference): Result<RemoteChartDetail> {
        val key = "${reference.platform.name}:${reference.remoteId}"
        val now = System.currentTimeMillis()
        chartCache[key]?.takeIf { now - it.storedAt < DETAIL_CACHE_TTL_MS }?.let {
            return Result.success(it.value)
        }
        return providerFor(reference.platform).fold(
            onSuccess = { provider ->
                provider.loadChart(reference).onSuccess { detail ->
                    trimCacheIfNeeded(chartCache)
                    chartCache[key] = CachedDetail(detail, System.currentTimeMillis())
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun loadSection(
        platform: OnlineBrowsePlatform,
        sectionId: String
    ): Result<List<TransientOnlineSong>> {
        val key = "${platform.name}:$sectionId"
        val now = System.currentTimeMillis()
        sectionCache[key]?.takeIf { now - it.storedAt < DETAIL_CACHE_TTL_MS }?.let {
            return Result.success(it.value)
        }
        return providerFor(platform).fold(
            onSuccess = { provider ->
                provider.loadSection(sectionId).onSuccess { songs ->
                    trimCacheIfNeeded(sectionCache)
                    sectionCache[key] = CachedDetail(songs, System.currentTimeMillis())
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    private fun <T> trimCacheIfNeeded(map: ConcurrentHashMap<String, CachedDetail<T>>) {
        if (map.size < MAX_DETAIL_CACHE_ENTRIES) return
        val oldestKey = map.entries.minByOrNull { it.value.storedAt }?.key ?: return
        map.remove(oldestKey)
    }

    private fun providerFor(platform: OnlineBrowsePlatform): Result<OnlineRecommendationProvider> =
        providers.firstOrNull { it.platform == platform }
            ?.let { Result.success(it) }
            ?: Result.failure(IllegalStateException("No recommendation provider for $platform"))
}
