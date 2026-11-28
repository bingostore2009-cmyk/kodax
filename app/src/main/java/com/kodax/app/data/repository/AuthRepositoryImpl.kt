package com.kodax.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.kodax.app.data.model.UserProfile
import com.kodax.app.data.remote.FirebaseClientProvider
import com.kodax.app.data.remote.FirestoreErrorHandler
import com.kodax.app.data.remote.OperationType
import com.kodax.app.domain.repository.AuthRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class AuthRepositoryImpl(
    private val firebase: FirebaseClientProvider
) : AuthRepository {

    override val currentUidFlow: Flow<String?> = callbackFlow {
        val auth = firebase.auth
        if (auth == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser?.uid)
        }
        auth.addAuthStateListener(listener)
        trySend(auth.currentUser?.uid)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    override fun currentUid(): String? = firebase.auth?.currentUser?.uid

    override fun isEmailVerified(): Boolean = firebase.auth?.currentUser?.isEmailVerified == true

    override suspend fun signIn(email: String, password: String): Result<UserProfile> {
        val auth = firebase.auth ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firebase Auth not configured.")
        )
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )

        return try {
            val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
            val uid = result.user?.uid ?: return Result.failure(IllegalStateException("Sign in failed."))

            // Mark online presence
            runCatching {
                db.collection("users").document(uid).update(
                    mapOf(
                        "isOnline" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val profileSnap = db.collection("users").document(uid).get().await()
            val profile = profileSnap.toObject(UserProfile::class.java)
                ?: return Result.failure(IllegalStateException("User profile not found."))
            Result.success(profile)
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.buildError(e, OperationType.GET, "users", auth))
        }
    }

    override suspend fun signUp(
        email: String,
        password: String,
        username: String
    ): Result<UserProfile> {
        val auth = firebase.auth ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firebase Auth not configured.")
        )
        val db = firebase.firestore ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firestore not configured.")
        )

        val cleanUsername = username.trim()
        val usernameLower = cleanUsername.lowercase()
        val cleanEmail = email.trim()

        if (!USERNAME_REGEX.matches(cleanUsername)) {
            return Result.failure(
                IllegalArgumentException("Username must be 3-24 letters, numbers, or underscores.")
            )
        }

        return try {
            // Check username availability before creating Firebase Auth account
            val claimSnap = db.collection("usernames").document(usernameLower).get().await()
            if (claimSnap.exists()) {
                return Result.failure(IllegalStateException("Username @$cleanUsername is already taken."))
            }

            val authResult = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user ?: return Result.failure(IllegalStateException("Account creation failed."))
            val uid = user.uid

            // Send verification email cleanly in background
            runCatching { user.sendEmailVerification().await() }

            val now = FieldValue.serverTimestamp()
            val batch = db.batch()

            val usernameRef = db.collection("usernames").document(usernameLower)
            batch.set(
                usernameRef,
                mapOf(
                    "uid" to uid,
                    "username" to cleanUsername,
                    "createdAt" to now
                )
            )

            val userRef = db.collection("users").document(uid)
            batch.set(
                userRef,
                mapOf(
                    "uid" to uid,
                    "username" to cleanUsername,
                    "usernameLower" to usernameLower,
                    "bio" to "",
                    "avatarUrl" to "",
                    "isAuthorizedStreamer" to false,
                    "isOnline" to true,
                    "followerCount" to 0L,
                    "createdAt" to now,
                    "updatedAt" to now
                )
            )

            val privateRef = userRef.collection("private").document("info")
            batch.set(
                privateRef,
                mapOf(
                    "uid" to uid,
                    "email" to cleanEmail,
                    "pushNotificationsEnabled" to true,
                    "updatedAt" to now
                )
            )

            try {
                batch.commit().await()
            } catch (commitError: Exception) {
                // Rollback Auth user if atomic username claim raced
                runCatching { user.delete().await() }
                throw commitError
            }

            Result.success(
                UserProfile(
                    uid = uid,
                    username = cleanUsername,
                    usernameLower = usernameLower,
                    bio = "",
                    avatarUrl = "",
                    isAuthorizedStreamer = false,
                    isOnline = true,
                    followerCount = 0L
                )
            )
        } catch (e: Exception) {
            Result.failure(FirestoreErrorHandler.buildError(e, OperationType.CREATE, "users", auth))
        }
    }

    override suspend fun sendPasswordReset(email: String): Result<Unit> {
        val auth = firebase.auth ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firebase Auth not configured.")
        )
        return try {
            auth.sendPasswordResetEmail(email.trim()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun signOut(): Result<Unit> {
        val auth = firebase.auth ?: return Result.success(Unit)
        val db = firebase.firestore
        val uid = auth.currentUser?.uid
        return try {
            if (uid != null && db != null) {
                runCatching {
                    db.collection("users").document(uid).update(
                        mapOf(
                            "isOnline" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            auth.signOut()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private val USERNAME_REGEX = Regex("^[a-zA-Z0-9_]{3,24}$")
    }
}
