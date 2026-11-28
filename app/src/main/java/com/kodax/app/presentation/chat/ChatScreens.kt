package com.kodax.app.presentation.chat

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.Timestamp
import com.kodax.app.data.model.Conversation
import com.kodax.app.data.model.UserProfile
import com.kodax.app.presentation.theme.GlassCard
import com.kodax.app.presentation.theme.KodaxAvatar
import com.kodax.app.presentation.theme.KodaxBlack
import com.kodax.app.presentation.theme.KodaxEmptyState
import com.kodax.app.presentation.theme.KodaxErrorBanner
import com.kodax.app.presentation.theme.KodaxGlassBorder
import com.kodax.app.presentation.theme.KodaxLoadingState
import com.kodax.app.presentation.theme.KodaxTextField
import com.kodax.app.presentation.theme.KodaxTextMuted
import com.kodax.app.presentation.theme.KodaxTextSecondary
import com.kodax.app.presentation.theme.KodaxWhite
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ChatListScreen(
    viewModel: ChatViewModel,
    currentUser: UserProfile?,
    onOpenConversation: (String) -> Unit,
    onOpenAuth: () -> Unit
) {
    val state by viewModel.listUiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("CHAT", style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = "PRIVATE 1-TO-1 MESSAGING",
                    style = MaterialTheme.typography.labelSmall,
                    color = KodaxTextMuted
                )
            }
            if (state.totalUnreadCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(KodaxWhite)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${state.totalUnreadCount} UNREAD",
                        style = MaterialTheme.typography.labelSmall,
                        color = KodaxBlack
                    )
                }
            }
        }

        if (currentUser == null) {
            KodaxEmptyState(
                icon = Icons.Outlined.ChatBubbleOutline,
                title = "Sign in to message gamers",
                subtitle = "Search any KODAX user by @username and start encrypted real-time direct chats.",
                actionLabel = "SIGN IN / REGISTER",
                onAction = onOpenAuth
            )
            return
        }

        Box(modifier = Modifier.padding(horizontal = 20.dp)) {
            KodaxTextField(
                value = state.searchQuery,
                onValueChange = viewModel::updateSearchQuery,
                label = "FIND USER BY USERNAME",
                placeholder = "Search @username...",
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

        state.errorMessage?.let { err ->
            Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                KodaxErrorBanner(message = err, onDismiss = viewModel::clearError)
            }
        }

        if (state.searchQuery.isNotBlank()) {
            when {
                state.isSearching -> KodaxLoadingState(message = "Searching players...")
                state.searchResults.isEmpty() -> KodaxEmptyState(
                    icon = Icons.Outlined.Search,
                    title = "No users found",
                    subtitle = "No registered KODAX profile matches \"${state.searchQuery}\"."
                )
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.searchResults, key = { it.uid }) { user ->
                            GlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(14.dp),
                                onClick = {
                                    viewModel.startChatWithUser(user) { convId ->
                                        onOpenConversation(convId)
                                    }
                                }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    KodaxAvatar(
                                        avatarUrl = user.avatarUrl,
                                        username = user.username,
                                        size = 44.dp,
                                        isOnline = user.isOnline
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "@${user.username}",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        if (user.bio.isNotBlank()) {
                                            Text(
                                                text = user.bio,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Text(
                                        text = "MESSAGE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = KodaxWhite
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (state.conversations.isEmpty()) {
                KodaxEmptyState(
                    icon = Icons.Outlined.ChatBubbleOutline,
                    title = "No conversations yet",
                    subtitle = "Search a player's @username above or tap a streamer's username during a live broadcast."
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 104.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.conversations, key = { it.id }) { conv ->
                        ConversationRow(
                            conversation = conv,
                            currentUid = currentUser.uid,
                            onClick = {
                                viewModel.openConversation(conv.id, conv)
                                onOpenConversation(conv.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    conversation: Conversation,
    currentUid: String,
    onClick: () -> Unit
) {
    val otherName = conversation.otherUsername(currentUid)
    val otherAvatar = conversation.otherAvatar(currentUid)
    val unread = conversation.unreadFor(currentUid)

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(14.dp),
        onClick = onClick
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            KodaxAvatar(
                avatarUrl = otherAvatar,
                username = otherName,
                size = 46.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "@$otherName",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatTimestamp(conversation.updatedAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = KodaxTextMuted
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = conversation.lastMessageText.ifBlank { "Start chatting..." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (unread > 0) KodaxWhite else KodaxTextSecondary,
                        fontWeight = if (unread > 0) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (unread > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(KodaxWhite),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = unread.coerceAtMost(99).toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = KodaxBlack
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChatThreadScreen(
    conversationId: String,
    viewModel: ChatViewModel,
    currentUser: UserProfile?,
    onBack: () -> Unit
) {
    val conversation by viewModel.currentThreadConversation.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val draft by viewModel.draftText.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    LaunchedEffect(conversationId) {
        viewModel.openConversation(conversationId)
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
            viewModel.markActiveThreadRead()
        }
    }

    val currentUid = currentUser?.uid ?: ""
    val otherName = conversation?.otherUsername(currentUid) ?: "Chat"
    val otherAvatar = conversation?.otherAvatar(currentUid) ?: ""

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(KodaxBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, KodaxGlassBorder)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = KodaxWhite
                )
            }
            KodaxAvatar(avatarUrl = otherAvatar, username = otherName, size = 38.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text("@$otherName", style = MaterialTheme.typography.titleMedium)
                Text("Real-time encrypted chat", style = MaterialTheme.typography.labelSmall)
            }
        }

        // Message History
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                val isMine = msg.senderId == currentUid
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
                ) {
                    Box(
                        modifier = Modifier
                            .widthIn(max = 280.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isMine) KodaxWhite else Color(0x1AFFFFFF))
                            .border(
                                1.dp,
                                if (isMine) KodaxWhite else KodaxGlassBorder,
                                RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isMine) KodaxBlack else KodaxWhite
                        )
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = buildString {
                            append(formatTimestamp(msg.createdAt))
                            if (isMine) {
                                append(if (msg.read) " • Read" else " • Sent")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = KodaxTextMuted
                    )
                }
            }
        }

        // Composer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            KodaxTextField(
                value = draft,
                onValueChange = viewModel::updateMessageDraft,
                label = "MESSAGE",
                placeholder = "Write a message...",
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { viewModel.sendMessage() }),
                trailingIcon = {
                    IconButton(onClick = viewModel::sendMessage) {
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

private fun formatTimestamp(ts: Timestamp?): String {
    if (ts == null) return ""
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    return fmt.format(ts.toDate())
}
