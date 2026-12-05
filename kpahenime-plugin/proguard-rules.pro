# Keep readable class & method names (R8 still shrinks unused code)
# Avoids Google Play Protect false positives triggered by obfuscated headless APKs
-dontobfuscate

# Keep the exported ContentProvider & info Activity used by KAnime
-keep public class com.kanime.plugin.kpahenime.KPahenimeContentProvider {
    public <init>();
    public *;
}
-keep public class com.kanime.plugin.kpahenime.PluginInfoActivity {
    public <init>();
}

# Silence optional/compile-only platform annotations pulled by OkHttp/Okio
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.jspecify.**

# Strip verbose/debug/info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
