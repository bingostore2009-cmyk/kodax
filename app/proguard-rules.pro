# ZEGOCLOUD Express SDK
-keep class im.zego.** { *; }
-dontwarn im.zego.**

# Firebase & Firestore models
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.kodax.app.data.model.** { *; }
-keepclassmembers class com.kodax.app.data.model.** { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
