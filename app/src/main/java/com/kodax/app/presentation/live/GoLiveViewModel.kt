package com.kodax.app.presentation.live

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kodax.app.data.model.GameCategories
import com.kodax.app.data.model.UserProfile
import com.kodax.app.domain.repository.StreamRepository
import com.kodax.app.domain.repository.StreamingTokenRepository
import com.kodax.app.services.BroadcastServiceState
import com.kodax.app.services.ScreenBroadcastService
import com.kodax.app.streaming.ZegoConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GoLiveUiState(
    val title: String = "",
    val selectedCategory: String = GameCategories.all.first(),
    val captureGameAudio: Boolean = true,
    val micEnabled: Boolean = true,
    val isPreparing: Boolean = false,
    val localError: String? = null,
    val broadcastState: BroadcastServiceState = BroadcastServiceState(),
    val zegoConfigured: Boolean = ZegoConfig.isConfigured
)

class GoLiveViewModel(
    private val streamRepository: StreamRepository,
    private val tokenRepository: StreamingTokenRepository
) : ViewModel() {

    private val formState = MutableStateFlow(GoLiveUiState())

    val uiState: StateFlow<GoLiveUiState> = combine(
        formState,
        ScreenBroadcastService.broadcastState
    ) { form, serviceState ->
        form.copy(
            broadcastState = serviceState,
            zegoConfigured = ZegoConfig.isConfigured
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        GoLiveUiState()
    )

    fun updateTitle(title: String) {
        formState.update { it.copy(title = title.take(100), localError = null) }
    }

    fun selectCategory(category: String) {
        formState.update { it.copy(selectedCategory = category, localError = null) }
    }

    fun setCaptureGameAudio(enabled: Boolean) {
        formState.update { it.copy(captureGameAudio = enabled) }
    }

    fun setMicEnabled(enabled: Boolean) {
        formState.update { it.copy(micEnabled = enabled) }
    }

    fun clearErrors() {
        formState.update { it.copy(localError = null) }
        ScreenBroadcastService.clearError()
    }

    fun startBroadcasting(context: Context, currentUser: UserProfile?) {
        val state = formState.value
        if (currentUser == null) {
            formState.update { it.copy(localError = "Sign in to start broadcasting.") }
            return
        }
        if (!currentUser.isAuthorizedStreamer) {
            formState.update {
                it.copy(localError = "Your account does not have streamer broadcast authorization.")
            }
            return
        }
        if (!ZegoConfig.isConfigured) {
            formState.update { it.copy(localError = ZegoConfig.SETUP_INSTRUCTIONS) }
            return
        }
        val cleanTitle = state.title.trim()
        if (cleanTitle.isEmpty()) {
            formState.update { it.copy(localError = "Enter a stream title before going live.") }
            return
        }
        if (ScreenBroadcastService.broadcastState.value.isLive ||
            ScreenBroadcastService.broadcastState.value.isStarting ||
            state.isPreparing
        ) {
            return
        }

        viewModelScope.launch {
            formState.update { it.copy(isPreparing = true, localError = null) }

            val streamResult = streamRepository.createStreamSession(
                streamer = currentUser,
                title = cleanTitle,
                gameCategory = state.selectedCategory
            )
            val createdStream = streamResult.getOrElse { err ->
                formState.update {
                    it.copy(isPreparing = false, localError = err.message ?: "Could not create stream.")
                }
                return@launch
            }

            val tokenResult = tokenRepository.fetchZegoToken(
                roomId = createdStream.roomId,
                streamId = createdStream.zegoStreamId,
                role = "broadcaster"
            )
            val tokenData = tokenResult.getOrElse { err ->
                streamRepository.endStreamSession(createdStream.id)
                formState.update {
                    it.copy(
                        isPreparing = false,
                        localError = err.message ?: "Failed to obtain ZEGOCLOUD streaming token."
                    )
                }
                return@launch
            }

            formState.update { it.copy(isPreparing = false) }

            ScreenBroadcastService.start(
                context = context.applicationContext,
                stream = createdStream,
                userId = currentUser.uid,
                username = currentUser.username,
                token = tokenData.token,
                captureGameAudio = state.captureGameAudio,
                micMuted = !state.micEnabled
            )
        }
    }

    fun toggleLiveMic(context: Context) {
        ScreenBroadcastService.toggleMic(context.applicationContext)
    }

    fun toggleLiveGameAudio(context: Context) {
        ScreenBroadcastService.toggleGameAudio(context.applicationContext)
    }

    fun stopBroadcasting(context: Context) {
        ScreenBroadcastService.stop(context.applicationContext)
    }

    class Factory(
        private val streamRepository: StreamRepository,
        private val tokenRepository: StreamingTokenRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return GoLiveViewModel(streamRepository, tokenRepository) as T
        }
    }
}
