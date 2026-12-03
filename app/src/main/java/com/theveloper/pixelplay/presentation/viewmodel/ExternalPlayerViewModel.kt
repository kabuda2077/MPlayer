package com.theveloper.pixelplay.presentation.viewmodel

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.theveloper.pixelplay.R
import com.theveloper.pixelplay.data.model.PlaybackItem
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.preferences.UserPreferencesRepository
import com.theveloper.pixelplay.data.service.MusicService
import com.theveloper.pixelplay.utils.MediaItemBuilder
import com.theveloper.pixelplay.utils.PlaybackTrace
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber

data class ExternalPlayerUiState(
    val currentSong: Song? = null,
    val isPlaying: Boolean = false,
    val totalDuration: Long = 0L
)

/**
 * Isolated ViewModel for [com.theveloper.pixelplay.ExternalPlayerActivity].
 * Connects directly to [MusicService] via its own [MediaController] without
 * touching [PlayerViewModel] or clearing MainActivity's shared `@Singleton` state holders.
 */
@UnstableApi
@HiltViewModel
class ExternalPlayerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val externalMediaStateHolder: ExternalMediaStateHolder,
    userPreferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExternalPlayerUiState())
    val uiState: StateFlow<ExternalPlayerUiState> = _uiState.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    val navBarCornerRadius: StateFlow<Int> = userPreferencesRepository.navBarCornerRadiusFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 32)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingUri: Uri? = null
    private var queueSongsById: Map<String, Song> = emptyMap()
    private var loadJob: Job? = null
    private var progressJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromController()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromController()
            if (isPlaying) startProgressLoop() else stopProgressLoop()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromController()
        }
    }

    init {
        connectController()
    }

    private fun connectController() {
        val sessionToken = SessionToken(context, ComponentName(context, MusicService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }
                    .onSuccess { controller ->
                        mediaController = controller
                        controller.addListener(playerListener)
                        syncFromController()
                        if (controller.isPlaying) startProgressLoop()
                        pendingUri?.let { uri ->
                            pendingUri = null
                            playExternalUri(uri)
                        }
                    }
                    .onFailure { Timber.w(it, "ExternalPlayerViewModel failed to connect MediaController") }
            },
            MoreExecutors.directExecutor()
        )
    }

    fun playExternalUri(uri: Uri) {
        val controller = mediaController
        if (controller == null) {
            pendingUri = uri
            return
        }
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val externalResult = externalMediaStateHolder.buildExternalSongFromUri(uri)
            if (externalResult == null) {
                Toast.makeText(context, context.getString(R.string.external_playback_error), Toast.LENGTH_SHORT).show()
                return@launch
            }

            val queueSongs = externalMediaStateHolder.buildExternalQueue(externalResult, uri)
            queueSongsById = queueSongs.associateBy { it.id }

            val startIndex = queueSongs.indexOfFirst { it.id == externalResult.song.id }.coerceAtLeast(0)
            val requestId = PlaybackTrace.newRequestId()
            val mediaItems = queueSongs.map { song ->
                MediaItemBuilder.build(PlaybackItem.fromCompatibleSong(song), requestId)
            }

            _uiState.value = ExternalPlayerUiState(
                currentSong = externalResult.song,
                isPlaying = true,
                totalDuration = externalResult.song.duration.coerceAtLeast(0L)
            )
            _currentPosition.value = 0L

            controller.setMediaItems(mediaItems, startIndex, 0L)
            controller.prepare()
            controller.play()
            startProgressLoop()
        }
    }

    fun playPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        controller.seekTo(positionMs.coerceAtLeast(0L))
        _currentPosition.value = positionMs.coerceAtLeast(0L)
    }

    fun previousSong() {
        val controller = mediaController ?: return
        if (controller.hasPreviousMediaItem()) controller.seekToPrevious() else controller.seekTo(0L)
    }

    fun nextSong() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) controller.seekToNext()
    }

    private fun syncFromController() {
        val controller = mediaController ?: return
        val activeItem = controller.currentMediaItem
        val song = activeItem?.mediaId?.let { queueSongsById[it] } ?: _uiState.value.currentSong
        val rawDuration = controller.duration
        val duration = if (rawDuration != C.TIME_UNSET && rawDuration > 0L) {
            rawDuration
        } else {
            song?.duration?.coerceAtLeast(0L) ?: 0L
        }
        _uiState.update {
            it.copy(
                currentSong = if (activeItem != null) song else null,
                isPlaying = controller.isPlaying,
                totalDuration = duration
            )
        }
        _currentPosition.value = controller.currentPosition.coerceAtLeast(0L)
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        progressJob = viewModelScope.launch {
            while (isActive) {
                val controller = mediaController ?: break
                _currentPosition.value = controller.currentPosition.coerceAtLeast(0L)
                if (!controller.isPlaying) break
                delay(250L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    override fun onCleared() {
        loadJob?.cancel()
        stopProgressLoop()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let(MediaController::releaseFuture)
        controllerFuture = null
        mediaController = null
        super.onCleared()
    }
}
