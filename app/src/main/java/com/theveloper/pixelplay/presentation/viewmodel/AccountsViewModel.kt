package com.theveloper.pixelplay.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.theveloper.pixelplay.data.netease.NeteaseRepository
import com.theveloper.pixelplay.data.qqmusic.QqMusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExternalServiceAccount {
    NETEASE,
    QQ_MUSIC
}

data class ExternalAccountUiModel(
    val service: ExternalServiceAccount,
    val accountLabel: String?,
    val syncedPlaylistCount: Int,
    val isSyncing: Boolean,
    val isLoggingOut: Boolean
)

data class AccountsUiState(
    val connectedAccounts: List<ExternalAccountUiModel> = emptyList(),
    val disconnectedServices: List<ExternalServiceAccount> = emptyList()
)

data class AccountsSyncEvent(
    val service: ExternalServiceAccount,
    val success: Boolean,
    val playlistCount: Int = 0,
    val songCount: Int = 0,
    val errorMessage: String? = null
)

@HiltViewModel
class AccountsViewModel @Inject constructor(
    private val neteaseRepository: NeteaseRepository,
    private val qqMusicRepository: QqMusicRepository
) : ViewModel() {

    private val loggingOutServices = MutableStateFlow<Set<ExternalServiceAccount>>(emptySet())
    private val syncingServices = MutableStateFlow<Set<ExternalServiceAccount>>(emptySet())

    private val _syncEvents = MutableSharedFlow<AccountsSyncEvent>(extraBufferCapacity = 4)
    val syncEvents: SharedFlow<AccountsSyncEvent> = _syncEvents.asSharedFlow()

    private val neteaseStateFlow = combine(
        neteaseRepository.isLoggedInFlow,
        neteaseRepository.getPlaylists().map { it.size }
    ) { connected, playlistCount ->
        connected to playlistCount
    }

    private val qqMusicStateFlow = combine(
        qqMusicRepository.isLoggedInFlow,
        qqMusicRepository.getPlaylists().map { it.size }
    ) { connected, playlistCount ->
        connected to playlistCount
    }

    val uiState: StateFlow<AccountsUiState> = combine(
        neteaseStateFlow,
        qqMusicStateFlow,
        syncingServices,
        loggingOutServices
    ) { neteaseState, qqState, activeSyncs, activeLogouts ->
        val (neteaseConnected, neteasePlaylistCount) = neteaseState
        val (qqConnected, qqPlaylistCount) = qqState

        val connectedAccounts = buildList {
            if (neteaseConnected) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.NETEASE,
                        accountLabel = neteaseRepository.userNickname?.trim()?.takeIf { it.isNotEmpty() },
                        syncedPlaylistCount = neteasePlaylistCount,
                        isSyncing = ExternalServiceAccount.NETEASE in activeSyncs,
                        isLoggingOut = ExternalServiceAccount.NETEASE in activeLogouts
                    )
                )
            }
            if (qqConnected) {
                add(
                    ExternalAccountUiModel(
                        service = ExternalServiceAccount.QQ_MUSIC,
                        accountLabel = qqMusicRepository.userNickname?.trim()?.takeIf { it.isNotEmpty() },
                        syncedPlaylistCount = qqPlaylistCount,
                        isSyncing = ExternalServiceAccount.QQ_MUSIC in activeSyncs,
                        isLoggingOut = ExternalServiceAccount.QQ_MUSIC in activeLogouts
                    )
                )
            }
        }

        val disconnectedServices = buildList {
            if (!neteaseConnected) add(ExternalServiceAccount.NETEASE)
            if (!qqConnected) add(ExternalServiceAccount.QQ_MUSIC)
        }

        AccountsUiState(
            connectedAccounts = connectedAccounts,
            disconnectedServices = disconnectedServices
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountsUiState())

    fun sync(service: ExternalServiceAccount) {
        if (service in syncingServices.value || service in loggingOutServices.value) return

        viewModelScope.launch {
            syncingServices.update { it + service }
            val event = try {
                when (service) {
                    ExternalServiceAccount.NETEASE -> {
                        withContext(Dispatchers.IO) {
                            neteaseRepository.syncAllPlaylistsAndSongs()
                        }.fold(
                            onSuccess = { summary ->
                                val allFailed = summary.playlistCount > 0 &&
                                    summary.failedPlaylistCount >= summary.playlistCount
                                AccountsSyncEvent(
                                    service = service,
                                    success = !allFailed,
                                    playlistCount = summary.playlistCount,
                                    songCount = summary.syncedSongCount,
                                    errorMessage = if (allFailed) "部分或全部歌单同步失败" else null
                                )
                            },
                            onFailure = { error ->
                                AccountsSyncEvent(
                                    service = service,
                                    success = false,
                                    errorMessage = error.message
                                )
                            }
                        )
                    }
                    ExternalServiceAccount.QQ_MUSIC -> {
                        withContext(Dispatchers.IO) {
                            qqMusicRepository.syncAllPlaylistsAndSongs()
                        }.fold(
                            onSuccess = { summary ->
                                val allFailed = summary.playlistCount > 0 &&
                                    summary.failedPlaylistCount >= summary.playlistCount
                                AccountsSyncEvent(
                                    service = service,
                                    success = !allFailed,
                                    playlistCount = summary.playlistCount,
                                    songCount = summary.syncedSongCount,
                                    errorMessage = if (allFailed) "部分或全部歌单同步失败" else null
                                )
                            },
                            onFailure = { error ->
                                AccountsSyncEvent(
                                    service = service,
                                    success = false,
                                    errorMessage = error.message
                                )
                            }
                        )
                    }
                }
            } finally {
                syncingServices.update { it - service }
            }
            _syncEvents.emit(event)
        }
    }

    fun logout(service: ExternalServiceAccount) {
        if (service in loggingOutServices.value) return

        viewModelScope.launch {
            loggingOutServices.update { it + service }
            try {
                runCatching {
                    withContext(Dispatchers.IO) {
                        when (service) {
                            ExternalServiceAccount.NETEASE -> neteaseRepository.logout()
                            ExternalServiceAccount.QQ_MUSIC -> qqMusicRepository.logout()
                        }
                    }
                }
            } finally {
                loggingOutServices.update { it - service }
            }
        }
    }
}
