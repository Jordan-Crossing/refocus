package com.example.refocus

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.refocus.databinding.ActivityMainBinding

/**
 * Main activity for configuring the auto-launch feature.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var adapter: AppListAdapter

    // Track if we're waiting to enable after permission grant
    private var pendingEnable = false
    private var pendingOverlayPermission = false

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            // Notification permission granted - continue checking other permissions
            if (pendingEnable) {
                checkOverlayPermissionAndEnable()
            }
        } else {
            pendingEnable = false
            Toast.makeText(
                this,
                R.string.notification_permission_required,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        
        setupUI()
        
        // Check overlay permission on first run
        checkOverlayPermissionOnStart()
    }

    override fun onResume() {
        super.onResume()
        // Update switch state based on actual preference state
        binding.enableSwitch.setOnCheckedChangeListener(null)
        binding.enableSwitch.isChecked = PrefsManager.isFeatureEnabled(this)
        binding.enableSwitch.setOnCheckedChangeListener { _, isChecked ->
            handleFeatureToggle(isChecked)
        }
        updateStatusText()
        
        // Check if we were waiting for overlay permission
        if (pendingOverlayPermission) {
            pendingOverlayPermission = false
            if (Settings.canDrawOverlays(this)) {
                Toast.makeText(this, R.string.overlay_permission_granted, Toast.LENGTH_SHORT).show()
                if (pendingEnable) {
                    pendingEnable = false
                    enableFeature()
                }
            } else {
                Toast.makeText(this, R.string.overlay_permission_denied, Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun checkOverlayPermissionOnStart() {
        if (!Settings.canDrawOverlays(this)) {
            showOverlayPermissionDialog(isInitial = true)
        }
    }

    private fun setupUI() {
        // Setup RecyclerView with app list
        val apps = getInstalledLauncherApps(this)
        adapter = AppListAdapter(
            apps = apps,
            selectedPackage = PrefsManager.getSelectedApp(this),
            onAppSelected = { packageName ->
                PrefsManager.saveSelectedApp(this, packageName)
                updateStatusText()
            }
        )
        binding.appListRecyclerView.adapter = adapter
        binding.appListRecyclerView.layoutManager = LinearLayoutManager(this)

        // Setup enable/disable switch
        binding.enableSwitch.isChecked = PrefsManager.isFeatureEnabled(this)
        binding.enableSwitch.setOnCheckedChangeListener { _, isChecked ->
            handleFeatureToggle(isChecked)
        }

        // Setup delay slider
        val currentDelay = PrefsManager.getLaunchDelay(this)
        binding.delaySlider.value = currentDelay.toFloat()
        updateDelayText(currentDelay)
        
        binding.delaySlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                val delayMs = value.toInt()
                PrefsManager.setLaunchDelay(this, delayMs)
                updateDelayText(delayMs)
            }
        }

        // Test button
        binding.testButton.setOnClickListener {
            testLaunch()
        }

        // Pre-launch toggle
        binding.prelaunchSwitch.isChecked = PrefsManager.isPrelaunchEnabled(this)
        binding.prelaunchSwitch.setOnCheckedChangeListener { _, isChecked ->
            PrefsManager.setPrelaunchEnabled(this, isChecked)
        }

        updateStatusText()
    }

    private fun handleFeatureToggle(enabled: Boolean) {
        if (enabled) {
            // Check if app is selected
            if (PrefsManager.getSelectedApp(this).isNullOrEmpty()) {
                Toast.makeText(this, R.string.please_select_app, Toast.LENGTH_SHORT).show()
                binding.enableSwitch.isChecked = false
                return
            }
            
            // Check notification permission before enabling (Android 13+)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    pendingEnable = true
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    // Reset switch state - wait for permission result
                    binding.enableSwitch.setOnCheckedChangeListener(null)
                    binding.enableSwitch.isChecked = false
                    binding.enableSwitch.setOnCheckedChangeListener { _, isChecked ->
                        handleFeatureToggle(isChecked)
                    }
                    return
                }
            }
            
            // Check overlay permission (critical for background app launch)
            checkOverlayPermissionAndEnable()
        } else {
            disableFeature()
        }
    }
    
    private fun checkOverlayPermissionAndEnable() {
        if (!Settings.canDrawOverlays(this)) {
            pendingEnable = true
            showOverlayPermissionDialog(isInitial = false)
            // Reset switch state
            binding.enableSwitch.setOnCheckedChangeListener(null)
            binding.enableSwitch.isChecked = false
            binding.enableSwitch.setOnCheckedChangeListener { _, isChecked ->
                handleFeatureToggle(isChecked)
            }
            return
        }
        
        enableFeature()
    }
    
    private fun showOverlayPermissionDialog(isInitial: Boolean) {
        AlertDialog.Builder(this)
            .setTitle(R.string.overlay_permission_title)
            .setMessage(R.string.overlay_permission_message)
            .setPositiveButton(R.string.overlay_permission_grant) { _, _ ->
                requestOverlayPermission()
            }
            .setNegativeButton(R.string.overlay_permission_later) { _, _ ->
                if (!isInitial) {
                    pendingEnable = false
                }
            }
            .setCancelable(false)
            .show()
    }
    
    private fun requestOverlayPermission() {
        pendingOverlayPermission = true
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    private fun enableFeature() {
        PrefsManager.setFeatureEnabled(this, true)
        UnlockMonitorService.start(this)
        
        // Update switch state
        binding.enableSwitch.setOnCheckedChangeListener(null)
        binding.enableSwitch.isChecked = true
        binding.enableSwitch.setOnCheckedChangeListener { _, isChecked ->
            handleFeatureToggle(isChecked)
        }
        
        Toast.makeText(this, R.string.auto_launch_enabled, Toast.LENGTH_SHORT).show()
        updateStatusText()
        
        // Check battery optimization after a short delay
        binding.root.postDelayed({
            checkBatteryOptimization()
        }, 500)
    }

    private fun disableFeature() {
        PrefsManager.setFeatureEnabled(this, false)
        UnlockMonitorService.stop(this)
        Toast.makeText(this, R.string.auto_launch_disabled, Toast.LENGTH_SHORT).show()
        updateStatusText()
    }

    private fun checkBatteryOptimization() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                showBatteryOptimizationDialog()
            }
        }
    }

    private fun showBatteryOptimizationDialog() {
        AlertDialog.Builder(this)
            .setTitle(R.string.battery_optimization_title)
            .setMessage(R.string.battery_optimization_message)
            .setPositiveButton(R.string.battery_optimization_disable) { _, _ ->
                requestBatteryOptimizationExemption()
            }
            .setNegativeButton(R.string.battery_optimization_later, null)
            .show()
    }

    private fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (e: Exception) {
                // Fallback to battery optimization settings
                try {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    startActivity(intent)
                } catch (e2: Exception) {
                    Toast.makeText(this, R.string.battery_optimization_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun testLaunch() {
        val packageName = PrefsManager.getSelectedApp(this)
        if (packageName.isNullOrEmpty()) {
            Toast.makeText(this, R.string.please_select_app, Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, R.string.cannot_launch_app, Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.error_launching, e.message),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun updateStatusText() {
        val isEnabled = PrefsManager.isFeatureEnabled(this)
        val selectedApp = PrefsManager.getSelectedApp(this)
        
        binding.statusText.text = when {
            !isEnabled -> getString(R.string.status_disabled)
            selectedApp.isNullOrEmpty() -> getString(R.string.status_no_app)
            else -> getString(R.string.status_enabled)
        }
    }

    private fun updateDelayText(delayMs: Int) {
        binding.delayValueText.text = getString(R.string.delay_value_format, delayMs)
    }
}
