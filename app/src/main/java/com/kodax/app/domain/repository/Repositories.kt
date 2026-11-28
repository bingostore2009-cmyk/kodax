package com.kodax.app.domain.repository

import android.net.Uri
import com.kodax.app.data.model.AppNotification
import com.kodax.app.data.model.Conversation
import com.kodax.app.data.model.DirectMessage
import com.kodax.app.data.model.LiveStream
import com.kodax.app.data.model.StreamComment
import com.kodax.app.data.model.UserPrivateInfo
import com.kodax.app.data.model.UserProfile
import com.kodax.app.data.model.ZegoTokenResult
import kotlinx.coroutines.flow.Flow

interface AuthRepository {
    val currentUidFlow: Flow<String?>
    fun currentUid(): String?
    fun isEmailVerified(): Boolean
    suspend fun signIn(email: String, password: String): Result<UserProfile>
    suspend fun signUp(email: String, password: String, username: String): Result<UserProfile>
    suspend fun sendPasswordReset(email: String): Result<Unit>
    suspend fun signOut(): Result<Unit>
}

interface UserRepository {
    fun observeProfile(uid: String): Flow<UserProfile?>
    fun observePrivateInfo(uid: String): Flow<UserPrivateInfo?>
    suspend fun getProfile(uid: String): Result<UserProfile>
    suspend fun searchUsersByUsername(query: String, excludeUid: String?): Result<List<UserProfile>>
    suspend fun isUsernameAvailable(username: String): Result<Boolean>
    suspend fun updateProfile(uid: String, bio: String, newUsername: String?): Result<UserProfile>
    suspend fun uploadAvatar(uid: String, imageUri: Uri): Result<String>
    suspend fun updateNotificationPreference(uid: String, enabled: Boolean): Result<Unit>
}

interface StreamRepository {
    fun observeActiveStreams(): Flow<List<LiveStream>>
    fun observeStream(streamId: String): Flow<LiveStream?>
    fun observeStreamComments(streamId: String): Flow<List<StreamComment>>
    suspend fun createStreamSession(
        streamer: UserProfile,
        title: String,
        gameCategory: String
    ): Result<LiveStream>
    suspend fun endStreamSession(streamId: String): Result<Unit>
    suspend fun endAnyStaleStreamsForStreamer(streamerId: String): Result<Unit>
    suspend fun postComment(streamId: String, author: UserProfile, text: String): Result<Unit>
    suspend fun sendLike(streamId: String): Result<Unit>
    suspend fun joinAsViewer(streamId: String, viewer: UserProfile): Result<String>
    suspend fun sendViewerHeartbeat(viewerRecordId: String): Result<Unit>
    suspend fun leaveAsViewer(streamId: String, viewerRecordId: String): Result<Unit>
}

interface ChatRepository {
    fun observeConversations(currentUid: String): Flow<List<Conversation>>
    fun observeMessages(conversationId: String): Flow<List<DirectMessage>>
    suspend fun getOrCreateConversation(currentUser: UserProfile, targetUser: UserProfile): Result<Conversation>
    suspend fun sendMessage(
        conversation: Conversation,
        senderUid: String,
        recipientUid: String,
        text: String
    ): Result<Unit>
    suspend fun markConversationRead(conversationId: String, currentUid: String): Result<Unit>
}

interface NotificationRepository {
    fun observeNotifications(uid: String): Flow<List<AppNotification>>
    suspend fun markNotificationRead(notificationId: String): Result<Unit>
}

interface StreamingTokenRepository {
    suspend fun fetchZegoToken(
        roomId: String,
        streamId: String?,
        role: String,
        guestViewerId: String? = null
    ): Result<ZegoTokenResult>
}
