package com.kodax.app.presentation.live

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kodax.app.data.model.GameCategories
import com.kodax.app.data.model.UserProfile
import com.kodax.app.presentation.theme.GlassCard
import com.kodax.app.presentation.theme.IntegrationSetupNotice
import com.kodax.app.presentation.theme.KodaxBlack
import com.kodax.app.presentation.theme.KodaxErrorBanner
import com.kodax.app.presentation.theme.KodaxGlassBorder
import com.kodax.app.presentation.theme.KodaxGlassButton
import com.kodax.app.presentation.theme.KodaxPrimaryButton
import com.kodax.app.presentation.theme.KodaxTextField
import com.kodax.app.presentation.theme.KodaxTextMuted
import com.kodax.app.presentation.theme.KodaxTextSecondary
import com.kodax.app.presentation.theme.KodaxWhite
import com.kodax.app.presentation.theme.PulsingLiveBadge
import com.kodax.app.streaming.ZegoConfig

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoLiveScreen(
    viewModel: GoLiveViewModel,
    currentUser: UserProfile?,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasMicPermission = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (hasMicPermission) {
            viewModel.startBroadcasting(context, currentUser)
        }
    }

    val broadcast = state.broadcastState

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = KodaxWhite
                )
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (broadcast.isLive) "LIVE BROADCAST STUDIO" else "GO LIVE",
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(Modifier.weight(1f))
            if (broadcast.isLive) {
                PulsingLiveBadge()
            }
        }

        Spacer(Modifier.height(14.dp))

        if (!state.zegoConfigured) {
            IntegrationSetupNotice(
                title = "ZEGOCLOUD Setup Required",
                message = ZegoConfig.SETUP_INSTRUCTIONS
            )
            Spacer(Modifier.height(14.dp))
        }

        if (currentUser?.isAuthorizedStreamer != true) {
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = KodaxWhite)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Authorized Streamers Only",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Only verified streamer accounts (isAuthorizedStreamer = true) can publish live screen broadcasts on KODAX.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            return@Column
        }

        val combinedError = state.localError ?: broadcast.errorMessage
        if (combinedError != null) {
            KodaxErrorBanner(
                message = combinedError,
                onDismiss = viewModel::clearErrors
            )
            Spacer(Modifier.height(12.dp))
        }

        if (broadcast.warningMessage != null) {
            IntegrationSetupNotice(
                title = "Audio Capture Notice",
                message = broadcast.warningMessage
            )
            Spacer(Modifier.height(12.dp))
        }

        if (broadcast.isLive || broadcast.isStarting) {
            // Active Live Broadcast Control Deck
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PulsingLiveBadge(
                        label = if (broadcast.isLive) "ON AIR" else "STARTING"
                    )
                    Text(
                        text = formatTimer(broadcast.elapsedSeconds),
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = broadcast.activeStream?.title ?: state.title,
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${broadcast.activeStream?.gameCategory ?: state.selectedCategory} • ${broadcast.connectionState.name}",
                    style = MaterialTheme.typography.bodyMedium
                )

                Spacer(Modifier.height(18.dp))

                // Real-time Microphone & Game Audio Mute Controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    KodaxGlassButton(
                        text = if (broadcast.micMuted) "UNMUTE MIC" else "MUTE MIC",
                        icon = if (broadcast.micMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                        onClick = { viewModel.toggleLiveMic(context) },
                        modifier = Modifier.weight(1f)
                    )
                    KodaxGlassButton(
                        text = if (broadcast.gameAudioMuted) "GAME AUDIO OFF" else "GAME AUDIO ON",
                        icon = if (broadcast.gameAudioMuted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,
                        onClick = { viewModel.toggleLiveGameAudio(context) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(14.dp))

                KodaxGlassButton(
                    text = "MINIMIZE & OPEN GAME",
                    icon = Icons.Outlined.OpenInNew,
                    onClick = {
                        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                            addCategory(Intent.CATEGORY_HOME)
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(homeIntent)
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))

                KodaxPrimaryButton(
                    text = "STOP BROADCASTING",
                    icon = Icons.Outlined.StopCircle,
                    onClick = { viewModel.stopBroadcasting(context) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(14.dp))
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Background Broadcast Active",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "You can switch to any mobile game now. KODAX continues capturing your entire screen, microphone, and permitted game audio via the foreground service.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        } else {
            // Setup Pre-Broadcast Form
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                KodaxTextField(
                    value = state.title,
                    onValueChange = viewModel::updateTitle,
                    label = "STREAM TITLE",
                    placeholder = "Ranked grind to Radiant — live comms"
                )

                Spacer(Modifier.height(16.dp))
                Text(
                    text = "GAME CATEGORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = KodaxTextSecondary
                )
                Spacer(Modifier.height(8.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GameCategories.all.forEach { category ->
                        val selected = state.selectedCategory == category
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) KodaxWhite else Color(0x14FFFFFF))
                                .border(
                                    1.dp,
                                    if (selected) KodaxWhite else KodaxGlassBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { viewModel.selectCategory(category) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) KodaxBlack else KodaxTextSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Audio Mixing Options
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Microphone Voice", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Stream commentary mixed with game audio",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = state.micEnabled,
                        onCheckedChange = viewModel::setMicEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = KodaxBlack,
                            checkedTrackColor = KodaxWhite
                        )
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Game & System Audio", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Android 10+ capture (respects games that disallow capture)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    Switch(
                        checked = state.captureGameAudio,
                        onCheckedChange = viewModel::setCaptureGameAudio,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = KodaxBlack,
                            checkedTrackColor = KodaxWhite
                        )
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Permission Readiness Card
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("PRE-FLIGHT PERMISSIONS", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(10.dp))
                PermissionRow(
                    title = "Microphone Access",
                    granted = hasMicPermission,
                    subtitle = if (hasMicPermission) "Ready" else "Prompted on Start"
                )
                Spacer(Modifier.height(8.dp))
                PermissionRow(
                    title = "Screen Recording (MediaProjection)",
                    granted = false,
                    subtitle = "System prompt triggers when Start Broadcasting is tapped"
                )
            }

            Spacer(Modifier.height(20.dp))

            KodaxPrimaryButton(
                text = "START BROADCASTING",
                icon = Icons.Outlined.Podcasts,
                loading = state.isPreparing,
                onClick = {
                    val perms = mutableListOf(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        perms.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    val missing = perms.filter {
                        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                    }
                    if (missing.isEmpty()) {
                        viewModel.startBroadcasting(context, currentUser)
                    } else {
                        permissionLauncher.launch(missing.toTypedArray())
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(36.dp))
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = if (granted) KodaxWhite else KodaxTextMuted,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun formatTimer(totalSeconds: Long): String {
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format("%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
