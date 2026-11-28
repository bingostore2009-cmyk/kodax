package com.kodax.app.presentation.live

import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kodax.app.data.model.UserProfile
import com.kodax.app.presentation.theme.GlassCard
import com.kodax.app.presentation.theme.IntegrationSetupNotice
import com.kodax.app.presentation.theme.KodaxAvatar
import com.kodax.app.presentation.theme.KodaxBlack
import com.kodax.app.presentation.theme.KodaxErrorBanner
import com.kodax.app.presentation.theme.KodaxGlassBorder
import com.kodax.app.presentation.theme.KodaxGlassBorderStrong
import com.kodax.app.presentation.theme.KodaxGlassButton
import com.kodax.app.presentation.theme.KodaxTextField
import com.kodax.app.presentation.theme.KodaxTextSecondary
import com.kodax.app.presentation.theme.KodaxWhite
import com.kodax.app.presentation.theme.PulsingLiveBadge
import com.kodax.app.streaming.ZegoConfig
import com.kodax.app.streaming.ZegoConnectionState

@Composable
fun LiveViewerScreen(
    viewModel: LiveViewerViewModel,
    currentUser: UserProfile?,
    onBack: () -> Unit,
    onOpenAuth: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var likedLocally by remember { mutableStateOf(false) }

    val stream = state.stream

    LaunchedEffect(stream?.id, stream?.isLive, textureViewRef) {
        val tv = textureViewRef
        if (stream != null && stream.isLive && tv != null) {
            viewModel.attachAndPlay(stream, currentUser, tv)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.leaveStream()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
    ) {
        // Full-screen vertical ZEGOCLOUD video surface
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    textureViewRef = this
                }
            }
        )

        // Subtle monochrome top & bottom readability vignettes
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xCC080808), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(260.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xE6080808))
                    )
                )
        )

        // Center stream state overlay (connecting / ended / setup required)
        when {
            !state.zegoConfigured -> {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    IntegrationSetupNotice(
                        title = "ZEGOCLOUD Playback Configuration",
                        message = ZegoConfig.SETUP_INSTRUCTIONS
                    )
                }
            }
            stream != null && !stream.isLive -> {
                GlassCard(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(28.dp)
                ) {
                    Text("Stream Ended", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "@${stream.streamerUsername} ended this live broadcast.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(16.dp))
                    KodaxGlassButton(
                        text = "BACK TO DISCOVERY",
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            !state.isVideoPlaying && state.connectionState != ZegoConnectionState.ERROR -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(30.dp),
                        color = KodaxWhite,
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Connecting to live video...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KodaxWhite
                    )
                }
            }
        }

        // Top Minimal Glass HUD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (stream != null) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0x99121212))
                        .border(1.dp, KodaxGlassBorder, RoundedCornerShape(24.dp))
                        .clickable { viewModel.openQuickMessagePanel(currentUser) }
                        .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    KodaxAvatar(
                        avatarUrl = stream.streamerAvatarUrl,
                        username = stream.streamerUsername,
                        size = 34.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "@${stream.streamerUsername}",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stream.gameCategory,
                            style = MaterialTheme.typography.labelSmall,
                            color = KodaxTextSecondary,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Outlined.ChatBubbleOutline,
                        contentDescription = "Message streamer",
                        tint = KodaxWhite,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            if (stream != null && stream.isLive) {
                PulsingLiveBadge()
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x99121212))
                        .border(1.dp, KodaxGlassBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.RemoveRedEye,
                        contentDescription = null,
                        tint = KodaxWhite,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stream.viewerCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = KodaxWhite
                    )
                }
                Spacer(Modifier.width(8.dp))
            }

            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color(0x99121212))
                    .border(1.dp, KodaxGlassBorder, CircleShape)
            ) {
                Icon(Icons.Outlined.Close, contentDescription = "Close", tint = KodaxWhite)
            }
        }

        // Error Banner
        state.errorMessage?.let { err ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 68.dp, start = 16.dp, end = 16.dp)
            ) {
                KodaxErrorBanner(message = err, onDismiss = viewModel::clearError)
            }
        }

        // Bottom Floating Comments + Minimal Controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            // Auto-disappearing floating live comments
            Column(
                modifier = Modifier.fillMaxWidth(0.84f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.floatingComments.forEach { item ->
                    AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + slideInVertically { it / 2 },
                        exit = fadeOut() + slideOutVertically { -it / 2 }
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x8C0E0E0E))
                                .border(1.dp, KodaxGlassBorder, RoundedCornerShape(12.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "@${item.comment.authorUsername}  ",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = KodaxWhite
                            )
                            Text(
                                text = item.comment.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = KodaxWhite
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Minimal Interaction Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentUser != null) {
                    Box(modifier = Modifier.weight(1f)) {
                        KodaxTextField(
                            value = state.commentDraft,
                            onValueChange = viewModel::updateCommentDraft,
                            label = "COMMENT",
                            placeholder = "Say something live...",
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(
                                onSend = { viewModel.submitComment(currentUser) }
                            ),
                            trailingIcon = {
                                IconButton(onClick = { viewModel.submitComment(currentUser) }) {
                                    Icon(
                                        Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = "Send comment",
                                        tint = KodaxWhite
                                    )
                                }
                            }
                        )
                    }
                } else {
                    KodaxGlassButton(
                        text = "SIGN IN TO CHAT & LIKE",
                        onClick = onOpenAuth,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            likedLocally = true
                            viewModel.sendLike(currentUser)
                        },
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color(0xB3141414))
                            .border(1.dp, KodaxGlassBorderStrong, CircleShape)
                    ) {
                        Icon(
                            imageVector = if (likedLocally) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Like stream",
                            tint = KodaxWhite
                        )
                    }
                    Text(
                        text = (stream?.likeCount ?: 0L).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = KodaxWhite
                    )
                }
            }
        }

        // Small Message Panel accessible through the streamer's username
        AnimatedVisibility(
            visible = state.isQuickMessageOpen,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(14.dp)
        ) {
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = KodaxGlassBorderStrong,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        KodaxAvatar(
                            avatarUrl = stream?.streamerAvatarUrl ?: "",
                            username = stream?.streamerUsername ?: "",
                            size = 32.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Direct Message @${stream?.streamerUsername ?: ""}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Private 1-to-1 Firestore chat",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    IconButton(onClick = viewModel::closeQuickMessagePanel) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = KodaxWhite)
                    }
                }

                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 90.dp, max = 180.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.quickMessages, key = { it.id }) { msg ->
                        val isMine = msg.senderId == currentUser?.uid
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isMine) KodaxWhite else Color(0x1FFFFFFF))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isMine) KodaxBlack else KodaxWhite
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                KodaxTextField(
                    value = state.quickMessageDraft,
                    onValueChange = viewModel::updateQuickMessageDraft,
                    label = "MESSAGE",
                    placeholder = "Send private message...",
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = { viewModel.sendQuickMessage(currentUser) }
                    ),
                    trailingIcon = {
                        IconButton(onClick = { viewModel.sendQuickMessage(currentUser) }) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Send,
                                contentDescription = "Send",
                                tint = KodaxWhite
                            )
                        }
                    }
                )
            }
        }
    }
}
