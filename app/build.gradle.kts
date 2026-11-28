import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val zegoAppId: Long = (localProperties.getProperty("ZEGO_APP_ID")
    ?: System.getenv("ZEGO_APP_ID")
    ?: "0").toLongOrNull() ?: 0L

val firestoreDatabaseId: String = localProperties.getProperty("FIREBASE_DATABASE_ID")
    ?: System.getenv("FIREBASE_DATABASE_ID")
    ?: "ai-studio-553d8b7e-9119-42e5-bafd-da1f5183612e"

val functionsRegion: String = localProperties.getProperty("FIREBASE_FUNCTIONS_REGION")
    ?: System.getenv("FIREBASE_FUNCTIONS_REGION")
    ?: "europe-west2"

android {
    namespace = "com.kodax.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kodax.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("long", "ZEGO_APP_ID", "${zegoAppId}L")
        buildConfigField("String", "FIREBASE_DATABASE_ID", "\"$firestoreDatabaseId\"")
        buildConfigField("String", "FIREBASE_FUNCTIONS_REGION", "\"$functionsRegion\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth.ktx)
    implementation(libs.firebase.firestore.ktx)
    implementation(libs.firebase.storage.ktx)
    implementation(libs.firebase.functions.ktx)

    implementation(libs.coil.compose)
    implementation(libs.zego.express.video)
}
