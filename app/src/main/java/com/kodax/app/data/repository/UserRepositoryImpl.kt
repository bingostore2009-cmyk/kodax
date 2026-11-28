package com.kodax.app.data.repository

import android.net.Uri
import com.google.firebase.firestore.FieldValue
import com.kodax.app.data.model.UserPrivateInfo
import com.kodax.app.data.model.UserProfile
import com.kodax.app.data.remote.FirebaseClientProvider
import com.kodax.app.data.remote.FirestoreErrorHandler
import com.kodax.app.data.remote.OperationType
import com.kodax.app.domain.repository.UserRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class UserRepositoryImpl(
    private val firebase: FirebaseClientProvider
) : UserRepository {

    override fun observeProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val db = firebase.firestore
        if (db == null || uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val path = "users/$uid"
        val reg = db.collection("users").document(uid).addSnapshotListener { snap, error ->
            if (error != null) {
                FirestoreErrorHandler.buildError(error, OperationType.GET, path, firebase.auth)
                return@addSnapshotListener
            }
            trySend(snap?.toObject(UserProfile::class.java))
        }
        awaitClose { reg.remove() }
    }

    override fun observePrivateInfo(uid: String): Flow<UserPrivateInfo?> = callbackFlow {
        val db = firebase.firestore
        if (db == null || uid.isBlank()) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val path = "users/$uid/private/info"
        val reg = db.collection("users").document(uid)
            .collection("private").document("info")
            .addSnapshotListener { snap, error ->
                if (error != null) {
                    FirestoreErrorHandler.buildError(error, OperationType.GET, path, firebase.auth)
                    return@addSnapshotListener
                }
                trySend(snap?.toObject(UserPrivateInfo::class.java))
            }
        awaitClose { reg.remove() }
    }

    override suspend fun getProfile(uid: String): Result<UserProfile> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        return try {
            val snap = db.collection("users").document(uid).get().await()
            val profile = snap.toObject(UserProfile::class.java)
                ?: return Result.failure(IllegalStateException("User not found."))
            Result.success(profile)
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.buildError(e, OperationType.GET, "users/$uid", firebase.auth))
        }
    }

    override suspend fun searchUsersByUsername(
        query: String,
        excludeUid: String?
    ): Result<List<UserProfile>> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        val clean = query.trim().lowercase()
        return try {
            val snapshot = if (clean.isEmpty()) {
                db.collection("users")
                    .limit(25)
                    .get()
                    .await()
            } else {
                db.collection("users")
                    .orderBy("usernameLower")
                    .startAt(clean)
                    .endAt(clean + "\uf8ff")
                    .limit(25)
                    .get()
                    .await()
            }
            val list = snapshot.documents
                .mapNotNull { it.toObject(UserProfile::class.java) }
                .filter { it.uid != excludeUid }
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.buildError(e, OperationType.LIST, "users", firebase.auth))
        }
    }

    override suspend fun isUsernameAvailable(username: String): Result<Boolean> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        val lower = username.trim().lowercase()
        return try {
            val snap = db.collection("usernames").document(lower).get().await()
            Result.success(!snap.exists())
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.buildError(e, OperationType.GET, "usernames/$lower", firebase.auth))
        }
    }

    override suspend fun updateProfile(
        uid: String,
        bio: String,
        newUsername: String?
    ): Result<UserProfile> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        val cleanBio = bio.trim().take(200)
        return try {
            val userRef = db.collection("users").document(uid)
            val currentSnap = userRef.get().await()
            val current = currentSnap.toObject(UserProfile::class.java)
                ?: return Result.failure(IllegalStateException("Profile not found."))

            val cleanNewUsername = newUsername?.trim()?.takeIf { it.isNotEmpty() && it != current.username }
            if (cleanNewUsername != null) {
                if (!USERNAME_REGEX.matches(cleanNewUsername)) {
                    return Result.failure(IllegalArgumentException("Username must be 3-24 letters, numbers, or underscores."))
                }
                val newLower = cleanNewUsername.lowercase()
                val existingClaim = db.collection("usernames").document(newLower).get().await()
                if (existingClaim.exists() && existingClaim.getString("uid") != uid) {
                    return Result.failure(IllegalStateException("Username @$cleanNewUsername is already taken."))
                }

                val now = FieldValue.serverTimestamp()
                val batch = db.batch()
                if (current.usernameLower != newLower) {
                    batch.delete(db.collection("usernames").document(current.usernameLower))
                    batch.set(
                        db.collection("usernames").document(newLower),
                        mapOf(
                            "uid" to uid,
                            "username" to cleanNewUsername,
                            "createdAt" to now
                        )
                    )
                }
                batch.update(
                    userRef,
                    mapOf(
                        "username" to cleanNewUsername,
                        "usernameLower" to newLower,
                        "updatedAt" to now
                    )
                )
                batch.commit().await()
            }

            if (cleanBio != current.bio) {
                userRef.update(
                    mapOf(
                        "bio" to cleanBio,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val updatedSnap = userRef.get().await()
            val updated = updatedSnap.toObject(UserProfile::class.java) ?: current
            Result.success(updated)
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.buildError(e, OperationType.UPDATE, "users/$uid", firebase.auth))
        }
    }

    override suspend fun uploadAvatar(uid: String, imageUri: Uri): Result<String> {
        val storage = firebase.storage ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firebase Storage not configured.")
        )
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        return try {
            val avatarRef = storage.reference.child("avatars/$uid/avatar_${System.currentTimeMillis()}.jpg")
            avatarRef.putFile(imageUri).await()
            val downloadUrl = avatarRef.downloadUrl.await().toString().take(512)
            db.collection("users").document(uid).update(
                mapOf(
                    "avatarUrl" to downloadUrl,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(downloadUrl)
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.buildError(e, OperationType.UPDATE, "users/$uid", firebase.auth))
        }
    }

    override suspend fun updateNotificationPreference(uid: String, enabled: Boolean): Result<Unit> {
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )
        return try {
            db.collection("users").document(uid)
                .collection("private").document("info")
                .update(
                    mapOf(
                        "pushNotificationsEnabled" to enabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                FirestoreErrorHandler.buildError(
                    e,
                    OperationType.UPDATE,
                    "users/$uid/private/info",
                    firebase.auth
                )
            )
        }
    }

    companion object {
        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9_]{3,24}$")
    }
}
