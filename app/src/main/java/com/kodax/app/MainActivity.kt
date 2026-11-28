package com.kodax.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import com.kodax.app.navigation.KodaxNavHost
import com.kodax.app.presentation.theme.KodaxTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.parseColor("#080808")),
            navigationBarStyle = SystemBarStyle.dark(Color.parseColor("#080808"))
        )

        val appContainer = (application as KodaxApplication).container
        lifecycleScope.launch {
            appContainer.firebaseClient.verifyConnection()
        }

        setContent {
            KodaxTheme {
                KodaxNavHost(container = appContainer)
            }
        }
    }
}
