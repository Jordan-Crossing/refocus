# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.kts.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Keep the service and receiver classes
-keep class com.example.refocus.UnlockMonitorService { *; }
-keep class com.example.refocus.BootReceiver { *; }

# Keep data classes
-keep class com.example.refocus.AppInfo { *; }

# Keep PrefsManager singleton
-keep class com.example.refocus.PrefsManager { *; }

# If you use reflection on data classes, keep their members
-keepclassmembers class com.example.refocus.** {
    <fields>;
}
