package com.kodax.app.data.repository

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.kodax.app.data.model.Conversation
import com.kodax.app.data.model.DirectMessage
import com.kodax.app.data.model.UserProfile
import com.kodax.app.data.remote.FirebaseClientProvider
import com.kodax.app.data.remote.FirestoreErrorHandler
import com.kodax.app.data.remote.OperationType
import com.kodax.app.domain.repository.ChatRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class ChatRepositoryImpl(
    private val firebase: FirebaseClientProvider
) : ChatRepository {

    override fun observeConversations(currentUid: String): Flow<List<Conversation>> = callbackFlow {
        val db = firebase.firestore
        if (db == null || currentUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("conversations")
            .whereArrayContains("participantIds", currentUid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.buildError(error, OperationType.LIST, "conversations", firebase.auth)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(Conversation::class.java) }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    override fun observeMessages(conversationId: String): Flow<List<DirectMessage>> = callbackFlow {
        val db = firebase.firestore
        if (db == null || conversationId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("messages")
            .whereEqualTo("conversationId", conversationId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.buildError(error, OperationType.LIST, "messages", firebase.auth)
                    return@addSnapshotListener
                }
                val messages = snapshot?.documents
                    ?.mapNotNull { it.toObject(DirectMessage::class.java) }
                    ?: emptyList()
                trySend(messages)
            }
        awaitClose { reg.remove() }
    }

    override suspend fun getOrCreateConversation(
        currentUser: UserProfile,
        targetUser: UserProfile
    ): Result<Conversation> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        if (currentUser.uid == targetUser.uid) {
            return Result.failure(IllegalArgumentException("Cannot start a chat with yourself."))
        }
        val participants = listOf(currentUser.uid, targetUser.uid).sorted()
        val conversationId = participants.joinToString("_")

        return try {
            val convRef = db.collection("conversations").document(conversationId)
            val existing = convRef.get().await()
            if (existing.exists()) {
                val conv = existing.toObject(Conversation::class.java)
                    ?: return Result.failure(IllegalStateException("Conversation corrupted."))
                return Result.success(conv)
            }

            val now = FieldValue.serverTimestamp()
            val usernames = mapOf(
                currentUser.uid to currentUser.username,
                targetUser.uid to targetUser.username
            )
            val avatars = mapOf(
                currentUser.uid to currentUser.avatarUrl.take(512),
                targetUser.uid to targetUser.avatarUrl.take(512)
            )
            val unreadCounts = mapOf(
                currentUser.uid to 0L,
                targetUser.uid to 0L
            )

            convRef.set(
                mapOf(
                    "id" to conversationId,
                    "participantIds" to participants,
                    "participantUsernames" to usernames,
                    "participantAvatars" to avatars,
                    "lastMessageText" to "",
                    "lastSenderId" to "",
                    "unreadCounts" to unreadCounts,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            ).await()

            Result.success(
                Conversation(
                    id = conversationId,
                    participantIds = participants,
                    participantUsernames = usernames,
                    participantAvatars = avatars,
                    lastMessageText = "",
                    lastSenderId = "",
                    unreadCounts = unreadCounts
                )
            )
        } catch (e: Exception) {
            Result.failure(
                FirestoreErrorHandler.buildError(
                    e,
                    OperationType.CREATE,
                    "conversations/$conversationId",
                    firebase.auth
                )
            )
        }
    }

    override suspend fun sendMessage(
        conversation: Conversation,
        senderUid: String,
        recipientUid: String,
        text: String
    ): Result<Unit> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        val cleanText = text.trim().take(1000)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }

        return try {
            val now = FieldValue.serverTimestamp()
            val msgRef = db.collection("messages").document()
            val convRef = db.collection("conversations").document(conversation.id)

            val updatedUnread = conversation.unreadCounts.toMutableMap().apply {
                this[recipientUid] = (this[recipientUid] ?: 0L) + 1L
            }

            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "id" to msgRef.id,
                    "conversationId" to conversation.id,
                    "senderId" to senderUid,
                    "recipientId" to recipientUid,
                    "text" to cleanText,
                    "read" to false,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )
            batch.update(
                convRef,
                mapOf(
                    "lastMessageText" to cleanText.take(500),
                    "lastSenderId" to senderUid,
                    "unreadCounts" to updatedUnread,
                    "updatedAt" to now
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                FirestoreErrorHandler.buildError(e, OperationType.CREATE, "messages", firebase.auth)
            )
        }
    }

    override suspend fun markConversationRead(
        conversationId: String,
        currentUid: String
    ): Result<Unit> {
        val db = firebase.firestore ?: return Result.success(Unit)
        return try {
            val convRef = db.collection("conversations").document(conversationId)
            val convSnap = convRef.get().await()
            val conv = convSnap.toObject(Conversation::class.java) ?: return Result.success(Unit)
            val currentUnread = conv.unreadCounts[currentUid] ?: 0L

            val unreadMessages = db.collection("messages")
                .whereEqualTo("conversationId", conversationId)
                .whereEqualTo("recipientId", currentUid)
                .whereEqualTo("read", false)
                .get()
                .await()

            if (currentUnread == 0L && unreadMessages.isEmpty) {
                return Result.success(Unit)
            }

            val now = FieldValue.serverTimestamp()
            val batch = db.batch()
            if (currentUnread > 0L) {
                val updatedCounts = conv.unreadCounts.toMutableMap().apply {
                    this[currentUid] = 0L
                }
                batch.update(
                    convRef,
                    mapOf(
                        "unreadCounts" to updatedCounts,
                        "updatedAt" to now
                    )
                )
            }
            unreadMessages.documents.forEach { msgDoc ->
                batch.update(
                    msgDoc.reference,
                    mapOf(
                        "read" to true,
                        "updatedAt" to now
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
