package com.example.ai

import android.util.Log
import com.example.core.isFirebaseInitialized
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.example.data.ChatMessage
import com.example.data.EndpointValidator
import com.example.data.MessageRole
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "AiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

data class ConnectionTestResult(
    val success: Boolean,
    val message: String,
    val latencyMs: Long,
)

class AiService {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private var cachedSignature: String? = null
    private var cachedPrimaryModel: GenerativeModel? = null
    private var cachedFallbackModel: GenerativeModel? = null

    private fun createFirebaseModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String?,
        temperature: Float,
        maxOutputTokens: Int,
    ): GenerativeModel {
        val sys = systemPrompt?.takeIf { it.isNotBlank() }?.let { prompt ->
            content { text(prompt) }
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                this.temperature = temperature.coerceIn(0f, 1.5f)
                this.maxOutputTokens = maxOutputTokens.coerceIn(256, 8192)
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = sys,
        )
    }

    private fun getFirebaseModels(
        systemPrompt: String,
        temperature: Float,
        maxOutputTokens: Int,
    ): Pair<GenerativeModel, GenerativeModel> {
        val normalized = systemPrompt.trim()
        val tempKey = String.format(Locale.US, "%.2f", temperature)
        val sig = "$tempKey|$maxOutputTokens|$normalized"
        if (cachedSignature != sig || cachedPrimaryModel == null || cachedFallbackModel == null) {
            cachedSignature = sig
            cachedPrimaryModel = createFirebaseModel(
                "gemini-4-hydrogen",
                ThinkingLevel.LOW,
                normalized.ifEmpty { null },
                temperature,
                maxOutputTokens,
            )
            cachedFallbackModel = createFirebaseModel(
                "gemini-3.5-flash-lite",
                ThinkingLevel.MINIMAL,
                normalized.ifEmpty { null },
                temperature,
                maxOutputTokens,
            )
        }
        return cachedPrimaryModel!! to cachedFallbackModel!!
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun streamReply(
        profile: AiProviderProfile,
        apiKey: String?,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        temperature: Float = 0.7f,
        maxOutputTokens: Int = 1024,
        onChunk: (fullText: String, delta: String) -> Unit,
    ): String {
        return when (profile.type) {
            AiProviderType.BUILTIN_GEMINI -> streamFirebaseGemini(
                systemPrompt = systemPrompt,
                history = history,
                userMessage = userMessage,
                temperature = temperature,
                maxOutputTokens = maxOutputTokens,
                onChunk = onChunk,
            )
            AiProviderType.ANTHROPIC -> streamAnthropic(
                profile = profile,
                apiKey = requireKey(profile, apiKey),
                systemPrompt = systemPrompt,
                history = history,
                userMessage = userMessage,
                temperature = temperature,
                maxOutputTokens = maxOutputTokens,
                onChunk = onChunk,
            )
            AiProviderType.GEMINI_KEY -> streamDirectGemini(
                profile = profile,
                apiKey = requireKey(profile, apiKey),
                systemPrompt = systemPrompt,
                history = history,
                userMessage = userMessage,
                temperature = temperature,
                maxOutputTokens = maxOutputTokens,
                onChunk = onChunk,
            )
            AiProviderType.OPENAI,
            AiProviderType.GROQ,
            AiProviderType.OPENROUTER,
            AiProviderType.MISTRAL,
            AiProviderType.CUSTOM_OPENAI,
            -> streamOpenAiCompatible(
                profile = profile,
                apiKey = requireKey(profile, apiKey),
                systemPrompt = systemPrompt,
                history = history,
                userMessage = userMessage,
                temperature = temperature,
                maxOutputTokens = maxOutputTokens,
                onChunk = onChunk,
            )
        }
    }

    private fun requireKey(profile: AiProviderProfile, apiKey: String?): String {
        val clean = apiKey?.trim().orEmpty()
        if (clean.isEmpty()) {
            throw IllegalStateException("Missing API key for ${profile.label}. Add one in Keys.")
        }
        return clean
    }

    private suspend fun verifyEndpointSafe(rawUrl: String): String {
        val validated = EndpointValidator.validateHttpsEndpoint(rawUrl).getOrThrow()
        val host = java.net.URI(validated).host
            ?: throw IllegalArgumentException("Invalid endpoint host.")
        val addresses = try {
            InetAddress.getAllByName(host)
        } catch (e: Exception) {
            throw IOException("Could not resolve host $host. Check your connection and URL.")
        }
        if (addresses.any { !EndpointValidator.isSafeHostAddress(it) }) {
            throw IllegalArgumentException("Endpoint resolves to a blocked private or local address.")
        }
        return validated
    }

    private suspend fun streamFirebaseGemini(
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        temperature: Float,
        maxOutputTokens: Int,
        onChunk: (fullText: String, delta: String) -> Unit,
    ): String {
        if (!isFirebaseInitialized()) {
            throw IllegalStateException(
                "SkyDive Gemini isn't configured in this APK build (missing google-services.json). " +
                    "Open Keys to add your own API key (Google Gemini (Key), OpenAI, Groq, OpenRouter, or Mistral), " +
                    "or add GOOGLE_SERVICES_JSON_BASE64 in GitHub Secrets and rebuild."
            )
        }
        val (primary, fallback) = getFirebaseModels(systemPrompt, temperature, maxOutputTokens)
        val sdkHistory: List<Content> = history.takeLast(18).map { msg ->
            content(role = if (msg.role == MessageRole.USER) "user" else "model") {
                text(msg.content)
            }
        }
        val reply = runWithFallback(primary, fallback) { model ->
            val chat = model.startChat(history = sdkHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString(), delta)
                }
            }
            buffer.toString()
        }
        if (reply.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }
        return reply.trim()
    }

    private suspend fun streamOpenAiCompatible(
        profile: AiProviderProfile,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        temperature: Float,
        maxOutputTokens: Int,
        onChunk: (fullText: String, delta: String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = verifyEndpointSafe(profile.baseUrl)
        val endpoint = if (baseUrl.endsWith("/chat/completions")) baseUrl else "$baseUrl/chat/completions"

        val messages = JSONArray().apply {
            if (systemPrompt.isNotBlank()) {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
            }
            history.takeLast(18).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
                        .put("content", msg.content)
                )
            }
            put(JSONObject().put("role", "user").put("content", userMessage))
        }

        val bodyJson = JSONObject()
            .put("model", profile.model)
            .put("messages", messages)
            .put("temperature", temperature.coerceIn(0f, 1.5f).toDouble())
            .put("max_tokens", maxOutputTokens.coerceIn(256, 4096))
            .put("stream", true)

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val buffer = StringBuilder()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw IOException(extractFriendlyApiError(profile.label, response.code, errBody))
            }
            val body = response.body ?: throw IOException("Empty response body from ${profile.label}.")
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            if ("text/event-stream" in contentType) {
                BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        currentCoroutineContext().ensureActive()
                        val trimmed = line?.trim().orEmpty()
                        if (!trimmed.startsWith("data:")) continue
                        val payload = trimmed.removePrefix("data:").trim()
                        if (payload == "[DONE]" || payload.isEmpty()) continue
                        try {
                            val json = JSONObject(payload)
                            val choices = json.optJSONArray("choices") ?: continue
                            if (choices.length() == 0) continue
                            val choice = choices.getJSONObject(0)
                            val delta = choice.optJSONObject("delta")?.optString("content", "")
                                ?: choice.optJSONObject("message")?.optString("content", "")
                                ?: ""
                            if (delta.isNotEmpty() && delta != "null") {
                                buffer.append(delta)
                                withContext(Dispatchers.Main) { onChunk(buffer.toString(), delta) }
                            }
                        } catch (e: Exception) {
                            Log.w(TAG, "Skipping malformed SSE line from ${profile.label}", e)
                        }
                    }
                }
            } else {
                val raw = body.string()
                val text = JSONObject(raw).optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content", "")
                    .orEmpty()
                if (text.isNotEmpty()) {
                    buffer.append(text)
                    withContext(Dispatchers.Main) { onChunk(text, text) }
                }
            }
        }
        val finalReply = buffer.toString().trim()
        if (finalReply.isEmpty()) throw IllegalStateException("${profile.label} returned an empty response.")
        finalReply
    }

    private suspend fun streamAnthropic(
        profile: AiProviderProfile,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        temperature: Float,
        maxOutputTokens: Int,
        onChunk: (fullText: String, delta: String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = verifyEndpointSafe(profile.baseUrl)
        val endpoint = if (baseUrl.endsWith("/messages")) baseUrl else "$baseUrl/messages"

        val messages = JSONArray().apply {
            history.takeLast(18).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.role == MessageRole.USER) "user" else "assistant")
                        .put("content", msg.content)
                )
            }
            put(JSONObject().put("role", "user").put("content", userMessage))
        }

        val bodyJson = JSONObject()
            .put("model", profile.model)
            .put("max_tokens", maxOutputTokens.coerceIn(256, 4096))
            .put("temperature", temperature.coerceIn(0f, 1.0f).toDouble())
            .put("stream", true)
            .put("messages", messages)
        if (systemPrompt.isNotBlank()) bodyJson.put("system", systemPrompt)

        val request = Request.Builder()
            .url(endpoint)
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val buffer = StringBuilder()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException(extractFriendlyApiError(profile.label, response.code, response.body?.string().orEmpty()))
            }
            val body = response.body ?: throw IOException("Empty response body from ${profile.label}.")
            BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    currentCoroutineContext().ensureActive()
                    val trimmed = line?.trim().orEmpty()
                    if (!trimmed.startsWith("data:")) continue
                    val payload = trimmed.removePrefix("data:").trim()
                    if (payload.isEmpty() || payload == "[DONE]") continue
                    try {
                        val json = JSONObject(payload)
                        if (json.optString("type") == "content_block_delta") {
                            val delta = json.optJSONObject("delta")?.optString("text", "").orEmpty()
                            if (delta.isNotEmpty()) {
                                buffer.append(delta)
                                withContext(Dispatchers.Main) { onChunk(buffer.toString(), delta) }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipping malformed Anthropic SSE line", e)
                    }
                }
            }
        }
        val finalReply = buffer.toString().trim()
        if (finalReply.isEmpty()) throw IllegalStateException("${profile.label} returned an empty response.")
        finalReply
    }

    private suspend fun streamDirectGemini(
        profile: AiProviderProfile,
        apiKey: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userMessage: String,
        temperature: Float,
        maxOutputTokens: Int,
        onChunk: (fullText: String, delta: String) -> Unit,
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = verifyEndpointSafe(profile.baseUrl)
        val modelId = profile.model.removePrefix("models/")
        val endpoint = "$baseUrl/models/$modelId:streamGenerateContent?alt=sse"

        val contents = JSONArray().apply {
            history.takeLast(18).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.role == MessageRole.USER) "user" else "model")
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.content)))
                )
            }
            put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", userMessage)))
            )
        }

        val bodyJson = JSONObject()
            .put("contents", contents)
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", temperature.coerceIn(0f, 1.5f).toDouble())
                    .put("maxOutputTokens", maxOutputTokens.coerceIn(256, 4096))
            )
        if (systemPrompt.isNotBlank()) {
            bodyJson.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            )
        }

        val request = Request.Builder()
            .url(endpoint)
            .header("x-goog-api-key", apiKey)
            .header("Content-Type", "application/json")
            .header("Accept", "text/event-stream")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        val buffer = StringBuilder()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException(extractFriendlyApiError(profile.label, response.code, response.body?.string().orEmpty()))
            }
            val body = response.body ?: throw IOException("Empty response body from ${profile.label}.")
            BufferedReader(InputStreamReader(body.byteStream(), Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    currentCoroutineContext().ensureActive()
                    val trimmed = line?.trim().orEmpty()
                    if (!trimmed.startsWith("data:")) continue
                    val payload = trimmed.removePrefix("data:").trim()
                    if (payload.isEmpty()) continue
                    try {
                        val json = JSONObject(payload)
                        val parts = json.optJSONArray("candidates")
                            ?.optJSONObject(0)
                            ?.optJSONObject("content")
                            ?.optJSONArray("parts") ?: continue
                        for (i in 0 until parts.length()) {
                            val delta = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                            if (delta.isNotEmpty()) {
                                buffer.append(delta)
                                withContext(Dispatchers.Main) { onChunk(buffer.toString(), delta) }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w(TAG, "Skipping malformed Gemini SSE line", e)
                    }
                }
            }
        }
        val finalReply = buffer.toString().trim()
        if (finalReply.isEmpty()) throw IllegalStateException("${profile.label} returned an empty response.")
        finalReply
    }

    suspend fun testConnection(
        profile: AiProviderProfile,
        apiKey: String?,
    ): ConnectionTestResult {
        val start = System.currentTimeMillis()
        return try {
            val reply = withTimeout(18_000L) {
                streamReply(
                    profile = profile,
                    apiKey = apiKey,
                    systemPrompt = "Reply with just the single word OK.",
                    history = emptyList(),
                    userMessage = "Ping",
                    temperature = 0.0f,
                    maxOutputTokens = 256,
                    onChunk = { _, _ -> },
                )
            }
            val latency = System.currentTimeMillis() - start
            ConnectionTestResult(true, "Connected (${latency}ms) · \"${reply.take(24)}\"", latency)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            Log.e(TAG, "Connection test failed for ${profile.label}", e)
            ConnectionTestResult(false, e.localizedMessage ?: "Connection failed.", latency)
        }
    }

    private fun extractFriendlyApiError(provider: String, code: Int, body: String): String {
        val parsedMessage = try {
            val json = JSONObject(body)
            val errObj = json.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: json.optString("message").takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        }
        return when (code) {
            401 -> "$provider rejected your API key (401 Unauthorized)."
            403 -> "$provider denied access (403). Check your key permissions."
            404 -> "$provider endpoint or model not found (404). ${parsedMessage.orEmpty()}".trim()
            429 -> "$provider rate limit or quota reached (429). Try again shortly."
            else -> parsedMessage?.let { "$provider error ($code): $it" } ?: "$provider returned HTTP $code."
        }
    }
}
