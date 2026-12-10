package com.theveloper.pixelplay.data.model

import com.theveloper.pixelplay.data.plugin.PluginSource
import java.util.Locale

/** Builds transient online songs without leaking persistence rules into providers. */
object OnlineSongMapper {
    fun toTransient(
        source: PluginSource,
        sourceSongId: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long,
        artworkUrl: String? = null,
        mimeType: String? = "audio/mpeg",
        artistNames: List<String> = emptyList()
    ): TransientOnlineSong {
        val normalizedTitle = title.ifBlank { UNKNOWN_TITLE }
        val normalizedArtist = artist.ifBlank { UNKNOWN_ARTIST }
        val normalizedAlbum = album.ifBlank { UNKNOWN_ALBUM }
        val artists = artistNames
            .map(String::trim)
            .filter(String::isNotBlank)
            .distinct()
            .ifEmpty { listOf(normalizedArtist) }
            .mapIndexed { index, name -> ArtistRef(stableId(name), name, index == 0) }
        val song = Song(
            id = "${source.uriScheme}_$sourceSongId",
            title = normalizedTitle,
            artist = normalizedArtist,
            artistId = artists.first().id,
            artists = artists,
            album = normalizedAlbum,
            albumId = stableId("${source.name}:$normalizedAlbum"),
            path = "",
            contentUriString = "${source.uriScheme}://$sourceSongId",
            albumArtUriString = normalizeArtworkUrl(artworkUrl),
            duration = durationMs,
            mimeType = mimeType,
            bitrate = null,
            sampleRate = null,
            neteaseId = sourceSongId.toLongOrNull().takeIf { source == PluginSource.NETEASE },
            qqMusicMid = sourceSongId.takeIf { source == PluginSource.QQ_MUSIC }
        )
        return TransientOnlineSong.from(song)
    }

    fun normalizeArtworkUrl(value: String?): String? {
        val trimmed = value?.trim()?.takeIf(String::isNotBlank) ?: return null
        val https = if (trimmed.startsWith("http://", ignoreCase = true)) "https://${trimmed.substring(7)}" else trimmed
        if (https.contains("music.126.net")) {
            if (https.contains("watermark") || https.contains("imageView=")) {
                return "${https.substringBefore('?')}?param=500y500"
            }
            if (NETEASE_THUMBNAIL_REGEX.containsMatchIn(https)) {
                return NETEASE_THUMBNAIL_REGEX.replace(https) { match ->
                    val width = match.groupValues[1].toIntOrNull() ?: 0
                    if (width in 1 until 500) "thumbnail=500y500" else match.value
                }
            }
            if (NETEASE_PARAM_REGEX.containsMatchIn(https)) {
                return NETEASE_PARAM_REGEX.replace(https) { match ->
                    val width = match.groupValues[1].toIntOrNull() ?: 0
                    if (width in 1 until 500) "param=500y500" else match.value
                }
            }
            return if (https.contains("?")) "$https&param=500y500" else "$https?param=500y500"
        }
        if (https.contains("y.gtimg.cn") || https.contains("y.qq.com")) {
            if (https.contains("R800x800")) return https.replace("R800x800", "R500x500")
            if (https.contains("R300x300")) return https.replace("R300x300", "R500x500")
            if (https.contains("music_cover/") && QQ_MUSIC_COVER_300_REGEX.containsMatchIn(https)) {
                return QQ_MUSIC_COVER_300_REGEX.replace(https, "/600$1")
            }
        }
        return https
    }

    fun upgradeArtworkUrlForHero(value: String?): String? {
        val trimmed = value?.trim()?.takeIf(String::isNotBlank) ?: return null
        val https = if (trimmed.startsWith("http://", ignoreCase = true)) "https://${trimmed.substring(7)}" else trimmed
        if (https.contains("music.126.net")) {
            if (https.contains("watermark") || https.contains("imageView=")) {
                return "${https.substringBefore('?')}?param=800y800"
            }
            if (NETEASE_THUMBNAIL_REGEX.containsMatchIn(https)) {
                return NETEASE_THUMBNAIL_REGEX.replace(https) { match ->
                    val width = match.groupValues[1].toIntOrNull() ?: 0
                    if (width in 1 until 800) "thumbnail=800y800" else match.value
                }
            }
            return if (NETEASE_PARAM_REGEX.containsMatchIn(https)) {
                https.replace(NETEASE_PARAM_REGEX, "param=800y800")
            } else {
                if (https.contains("?")) "$https&param=800y800" else "$https?param=800y800"
            }
        }
        if (https.contains("y.gtimg.cn") || https.contains("y.qq.com")) {
            if (https.contains("R300x300")) return https.replace("R300x300", "R800x800")
            if (https.contains("R500x500")) return https.replace("R500x500", "R800x800")
            if (https.contains("music_cover/") && QQ_MUSIC_COVER_300_REGEX.containsMatchIn(https)) {
                return QQ_MUSIC_COVER_300_REGEX.replace(https, "/600$1")
            }
        }
        return https
    }

    private fun stableId(value: String): Long =
        -kotlin.math.abs(value.lowercase(Locale.ROOT).hashCode().toLong()).coerceAtLeast(1L)

    private val NETEASE_PARAM_REGEX = Regex("""param=(\d+)y(\d+)""")
    private val NETEASE_THUMBNAIL_REGEX = Regex("""thumbnail=(\d+)y(\d+)""")
    private val QQ_MUSIC_COVER_300_REGEX = Regex("""/300(\?|$)""")
    private const val UNKNOWN_TITLE = "Unknown Title"
    private const val UNKNOWN_ARTIST = "Unknown Artist"
    private const val UNKNOWN_ALBUM = "Unknown Album"
}
