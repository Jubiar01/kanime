# Kanime R8 / ProGuard rules

# Keep Kotlin metadata and coroutines internals
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class kotlin.Metadata { *; }

# Keep data models & plugin bridge/catalog types used across ContentProvider / JSON
-keep class com.kanime.app.data.model.** { *; }
-keep class com.kanime.app.data.plugin.** { *; }
-keep class com.kanime.app.data.api.WatchHistoryEntry { *; }
-keep class com.kanime.app.data.api.SkipSegment { *; }
-keep class com.kanime.app.data.api.EpisodeSkipTimes { *; }
-keep class com.kanime.app.ui.player.** { *; }

# Keep Parcelables and Enums
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Installed extensions link against these host APIs by their original binary names.
-keep class eu.kanade.tachiyomi.** { *; }
-keep class uy.kohesive.injekt.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlin.** { *; }
-keep class rx.** { *; }
-keep class androidx.preference.** { *; }
-keep class app.cash.quickjs.** { *; }

# Jsoup
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# Media3 / ExoPlayer & GLSL effects
# Media3 ships its own consumer rules (covering reflectively-loaded extensions);
# a blanket -keep blocked R8 from optimizing/shrinking the whole player stack.
-dontwarn androidx.media3.**

# Coil 3
# Coil ships consumer rules; the blanket -keep only inflated dex size.
-dontwarn coil3.**

# WebRTC (io.getstream:stream-webrtc-android, repackaged org.webrtc)
# JNI callbacks resolve classes/methods reflectively from native code, so keep the surface.
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
