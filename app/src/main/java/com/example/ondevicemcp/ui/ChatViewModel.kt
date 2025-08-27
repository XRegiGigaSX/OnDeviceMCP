package com.example.ondevicemcp.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ondevicemcp.agent.AgentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

//represent single chat message
data class ChatMessage(
    val message: String,
    val isFromUser: Boolean,
    val image: Bitmap? = null
)
//represent chat UI state
data class ChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = false
)

//viewmodel class
@HiltViewModel
class ChatViewModel @Inject constructor(
    private val agentRepository: AgentRepository
) : ViewModel() {
    //MutableStateFlow: This is the modern
    // Android way to hold and manage state that the UI can observe.
    private val _uiState = MutableStateFlow(ChatUiState())
    val uiState: StateFlow<ChatUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            agentRepository.initialize()

            // Create the welcome message
            val welcomeMessage = ChatMessage(
                message = "Hi there! What can I do for you?",
                isFromUser = false
            )

            // Update the UI state with the welcome message and set loading to false
            _uiState.update {
                it.copy(
                    isLoading = false,
                    messages = it.messages + welcomeMessage
                )
            }
        }
    }
    fun sendMessage(userInput: String, image: Bitmap? = null) {
        // Add the user's message to the chat history immediately
        val userMessage = ChatMessage(userInput, isFromUser = true, image = image)
        _uiState.update { it.copy(messages = it.messages + userMessage) }

        // --- NEW GUARD CLAUSE ---
        // Check if the agent is ready before proceeding.
        if (!agentRepository.isModelReady) {
            val agentMessage = ChatMessage(
                "The AI model is still initializing. Please wait a moment.",
                isFromUser = false
            )
            _uiState.update { it.copy(messages = it.messages + agentMessage) }
            return // Stop the function here
        }
        // --- END OF NEW LOGIC ---

        // Launch a coroutine to get the agent's response
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val agentResponse = agentRepository.getResponse(userInput, image)
            val agentMessage = ChatMessage(agentResponse, isFromUser = false)
            _uiState.update {
                it.copy(
                    messages = it.messages + agentMessage,
                    isLoading = false
                )
            }
        }
    }
}
