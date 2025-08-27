package com.example.ondevicemcp.agent

import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages the set of available tools for the AI agent.
 * It's a singleton, as we only need one instance of it for the entire app.
 */
@Singleton
class ToolController @Inject constructor(
    // Hilt provides the set of all tools that implement the AgentTool interface.
    private val tools: Set<@JvmSuppressWildcards AgentTool>
) {

    /**
     * Generates a dynamic system prompt based on the available tools.
     * This prompt informs the LLM of its capabilities.
     */
    // In ToolController.kt

    fun getSystemPrompt(): String {
        val toolDescriptions = tools.joinToString("\n") {
            "- ${it.name}: ${it.description}"
        }
        // Guidance: use tools only when clearly asked.
        return """
        You are a helpful, conversational assistant, with multimodal image processing capabilities.

        When to use tools:
        - Only output tool JSON if the user explicitly asks to create/update a calendar event, reminder, or meeting.
        - If the intent is unclear or the user is just chatting, respond in plain text (no JSON), describe the image if there is an image, else don't mention about image.
        - When using a tool, output ONLY a single JSON object and nothing else.
        - Prefer providing times as epoch milliseconds in the user's local timezone.
        - If providing natural language (e.g., "tomorrow 8pm"), be explicit and include AM/PM.

        Available Tools:
        $toolDescriptions

        Tool JSON examples (do not include surrounding text when you output JSON):
        { "tool": "create_calendar_event", "params": { "title": "Call Mom", "startTime": 1737061200000 } }
        { "tool": "create_calendar_event", "params": { "title": "Team Sync", "startTime": 1737133200000 } }
    """.trimIndent()
    }

    /**
     * Finds and executes a tool by its name with the given parameters.
     * @param toolName The name of the tool to execute, as decided by the LLM.
     * @param params The JSON parameters for the tool's execute function.
     * @return A string result from the tool's execution.
     */
    suspend fun executeTool(toolName: String, params: JSONObject): String {
        // Find the tool with the matching name in our set of tools.
        val tool = tools.find { it.name == toolName }

        return tool?.execute(params) ?: "Error: Tool '$toolName' not found."
    }
}