package com.kodax.app.presentation.live

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kodax.app.data.model.GameCategories
import com.kodax.app.data.model.LiveStream
import com.kodax.app.data.model.UserProfile
import com.kodax.app.presentation.theme.GlassCard
import com.kodax.app.presentation.theme.KodaxAvatar
import com.kodax.app.presentation.theme.KodaxBlack
import com.kodax.app.presentation.theme.KodaxEmptyState
import com.kodax.app.presentation.theme.KodaxErrorBanner
import com.kodax.app.presentation.theme.KodaxGlassBorder
import com.kodax.app.presentation.theme.KodaxGlassBorderStrong
import com.kodax.app.presentation.theme.KodaxLoadingState
import com.kodax.app.presentation.theme.KodaxPrimaryButton
import com.kodax.app.presentation.theme.KodaxTextField
import com.kodax.app.presentation.theme.KodaxTextMuted
import com.kodax.app.presentation.theme.KodaxTextSecondary
import com.kodax.app.presentation.theme.KodaxWhite
import com.kodax.app.presentation.theme.PulsingLiveBadge

@Composable
fun LiveDiscoveryScreen(
    viewModel: LiveDiscoveryViewModel,
    currentUser: UserProfile?,
    onWatchStream: (String) -> Unit,
    onGoLive: () -> Unit,
    onOpenAuth: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val categories = listOf("ALL") + GameCategories.all

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
            .statusBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "KODAX",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        letterSpacing = 4.sp,
                        fontWeight = FontWeight.Black
                    )
                )
                Text(
                    text = "LIVE MOBILE ARENAS",
                    style = MaterialTheme.typography.labelSmall,
                    color = KodaxTextMuted
                )
            }

            if (state.broadcastState.isLive) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(KodaxWhite)
                        .clickable(onClick = onGoLive)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.Podcasts,
                        contentDescription = null,
                        tint = KodaxBlack,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "LIVE STUDIO",
                        style = MaterialTheme.typography.labelLarge,
                        color = KodaxBlack
                    )
                }
            } else if (currentUser?.isAuthorizedStreamer == true) {
                KodaxPrimaryButton(
                    text = "GO LIVE",
                    icon = Icons.Outlined.Videocam,
                    onClick = onGoLive,
                    modifier = Modifier.height(40.dp)
                )
            } else if (currentUser == null) {
                Text(
                    text = "SIGN IN",
                    style = MaterialTheme.typography.labelLarge,
                    color = KodaxWhite,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, KodaxGlassBorderStrong, RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenAuth)
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }

        // Search Live Streamers
        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
            KodaxTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                label = "SEARCH STREAMERS OR GAMES",
                placeholder = "@username, title, or game...",
                leadingIcon = {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = KodaxTextSecondary)
                },
                trailingIcon = if (state.searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear", tint = KodaxTextSecondary)
                        }
                    }
                } else null
            )
        }

        Spacer(Modifier.height(12.dp))

        // Category Filter Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { category ->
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
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = category,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) KodaxBlack else KodaxTextSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        state.errorMessage?.let { err ->
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                KodaxErrorBanner(message = err, onDismiss = viewModel::clearError)
            }
        }

        when {
            state.isLoading -> {
                KodaxLoadingState(message = "Scanning active streams...")
            }
            state.streams.isEmpty() -> {
                KodaxEmptyState(
                    icon = Icons.Outlined.Videocam,
                    title = if (state.searchQuery.isNotBlank()) "No matching live streams" else "No active broadcasts right now",
                    subtitle = if (currentUser?.isAuthorizedStreamer == true) {
                        "Launch any mobile game and tap GO LIVE to stream your screen in real time."
                    } else {
                        "Authorized creators broadcasting mobile gameplay will appear here automatically."
                    },
                    actionLabel = if (currentUser?.isAuthorizedStreamer == true) "START BROADCAST" else null,
                    onAction = if (currentUser?.isAuthorizedStreamer == true) onGoLive else null
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(state.streams, key = { it.id }) { stream ->
                        LiveStreamCard(
                            stream = stream,
                            onClick = { onWatchStream(stream.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveStreamCard(
    stream: LiveStream,
    onClick: () -> Unit
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
        onClick = onClick
    ) {
        // Minimalist 16:9 Arena Stage Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1A1A1A),
                            Color(0xFF0D0D0D),
                            Color(0xFF171717)
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulsingLiveBadge()
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x99080808))
                        .border(1.dp, KodaxGlassBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.RemoveRedEye,
                        contentDescription = null,
                        tint = KodaxWhite,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stream.viewerCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = KodaxWhite
                    )
                }
            }

            // Center game category callout
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xB3080808))
                    .border(1.dp, KodaxGlassBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stream.gameCategory.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = KodaxWhite
                )
            }
        }

        // Streamer Metadata Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KodaxAvatar(
                avatarUrl = stream.streamerAvatarUrl,
                username = stream.streamerUsername,
                size = 42.dp,
                isOnline = true
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stream.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "@${stream.streamerUsername}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = KodaxTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
