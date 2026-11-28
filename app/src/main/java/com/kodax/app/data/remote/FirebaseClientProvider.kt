package com.kodax.app.data.remote

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.Source
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import com.kodax.app.BuildConfig
import kotlinx.coroutines.tasks.await

class FirebaseClientProvider(context: Context) {

    val isConfigured: Boolean
    val configurationError: String?

    val auth: FirebaseAuth?
    val firestore: FirebaseFirestore?
    val storage: FirebaseStorage?
    val functions: FirebaseFunctions?

    init {
        val apps = FirebaseApp.getApps(context)
        val app = if (apps.isNotEmpty()) {
            apps.first()
        } else {
            runCatching { FirebaseApp.initializeApp(context) }.getOrNull()
        }

        if (app == null) {
            isConfigured = false
            configurationError =
                "Firebase configuration missing. Add app/google-services.json from Firebase project neat-plateau-mkpm1."
            auth = null
            firestore = null
            storage = null
            functions = null
        } else {
            isConfigured = true
            configurationError = null
            auth = FirebaseAuth.getInstance(app)
            firestore = runCatching {
                val dbId = BuildConfig.FIREBASE_DATABASE_ID
                val db = if (dbId.isNotBlank() && dbId != "(default)") {
                    FirebaseFirestore.getInstance(app, dbId)
                } else {
                    FirebaseFirestore.getInstance(app)
                }
                db.firestoreSettings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder().build()
                    )
                    .build()
                db
            }.getOrElse {
                FirebaseFirestore.getInstance(app)
            }
            storage = FirebaseStorage.getInstance(app)
            functions = FirebaseFunctions.getInstance(app, BuildConfig.FIREBASE_FUNCTIONS_REGION)
        }
    }

    suspend fun verifyConnection(): Result<Unit> {
        val db = firestore ?: return Result.failure(
            IllegalStateException(configurationError ?: "Firebase is not configured.")
        )
        return try {
            db.collection("streams")
                .limit(1)
                .get(Source.SERVER)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.w(TAG, "Firestore server connection check failed: ${e.message}")
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "FirebaseClientProvider"
    }
}
