package com.theveloper.pixelplay.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import com.theveloper.pixelplay.data.netease.NeteaseRepository
import com.theveloper.pixelplay.data.qqmusic.QqMusicRepository
import com.theveloper.pixelplay.data.stream.BulkSyncResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AccountsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val neteaseRepo = mockk<NeteaseRepository>()
    private val qqRepo = mockk<QqMusicRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        every { neteaseRepo.isLoggedInFlow } returns MutableStateFlow(true)
        every { neteaseRepo.getPlaylists() } returns flowOf(emptyList())
        every { neteaseRepo.userNickname } returns "NetEase User"
        every { qqRepo.isLoggedInFlow } returns MutableStateFlow(true)
        every { qqRepo.getPlaylists() } returns flowOf(emptyList())
        every { qqRepo.userNickname } returns "QQ User"
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun sync_neteaseGuardsDuplicateAndEmitsSuccess(): Unit = runBlocking {
        val gate = CompletableDeferred<Result<BulkSyncResult>>()
        coEvery { neteaseRepo.syncAllPlaylistsAndSongs() } coAnswers { gate.await() }

        val viewModel = AccountsViewModel(neteaseRepo, qqRepo)
        val collectorJob = launch(start = CoroutineStart.UNDISPATCHED) { viewModel.uiState.collect {} }
        val eventDeferred = async(start = CoroutineStart.UNDISPATCHED) { viewModel.syncEvents.first() }

        try {
            viewModel.sync(ExternalServiceAccount.NETEASE)
            viewModel.sync(ExternalServiceAccount.NETEASE)

            val syncingState = withTimeout(3_000) {
                viewModel.uiState.first { ui ->
                    ui.connectedAccounts.any {
                        it.service == ExternalServiceAccount.NETEASE && it.isSyncing
                    }
                }
            }
            assertThat(syncingState.connectedAccounts.first { it.service == ExternalServiceAccount.NETEASE }.isSyncing).isTrue()

            gate.complete(Result.success(BulkSyncResult(playlistCount = 4, syncedSongCount = 62, failedPlaylistCount = 0)))

            val emitted = withTimeout(3_000) { eventDeferred.await() }
            assertThat(emitted).isEqualTo(
                AccountsSyncEvent(
                    service = ExternalServiceAccount.NETEASE,
                    success = true,
                    playlistCount = 4,
                    songCount = 62
                )
            )
            val settled = withTimeout(3_000) {
                viewModel.uiState.first { ui ->
                    ui.connectedAccounts.any {
                        it.service == ExternalServiceAccount.NETEASE && !it.isSyncing
                    }
                }
            }
            assertThat(settled.connectedAccounts.first { it.service == ExternalServiceAccount.NETEASE }.isSyncing).isFalse()
            coVerify(exactly = 1) { neteaseRepo.syncAllPlaylistsAndSongs() }
        } finally {
            eventDeferred.cancel()
            collectorJob.cancel()
        }
    }

    @Test
    fun sync_qqFailureEmitsErrorAndResetsSyncing(): Unit = runBlocking {
        coEvery { qqRepo.syncAllPlaylistsAndSongs(any()) } returns Result.failure(IllegalStateException("network timeout"))

        val viewModel = AccountsViewModel(neteaseRepo, qqRepo)
        val collectorJob = launch(start = CoroutineStart.UNDISPATCHED) { viewModel.uiState.collect {} }
        val eventDeferred = async(start = CoroutineStart.UNDISPATCHED) { viewModel.syncEvents.first() }

        try {
            viewModel.sync(ExternalServiceAccount.QQ_MUSIC)
            val emitted = withTimeout(3_000) { eventDeferred.await() }

            assertThat(emitted).isEqualTo(
                AccountsSyncEvent(
                    service = ExternalServiceAccount.QQ_MUSIC,
                    success = false,
                    errorMessage = "network timeout"
                )
            )
            val settled = withTimeout(3_000) {
                viewModel.uiState.first { ui ->
                    ui.connectedAccounts.any {
                        it.service == ExternalServiceAccount.QQ_MUSIC && !it.isSyncing
                    }
                }
            }
            val qqUi = settled.connectedAccounts.first { it.service == ExternalServiceAccount.QQ_MUSIC }
            assertThat(qqUi.isSyncing).isFalse()
            assertThat(qqUi.accountLabel).isEqualTo("QQ User")
        } finally {
            eventDeferred.cancel()
            collectorJob.cancel()
        }
    }
}
