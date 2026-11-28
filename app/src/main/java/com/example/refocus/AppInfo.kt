package com.example.refocus

import android.graphics.drawable.Drawable

/**
 * Data class representing an installed app that can be launched.
 */
data class AppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable
)
