package com.theveloper.pixelplay.presentation.online

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import com.theveloper.pixelplay.data.network.netease.NeteaseApiService
import com.theveloper.pixelplay.data.network.qqmusic.QqMusicApiService
import com.theveloper.pixelplay.data.recommendation.ExploreCategoryArtworkRepository
import com.theveloper.pixelplay.data.recommendation.OnlineCategoryCache
import com.theveloper.pixelplay.data.recommendation.RecommendationJson
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

data class OnlineCategoryUiState(
    val title: String = "",
    val subtitle: String = "",
    val categoryKey: String = "",
    val platform: OnlineBrowsePlatform = OnlineBrowsePlatform.NETEASE,
    val playlists: List<RemotePlaylistReference> = emptyList(),
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = true,
    val error: String? = null
)

@HiltViewModel
class OnlineCategoryViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val neteaseApiService: NeteaseApiService,
    private val qqMusicApiService: QqMusicApiService,
    private val artworkRepository: ExploreCategoryArtworkRepository,
    private val categoryCache: OnlineCategoryCache
) : ViewModel() {

    val title: String = savedStateHandle.get<String>("title").orEmpty().ifBlank { "探索分类" }
    val subtitle: String = savedStateHandle.get<String>("subtitle").orEmpty()
    val categoryKey: String = savedStateHandle.get<String>("categoryKey").orEmpty().ifBlank { title }

    private val initialPlatform: OnlineBrowsePlatform = runCatching {
        OnlineBrowsePlatform.valueOf(savedStateHandle.get<String>("platform").orEmpty())
    }.getOrDefault(OnlineBrowsePlatform.NETEASE)

    private val categorySpec: ExploreCategorySpec? = findExploreCategory(categoryKey)
    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null

    private val initialCached = categoryCache.get(categoryKey, initialPlatform)

    private val _uiState = MutableStateFlow(
        if (initialCached != null && initialCached.playlists.isNotEmpty()) {
            OnlineCategoryUiState(
                title = title,
                subtitle = subtitle,
                categoryKey = categoryKey,
                platform = initialPlatform,
                playlists = initialCached.playlists,
                isLoading = false,
                canLoadMore = initialCached.canLoadMore
            )
        } else {
            OnlineCategoryUiState(
                title = title,
                subtitle = subtitle,
                categoryKey = categoryKey,
                platform = initialPlatform,
                isLoading = true
            )
        }
    )
    val uiState: StateFlow<OnlineCategoryUiState> = _uiState.asStateFlow()

    init {
        if (initialCached == null || initialCached.playlists.isEmpty()) {
            loadPlaylists(initialPlatform)
        }
    }

    fun switchPlatform(platform: OnlineBrowsePlatform) {
        val current = _uiState.value
        if (current.platform == platform) return
        loadPlaylists(platform)
    }

    fun refresh() {
        loadPlaylists(_uiState.value.platform, force = true, isPullRefresh = true)
    }

    fun retry() {
        loadPlaylists(_uiState.value.platform, force = true, isPullRefresh = false)
    }

    fun loadMore() {
        val current = _uiState.value
        if (current.isLoading || current.isRefreshing || current.isLoadingMore || !current.canLoadMore || current.playlists.isEmpty()) {
            return
        }
        if (loadMoreJob?.isActive == true) return

        val cachedPage = categoryCache.get(categoryKey, current.platform)?.page ?: 1
        val nextPage = cachedPage + 1

        loadMoreJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            try {
                val incoming = withContext(Dispatchers.IO) {
                    when (current.platform) {
                        OnlineBrowsePlatform.NETEASE -> fetchNeteaseCategoryPlaylists(
                            key = categoryKey,
                            offset = current.playlists.size
                        )
                        OnlineBrowsePlatform.QQ -> fetchQqCategoryPlaylists(
                            key = categoryKey,
                            page = nextPage
                        )
                    }
                }
                val latest = _uiState.value
                if (latest.platform != current.platform) {
                    return@launch
                }
                val existingIds = latest.playlists.mapTo(HashSet()) { it.remoteId }
                val deduplicated = incoming.filterNot { it.remoteId in existingIds }
                val merged = latest.playlists + deduplicated
                val hasMore = incoming.size >= PAGE_SIZE && deduplicated.isNotEmpty()
                categoryCache.put(
                    categoryKey = categoryKey,
                    platform = current.platform,
                    playlists = merged,
                    page = nextPage,
                    canLoadMore = hasMore
                )
                _uiState.update {
                    it.copy(
                        playlists = merged,
                        isLoadingMore = false,
                        canLoadMore = hasMore
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.w(e, "Failed to load more category playlists platform=%s key=%s", current.platform, categoryKey)
                _uiState.update { it.copy(isLoadingMore = false, canLoadMore = false) }
            }
        }
    }

    private fun loadPlaylists(
        platform: OnlineBrowsePlatform,
        force: Boolean = false,
        isPullRefresh: Boolean = false
    ) {
        loadJob?.cancel()
        loadMoreJob?.cancel()

        if (!force) {
            val cached = categoryCache.get(categoryKey, platform)
            if (cached != null && cached.playlists.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        platform = platform,
                        playlists = cached.playlists,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        canLoadMore = cached.canLoadMore,
                        error = null
                    )
                }
                return
            }
        }

        _uiState.update {
            it.copy(
                platform = platform,
                isLoading = !isPullRefresh,
                isRefreshing = isPullRefresh,
                isLoadingMore = false,
                canLoadMore = true,
                error = null
            )
        }

        loadJob = viewModelScope.launch {
            try {
                val playlists = withContext(Dispatchers.IO) {
                    when (platform) {
                        OnlineBrowsePlatform.NETEASE -> fetchNeteaseCategoryPlaylists(
                            key = categoryKey,
                            offset = 0
                        )
                        OnlineBrowsePlatform.QQ -> fetchQqCategoryPlaylists(
                            key = categoryKey,
                            page = 1
                        )
                    }
                }
                val hasMore = playlists.size >= PAGE_SIZE
                categoryCache.put(
                    categoryKey = categoryKey,
                    platform = platform,
                    playlists = playlists,
                    page = 1,
                    canLoadMore = hasMore
                )
                val coverUrls = playlists.mapNotNull { it.artworkUri }
                if (coverUrls.isNotEmpty()) {
                    artworkRepository.seedArtwork(platform, categoryKey, coverUrls)
                }
                _uiState.update {
                    it.copy(
                        platform = platform,
                        playlists = playlists,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        canLoadMore = hasMore,
                        error = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Timber.e(e, "Failed to load category playlists for platform=%s, key=%s", platform, categoryKey)
                _uiState.update {
                    it.copy(
                        platform = platform,
                        isLoading = false,
                        isRefreshing = false,
                        isLoadingMore = false,
                        error = if (it.playlists.isEmpty()) e.message ?: "加载歌单失败，请重试" else null
                    )
                }
            }
        }
    }

    private suspend fun fetchNeteaseCategoryPlaylists(
        key: String,
        offset: Int
    ): List<RemotePlaylistReference> {
        val neteaseCat = categorySpec?.neteaseCategory ?: key
        val raw = neteaseApiService.getTopPlaylists(
            category = neteaseCat,
            limit = PAGE_SIZE,
            offset = offset
        )
        val parsed = RecommendationJson.parseNeteasePlaylists(raw)
        return parsed.map { ref ->
            if (ref.subtitle.isNullOrBlank() && ref.songCount > 0) {
                ref.copy(subtitle = "${ref.songCount} 首歌曲")
            } else {
                ref
            }
        }
    }

    private suspend fun fetchQqCategoryPlaylists(
        key: String,
        page: Int
    ): List<RemotePlaylistReference> {
        val qqQuery = categorySpec?.qqQuery ?: key
        val raw = qqMusicApiService.searchPlaylists(
            keyword = qqQuery,
            page = page,
            pageSize = PAGE_SIZE
        )
        return RecommendationJson.parseQqSearchPlaylists(raw)
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
