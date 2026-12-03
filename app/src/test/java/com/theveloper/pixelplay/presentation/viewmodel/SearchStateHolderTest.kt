package com.theveloper.pixelplay.presentation.viewmodel

import com.google.common.truth.Truth.assertThat
import com.theveloper.pixelplay.data.database.SearchHistoryDao
import com.theveloper.pixelplay.data.model.OnlineSearchPlatform
import com.theveloper.pixelplay.data.model.OnlineSearchResultItem
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.model.TransientOnlineSong
import com.theveloper.pixelplay.data.repository.MusicRepository
import com.theveloper.pixelplay.data.search.OnlineSearchRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchStateHolderTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun performSearch_deduplicatesIdenticalQueryAndPlatformWithoutClearingResults(): Unit = runBlocking {
        val searchRepo = mockk<OnlineSearchRepository>()
        val musicRepo = mockk<MusicRepository>(relaxed = true)
        val historyDao = mockk<SearchHistoryDao>(relaxed = true)

        every { historyDao.getRecentSearches(any()) } returns flowOf(emptyList())
        coEvery { searchRepo.loadPopularSearchTerms(any()) } returns Result.success(listOf("晴天"))
        val sampleResult = OnlineSearchResultItem(
            transientSong = TransientOnlineSong.from(
                Song(
                    id = "netease_1",
                    title = "晴天",
                    artist = "周杰伦",
                    artistId = 1L,
                    album = "叶惠美",
                    albumId = 1L,
                    path = "",
                    contentUriString = "netease://1",
                    albumArtUriString = null,
                    duration = 200_000L,
                    genre = null,
                    lyrics = null,
                    isFavorite = false,
                    trackNumber = 1,
                    year = 2003,
                    dateAdded = 1L,
                    mimeType = "audio/mpeg",
                    bitrate = 320,
                    sampleRate = 44100
                )
            ),
            platform = OnlineSearchPlatform.NETEASE
        )
        coEvery { searchRepo.searchSongs("晴天", OnlineSearchPlatform.NETEASE, 1) } returns
            Result.success(listOf(sampleResult))

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val holder = SearchStateHolder(searchRepo, musicRepo, historyDao)
        try {
            holder.initialize(scope)
            delay(50L)
            holder.performSearch("晴天")

            val firstResult = withTimeout(5_000) {
                holder.unifiedState.first { it.onlineResults.isNotEmpty() && !it.onlineLoading }
            }
            assertThat(firstResult.onlineResults).hasSize(1)

            // Re-invoking performSearch with the exact same query & platform (e.g. navigating back)
            // must keep results intact and avoid hitting the network again.
            holder.performSearch("晴天")
            delay(400L)

            assertThat(holder.unifiedState.value.onlineResults).hasSize(1)
            coVerify(exactly = 1) { searchRepo.searchSongs("晴天", OnlineSearchPlatform.NETEASE, 1) }
        } finally {
            holder.onCleared()
            scope.cancel()
        }
    }
}
