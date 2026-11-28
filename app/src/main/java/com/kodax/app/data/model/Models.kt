package com.kodax.app.data.model

import com.google.firebase.Timestamp

data class UserProfile(
    val uid: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val isAuthorizedStreamer: Boolean = false,
    val isOnline: Boolean = false,
    val followerCount: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class UserPrivateInfo(
    val uid: String = "",
    val email: String = "",
    val fcmToken: String = "",
    val pushNotificationsEnabled: Boolean = true,
    val updatedAt: Timestamp? = null
)

enum class StreamStatus(val value: String) {
    LIVE("live"),
    ENDED("ended");

    companion object {
        fun fromString(raw: String?): StreamStatus =
            entries.firstOrNull { it.value.equals(raw, ignoreCase = true) } ?: ENDED
    }
}

data class LiveStream(
    val id: String = "",
    val streamerId: String = "",
    val streamerUsername: String = "",
    val streamerAvatarUrl: String = "",
    val title: String = "",
    val gameCategory: String = "",
    val roomId: String = "",
    val zegoStreamId: String = "",
    val status: String = StreamStatus.LIVE.value,
    val viewerCount: Long = 0L,
    val likeCount: Long = 0L,
    val startedAt: Timestamp? = null,
    val endedAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    val isLive: Boolean get() = status == StreamStatus.LIVE.value
}

data class StreamComment(
    val id: String = "",
    val streamId: String = "",
    val authorId: String = "",
    val authorUsername: String = "",
    val authorAvatarUrl: String = "",
    val text: String = "",
    val createdAt: Timestamp? = null
)

data class StreamViewer(
    val id: String = "",
    val streamId: String = "",
    val viewerId: String = "",
    val username: String = "",
    val active: Boolean = true,
    val joinedAt: Timestamp? = null,
    val lastHeartbeatAt: Timestamp? = null
)

data class Conversation(
    val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantUsernames: Map<String, String> = emptyMap(),
    val participantAvatars: Map<String, String> = emptyMap(),
    val lastMessageText: String = "",
    val lastSenderId: String = "",
    val unreadCounts: Map<String, Long> = emptyMap(),
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun otherParticipantId(currentUid: String): String =
        participantIds.firstOrNull { it != currentUid } ?: ""

    fun otherUsername(currentUid: String): String {
        val otherId = otherParticipantId(currentUid)
        return participantUsernames[otherId] ?: "Gamer"
    }

    fun otherAvatar(currentUid: String): String {
        val otherId = otherParticipantId(currentUid)
        return participantAvatars[otherId] ?: ""
    }

    fun unreadFor(currentUid: String): Long = unreadCounts[currentUid] ?: 0L
}

data class DirectMessage(
    val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val recipientId: String = "",
    val text: String = "",
    val read: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class AppNotification(
    val id: String = "",
    val recipientId: String = "",
    val senderId: String = "",
    val type: String = "message",
    val title: String = "",
    val body: String = "",
    val referenceId: String = "",
    val read: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

data class ZegoTokenResult(
    val token: String,
    val userId: String,
    val roomId: String,
    val expiresAtEpochSeconds: Long
)

object GameCategories {
    val all = listOf(
        "VALORANT MOBILE",
        "BGMI / PUBG MOBILE",
        "CALL OF DUTY MOBILE",
        "MOBILE LEGENDS",
        "GENSHIN IMPACT",
        "BRAWL STARS",
        "FREE FIRE MAX",
        "CLASH ROYALE",
        "ARENA BREAKOUT",
        "OTHER"
    )
}
