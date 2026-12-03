package com.theveloper.pixelplay.data.recommendation

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import com.theveloper.pixelplay.data.model.ArtistRef
import com.theveloper.pixelplay.data.model.ChartPreviewTrack
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.RecommendationAuthState
import com.theveloper.pixelplay.data.model.RecommendationItem
import com.theveloper.pixelplay.data.model.RecommendationPage
import com.theveloper.pixelplay.data.model.RecommendationSection
import com.theveloper.pixelplay.data.model.RecommendationSectionKind
import com.theveloper.pixelplay.data.model.RecommendationSongItem
import com.theveloper.pixelplay.data.model.RemoteChartReference
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.model.TransientOnlineSong
import com.theveloper.pixelplay.data.plugin.PluginSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import timber.log.Timber

/** App-private recommendation cache. It contains DTOs only and never auth cookies. */
@Singleton
class RecommendationCacheStore @Inject constructor(
    @ApplicationContext context: Context,
    private val gson: Gson
) {
    private companion object {
        const val CACHE_SCHEMA_VERSION = 8
    }

    private val directory = File(context.filesDir, "recommendation_cache").apply { mkdirs() }
    private val type = object : TypeToken<CacheEnvelope>() {}.type

    fun read(platform: OnlineBrowsePlatform): CachedRecommendation? {
        val file = File(directory, "${platform.name.lowercase()}.json")
        if (!file.exists()) return null
        return runCatching {
            val envelope = gson.fromJson<CacheEnvelope?>(file.readText(), type)
                ?: error("Empty recommendation cache payload")
            envelope.toPage()
                .let { CachedRecommendation(it, file.lastModified()) }
        }.onFailure { error ->
            Timber.w(error, "Failed to read recommendation cache for %s", platform)
        }.getOrNull()
    }

    fun write(page: RecommendationPage) {
        val file = File(directory, "${page.platform.name.lowercase()}.json")
        runCatching {
            file.writeText(gson.toJson(CacheEnvelope.from(page)))
        }.onFailure { error ->
            Timber.w(error, "Failed to write recommendation cache for %s", page.platform)
        }
    }

    data class CachedRecommendation(val page: RecommendationPage, val storedAt: Long)

    private data class CacheEnvelope(
        @SerializedName("schemaVersion")
        val schemaVersion: Int = 0,
        @SerializedName("platform")
        val platform: String = "",
        @SerializedName("authState")
        val authState: String = "",
        @SerializedName("fetchedAt")
        val fetchedAt: Long = 0L,
        @SerializedName("sections")
        val sections: List<SectionDto>? = emptyList()
    ) {
        fun toPage(): RecommendationPage {
            check(schemaVersion == CACHE_SCHEMA_VERSION) { "Unsupported recommendation cache schema" }
            val browsePlatform = OnlineBrowsePlatform.valueOf(platform)
            return RecommendationPage(
                platform = browsePlatform,
                authState = runCatching { RecommendationAuthState.valueOf(authState) }
                    .getOrDefault(RecommendationAuthState.UNKNOWN),
                sections = sections.orEmpty().map { it.toModel(browsePlatform) },
                fetchedAt = fetchedAt
            )
        }

        companion object {
            fun from(page: RecommendationPage) = CacheEnvelope(
                schemaVersion = CACHE_SCHEMA_VERSION,
                platform = page.platform.name,
                authState = page.authState.name,
                fetchedAt = page.fetchedAt,
                sections = page.sections.map(SectionDto::from)
            )
        }
    }

    private data class SectionDto(
        @SerializedName("id")
        val id: String = "",
        @SerializedName("title")
        val title: String = "",
        @SerializedName("kind")
        val kind: String = "",
        @SerializedName("hasMore")
        val hasMore: Boolean = false,
        @SerializedName("items")
        val items: List<ItemDto>? = emptyList()
    ) {
        fun toModel(platform: OnlineBrowsePlatform) = RecommendationSection(
            id = id,
            title = title,
            kind = runCatching { RecommendationSectionKind.valueOf(kind) }
                .getOrDefault(RecommendationSectionKind.DAILY_SONGS),
            items = items.orEmpty().mapNotNull { it.toModel(platform) },
            hasMore = hasMore
        )

        companion object {
            fun from(section: RecommendationSection) = SectionDto(
                id = section.id,
                title = section.title,
                kind = section.kind.name,
                hasMore = section.hasMore,
                items = section.items.map(ItemDto::from)
            )
        }
    }

    private data class ItemDto(
        @SerializedName("type")
        val type: String = "",
        @SerializedName("remoteId")
        val remoteId: String? = null,
        @SerializedName("title")
        val title: String = "",
        @SerializedName("subtitle")
        val subtitle: String? = null,
        @SerializedName("artworkUri")
        val artworkUri: String? = null,
        @SerializedName("songSource")
        val songSource: String? = null,
        @SerializedName("songSourceId")
        val songSourceId: String? = null,
        @SerializedName("song")
        val song: SongDto? = null,
        @SerializedName("songCount")
        val songCount: Int = 0,
        @SerializedName("previewArtworkUris")
        val previewArtworkUris: List<String>? = emptyList(),
        @SerializedName("previewTrackTitles")
        val previewTrackTitles: List<String>? = emptyList(),
        @SerializedName("previewTrackArtists")
        val previewTrackArtists: List<String>? = emptyList()
    ) {
        fun toModel(platform: OnlineBrowsePlatform): RecommendationItem? = when (type) {
            "song" -> {
                val source = runCatching { PluginSource.valueOf(songSource.orEmpty()) }.getOrNull()
                    ?: return null
                val songValue = song?.toModel() ?: return null
                RecommendationSongItem(TransientOnlineSong.from(songValue))
            }
            "playlist" -> RemotePlaylistReference(
                platform = platform,
                remoteId = remoteId.orEmpty(),
                title = title,
                subtitle = subtitle,
                artworkUri = artworkUri,
                songCount = songCount
            )
            "chart" -> RemoteChartReference(
                platform = platform,
                remoteId = remoteId.orEmpty(),
                title = title,
                subtitle = subtitle,
                artworkUri = artworkUri,
                previewArtworkUris = previewArtworkUris.orEmpty(),
                previewTracks = previewTrackTitles.orEmpty()
                    .zip(previewTrackArtists.orEmpty())
                    .map { (t, a) ->
                        ChartPreviewTrack(title = t, artist = a)
                    }
            )
            else -> null
        }

        companion object {
            fun from(item: RecommendationItem) = when (item) {
                is RecommendationSongItem -> ItemDto(
                    type = "song",
                    title = item.title,
                    subtitle = item.subtitle,
                    artworkUri = item.artworkUri,
                    songSource = item.transientSong.source.name,
                    songSourceId = item.transientSong.sourceSongId,
                    song = SongDto.from(item.transientSong.song)
                )
                is RemotePlaylistReference -> ItemDto(
                    type = "playlist",
                    remoteId = item.remoteId,
                    title = item.title,
                    subtitle = item.subtitle,
                    artworkUri = item.artworkUri,
                    songCount = item.songCount
                )
                is RemoteChartReference -> ItemDto(
                    type = "chart",
                    remoteId = item.remoteId,
                    title = item.title,
                    subtitle = item.subtitle,
                    artworkUri = item.artworkUri,
                    previewArtworkUris = item.previewArtworkUris,
                    previewTrackTitles = item.previewTracks.map { it.title },
                    previewTrackArtists = item.previewTracks.map { it.artist }
                )
            }
        }
    }

    private data class SongDto(
        @SerializedName("id")
        val id: String = "",
        @SerializedName("title")
        val title: String = "",
        @SerializedName("artist")
        val artist: String = "",
        @SerializedName("artistId")
        val artistId: Long = 0L,
        @SerializedName("artists")
        val artists: List<ArtistRef>? = emptyList(),
        @SerializedName("album")
        val album: String = "",
        @SerializedName("albumId")
        val albumId: Long = 0L,
        @SerializedName("albumArtist")
        val albumArtist: String? = null,
        @SerializedName("contentUriString")
        val contentUriString: String = "",
        @SerializedName("albumArtUriString")
        val albumArtUriString: String? = null,
        @SerializedName("duration")
        val duration: Long = 0L,
        @SerializedName("genre")
        val genre: String? = null,
        @SerializedName("trackNumber")
        val trackNumber: Int = 0,
        @SerializedName("discNumber")
        val discNumber: Int? = null,
        @SerializedName("year")
        val year: Int = 0,
        @SerializedName("dateAdded")
        val dateAdded: Long = 0L,
        @SerializedName("mimeType")
        val mimeType: String? = null,
        @SerializedName("bitrate")
        val bitrate: Int? = null,
        @SerializedName("sampleRate")
        val sampleRate: Int? = null,
        @SerializedName("neteaseId")
        val neteaseId: Long? = null,
        @SerializedName("qqMusicMid")
        val qqMusicMid: String? = null
    ) {
        fun toModel() = Song(
            id, null, title, artist, artistId, artists.orEmpty(), album, albumId, albumArtist,
            "", contentUriString, albumArtUriString, duration, genre, null, false,
            trackNumber, discNumber, year, dateAdded, 0L, mimeType, bitrate, sampleRate,
            neteaseId, qqMusicMid
        )

        companion object {
            fun from(song: Song) = SongDto(
                song.id, song.title, song.artist, song.artistId, song.artists,
                song.album, song.albumId, song.albumArtist, song.contentUriString,
                song.albumArtUriString, song.duration, song.genre, song.trackNumber,
                song.discNumber, song.year, song.dateAdded, song.mimeType, song.bitrate,
                song.sampleRate, song.neteaseId, song.qqMusicMid
            )
        }
    }
}
