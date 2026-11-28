package com.kodax.app

import android.app.Application
import com.kodax.app.data.remote.CloudFunctionsSource
import com.kodax.app.data.remote.FirebaseClientProvider
import com.kodax.app.data.repository.AuthRepositoryImpl
import com.kodax.app.data.repository.ChatRepositoryImpl
import com.kodax.app.data.repository.NotificationRepositoryImpl
import com.kodax.app.data.repository.StreamRepositoryImpl
import com.kodax.app.data.repository.UserRepositoryImpl
import com.kodax.app.domain.repository.AuthRepository
import com.kodax.app.domain.repository.ChatRepository
import com.kodax.app.domain.repository.NotificationRepository
import com.kodax.app.domain.repository.StreamRepository
import com.kodax.app.domain.repository.StreamingTokenRepository
import com.kodax.app.domain.repository.UserRepository
import com.kodax.app.streaming.ZegoEngineManager

class KodaxAppContainer(application: Application) {
    val firebaseClient = FirebaseClientProvider(application)

    val authRepository: AuthRepository = AuthRepositoryImpl(firebaseClient)
    val userRepository: UserRepository = UserRepositoryImpl(firebaseClient)
    val streamRepository: StreamRepository = StreamRepositoryImpl(firebaseClient)
    val chatRepository: ChatRepository = ChatRepositoryImpl(firebaseClient)
    val notificationRepository: NotificationRepository = NotificationRepositoryImpl(firebaseClient)
    val streamingTokenRepository: StreamingTokenRepository = CloudFunctionsSource(firebaseClient)

    val zegoEngineManager: ZegoEngineManager = ZegoEngineManager(
        application = application,
        tokenRepository = streamingTokenRepository
    )
}

class KodaxApplication : Application() {
    lateinit var container: KodaxAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = KodaxAppContainer(this)
    }
}
