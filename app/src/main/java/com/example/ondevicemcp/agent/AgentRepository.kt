package com.example.ondevicemcp.agent

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession.LlmInferenceSessionOptions
import com.google.mediapipe.tasks.genai.llminference.GraphOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import java.time.ZoneId
import java.time.ZonedDateTime

@Singleton
class AgentRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val toolController: ToolController
) {
    private var llm: LlmInference? = null

    val isModelReady: Boolean
        get() = llm != null

    suspend fun initialize() {
        if (llm == null) {
//            val cacheDir = File(context.cacheDir, "llm_cache").apply { mkdirs() }
            // Using your new external file path
            val modelFile = File(
                requireNotNull(context.getExternalFilesDir("llm")),
                "gemma_3n_E2B_it_int4.task"
//                "gemma3_1b_it_int4.task"
            )

            try {
                val options = LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(modelFile.absolutePath)
                    .setPreferredBackend(LlmInference.Backend.CPU) // Corrected enum
                    .setMaxTokens(4096)
                    .setMaxNumImages(1)
                    .build()
                llm = LlmInference.createFromOptions(context, options)
            } catch (e: Exception) {
                Log.e("AgentRepository", "Failed to initialize LLM: ${e.message}")
            }
        }
    }

    suspend fun getResponse(userInput: String, image: Bitmap? = null): String {
        if (llm == null) {
            return "Error: LLM not initialized. Call initialize() first."
        }

        return try {
            val systemPrompt = toolController.getSystemPrompt()
            val timeContext = buildCalendarTimeContextIfNeeded(userInput)

            // --- THIS BLOCK IS UPDATED ---
            val fullPrompt = buildString {
                append(systemPrompt)
                if (timeContext.isNotEmpty()) {
                    append('\n')
                    append(timeContext)
                }
                append("\n\nUser Question: ")
                // Add a textual hint for the model when an image is present
                if (image != null) {
                    append("[IMAGE ATTACHED] ")
                }
                append(userInput)
            }
            // --- END OF UPDATE ---

            val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setGraphOptions(GraphOptions.builder().setEnableVisionModality(image != null).build())
                .build()

            val session = LlmInferenceSession.createFromOptions(llm!!, sessionOptions)
            session.addQueryChunk(fullPrompt)
            if (image != null) {
                val mpImage = BitmapImageBuilder(image).build()
                session.addImage(mpImage)
            }
            val rawResponse = session.generateResponse()

            // Try to parse tool invocation from response
            parseToolInvocation(rawResponse)?.let { (toolName, params) ->
                // Inject time context only for calendar-related tools
                if (toolName == "create_calendar_event") {
                    try {
                        params.put("nowEpochMs", System.currentTimeMillis())
                        params.put("zoneId", ZoneId.systemDefault().id)
                    } catch (_: Exception) {}
                }
                return toolController.executeTool(toolName, params)
            }

            rawResponse
        } catch (e: Exception) {
            "An error occurred: ${e.message}"
        }
    }

    private fun buildCalendarTimeContextIfNeeded(userInput: String): String {
        if (!isCalendarIntent(userInput)) return ""
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val zdt = ZonedDateTime.now(zone)
        val offsetMinutes = zdt.offset.totalSeconds / 60
        return "Context for calendar/tool computations: nowEpochMs=$now, zone='${zone.id}', offsetMinutes=$offsetMinutes"
    }

    private fun isCalendarIntent(text: String): Boolean {
        val t = text.lowercase()
        val keywords = listOf(
            "calendar", "event", "schedule", "meeting", "remind", "appointment",
            "today", "tomorrow", "tonight", "morning", "evening", "pm", "am",
            "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"
        )
        return keywords.any { t.contains(it) }
    }

    private fun parseToolInvocation(text: String): Pair<String, JSONObject>? {
        val cleaned = stripCodeFences(text).trim()
        val jsonString = when {
            cleaned.startsWith("{") -> cleaned
            else -> extractFirstJsonObject(cleaned) ?: return null
        }
        return try {
            val obj = JSONObject(jsonString)
            val toolName = when {
                obj.has("tool") -> obj.getString("tool")
                obj.has("action") -> obj.getString("action")
                obj.has("name") -> obj.getString("name")
                else -> return null
            }
            val params = when {
                obj.has("params") -> obj.get("params")
                obj.has("arguments") -> obj.get("arguments")
                obj.has("args") -> obj.get("args")
                obj.has("parameters") -> obj.get("parameters")
                else -> null
            }
            val paramsObj = when (params) {
                is JSONObject -> params
                is String -> runCatching { JSONObject(params) }.getOrNull()
                else -> null
            } ?: JSONObject()
            Pair(toolName, paramsObj)
        } catch (e: Exception) {
            Log.d("AgentRepository", "Failed to parse tool JSON: ${e.message}")
            null
        }
    }

    private fun stripCodeFences(text: String): String {
        var t = text.trim()
        if (t.startsWith("```") && t.endsWith("```")) {
            t = t.removePrefix("```")
            // remove optional language tag like json
            val firstNewline = t.indexOf('\n')
            if (firstNewline != -1) {
                t = t.substring(firstNewline + 1)
            }
            t = t.removeSuffix("```")
        }
        return t
    }

    private fun extractFirstJsonObject(text: String): String? {
        var depth = 0
        var start = -1
        for (i in text.indices) {
            val c = text[i]
            if (c == '{') {
                if (depth == 0) start = i
                depth++
            } else if (c == '}') {
                if (depth > 0) depth--
                if (depth == 0 && start != -1) {
                    return text.substring(start, i + 1)
                }
            }
        }
        return null
    }
}
