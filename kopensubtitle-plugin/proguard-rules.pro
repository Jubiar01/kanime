# Keep readable class & method names (R8 shrinks unused code cleanly)
# Avoids Google Play Protect false positives on headless plugin APKs
-dontobfuscate

# Keep exported ContentProvider & info Activity used by Kanime
-keep public class com.kanime.plugin.kopensubtitle.KOpenSubtitleContentProvider {
    public <init>();
    public *;
}
-keep public class com.kanime.plugin.kopensubtitle.PluginInfoActivity {
    public <init>();
}

# Strip verbose/debug/info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
