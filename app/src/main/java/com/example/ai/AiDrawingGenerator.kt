package com.example.ai

import android.util.Log
import com.example.actions.AiDrawingResult
import com.example.actions.DrawStroke
import com.example.actions.NormalizedPoint
import com.example.core.isFirebaseInitialized
import com.example.data.AiProviderProfile
import com.example.data.AiProviderType
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "AiDrawingGenerator"
private const val PRIMARY_TIMEOUT_MS = 28_000L
private const val FALLBACK_TIMEOUT_MS = 32_000L

private val DRAWING_SYSTEM_PROMPT = """
You are SkyDive Art Engine. You draw crisp, vibrant, recognizable vector illustrations on a 1000x1000 dark midnight canvas (#0A1120 background).
Output ONLY valid JSON matching the requested schema.
Design rules:
- Coordinate space: x from 0 (left) to 1000 (right), y from 0 (top) to 1000 (bottom). Keep main artwork centered with generous margin (100..900).
- Use 10 to 32 strokes for rich, recognizable illustrations (shapes, layered fills first, then bright outlines & details).
- Use vivid luminous colors that pop on dark navy (#5CE1FF, #7C9EFF, #FFC857, #FF7A8A, #34F5C5, #B388FF, #FFFFFF, #FF9F43, #4ADE80, #F472B6, #38BDF8).
- For filled shapes (sun, roof, mountain, flower petals, body, leaves), set filled=true and closed=true with 4 to 20 smooth perimeter points.
- For outlines, whiskers, rays, stems, stars, smiles, set filled=false and closed=false with smooth points.
- Keep strokeWidth between 4 and 20.
- Set spokenReply to ONE upbeat, short spoken sentence describing what you drew.
""".trimIndent()

class AiDrawingGenerator(private val aiService: AiService) {

    private val drawingSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short 2-4 word artwork title"),
            "spokenReply" to Schema.string(description = "One friendly spoken sentence describing the drawing"),
            "strokes" to Schema.array(
                description = "Ordered list of vector drawing strokes painted from back to front",
                items = Schema.obj(
                    properties = mapOf(
                        "label" to Schema.string(description = "What part this stroke draws, e.g. sun, roof, eye"),
                        "colorHex" to Schema.string(description = "Hex color string like #5CE1FF"),
                        "strokeWidth" to Schema.double(description = "Line width from 4 to 22"),
                        "filled" to Schema.boolean(description = "True to fill inside the closed shape"),
                        "closed" to Schema.boolean(description = "True to connect last point back to first"),
                        "points" to Schema.array(
                            description = "Ordered points along the stroke on a 0..1000 coordinate grid",
                            items = Schema.obj(
                                properties = mapOf(
                                    "x" to Schema.double(description = "X coordinate 0..1000"),
                                    "y" to Schema.double(description = "Y coordinate 0..1000"),
                                )
                            )
                        ),
                    ),
                    optionalProperties = listOf("label"),
                )
            )
        )
    )

    private fun drawingConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = drawingSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryDrawingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = drawingConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(DRAWING_SYSTEM_PROMPT) },
        )
    }

    private val fallbackDrawingModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = drawingConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(DRAWING_SYSTEM_PROMPT) },
        )
    }

    suspend fun generateDrawing(
        profile: AiProviderProfile,
        apiKey: String?,
        userPrompt: String,
        existingLabels: List<String>,
        append: Boolean,
    ): AiDrawingResult {
        val instruction = buildString {
            if (append && existingLabels.isNotEmpty()) {
                append("Existing drawing already has: ${existingLabels.distinct().take(12).joinToString(", ")}. ")
                append("ADD new strokes harmoniously without covering everything up. Request: $userPrompt")
            } else {
                append("Draw a vibrant, recognizable illustration of: $userPrompt")
            }
        }

        val jsonText = if (profile.type == AiProviderType.BUILTIN_GEMINI) {
            generateWithFirebase(instruction)
        } else {
            val schemaHint = """
Return ONLY raw JSON (no markdown fences) with this exact shape:
{"title":"...","spokenReply":"...","strokes":[{"label":"...","colorHex":"#5CE1FF","strokeWidth":8,"filled":false,"closed":false,"points":[{"x":200,"y":200}]}]}
$instruction
""".trimIndent()
            aiService.streamReply(
                profile = profile,
                apiKey = apiKey,
                systemPrompt = DRAWING_SYSTEM_PROMPT,
                history = emptyList(),
                userMessage = schemaHint,
                onChunk = { _, _ -> },
            )
        }

        return parseDrawingJson(jsonText, userPrompt)
    }

    private suspend fun generateWithFirebase(instruction: String): String {
        if (!isFirebaseInitialized()) {
            throw IllegalStateException(
                "SkyDive Gemini isn't configured in this APK build (missing google-services.json). " +
                    "Open Keys to select a provider with your own API key (Google Gemini (Key), OpenAI, Groq, OpenRouter, or Mistral)."
            )
        }
        val block: suspend (GenerativeModel) -> String = { model ->
            val buffer = StringBuilder()
            model.generateContentStream(instruction).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
        return try {
            withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryDrawingModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary drawing model timed out; falling back", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackDrawingModel) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is RequestTimeoutException || e is QuotaExceededException ||
                (e is ServerException && ("503" in e.message.orEmpty() || "429" in e.message.orEmpty() || "overloaded" in e.message.orEmpty().lowercase()))
            ) {
                Log.w(TAG, "Primary drawing model transient failure; falling back", e)
                withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackDrawingModel) }
            } else {
                throw e
            }
        }
    }

    private fun parseDrawingJson(rawText: String, fallbackPrompt: String): AiDrawingResult {
        // Third-party BYOK providers may occasionally wrap JSON in code fences.
        val cleaned = rawText.trim().let { text ->
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start >= 0 && end > start) text.substring(start, end + 1) else text
        }
        val json = JSONObject(cleaned)
        val title = json.optString("title", fallbackPrompt.replaceFirstChar { it.uppercase() }.take(32))
            .ifBlank { "SkyDive Sketch" }
        val spoken = json.optString("spokenReply", "I'm drawing $title for you!")
            .ifBlank { "I'm drawing $title for you!" }

        val strokesArray = json.optJSONArray("strokes")
            ?: throw IllegalStateException("AI did not return any drawing strokes.")

        val strokes = mutableListOf<DrawStroke>()
        for (i in 0 until strokesArray.length()) {
            val sObj = strokesArray.optJSONObject(i) ?: continue
            val rawColor = sObj.optString("colorHex", "#5CE1FF").trim()
            val safeColor = if (rawColor.matches(Regex("^#[0-9A-Fa-f]{6}$"))) rawColor else "#5CE1FF"
            val width = sObj.optDouble("strokeWidth", 8.0).toFloat().coerceIn(3f, 26f)
            val filled = sObj.optBoolean("filled", false)
            val closed = sObj.optBoolean("closed", filled)
            val label = sObj.optString("label", "")
            val ptsArr = sObj.optJSONArray("points") ?: continue
            val pts = mutableListOf<NormalizedPoint>()
            for (p in 0 until ptsArr.length()) {
                val pObj = ptsArr.optJSONObject(p) ?: continue
                val x = pObj.optDouble("x", -1.0).toFloat()
                val y = pObj.optDouble("y", -1.0).toFloat()
                if (x.isFinite() && y.isFinite()) {
                    pts.add(NormalizedPoint(x.coerceIn(0f, 1000f), y.coerceIn(0f, 1000f)))
                }
            }
            if (pts.size >= 2) {
                strokes.add(
                    DrawStroke(
                        id = "${UUID.randomUUID()}_$i",
                        colorHex = safeColor,
                        strokeWidth = width,
                        filled = filled && pts.size >= 3,
                        closed = closed,
                        points = pts,
                        isUserDrawn = false,
                        label = label,
                    )
                )
            }
        }
        if (strokes.isEmpty()) {
            throw IllegalStateException("AI returned empty artwork. Try a simpler drawing prompt.")
        }
        return AiDrawingResult(title = title, spokenReply = spoken, strokes = strokes)
    }
}
