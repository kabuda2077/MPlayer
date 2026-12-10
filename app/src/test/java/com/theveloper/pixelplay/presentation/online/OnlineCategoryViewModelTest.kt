package com.theveloper.pixelplay.presentation.online

import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import com.theveloper.pixelplay.data.network.netease.NeteaseApiService
import com.theveloper.pixelplay.data.network.qqmusic.QqMusicApiService
import com.theveloper.pixelplay.data.recommendation.ExploreCategoryArtworkRepository
import com.theveloper.pixelplay.data.recommendation.OnlineCategoryCache
import com.theveloper.pixelplay.data.recommendation.RecommendationJson
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnlineCategoryViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val neteaseApi = mockk<NeteaseApiService>()
    private val qqApi = mockk<QqMusicApiService>()
    private val artworkRepo = mockk<ExploreCategoryArtworkRepository>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        mockkObject(RecommendationJson)
    }

    @After
    fun tearDown() {
        unmockkObject(RecommendationJson)
        Dispatchers.resetMain()
    }

    @Test
    fun switchPlatform_cancelsStaleRequestAndSwitchesCleanly(): Unit = runBlocking {
        val slowNetease = CompletableDeferred<String>()
        every { neteaseApi.getTopPlaylists("华语", 30, 0) } answers {
            runBlocking { slowNetease.await() }
        }
        coEvery { qqApi.searchPlaylists("华语流行", 1, 30) } returns "qq_pop"

        every { RecommendationJson.parseNeteasePlaylists("netease_stale") } returns listOf(
            RemotePlaylistReference(OnlineBrowsePlatform.NETEASE, "1", "Stale Netease")
        )
        every { RecommendationJson.parseQqSearchPlaylists("qq_pop") } returns listOf(
            RemotePlaylistReference(OnlineBrowsePlatform.QQ, "qq_1", "QQ Pop")
        )

        val savedState = SavedStateHandle(
            mapOf(
                "platform" to OnlineBrowsePlatform.NETEASE.name,
                "categoryKey" to "华语流行",
                "title" to "华语流行",
                "subtitle" to "热歌与流行金曲"
            )
        )
        val viewModel = OnlineCategoryViewModel(savedState, neteaseApi, qqApi, artworkRepo, OnlineCategoryCache())
        viewModel.switchPlatform(OnlineBrowsePlatform.QQ)

        val qqState = withTimeout(5_000) {
            viewModel.uiState.first { it.platform == OnlineBrowsePlatform.QQ && !it.isLoading }
        }
        assertThat(qqState.playlists.map { it.title }).containsExactly("QQ Pop")

        // Even if the stale NetEase call resolves later, QQ state stays intact
        slowNetease.complete("netease_stale")
        kotlinx.coroutines.delay(50L)
        assertThat(viewModel.uiState.value.platform).isEqualTo(OnlineBrowsePlatform.QQ)
        assertThat(viewModel.uiState.value.playlists.map { it.title }).containsExactly("QQ Pop")
    }

    @Test
    fun loadMore_appendsDeduplicatedNextPage(): Unit = runBlocking {
        val page1 = (1..30).map {
            RemotePlaylistReference(OnlineBrowsePlatform.NETEASE, it.toString(), "Mix $it")
        }
        val page2 = listOf(
            RemotePlaylistReference(OnlineBrowsePlatform.NETEASE, "30", "Mix 30"),
            RemotePlaylistReference(OnlineBrowsePlatform.NETEASE, "31", "Mix 31")
        )
        every { neteaseApi.getTopPlaylists("华语", 30, 0) } returns "page1"
        every { neteaseApi.getTopPlaylists("华语", 30, 30) } returns "page2"
        every { RecommendationJson.parseNeteasePlaylists("page1") } returns page1
        every { RecommendationJson.parseNeteasePlaylists("page2") } returns page2

        val savedState = SavedStateHandle(
            mapOf(
                "platform" to OnlineBrowsePlatform.NETEASE.name,
                "categoryKey" to "华语流行",
                "title" to "华语流行"
            )
        )
        val viewModel = OnlineCategoryViewModel(savedState, neteaseApi, qqApi, artworkRepo, OnlineCategoryCache())
        val firstState = withTimeout(5_000) {
            viewModel.uiState.first { !it.isLoading }
        }
        assertThat(firstState.playlists).hasSize(30)
        assertThat(firstState.canLoadMore).isTrue()

        viewModel.loadMore()
        val loadedMoreState = withTimeout(5_000) {
            viewModel.uiState.first { it.playlists.size == 31 && !it.isLoadingMore }
        }

        assertThat(loadedMoreState.playlists).hasSize(31)
        assertThat(loadedMoreState.playlists.last().title).isEqualTo("Mix 31")
        assertThat(loadedMoreState.canLoadMore).isFalse()
        coVerify(exactly = 1) { neteaseApi.getTopPlaylists("华语", 30, 30) }
    }

    @Test
    fun reopenCategory_usesSharedCacheAndRefreshFetchesFresh(): Unit = runBlocking {
        val sharedCache = OnlineCategoryCache()
        every { neteaseApi.getTopPlaylists("华语", 30, 0) } returnsMany listOf("first_load", "refreshed_load")
        every { RecommendationJson.parseNeteasePlaylists("first_load") } returns listOf(
            RemotePlaylistReference(OnlineBrowsePlatform.NETEASE, "1", "Initial Mix")
        )
        every { RecommendationJson.parseNeteasePlaylists("refreshed_load") } returns listOf(
            RemotePlaylistReference(OnlineBrowsePlatform.NETEASE, "2", "Fresh Mix")
        )

        val savedState = SavedStateHandle(
            mapOf(
                "platform" to OnlineBrowsePlatform.NETEASE.name,
                "categoryKey" to "华语流行",
                "title" to "华语流行"
            )
        )

        val firstVm = OnlineCategoryViewModel(savedState, neteaseApi, qqApi, artworkRepo, sharedCache)
        withTimeout(5_000) { firstVm.uiState.first { !it.isLoading } }

        // Re-entering category with a new ViewModel hits shared cache immediately without network call
        val reopenedVm = OnlineCategoryViewModel(savedState, neteaseApi, qqApi, artworkRepo, sharedCache)
        assertThat(reopenedVm.uiState.value.isLoading).isFalse()
        assertThat(reopenedVm.uiState.value.playlists.map { it.title }).containsExactly("Initial Mix")
        coVerify(exactly = 1) { neteaseApi.getTopPlaylists("华语", 30, 0) }

        // Explicit pull-to-refresh fetches fresh data and updates cache
        reopenedVm.refresh()
        val refreshedState = withTimeout(5_000) {
            reopenedVm.uiState.first { !it.isRefreshing && it.playlists.any { p -> p.title == "Fresh Mix" } }
        }
        assertThat(refreshedState.playlists.map { it.title }).containsExactly("Fresh Mix")
        coVerify(exactly = 2) { neteaseApi.getTopPlaylists("华语", 30, 0) }
    }
}
