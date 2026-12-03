@file:Suppress("DEPRECATION")
package com.theveloper.pixelplay.data.qqmusic

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import android.util.Base64
import com.theveloper.pixelplay.data.database.QqMusicDao
import com.theveloper.pixelplay.data.database.QqMusicPlaylistEntity
import com.theveloper.pixelplay.data.database.QqMusicSongEntity
import com.theveloper.pixelplay.data.database.toSong
import com.theveloper.pixelplay.data.network.qqmusic.QqMusicApiService
import com.theveloper.pixelplay.data.preferences.PlaylistPreferencesRepository
import com.theveloper.pixelplay.data.repository.CloudLibraryProjector
import com.theveloper.pixelplay.data.repository.OnlineLibraryIds
import com.theveloper.pixelplay.data.stream.BulkSyncResult
import com.theveloper.pixelplay.data.stream.CloudMusicUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Suppress("DEPRECATION")
@Singleton
class QqMusicRepository @Inject constructor(
    private val api: QqMusicApiService,
    private val dao: QqMusicDao,
    private val cloudLibraryProjector: CloudLibraryProjector,
    private val playlistPreferencesRepository: PlaylistPreferencesRepository,
    @ApplicationContext private val context: Context
) {
    data class AuthBackupSnapshot(
        val cookieJson: String? = null,
        val nickname: String? = null,
        val avatarUrl: String? = null
    )

    private companion object {
        private const val QQ_MUSIC_PARENT_DIRECTORY = "/Cloud/QQMusic"
        private const val QQ_MUSIC_GENRE = "QQ Music"
        private const val QQ_MUSIC_PLAYLIST_PREFIX = "qqmusic_playlist:"
        private const val QQ_USER_PLAYLIST_PAGE_SIZE = 100
        private const val QQ_PLAYLIST_SONG_PAGE_SIZE = 1000
        private const val QQ_MAX_PLAYLIST_PAGES = 200
    }

    data class BulkSyncResult(
        val playlistCount: Int,
        val syncedSongCount: Int,
        val failedPlaylistCount: Int
    )

    private val prefs: SharedPreferences by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.theveloper.pixelplay.data.stream.EncryptedPrefsFactory.create(context, "qqmusic_prefs")
    }

    private val syncMutex = Mutex()

    private val _isLoggedInFlow = MutableStateFlow(false)
    val isLoggedInFlow: StateFlow<Boolean> = _isLoggedInFlow.asStateFlow()

    @Volatile
    private var authInitialized = false
    private val authInitLock = Any()

    fun ensureAuthInitialized() {
        if (authInitialized) return
        synchronized(authInitLock) {
            if (authInitialized) return
            initFromSavedCookies()
            _isLoggedInFlow.value = api.hasLogin()
            authInitialized = true
        }
    }

    val isLoggedIn: Boolean
        get() {
            ensureAuthInitialized()
            return api.hasLogin()
        }

    val userNickname: String?
        get() {
            ensureAuthInitialized()
            return prefs.getString("qqmusic_nickname", null)
        }

    val userAvatarUrl: String?
        get() {
            ensureAuthInitialized()
            return prefs.getString("qqmusic_avatar_url", null)
        }

    fun exportAuthBackupSnapshot(): AuthBackupSnapshot? {
        ensureAuthInitialized()
        val cookieJson = prefs.getString("qqmusic_cookies", null)
        val nickname = prefs.getString("qqmusic_nickname", null)
        val avatarUrl = prefs.getString("qqmusic_avatar_url", null)
        if (cookieJson.isNullOrBlank() && nickname.isNullOrBlank() && avatarUrl.isNullOrBlank()) {
            return null
        }
        return AuthBackupSnapshot(
            cookieJson = cookieJson,
            nickname = nickname,
            avatarUrl = avatarUrl
        )
    }

    fun restoreAuthBackupSnapshot(snapshot: AuthBackupSnapshot?) {
        authInitialized = true
        api.logout()
        prefs.edit().clear().apply()
        if (snapshot == null) {
            _isLoggedInFlow.value = false
            return
        }

        prefs.edit().apply {
            snapshot.cookieJson?.takeIf { it.isNotBlank() }?.let { putString("qqmusic_cookies", it) }
            snapshot.nickname?.takeIf { it.isNotBlank() }?.let { putString("qqmusic_nickname", it) }
            snapshot.avatarUrl?.takeIf { it.isNotBlank() }?.let { putString("qqmusic_avatar_url", it) }
        }.apply()

        initFromSavedCookies()
        _isLoggedInFlow.value = api.hasLogin()
    }

    fun getPlaylists(): Flow<List<QqMusicPlaylistEntity>> = dao.getAllPlaylists()

    fun initFromSavedCookies() {
        val cookieJson = prefs.getString("qqmusic_cookies", null) ?: return
        runCatching {
            val map = jsonToMap(cookieJson)
            if (map.isNotEmpty()) {
                api.setPersistedCookies(map)
            }
        }.onFailure {
            Timber.w(it, "Failed to restore QQ Music cookies")
        }
    }

    suspend fun loginWithCookies(cookieJson: String): Result<String> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val cookies = jsonToMap(cookieJson)
                if (cookies.isEmpty()) {
                    throw IllegalStateException("No cookies captured")
                }

                // Validate in-memory first; only persist to prefs after verification succeeds.
                api.setPersistedCookies(cookies)
                try {
                    if (!api.hasLogin()) {
                        throw IllegalStateException("QQ Music login cookie not detected")
                    }

                    val createdPlaylistsRaw = api.getUserCreatedPlaylists(start = 0, size = 1)
                    if (createdPlaylistsRaw.isBlank()) {
                        throw IllegalStateException("Empty verification response from QQ Music")
                    }
                    val json = JSONObject(createdPlaylistsRaw)
                    val code = json.optInt("code", -1)
                    if (code != 0) {
                        throw IllegalStateException("QQ Music login verification failed (code=$code)")
                    }

                    val data = json.optJSONObject("data")
                    val hostname = data?.optString("hostname")?.takeIf { it.isNotBlank() }
                    val nickname = hostname ?: "QQ Music User"
                    val avatarUrl = api.getUserAvatarUrl()

                    prefs.edit()
                        .putString("qqmusic_cookies", cookieJson)
                        .putString("qqmusic_nickname", nickname)
                        .putString("qqmusic_avatar_url", avatarUrl)
                        .apply()

                    authInitialized = true
                    _isLoggedInFlow.value = true
                    nickname
                } catch (e: Exception) {
                    api.logout()
                    throw e
                }
            }
        }
    }


    suspend fun logout() = withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
        syncMutex.withLock {
            api.logout()
            prefs.edit().clear().apply()
            clearWebViewSessionQuietly()

            // Delete all QQ Music playlists from the database
            val playlistsToDelete = dao.getAllPlaylistsList()
            playlistsToDelete.forEach { playlist ->
                dao.deleteSongsByPlaylist(playlist.id)
                dao.deletePlaylist(playlist.id)
                deleteAppPlaylistForQqMusicPlaylist(playlist.id)
            }

            cloudLibraryProjector.removeUnretainedQqMusicSongs()
            _isLoggedInFlow.value = false
        }
    }

    private fun clearWebViewSessionQuietly() {
        runCatching {
            android.webkit.CookieManager.getInstance().apply {
                removeAllCookies(null)
                flush()
            }
            android.webkit.WebStorage.getInstance().deleteAllData()
        }
    }

    suspend fun deletePlaylistById(playlistId: Long) {
        withContext(Dispatchers.IO) {
            dao.deleteSongsByPlaylist(playlistId)
            dao.deletePlaylist(playlistId)
            deleteAppPlaylistForQqMusicPlaylist(playlistId)
            syncUnifiedLibrarySongsFromQqMusic()
        }
    }

    // ─── Content Sync ──────────────────────────────────────────────────

    enum class PlaylistSyncType {
        CREATED,    // 我创建的歌单
        COLLECTED,  // 我收藏的歌单
        ALL         // 全部
    }

    suspend fun syncUserPlaylists(syncType: PlaylistSyncType = PlaylistSyncType.ALL): Result<List<QqMusicPlaylistEntity>> =
        syncMutex.withLock {
            syncUserPlaylistsUnlocked(syncType)
        }

    private suspend fun syncUserPlaylistsUnlocked(syncType: PlaylistSyncType = PlaylistSyncType.ALL): Result<List<QqMusicPlaylistEntity>> {
        Timber.d("syncUserPlaylists called, isLoggedIn=$isLoggedIn")
        if (!isLoggedIn) {
            Timber.w("syncUserPlaylists: Not logged in, aborting")
            return Result.failure(Exception("Not logged in"))
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val entitiesById = LinkedHashMap<Long, QqMusicPlaylistEntity>()
                var start = 0
                var page = 0

                // First, fetch user created playlists
                if (syncType == PlaylistSyncType.CREATED || syncType == PlaylistSyncType.ALL) {
                    Timber.d("syncUserPlaylists: fetching user created playlists")
                    var createdStart = 0
                    var createdPage = 0
                    while (true) {
                        val raw = api.getUserCreatedPlaylists(start = createdStart, size = QQ_USER_PLAYLIST_PAGE_SIZE)
                        Timber.d("syncUserPlaylists: created page=$createdPage start=$createdStart response length=${raw.length}")
                        val root = JSONObject(raw)
                        val code = root.optInt("code", -1)
                        if (code != 0) {
                            Timber.w("getUserCreatedPlaylists API error: code=$code page=$createdPage")
                            if (createdPage == 0) {
                                if (isQqSessionExpiredCode(code)) {
                                    throw IllegalStateException("QQ 音乐登录态已过期，请重新登录 (code=$code)")
                                }
                                throw IllegalStateException("QQ Music created playlists API error (code=$code)")
                            }
                            break
                        }

                        val data = root.optJSONObject("data") ?: break
                        val disslist = data.optJSONArray("disslist") ?: break
                        val fetchedCount = disslist.length()
                        if (fetchedCount == 0) break

                        var newInPage = 0
                        for (i in 0 until fetchedCount) {
                            val pl = disslist.optJSONObject(i) ?: continue
                            val songCount = pl.optInt("song_cnt", 0)
                            if (songCount == 0) continue
                            val id = pl.optLong("tid", 0L)
                            if (id <= 0L) continue
                            val name = pl.optString("diss_name", "")
                            if (name.isBlank()) continue
                            val previous = entitiesById.put(
                                id,
                                QqMusicPlaylistEntity(
                                    id = id,
                                    name = name,
                                    coverUrl = pl.optString("diss_cover", ""),
                                    songCount = songCount,
                                    lastSyncTime = System.currentTimeMillis()
                                )
                            )
                            if (previous == null) newInPage += 1
                        }

                        createdStart += fetchedCount
                        val total = data.optInt("total_cnt", -1)
                        val reachedTotal = total > 0 && createdStart >= total
                        val hasLikelyMore = fetchedCount >= QQ_USER_PLAYLIST_PAGE_SIZE

                        if (reachedTotal || !hasLikelyMore) break
                        if (newInPage == 0 && createdPage > 0) {
                            Timber.w("syncUserPlaylists: created playlists pagination returned no new items at page=$createdPage, stopping")
                            break
                        }

                        createdPage += 1
                        if (createdPage >= QQ_MAX_PLAYLIST_PAGES) {
                            Timber.w("syncUserPlaylists: reached max page guard for created playlists, stopping")
                            break
                        }
                    }
                }

                // Then, fetch collected playlists
                if (syncType == PlaylistSyncType.COLLECTED || syncType == PlaylistSyncType.ALL) {
                    Timber.d("syncUserPlaylists: fetching collected playlists")
                    while (true) {
                        val raw = api.getUserPlaylists(start = start, count = QQ_USER_PLAYLIST_PAGE_SIZE)
                        Timber.d("syncUserPlaylists: page=$page start=$start response length=${raw.length}")
                        val root = JSONObject(raw)
                        val code = root.optInt("code", -1)
                        if (code != 0) {
                            if (isQqSessionExpiredCode(code)) {
                                throw IllegalStateException("QQ 音乐登录态已过期，请重新登录 (code=$code)")
                            }
                            throw Exception("QQ Music API Error: code=$code. Check your login.")
                        }

                        val data = root.optJSONObject("data") ?: break
                        val cdlist = data.optJSONArray("cdlist") ?: break
                        val fetchedCount = cdlist.length()
                        if (fetchedCount == 0) break

                        var newInPage = 0
                        for (i in 0 until fetchedCount) {
                            val pl = cdlist.optJSONObject(i) ?: continue
                            val songCount = pl.optInt("songnum", 0)
                            if (songCount == 0) continue
                            val id = pl.optLong("dissid", 0L)
                            if (id <= 0L) continue
                            val name = decodeBase64IfNeeded(pl.optString("dissname", ""))
                            if (name.isBlank()) continue
                            val previous = entitiesById.put(
                                id,
                                QqMusicPlaylistEntity(
                                    id = id,
                                    name = name,
                                    coverUrl = pl.optString("logo", ""),
                                    songCount = songCount,
                                    lastSyncTime = System.currentTimeMillis()
                                )
                            )
                            if (previous == null) newInPage += 1
                        }

                        start += fetchedCount

                        val totalCandidates = listOf(
                            data.optInt("total", -1),
                            data.optInt("dissnum", -1),
                            data.optInt("totaldissnum", -1),
                            data.optInt("cdnum", -1),
                            data.optInt("dirnum", -1)
                        )
                        val total = totalCandidates.firstOrNull { it > 0 } ?: -1
                        val reachedTotal = total > 0 && start >= total
                        val hasLikelyMore = fetchedCount >= QQ_USER_PLAYLIST_PAGE_SIZE

                        if (reachedTotal || !hasLikelyMore) break
                        if (newInPage == 0 && page > 0) {
                            Timber.w("syncUserPlaylists: pagination returned no new playlists at page=$page, stopping")
                            break
                        }

                        page += 1
                        if (page >= QQ_MAX_PLAYLIST_PAGES) {
                            Timber.w("syncUserPlaylists: reached max page guard ($QQ_MAX_PLAYLIST_PAGES), stopping pagination")
                            break
                        }
                    }
                }

                val entities = entitiesById.values.toList()

                val stalePlaylists = if (syncType == PlaylistSyncType.ALL) {
                    val localPlaylists = dao.getAllPlaylistsList()
                    val remoteIds = entities.map { it.id }.toSet()
                    localPlaylists.filter { it.id !in remoteIds }
                } else {
                    emptyList()
                }

                stalePlaylists.forEach { stale ->
                    dao.deleteSongsByPlaylist(stale.id)
                    dao.deletePlaylist(stale.id)
                    deleteAppPlaylistForQqMusicPlaylist(stale.id)
                }

                entities.forEach { dao.insertPlaylist(it) }

                if (stalePlaylists.isNotEmpty()) {
                    syncUnifiedLibrarySongsFromQqMusic()
                }

                entities
            }
        }
    }

    suspend fun syncPlaylistSongs(
        playlistId: Long,
        syncUnifiedLibrary: Boolean = true
    ): Result<Int> = syncMutex.withLock {
        syncPlaylistSongsUnlocked(playlistId, syncUnifiedLibrary)
    }

    private suspend fun syncPlaylistSongsUnlocked(
        playlistId: Long,
        syncUnifiedLibrary: Boolean = true
    ): Result<Int> {
        return withContext(Dispatchers.IO) {
            runCatching {
                val entitiesById = LinkedHashMap<String, QqMusicSongEntity>()
                var songBegin = 0
                var page = 0
                var expectedSongCount = -1

                while (true) {
                    val raw = api.getPlaylistDetail(
                        playlistId = playlistId,
                        songBegin = songBegin,
                        songNum = QQ_PLAYLIST_SONG_PAGE_SIZE
                    )
                    val root = JSONObject(raw)

                    val code = root.optInt("code", -1)
                    if (code != 0) {
                        if (isQqSessionExpiredCode(code)) {
                            throw IllegalStateException("QQ 音乐登录态已过期，请重新登录 (code=$code)")
                        }
                        throw Exception("API error code=$code")
                    }

                    val (songlist, totalSongs) = extractPlaylistSongsPage(root)
                        ?: throw Exception("Unexpected QQ playlist detail schema")
                    val fetchedCount = songlist.length()
                    if (fetchedCount == 0) break

                    if (expectedSongCount < 0 && totalSongs > 0) {
                        expectedSongCount = totalSongs
                    }

                    var newInPage = 0
                    for (i in 0 until fetchedCount) {
                        val track = songlist.optJSONObject(i) ?: continue
                        val entity = parseTrackToEntity(track, playlistId)
                        if (entity.songMid.isBlank()) continue
                        val previous = entitiesById.put(entity.id, entity)
                        if (previous == null) newInPage += 1
                    }

                    songBegin += fetchedCount
                    val reachedExpected = expectedSongCount > 0 && songBegin >= expectedSongCount
                    val hasLikelyMore = fetchedCount >= QQ_PLAYLIST_SONG_PAGE_SIZE

                    if (reachedExpected || !hasLikelyMore) break
                    if (newInPage == 0) {
                        Timber.w("syncPlaylistSongs: pagination returned no new songs for playlistId=$playlistId at page=$page, stopping")
                        break
                    }

                    page += 1
                    if (page >= QQ_MAX_PLAYLIST_PAGES) {
                        Timber.w("syncPlaylistSongs: reached max page guard ($QQ_MAX_PLAYLIST_PAGES) for playlistId=$playlistId")
                        break
                    }
                }

                val entities = entitiesById.values.toList()
                if (expectedSongCount > 0 && entities.size < expectedSongCount) {
                    Timber.w(
                        "syncPlaylistSongs: playlistId=$playlistId expected=$expectedSongCount synced=${entities.size} (API may still be limiting)"
                    )
                }

                dao.replacePlaylistSongs(playlistId, entities)

                val playlistName = entities.firstOrNull()?.let { "QQ Music Playlist" } ?: "Playlist $playlistId"
                val name = dao.getAllPlaylistsList().find { it.id == playlistId }?.name ?: playlistName
                updateAppPlaylistForQqMusicPlaylist(playlistId, name, entities)

                if (syncUnifiedLibrary) {
                    syncUnifiedLibrarySongsFromQqMusic()
                }

                Timber.d("Synced ${entities.size} songs for QQ Music playlist $playlistId")
                entities.size
            }
        }
    }

    suspend fun syncAllPlaylistsAndSongs(syncType: PlaylistSyncType = PlaylistSyncType.ALL): Result<BulkSyncResult> =
        syncMutex.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    val playlistResult = syncUserPlaylistsUnlocked(syncType).getOrThrow()
                    if (playlistResult.isEmpty()) {
                        return@runCatching BulkSyncResult(0, 0, 0)
                    }

                    var syncedSongCount = 0
                    var failedPlaylistCount = 0

                    playlistResult.forEach { playlist ->
                        val songSyncResult = syncPlaylistSongsUnlocked(playlist.id, syncUnifiedLibrary = false)
                        songSyncResult.fold(
                            onSuccess = { count -> syncedSongCount += count },
                            onFailure = {
                                failedPlaylistCount += 1
                                Timber.w(it, "Failed syncing QQ playlist ${playlist.id}")
                            }
                        )
                    }

                    syncUnifiedLibrarySongsFromQqMusic()

                    BulkSyncResult(
                        playlistCount = playlistResult.size,
                        syncedSongCount = syncedSongCount,
                        failedPlaylistCount = failedPlaylistCount
                    )
                }
            }
        }

    private fun isQqSessionExpiredCode(code: Int): Boolean {
        return code == 1000 || code == 401 || code == -10001 || code == 104003
    }

    private fun parseTrackToEntity(track: JSONObject, playlistId: Long): QqMusicSongEntity {
        // Handle both older and newer field names
        val mid = track.optString("songmid", track.optString("mid", ""))
        val title = decodeBase64IfNeeded(track.optString("songname", track.optString("title", "Unknown")))
        
        val singerArray = track.optJSONArray("singer")
        val artist = if (singerArray != null && singerArray.length() > 0) {
            val names = mutableListOf<String>()
            for (i in 0 until singerArray.length()) {
                names.add(decodeBase64IfNeeded(singerArray.optJSONObject(i)?.optString("name", "") ?: ""))
            }
            names.filter { it.isNotBlank() }.joinToString(", ")
        } else {
            "Unknown Artist"
        }

        val album = decodeBase64IfNeeded(track.optString("albumname", track.optJSONObject("album")?.optString("name", "") ?: ""))
        val albumMid = track.optString("albummid", track.optJSONObject("album")?.optString("mid", "") ?: "")
        val duration = track.optLong("interval", 0) * 1000L  // Convert to milliseconds

        return QqMusicSongEntity(
            id = "${playlistId}_$mid",
            songMid = mid,
            songId = extractNumericSongId(track),
            playlistId = playlistId,
            title = title,
            artist = artist,
            album = album,
            albumMid = albumMid,
            duration = duration,
            albumArtUrl = if (albumMid.isNotBlank()) {
                "https://y.qq.com/music/photo_new/T002R500x500M000$albumMid.jpg"
            } else null,
            mimeType = "audio/mpeg",
            bitrate = null,
            dateAdded = System.currentTimeMillis()
        )
    }

    private fun extractNumericSongId(track: JSONObject): Long? {
        val directKeys = listOf("songid", "songID", "id")
        directKeys.forEach { key ->
            track.optLong(key, 0L).takeIf { it > 0L }?.let { return it }
            track.optString(key).toLongOrNull()?.takeIf { it > 0L }?.let { return it }
        }

        val nestedSong = track.optJSONObject("song")
        if (nestedSong != null) {
            directKeys.forEach { key ->
                nestedSong.optLong(key, 0L).takeIf { it > 0L }?.let { return it }
                nestedSong.optString(key).toLongOrNull()?.takeIf { it > 0L }?.let { return it }
            }
        }

        return null
    }

    /**
     * Decode Base64-encoded string only when it is unambiguously Base64-encoded UTF-8
     * (never corrupting plain English/ASCII titles like "Love", "Coldplay", or "1989").
     */
    internal fun decodeBase64IfNeeded(input: String): String =
        decodeQqFieldBase64IfNeeded(input)

    private fun extractPlaylistSongsPage(root: JSONObject): Pair<org.json.JSONArray, Int>? {
        // Primary musicu.fcg RPC envelope: { code: 0, request: { code: 0, data: { songlist: [...], dirinfo: { songnum: N } } } }
        val requestObj = root.optJSONObject("request")
        val requestData = requestObj?.optJSONObject("data")
        val rpcSongList = requestData?.optJSONArray("songlist")
        if (rpcSongList != null) {
            val dirInfo = requestData.optJSONObject("dirinfo")
            val total = dirInfo?.optInt("songnum", dirInfo.optInt("total_song_num", -1))
                ?: requestData.optInt("total_song_num", -1)
            return rpcSongList to total
        }

        // Legacy fcg-bin envelope: { code: 0, cdlist: [{ songlist: [...], songnum: N }] }
        val cdlist = root.optJSONArray("cdlist") ?: return null
        val firstCd = cdlist.optJSONObject(0) ?: return null
        val legacySongList = firstCd.optJSONArray("songlist") ?: return null
        val total = firstCd.optInt("songnum", firstCd.optInt("total_song_num", -1))
        return legacySongList to total
    }

    private fun jsonToMap(json: String): Map<String, String> =
        CloudMusicUtils.jsonToMap(json)

    // ─── Unified Library Sync ──────────────────────────────────────────

    private suspend fun syncUnifiedLibrarySongsFromQqMusic() =
        cloudLibraryProjector.projectQqMusic()

    // ─── App Playlist Management ────────────────────────────────────────

    private suspend fun getAppPlaylistIdForQqMusic(qqPlaylistId: Long): String {
        return "$QQ_MUSIC_PLAYLIST_PREFIX$qqPlaylistId"
    }

    private suspend fun updateAppPlaylistForQqMusicPlaylist(
        qqPlaylistId: Long,
        playlistName: String,
        qqEntities: List<QqMusicSongEntity>
    ) {
        try {
            val unifiedSongIds = qqEntities.map { entity ->
                OnlineLibraryIds.qqSong(entity.songMid).toString()
            }

            val appPlaylistId = getAppPlaylistIdForQqMusic(qqPlaylistId)
            val allPlaylists = playlistPreferencesRepository.userPlaylistsFlow
            val existingPlaylist = withContext(Dispatchers.IO) {
                allPlaylists.map { playlists ->
                    playlists.find { it.id == appPlaylistId }
                }.first()
            }

            if (existingPlaylist != null) {
                playlistPreferencesRepository.updatePlaylist(
                    existingPlaylist.copy(
                        name = playlistName,
                        songIds = unifiedSongIds,
                        lastModified = System.currentTimeMillis(),
                        source = "QQMUSIC"
                    )
                )
                Timber.d("Updated app playlist for QQ Music playlist $qqPlaylistId: $playlistName")
            } else {
                playlistPreferencesRepository.createPlaylist(
                    name = playlistName,
                    songIds = unifiedSongIds,
                    customId = appPlaylistId,
                    source = "QQMUSIC"
                )
                Timber.d("Created new app playlist for QQ Music playlist $qqPlaylistId: $playlistName")
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to update/create app playlist for QQ Music playlist $qqPlaylistId")
        }
    }

    private suspend fun deleteAppPlaylistForQqMusicPlaylist(qqPlaylistId: Long) {
        try {
            val appPlaylistId = getAppPlaylistIdForQqMusic(qqPlaylistId)
            playlistPreferencesRepository.deletePlaylist(appPlaylistId)
            Timber.d("Deleted app playlist for QQ Music playlist $qqPlaylistId")
        } catch (e: Exception) {
            Timber.w(e, "Failed to delete app playlist for QQ Music playlist $qqPlaylistId")
        }
    }
}

private val QQ_STRICT_BASE64_REGEX = Regex("^[A-Za-z0-9+/]+={0,2}$")

internal fun decodeQqFieldBase64IfNeeded(input: String): String {
    if (input.length < 4 || input.length % 4 != 0) return input
    if (!QQ_STRICT_BASE64_REGEX.matches(input)) return input

    val hasBase64Hint = input.endsWith('=') || input.contains('+') || input.contains('/')
    val decodedBytes = try {
        java.util.Base64.getDecoder().decode(input)
    } catch (_: Exception) {
        return input
    }
    if (decodedBytes.isEmpty()) return input

    val decodedText = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(decodedBytes))
            .toString()
    } catch (_: Exception) {
        return input
    }

    if (decodedText.isBlank()) return input
    if (decodedText.any { ch -> ch.isISOControl() && ch != '\t' && ch != '\n' && ch != '\r' }) {
        return input
    }
    val hasNonAscii = decodedText.any { it.code > 0x7F }
    // Plain ASCII words like "Love", "Coldplay", "1989", "HOME" decode to garbage or ASCII;
    // only accept decoded output if it produces genuine non-ASCII UTF-8 text or had explicit Base64 punctuation/padding.
    return if (hasNonAscii || hasBase64Hint) decodedText else input
}
