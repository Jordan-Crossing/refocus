package com.example.refocus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Receiver to start the UnlockMonitorService on device boot.
 */
class BootReceiver : BroadcastReceiver() {
    
    companion object {
        private const val TAG = "BootReceiver"
    }
    
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            
            Log.d(TAG, "Boot completed: ${intent.action}")
            
            // Only start service if feature is enabled
            if (PrefsManager.isFeatureEnabled(context)) {
                Log.d(TAG, "Starting UnlockMonitorService")
                UnlockMonitorService.start(context)
            } else {
                Log.d(TAG, "Feature disabled, not starting service")
            }
        }
    }
}
