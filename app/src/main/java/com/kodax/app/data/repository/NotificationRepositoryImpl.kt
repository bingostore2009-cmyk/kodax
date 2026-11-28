package com.kodax.app.data.repository

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.kodax.app.data.model.AppNotification
import com.kodax.app.data.remote.FirebaseClientProvider
import com.kodax.app.data.remote.FirestoreErrorHandler
import com.kodax.app.data.remote.OperationType
import com.kodax.app.domain.repository.NotificationRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class NotificationRepositoryImpl(
    private val firebase: FirebaseClientProvider
) : NotificationRepository {

    override fun observeNotifications(uid: String): Flow<List<AppNotification>> = callbackFlow {
        val db = firebase.firestore
        if (db == null || uid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val reg = db.collection("notifications")
            .whereEqualTo("recipientId", uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(40)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    FirestoreErrorHandler.buildError(error, OperationType.LIST, "notifications", firebase.auth)
                    return@addSnapshotListener
                }
                val list = snapshot?.documents
                    ?.mapNotNull { it.toObject(AppNotification::class.java) }
                    ?: emptyList()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    override suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val db = firebase.firestore ?: return Result.success(Unit)
        return try {
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
