package com.theveloper.pixelplay.data.stream

import com.theveloper.pixelplay.utils.HttpStatusException
import com.theveloper.pixelplay.utils.isRetryableNetworkError
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class BatchBRegressionTest {

    @Test
    fun httpStatusExceptionRetryClassificationMatchesServerAndRateLimitCodes() {
        assertTrue(HttpStatusException(429).isRetryableNetworkError())
        assertTrue(HttpStatusException(500).isRetryableNetworkError())
        assertTrue(HttpStatusException(503).isRetryableNetworkError())
        assertTrue(IOException("timeout").isRetryableNetworkError())

        assertFalse(HttpStatusException(400).isRetryableNetworkError())
        assertFalse(HttpStatusException(401).isRetryableNetworkError())
        assertFalse(HttpStatusException(404).isRetryableNetworkError())
        assertFalse(IllegalArgumentException("bad arg").isRetryableNetworkError())
    }
}
