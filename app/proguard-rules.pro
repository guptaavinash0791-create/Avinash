# ProGuard rules for Mikasa AI
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Preserve Android services declared in AndroidManifest.xml
-keep class com.example.android.accessibility.MikasaAccessibilityService { *; }
-keep class com.example.android.notifications.MikasaNotificationListenerService { *; }
-keep class com.example.android.voice.MikasaWakeWordForegroundService { *; }

# Preserve data models, enums, and CameraX provider internals
-keep class com.example.types.** { *; }
-keep class com.example.utils.MikasaError* { *; }
-keep class org.json.** { *; }
-keepclassmembers class * extends androidx.camera.core.impl.CameraConfigProvider { *; }
-dontwarn androidx.camera.**
