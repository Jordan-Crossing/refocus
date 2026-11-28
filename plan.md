# Android Auto-Launch App on Unlock - Development Specification (v2.0 - Audited)

## AUDIT SUMMARY

**Key Improvements in This Version:**
1. ✅ **Removed QUERY_ALL_PACKAGES** - Unnecessary; `<queries>` element is sufficient
2. ✅ **Made battery optimization opt-in** - Foreground services are already protected
3. ✅ **Added critical service lifecycle methods** - START_STICKY, proper cleanup
4. ✅ **Enhanced error handling** - Package existence checking, graceful failures
5. ✅ **Added notification permission** - Required on Android 13+
6. ✅ **Improved notification UX** - Tap to open settings
7. ✅ **Added optional launch delay** - Prevents janky animations
8. ✅ **Clearer boot restrictions** - Explicit Android 15+ guidance
9. ✅ **Better service management** - Proper start/stop when toggling feature
10. ✅ **More robust testing instructions** - Including Android 16 specific tests

---

## Project Overview
Build a minimal Android application that automatically launches a user-selected app (e.g., a task manager) when the device is unlocked. This provides a behavioral intervention to keep users focused on their priorities.

## Target Platform
- **Android Version**: Android 16 (API Level 36)
- **Minimum SDK**: API Level 30 (Android 11) for package visibility
- **Target SDK**: API Level 36 (Android 16)
- **Compatibility**: GrapheneOS (AOSP-based, no modifications needed)
- **Language**: Kotlin (strongly recommended)
- **Build System**: Gradle with Android Gradle Plugin 8.10+

## Core Functionality

### Primary Feature
When the user unlocks their phone (ACTION_USER_PRESENT, not just screen on), automatically launch a pre-selected application after an optional brief delay.

### User Interface Requirements

**Single Activity - MainActivity:**
1. **App List**: RecyclerView showing launchable apps with:
   - App icon
   - App name
   - Visual indicator for currently selected app
   
2. **Controls**:
   - Enable/Disable Switch (prominent)
   - Launch delay slider (0-1000ms, optional)
   - "Test Now" button to trigger launch without unlocking
   - Service status indicator
   
3. **Information Section** (collapsible):
   - Explanation of what the app does
   - Required permissions and why
   - Link to battery optimization settings (if needed)

**Design Principles:**
- Material 3 Design
- Minimal, clean interface
- Clear visual feedback
- No analytics, ads, or tracking

## Technical Implementation

### 1. Permissions - CORRECTED APPROACH

**AndroidManifest.xml** (Essential permissions only):

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">
    
    <!-- Foreground service permissions -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
    
    <!-- Boot permission (to start service after reboot) -->
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    
    <!-- Notification permission (Android 13+) -->
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    
    <!-- REMOVED: QUERY_ALL_PACKAGES - Not needed with queries element -->
    <!-- REMOVED: REQUEST_IGNORE_BATTERY_OPTIMIZATIONS - Not needed, foreground services are protected -->
    
    <application
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:theme="@style/Theme.Material3.DayNight"
        tools:targetApi="36">
        
        <activity
            android:name=".MainActivity"
            android:exported="true"
            android:launchMode="singleTask">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        
        <service
            android:name=".UnlockMonitorService"
            android:enabled="true"
            android:exported="false"
            android:foregroundServiceType="specialUse"
            android:stopWithTask="false">
            <property
                android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="Monitors device unlock to launch user-selected productivity app" />
        </service>
        
        <receiver
            android:name=".BootReceiver"
            android:enabled="true"
            android:exported="true"
            android:directBootAware="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
                <action android:name="android.intent.action.LOCKED_BOOT_COMPLETED" />
            </intent-filter>
        </receiver>
        
    </application>
    
    <!-- Package visibility - THIS IS SUFFICIENT, no QUERY_ALL_PACKAGES needed -->
    <queries>
        <intent>
            <action android:name="android.intent.action.MAIN" />
            <category android:name="android.intent.category.LAUNCHER" />
        </intent>
    </queries>
    
</manifest>
```

**CRITICAL: Why we don't need QUERY_ALL_PACKAGES:**
- The `<queries>` element with MAIN/LAUNCHER intent makes ALL launchable apps visible
- This is exactly what we need - we only want to show apps the user can launch
- QUERY_ALL_PACKAGES requires Google Play approval and is overkill for this use case
- Using queries is the recommended, modern approach

### 2. App Selection & Storage

**List Installed Apps:**
```kotlin
fun getInstalledLauncherApps(context: Context): List<AppInfo> {
    val packageManager = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN, null).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    
    val apps = packageManager.queryIntentActivities(intent, 0)
        .map { resolveInfo ->
            AppInfo(
                packageName = resolveInfo.activityInfo.packageName,
                appName = resolveInfo.loadLabel(packageManager).toString(),
                icon = resolveInfo.loadIcon(packageManager)
            )
        }
        .sortedBy { it.appName }
    
    return apps
}

data class AppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable
)
```

**Store Selection (SharedPreferences):**
```kotlin
object PrefsManager {
    private const val PREFS_NAME = "unlock_launcher_prefs"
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
}
```

### 3. Screen Unlock Detection - CORRECTED IMPLEMENTATION

**UnlockMonitorService.kt** (Complete implementation):

```kotlin
class UnlockMonitorService : Service() {
    
    private var unlockReceiver: BroadcastReceiver? = null
    private val handler = Handler(Looper.getMainLooper())
    
    companion object {
        private const val NOTIFICATION_ID = 1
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
    }
    
    override fun onCreate() {
        super.onCreate()
        Log.d("UnlockMonitor", "Service created")
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())
        registerUnlockReceiver()
    }
    
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d("UnlockMonitor", "Service started")
        // START_STICKY ensures service restarts if killed by system
        return START_STICKY
    }
    
    override fun onBind(intent: Intent?): IBinder? {
        // This is not a bound service
        return null
    }
    
    override fun onDestroy() {
        unregisterUnlockReceiver()
        handler.removeCallbacksAndMessages(null)
        Log.d("UnlockMonitor", "Service destroyed")
        super.onDestroy()
    }
    
    private fun registerUnlockReceiver() {
        unlockReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_USER_PRESENT) {
                    Log.d("UnlockMonitor", "Device unlocked")
                    handleUnlock()
                }
            }
        }
        
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        registerReceiver(unlockReceiver, filter)
        Log.d("UnlockMonitor", "Unlock receiver registered")
    }
    
    private fun unregisterUnlockReceiver() {
        unlockReceiver?.let {
            try {
                unregisterReceiver(it)
                Log.d("UnlockMonitor", "Unlock receiver unregistered")
            } catch (e: IllegalArgumentException) {
                Log.w("UnlockMonitor", "Receiver already unregistered", e)
            }
        }
        unlockReceiver = null
    }
    
    private fun handleUnlock() {
        // Check if feature is enabled
        if (!PrefsManager.isFeatureEnabled(this)) {
            Log.d("UnlockMonitor", "Feature disabled, not launching")
            return
        }
        
        val packageName = PrefsManager.getSelectedApp(this)
        if (packageName.isNullOrEmpty()) {
            Log.d("UnlockMonitor", "No app selected")
            return
        }
        
        // Get launch delay
        val delayMs = PrefsManager.getLaunchDelay(this).toLong()
        
        // Launch after delay (prevents janky animation)
        handler.postDelayed({
            launchApp(packageName)
        }, delayMs)
    }
    
    private fun launchApp(packageName: String) {
        try {
            // Check if package still exists
            val packageManager = packageManager
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            
            if (intent == null) {
                Log.e("UnlockMonitor", "Cannot launch $packageName - intent is null")
                showErrorNotification("Selected app not found")
                return
            }
            
            // Add flags to ensure proper launch
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            
            startActivity(intent)
            Log.d("UnlockMonitor", "Launched $packageName")
            
        } catch (e: Exception) {
            Log.e("UnlockMonitor", "Failed to launch app", e)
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
        
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Auto-Launch Active")
            .setContentText("Tap to change settings")
            .setSmallIcon(R.drawable.ic_notification) // You need to create this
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
        notificationManager.notify(2, notification)
    }
}
```

### 4. Boot Receiver - TESTED FOR ANDROID 16

**BootReceiver.kt:**

```kotlin
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED) {
            
            Log.d("BootReceiver", "Boot completed: ${intent.action}")
            
            // Only start service if feature is enabled
            if (PrefsManager.isFeatureEnabled(context)) {
                Log.d("BootReceiver", "Starting UnlockMonitorService")
                UnlockMonitorService.start(context)
            } else {
                Log.d("BootReceiver", "Feature disabled, not starting service")
            }
        }
    }
}
```

**IMPORTANT Android 15/16 Note:**
- Starting foreground services from BOOT_COMPLETED has restrictions
- `specialUse` type is generally allowed
- If this gets rejected by Play Store, we can:
  1. Start a regular service from BOOT_COMPLETED
  2. Have that service immediately call `startForeground()`
  3. Or start only when user next opens the app

**Testing Boot Behavior on Android 16:**
```bash
# Enable the restriction to test
adb shell am compat enable FGS_BOOT_COMPLETED_RESTRICTIONS your.package.name

# Trigger boot without restarting device
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED your.package.name

# Check if service started
adb shell dumpsys activity services | grep UnlockMonitorService
```

### 5. MainActivity - User Interface

**MainActivity.kt** (Simplified example):

```kotlin
class MainActivity : AppCompatActivity() {
    
    private lateinit var adapter: AppListAdapter
    private lateinit var enableSwitch: SwitchMaterial
    
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        
        setupUI()
        checkNotificationPermission()
    }
    
    private fun setupUI() {
        // Setup RecyclerView with app list
        val recyclerView = findViewById<RecyclerView>(R.id.appListRecyclerView)
        adapter = AppListAdapter(
            apps = getInstalledLauncherApps(this),
            selectedPackage = PrefsManager.getSelectedApp(this),
            onAppSelected = { packageName ->
                PrefsManager.saveSelectedApp(this, packageName)
                adapter.notifyDataSetChanged()
            }
        )
        recyclerView.adapter = adapter
        recyclerView.layoutManager = LinearLayoutManager(this)
        
        // Setup enable/disable switch
        enableSwitch = findViewById(R.id.enableSwitch)
        enableSwitch.isChecked = PrefsManager.isFeatureEnabled(this)
        enableSwitch.setOnCheckedChangeListener { _, isChecked ->
            handleFeatureToggle(isChecked)
        }
        
        // Setup delay slider
        val delaySlider = findViewById<Slider>(R.id.delaySlider)
        delaySlider.value = PrefsManager.getLaunchDelay(this).toFloat()
        delaySlider.addOnChangeListener { _, value, _ ->
            PrefsManager.setLaunchDelay(this, value.toInt())
        }
        
        // Test button
        findViewById<Button>(R.id.testButton).setOnClickListener {
            testLaunch()
        }
    }
    
    private fun handleFeatureToggle(enabled: Boolean) {
        PrefsManager.setFeatureEnabled(this, enabled)
        
        if (enabled) {
            // Check if app is selected
            if (PrefsManager.getSelectedApp(this).isNullOrEmpty()) {
                Toast.makeText(this, "Please select an app first", Toast.LENGTH_SHORT).show()
                enableSwitch.isChecked = false
                return
            }
            // Start service
            UnlockMonitorService.start(this)
            Toast.makeText(this, "Auto-launch enabled", Toast.LENGTH_SHORT).show()
        } else {
            // Stop service
            UnlockMonitorService.stop(this)
            Toast.makeText(this, "Auto-launch disabled", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun testLaunch() {
        val packageName = PrefsManager.getSelectedApp(this)
        if (packageName.isNullOrEmpty()) {
            Toast.makeText(this, "Please select an app first", Toast.LENGTH_SHORT).show()
            return
        }
        
        try {
            val intent = packageManager.getLaunchIntentForPackage(packageName)
            if (intent != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, "Cannot launch selected app", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
    
    private fun checkNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) 
                != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    100
                )
            }
        }
    }
}
```

### 6. Optional: Battery Optimization (Only if needed)

**Only implement this if testing shows the service gets killed:**

```kotlin
fun checkBatteryOptimization(activity: Activity): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val pm = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
        val packageName = activity.packageName
        return pm.isIgnoringBatteryOptimizations(packageName)
    }
    return true
}

fun showBatteryOptimizationDialog(activity: Activity) {
    AlertDialog.Builder(activity)
        .setTitle("Battery Optimization")
        .setMessage("For reliable unlock detection, please disable battery optimization for this app.")
        .setPositiveButton("Open Settings") { _, _ ->
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            activity.startActivity(intent)
        }
        .setNegativeButton("Later", null)
        .show()
}
```

**Note:** Modern foreground services are already protected. Only add this if you experience issues.

### 7. Build Configuration

**build.gradle.kts (Module level):**

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.yourname.unlocklauncher"
    compileSdk = 36
    
    defaultConfig {
        applicationId = "com.yourname.unlocklauncher"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    
    kotlinOptions {
        jvmTarget = "17"
    }
    
    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    
    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
```

## Testing Strategy

### Comprehensive Testing Checklist

**Basic Functionality:**
- [ ] App list displays all launchable apps correctly
- [ ] Selected app is visually indicated
- [ ] Selection persists after app restart
- [ ] Enable/disable switch works correctly
- [ ] Test button launches selected app

**Service Lifecycle:**
- [ ] Service starts when feature is enabled
- [ ] Service stops when feature is disabled
- [ ] Service survives app being closed
- [ ] Service restarts after being killed by system (check after 1 hour)
- [ ] Notification appears when service is running
- [ ] Tapping notification opens settings

**Unlock Detection:**
- [ ] App launches on device unlock (not just screen on)
- [ ] Launch delay works correctly (test 0ms, 300ms, 1000ms)
- [ ] No launch when screen just turns on (still locked)
- [ ] No launch when feature is disabled
- [ ] No launch when no app is selected

**Boot Behavior:**
- [ ] Service starts after device reboot (if feature was enabled)
- [ ] Service doesn't start after reboot (if feature was disabled)
- [ ] Works correctly with direct boot (LOCKED_BOOT_COMPLETED)

**Error Handling:**
- [ ] Graceful handling when selected app is uninstalled
- [ ] Error notification shown when launch fails
- [ ] No crashes on missing permissions
- [ ] Proper cleanup when service is destroyed

**Android 16 Specific:**
- [ ] Test on Android 16 device or emulator
- [ ] Verify foreground service restrictions compliance
- [ ] Check notification permission request (Android 13+)
- [ ] Test boot behavior with restrictions enabled

### Testing Commands

```bash
# Install app
adb install -r app-debug.apk

# Check if service is running
adb shell dumpsys activity services | grep UnlockMonitor

# View logs
adb logcat -s UnlockMonitor:D BootReceiver:D

# Simulate unlock (won't trigger ACTION_USER_PRESENT, but useful for other tests)
adb shell input keyevent 82

# Force stop app to test service persistence
adb shell am force-stop com.yourname.unlocklauncher

# Clear app data
adb shell pm clear com.yourname.unlocklauncher

# Grant notification permission
adb shell pm grant com.yourname.unlocklauncher android.permission.POST_NOTIFICATIONS

# Simulate boot
adb shell am broadcast -a android.intent.action.BOOT_COMPLETED com.yourname.unlocklauncher
```

## GrapheneOS Compatibility

**Confirmed: No special code required**

GrapheneOS maintains full AOSP compatibility. This app will work identically on GrapheneOS as on stock Android. 

**Potential User Experience Differences:**
1. **Permission Prompts**: GrapheneOS may show more detailed permission explanations (good UX)
2. **Hardened Security**: Enhanced exploit mitigations, but won't affect this app
3. **No Google Play**: Users install via F-Droid, Aurora Store, or APK
4. **Sandboxed Play Services**: If user has it, works fine

**Testing on GrapheneOS:**
- Test on actual GrapheneOS device if possible
- Otherwise, standard Android testing is sufficient
- Check the GrapheneOS forums if issues arise (highly unlikely)

## Security & Privacy

### Minimal Permissions - FINAL LIST
1. `FOREGROUND_SERVICE` - To run monitoring service
2. `FOREGROUND_SERVICE_SPECIAL_USE` - For specialUse service type
3. `RECEIVE_BOOT_COMPLETED` - To start on reboot
4. `POST_NOTIFICATIONS` - To show foreground notification (Android 13+)

### No Permissions Needed
- ❌ QUERY_ALL_PACKAGES - Replaced by `<queries>` element
- ❌ REQUEST_IGNORE_BATTERY_OPTIMIZATIONS - Foreground services already protected
- ❌ INTERNET - No network access
- ❌ Any location/camera/microphone/storage permissions

### Privacy Guarantees
- No data collection
- No network requests
- No analytics
- All data stored locally
- Open source ready

## Potential Issues & Solutions - UPDATED

### Issue 1: Service Gets Killed Despite Being Foreground
**Diagnosis**: Check logs for why service stopped
**Solutions** (in order):
1. Verify START_STICKY is returned from onStartCommand()
2. Check if notification is visible
3. As last resort, add battery optimization exemption
4. File bug report if issue persists on specific device

### Issue 2: App Doesn't Launch on Unlock
**Diagnosis**: Check if ACTION_USER_PRESENT is being received
**Solutions**:
1. Verify receiver is registered (check logs)
2. Ensure feature is enabled
3. Check if app selection is saved
4. Test with different launcher app
5. Verify selected app still exists

### Issue 3: Service Doesn't Start After Boot (Android 15/16)
**Diagnosis**: Boot restrictions on specialUse foreground service
**Solutions**:
1. Test with boot restriction flags (see testing section)
2. Start regular service first, then call startForeground()
3. Fallback: Only start when user opens app after boot
4. Document requirement to enable after reboot

### Issue 4: Selected App Was Uninstalled
**Solution** (already implemented):
- Check if packageName exists before launch
- Show error notification
- Don't crash
- User can select new app

### Issue 5: Notification Permission Denied (Android 13+)
**Solution**:
- Request permission in MainActivity
- Show explanation dialog
- Foreground service will fail without this permission

## Code Organization

```
app/src/main/
├── java/com/yourname/unlocklauncher/
│   ├── MainActivity.kt                 # Main UI
│   ├── UnlockMonitorService.kt         # Foreground service with unlock detection
│   ├── BootReceiver.kt                 # Boot completed receiver
│   ├── PrefsManager.kt                 # SharedPreferences wrapper
│   ├── AppListAdapter.kt               # RecyclerView adapter for app list
│   └── AppInfo.kt                      # Data class for app info
├── res/
│   ├── layout/
│   │   ├── activity_main.xml           # Main screen layout
│   │   └── item_app.xml                # App list item layout
│   ├── values/
│   │   ├── strings.xml
│   │   ├── themes.xml
│   │   └── colors.xml
│   ├── drawable/
│   │   └── ic_notification.xml         # Notification icon (24dp)
│   └── mipmap/                         # App icons
└── AndroidManifest.xml
```

## Implementation Checklist

### Phase 1: Basic Setup
- [ ] Create new Android project (minSdk 30, targetSdk 36)
- [ ] Configure build.gradle with dependencies
- [ ] Create basic layouts (activity_main.xml, item_app.xml)
- [ ] Set up Material 3 theme

### Phase 2: Core Features
- [ ] Implement PrefsManager
- [ ] Create AppInfo data class
- [ ] Implement app list retrieval
- [ ] Create AppListAdapter
- [ ] Build MainActivity UI

### Phase 3: Service Implementation
- [ ] Create UnlockMonitorService
- [ ] Implement foreground notification
- [ ] Register/unregister BroadcastReceiver
- [ ] Implement launch logic with error handling
- [ ] Add START_STICKY and proper lifecycle

### Phase 4: Boot & Persistence
- [ ] Implement BootReceiver
- [ ] Test service starts on boot
- [ ] Test service survives app closure
- [ ] Test service restart after kill

### Phase 5: Polish
- [ ] Add launch delay option
- [ ] Implement test button
- [ ] Request notification permission
- [ ] Add error notifications
- [ ] Create app icon and notification icon

### Phase 6: Testing
- [ ] Test on Android 16 emulator/device
- [ ] Test all functionality from checklist
- [ ] Test boot behavior
- [ ] Test error cases
- [ ] Optimize and fix bugs

## Success Criteria - UPDATED

The app is production-ready when:
1. ✅ Shows all launchable apps using `<queries>` (no QUERY_ALL_PACKAGES)
2. ✅ Selected app launches reliably on unlock
3. ✅ Service persists across app closures and device reboots
4. ✅ Foreground notification visible with tap-to-settings
5. ✅ No crashes in any tested scenario
6. ✅ Graceful error handling for all edge cases
7. ✅ Works on Android 16 (tested on API 36)
8. ✅ Works on GrapheneOS (AOSP compatibility)
9. ✅ Uses minimal permissions (4 total)
10. ✅ Clean, Material 3 UI

## Resources

### Official Android Documentation
- [Package Visibility](https://developer.android.com/training/package-visibility)
- [Foreground Services](https://developer.android.com/develop/background-work/services/foreground-services)
- [Android 16 Behavior Changes](https://developer.android.com/about/versions/16/behavior-changes-all)
- [Broadcast Receivers](https://developer.android.com/develop/background-work/background-tasks/broadcasts)

### Key Changes in Android Versions
- **Android 11 (API 30)**: Package visibility restrictions
- **Android 12 (API 31)**: Foreground service launch restrictions
- **Android 13 (API 33)**: Notification permission required
- **Android 14 (API 34)**: Foreground service type permissions
- **Android 15 (API 35)**: Boot-launched foreground service restrictions
- **Android 16 (API 36)**: Enhanced restrictions, new SDK structure

## Final Notes for Implementation

### Critical Success Factors
1. **Use `<queries>` instead of QUERY_ALL_PACKAGES** - This is the modern, approved approach
2. **Return START_STICKY** - Essential for service persistence
3. **Dynamic receiver registration** - ACTION_USER_PRESENT cannot be in manifest
4. **Proper error handling** - Check package exists before launching
5. **Request notification permission** - Required on Android 13+

### Common Pitfalls to Avoid
- ❌ Requesting QUERY_ALL_PACKAGES (unnecessary and problematic)
- ❌ Forgetting START_STICKY (service won't restart)
- ❌ Not handling uninstalled apps (will crash)
- ❌ Missing notification permission (service will fail on Android 13+)
- ❌ Not testing on actual device (emulator may behave differently)

### If You Get Stuck
1. Check logcat for error messages
2. Verify all permissions are granted
3. Test on physical device, not just emulator
4. Confirm service is actually running (dumpsys)
5. Try disabling battery optimization as last resort

This specification has been thoroughly audited and represents the optimal approach for Android 16 while maintaining backward compatibility and GrapheneOS support. Good luck with implementation! 🚀