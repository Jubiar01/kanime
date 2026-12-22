# Keep exported ContentProvider & info Activity used by Kanime
-keep public class com.kanime.plugin.kmangafire.KMangaFireContentProvider {
    public <init>();
    public *;
}
-keep public class com.kanime.plugin.kmangafire.PluginInfoActivity {
    public <init>();
}

# Strip verbose/debug/info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
