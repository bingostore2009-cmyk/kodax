package com.kodax.app.streaming

import com.kodax.app.BuildConfig

object ZegoConfig {
    val appId: Long = BuildConfig.ZEGO_APP_ID

    val isConfigured: Boolean
        get() = appId > 0L

    const val SETUP_INSTRUCTIONS =
        "ZEGOCLOUD AppID is not configured. Set ZEGO_APP_ID in local.properties and deploy the generateZegoToken Firebase Cloud Function with ZEGO_APP_ID and ZEGO_SERVER_SECRET."
}
