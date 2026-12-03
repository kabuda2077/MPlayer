package com.theveloper.pixelplay.data.recommendation

import com.google.common.truth.Truth.assertThat
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.RecommendationAuthState
import com.theveloper.pixelplay.data.model.RecommendationPage
import com.theveloper.pixelplay.data.model.RecommendationSection
import com.theveloper.pixelplay.data.model.RecommendationSectionKind
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Test

class OnlineRecommendationRepositoryTest {
    @Test
    fun expiredCacheIsPublishedBeforeNetworkAndOnlyFinalPageIsPersisted() = kotlinx.coroutines.runBlocking {
        val netease = mockk<NeteaseRecommendationProvider>()
        val qq = mockk<QqMusicRecommendationProvider>()
        val store = mockk<RecommendationCacheStore>(relaxed = true)
        every { netease.platform } returns OnlineBrowsePlatform.NETEASE
        every { qq.platform } returns OnlineBrowsePlatform.QQ
        val cached = RecommendationPage(
            platform = OnlineBrowsePlatform.QQ,
            authState = RecommendationAuthState.LOGGED_IN,
            sections = emptyList(),
            fetchedAt = 1L
        )
        val fresh = cached.copy(fetchedAt = 2L)
        every { store.read(OnlineBrowsePlatform.QQ) } returns
            RecommendationCacheStore.CachedRecommendation(cached, System.currentTimeMillis() - 16 * 60 * 1000L)
        val network = CompletableDeferred<Result<RecommendationPage>>()
        val cachedEmission = CompletableDeferred<RecommendationPage>()
        coEvery { qq.loadHomePage(false, any()) } coAnswers { network.await() }
        val repository = OnlineRecommendationRepositoryImpl(netease, qq, store)
        val result = async {
            repository.refresh(OnlineBrowsePlatform.QQ, false) { cachedEmission.complete(it) }
        }
        try {
            assertThat(withTimeout(5_000) { cachedEmission.await() }).isEqualTo(cached.copy(isStale = true))
            assertThat(result.isCompleted).isFalse()
            verify(exactly = 0) { store.write(any()) }
            network.complete(Result.success(fresh))
            assertThat(result.await().getOrThrow()).isEqualTo(fresh)
            verify(exactly = 1) { store.write(fresh) }
        } finally {
            network.complete(Result.success(fresh))
            result.cancel()
        }
    }

    @Test
    fun freshPartialPageIsPersistedImmediatelyToDiskAndInMemoryCache(): Unit = kotlinx.coroutines.runBlocking {
        val netease = mockk<NeteaseRecommendationProvider>()
        val qq = mockk<QqMusicRecommendationProvider>()
        val store = mockk<RecommendationCacheStore>(relaxed = true)
        every { netease.platform } returns OnlineBrowsePlatform.NETEASE
        every { qq.platform } returns OnlineBrowsePlatform.QQ
        every { store.read(OnlineBrowsePlatform.NETEASE) } returns null

        val partialPage = RecommendationPage(
            platform = OnlineBrowsePlatform.NETEASE,
            authState = RecommendationAuthState.LOGGED_IN,
            sections = listOf(
                RecommendationSection(
                    id = "playlists",
                    title = "推荐歌单",
                    kind = RecommendationSectionKind.RECOMMENDED_PLAYLISTS,
                    items = listOf(RemotePlaylistReference(OnlineBrowsePlatform.NETEASE, "1", "Mix"))
                )
            ),
            fetchedAt = 10L
        )
        val completion = CompletableDeferred<Result<RecommendationPage>>()
        val emitted = CompletableDeferred<RecommendationPage>()
        coEvery { netease.loadHomePage(false, any()) } coAnswers {
            secondArg<suspend (RecommendationPage) -> Unit>().invoke(partialPage)
            completion.await()
        }

        val repository = OnlineRecommendationRepositoryImpl(netease, qq, store)
        val job = async {
            repository.refresh(OnlineBrowsePlatform.NETEASE, false) { emitted.complete(it) }
        }
        try {
            assertThat(withTimeout(5_000) { emitted.await() }).isEqualTo(partialPage)
            assertThat(repository.getCachedPage(OnlineBrowsePlatform.NETEASE)).isEqualTo(partialPage)
            verify(exactly = 1) { store.write(partialPage) }
            completion.complete(Result.success(partialPage.copy(fetchedAt = 20L)))
            job.await()
            Unit
        } finally {
            completion.complete(Result.success(partialPage))
            job.cancel()
        }
    }
}
