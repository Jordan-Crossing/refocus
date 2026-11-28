# Refocus

Refocus is a small Android app that opens an app you choose every time you unlock your phone.

The idea is a nudge. Instead of landing on your home screen and drifting into whatever is there, you land in your task manager, notes app, habit tracker, or whatever you picked. You can still leave it straight away. Refocus just makes the first thing you see the thing you meant to focus on.

The app works entirely offline. It has no network permission, so it cannot make network calls (see [Offline by design](#offline-by-design)).

---

## How it works

1. **Pick an app.** The main screen lists every app on the phone that has a launcher icon. Tap one to select it.
2. **Turn on "Auto-Launch on Unlock".** Refocus asks for the permissions it needs, then starts a small background service.
3. **Unlock your phone.** The service hears Android's "user present" signal, the one the system sends just after the lock screen goes away. It waits for the delay you set, then opens your chosen app.

### Settings

| Setting | What it does | Default |
|---|---|---|
| **App to launch** | The app that opens on unlock. Refocus leaves itself out of the list. | none |
| **Auto-Launch on Unlock** | Starts or stops the background service. | Off |
| **Launch delay** | How long to wait after unlocking before opening the app, from 0 to 1000 ms in 50 ms steps. A short delay lets the unlock animation finish so the switch looks smooth. | 300 ms |
| **Pre-launch on Screen Off** *(experimental)* | Opens the chosen app when the screen turns *off*, so it is already in front when you unlock. Unlocking still opens it again after the delay. | Off |
| **Test Launch Now** | Opens the chosen app right away, so you can check that your choice works. | n/a |

### Components

| File | Role |
|---|---|
| [MainActivity.kt](app/src/main/java/com/example/refocus/MainActivity.kt) | The settings screen. It shows the app list and switches, and walks you through the permission prompts. |
| [UnlockMonitorService.kt](app/src/main/java/com/example/refocus/UnlockMonitorService.kt) | A foreground service that listens for `ACTION_USER_PRESENT` (unlock) and `ACTION_SCREEN_OFF` (for pre-launch), then opens the chosen app. It shows the "Refocus Active" notification, and error notifications if a launch fails. |
| [BootReceiver.kt](app/src/main/java/com/example/refocus/BootReceiver.kt) | Restarts the service after the phone reboots, but only if the feature was turned on. |
| [PrefsManager.kt](app/src/main/java/com/example/refocus/PrefsManager.kt) | Saves settings in private `SharedPreferences` (`refocus_prefs`) and builds the list of apps that can be launched. |
| [AppListAdapter.kt](app/src/main/java/com/example/refocus/AppListAdapter.kt) / [AppInfo.kt](app/src/main/java/com/example/refocus/AppInfo.kt) | The list of apps on the settings screen. |

Android only delivers `ACTION_USER_PRESENT` and `ACTION_SCREEN_OFF` to receivers registered *while an app is running*. You can't declare them in the manifest. That's why Refocus needs a service that stays running, rather than a receiver that wakes on demand.

---

## Permissions

Refocus asks for six Android permissions. Here is each one, what it is for, and what breaks without it. The list below matches the built APK (`aapt2 dump permissions app-debug.apk`).

### 1. `SYSTEM_ALERT_WINDOW` ("Display over other apps")
**Why:** This is what lets Refocus open another app while Refocus itself is in the background. Since Android 10, background apps aren't allowed to start activities. Apps that hold this permission are one of the few exceptions, and it's the same approach tools like Tasker use.

**What it is *not* used for:** Refocus never draws an overlay, bubble or pop-up. The permission is only used for that exception.

**How it's granted:** Not through a normal pop-up. Refocus opens the system "Display over other apps" settings page and you turn it on there.

**Without it:** Unlocking does nothing, and you get a "Missing 'Display over apps' permission" notification.

### 2. `FOREGROUND_SERVICE`
**Why:** Unlock detection only works while a service is running (see above). On Android 8 and later, a long-running background service has to be a *foreground* service, one with a visible notification, or the system stops it.

**Without it:** The service can't start, and nothing happens on unlock.

### 3. `FOREGROUND_SERVICE_SPECIAL_USE`
**Why:** Starting with Android 14, every foreground service must declare a type (media playback, location, and so on). Watching for unlocks doesn't fit any of the standard types, so Refocus uses `specialUse`. The manifest states the reason: *"Monitors device unlock to launch user-selected productivity app"*.

**Without it:** The service crashes when it starts on Android 14 and later.

### 4. `RECEIVE_BOOT_COMPLETED`
**Why:** So the service starts again after a reboot. Otherwise you'd have to open Refocus after every restart.

**Without it:** Refocus stops working after each reboot until you open the app again.

### 5. `POST_NOTIFICATIONS` (asked at runtime on Android 13+)
**Why:** A foreground service has to show a notification, the low-priority "Refocus Active – Will launch X on unlock" one. Tapping it opens the settings screen. Refocus also uses this permission for error notices such as "Selected app not found".

**Note:** The app won't turn on unless you allow this. Strictly speaking, Android still runs a foreground service when notifications are blocked and just hides the notification. Refocus asks for it so you can always see that it's running.

### 6. `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
**Why:** Some Android builds stop background services to save battery, even foreground ones, and some vendor skins are especially aggressive about it. After you turn the feature on, Refocus asks if you want to exclude it from battery optimisation so it keeps working reliably. You can say "Later". The app still works, but it may stop working until you reopen it if the system kills it.

### Not a dangerous permission: app visibility (`<queries>`)
To list the apps you can pick, Refocus declares a `<queries>` block for apps with launcher icons. That lets it see apps with a home-screen icon and nothing else. It does **not** use the broad `QUERY_ALL_PACKAGES` permission.

### Added automatically by libraries
- `com.example.refocus.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`: created by AndroidX Core. It's a signature-level permission that only this app can hold, used to protect internal broadcasts. You'll never see a prompt for it.
- `androidx.profileinstaller.ProfileInstallReceiver`: a startup-performance helper. It can only be triggered by holders of the system `DUMP` permission, such as `adb`.

### Permissions Refocus does **not** have
- ❌ `INTERNET` / `ACCESS_NETWORK_STATE`
- ❌ `QUERY_ALL_PACKAGES`
- ❌ Accessibility service, usage stats, or device admin
- ❌ Location, camera, microphone, contacts, or storage

---

## Offline by design

Refocus never touches the network.

- **No `INTERNET` permission.** Android blocks socket access for apps that don't hold it, so a network call from Refocus would fail even if one were added by mistake. This is enforced by the operating system, not just a promise in the code.
- **No networking code.** The app's Kotlin sources make no HTTP, socket or URL calls. The only "URLs" in the project are the standard XML namespace strings.
- **No analytics, crash reporting, or Google Play Services.** The only dependencies are AndroidX Core, AppCompat, Material Components, ConstraintLayout and RecyclerView. None of these talk to the network.
- **Only four settings are stored, all on the phone:** the chosen app's package name, the on/off switch, the delay, and the pre-launch switch. They're kept in private app storage.

To check this yourself on any build:

```bash
aapt2 dump permissions app/build/outputs/apk/debug/app-debug.apk
# There should be no android.permission.INTERNET line.
```

On GrapheneOS you can also turn off the *Network* toggle for Refocus. Nothing will change.

> **Backups:** The manifest currently has `android:allowBackup="true"`. That means Android's *own* backup system (not Refocus) may include the four settings above in a device or cloud backup. If you want nothing to leave the phone, set `allowBackup="false"` (see [Known issues](#known-issues--notes)).

---

## Installing with Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) installs and updates apps straight from their GitHub Releases. No app store is involved.

1. Install Obtainium on your phone.
2. Tap **Add App** and paste this repository's GitHub URL (`https://github.com/<owner>/refocus`).
3. Tap **Add**, then **Install**. Obtainium downloads `refocus-<version>.apk` from the latest release.

From then on, Obtainium checks for new releases and offers updates. Every release is signed with the same key, so updates install over the existing app and keep your settings.

The *phone* uses the network to download Refocus through Obtainium. Refocus itself never does.

---

## Building from source

The repo contains no libraries or build tools. The Gradle wrapper (`./gradlew`) downloads the right Gradle version and every dependency the first time you build. You need two things installed:

- **JDK 17–21**
- **Android SDK** with platform 35

### Easiest: Android Studio
Open the project folder in Android Studio. It brings its own JDK and SDK, sets up `local.properties`, and syncs the build. Press **Run** with a phone connected, or use **Build → Build APK(s)**.

### Command line
```bash
git clone https://github.com/<owner>/refocus.git
cd refocus

# Tell Gradle where the Android SDK is (or set ANDROID_HOME instead)
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk

adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug build is signed with your machine's automatic Android debug key, so it installs straight away. It can't update an Obtainium-installed copy, because that one is signed with the release key, and the other way round. Uninstall one before installing the other.

**If your default JDK is newer than 21,** Gradle 8.11 won't start. Point it at a JDK 21 in your *user* Gradle config so the path stays out of the repo:

```properties
# ~/.gradle/gradle.properties
org.gradle.java.home=/usr/lib/jvm/temurin-21-jdk
```

Release builds have code shrinking turned on (see [proguard-rules.pro](app/proguard-rules.pro)). Without signing variables set, `./gradlew assembleRelease` produces an unsigned APK, which is fine for checking the build. Android won't install it, though.

---

## Releasing

Releases are built by GitHub Actions ([.github/workflows/release.yml](.github/workflows/release.yml)) whenever a version tag is pushed. There's no APK to upload by hand.

1. **Write the changelog.** In [CHANGELOG.md](CHANGELOG.md), move your notes from `## [Unreleased]` into a new section for the version:
   ```markdown
   ## [Unreleased]

   ## [1.1.0] - 2027-01-15
   ### Added
   - ...
   ### Fixed
   - ...
   ```
2. **Commit it, then tag and push:**
   ```bash
   git commit -am "Release 1.1.0"
   git tag v1.1.0
   git push origin main v1.1.0
   ```

The workflow then builds and signs the APK. It publishes a GitHub Release whose notes are that version's section of `CHANGELOG.md`, with `refocus-1.1.0.apk` attached. That release is what Obtainium picks up.

If `CHANGELOG.md` has no section for the tagged version, the release **fails and nothing is published**. That way a version can't ship without its notes. To fix it, add the section, then move the tag and push it again:

```bash
git tag -f v1.1.0 && git push -f origin v1.1.0
```

**Versioning:** The tag is the single source of truth. `v1.2.3` becomes `versionName 1.2.3` and `versionCode 10203` (`major×10000 + minor×100 + patch`). Each new tag must be a higher version, or Android will refuse the update. Minor and patch must each stay below 100.

### One-time signing setup

Android only lets an update install over an existing app if both are signed with the **same key**. Make one key, keep it safe, and never change it. If you lose it, everyone has to uninstall and reinstall, which wipes their settings.

The certificate's name fields are public. Anyone can read them from the APK. Without `-dname`, `keytool` asks for your name, organisation, city and country, so pass a neutral value instead:

```bash
# 1. Create the keystore (keep this file and its passwords somewhere safe, outside the repo)
keytool -genkeypair -v -keystore refocus-release.jks -alias refocus \
        -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Refocus"

# 2. Base64-encode it for GitHub
base64 -w0 refocus-release.jks > refocus-release.jks.b64
```

3. In the GitHub repo, go to **Settings → Secrets and variables → Actions** and add:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | contents of `refocus-release.jks.b64` |
| `RELEASE_KEYSTORE_PASSWORD` | keystore password |
| `RELEASE_KEY_ALIAS` | `refocus` (or whatever alias you used) |
| `RELEASE_KEY_PASSWORD` | key password |

To build a signed release locally, set the same values as environment variables. Use `RELEASE_KEYSTORE_PATH` (a path to the `.jks` file) in place of the base64 one:

```bash
RELEASE_KEYSTORE_PATH=~/keys/refocus-release.jks \
RELEASE_KEYSTORE_PASSWORD=... RELEASE_KEY_ALIAS=refocus RELEASE_KEY_PASSWORD=... \
./gradlew assembleRelease -PappVersion=1.0.0
```

---

## Project details

| | |
|---|---|
| Package | `com.example.refocus` |
| Min SDK | 23 (Android 6.0) |
| Target / compile SDK | 35 (Android 15) |
| Language | Kotlin, view-based UI with ViewBinding |

### First-run checklist
1. Open Refocus. When asked, allow **Display over other apps**.
2. Pick an app from the list.
3. Turn on **Auto-Launch on Unlock** and allow notifications.
4. When asked, exclude Refocus from **battery optimisation**. This is recommended.
5. Lock and unlock the phone. Your chosen app should open.

### Debugging
```bash
adb logcat -s UnlockMonitor BootReceiver          # service and boot logs
adb shell dumpsys activity services com.example.refocus   # is the service running?
```

---

## Known issues / notes

- **Locked-boot start may fail.** `BootReceiver` is marked `directBootAware` and listens for `LOCKED_BOOT_COMPLETED`. However, its settings live in normal, credential-encrypted storage, which can't be read until you unlock for the first time after a reboot. On that early signal, reading settings can throw an error. Startup still works when the normal `BOOT_COMPLETED` arrives after the first unlock. To fix it, either drop `LOCKED_BOOT_COMPLETED` and `directBootAware`, or move the settings to device-protected storage.
- **`allowBackup="true"`.** See the [backups note](#offline-by-design). If you want nothing to leave the device, consider `false`.
- **Pre-launch opens the app twice.** With pre-launch on, the app opens when the screen goes off *and* again after unlocking. That's harmless (the second launch just brings it to the front), but it means two launches per unlock.
- **Unlock receiver is registered as `RECEIVER_EXPORTED`.** `USER_PRESENT` and `SCREEN_OFF` are protected broadcasts that only the system can send, so this is safe in practice.
- **Differences from [plan.md](plan.md).** The plan targeted min SDK 30 / target SDK 36 and listed four permissions. The code uses min SDK 23 / target SDK 35, and adds `SYSTEM_ALERT_WINDOW` (needed in practice to open apps from the background) and the optional battery-optimisation request.
- `UnlockMonitorService.isRunning()` and `AppListAdapter.updateSelectedPackage()` are currently unused.
- **The application ID is still `com.example.refocus`.** Changing the ID makes Android treat it as a different app, so do it *before* the first public release. After that, everyone would have to reinstall.
