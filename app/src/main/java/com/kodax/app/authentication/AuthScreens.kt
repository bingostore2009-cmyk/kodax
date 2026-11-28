package com.kodax.app.authentication

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kodax.app.presentation.theme.GlassCard
import com.kodax.app.presentation.theme.IntegrationSetupNotice
import com.kodax.app.presentation.theme.KodaxBlack
import com.kodax.app.presentation.theme.KodaxErrorBanner
import com.kodax.app.presentation.theme.KodaxGlassButton
import com.kodax.app.presentation.theme.KodaxPrimaryButton
import com.kodax.app.presentation.theme.KodaxTextField
import com.kodax.app.presentation.theme.KodaxTextSecondary
import com.kodax.app.presentation.theme.KodaxWhite

@Composable
fun AuthScreen(
    viewModel: AuthViewModel,
    firebaseConfigured: Boolean,
    firebaseSetupMessage: String?,
    onAuthenticated: () -> Unit,
    onContinueAsGuest: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var passwordVisible by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "KODAX",
                style = MaterialTheme.typography.displaySmall.copy(
                    letterSpacing = 6.sp,
                    fontWeight = FontWeight.Black
                ),
                color = KodaxWhite
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = when (state.mode) {
                    AuthMode.LOGIN -> "Sign in to chat, follow streamers, and broadcast live gameplay."
                    AuthMode.SIGN_UP -> "Claim your unique @handle and join KODAX live arenas."
                    AuthMode.FORGOT_PASSWORD -> "Reset your account password via email."
                },
                style = MaterialTheme.typography.bodyMedium
            )

            if (!firebaseConfigured && firebaseSetupMessage != null) {
                Spacer(Modifier.height(16.dp))
                IntegrationSetupNotice(
                    title = "Firebase Setup Required",
                    message = firebaseSetupMessage
                )
            }

            Spacer(Modifier.height(24.dp))

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                if (state.mode == AuthMode.SIGN_UP) {
                    KodaxTextField(
                        value = state.username,
                        onValueChange = viewModel::updateUsername,
                        label = "UNIQUE USERNAME",
                        placeholder = "e.g. shadow_ace",
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next
                        )
                    )
                    Spacer(Modifier.height(14.dp))
                }

                KodaxTextField(
                    value = state.email,
                    onValueChange = viewModel::updateEmail,
                    label = "EMAIL ADDRESS",
                    placeholder = "gamer@kodax.gg",
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = if (state.mode == AuthMode.FORGOT_PASSWORD) ImeAction.Done else ImeAction.Next
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (state.mode == AuthMode.FORGOT_PASSWORD) {
                                viewModel.submit(onAuthenticated)
                            }
                        }
                    )
                )

                if (state.mode != AuthMode.FORGOT_PASSWORD) {
                    Spacer(Modifier.height(14.dp))
                    KodaxTextField(
                        value = state.password,
                        onValueChange = viewModel::updatePassword,
                        label = "PASSWORD",
                        placeholder = "Minimum 6 characters",
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { viewModel.submit(onAuthenticated) }
                        ),
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle password visibility",
                                    tint = KodaxTextSecondary
                                )
                            }
                        }
                    )
                }

                if (state.mode == AuthMode.LOGIN) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Forgot password?",
                        style = MaterialTheme.typography.labelLarge,
                        color = KodaxTextSecondary,
                        modifier = Modifier
                            .align(Alignment.End)
                            .clickable { viewModel.setMode(AuthMode.FORGOT_PASSWORD) }
                    )
                }

                AnimatedVisibility(visible = state.errorMessage != null) {
                    state.errorMessage?.let { err ->
                        Column {
                            Spacer(Modifier.height(14.dp))
                            KodaxErrorBanner(message = err, onDismiss = viewModel::clearMessages)
                        }
                    }
                }

                AnimatedVisibility(visible = state.infoMessage != null) {
                    state.infoMessage?.let { info ->
                        Column {
                            Spacer(Modifier.height(14.dp))
                            IntegrationSetupNotice(title = "Notice", message = info)
                        }
                    }
                }

                Spacer(Modifier.height(20.dp))
                KodaxPrimaryButton(
                    text = when (state.mode) {
                        AuthMode.LOGIN -> "SIGN IN"
                        AuthMode.SIGN_UP -> "CREATE ACCOUNT"
                        AuthMode.FORGOT_PASSWORD -> "SEND RESET LINK"
                    },
                    onClick = { viewModel.submit(onAuthenticated) },
                    loading = state.isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (state.mode) {
                    AuthMode.LOGIN -> {
                        Text("New to KODAX? ", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Sign Up",
                            style = MaterialTheme.typography.labelLarge,
                            color = KodaxWhite,
                            modifier = Modifier.clickable { viewModel.setMode(AuthMode.SIGN_UP) }
                        )
                    }
                    AuthMode.SIGN_UP, AuthMode.FORGOT_PASSWORD -> {
                        Text("Already have an account? ", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "Sign In",
                            style = MaterialTheme.typography.labelLarge,
                            color = KodaxWhite,
                            modifier = Modifier.clickable { viewModel.setMode(AuthMode.LOGIN) }
                        )
                    }
                }
            }

            if (onContinueAsGuest != null) {
                Spacer(Modifier.height(18.dp))
                KodaxGlassButton(
                    text = "WATCH LIVE STREAMS AS GUEST",
                    onClick = onContinueAsGuest,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
