package com.theveloper.pixelplay.data.download

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Semaphore

@Singleton
class DownloadConcurrencyLimiter @Inject constructor() {
    val semaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)

    private companion object {
        const val MAX_CONCURRENT_DOWNLOADS = 3
    }
}
