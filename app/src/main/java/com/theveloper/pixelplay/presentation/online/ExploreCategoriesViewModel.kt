package com.theveloper.pixelplay.presentation.online

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.theveloper.pixelplay.data.model.OnlineBrowsePlatform
import com.theveloper.pixelplay.data.recommendation.ExploreCategoryArtworkRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class ExploreCategoriesViewModel @Inject constructor(
    private val artworkRepository: ExploreCategoryArtworkRepository
) : ViewModel() {

    private val _coverMap = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    val coverMap: StateFlow<Map<String, List<String>>> = _coverMap.asStateFlow()

    private var activePlatform: OnlineBrowsePlatform? = null
    private var loadJob: Job? = null

    fun ensureCoversLoaded(platform: OnlineBrowsePlatform) {
        val cached = artworkRepository.getCachedArtwork(platform)
        if (activePlatform != platform) {
            activePlatform = platform
            _coverMap.value = cached
        } else if (cached.isNotEmpty()) {
            _coverMap.value = cached
        }

        if (loadJob?.isActive == true && activePlatform == platform && cached.size >= EXPLORE_STYLE_CATEGORIES.size) {
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            artworkRepository.loadCoverArtwork(
                platform = platform,
                specs = EXPLORE_STYLE_CATEGORIES,
                onUpdate = { updated ->
                    if (activePlatform == platform) {
                        _coverMap.value = updated
                    }
                }
            )
        }
    }
}
