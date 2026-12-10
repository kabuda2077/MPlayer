package com.theveloper.pixelplay.data.recommendation

import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.model.RemotePlaylistReference
import java.util.LinkedHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Application-scoped in-memory cache for Explore Category playlists so navigating
 * back and forth between categories opens instantaneously without re-fetching.
 */
@Singleton
class OnlineCategoryCache @Inject constructor() {

    data class Entry(
        val playlists: List<RemotePlaylistReference>,
        val page: Int,
        val canLoadMore: Boolean,
        val cachedAtMs: Long
    )

    private data class Key(
        val categoryKey: String,
        val platform: OnlineBrowsePlatform
    )

    private val lock = Any()
    private val entries = object : LinkedHashMap<Key, Entry>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, Entry>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    fun get(
        categoryKey: String,
        platform: OnlineBrowsePlatform,
        nowMs: Long = System.currentTimeMillis()
    ): Entry? = synchronized(lock) {
        val key = Key(categoryKey, platform)
        val entry = entries[key] ?: return null
        if (nowMs - entry.cachedAtMs > TTL_MS) {
            entries.remove(key)
            return null
        }
        entry
    }

    fun put(
        categoryKey: String,
        platform: OnlineBrowsePlatform,
        playlists: List<RemotePlaylistReference>,
        page: Int,
        canLoadMore: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ) = synchronized(lock) {
        entries[Key(categoryKey, platform)] = Entry(
            playlists = playlists,
            page = page,
            canLoadMore = canLoadMore,
            cachedAtMs = nowMs
        )
    }

    companion object {
        private const val MAX_ENTRIES = 64
        const val TTL_MS = 30 * 60 * 1000L // 30 minutes
    }
}
