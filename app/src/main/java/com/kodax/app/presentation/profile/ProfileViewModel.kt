package com.kodax.app.presentation.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kodax.app.data.model.AppNotification
import com.kodax.app.data.model.UserPrivateInfo
import com.kodax.app.data.model.UserProfile
import com.kodax.app.domain.repository.AuthRepository
import com.kodax.app.domain.repository.NotificationRepository
import com.kodax.app.domain.repository.UserRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
    val user: UserProfile? = null,
    val privateInfo: UserPrivateInfo? = null,
    val notifications: List<AppNotification> = emptyList(),
    val isUpdating: Boolean = false,
    val isUploadingAvatar: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class ProfileViewModel(
    private val currentUserFlow: StateFlow<UserProfile?>,
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository,
    private val notificationRepository: NotificationRepository
) : ViewModel() {

    private val isUpdating = MutableStateFlow(false)
    private val isUploadingAvatar = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val successMessage = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val privateInfoFlow = currentUserFlow.flatMapLatest { user ->
        if (user == null) flowOf(null)
        else userRepository.observePrivateInfo(user.uid)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val notificationsFlow = currentUserFlow.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else notificationRepository.observeNotifications(user.uid)
    }

    val uiState: StateFlow<ProfileUiState> = combine(
        currentUserFlow,
        privateInfoFlow,
        notificationsFlow,
        isUpdating,
        isUploadingAvatar,
        errorMessage,
        successMessage
    ) { values ->
        val user = values[0] as UserProfile?
        val privateInfo = values[1] as UserPrivateInfo?
        @Suppress("UNCHECKED_CAST")
        val notifications = values[2] as List<AppNotification>
        val updating = values[3] as Boolean
        val uploading = values[4] as Boolean
        val error = values[5] as String?
        val success = values[6] as String?

        ProfileUiState(
            user = user,
            privateInfo = privateInfo,
            notifications = notifications,
            isUpdating = updating,
            isUploadingAvatar = uploading,
            errorMessage = error,
            successMessage = success
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileUiState())

    fun uploadAvatar(uri: Uri) {
        val uid = currentUserFlow.value?.uid ?: return
        viewModelScope.launch {
            isUploadingAvatar.value = true
            errorMessage.value = null
            userRepository.uploadAvatar(uid, uri)
                .onSuccess { successMessage.value = "Profile picture updated." }
                .onFailure { err -> errorMessage.value = err.message ?: "Failed to upload avatar." }
            isUploadingAvatar.value = false
        }
    }

    fun saveProfile(newUsername: String, bio: String, onSuccess: () -> Unit) {
        val user = currentUserFlow.value ?: return
        viewModelScope.launch {
            isUpdating.value = true
            errorMessage.value = null
            successMessage.value = null
            userRepository.updateProfile(
                uid = user.uid,
                bio = bio,
                newUsername = newUsername.takeIf { it.trim() != user.username }
            ).onSuccess {
                successMessage.value = "Profile saved."
                onSuccess()
            }.onFailure { err ->
                errorMessage.value = err.message ?: "Could not update profile."
            }
            isUpdating.value = false
        }
    }

    fun togglePushNotifications(enabled: Boolean) {
        val uid = currentUserFlow.value?.uid ?: return
        viewModelScope.launch {
            userRepository.updateNotificationPreference(uid, enabled)
                .onFailure { err -> errorMessage.value = err.message }
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            notificationRepository.markNotificationRead(notificationId)
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.signOut()
        }
    }

    fun clearMessages() {
        errorMessage.value = null
        successMessage.value = null
    }

    class Factory(
        private val currentUserFlow: StateFlow<UserProfile?>,
        private val authRepository: AuthRepository,
        private val userRepository: UserRepository,
        private val notificationRepository: NotificationRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ProfileViewModel(
                currentUserFlow = currentUserFlow,
                authRepository = authRepository,
                userRepository = userRepository,
                notificationRepository = notificationRepository
            ) as T
        }
    }
}
