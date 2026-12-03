package com.theveloper.pixelplay.data.plugin

import com.theveloper.pixelplay.BuildConfig
import com.theveloper.pixelplay.data.database.MusicDao
import com.theveloper.pixelplay.data.database.toSong
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.preferences.UserPreferencesRepository
import com.theveloper.pixelplay.data.stream.ResolvedStream
import com.theveloper.pixelplay.di.AppScope
import com.theveloper.pixelplay.utils.PlaybackTrace
import com.theveloper.pixelplay.utils.PlaybackTraceContext
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber

@Singleton
class PluginAudioSourceResolver @Inject constructor(
    private val pluginRepository: PluginRepository,
    private val musicDao: MusicDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val candidateResolver: PluginPlatformCandidateResolver,
    private val streamVerifier: PluginStreamVerifier,
    @param:AppScope private val appScope: CoroutineScope
) {
    private val preferredQualities = MutableStateFlow<Map<PluginSource, PluginQuality>>(emptyMap())
    private val recentFailures = ConcurrentHashMap<String, CachedFailure>()

    init {
        appScope.launch {
            userPreferencesRepository.audioSourcePluginPreferredQualitiesFlow.collect { qualities ->
                preferredQualities.value = qualities
            }
        }
    }

    suspend fun resolve(
        source: PluginSource,
        platformSongId: String,
        requestedQuality: PluginQuality? = null,
        songHint: Song? = null,
        traceContext: PlaybackTraceContext? = null,
        skipStreamVerification: Boolean = false
    ): ResolvedStream = withContext(Dispatchers.IO) {
        val plugin = pluginRepository.ensureEnabledPluginLoaded()
        val state = pluginRepository.runtimeState.value
        if (!state.initialized) throw PluginResolveException.InitFailed(state.errorMessage)

        val sources = sourceAttemptOrder(source)
        val targetQuality = requestedQuality ?: preferredQualityFor(source)
        val failureKey = buildFailureKey(plugin.id, source, platformSongId, targetQuality, sources)
        recentFailures[failureKey]?.let { cached ->
            val ageMs = System.currentTimeMillis() - cached.timestampMs
            if (ageMs < FAILURE_CACHE_MS) {
                throw cached.failure
            } else {
                recentFailures.remove(failureKey, cached)
            }
        }

        val originalSong = songHint ?: songFor(source, platformSongId)
        var lastFailure: PluginResolveException? = null
        var bestLowerQualityStream: ResolvedStream? = null

        val attemptPlan = buildAttemptPlan(
            sources = sources,
            targetQuality = targetQuality
        )
        for (attempt in attemptPlan) {
            val targetSource = attempt.targetSource
            val quality = attempt.quality
            val targetPreferredQuality = attempt.targetPreferredQuality
            // Short-circuit once we already hold a verified stream at least as good as this tier.
            bestLowerQualityStream?.let { best ->
                if (qualityRank(best.quality) >= quality.rank) {
                    recentFailures.remove(failureKey)
                    return@withContext best
                }
            }
            if (!state.capabilities.supports(targetSource)) {
                logDebug(
                    "Plugin source skipped unsupported source=${targetSource.lxSource} " +
                        "origin=${source.lxSource} id=$platformSongId"
                )
                continue
            }
            if (quality !in state.capabilities.qualitiesFor(targetSource)) {
                logDebug(
                    "Plugin source skipped unsupported quality source=${targetSource.lxSource} " +
                        "quality=${quality.lxQuality} id=$platformSongId"
                )
                continue
            }

            val candidates = candidatesForTarget(
                originalSong = originalSong,
                originalSource = source,
                targetSource = targetSource,
                platformSongId = platformSongId
            )
            if (candidates.isEmpty()) {
                logDebug(
                    "Plugin source no candidate origin=${source.lxSource} target=${targetSource.lxSource} " +
                        "quality=${quality.lxQuality} id=$platformSongId"
                )
                continue
            }

            for (candidate in candidates) {
                logAttempt(
                    stage = "plugin_attempt",
                    traceContext = traceContext,
                    originSource = source,
                    targetSource = targetSource,
                    quality = quality,
                    candidate = candidate
                )
                val info = buildMusicInfo(
                    song = originalSong,
                    originalSource = source,
                    targetSource = targetSource,
                    platformSongId = platformSongId,
                    candidate = candidate
                )
                try {
                    val stream = requestCandidateStream(
                        pluginId = plugin.id,
                        originalSource = source,
                        originalPlatformSongId = platformSongId,
                        targetSource = targetSource,
                        quality = quality,
                        preferredQuality = targetPreferredQuality,
                        info = info,
                        candidate = candidate
                    )
                    if (!skipStreamVerification) {
                        streamVerifier.verify(stream)
                    }
                    logAttempt(
                        stage = "plugin_verified",
                        traceContext = traceContext,
                        originSource = source,
                        targetSource = targetSource,
                        quality = quality,
                        candidate = candidate
                    )
                    val effectiveQuality = PluginQuality.fromAlias(stream.quality) ?: quality
                    if (effectiveQuality.rank >= quality.rank) {
                        recentFailures.remove(failureKey)
                        return@withContext stream
                    }
                    bestLowerQualityStream = pickBetterStream(bestLowerQualityStream, stream)
                    logDebug(
                        "Plugin returned lower quality origin=${source.lxSource} target=${targetSource.lxSource} " +
                            "id=${candidate.id} request=${quality.lxQuality} returned=${stream.quality.orEmpty()}"
                    )
                } catch (e: PluginResolveException) {
                    lastFailure = e
                    Timber.tag(PlaybackTrace.LOG_TAG).w(
                        "stage=plugin_failed requestId=%s mediaId=%s origin=%s target=%s quality=%s candidate=%s reason=%s",
                        traceContext?.requestId,
                        traceContext?.mediaId,
                        source.lxSource,
                        targetSource.lxSource,
                        quality.lxQuality,
                        candidate.id,
                        e.message
                    )
                    if (e is PluginResolveException.InvalidAudioSource) {
                        Timber.w(
                            "Plugin stream rejected origin=${source.lxSource} target=${targetSource.lxSource} " +
                                "id=${candidate.id} quality=${quality.lxQuality} reason=${e.message}"
                        )
                    }
                    logDebug(
                        "Plugin musicUrl failed origin=${source.lxSource} target=${targetSource.lxSource} " +
                            "id=${candidate.id} quality=${quality.lxQuality} score=${candidate.matchScore} error=${e.message}"
                    )
                }
            }
        }

        bestLowerQualityStream?.let {
            recentFailures.remove(failureKey)
            return@withContext it
        }

        val failure = lastFailure ?: PluginResolveException.UnsupportedQuality()
        pruneExpiredFailuresIfNeeded()
        recentFailures[failureKey] = CachedFailure(failure, System.currentTimeMillis())
        throw failure
    }

    fun cancelPendingRequests() {
        pluginRepository.cancelPendingRequests()
    }

    fun clearFailureCache(source: PluginSource, platformSongId: String) {
        val marker = ":${source.lxSource}:$platformSongId:"
        recentFailures.keys.removeIf { it.contains(marker) }
    }

    fun clearAllFailureCaches() {
        recentFailures.clear()
    }

    fun cacheKey(
        source: PluginSource,
        platformSongId: String,
        requestedQuality: PluginQuality? = null
    ): String {
        val quality = requestedQuality ?: preferredQualityFor(source)
        return "${source.lxSource}:$platformSongId:${quality.lxQuality}"
    }

    private fun pruneExpiredFailuresIfNeeded() {
        if (recentFailures.size < 64) return
        val now = System.currentTimeMillis()
        recentFailures.entries.removeIf { now - it.value.timestampMs >= FAILURE_CACHE_MS }
    }

    private fun preferredQualityFor(source: PluginSource): PluginQuality =
        preferredQualities.value[source] ?: PluginQuality.HIGH

    private suspend fun requestCandidateStream(
        pluginId: String,
        originalSource: PluginSource,
        originalPlatformSongId: String,
        targetSource: PluginSource,
        quality: PluginQuality,
        preferredQuality: PluginQuality,
        info: PluginMusicInfo,
        candidate: PluginPlatformCandidate
    ): ResolvedStream {
        val result = pluginRepository.requestMusicUrl(
            requestKey = UUID.randomUUID().toString(),
            source = targetSource,
            quality = quality.lxQuality,
            info = info
        )
        val validResult = PluginAudioSourceValidator.validate(result)
        val returnedQuality = PluginQuality.fromAlias(validResult.quality)
        val displayQuality = returnedQuality?.lxQuality
            ?: validResult.quality?.takeIf { it.isNotBlank() }
            ?: quality.lxQuality
        val returnedSource = PluginSource.fromAlias(validResult.source) ?: targetSource

        if (validResult.isTrial) {
            Timber.w(
                "Plugin returned trial stream origin=${originalSource.lxSource} target=${targetSource.lxSource} " +
                    "id=${candidate.id} requestQuality=${quality.lxQuality} returnQuality=${validResult.quality.orEmpty()}"
            )
        }
        if (quality != preferredQuality) {
            Timber.w(
                "Plugin resolved with lower requested quality origin=${originalSource.lxSource} target=${targetSource.lxSource} " +
                    "id=${candidate.id} preferred=${preferredQuality.lxQuality} actualRequest=${quality.lxQuality}"
            )
        }
        logDebug(
            "Plugin resolved origin=${originalSource.lxSource} target=${targetSource.lxSource} " +
                "returnedSource=${returnedSource.lxSource} originalId=$originalPlatformSongId candidate=${candidate.id} " +
                "request=${quality.lxQuality} returned=$displayQuality match=${candidate.matchType} score=${candidate.matchScore}"
        )

        return ResolvedStream(
            url = validResult.url,
            headers = validResult.headers,
            expireAt = validResult.expireAt,
            isTrial = validResult.isTrial,
            quality = displayQuality,
            source = returnedSource.lxSource,
            candidateId = candidate.id,
            candidateMatchScore = candidate.matchScore,
            mimeType = validResult.mimeType,
            cacheKeySuffix = "$pluginId:${originalSource.lxSource}:$originalPlatformSongId:${returnedSource.lxSource}:${candidate.id}:${quality.lxQuality}"
        )
    }

    private suspend fun candidatesForTarget(
        originalSong: Song?,
        originalSource: PluginSource,
        targetSource: PluginSource,
        platformSongId: String
    ): List<PluginPlatformCandidate> {
        if (targetSource == originalSource) {
            return listOf(
                PluginPlatformCandidate(
                    source = targetSource,
                    id = platformSongId,
                    songMid = if (targetSource == PluginSource.QQ_MUSIC) platformSongId else null,
                    hash = if (targetSource == PluginSource.KUGOU) platformSongId else null,
                    title = originalSong?.title.orEmpty(),
                    artist = originalSong?.displayArtist.orEmpty(),
                    album = originalSong?.album.orEmpty(),
                    durationMs = originalSong?.duration ?: 0L,
                    matchScore = 1.0,
                    matchType = "id"
                )
            )
        }
        val song = originalSong ?: return emptyList()
        return candidateResolver.candidatesFor(song, targetSource)
    }

    private fun buildMusicInfo(
        song: Song?,
        originalSource: PluginSource,
        targetSource: PluginSource,
        platformSongId: String,
        candidate: PluginPlatformCandidate
    ): PluginMusicInfo {
        if (song != null) {
            return song.toPluginMusicInfo(targetSource, candidate.id).copy(
                rawContentUri = "${originalSource.uriScheme}://$platformSongId",
                platformSongId = candidate.id,
                sourceSongId = candidate.id,
                sourceSongMid = candidate.songMid,
                sourceSongHash = candidate.hash
            )
        }
        return PluginMusicInfo(
            id = platformSongId,
            source = targetSource,
            title = "",
            artist = "",
            album = "",
            durationMs = 0L,
            albumArtUrl = null,
            rawContentUri = "${originalSource.uriScheme}://$platformSongId",
            platformSongId = candidate.id,
            sourceSongId = candidate.id,
            sourceSongMid = candidate.songMid,
            sourceSongHash = candidate.hash
        )
    }

    private suspend fun songFor(source: PluginSource, platformSongId: String): Song? =
        musicDao.getSongByContentUriOnce("${source.uriScheme}://$platformSongId")?.toSong()

    private fun sourceAttemptOrder(originalSource: PluginSource): List<PluginSource> =
        (listOf(originalSource) + PluginSource.fallbackPriority)
            .filter { it in PluginSource.fallbackPriority }
            .distinct()

    private fun pickBetterStream(current: ResolvedStream?, next: ResolvedStream): ResolvedStream =
        when {
            current == null -> next
            qualityRank(next.quality) > qualityRank(current.quality) -> next
            else -> current
        }

    private fun qualityRank(quality: String?): Int =
        PluginQuality.fromAlias(quality)?.rank ?: 0

    private fun buildFailureKey(
        pluginId: String,
        source: PluginSource,
        platformSongId: String,
        targetQuality: PluginQuality,
        sources: List<PluginSource>
    ): String =
        "$pluginId:${source.lxSource}:$platformSongId:${targetQuality.lxQuality}:${sources.joinToString(",") { it.lxSource }}"

    private fun logDebug(message: String) {
        if (BuildConfig.DEBUG) Timber.d(message)
    }

    private fun logAttempt(
        stage: String,
        traceContext: PlaybackTraceContext?,
        originSource: PluginSource,
        targetSource: PluginSource,
        quality: PluginQuality,
        candidate: PluginPlatformCandidate
    ) {
        if (!BuildConfig.DEBUG) return
        Timber.tag(PlaybackTrace.LOG_TAG).d(
            "stage=%s requestId=%s mediaId=%s origin=%s target=%s quality=%s candidate=%s match=%s score=%s",
            stage,
            traceContext?.requestId,
            traceContext?.mediaId,
            originSource.lxSource,
            targetSource.lxSource,
            quality.lxQuality,
            candidate.id,
            candidate.matchType,
            candidate.matchScore
        )
    }

    private data class CachedFailure(
        val failure: PluginResolveException,
        val timestampMs: Long
    )

    internal data class QualitySourceAttempt(
        val targetSource: PluginSource,
        val quality: PluginQuality,
        val targetPreferredQuality: PluginQuality
    )

    internal companion object {
        const val FAILURE_CACHE_MS = 30_000L

        internal fun buildAttemptPlan(
            sources: List<PluginSource>,
            targetQuality: PluginQuality
        ): List<QualitySourceAttempt> {
            val qualityCandidates = PluginQuality.preferenceOrder
                .dropWhile { it != targetQuality }
                .ifEmpty { listOf(targetQuality) }
            val attempts = ArrayList<QualitySourceAttempt>(sources.size * qualityCandidates.size)
            for (quality in qualityCandidates) {
                for (targetSource in sources) {
                    attempts += QualitySourceAttempt(
                        targetSource = targetSource,
                        quality = quality,
                        targetPreferredQuality = targetQuality
                    )
                }
            }
            return attempts
        }
    }
}
