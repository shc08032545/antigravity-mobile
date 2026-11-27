# Keep Custom Tabs service callback classes
-keep class androidx.browser.customtabs.** { *; }

# Remove verbose debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
