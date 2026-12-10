package com.theveloper.pixelplay.presentation.library

import androidx.annotation.StringRes
import com.theveloper.pixelplay.R
import com.theveloper.pixelplay.data.model.SortOption
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/**
 * Stable identifiers for each library tab. The [stableKey] value is persisted so it must not
 * change between app versions.
 */
enum class LibraryTabId(
    val stableKey: String,
    val label: String,
    @StringRes val labelRes: Int,
    val sortOptions: List<SortOption>
) {
    Songs(
        stableKey = "SONGS",
        label = "SONGS",
        labelRes = R.string.library_tab_songs,
        sortOptions = listOf(
            SortOption.SongTitleAZ,
            SortOption.SongTitleZA,
            SortOption.SongDateAdded,
            SortOption.SongDateAddedAsc,
            SortOption.SongDuration,
            SortOption.SongDurationAsc
        )
    ),
    Albums(
        stableKey = "ALBUMS",
        label = "ALBUMS",
        labelRes = R.string.library_tab_albums,
        sortOptions = listOf(
            SortOption.AlbumTitleAZ,
            SortOption.AlbumTitleZA,
            SortOption.AlbumReleaseYear,
            SortOption.AlbumReleaseYearAsc,
            SortOption.AlbumDateAdded,
            SortOption.AlbumDateAddedAsc,
            SortOption.AlbumSizeDesc,
            SortOption.AlbumSizeAsc
        )
    ),
    Artists(
        stableKey = "ARTIST",
        label = "ARTIST",
        labelRes = R.string.library_tab_artists,
        sortOptions = listOf(
            SortOption.ArtistNameAZ,
            SortOption.ArtistNameZA,
            SortOption.ArtistDateAdded,
            SortOption.ArtistDateAddedAsc,
            SortOption.ArtistNumSongsDesc,
            SortOption.ArtistNumSongsAsc
        )
    ),
    Playlists(
        stableKey = "PLAYLISTS",
        label = "PLAYLISTS",
        labelRes = R.string.library_tab_playlists,
        sortOptions = listOf(
            SortOption.PlaylistNameAZ,
            SortOption.PlaylistNameZA,
            SortOption.PlaylistDateCreated,
            SortOption.PlaylistDateCreatedAsc
        )
    ),
    Folders(
        stableKey = "FOLDERS",
        label = "FOLDERS",
        labelRes = R.string.library_tab_folders,
        sortOptions = listOf(
            SortOption.FolderNameAZ,
            SortOption.FolderNameZA,
            SortOption.FolderSongCountAsc,
            SortOption.FolderSongCountDesc,
            SortOption.FolderSubdirCountAsc,
            SortOption.FolderSubdirCountDesc
        )
    ),
    Liked(
        stableKey = "LIKED",
        label = "LIKED",
        labelRes = R.string.library_tab_liked,
        sortOptions = listOf(
            SortOption.LikedSongTitleAZ,
            SortOption.LikedSongTitleZA,
            SortOption.LikedSongDateAdded,
            SortOption.LikedSongDateAddedAsc,
            SortOption.LikedSongDuration,
            SortOption.LikedSongDurationAsc
        )
    );

    companion object {
        val defaultOrder: List<LibraryTabId> = listOf(
            Playlists,
            Liked,
            Artists,
            Songs,
            Albums,
            Folders
        )

        fun fromStableKey(key: String): LibraryTabId? = entries.firstOrNull { it.stableKey == key }
    }
}

internal fun decodeLibraryTabOrder(orderJson: String?): List<LibraryTabId> {
    val storedKeys = orderJson?.let {
        runCatching { Json.decodeFromString<List<String>>(it) }.getOrNull()
    } ?: emptyList()

    val ordered = LinkedHashSet<LibraryTabId>()
    storedKeys.mapNotNull { LibraryTabId.fromStableKey(it) }.forEach { ordered.add(it) }
    LibraryTabId.defaultOrder.forEach { ordered.add(it) }
    return ordered.toList()
}
