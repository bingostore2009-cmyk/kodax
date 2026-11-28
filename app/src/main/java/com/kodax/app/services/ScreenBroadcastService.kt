package com.kodax.app.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.kodax.app.KodaxApplication
import com.kodax.app.MainActivity
import com.kodax.app.R
import com.kodax.app.data.model.LiveStream
import com.kodax.app.streaming.ZegoConnectionState
import com.kodax.app.streaming.ZegoScreenEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class BroadcastServiceState(
    val isLive: Boolean = false,
    val isStarting: Boolean = false,
    val activeStream: LiveStream? = null,
    val micMuted: Boolean = false,
    val gameAudioMuted: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val connectionState: ZegoConnectionState = ZegoConnectionState.IDLE,
    val warningMessage: String? = null,
    val errorMessage: String? = null
)

class ScreenBroadcastService : LifecycleService() {

    private val appContainer by lazy {
        (application as KodaxApplication).container
    }

    private var timerJob: Job? = null
    private var eventCollectorJob: Job? = null
    private var connectionCollectorJob: Job? = null
    private var foregroundPromoted = false

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START_BROADCAST -> {
                val streamId = intent.getStringExtra(EXTRA_STREAM_ID) ?: ""
                val roomId = intent.getStringExtra(EXTRA_ROOM_ID) ?: ""
                val zegoStreamId = intent.getStringExtra(EXTRA_ZEGO_STREAM_ID) ?: ""
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "KODAX Live"
                val category = intent.getStringExtra(EXTRA_CATEGORY) ?: "GAMING"
                val userId = intent.getStringExtra(EXTRA_USER_ID) ?: ""
                val username = intent.getStringExtra(EXTRA_USERNAME) ?: ""
                val token = intent.getStringExtra(EXTRA_TOKEN) ?: ""
                val captureGameAudio = intent.getBooleanExtra(EXTRA_CAPTURE_GAME_AUDIO, true)
                val micMuted = intent.getBooleanExtra(EXTRA_MIC_MUTED, false)

                beginBroadcastSession(
                    streamId = streamId,
                    roomId = roomId,
                    zegoStreamId = zegoStreamId,
                    title = title,
                    category = category,
                    userId = userId,
                    username = username,
                    token = token,
                    captureGameAudio = captureGameAudio,
                    micMuted = micMuted
                )
            }
            ACTION_TOGGLE_MIC -> {
                val nextMuted = !_broadcastState.value.micMuted
                appContainer.zegoEngineManager.setMicrophoneMuted(nextMuted)
                _broadcastState.update { it.copy(micMuted = nextMuted) }
                refreshNotification()
            }
            ACTION_TOGGLE_GAME_AUDIO -> {
                val nextMuted = !_broadcastState.value.gameAudioMuted
                appContainer.zegoEngineManager.setGameAudioMuted(nextMuted)
                _broadcastState.update { it.copy(gameAudioMuted = nextMuted) }
                refreshNotification()
            }
            ACTION_STOP_BROADCAST -> {
                stopBroadcastAndCleanup(errorMessage = null)
            }
        }
        return START_NOT_STICKY
    }

    private fun beginBroadcastSession(
        streamId: String,
        roomId: String,
        zegoStreamId: String,
        title: String,
        category: String,
        userId: String,
        username: String,
        token: String,
        captureGameAudio: Boolean,
        micMuted: Boolean
    ) {
        if (_broadcastState.value.isLive || _broadcastState.value.isStarting) {
            return
        }

        _broadcastState.value = BroadcastServiceState(
            isLive = false,
            isStarting = true,
            activeStream = LiveStream(
                id = streamId,
                streamerId = userId,
                streamerUsername = username,
                title = title,
                gameCategory = category,
                roomId = roomId,
                zegoStreamId = zegoStreamId
            ),
            micMuted = micMuted,
            gameAudioMuted = !captureGameAudio,
            connectionState = ZegoConnectionState.CONNECTING
        )

        // Promote with MICROPHONE foreground type first (Android 14+ requires MediaProjection consent before MEDIA_PROJECTION type)
        startSafeForeground(includeMediaProjection = false)

        observeZegoEvents()

        val result = appContainer.zegoEngineManager.startScreenBroadcast(
            roomId = roomId,
            streamId = zegoStreamId,
            userId = userId,
            username = username,
            token = token,
            captureGameAudio = captureGameAudio,
            micMuted = micMuted
        )

        result.onFailure { err ->
            stopBroadcastAndCleanup(errorMessage = err.message ?: "Failed to start broadcast.")
        }
    }

    private fun observeZegoEvents() {
        eventCollectorJob?.cancel()
        eventCollectorJob = lifecycleScope.launch {
            appContainer.zegoEngineManager.screenEvents.collect { event ->
                when (event) {
                    ZegoScreenEvent.ScreenCaptureStarted -> {
                        // Now MediaProjection is active; elevate to MEDIA_PROJECTION foreground service type
                        startSafeForeground(includeMediaProjection = true)
                        _broadcastState.update {
                            it.copy(
                                isLive = true,
                                isStarting = false,
                                errorMessage = null
                            )
                        }
                        startElapsedTimer()
                        refreshNotification()
                    }
                    is ZegoScreenEvent.ScreenCaptureWarning -> {
                        _broadcastState.update {
                            it.copy(
                                gameAudioMuted = true,
                                warningMessage = event.message
                            )
                        }
                        refreshNotification()
                    }
                    is ZegoScreenEvent.ScreenCaptureTerminated -> {
                        stopBroadcastAndCleanup(errorMessage = event.reason)
                    }
                }
            }
        }

        connectionCollectorJob?.cancel()
        connectionCollectorJob = lifecycleScope.launch {
            appContainer.zegoEngineManager.connectionState.collect { state ->
                _broadcastState.update { it.copy(connectionState = state) }
            }
        }
    }

    private fun startElapsedTimer() {
        timerJob?.cancel()
        timerJob = lifecycleScope.launch {
            while (isActive && _broadcastState.value.isLive) {
                delay(1000L)
                _broadcastState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1L) }
                if (_broadcastState.value.elapsedSeconds % 5L == 0L) {
                    refreshNotification()
                }
            }
        }
    }

    private fun startSafeForeground(includeMediaProjection: Boolean) {
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val serviceType = if (includeMediaProjection) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                startForeground(NOTIFICATION_ID, notification, serviceType)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val serviceType = if (includeMediaProjection) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE
                }
                startForeground(NOTIFICATION_ID, notification, serviceType)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foregroundPromoted = true
        } catch (e: SecurityException) {
            Log.e(TAG, "Foreground service permission error: ${e.message}", e)
            if (includeMediaProjection) {
                stopBroadcastAndCleanup("Screen capture permission is required to stay live.")
            }
        }
    }

    private fun refreshNotification() {
        if (!foregroundPromoted) return
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val state = _broadcastState.value
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenBroadcastService::class.java).apply { action = ACTION_STOP_BROADCAST },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val micIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ScreenBroadcastService::class.java).apply { action = ACTION_TOGGLE_MIC },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val streamTitle = state.activeStream?.title ?: "Live Gameplay"
        val elapsedFormatted = formatElapsed(state.elapsedSeconds)
        val statusText = if (state.isLive) {
            "LIVE • $elapsedFormatted • ${state.activeStream?.gameCategory ?: "GAMING"}"
        } else {
            "Preparing screen capture..."
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_broadcast_status)
            .setContentTitle("KODAX — $streamTitle")
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(
                0,
                if (state.micMuted) "Unmute Mic" else "Mute Mic",
                micIntent
            )
            .addAction(0, "Stop Live", stopIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun stopBroadcastAndCleanup(errorMessage: String?) {
        timerJob?.cancel()
        eventCollectorJob?.cancel()
        connectionCollectorJob?.cancel()

        val activeStreamId = _broadcastState.value.activeStream?.id
        appContainer.zegoEngineManager.stopScreenBroadcast()

        if (!activeStreamId.isNullOrBlank()) {
            lifecycleScope.launch {
                appContainer.streamRepository.endStreamSession(activeStreamId)
            }
        }

        _broadcastState.value = BroadcastServiceState(
            isLive = false,
            isStarting = false,
            activeStream = null,
            errorMessage = errorMessage
        )

        foregroundPromoted = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // If user swipes KODAX away from recents, end the Firestore & ZEGOCLOUD session cleanly
        if (_broadcastState.value.isLive || _broadcastState.value.isStarting) {
            stopBroadcastAndCleanup(errorMessage = null)
        }
    }

    override fun onDestroy() {
        timerJob?.cancel()
        eventCollectorJob?.cancel()
        connectionCollectorJob?.cancel()
        super.onDestroy()
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.broadcast_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.broadcast_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun formatElapsed(totalSeconds: Long): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format("%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }

    companion object {
        private const val TAG = "ScreenBroadcastService"
        private const val CHANNEL_ID = "kodax_live_broadcast_channel"
        private const val NOTIFICATION_ID = 4109

        const val ACTION_START_BROADCAST = "com.kodax.app.action.START_BROADCAST"
        const val ACTION_STOP_BROADCAST = "com.kodax.app.action.STOP_BROADCAST"
        const val ACTION_TOGGLE_MIC = "com.kodax.app.action.TOGGLE_MIC"
        const val ACTION_TOGGLE_GAME_AUDIO = "com.kodax.app.action.TOGGLE_GAME_AUDIO"

        private const val EXTRA_STREAM_ID = "extra_stream_id"
        private const val EXTRA_ROOM_ID = "extra_room_id"
        private const val EXTRA_ZEGO_STREAM_ID = "extra_zego_stream_id"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_CATEGORY = "extra_category"
        private const val EXTRA_USER_ID = "extra_user_id"
        private const val EXTRA_USERNAME = "extra_username"
        private const val EXTRA_TOKEN = "extra_token"
        private const val EXTRA_CAPTURE_GAME_AUDIO = "extra_capture_game_audio"
        private const val EXTRA_MIC_MUTED = "extra_mic_muted"

        private val _broadcastState = MutableStateFlow(BroadcastServiceState())
        val broadcastState: StateFlow<BroadcastServiceState> = _broadcastState.asStateFlow()

        fun start(
            context: Context,
            stream: LiveStream,
            userId: String,
            username: String,
            token: String,
            captureGameAudio: Boolean,
            micMuted: Boolean
        ) {
            val intent = Intent(context, ScreenBroadcastService::class.java).apply {
                action = ACTION_START_BROADCAST
                putExtra(EXTRA_STREAM_ID, stream.id)
                putExtra(EXTRA_ROOM_ID, stream.roomId)
                putExtra(EXTRA_ZEGO_STREAM_ID, stream.zegoStreamId)
                putExtra(EXTRA_TITLE, stream.title)
                putExtra(EXTRA_CATEGORY, stream.gameCategory)
                putExtra(EXTRA_USER_ID, userId)
                putExtra(EXTRA_USERNAME, username)
                putExtra(EXTRA_TOKEN, token)
                putExtra(EXTRA_CAPTURE_GAME_AUDIO, captureGameAudio)
                putExtra(EXTRA_MIC_MUTED, micMuted)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenBroadcastService::class.java).apply {
                action = ACTION_STOP_BROADCAST
            }
            context.startService(intent)
        }

        fun toggleMic(context: Context) {
            val intent = Intent(context, ScreenBroadcastService::class.java).apply {
                action = ACTION_TOGGLE_MIC
            }
            context.startService(intent)
        }

        fun toggleGameAudio(context: Context) {
            val intent = Intent(context, ScreenBroadcastService::class.java).apply {
                action = ACTION_TOGGLE_GAME_AUDIO
            }
            context.startService(intent)
        }

        fun clearError() {
            _broadcastState.update { it.copy(errorMessage = null, warningMessage = null) }
        }
    }
}
