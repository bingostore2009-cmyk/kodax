package com.kodax.app.authentication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kodax.app.data.model.UserProfile
import com.kodax.app.domain.repository.AuthRepository
import com.kodax.app.domain.repository.UserRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AuthMode {
    LOGIN,
    SIGN_UP,
    FORGOT_PASSWORD
}

data class AuthUiState(
    val mode: AuthMode = AuthMode.LOGIN,
    val email: String = "",
    val password: String = "",
    val username: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val infoMessage: String? = null
)

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val userRepository: UserRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val currentUser: StateFlow<UserProfile?> = authRepository.currentUidFlow
        .flatMapLatest { uid ->
            if (uid.isNullOrBlank()) flowOf(null)
            else userRepository.observeProfile(uid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isSignedIn: StateFlow<Boolean> = authRepository.currentUidFlow
        .flatMapLatest { flowOf(!it.isNullOrBlank()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), authRepository.currentUid() != null)

    fun setMode(mode: AuthMode) {
        _uiState.update { it.copy(mode = mode, errorMessage = null, infoMessage = null) }
    }

    fun updateEmail(value: String) {
        _uiState.update { it.copy(email = value, errorMessage = null) }
    }

    fun updatePassword(value: String) {
        _uiState.update { it.copy(password = value, errorMessage = null) }
    }

    fun updateUsername(value: String) {
        _uiState.update { it.copy(username = value, errorMessage = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, infoMessage = null) }
    }

    fun submit(onAuthenticated: () -> Unit = {}) {
        val state = _uiState.value
        val email = state.email.trim()
        val password = state.password
        val username = state.username.trim()

        if (email.isEmpty() || !email.contains("@")) {
            _uiState.update { it.copy(errorMessage = "Enter a valid email address.") }
            return
        }

        when (state.mode) {
            AuthMode.LOGIN -> {
                if (password.length < 6) {
                    _uiState.update { it.copy(errorMessage = "Password must be at least 6 characters.") }
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
                    authRepository.signIn(email, password)
                        .onSuccess {
                            _uiState.update { it.copy(isLoading = false, password = "") }
                            onAuthenticated()
                        }
                        .onFailure { err ->
                            _uiState.update {
                                it.copy(isLoading = false, errorMessage = err.message ?: "Login failed.")
                            }
                        }
                }
            }

            AuthMode.SIGN_UP -> {
                if (!Regex("^[a-zA-Z0-9_]{3,24}$").matches(username)) {
                    _uiState.update {
                        it.copy(errorMessage = "Username must be 3-24 characters (letters, numbers, _).")
                    }
                    return
                }
                if (password.length < 6) {
                    _uiState.update { it.copy(errorMessage = "Password must be at least 6 characters.") }
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
                    authRepository.signUp(email, password, username)
                        .onSuccess {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    password = "",
                                    infoMessage = "Account created. Verification email sent."
                                )
                            }
                            onAuthenticated()
                        }
                        .onFailure { err ->
                            _uiState.update {
                                it.copy(isLoading = false, errorMessage = err.message ?: "Sign up failed.")
                            }
                        }
                }
            }

            AuthMode.FORGOT_PASSWORD -> {
                viewModelScope.launch {
                    _uiState.update { it.copy(isLoading = true, errorMessage = null, infoMessage = null) }
                    authRepository.sendPasswordReset(email)
                        .onSuccess {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    infoMessage = "Password reset link sent to $email."
                                )
                            }
                        }
                        .onFailure { err ->
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    errorMessage = err.message ?: "Could not send reset email."
                                )
                            }
                        }
                }
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
        }
    }

    class Factory(
        private val authRepository: AuthRepository,
        private val userRepository: UserRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AuthViewModel(authRepository, userRepository) as T
        }
    }
}
