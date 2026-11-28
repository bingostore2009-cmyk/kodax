# KODAX — Native Android Mobile Gaming Live-Streaming Platform

KODAX is a production-oriented native Android application built with **Kotlin**, **Jetpack Compose**, **Firebase** (Authentication, Cloud Firestore, Storage, Cloud Functions), **ZEGOCLOUD Express Video SDK**, and the **Android MediaProjection API**.

## Architecture
- `authentication/` — Email/password login, unique `@username` signup, password reset, persistent sessions
- `data/` — Firestore/Storage/Functions data sources and repository implementations
- `domain/` — Repository contracts
- `streaming/` — `ZegoEngineManager` (`im.zego:express-video:3.25.0`) + configurable `ZegoConfig`
- `services/` — `ScreenBroadcastService` (`ForegroundService` with `mediaProjection|microphone`)
- `navigation/` — Navigation Compose host with 3 bottom tabs (`LIVE`, `CHAT`, `ME`)
- `presentation/` — Minimalist monochrome `#080808` glassmorphism Compose screens

## Integration Setup Steps

### 1. Firebase Configuration (`neat-plateau-mkpm1`)
Firestore security rules (`firestore.rules`) are deployed to Firebase project `neat-plateau-mkpm1` (database ID `ai-studio-553d8b7e-9119-42e5-bafd-da1f5183612e`).

1. In Firebase Console (`neat-plateau-mkpm1`), enable **Email/Password** under **Authentication → Sign-in method**.
2. Register an Android app with package name **`com.kodax.app`** and download **`google-services.json`** into `app/google-services.json` (see `app/google-services.json.example`).
3. Deploy Cloud Functions (`functions/`) and set ZEGOCLOUD secrets on the server (never inside the Android APK):
   ```bash
   firebase functions:secrets:set ZEGO_APP_ID
   firebase functions:secrets:set ZEGO_SERVER_SECRET
   firebase deploy --only functions,firestore:indexes,storage
   ```

### 2. ZEGOCLOUD AppID Configuration
1. Copy `local.properties.example` to `local.properties` in the project root.
2. Set `ZEGO_APP_ID=<your_numeric_zego_app_id>` (do **not** place `ZEGO_SERVER_SECRET` or `AppSign` in `local.properties`).

### 3. Authorizing a Streamer Account
Per `firestore.rules`, only users with `isAuthorizedStreamer: true` in `/users/{uid}` can create live streams or receive broadcaster Token04 tokens from `generateZegoToken`. Set `isAuthorizedStreamer = true` on approved creator documents in Firestore Console or via Admin SDK.

### 4. Building & Testing the APK
1. Open the root directory in Android Studio Ladybug+ (JDK 17, Android SDK 35, Gradle 8.9).
2. Connect a physical Android 10+ (API 29+) device via USB debugging (MediaProjection screen capture & AudioPlaybackCapture require a physical device for full game audio verification).
3. Build release/debug APK via `./gradlew assembleDebug` or `./gradlew assembleRelease`.
