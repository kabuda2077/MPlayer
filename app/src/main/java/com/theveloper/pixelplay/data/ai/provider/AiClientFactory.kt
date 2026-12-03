package com.theveloper.pixelplay.data.ai.provider

import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Factory for creating AI client instances based on provider type
 */
@Singleton
class AiClientFactory @Inject constructor(
    private val baseOkHttpClient: OkHttpClient
) {
    
    /**
     * Create an AI client for the specified provider
     * @param provider The AI provider type
     * @param apiKey The API key for the provider
     * @return AiClient instance
     */
    fun createClient(provider: AiProvider, apiKey: String): AiClient {
        if (apiKey.isBlank()) {
            throw IllegalArgumentException("API Key cannot be blank for ${provider.displayName}")
        }
        
        return when (provider) {
            AiProvider.GEMINI -> GeminiAiClient(apiKey, baseOkHttpClient)
            AiProvider.DEEPSEEK -> DeepSeekAiClient(apiKey, baseOkHttpClient)
            AiProvider.GROQ -> GroqAiClient(apiKey, baseOkHttpClient)
            AiProvider.MISTRAL -> MistralAiClient(apiKey, baseOkHttpClient)
            AiProvider.NVIDIA -> GenericOpenAiClient(
                apiKey = apiKey,
                baseUrl = "https://integrate.api.nvidia.com/v1",
                defaultModelId = "meta/llama-3.1-8b-instruct",
                providerName = "NVIDIA NIM",
                baseOkHttpClient = baseOkHttpClient
            )
            AiProvider.KIMI -> GenericOpenAiClient(
                apiKey = apiKey,
                baseUrl = "https://api.moonshot.cn/v1",
                defaultModelId = "moonshot-v1-8k",
                providerName = "Moonshot Kimi",
                baseOkHttpClient = baseOkHttpClient
            )
            AiProvider.GLM -> GenericOpenAiClient(
                apiKey = apiKey,
                baseUrl = "https://open.bigmodel.cn/api/paas/v4",
                defaultModelId = "glm-4",
                providerName = "Zhipu GLM",
                baseOkHttpClient = baseOkHttpClient
            )
            AiProvider.OPENAI -> GenericOpenAiClient(
                apiKey = apiKey,
                baseUrl = "https://api.openai.com/v1",
                defaultModelId = "gpt-4o-mini",
                providerName = "OpenAI",
                baseOkHttpClient = baseOkHttpClient
            )
            AiProvider.OPENROUTER -> GenericOpenAiClient(
                apiKey = apiKey,
                baseUrl = "https://openrouter.ai/api/v1",
                defaultModelId = "google/gemini-2.0-flash-lite-preview-02-05:free",
                providerName = "OpenRouter",
                baseOkHttpClient = baseOkHttpClient
            )
        }
    }
}
