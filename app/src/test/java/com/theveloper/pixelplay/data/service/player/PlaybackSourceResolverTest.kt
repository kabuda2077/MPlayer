package com.theveloper.pixelplay.data.service.player

import android.net.Uri
import com.google.common.truth.Truth.assertThat
import com.theveloper.pixelplay.data.download.DownloadRepository
import com.theveloper.pixelplay.data.plugin.PluginAudioSourceResolver
import com.theveloper.pixelplay.data.plugin.PluginSource
import com.theveloper.pixelplay.data.stream.CloudStreamPlaybackInfoStore
import com.theveloper.pixelplay.data.stream.OnlineAudioCacheManager
import com.theveloper.pixelplay.data.stream.ResolvedStream
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.runs
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.Test

class PlaybackSourceResolverTest {

    @Test
    fun canonicalLegacyProxySource_restoresPluginSourceUri() {
        val resolved = canonicalLegacyProxySource(
            scheme = "http",
            host = "127.0.0.1",
            pathSegments = listOf("qqmusic", "003abc")
        )

        assertThat(resolved).isEqualTo("qqmusic://003abc")
    }

    @Test
    fun canonicalLegacyProxySource_rejectsInvalidNeteaseId() {
        val resolved = canonicalLegacyProxySource(
            scheme = "http",
            host = "localhost",
            pathSegments = listOf("netease", "not-a-number")
        )

        assertThat(resolved).isNull()
    }

    @Test
    fun canonicalLegacyProxySource_doesNotRewriteRemoteServers() {
        val resolved = canonicalLegacyProxySource(
            scheme = "https",
            host = "music.example.com",
            pathSegments = listOf("kugou", "123")
        )

        assertThat(resolved).isNull()
    }

    @Test
    fun resolve_usesStableCacheKeyAndHitsSimpleCacheWithoutPluginOnColdStart() = runTest {
        mockkStatic(Uri::class)
        try {
            val inputUri = mockUri("qqmusic://003abc", scheme = "qqmusic", host = "003abc")
            val remoteUri = mockUri("https://cdn.example.com/track.mp3", scheme = "https", host = "cdn.example.com")
            every { Uri.parse("https://cdn.example.com/track.mp3") } returns remoteUri

            val stableKey = "tx:003abc:320k"
            val pluginResolver = mockk<PluginAudioSourceResolver>()
            val downloadRepo = mockk<DownloadRepository>()
            val cacheManager = mockk<OnlineAudioCacheManager>()
            val infoStore = mockk<CloudStreamPlaybackInfoStore>(relaxed = true)

            every { pluginResolver.cacheKey(PluginSource.QQ_MUSIC, "003abc") } returns stableKey
            every { pluginResolver.clearFailureCache(PluginSource.QQ_MUSIC, "003abc") } just runs
            coEvery { downloadRepo.getCompletedAudio("qqmusic://003abc") } returns null
            every { cacheManager.isFullyCached(stableKey) } returns false
            every { cacheManager.recordMetadata(stableKey, any(), any()) } just runs
            coEvery {
                pluginResolver.resolve(PluginSource.QQ_MUSIC, "003abc", any(), any(), any(), any())
            } returns ResolvedStream(
                url = "https://cdn.example.com/track.mp3",
                quality = "320k",
                source = "wy",
                mimeType = "audio/mpeg",
                cacheKeySuffix = "plugin1:tx:003abc:wy:999:320k"
            )

            val resolver = PlaybackSourceResolver(pluginResolver, downloadRepo, cacheManager, infoStore)
            val freshResult = resolver.resolve(PlaybackSourceRequest(inputUri))

            assertThat(freshResult.cacheHit).isFalse()
            assertThat(freshResult.cacheKey).isEqualTo(stableKey)
            assertThat(freshResult.resolvedUri).isEqualTo(remoteUri)

            // Cold start with SimpleCache hit returns cacheHit = true without calling pluginResolver
            every { cacheManager.isFullyCached(stableKey) } returns true
            every { cacheManager.getCachedMetadata(stableKey) } returns ("audio/mpeg" to "320k")

            val freshResolver = PlaybackSourceResolver(pluginResolver, downloadRepo, cacheManager, infoStore)
            val cacheHitResult = freshResolver.resolve(PlaybackSourceRequest(inputUri))

            assertThat(cacheHitResult.cacheHit).isTrue()
            assertThat(cacheHitResult.cacheKey).isEqualTo(stableKey)
            assertThat(cacheHitResult.quality).isEqualTo("320k")
            coVerify(exactly = 1) {
                pluginResolver.resolve(PluginSource.QQ_MUSIC, "003abc", any(), any(), any(), any())
            }

            // Invalidate clears both resolved cache and plugin failure cache
            resolver.invalidate(inputUri)
            verify(exactly = 1) { pluginResolver.clearFailureCache(PluginSource.QQ_MUSIC, "003abc") }
        } finally {
            unmockkStatic(Uri::class)
        }
    }

    private fun mockUri(value: String, scheme: String, host: String): Uri = mockk {
        every { this@mockk.toString() } returns value
        every { this@mockk.scheme } returns scheme
        every { this@mockk.host } returns host
        every { this@mockk.pathSegments } returns emptyList()
    }
}
