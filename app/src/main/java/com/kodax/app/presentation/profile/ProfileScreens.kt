package com.kodax.app.presentation.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kodax.app.BuildConfig
import com.kodax.app.presentation.theme.GlassCard
import com.kodax.app.presentation.theme.IntegrationSetupNotice
import com.kodax.app.presentation.theme.KodaxAvatar
import com.kodax.app.presentation.theme.KodaxBlack
import com.kodax.app.presentation.theme.KodaxEmptyState
import com.kodax.app.presentation.theme.KodaxErrorBanner
import com.kodax.app.presentation.theme.KodaxGlassBorder
import com.kodax.app.presentation.theme.KodaxGlassButton
import com.kodax.app.presentation.theme.KodaxPrimaryButton
import com.kodax.app.presentation.theme.KodaxTextField
import com.kodax.app.presentation.theme.KodaxTextMuted
import com.kodax.app.presentation.theme.KodaxTextSecondary
import com.kodax.app.presentation.theme.KodaxWhite
import com.kodax.app.streaming.ZegoConfig

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    onEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGoLive: () -> Unit,
    onOpenAuth: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val user = state.user

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.uploadAvatar(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("ME", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "GAMER IDENTITY & STUDIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = KodaxTextMuted
                )
            }
            if (user != null) {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = KodaxWhite)
                }
            }
        }

        if (user == null) {
            KodaxEmptyState(
                icon = Icons.Outlined.Person,
                title = "Not signed in",
                subtitle = "Create a unique KODAX @handle to customize your profile, chat 1-to-1, and interact in live streams.",
                actionLabel = "SIGN IN / SIGN UP",
                onAction = onOpenAuth
            )
            return@Column
        }

        state.errorMessage?.let { err ->
            Spacer(Modifier.height(10.dp))
            KodaxErrorBanner(message = err, onDismiss = viewModel::clearMessages)
        }

        Spacer(Modifier.height(16.dp))

        // Identity Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.clickable { imagePicker.launch("image/*") },
                    contentAlignment = Alignment.BottomEnd
                ) {
                    KodaxAvatar(
                        avatarUrl = user.avatarUrl,
                        username = user.username,
                        size = 76.dp,
                        isOnline = true
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(KodaxWhite)
                            .border(2.dp, KodaxBlack, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.isUploadingAvatar) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = KodaxBlack,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Outlined.CameraAlt,
                                contentDescription = "Change avatar",
                                tint = KodaxBlack,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${user.username}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (user.isAuthorizedStreamer) KodaxWhite else Color(0x1AFFFFFF))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (user.isAuthorizedStreamer) "AUTHORIZED STREAMER" else "VIEWER ACCOUNT",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (user.isAuthorizedStreamer) KodaxBlack else KodaxTextSecondary
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = user.bio.ifBlank { "No bio set yet. Tap Edit Profile to introduce your main games." },
                style = MaterialTheme.typography.bodyLarge,
                color = if (user.bio.isBlank()) KodaxTextMuted else KodaxWhite
            )

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KodaxGlassButton(
                    text = "EDIT PROFILE",
                    icon = Icons.Outlined.Edit,
                    onClick = onEditProfile,
                    modifier = Modifier.weight(1f)
                )
                KodaxGlassButton(
                    text = "SETTINGS",
                    icon = Icons.Outlined.Settings,
                    onClick = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            }

            if (user.isAuthorizedStreamer) {
                Spacer(Modifier.height(12.dp))
                KodaxPrimaryButton(
                    text = "OPEN GO LIVE STUDIO",
                    icon = Icons.Outlined.Podcasts,
                    onClick = onOpenGoLive,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // Recent Notifications
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Notifications, contentDescription = null, tint = KodaxWhite)
                Spacer(Modifier.width(8.dp))
                Text("NOTIFICATIONS", style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(10.dp))
            if (state.notifications.isEmpty()) {
                Text(
                    "No notifications yet.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                state.notifications.take(5).forEach { notif ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.markNotificationRead(notif.id) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(notif.title, style = MaterialTheme.typography.titleMedium)
                            Text(notif.body, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!notif.read) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(KodaxWhite)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        KodaxGlassButton(
            text = "LOGOUT",
            icon = Icons.AutoMirrored.Outlined.Logout,
            onClick = viewModel::logout,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(104.dp))
    }
}

@Composable
fun EditProfileScreen(
    viewModel: ProfileViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val user = state.user

    var username by remember(user?.username) { mutableStateOf(user?.username ?: "") }
    var bio by remember(user?.bio) { mutableStateOf(user?.bio ?: "") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = KodaxWhite)
            }
            Spacer(Modifier.width(6.dp))
            Text("EDIT PROFILE", style = MaterialTheme.typography.titleLarge)
        }

        Spacer(Modifier.height(18.dp))

        state.errorMessage?.let { err ->
            KodaxErrorBanner(message = err, onDismiss = viewModel::clearMessages)
            Spacer(Modifier.height(12.dp))
        }

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            KodaxTextField(
                value = username,
                onValueChange = { username = it },
                label = "UNIQUE USERNAME",
                placeholder = "3-24 chars (letters, numbers, _)"
            )
            Spacer(Modifier.height(14.dp))
            KodaxTextField(
                value = bio,
                onValueChange = { bio = it.take(200) },
                label = "BIO",
                placeholder = "Games, rank, schedule...",
                singleLine = false,
                maxLines = 4
            )
            Spacer(Modifier.height(20.dp))
            KodaxPrimaryButton(
                text = "SAVE CHANGES",
                loading = state.isUpdating,
                onClick = { viewModel.saveProfile(username, bio, onSuccess = onBack) },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun SettingsScreen(
    viewModel: ProfileViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pushEnabled = state.privateInfo?.pushNotificationsEnabled ?: true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = KodaxWhite)
            }
            Spacer(Modifier.width(6.dp))
            Text("SETTINGS", style = MaterialTheme.typography.titleLarge)
        }

        Spacer(Modifier.height(16.dp))

        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("ACCOUNT", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                text = state.privateInfo?.email ?: "Email protected",
                style = MaterialTheme.typography.bodyLarge
            )
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Push Notifications", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Receive alerts for direct messages & live updates",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Switch(
                    checked = pushEnabled,
                    onCheckedChange = viewModel::togglePushNotifications,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = KodaxBlack,
                        checkedTrackColor = KodaxWhite
                    )
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Text("STREAMING & BACKEND STATUS", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Firestore DB: ${BuildConfig.FIREBASE_DATABASE_ID}",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                text = "ZEGOCLOUD AppID: ${if (ZegoConfig.isConfigured) BuildConfig.ZEGO_APP_ID.toString() else "Not Configured"}",
                style = MaterialTheme.typography.bodyMedium
            )
            if (!ZegoConfig.isConfigured) {
                Spacer(Modifier.height(10.dp))
                IntegrationSetupNotice(
                    title = "ZEGOCLOUD Integration",
                    message = ZegoConfig.SETUP_INSTRUCTIONS
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        KodaxGlassButton(
            text = "LOGOUT",
            icon = Icons.AutoMirrored.Outlined.Logout,
            onClick = {
                viewModel.logout()
                onBack()
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
