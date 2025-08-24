package com.example.ondevicemcp.agent

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import javax.inject.Inject

/**
 * The main entry point for interacting with the AI agent.
 * This repository hides the complexity of managing the LLM and the ToolController.
 */
class AgentRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val toolController: ToolController
){
    //this llminference instance is heavy, hence initialized lazily
    private var llm: LlmInference? = null

    //simple flag to check if model is ready
    val isModelReady: Boolean
        get() = llm != null

    suspend fun initialize(){
        if(llm == null){
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath("/data/local/tmp/llm/phi-3-mini-4k-instruct.Q4_K_M.gguf")
                .build()
            llm = LlmInference.createFromOptions(context, options)
        }
    }

    suspend fun getResponse(userInput: String): String {
        if (llm == null) {
            return "Error: LLM not initialized. Call initialize() first."
        }

        return try {
            val systemPrompt = toolController.getSystemPrompt()
            val fullPrompt = "$systemPrompt\n\nUser Question: $userInput"

            val rawResponse = llm!!.generateResponse(fullPrompt)

            try {
                val jsonResponse = JSONObject(rawResponse)
                val toolName = jsonResponse.getString("tool")
                val params = jsonResponse.getJSONObject("params")
                toolController.executeTool(toolName, params)
            } catch (e: Exception) {
                rawResponse
            }
        } catch (e: Exception) {
            "An error occurred: ${e.message}"
        }
    }
}