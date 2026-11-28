package com.kodax.app.streaming

import android.app.Application
import android.os.Build
import android.util.Log
import android.view.TextureView
import com.kodax.app.domain.repository.StreamingTokenRepository
import im.zego.zegoexpress.ZegoExpressEngine
import im.zego.zegoexpress.callback.IZegoEventHandler
import im.zego.zegoexpress.constants.ZegoAudioChannel
import im.zego.zegoexpress.constants.ZegoAudioConfigPreset
import im.zego.zegoexpress.constants.ZegoAudioSampleRate
import im.zego.zegoexpress.constants.ZegoAudioSourceType
import im.zego.zegoexpress.constants.ZegoPlayerState
import im.zego.zegoexpress.constants.ZegoPublishChannel
import im.zego.zegoexpress.constants.ZegoPublisherState
import im.zego.zegoexpress.constants.ZegoRoomStateChangedReason
import im.zego.zegoexpress.constants.ZegoScenario
import im.zego.zegoexpress.constants.ZegoScreenCaptureExceptionType
import im.zego.zegoexpress.constants.ZegoVideoConfigPreset
import im.zego.zegoexpress.constants.ZegoVideoSourceType
import im.zego.zegoexpress.constants.ZegoViewMode
import im.zego.zegoexpress.entity.ZegoAudioConfig
import im.zego.zegoexpress.entity.ZegoAudioSourceMixConfig
import im.zego.zegoexpress.entity.ZegoCanvas
import im.zego.zegoexpress.entity.ZegoEngineProfile
import im.zego.zegoexpress.entity.ZegoRoomConfig
import im.zego.zegoexpress.entity.ZegoScreenCaptureConfig
import im.zego.zegoexpress.entity.ZegoUser
import im.zego.zegoexpress.entity.ZegoVideoConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class ZegoConnectionState {
    IDLE,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    DISCONNECTED,
    ERROR
}

sealed interface ZegoScreenEvent {
    data object ScreenCaptureStarted : ZegoScreenEvent
    data class ScreenCaptureWarning(val message: String) : ZegoScreenEvent
    data class ScreenCaptureTerminated(val reason: String) : ZegoScreenEvent
}

class ZegoEngineManager(
    private val application: Application,
    private val tokenRepository: StreamingTokenRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var currentRoomId: String? = null
    private var currentStreamId: String? = null
    private var currentRole: String = "viewer"
    private var currentGuestId: String? = null
    private var isBroadcasting = false
    private var isCaptureAudioEnabled = true

    private val _connectionState = MutableStateFlow(ZegoConnectionState.IDLE)
    val connectionState: StateFlow<ZegoConnectionState> = _connectionState.asStateFlow()

    private val _isPublishing = MutableStateFlow(false)
    val isPublishing: StateFlow<Boolean> = _isPublishing.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _videoSize = MutableStateFlow(Pair(1080, 1920))
    val videoSize: StateFlow<Pair<Int, Int>> = _videoSize.asStateFlow()

    private val _statusError = MutableStateFlow<String?>(null)
    val statusError: StateFlow<String?> = _statusError.asStateFlow()

    private val _screenEvents = MutableSharedFlow<ZegoScreenEvent>(extraBufferCapacity = 8)
    val screenEvents: SharedFlow<ZegoScreenEvent> = _screenEvents.asSharedFlow()

    private val eventHandler = object : IZegoEventHandler() {
        override fun onRoomStateChanged(
            roomID: String?,
            reason: ZegoRoomStateChangedReason?,
            errorCode: Int,
            extendedData: JSONObject?
        ) {
            when (reason) {
                ZegoRoomStateChangedReason.LOGINING -> {
                    _connectionState.value = ZegoConnectionState.CONNECTING
                }
                ZegoRoomStateChangedReason.LOGINED,
                ZegoRoomStateChangedReason.RECONNECTED -> {
                    _connectionState.value = ZegoConnectionState.CONNECTED
                    _statusError.value = null
                }
                ZegoRoomStateChangedReason.RECONNECTING -> {
                    _connectionState.value = ZegoConnectionState.RECONNECTING
                }
                ZegoRoomStateChangedReason.LOGIN_FAILED,
                ZegoRoomStateChangedReason.RECONNECT_FAILED,
                ZegoRoomStateChangedReason.KICK_OUT -> {
                    _connectionState.value = ZegoConnectionState.ERROR
                    _statusError.value = "Stream room disconnected (code $errorCode)."
                    if (isBroadcasting) {
                        _screenEvents.tryEmit(
                            ZegoScreenEvent.ScreenCaptureTerminated("Room connection lost ($reason).")
                        )
                    }
                }
                ZegoRoomStateChangedReason.LOGOUT,
                ZegoRoomStateChangedReason.LOGOUT_FAILED,
                null -> {
                    _connectionState.value = ZegoConnectionState.DISCONNECTED
                }
            }
        }

        override fun onRoomTokenWillExpire(roomID: String?, remainTimeInSeconds: Int) {
            val room = roomID ?: return
            scope.launch {
                val tokenResult = tokenRepository.fetchZegoToken(
                    roomId = room,
                    streamId = currentStreamId,
                    role = currentRole,
                    guestViewerId = currentGuestId
                )
                tokenResult.onSuccess { res ->
                    ZegoExpressEngine.getEngine()?.renewToken(room, res.token)
                }.onFailure { err ->
                    Log.w(TAG, "Failed to renew ZEGOCLOUD token: ${err.message}")
                }
            }
        }

        override fun onPublisherStateUpdate(
            streamID: String?,
            state: ZegoPublisherState?,
            errorCode: Int,
            extendedData: JSONObject?
        ) {
            _isPublishing.value = state == ZegoPublisherState.PUBLISHING
            if (errorCode != 0) {
                _statusError.value = "Broadcast stream warning (code $errorCode)."
            }
        }

        override fun onPlayerStateUpdate(
            streamID: String?,
            state: ZegoPlayerState?,
            errorCode: Int,
            extendedData: JSONObject?
        ) {
            _isPlaying.value = state == ZegoPlayerState.PLAYING
            if (errorCode != 0) {
                _statusError.value = "Playback interrupted (code $errorCode)."
            } else if (state == ZegoPlayerState.PLAYING) {
                _statusError.value = null
            }
        }

        override fun onPlayerVideoSizeChanged(streamID: String?, width: Int, height: Int) {
            if (width > 0 && height > 0) {
                _videoSize.value = width to height
            }
        }

        override fun onMobileScreenCaptureStart() {
            super.onMobileScreenCaptureStart()
            _screenEvents.tryEmit(ZegoScreenEvent.ScreenCaptureStarted)
        }

        override fun onMobileScreenCaptureExceptionOccurred(
            exceptionType: ZegoScreenCaptureExceptionType?
        ) {
            super.onMobileScreenCaptureExceptionOccurred(exceptionType)
            Log.w(TAG, "Screen capture exception: $exceptionType")
            val name = exceptionType?.name?.lowercase() ?: ""
            when {
                name.contains("audionotsupported") ||
                name.contains("audio_not_supported") ||
                name.contains("audiocreatefailed") ||
                name.contains("audio_create_failed") ||
                name.contains("audiodeviceexception") ||
                name.contains("audio_device_exception") -> {
                    // Respect titles with ALLOW_CAPTURE_BY_NONE or OS audio capture denial without killing video + mic
                    isCaptureAudioEnabled = false
                    updateScreenAudioFallback()
                    _screenEvents.tryEmit(
                        ZegoScreenEvent.ScreenCaptureWarning(
                            "Internal game audio capture is restricted by this game or device. Microphone remains live."
                        )
                    )
                }
                name.contains("mediaprojection") ||
                name.contains("media_projection") ||
                name.contains("permission") -> {
                    _screenEvents.tryEmit(
                        ZegoScreenEvent.ScreenCaptureTerminated("Screen capture permission was denied or revoked.")
                    )
                }
                name.contains("foreground") -> {
                    _screenEvents.tryEmit(
                        ZegoScreenEvent.ScreenCaptureTerminated("Foreground broadcast service failed to start.")
                    )
                }
                else -> {
                    _screenEvents.tryEmit(
                        ZegoScreenEvent.ScreenCaptureTerminated("Screen capture was interrupted by the system.")
                    )
                }
            }
        }
    }

    private fun ensureEngine(): ZegoExpressEngine? {
        if (!ZegoConfig.isConfigured) {
            _statusError.value = ZegoConfig.SETUP_INSTRUCTIONS
            _connectionState.value = ZegoConnectionState.ERROR
            return null
        }

        ZegoExpressEngine.getEngine()?.let { existing ->
            existing.setEventHandler(eventHandler)
            return existing
        }

        val profile = ZegoEngineProfile().apply {
            appID = ZegoConfig.appId
            scenario = ZegoScenario.BROADCAST
            application = this@ZegoEngineManager.application
        }
        return ZegoExpressEngine.createEngine(profile, eventHandler)?.also { engine ->
            engine.enableHardwareEncoder(true)
            engine.enableHardwareDecoder(true)
        }
    }

    fun startScreenBroadcast(
        roomId: String,
        streamId: String,
        userId: String,
        username: String,
        token: String,
        captureGameAudio: Boolean = true,
        micMuted: Boolean = false
    ): Result<Unit> {
        val engine = ensureEngine()
            ?: return Result.failure(IllegalStateException(ZegoConfig.SETUP_INSTRUCTIONS))

        if (isBroadcasting) {
            return Result.failure(IllegalStateException("A broadcast session is already active."))
        }

        return try {
            currentRoomId = roomId
            currentStreamId = streamId
            currentRole = "broadcaster"
            currentGuestId = null
            isBroadcasting = true
            isCaptureAudioEnabled = captureGameAudio && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            _statusError.value = null
            _connectionState.value = ZegoConnectionState.CONNECTING

            // Configure high-efficiency 720p30 gameplay video + stereo audio
            val videoConfig = ZegoVideoConfig(ZegoVideoConfigPreset.PRESET_720P).apply {
                fps = 30
                bitrate = 2400
            }
            engine.setVideoConfig(videoConfig, ZegoPublishChannel.MAIN)
            engine.setAudioConfig(ZegoAudioConfig(ZegoAudioConfigPreset.HIGH_QUALITY_STEREO))

            // Set screen capture video + mixed microphone/system audio source on MAIN channel
            engine.setVideoSource(ZegoVideoSourceType.SCREEN_CAPTURE, ZegoPublishChannel.MAIN)
            val mixConfig = ZegoAudioSourceMixConfig().apply {
                enableMixScreenCapture = isCaptureAudioEnabled
            }
            engine.setAudioSource(ZegoAudioSourceType.MICROPHONE, mixConfig, ZegoPublishChannel.MAIN)
            engine.muteMicrophone(micMuted)

            val screenConfig = ZegoScreenCaptureConfig().apply {
                captureVideo = true
                captureAudio = isCaptureAudioEnabled
                audioParam?.sampleRate = ZegoAudioSampleRate.ZEGO_AUDIO_SAMPLE_RATE_44K
                audioParam?.channel = ZegoAudioChannel.STEREO
            }

            val zegoUser = ZegoUser(userId, username)
            val roomConfig = ZegoRoomConfig().apply {
                isUserStatusNotify = true
                this.token = token
            }
            engine.loginRoom(roomId, zegoUser, roomConfig)
            engine.startScreenCapture(screenConfig)
            engine.startPublishingStream(streamId, ZegoPublishChannel.MAIN)
            Result.success(Unit)
        } catch (e: Exception) {
            isBroadcasting = false
            _connectionState.value = ZegoConnectionState.ERROR
            _statusError.value = e.message ?: "Unable to start ZEGOCLOUD screen broadcast."
            Result.failure(e)
        }
    }

    fun setMicrophoneMuted(muted: Boolean) {
        ZegoExpressEngine.getEngine()?.muteMicrophone(muted)
    }

    fun setGameAudioMuted(muted: Boolean) {
        val engine = ZegoExpressEngine.getEngine() ?: return
        val allowCapture = !muted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        isCaptureAudioEnabled = allowCapture

        val mixConfig = ZegoAudioSourceMixConfig().apply {
            enableMixScreenCapture = allowCapture
        }
        engine.setAudioSource(ZegoAudioSourceType.MICROPHONE, mixConfig, ZegoPublishChannel.MAIN)

        val screenConfig = ZegoScreenCaptureConfig().apply {
            captureVideo = true
            captureAudio = allowCapture
            audioParam?.sampleRate = ZegoAudioSampleRate.ZEGO_AUDIO_SAMPLE_RATE_44K
            audioParam?.channel = ZegoAudioChannel.STEREO
        }
        engine.updateScreenCaptureConfig(screenConfig)
    }

    private fun updateScreenAudioFallback() {
        val engine = ZegoExpressEngine.getEngine() ?: return
        runCatching {
            val mixConfig = ZegoAudioSourceMixConfig().apply {
                enableMixScreenCapture = false
            }
            engine.setAudioSource(ZegoAudioSourceType.MICROPHONE, mixConfig, ZegoPublishChannel.MAIN)
            val screenConfig = ZegoScreenCaptureConfig().apply {
                captureVideo = true
                captureAudio = false
            }
            engine.updateScreenCaptureConfig(screenConfig)
        }
    }

    fun stopScreenBroadcast() {
        val engine = ZegoExpressEngine.getEngine()
        if (engine != null) {
            runCatching { engine.stopPublishingStream(ZegoPublishChannel.MAIN) }
            runCatching { engine.stopScreenCapture() }
            currentRoomId?.let { room ->
                runCatching { engine.logoutRoom(room) }
            }
        }
        isBroadcasting = false
        _isPublishing.value = false
        currentRoomId = null
        currentStreamId = null
        _connectionState.value = ZegoConnectionState.IDLE
    }

    fun startViewingStream(
        roomId: String,
        streamId: String,
        userId: String,
        username: String,
        token: String,
        textureView: TextureView,
        isGuest: Boolean
    ): Result<Unit> {
        val engine = ensureEngine()
            ?: return Result.failure(IllegalStateException(ZegoConfig.SETUP_INSTRUCTIONS))

        return try {
            currentRoomId = roomId
            currentStreamId = streamId
            currentRole = "viewer"
            currentGuestId = if (isGuest) userId else null
            _statusError.value = null
            _connectionState.value = ZegoConnectionState.CONNECTING

            val zegoUser = ZegoUser(userId, username)
            val roomConfig = ZegoRoomConfig().apply {
                isUserStatusNotify = false
                this.token = token
            }
            engine.loginRoom(roomId, zegoUser, roomConfig)

            val canvas = ZegoCanvas(textureView).apply {
                viewMode = ZegoViewMode.ASPECT_FILL
            }
            engine.startPlayingStream(streamId, canvas)
            Result.success(Unit)
        } catch (e: Exception) {
            _connectionState.value = ZegoConnectionState.ERROR
            _statusError.value = e.message ?: "Unable to connect to stream playback."
            Result.failure(e)
        }
    }

    fun stopViewingStream(streamId: String? = currentStreamId) {
        val engine = ZegoExpressEngine.getEngine()
        if (engine != null) {
            streamId?.let { id -> runCatching { engine.stopPlayingStream(id) } }
            currentRoomId?.let { room -> runCatching { engine.logoutRoom(room) } }
        }
        _isPlaying.value = false
        currentRoomId = null
        currentStreamId = null
        _connectionState.value = ZegoConnectionState.IDLE
    }

    fun releaseEngine() {
        stopScreenBroadcast()
        stopViewingStream()
        runCatching {
            ZegoExpressEngine.destroyEngine(null)
        }
    }

    companion object {
        private const val TAG = "ZegoEngineManager"
    }
}
