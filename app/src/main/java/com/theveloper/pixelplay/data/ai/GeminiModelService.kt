package com.theveloper.pixelplay.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class GeminiModel(
    val name: String,
    val displayName: String
)

@Singleton
class GeminiModelService @Inject constructor(
    baseOkHttpClient: OkHttpClient
) {
    private val httpClient: OkHttpClient = baseOkHttpClient.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    companion object {
        // Markers for models that cannot perform text chat generation. These are the
        // only things we filter out — every other model the API returns is selectable.
        private val NON_CHAT_MARKERS = listOf(
            "embedding", "aqa", "imagen", "image-generation",
            "tts", "audio", "veo", "vision-only", "learnlm-embedding"
        )
    }

    suspend fun fetchAvailableModels(apiKey: String): Result<List<GeminiModel>> {
        return withContext(Dispatchers.IO) {
            try {
                if (apiKey.isBlank()) {
                    return@withContext Result.failure(Exception("API Key is required"))
                }
                val response = makeModelsListRequest(apiKey)
                Result.success(response)
            } catch (e: Exception) {
                Timber.e(e, "Error fetching Gemini models")
                Result.failure(e)
            }
        }
    }

    private suspend fun makeModelsListRequest(apiKey: String): List<GeminiModel> {
        return withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models")
                    .header("x-goog-api-key", apiKey)
                    .get()
                    .build()

                val apiModels = httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        parseModelsResponse(response.body.string())
                    } else {
                        emptyList()
                    }
                }

                val defaults = getDefaultModels()
                (apiModels + defaults).distinctBy { it.name }.sortedWith(
                    compareBy<GeminiModel> { model ->
                        val preferred = defaults.map { it.name }
                        preferred.indexOf(model.name).takeIf { it >= 0 } ?: Int.MAX_VALUE
                    }.thenBy { it.displayName.lowercase() }
                )
            } catch (e: Exception) {
                getDefaultModels()
            }
        }
    }

    private fun parseModelsResponse(jsonResponse: String): List<GeminiModel> {
        try {
            val models = mutableListOf<GeminiModel>()
            val modelPattern = """"name":\s*"(models/[^"]+)"""".toRegex()
            val matches = modelPattern.findAll(jsonResponse)

            for (match in matches) {
                val fullName = match.groupValues[1]
                val modelName = fullName.removePrefix("models/")

                // Only exclude models that can't do text generation. Never filter by
                // version — let the user pick any chat-capable model their key supports.
                if ((modelName.startsWith("gemini", ignoreCase = true) ||
                     modelName.startsWith("gemma", ignoreCase = true)) &&
                    !isNonChatModel(modelName)) {
                    models.add(GeminiModel(
                        name = modelName,
                        displayName = formatDisplayName(modelName)
                    ))
                }
            }
            return models
        } catch (e: Exception) {
            return emptyList()
        }
    }

    fun estimateTokens(text: String): Int {
        return (text.length / 4).coerceAtLeast(1)
    }

    private fun isNonChatModel(modelName: String): Boolean {
        val lower = modelName.lowercase()
        return NON_CHAT_MARKERS.any { lower.contains(it) }
    }

    private fun formatDisplayName(modelName: String): String {
        return modelName
            .split("-")
            .joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercase() }
            }
    }

    private fun getDefaultModels(): List<GeminiModel> {
        return listOf(
            GeminiModel("gemini-3.1-flash-lite", "Gemini 3.1 Flash Lite (Recommended Default)"),
            GeminiModel("gemini-3.5-flash", "Gemini 3.5 Flash"),
            GeminiModel("gemini-3.1-pro-preview", "Gemini 3.1 Pro (Preview)"),
            GeminiModel("gemini-flash-lite-latest", "Gemini Flash Lite Latest"),
            GeminiModel("gemini-flash-latest", "Gemini Flash Latest"),
            GeminiModel("gemma-4-31b-it", "Gemma 4 31B IT"),
            GeminiModel("gemma-4-26b-a4b-it", "Gemma 4 26B MoE")
        )
    }
}
