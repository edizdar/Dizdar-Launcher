# ProGuard / R8 rules for Dizdar Launcher (Release Minification + Resource Shrinking)

# Preserve annotations and Kotlin metadata needed by Compose & Serialization
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt

# Kotlin Serialization (Navigation3 NavKey destinations & serializers)
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.tvlauncher.**$$serializer { *; }
-keepclassmembers class com.example.tvlauncher.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.tvlauncher.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.example.tvlauncher.Main { *; }
-keep class * implements androidx.navigation3.runtime.NavKey { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Jetpack Compose & Lifecycle ViewModel
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    public <init>(...);
}
-keep class androidx.compose.runtime.** { *; }

# Media3 ExoPlayer (HLS + DASH + UI)
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.exoplayer.hls.** { *; }
-keep class androidx.media3.exoplayer.dash.** { *; }
-keep class androidx.media3.ui.** { *; }
-dontwarn androidx.media3.**

# WebView JS bridge & clients
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class * extends android.webkit.WebViewClient { *; }
-keepclassmembers class * extends android.webkit.WebChromeClient { *; }

# BluetoothDevice hidden reflection APIs (getBatteryLevel / isConnected)
-keepclassmembers class android.bluetooth.BluetoothDevice {
    public int getBatteryLevel();
    public boolean isConnected();
}
-dontwarn android.bluetooth.BluetoothDevice

# Manifest components & Data models
-keep class com.example.tvlauncher.MainActivity { *; }
-keep class com.example.tvlauncher.browser.TvBrowserActivity { *; }
-keep class com.example.tvlauncher.files.TvFileManagerActivity { *; }
-keep class com.example.tvlauncher.services.LauncherAccessibilityService { *; }
-keep class com.example.tvlauncher.BootReceiver { *; }
-keep class com.example.tvlauncher.data.** { *; }
