package com.example.refocus

import android.content.Context
import android.content.Intent

/**
 * Manages SharedPreferences for app settings.
 */
object PrefsManager {
    private const val PREFS_NAME = "refocus_prefs"
    private const val KEY_SELECTED_PACKAGE = "selected_package"
    private const val KEY_FEATURE_ENABLED = "feature_enabled"
    private const val KEY_LAUNCH_DELAY_MS = "launch_delay_ms"

    fun saveSelectedApp(context: Context, packageName: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_PACKAGE, packageName)
            .apply()
    }

    fun getSelectedApp(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SELECTED_PACKAGE, null)
    }

    fun setFeatureEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FEATURE_ENABLED, enabled)
            .apply()
    }

    fun isFeatureEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FEATURE_ENABLED, false)
    }

    fun setLaunchDelay(context: Context, delayMs: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_LAUNCH_DELAY_MS, delayMs)
            .apply()
    }

    fun getLaunchDelay(context: Context): Int {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getInt(KEY_LAUNCH_DELAY_MS, 300) // 300ms default
    }
    
    private const val KEY_PRELAUNCH_ENABLED = "prelaunch_enabled"
    
    fun setPrelaunchEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PRELAUNCH_ENABLED, enabled)
            .apply()
    }
    
    fun isPrelaunchEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PRELAUNCH_ENABLED, false)
    }
}

/**
 * Utility function to get all installed launcher apps.
 */
fun getInstalledLauncherApps(context: Context): List<AppInfo> {
    val packageManager = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }

    val apps = packageManager.queryIntentActivities(intent, 0)
        .filter { it.activityInfo.packageName != context.packageName } // Exclude our own app
        .map { resolveInfo ->
            AppInfo(
                packageName = resolveInfo.activityInfo.packageName,
                appName = resolveInfo.loadLabel(packageManager).toString(),
                icon = resolveInfo.loadIcon(packageManager)
            )
        }
        .sortedBy { it.appName.lowercase() }

    return apps
}
