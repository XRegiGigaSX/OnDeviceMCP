package com.example.ondevicemcp.ui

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

class ChatViewModel {
    //represent single chat message
    data class ChatMessage(
        val message: String,
        val isFromUser: Boolean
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
            // Initialize the agent as soon as the ViewModel is created
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true) }
                agentRepository.initialize()
                _uiState.update { it.copy(isLoading = false) }
            }
        }
        fun sendMessage(userInput: String) {
            // Add the user's message to the chat history
            val userMessage = ChatMessage(userInput, isFromUser = true)
            _uiState.update { it.copy(messages = it.messages + userMessage) }

            // Launch a coroutine to get the agent's response
            viewModelScope.launch {
                _uiState.update { it.copy(isLoading = true) }
                val agentResponse = agentRepository.getResponse(userInput)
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
}