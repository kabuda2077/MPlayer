package com.theveloper.pixelplay.data.model

import com.google.common.truth.Truth.assertThat
import com.theveloper.pixelplay.data.plugin.PluginSource
import org.junit.Test

class OnlineSongMapperTest {
    @Test
    fun toTransient_buildsCanonicalSourceIdentityAndNormalizesArtwork() {
        val transient = OnlineSongMapper.toTransient(
            source = PluginSource.QQ_MUSIC,
            sourceSongId = "song-mid",
            title = "Song",
            artist = "Artist A / Artist B",
            artistNames = listOf("Artist A", "Artist B"),
            album = "Album",
            durationMs = 123_000,
            artworkUrl = "http://example.com/cover.jpg"
        )

        assertThat(transient.source).isEqualTo(PluginSource.QQ_MUSIC)
        assertThat(transient.sourceSongId).isEqualTo("song-mid")
        assertThat(transient.song.id).isEqualTo("qqmusic_song-mid")
        assertThat(transient.song.contentUriString).isEqualTo("qqmusic://song-mid")
        assertThat(transient.song.qqMusicMid).isEqualTo("song-mid")
        assertThat(transient.song.albumArtUriString).isEqualTo("https://example.com/cover.jpg")
        assertThat(transient.song.artists.map { it.name }).containsExactly("Artist A", "Artist B").inOrder()
    }

    @Test
    fun normalizeArtworkUrl_appendsNeteaseThumbnailParam() {
        val raw = "http://p1.music.126.net/abc/123.jpg"
        val normalized = OnlineSongMapper.normalizeArtworkUrl(raw)
        assertThat(normalized).isEqualTo("https://p1.music.126.net/abc/123.jpg?param=500y500")
    }

    @Test
    fun normalizeArtworkUrl_upgradesLegacy300NeteaseParam() {
        val raw = "https://p1.music.126.net/abc/123.jpg?param=300y300"
        val normalized = OnlineSongMapper.normalizeArtworkUrl(raw)
        assertThat(normalized).isEqualTo("https://p1.music.126.net/abc/123.jpg?param=500y500")
    }

    @Test
    fun normalizeArtworkUrl_preservesExistingNeteaseParam() {
        val raw = "https://p1.music.126.net/abc/123.jpg?param=640y640"
        val normalized = OnlineSongMapper.normalizeArtworkUrl(raw)
        assertThat(normalized).isEqualTo("https://p1.music.126.net/abc/123.jpg?param=640y640")
    }

    @Test
    fun normalizeArtworkUrl_normalizesQqArtworkTo500() {
        val rawLarge = "http://y.gtimg.cn/music/photo_new/T002R800x800M000123.jpg"
        val rawSmall = "https://y.qq.com/music/photo_new/T002R300x300M000123.jpg"
        assertThat(OnlineSongMapper.normalizeArtworkUrl(rawLarge))
            .isEqualTo("https://y.gtimg.cn/music/photo_new/T002R500x500M000123.jpg")
        assertThat(OnlineSongMapper.normalizeArtworkUrl(rawSmall))
            .isEqualTo("https://y.qq.com/music/photo_new/T002R500x500M000123.jpg")
    }

    @Test
    fun upgradeArtworkUrlForHero_upgradesNeteaseAndQqTo800() {
        assertThat(OnlineSongMapper.upgradeArtworkUrlForHero("https://p1.music.126.net/abc/123.jpg?param=500y500"))
            .isEqualTo("https://p1.music.126.net/abc/123.jpg?param=800y800")
        assertThat(OnlineSongMapper.upgradeArtworkUrlForHero("https://y.qq.com/music/photo_new/T002R500x500M000123.jpg"))
            .isEqualTo("https://y.qq.com/music/photo_new/T002R800x800M000123.jpg")
    }

    @Test
    fun normalizeAndUpgradeArtworkUrl_upgradesNeteaseImageView140Thumbnail() {
        val raw = "http://p1.music.126.net/abc/123.jpg?imageView=1&thumbnail=800y800&enlarge=1%7CimageView=1&thumbnail=140y140&"
        assertThat(OnlineSongMapper.normalizeArtworkUrl(raw))
            .isEqualTo("https://p1.music.126.net/abc/123.jpg?imageView=1&thumbnail=800y800&enlarge=1%7CimageView=1&thumbnail=500y500&")
        assertThat(OnlineSongMapper.upgradeArtworkUrlForHero(raw))
            .isEqualTo("https://p1.music.126.net/abc/123.jpg?imageView=1&thumbnail=800y800&enlarge=1%7CimageView=1&thumbnail=800y800&")
    }

    @Test
    fun normalizeAndUpgradeArtworkUrl_upgradesQqMusicCover300To600() {
        val raw = "http://qpic.y.qq.com/music_cover/abc123/300?n=1"
        assertThat(OnlineSongMapper.normalizeArtworkUrl(raw))
            .isEqualTo("https://qpic.y.qq.com/music_cover/abc123/600?n=1")
        assertThat(OnlineSongMapper.upgradeArtworkUrlForHero(raw))
            .isEqualTo("https://qpic.y.qq.com/music_cover/abc123/600?n=1")
    }
}
