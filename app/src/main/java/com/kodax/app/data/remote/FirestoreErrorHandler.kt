package com.kodax.app.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

object FirestoreErrorHandler {
    private const val TAG = "KodaxFirestoreError"

    fun buildError(
        error: Throwable,
        operationType: OperationType,
        path: String?,
        auth: FirebaseAuth?
    ): IllegalStateException {
        val currentUser = auth?.currentUser
        val payload = JSONObject().apply {
            put("error", error.message ?: error.toString())
            put("operationType", operationType.value)
            put("path", path ?: "")
            put("authInfo", JSONObject().apply {
                put("userId", currentUser?.uid ?: JSONObject.NULL)
                put("email", currentUser?.email ?: JSONObject.NULL)
                put("emailVerified", currentUser?.isEmailVerified ?: false)
            })
        }
        Log.e(TAG, "Firestore Error: $payload", error)

        val friendlyMessage = when {
            error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Access denied for this action. Verify your account permissions."
            error is FirebaseFirestoreException &&
                error.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Network unavailable. Check your internet connection."
            else -> error.message ?: "Unexpected database error."
        }
        return IllegalStateException(friendlyMessage, error)
    }
}
