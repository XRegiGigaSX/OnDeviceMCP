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
    fun getSystemPrompt(): String {
        val toolDescriptions = tools.joinToString("\n") {
            "- ${it.name}: ${it.description}"
        }
        return """
            You are a helpful assistant. You have access to the following tools.
            To use a tool, respond ONLY with a valid JSON object with "tool" and "params" keys.

            Available Tools:
            $toolDescriptions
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