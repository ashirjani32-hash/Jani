package com.example.intelligence

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OnlineKnowledgeResult(
    val title: String,
    val summary: String,
    val sourceUrl: String
)

class InternetEngine(private val context: Context?) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    fun isOnline(): Boolean {
        val cm = context?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    suspend fun fetchWikipediaSummary(query: String): OnlineKnowledgeResult? = withContext(Dispatchers.IO) {
        if (!isOnline() || query.isBlank()) return@withContext null
        val cleaned = query
            .replace(Regex("(?i)^(what is|who is|tell me about|explain|define|kya hai|batao)\\s+"), "")
            .trim()
        if (cleaned.length < 2) return@withContext null

        try {
            val encoded = URLEncoder.encode(cleaned.replace(" ", "_"), "UTF-8")
            val request = Request.Builder()
                .url("https://en.wikipedia.org/api/rest_v1/page/summary/$encoded")
                .header("User-Agent", "JANI-Android-Assistant/1.0")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                val json = JSONObject(body)
                val extract = json.optString("extract", "").trim()
                if (extract.isBlank()) return@withContext null
                val title = json.optString("title", cleaned)
                val url = json.optJSONObject("content_urls")
                    ?.optJSONObject("desktop")
                    ?.optString("page", "") ?: ""
                OnlineKnowledgeResult(title = title, summary = extract, sourceUrl = url)
            }
        } catch (_: Exception) {
            null
        }
    }
}
