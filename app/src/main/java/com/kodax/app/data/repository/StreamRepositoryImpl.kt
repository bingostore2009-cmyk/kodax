package com.kodax.app.data.repository

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.kodax.app.data.model.LiveStream
import com.kodax.app.data.model.StreamComment
import com.kodax.app.data.model.StreamStatus
import com.kodax.app.data.model.UserProfile
import com.kodax.app.data.remote.FirebaseClientProvider
import com.kodax.app.data.remote.FirestoreErrorHandler
import com.kodax.app.data.remote.OperationType
import com.kodax.app.domain.repository.StreamRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class StreamRepositoryImpl(
    private val firebase: FirebaseClientProvider
) : StreamRepository {

    override fun observeActiveStreams(): Flow<List<LiveStream>> = callbackFlow {
        val db = firebase.firestore
        if (db == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("streams")
            .whereEqualTo("status", StreamStatus.LIVE.value)
            .orderBy("viewerCount", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.buildError(error, OperationType.LIST, "streams", firebase.auth)
                    return@addSnapshotListener
                }
                val streams = snapshot?.documents
                    ?.mapNotNull { it.toObject(LiveStream::class.java) }
                    ?: emptyList()
                trySend(streams)
            }
        awaitClose { reg.remove() }
    }

    override fun observeStream(streamId: String): Flow<LiveStream?> = callbackFlow {
        val db = firebase.firestore
        if (db == null || streamId.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val path = "streams/$streamId"
        val reg = db.collection("streams").document(streamId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.buildError(error, OperationType.GET, path, firebase.auth)
                    return@addSnapshotListener
                }
                trySend(snapshot?.toObject(LiveStream::class.java))
            }
        awaitClose { reg.remove() }
    }

    override fun observeStreamComments(streamId: String): Flow<List<StreamComment>> = callbackFlow {
        val db = firebase.firestore
        if (db == null || streamId.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val path = "streams/$streamId/comments"
        val reg = db.collection("streams").document(streamId)
            .collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limitToLast(40)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.buildError(error, OperationType.LIST, path, firebase.auth)
                    return@addSnapshotListener
                }
                val comments = snapshot?.documents
                    ?.mapNotNull { it.toObject(StreamComment::class.java) }
                    ?: emptyList()
                trySend(comments)
            }
        awaitClose { reg.remove() }
    }

    override suspend fun createStreamSession(
        streamer: UserProfile,
        title: String,
        gameCategory: String
    ): Result<LiveStream> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        if (!streamer.isAuthorizedStreamer) {
            return Result.failure(
                IllegalStateException("Only authorized streamer accounts can broadcast on KODAX.")
            )
        }

        val cleanTitle = title.trim().take(100)
        val cleanCategory = gameCategory.trim().take(48)
        if (cleanTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Stream title is required."))
        }

        return try {
            // Prevent duplicate active stream sessions for the same streamer
            endAnyStaleStreamsForStreamer(streamer.uid)

            val docRef = db.collection("streams").document()
            val streamId = docRef.id
            val roomId = "room_${streamId}"
            val zegoStreamId = "stream_${streamer.uid}_${UUID.randomUUID().toString().take(8)}"
            val now = FieldValue.serverTimestamp()

            val payload = hashMapOf<String, Any>(
                "id" to streamId,
                "streamerId" to streamer.uid,
                "streamerUsername" to streamer.username,
                "streamerAvatarUrl" to streamer.avatarUrl.take(512),
                "title" to cleanTitle,
                "gameCategory" to cleanCategory,
                "roomId" to roomId,
                "zegoStreamId" to zegoStreamId,
                "status" to StreamStatus.LIVE.value,
                "viewerCount" to 0L,
                "likeCount" to 0L,
                "startedAt" to now,
                "updatedAt" to now
            )

            docRef.set(payload).await()

            Result.success(
                LiveStream(
                    id = streamId,
                    streamerId = streamer.uid,
                    streamerUsername = streamer.username,
                    streamerAvatarUrl = streamer.avatarUrl,
                    title = cleanTitle,
                    gameCategory = cleanCategory,
                    roomId = roomId,
                    zegoStreamId = zegoStreamId,
                    status = StreamStatus.LIVE.value,
                    viewerCount = 0L,
                    likeCount = 0L
                )
            )
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.buildError(e, OperationType.CREATE, "streams", firebase.auth))
        }
    }

    override suspend fun endStreamSession(streamId: String): Result<Unit> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        return try {
            val docRef = db.collection("streams").document(streamId)
            val snap = docRef.get().await()
            if (snap.exists() && snap.getString("status") == StreamStatus.LIVE.value) {
                val now = FieldValue.serverTimestamp()
                docRef.update(
                    mapOf(
                        "status" to StreamStatus.ENDED.value,
                        "endedAt" to now,
                        "updatedAt" to now
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                FirestoreErrorHandler.buildError(e, OperationType.UPDATE, "streams/$streamId", firebase.auth)
            )
        }
    }

    override suspend fun endAnyStaleStreamsForStreamer(streamerId: String): Result<Unit> {
        val db = firebase.firestore ?: return Result.success(Unit)
        return try {
            val active = db.collection("streams")
                .whereEqualTo("streamerId", streamerId)
                .whereEqualTo("status", StreamStatus.LIVE.value)
                .get()
                .await()

            if (!active.isEmpty) {
                val now = FieldValue.serverTimestamp()
                val batch = db.batch()
                active.documents.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "status" to StreamStatus.ENDED.value,
                            "endedAt" to now,
                            "updatedAt" to now
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun postComment(
        streamId: String,
        author: UserProfile,
        text: String
    ): Result<Unit> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        val cleanText = text.trim().take(240)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Comment cannot be empty."))
        }
        return try {
            val commentRef = db.collection("streams").document(streamId)
                .collection("comments").document()
            commentRef.set(
                mapOf(
                    "id" to commentRef.id,
                    "streamId" to streamId,
                    "authorId" to author.uid,
                    "authorUsername" to author.username,
                    "authorAvatarUrl" to author.avatarUrl.take(512),
                    "text" to cleanText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                FirestoreErrorHandler.buildError(
                    e,
                    OperationType.CREATE,
                    "streams/$streamId/comments",
                    firebase.auth
                )
            )
        }
    }

    override suspend fun sendLike(streamId: String): Result<Unit> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        return try {
            db.collection("streams").document(streamId).update(
                mapOf(
                    "likeCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                FirestoreErrorHandler.buildError(e, OperationType.UPDATE, "streams/$streamId", firebase.auth)
            )
        }
    }

    override suspend fun joinAsViewer(streamId: String, viewer: UserProfile): Result<String> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        val recordId = "${streamId}_${viewer.uid}"
        return try {
            val now = FieldValue.serverTimestamp()
            val viewerRef = db.collection("stream_viewers").document(recordId)
            val streamRef = db.collection("streams").document(streamId)
            val existing = viewerRef.get().await()

            val batch = db.batch()
            if (!existing.exists()) {
                batch.set(
                    viewerRef,
                    mapOf(
                        "id" to recordId,
                        "streamId" to streamId,
                        "viewerId" to viewer.uid,
                        "username" to viewer.username.take(32),
                        "active" to true,
                        "joinedAt" to now,
                        "lastHeartbeatAt" to now
                    )
                )
                batch.update(
                    streamRef,
                    mapOf(
                        "viewerCount" to FieldValue.increment(1L),
                        "updatedAt" to now
                    )
                )
            } else {
                val wasActive = existing.getBoolean("active") == true
                batch.update(
                    viewerRef,
                    mapOf(
                        "active" to true,
                        "lastHeartbeatAt" to now
                    )
                )
                if (!wasActive) {
                    batch.update(
                        streamRef,
                        mapOf(
                            "viewerCount" to FieldValue.increment(1L),
                            "updatedAt" to now
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(recordId)
        } catch (e: Exception) {
            Result.failure(
                FirestoreErrorHandler.buildError(e, OperationType.WRITE, "stream_viewers/$recordId", firebase.auth)
            )
        }
    }

    override suspend fun sendViewerHeartbeat(viewerRecordId: String): Result<Unit> {
        val db = firebase.firestore ?: return Result.success(Unit)
        return try {
            db.collection("stream_viewers").document(viewerRecordId).update(
                mapOf(
                    "active" to true,
                    "lastHeartbeatAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun leaveAsViewer(streamId: String, viewerRecordId: String): Result<Unit> {
        val db = firebase.firestore ?: return Result.success(Unit)
        return try {
            val viewerRef = db.collection("stream_viewers").document(viewerRecordId)
            val streamRef = db.collection("streams").document(streamId)
            val snap = viewerRef.get().await()
            if (snap.exists() && snap.getBoolean("active") == true) {
                val now = FieldValue.serverTimestamp()
                val batch = db.batch()
                batch.update(
                    viewerRef,
                    mapOf(
                        "active" to false,
                        "lastHeartbeatAt" to now
                    )
                )
                val streamSnap = streamRef.get().await()
                if (streamSnap.exists() &&
                    streamSnap.getString("status") == StreamStatus.LIVE.value &&
                    (streamSnap.getLong("viewerCount") ?: 0L) > 0L
                ) {
                    batch.update(
                        streamRef,
                        mapOf(
                            "viewerCount" to FieldValue.increment(-1L),
                            "updatedAt" to now
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
