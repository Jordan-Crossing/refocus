package com.example.refocus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat

/**
 * Foreground service that monitors device unlock events and launches the selected app.
 */
class UnlockMonitorService : Service() {

    private var unlockReceiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        private const val TAG = "UnlockMonitor"
        private const val NOTIFICATION_ID = 1
        private const val ERROR_NOTIFICATION_ID = 2
        private const val CHANNEL_ID = "unlock_monitor_channel"

        fun start(context: Context) {
            val intent = Intent(context, UnlockMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, UnlockMonitorService::class.java)
            context.stopService(intent)
        }

        fun isRunning(context: Context): Boolean {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            @Suppress("DEPRECATION")
            for (service in manager.getRunningServices(Int.MAX_VALUE)) {
                if (UnlockMonitorService::class.java.name == service.service.className) {
                    return true
                }
            }
            return false
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "Service created")
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())
        registerUnlockReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service onStartCommand called")
        // Ensure receiver is registered (in case of restart)
        if (unlockReceiver == null) {
            registerUnlockReceiver()
        }
        // START_STICKY ensures service restarts if killed by system
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        // This is not a bound service
        return null
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.d(TAG, "Task removed - service will restart due to START_STICKY")
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        unregisterUnlockReceiver()
        handler.removeCallbacksAndMessages(null)
        Log.d(TAG, "Service destroyed")
        super.onDestroy()
    }

    private fun registerUnlockReceiver() {
        unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                when (intent.action) {
                    Intent.ACTION_USER_PRESENT -> {
                        Log.d(TAG, "Device unlocked - ACTION_USER_PRESENT received")
                        handleUnlock(isPrelaunch = false)
                    }
                    Intent.ACTION_SCREEN_OFF -> {
                        if (PrefsManager.isPrelaunchEnabled(context)) {
                            Log.d(TAG, "Screen off - pre-launching app")
                            handleUnlock(isPrelaunch = true)
                        }
                    }
                }
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        // Must use RECEIVER_EXPORTED to receive system broadcasts
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(unlockReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(unlockReceiver, filter)
        }
        Log.d(TAG, "Unlock receiver registered (with SCREEN_OFF support)")
    }

    private fun unregisterUnlockReceiver() {
        unlockReceiver?.let {
            try {
                unregisterReceiver(it)
                Log.d(TAG, "Unlock receiver unregistered")
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Receiver already unregistered", e)
            }
        }
        unlockReceiver = null
    }

    private fun handleUnlock(isPrelaunch: Boolean = false) {
        Log.d(TAG, "handleUnlock called (isPrelaunch=$isPrelaunch)")
        
        // Check if we have overlay permission (critical for background launch)
        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "Missing SYSTEM_ALERT_WINDOW permission - cannot launch from background")
            if (!isPrelaunch) {
                showErrorNotification("Missing 'Display over apps' permission")
            }
            return
        }
        
        // Check if feature is enabled
        if (!PrefsManager.isFeatureEnabled(this)) {
            Log.d(TAG, "Feature disabled, not launching")
            return
        }

        val packageName = PrefsManager.getSelectedApp(this)
        if (packageName.isNullOrEmpty()) {
            Log.d(TAG, "No app selected")
            return
        }

        if (isPrelaunch) {
            // Pre-launch: immediate, no delay - just warm up the app
            Log.d(TAG, "Pre-launching $packageName immediately (screen off)")
            launchApp(packageName)
        } else {
            // Normal unlock: use configured delay
            val delayMs = PrefsManager.getLaunchDelay(this).toLong()
            Log.d(TAG, "Will launch $packageName after ${delayMs}ms delay")

            handler.postDelayed({
                launchApp(packageName)
            }, delayMs)
        }
    }

    private fun launchApp(packageName: String) {
        Log.d(TAG, "Attempting to launch $packageName")
        
        try {
            // Double-check overlay permission
            if (!Settings.canDrawOverlays(this)) {
                Log.e(TAG, "Missing SYSTEM_ALERT_WINDOW permission at launch time")
                showErrorNotification("Missing permission to launch apps")
                return
            }
            
            // Check if package still exists
            val intent = packageManager.getLaunchIntentForPackage(packageName)

            if (intent == null) {
                Log.e(TAG, "Cannot launch $packageName - intent is null")
                showErrorNotification("Selected app not found")
                return
            }

            // Add flags to ensure proper launch from background
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)

            startActivity(intent)
            Log.d(TAG, "Launched $packageName")

        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch app", e)
            showErrorNotification("Failed to launch app: ${e.message}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Unlock Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when unlock monitoring is active"
                setShowBadge(false)
            }

            val notificationManager = getSystemService(NotificationManager::class.java)
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(): Notification {
        // Intent to open settings when notification is tapped
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val selectedApp = PrefsManager.getSelectedApp(this)
        val contentText = if (selectedApp != null) {
            try {
                val appInfo = packageManager.getApplicationInfo(selectedApp, 0)
                val appName = packageManager.getApplicationLabel(appInfo).toString()
                "Will launch $appName on unlock"
            } catch (e: Exception) {
                "Tap to change settings"
            }
        } else {
            "Tap to select an app"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Refocus Active")
            .setContentText(contentText)
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun showErrorNotification(message: String) {
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Launch Error")
            .setContentText(message)
            .setSmallIcon(R.drawable.ic_notification)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(ERROR_NOTIFICATION_ID, notification)
    }
}
