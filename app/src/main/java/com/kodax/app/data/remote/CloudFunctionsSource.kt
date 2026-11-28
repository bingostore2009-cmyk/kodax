package com.kodax.app.data.remote

import com.kodax.app.data.model.ZegoTokenResult
import com.kodax.app.domain.repository.StreamingTokenRepository
import kotlinx.coroutines.tasks.await

class CloudFunctionsSource(
    private val firebase: FirebaseClientProvider
) : StreamingTokenRepository {

    override suspend fun fetchZegoToken(
        roomId: String,
        streamId: String?,
        role: String,
        guestViewerId: String?
    ): Result<ZegoTokenResult> {
        val functions = firebase.functions ?: return Result.failure(
            IllegalStateException(firebase.configurationError ?: "Firebase Functions not configured.")
        )

        return try {
            val payload = hashMapOf<String, Any?>(
                "roomId" to roomId,
                "streamId" to streamId,
                "role" to role,
                "guestViewerId" to guestViewerId
            )
            val result = functions
                .getHttpsCallable("generateZegoToken")
                .call(payload)
                .await()

            @Suppress("UNCHECKED_CAST")
            val data = result.getData() as? Map<String, Any?>
                ?: return Result.failure(IllegalStateException("Invalid token response from server."))

            val token = data["token"] as? String
                ?: return Result.failure(IllegalStateException("Missing ZEGOCLOUD token in server response."))
            val userId = data["userId"] as? String ?: ""
            val returnedRoomId = data["roomId"] as? String ?: roomId
            val expiresAt = (data["expiresAtEpochSeconds"] as? Number)?.toLong() ?: 0L

            Result.success(
                ZegoTokenResult(
                    token = token,
                    userId = userId,
                    roomId = returnedRoomId,
                    expiresAtEpochSeconds = expiresAt
                )
            )
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    e.message ?: "Unable to obtain streaming authorization token.",
                    e
                )
            )
        }
    }
}
