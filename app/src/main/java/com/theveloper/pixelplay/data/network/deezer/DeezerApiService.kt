package com.theveloper.pixelplay.data.network.deezer

import com.google.gson.Gson
import com.theveloper.pixelplay.utils.HttpStatusException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Client for Deezer API.
 * Used primarily for fetching artist artwork.
 */
interface DeezerApiService {

    /**
     * Search for an artist by name.
     * @param query Artist name to search for
     * @param limit Maximum number of results to return
     * @return Search response containing list of matching artists
     */
    suspend fun searchArtist(
        query: String,
        limit: Int = 1
    ): DeezerSearchResponse
}

class OkHttpDeezerApiService(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson = Gson()
) : DeezerApiService {

    override suspend fun searchArtist(query: String, limit: Int): DeezerSearchResponse =
        withContext(Dispatchers.IO) {
            val url = "https://api.deezer.com/search/artist".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("limit", limit.toString())
                .build()
            val request = Request.Builder()
                .url(url)
                .get()
                .build()
            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw HttpStatusException(response.code, "Deezer API HTTP ${response.code}")
                }
                val body = response.body.string()
                gson.fromJson(body, DeezerSearchResponse::class.java)
                    ?: DeezerSearchResponse(emptyList())
            }
        }
}
