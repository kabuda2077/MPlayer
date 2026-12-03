package com.theveloper.pixelplay.presentation.online

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil.ImageLoader
import coil.request.ImageRequest
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.OnlineSongMapper
import com.theveloper.pixelplay.data.model.RecommendationPage
import com.theveloper.pixelplay.data.model.RecommendationSectionKind
import com.theveloper.pixelplay.data.model.RecommendationSongItem
import com.theveloper.pixelplay.data.model.RemoteChartReference
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import com.theveloper.pixelplay.data.recommendation.OnlineRecommendationRepository
import com.theveloper.pixelplay.presentation.components.SmartImageGridTargetSize
import com.theveloper.pixelplay.presentation.viewmodel.PlayerViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

data class OnlineBrowseUiState(
    val pages: List<RecommendationPage> = emptyList(),
    val isLoading: Boolean = false,
    val loadingPlatforms: Set<OnlineBrowsePlatform> = emptySet(),
    val platformErrors: Map<OnlineBrowsePlatform, String> = emptyMap(),
    val error: String? = null,
    val loadingPlayTileKey: String? = null
)

@HiltViewModel
class OnlineBrowseViewModel @Inject constructor(
    private val repository: OnlineRecommendationRepository,
    @ApplicationContext private val context: Context? = null,
    private val imageLoader: dagger.Lazy<ImageLoader>? = null
) : ViewModel() {
    private val platforms = OnlineBrowsePlatform.entries.toList()
    private val _uiState = MutableStateFlow(
        OnlineBrowseUiState(
            pages = platforms.mapNotNull { repository.getCachedPage(it) }
        )
    )
    val uiState: StateFlow<OnlineBrowseUiState> = _uiState.asStateFlow()
    private var loadJob: Job? = null
    private val preloadedArtworkUrls = LinkedHashSet<String>()

    init {
        _uiState.value.pages.forEach(::preloadArtwork)
        refresh(force = false)
    }

    fun refresh(force: Boolean = false) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isLoading = true, loadingPlatforms = platforms.toSet(), platformErrors = emptyMap(), error = null)
            }
            val errors = mutableListOf<String>()
            var successCount = 0
            coroutineScope {
                platforms.map { platform ->
                    launch {
                        val result = repository.refresh(platform, force) { page ->
                            withContext(Dispatchers.Main.immediate) {
                                currentCoroutineContext().ensureActive()
                                publishPage(page)
                            }
                        }
                        currentCoroutineContext().ensureActive()
                        result.fold(
                            onSuccess = { page ->
                                successCount++
                                publishPage(page)
                            },
                            onFailure = {
                                val message = it.message ?: "加载失败"
                                errors += message
                                _uiState.update { state ->
                                    state.copy(platformErrors = state.platformErrors + (platform to message))
                                }
                            }
                        )
                        _uiState.update { it.copy(loadingPlatforms = it.loadingPlatforms - platform) }
                    }
                }.joinAll()
            }
            _uiState.update {
                it.copy(
                    isLoading = false,
                    error = errors.firstOrNull().takeIf { successCount == 0 }
                )
            }
        }
    }

    fun playPlaylist(
        playlist: RemotePlaylistReference,
        tileKey: String,
        playerViewModel: PlayerViewModel
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(loadingPlayTileKey = tileKey) }
            try {
                repository.loadPlaylist(playlist).fold(
                    onSuccess = { detail ->
                        if (detail.songs.isNotEmpty()) {
                            playerViewModel.showAndPlayTransientSong(
                                song = detail.songs.first(),
                                contextSongs = detail.songs,
                                queueName = playlist.title
                            )
                        }
                    },
                    onFailure = {
                        // ignore or fail silently
                    }
                )
            } finally {
                _uiState.update { it.copy(loadingPlayTileKey = null) }
            }
        }
    }

    fun playDailyMixShuffled(playerViewModel: PlayerViewModel) {
        viewModelScope.launch {
            val currentPages = _uiState.value.pages
            val dailySongs = currentPages.flatMap { page ->
                page.sections
                    .filter { it.kind == RecommendationSectionKind.DAILY_SONGS }
                    .flatMap { it.items }
                    .filterIsInstance<RecommendationSongItem>()
                    .map { it.transientSong }
            }

            if (dailySongs.isNotEmpty()) {
                val shuffled = dailySongs.shuffled()
                playerViewModel.showAndPlayTransientSong(
                    song = shuffled.first(),
                    contextSongs = shuffled,
                    queueName = "今日漫听"
                )
            } else {
                val qqDaily = currentPages.flatMap { it.sections }
                    .flatMap { it.items }
                    .filterIsInstance<RemotePlaylistReference>()
                    .firstOrNull { it.platform == OnlineBrowsePlatform.QQ && it.title.contains("每日30") }
                if (qqDaily != null) {
                    playPlaylist(qqDaily, "daily_shuffle", playerViewModel)
                }
            }
        }
    }

    private fun publishPage(page: RecommendationPage) {
        preloadArtwork(page)
        _uiState.update { state ->
            state.copy(
                pages = (state.pages.filterNot { it.platform == page.platform } + page)
                    .sortedBy { platforms.indexOf(it.platform) }
            )
        }
    }

    private fun preloadArtwork(page: RecommendationPage) {
        val appContext = context ?: return
        val loader = imageLoader?.get() ?: return
        val urls = page.sections.flatMap { section ->
            when (section.kind) {
                RecommendationSectionKind.DAILY_SONGS,
                RecommendationSectionKind.NEW_SONGS -> {
                    section.items.filterIsInstance<RecommendationSongItem>().mapNotNull { it.artworkUri }
                }
                RecommendationSectionKind.RECOMMENDED_PLAYLISTS -> {
                    section.items.filterIsInstance<RemotePlaylistReference>().mapNotNull { it.artworkUri }
                }
                RecommendationSectionKind.CHART_ENTRY -> {
                    section.items.filterIsInstance<RemoteChartReference>().mapNotNull { it.previewArtworkUris.firstOrNull() ?: it.artworkUri }
                }
            }
        }.mapNotNull { OnlineSongMapper.normalizeArtworkUrl(it) }
            .distinct()
            .filter { preloadedArtworkUrls.add(it) }
            .take(10)

        if (preloadedArtworkUrls.size > 100) {
            preloadedArtworkUrls.clear()
        }

        urls.forEach { url ->
            val req = ImageRequest.Builder(appContext)
                .data(url)
                .allowHardware(false)
                .size(SmartImageGridTargetSize)
                .build()
            loader.enqueue(req)
        }
    }
}
