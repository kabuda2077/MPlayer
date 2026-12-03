package com.theveloper.pixelplay.data.recommendation

import android.content.Context
import com.google.common.truth.Truth.assertThat
import com.google.gson.Gson
import com.theveloper.pixelplay.data.model.ArtistRef
import com.theveloper.pixelplay.data.model.ChartPreviewTrack
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.RecommendationAuthState
import com.theveloper.pixelplay.data.model.RecommendationPage
import com.theveloper.pixelplay.data.model.RecommendationSection
import com.theveloper.pixelplay.data.model.RecommendationSectionKind
import com.theveloper.pixelplay.data.model.RecommendationSongItem
import com.theveloper.pixelplay.data.model.RemoteChartReference
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.model.TransientOnlineSong
import io.mockk.every
import io.mockk.mockk
import java.io.File
import java.nio.file.Files
import org.junit.Test

class RecommendationCacheStoreTest {

    @Test
    fun writeAndRead_roundTripsSectionsSongsPlaylistsAndCharts() {
        val filesDir = Files.createTempDirectory("rec-cache-test").toFile()
        val context = mockk<Context> {
            every { this@mockk.filesDir } returns filesDir
        }
        val store = RecommendationCacheStore(context, Gson())

        val song = Song(
            id = "netease_1001",
            title = "Night Song",
            artist = "Artist A",
            artistId = 1L,
            artists = listOf(ArtistRef(id = 1L, name = "Artist A")),
            album = "Album A",
            albumId = 2L,
            path = "",
            contentUriString = "netease://1001",
            albumArtUriString = "https://example.com/art.jpg",
            duration = 210_000L,
            genre = "Pop",
            lyrics = null,
            isFavorite = false,
            trackNumber = 1,
            year = 2025,
            dateAdded = 123456L,
            mimeType = "audio/mpeg",
            bitrate = 320,
            sampleRate = 44100,
            neteaseId = 1001L
        )
        val page = RecommendationPage(
            platform = OnlineBrowsePlatform.NETEASE,
            authState = RecommendationAuthState.LOGGED_IN,
            sections = listOf(
                RecommendationSection(
                    id = "daily",
                    title = "每日推荐",
                    kind = RecommendationSectionKind.DAILY_SONGS,
                    items = listOf(RecommendationSongItem(TransientOnlineSong.from(song))),
                    hasMore = true
                ),
                RecommendationSection(
                    id = "playlists",
                    title = "推荐歌单",
                    kind = RecommendationSectionKind.RECOMMENDED_PLAYLISTS,
                    items = listOf(
                        RemotePlaylistReference(
                            platform = OnlineBrowsePlatform.NETEASE,
                            remoteId = "pl_1",
                            title = "Focus Mix",
                            subtitle = "Calm",
                            artworkUri = "https://example.com/pl.jpg",
                            songCount = 24
                        )
                    ),
                    hasMore = true
                ),
                RecommendationSection(
                    id = "charts",
                    title = "榜单",
                    kind = RecommendationSectionKind.CHART_ENTRY,
                    items = listOf(
                        RemoteChartReference(
                            platform = OnlineBrowsePlatform.NETEASE,
                            remoteId = "3778678",
                            title = "热歌榜",
                            artworkUri = "https://example.com/chart.jpg",
                            previewArtworkUris = listOf("https://example.com/p1.jpg"),
                            previewTracks = listOf(ChartPreviewTrack("Track 1", "Singer 1"))
                        )
                    ),
                    hasMore = false
                )
            ),
            fetchedAt = 999_000L
        )

        store.write(page)
        val restored = store.read(OnlineBrowsePlatform.NETEASE)

        assertThat(restored).isNotNull()
        assertThat(restored!!.page.platform).isEqualTo(OnlineBrowsePlatform.NETEASE)
        assertThat(restored.page.authState).isEqualTo(RecommendationAuthState.LOGGED_IN)
        assertThat(restored.page.fetchedAt).isEqualTo(999_000L)
        assertThat(restored.page.sections).hasSize(3)
        val restoredSong = restored.page.sections[0].items.first() as RecommendationSongItem
        assertThat(restoredSong.transientSong.song.contentUriString).isEqualTo("netease://1001")
        assertThat(restoredSong.transientSong.song.title).isEqualTo("Night Song")
        val restoredPlaylist = restored.page.sections[1].items.first() as RemotePlaylistReference
        assertThat(restoredPlaylist.songCount).isEqualTo(24)
        val restoredChart = restored.page.sections[2].items.first() as RemoteChartReference
        assertThat(restoredChart.previewTracks).containsExactly(ChartPreviewTrack("Track 1", "Singer 1"))
    }

    @Test
    fun read_returnsNullWhenCacheFileIsCorrupt() {
        val filesDir = Files.createTempDirectory("rec-cache-corrupt").toFile()
        val cacheDir = File(filesDir, "recommendation_cache").apply { mkdirs() }
        File(cacheDir, "qq.json").writeText("{not-valid-json")
        val context = mockk<Context> {
            every { this@mockk.filesDir } returns filesDir
        }
        val store = RecommendationCacheStore(context, Gson())

        assertThat(store.read(OnlineBrowsePlatform.QQ)).isNull()
    }
}
