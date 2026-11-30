# R8 rules for release builds (minify + shrink resources).
# Retrofit, OkHttp, kotlinx-serialization, Hilt and AndroidX ship their own consumer rules;
# only what they don't cover is listed here.

# Keep line numbers for readable crash reports, hide the source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Credential Manager finds its Google Play services provider by reflection.
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }

# No debug logging in release builds: drop Log.v/d/i/w calls (and the strings built for
# them). Log.e stays for real failures; nothing secret is logged at that level.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static boolean isLoggable(java.lang.String, int);
}
