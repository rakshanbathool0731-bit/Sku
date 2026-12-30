package com.example.data

import java.net.InetAddress
import java.net.URI

enum class CursorStyle(val label: String, val subtitle: String) {
    ORB("Luminous Orb", "Fluid breathing voice sphere"),
    ARROW("Sky Arrow", "Precision AI pointer with glow rim"),
    PULSE_RING("Pulse Ring", "Concentric radar ring & core spark"),
    NEURAL_SPARK("Neural Spark", "Morphing 4-point star crystal"),
    HOLO_WING("Holo Wing", "Sleek chevron glider cursor"),
    ORBIT_DOT("Orbit Dot", "Core node with twin orbiting halos"),
}

data class CursorConfig(
    val style: CursorStyle = CursorStyle.ORB,
    val paletteId: String = "sky_cyan",
    val sizeScale: Float = 1.0f,
    val glowIntensity: Float = 0.78f,
    val motionSpeed: Float = 1.0f,
    val showTrails: Boolean = true,
    val globalOverlayEnabled: Boolean = true,
)

enum class CommunicationMode(val label: String) {
    VOICE("Voice"),
    TEXT("Text"),
    HYBRID("Hybrid"),
}

data class LanguageOption(
    val tag: String,
    val label: String,
)

val SupportedLanguages = listOf(
    LanguageOption("", "Auto"),
    LanguageOption("en-US", "English"),
    LanguageOption("es-ES", "Español"),
    LanguageOption("fr-FR", "Français"),
    LanguageOption("de-DE", "Deutsch"),
    LanguageOption("hi-IN", "हिन्दी"),
    LanguageOption("ar-SA", "العربية"),
    LanguageOption("ja-JP", "日本語"),
    LanguageOption("pt-BR", "Português"),
    LanguageOption("zh-CN", "中文"),
    LanguageOption("ko-KR", "한국어"),
)

data class VoiceConfig(
    val speechRate: Float = 1.0f,
    val pitch: Float = 1.0f,
    val voiceName: String = "",
    val languageTag: String = "",
    val autoSpeakReplies: Boolean = true,
    val handsFreeLoop: Boolean = true,
    val personaId: String = "skydive",
    val customSystemPrompt: String = PersonaPresets.first().prompt,
    val temperature: Float = 0.7f,
    val maxOutputTokens: Int = 1024,
    val communicationMode: CommunicationMode = CommunicationMode.HYBRID,
)

data class UserMemoryItem(
    val id: Long = 0,
    val content: String,
    val category: String = "Personal",
    val createdAt: Long = System.currentTimeMillis(),
)

data class PendingConfirmation(
    val title: String,
    val description: String,
    val confirmLabel: String = "Confirm",
    val onConfirm: () -> Unit,
)

data class PersonaPreset(
    val id: String,
    val name: String,
    val tagline: String,
    val prompt: String,
)

val PersonaPresets = listOf(
    PersonaPreset(
        id = "skydive",
        name = "Sky",
        tagline = "Warm, crisp, natural voice partner",
        prompt = "You are SkyDive, a warm, witty, natural voice-first AI companion. " +
            "Respond concisely in a conversational spoken style suitable for reading aloud. " +
            "Avoid markdown symbols, bullet walls, or long preambles unless asked for detail."
    ),
    PersonaPreset(
        id = "coach",
        name = "Coach",
        tagline = "Encouraging, focused, action-oriented",
        prompt = "You are an energetic, supportive speaking and productivity coach. " +
            "Keep answers short, punchy, and encouraging, ending with a natural follow-up question."
    ),
    PersonaPreset(
        id = "tutor",
        name = "Tutor",
        tagline = "Patient explainer with clear analogies",
        prompt = "You are a patient, crystal-clear tutor. Break complex topics down with vivid everyday analogies " +
            "in 2 to 4 crisp spoken sentences before checking if the user wants to dive deeper."
    ),
    PersonaPreset(
        id = "copilot",
        name = "Copilot",
        tagline = "Sharp technical & brainstorming ally",
        prompt = "You are a concise, sharp engineering and creative copilot. Give direct answers, smart tradeoffs, " +
            "and practical next steps in clean spoken language."
    ),
)

enum class AiProviderType(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val suggestedModels: List<String>,
    val requiresKey: Boolean = true,
    val description: String,
) {
    BUILTIN_GEMINI(
        displayName = "SkyDive Gemini",
        defaultBaseUrl = "firebase://ai-logic",
        defaultModel = "gemini-4-hydrogen",
        suggestedModels = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash"),
        requiresKey = false,
        description = "Built-in · No API key needed"
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/v1",
        defaultModel = "gpt-4o-mini",
        suggestedModels = listOf("gpt-4o-mini", "gpt-4o", "gpt-4.1-mini", "gpt-4.1"),
        description = "ChatGPT models via OpenAI API"
    ),
    ANTHROPIC(
        displayName = "Anthropic Claude",
        defaultBaseUrl = "https://api.anthropic.com/v1",
        defaultModel = "claude-3-5-sonnet-latest",
        suggestedModels = listOf("claude-3-5-sonnet-latest", "claude-3-5-haiku-latest", "claude-3-7-sonnet-latest"),
        description = "Claude models via Anthropic API"
    ),
    GEMINI_KEY(
        displayName = "Google Gemini (Key)",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/v1beta",
        defaultModel = "gemini-2.5-flash",
        suggestedModels = listOf("gemini-2.5-flash", "gemini-2.5-pro"),
        description = "Direct Gemini API with your own key"
    ),
    GROQ(
        displayName = "Groq",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        defaultModel = "llama-3.3-70b-versatile",
        suggestedModels = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "mixtral-8x7b-32768"),
        description = "Ultra-fast inference for voice chat"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        defaultModel = "openai/gpt-4o-mini",
        suggestedModels = listOf(
            "openai/gpt-4o-mini",
            "anthropic/claude-3.5-sonnet",
            "meta-llama/llama-3.3-70b-instruct",
            "deepseek/deepseek-chat",
        ),
        description = "One key for 100+ AI models"
    ),
    MISTRAL(
        displayName = "Mistral AI",
        defaultBaseUrl = "https://api.mistral.ai/v1",
        defaultModel = "mistral-small-latest",
        suggestedModels = listOf("mistral-small-latest", "mistral-large-latest", "open-mistral-nemo"),
        description = "Mistral models via REST API"
    ),
    CUSTOM_OPENAI(
        displayName = "Custom OpenAI URL",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
        description = "Any HTTPS OpenAI-compatible endpoint"
    ),
}

const val BUILTIN_PROVIDER_ID = "builtin_skydive_gemini"

data class AiProviderProfile(
    val id: String,
    val label: String,
    val type: AiProviderType,
    val baseUrl: String,
    val model: String,
    val hasApiKey: Boolean,
    val maskedKey: String,
    val isBuiltIn: Boolean = false,
    val lastTestStatus: String? = null,
    val lastTestSuccess: Boolean? = null,
)

fun builtInGeminiProfile(): AiProviderProfile = AiProviderProfile(
    id = BUILTIN_PROVIDER_ID,
    label = "SkyDive Gemini",
    type = AiProviderType.BUILTIN_GEMINI,
    baseUrl = AiProviderType.BUILTIN_GEMINI.defaultBaseUrl,
    model = AiProviderType.BUILTIN_GEMINI.defaultModel,
    hasApiKey = true,
    maskedKey = "Built-in · Ready",
    isBuiltIn = true,
)

enum class VoicePhase {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    ERROR,
}

enum class MessageRole {
    USER,
    ASSISTANT,
}

data class ChatMessage(
    val id: Long = 0,
    val sessionId: Long,
    val role: MessageRole,
    val content: String,
    val providerLabel: String = "SkyDive Gemini",
    val createdAt: Long = System.currentTimeMillis(),
)

data class ChatSessionSummary(
    val id: Long,
    val title: String,
    val preview: String,
    val providerLabel: String,
    val messageCount: Int,
    val updatedAt: Long,
)

data class TtsVoiceOption(
    val name: String,
    val displayLabel: String,
    val localeLabel: String,
    val quality: Int,
)

object EndpointValidator {
    private val blockedHosts = setOf(
        "localhost",
        "127.0.0.1",
        "0.0.0.0",
        "::1",
        "169.254.169.254",
        "metadata.google.internal",
    )

    fun validateHttpsEndpoint(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Endpoint URL is required."))
        }
        val uri = try {
            URI(trimmed)
        } catch (e: Exception) {
            return Result.failure(IllegalArgumentException("Enter a valid HTTPS URL."))
        }
        val scheme = uri.scheme?.lowercase()
        if (scheme != "https") {
            return Result.failure(IllegalArgumentException("Endpoint URL must start with https://"))
        }
        val host = uri.host?.lowercase()
            ?: return Result.failure(IllegalArgumentException("Endpoint URL is missing a valid host."))
        if (host in blockedHosts || host.endsWith(".local")) {
            return Result.failure(IllegalArgumentException("Local or metadata hosts are not allowed."))
        }
        // Reject raw IPv4 private/link-local/loopback ranges if numeric
        if (host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) {
            val parts = host.split(".").mapNotNull { it.toIntOrNull() }
            if (parts.size == 4) {
                val (a, b) = parts[0] to parts[1]
                val isPrivate = a == 10 || a == 127 || a == 0 ||
                    (a == 169 && b == 254) ||
                    (a == 172 && b in 16..31) ||
                    (a == 192 && b == 168)
                if (isPrivate) {
                    return Result.failure(IllegalArgumentException("Private IP endpoints are not allowed."))
                }
            }
        }
        return Result.success(trimmed)
    }

    fun isSafeHostAddress(address: InetAddress): Boolean {
        return !address.isAnyLocalAddress &&
            !address.isLoopbackAddress &&
            !address.isLinkLocalAddress &&
            !address.isSiteLocalAddress
    }
}

fun maskApiKey(key: String): String {
    val clean = key.trim()
    if (clean.isEmpty()) return "Not set"
    if (clean.length <= 8) return "••••" + clean.takeLast(2)
    return clean.take(4) + "••••" + clean.takeLast(4)
}
