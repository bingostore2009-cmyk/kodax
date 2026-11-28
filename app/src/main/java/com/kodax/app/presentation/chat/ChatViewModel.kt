package com.kodax.app.presentation.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kodax.app.data.model.Conversation
import com.kodax.app.data.model.DirectMessage
import com.kodax.app.data.model.UserProfile
import com.kodax.app.domain.repository.ChatRepository
import com.kodax.app.domain.repository.UserRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatListUiState(
    val isLoading: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<UserProfile> = emptyList(),
    val isSearching: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val totalUnreadCount: Long = 0L,
    val errorMessage: String? = null
)

class ChatViewModel(
    private val currentUidFlow: StateFlow<UserProfile?>,
    private val chatRepository: ChatRepository,
    private val userRepository: UserRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val searchResults = MutableStateFlow<List<UserProfile>>(emptyList())
    private val isSearching = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val activeConversationId = MutableStateFlow<String?>(null)
    private val activeConversation = MutableStateFlow<Conversation?>(null)
    private val messageDraft = MutableStateFlow("")

    @OptIn(ExperimentalCoroutinesApi::class)
    private val conversationsFlow = currentUidFlow.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else chatRepository.observeConversations(user.uid)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<DirectMessage>> = activeConversationId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else chatRepository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentThreadConversation: StateFlow<Conversation?> = combine(
        activeConversation,
        conversationsFlow,
        activeConversationId
    ) { direct, list, id ->
        list.firstOrNull { it.id == id } ?: direct
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val draftText: StateFlow<String> = messageDraft

    val listUiState: StateFlow<ChatListUiState> = combine(
        conversationsFlow,
        searchQuery,
        searchResults,
        isSearching,
        errorMessage,
        currentUidFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val conversations = values[0] as List<Conversation>
        val query = values[1] as String
        @Suppress("UNCHECKED_CAST")
        val results = values[2] as List<UserProfile>
        val searching = values[3] as Boolean
        val error = values[4] as String?
        val currentUser = values[5] as UserProfile?

        val totalUnread = if (currentUser != null) {
            conversations.sumOf { it.unreadFor(currentUser.uid) }
        } else 0L

        ChatListUiState(
            isLoading = false,
            searchQuery = query,
            searchResults = results,
            isSearching = searching,
            conversations = conversations,
            totalUnreadCount = totalUnread,
            errorMessage = error
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChatListUiState())

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
        if (query.trim().isEmpty()) {
            searchResults.value = emptyList()
            isSearching.value = false
            return
        }
        viewModelScope.launch {
            isSearching.value = true
            userRepository.searchUsersByUsername(query, currentUidFlow.value?.uid)
                .onSuccess { searchResults.value = it }
                .onFailure { err -> errorMessage.value = err.message }
            isSearching.value = false
        }
    }

    fun startChatWithUser(targetUser: UserProfile, onOpened: (String) -> Unit) {
        val me = currentUidFlow.value ?: return
        viewModelScope.launch {
            chatRepository.getOrCreateConversation(me, targetUser)
                .onSuccess { conv ->
                    activeConversation.value = conv
                    activeConversationId.value = conv.id
                    searchQuery.value = ""
                    searchResults.value = emptyList()
                    onOpened(conv.id)
                }
                .onFailure { err -> errorMessage.value = err.message }
        }
    }

    fun openConversation(conversationId: String, conversation: Conversation? = null) {
        activeConversationId.value = conversationId
        if (conversation != null) {
            activeConversation.value = conversation
        }
        val uid = currentUidFlow.value?.uid ?: return
        viewModelScope.launch {
            chatRepository.markConversationRead(conversationId, uid)
        }
    }

    fun markActiveThreadRead() {
        val id = activeConversationId.value ?: return
        val uid = currentUidFlow.value?.uid ?: return
        viewModelScope.launch {
            chatRepository.markConversationRead(id, uid)
        }
    }

    fun updateMessageDraft(text: String) {
        messageDraft.value = text.take(1000)
    }

    fun sendMessage() {
        val conv = currentThreadConversation.value ?: return
        val sender = currentUidFlow.value ?: return
        val recipientUid = conv.otherParticipantId(sender.uid)
        val text = messageDraft.value.trim()
        if (text.isEmpty() || recipientUid.isEmpty()) return

        messageDraft.value = ""
        viewModelScope.launch {
            chatRepository.sendMessage(
                conversation = conv,
                senderUid = sender.uid,
                recipientUid = recipientUid,
                text = text
            ).onFailure { err -> errorMessage.value = err.message }
        }
    }

    fun clearError() {
        errorMessage.value = null
    }

    class Factory(
        private val currentUserFlow: StateFlow<UserProfile?>,
        private val chatRepository: ChatRepository,
        private val userRepository: UserRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChatViewModel(currentUserFlow, chatRepository, userRepository) as T
        }
    }
}
