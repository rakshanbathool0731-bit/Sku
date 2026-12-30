package com.example.skills

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private const val TAG = "WebResearchClient"

data class ResearchResult(
    val title: String,
    val snippet: String,
    val url: String,
)

/**
 * Fetches live public research results via Wikipedia & DuckDuckGo Instant Answer JSON APIs
 * over HTTPS (no HTML scraping, no API keys needed).
 */
object WebResearchClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun search(query: String): List<ResearchResult> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val results = mutableListOf<ResearchResult>()

        // 1. Wikipedia Opensearch + summary extracts
        try {
            val wikiUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=4&format=json&utf8=1"
            val req = Request.Builder()
                .url(wikiUrl)
                .header("User-Agent", "GPTSkyDive/1.0 (Android AI Assistant)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val arr = JSONObject(body)
                        .optJSONObject("query")
                        ?.optJSONArray("search")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            val title = obj.optString("title")
                            val rawSnippet = obj.optString("snippet")
                                .replace(Regex("<[^>]+>"), "")
                                .replace("&quot;", "\"")
                                .replace("&#039;", "'")
                                .replace("&amp;", "&")
                                .trim()
                            val slug = URLEncoder.encode(title.replace(' ', '_'), "UTF-8")
                            if (title.isNotBlank()) {
                                results.add(
                                    ResearchResult(
                                        title = title,
                                        snippet = rawSnippet,
                                        url = "https://en.wikipedia.org/wiki/$slug",
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Wikipedia research lookup failed", e)
        }

        // 2. Fallback / supplement via DuckDuckGo Instant Answer JSON
        if (results.isEmpty()) {
            try {
                val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
                val req = Request.Builder()
                    .url(ddgUrl)
                    .header("User-Agent", "GPTSkyDive/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        val abstract = json.optString("AbstractText").trim()
                        val url = json.optString("AbstractURL").trim()
                        val heading = json.optString("Heading", query).trim()
                        if (abstract.isNotBlank() && url.startsWith("https://")) {
                            results.add(ResearchResult(heading, abstract, url))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "DuckDuckGo lookup failed", e)
            }
        }

        results
    }
}
