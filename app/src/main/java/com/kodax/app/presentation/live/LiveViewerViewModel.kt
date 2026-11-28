package com.kodax.app.presentation.live

import android.view.TextureView
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kodax.app.data.model.Conversation
import com.kodax.app.data.model.DirectMessage
import com.kodax.app.data.model.LiveStream
import com.kodax.app.data.model.StreamComment
import com.kodax.app.data.model.UserProfile
import com.kodax.app.domain.repository.ChatRepository
import com.kodax.app.domain.repository.StreamRepository
import com.kodax.app.domain.repository.StreamingTokenRepository
import com.kodax.app.domain.repository.UserRepository
import com.kodax.app.streaming.ZegoConfig
import com.kodax.app.streaming.ZegoConnectionState
import com.kodax.app.streaming.ZegoEngineManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

data class FloatingCommentItem(
    val comment: StreamComment,
    val expiresAtMs: Long
)

data class LiveViewerUiState(
    val stream: LiveStream? = null,
    val streamerProfile: UserProfile? = null,
    val floatingComments: List<FloatingCommentItem> = emptyList(),
    val connectionState: ZegoConnectionState = ZegoConnectionState.IDLE,
    val isVideoPlaying: Boolean = false,
    val commentDraft: String = "",
    val quickMessageDraft: String = "",
    val isQuickMessageOpen: Boolean = false,
    val quickConversation: Conversation? = null,
    val quickMessages: List<DirectMessage> = emptyList(),
    val errorMessage: String? = null,
    val zegoConfigured: Boolean = ZegoConfig.isConfigured
)

class LiveViewerViewModel(
    private val streamId: String,
    private val streamRepository: StreamRepository,
    private val userRepository: UserRepository,
    private val chatRepository: ChatRepository,
    private val tokenRepository: StreamingTokenRepository,
    private val zegoEngineManager: ZegoEngineManager
) : ViewModel() {

    private val guestId = "guest_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    private var activeViewerRecordId: String? = null
    private var hasStartedPlayback = false
    private var heartbeatJob: Job? = null

    private val commentDraft = MutableStateFlow("")
    private val quickMessageDraft = MutableStateFlow("")
    private val isQuickMessageOpen = MutableStateFlow(false)
    private val quickConversation = MutableStateFlow<Conversation?>(null)
    private val localError = MutableStateFlow<String?>(null)
    private val currentTimeTicker = MutableStateFlow(System.currentTimeMillis())
    private val firstSeenCommentTimes = mutableMapOf<String, Long>()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val quickMessagesFlow = quickConversation.flatMapLatest { conv ->
        if (conv == null) flowOf(emptyList())
        else chatRepository.observeMessages(conv.id)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val streamerProfileFlow = streamRepository.observeStream(streamId).flatMapLatest { stream ->
        if (stream == null || stream.streamerId.isBlank()) flowOf(null)
        else userRepository.observeProfile(stream.streamerId)
    }

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(500L)
                currentTimeTicker.value = System.currentTimeMillis()
            }
        }
    }

    val uiState: StateFlow<LiveViewerUiState> = combine(
        streamRepository.observeStream(streamId),
        streamerProfileFlow,
        streamRepository.observeStreamComments(streamId),
        zegoEngineManager.connectionState,
        zegoEngineManager.isPlaying,
        commentDraft,
        quickMessageDraft,
        isQuickMessageOpen,
        quickConversation,
        quickMessagesFlow,
        localError,
        zegoEngineManager.statusError,
        currentTimeTicker
    ) { values ->
        val stream = values[0] as LiveStream?
        val streamer = values[1] as UserProfile?
        @Suppress("UNCHECKED_CAST")
        val comments = values[2] as List<StreamComment>
        val connState = values[3] as ZegoConnectionState
        val isPlaying = values[4] as Boolean
        val draft = values[5] as String
        val quickDraft = values[6] as String
        val quickOpen = values[7] as Boolean
        val conv = values[8] as Conversation?
        @Suppress("UNCHECKED_CAST")
        val qMessages = values[9] as List<DirectMessage>
        val err = values[10] as String?
        val zegoErr = values[11] as String?
        val now = values[12] as Long

        // Track arrival time of each comment and expire floating comments automatically after 5.5s
        val activeFloating = comments.mapNotNull { c ->
            val seenAt = firstSeenCommentTimes.getOrPut(c.id) { now }
            val expiresAt = seenAt + COMMENT_TTL_MS
            if (now <= expiresAt) FloatingCommentItem(c, expiresAt) else null
        }.takeLast(5)

        LiveViewerUiState(
            stream = stream,
            streamerProfile = streamer,
            floatingComments = activeFloating,
            connectionState = connState,
            isVideoPlaying = isPlaying,
            commentDraft = draft,
            quickMessageDraft = quickDraft,
            isQuickMessageOpen = quickOpen,
            quickConversation = conv,
            quickMessages = qMessages,
            errorMessage = err ?: zegoErr,
            zegoConfigured = ZegoConfig.isConfigured
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        LiveViewerUiState()
    )

    fun attachAndPlay(
        stream: LiveStream,
        currentUser: UserProfile?,
        textureView: TextureView
    ) {
        if (hasStartedPlayback || !stream.isLive) return
        hasStartedPlayback = true

        viewModelScope.launch {
            val viewerUid = currentUser?.uid ?: guestId
            val viewerName = currentUser?.username ?: "Guest"

            if (currentUser != null) {
                streamRepository.joinAsViewer(stream.id, currentUser).onSuccess { recordId ->
                    activeViewerRecordId = recordId
                    startHeartbeat(recordId)
                }
            }

            if (!ZegoConfig.isConfigured) {
                localError.value = ZegoConfig.SETUP_INSTRUCTIONS
                return@launch
            }

            val tokenResult = tokenRepository.fetchZegoToken(
                roomId = stream.roomId,
                streamId = stream.id,
                role = "viewer",
                guestViewerId = if (currentUser == null) guestId else null
            )

            tokenResult.onSuccess { res ->
                zegoEngineManager.startViewingStream(
                    roomId = stream.roomId,
                    streamId = stream.zegoStreamId,
                    userId = viewerUid,
                    username = viewerName,
                    token = res.token,
                    textureView = textureView,
                    isGuest = currentUser == null
                )
            }.onFailure { err ->
                localError.value = err.message ?: "Unable to join live stream."
            }
        }
    }

    private fun startHeartbeat(viewerRecordId: String) {
        heartbeatJob?.cancel()
        heartbeatJob = viewModelScope.launch {
            while (isActive) {
                delay(20_000L)
                streamRepository.sendViewerHeartbeat(viewerRecordId)
            }
        }
    }

    fun updateCommentDraft(value: String) {
        commentDraft.value = value.take(240)
    }

    fun submitComment(currentUser: UserProfile?) {
        if (currentUser == null) {
            localError.value = "Sign in to send live comments."
            return
        }
        val text = commentDraft.value.trim()
        if (text.isEmpty()) return

        commentDraft.value = ""
        viewModelScope.launch {
            streamRepository.postComment(streamId, currentUser, text)
                .onFailure { err -> localError.value = err.message }
        }
    }

    fun sendLike(currentUser: UserProfile?) {
        if (currentUser == null) {
            localError.value = "Sign in to like live streams."
            return
        }
        viewModelScope.launch {
            streamRepository.sendLike(streamId)
        }
    }

    fun openQuickMessagePanel(currentUser: UserProfile?) {
        if (currentUser == null) {
            localError.value = "Sign in to message streamers."
            return
        }
        val streamer = uiState.value.streamerProfile ?: return
        if (streamer.uid == currentUser.uid) return

        isQuickMessageOpen.value = true
        viewModelScope.launch {
            chatRepository.getOrCreateConversation(currentUser, streamer)
                .onSuccess { conv ->
                    quickConversation.value = conv
                    chatRepository.markConversationRead(conv.id, currentUser.uid)
                }
                .onFailure { err -> localError.value = err.message }
        }
    }

    fun closeQuickMessagePanel() {
        isQuickMessageOpen.value = false
    }

    fun updateQuickMessageDraft(value: String) {
        quickMessageDraft.value = value.take(1000)
    }

    fun sendQuickMessage(currentUser: UserProfile?) {
        val conv = quickConversation.value ?: return
        val streamer = uiState.value.streamerProfile ?: return
        val sender = currentUser ?: return
        val text = quickMessageDraft.value.trim()
        if (text.isEmpty()) return

        quickMessageDraft.value = ""
        viewModelScope.launch {
            chatRepository.sendMessage(
                conversation = conv,
                senderUid = sender.uid,
                recipientUid = streamer.uid,
                text = text
            ).onFailure { err -> localError.value = err.message }
        }
    }

    fun clearError() {
        localError.value = null
    }

    fun leaveStream() {
        heartbeatJob?.cancel()
        val zegoStreamId = uiState.value.stream?.zegoStreamId
        zegoEngineManager.stopViewingStream(zegoStreamId)
        val recordId = activeViewerRecordId
        if (recordId != null) {
            activeViewerRecordId = null
            viewModelScope.launch {
                streamRepository.leaveAsViewer(streamId, recordId)
            }
        }
    }

    override fun onCleared() {
        heartbeatJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val streamId: String,
        private val streamRepository: StreamRepository,
        private val userRepository: UserRepository,
        private val chatRepository: ChatRepository,
        private val tokenRepository: StreamingTokenRepository,
        private val zegoEngineManager: ZegoEngineManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LiveViewerViewModel(
                streamId = streamId,
                streamRepository = streamRepository,
                userRepository = userRepository,
                chatRepository = chatRepository,
                tokenRepository = tokenRepository,
                zegoEngineManager = zegoEngineManager
            ) as T
        }
    }

    companion object {
        private const val COMMENT_TTL_MS = 5500L
    }
}
