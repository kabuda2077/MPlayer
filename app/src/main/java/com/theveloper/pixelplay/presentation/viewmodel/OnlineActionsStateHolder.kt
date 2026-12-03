package com.theveloper.pixelplay.presentation.viewmodel

import android.content.Context
import com.theveloper.pixelplay.R
import com.theveloper.pixelplay.data.download.DownloadEntity
import com.theveloper.pixelplay.data.download.DownloadRepository
import com.theveloper.pixelplay.data.download.DownloadStartResult
import com.theveloper.pixelplay.data.download.DownloadStatus
import com.theveloper.pixelplay.data.download.DownloadTarget
import com.theveloper.pixelplay.data.model.LibrarySong
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.model.TransientOnlineSong
import com.theveloper.pixelplay.data.plugin.PluginSource
import com.theveloper.pixelplay.data.repository.OnlineLibraryIds
import com.theveloper.pixelplay.data.repository.OnlineLibraryRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.scopes.ViewModelScoped
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * MPlayer-exclusive online download and transient-song materialization actions,
 * decoupled from [PlayerViewModel] so online-domain orchestration stays isolated.
 */
@ViewModelScoped
class OnlineActionsStateHolder @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val downloadRepository: DownloadRepository,
    private val onlineLibraryRepository: OnlineLibraryRepository
) {
    fun onDownloadButtonClick(
        scope: CoroutineScope,
        currentSong: Song?,
        currentDownloadState: DownloadEntity?,
        sendToast: (String) -> Unit,
        onOpenDownloads: suspend () -> Unit
    ) {
        currentSong ?: return
        if (DownloadTarget.fromSong(currentSong) == null) {
            sendToast(context.getString(R.string.download_unsupported_source))
            return
        }
        scope.launch {
            when (currentDownloadState?.status) {
                DownloadStatus.QUEUED,
                DownloadStatus.DOWNLOADING -> {
                    downloadRepository.cancel(currentSong.contentUriString)
                    sendToast(context.getString(R.string.download_cancelled))
                }
                DownloadStatus.COMPLETED -> {
                    onOpenDownloads()
                }
                DownloadStatus.FAILED,
                DownloadStatus.CANCELED -> {
                    downloadRepository.retry(currentDownloadState)
                    sendToast(context.getString(R.string.download_retry_started))
                }
                else -> {
                    when (startDownloadBoundary(currentSong)) {
                        DownloadStartResult.STARTED -> sendToast(context.getString(R.string.download_started))
                        DownloadStartResult.ALREADY_ACTIVE -> sendToast(context.getString(R.string.download_already_active))
                        DownloadStartResult.ALREADY_DOWNLOADED -> sendToast(context.getString(R.string.download_already_downloaded))
                    }
                }
            }
        }
    }

    fun downloadSelectedSongs(
        scope: CoroutineScope,
        songs: List<Song>,
        sendToast: (String) -> Unit
    ) {
        scope.launch {
            val downloadable = songs.filter { DownloadTarget.fromSong(it) != null }
            if (downloadable.isEmpty()) {
                sendToast(context.getString(R.string.download_unsupported_source))
                return@launch
            }
            var started = 0
            var skipped = 0
            downloadable.forEach { song ->
                when (startDownloadBoundary(song)) {
                    DownloadStartResult.STARTED -> started++
                    DownloadStartResult.ALREADY_ACTIVE,
                    DownloadStartResult.ALREADY_DOWNLOADED -> skipped++
                }
            }
            val unsupported = songs.size - downloadable.size
            val message = when {
                started > 0 -> context.getString(R.string.download_batch_started, started, skipped + unsupported)
                skipped + unsupported > 0 -> context.getString(R.string.download_batch_all_skipped, skipped + unsupported)
                else -> context.getString(R.string.download_unsupported_source)
            }
            sendToast(message)
        }
    }

    fun downloadTransientSong(
        scope: CoroutineScope,
        song: TransientOnlineSong,
        sendToast: (String) -> Unit
    ) {
        scope.launch {
            when (downloadRepository.startDownload(song)) {
                DownloadStartResult.STARTED -> sendToast(context.getString(R.string.download_started))
                DownloadStartResult.ALREADY_ACTIVE -> sendToast(context.getString(R.string.download_already_active))
                DownloadStartResult.ALREADY_DOWNLOADED -> sendToast(context.getString(R.string.download_already_downloaded))
            }
        }
    }

    fun transientFavoriteSongId(song: TransientOnlineSong): String? = when (song.source) {
        PluginSource.NETEASE ->
            song.sourceSongId.toLongOrNull()?.let { OnlineLibraryIds.neteaseSong(it).toString() }
        PluginSource.QQ_MUSIC ->
            OnlineLibraryIds.qqSong(song.sourceSongId).toString()
        else -> null
    }

    fun favoriteTransientSong(
        scope: CoroutineScope,
        song: TransientOnlineSong,
        favoriteSongIds: Set<String>,
        setFavoriteStatus: suspend (songId: String, isFavorite: Boolean) -> Unit,
        sendToast: (String) -> Unit
    ) {
        if (!song.canSaveToLibrary) {
            sendToast(context.getString(R.string.search_online_save_download_required))
            return
        }
        val existingId = transientFavoriteSongId(song)
        if (existingId != null && favoriteSongIds.contains(existingId)) {
            scope.launch {
                setFavoriteStatus(existingId, false)
            }
            return
        }
        scope.launch {
            onlineLibraryRepository.saveSong(song)
                .onSuccess { saved ->
                    setFavoriteStatus(saved.libraryId.toString(), true)
                    sendToast(context.getString(R.string.search_online_saved_to_favorites))
                }
                .onFailure { error ->
                    Timber.w(error, "Unable to save online song to favorites")
                    sendToast(context.getString(R.string.search_online_save_failed))
                }
        }
    }

    fun materializeTransientSong(
        scope: CoroutineScope,
        song: TransientOnlineSong,
        sendToast: (String) -> Unit,
        onSaved: (Song) -> Unit
    ) {
        if (!song.canSaveToLibrary) {
            sendToast(context.getString(R.string.search_online_save_download_required))
            return
        }
        scope.launch {
            onlineLibraryRepository.saveSong(song)
                .onSuccess { saved -> onSaved(saved.song) }
                .onFailure { error ->
                    Timber.w(error, "Unable to save online song for playlist")
                    sendToast(context.getString(R.string.search_online_save_failed))
                }
        }
    }

    private suspend fun startDownloadBoundary(song: Song): DownloadStartResult {
        LibrarySong.from(song)?.let { return downloadRepository.startDownload(it) }
        return downloadRepository.startDownload(TransientOnlineSong.from(song))
    }
}
