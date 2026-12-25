# 📱 Grant Management Guide

Complete guide for handling grants in KMP Grant library.

## 📑 Table of Contents

1. [Overview](#overview)
2. [Grant Flow](#grant-flow)
3. [Platform Setup](#platform-setup)
4. [Best Practices](#best-practices)
5. [Troubleshooting](#troubleshooting)
6. [All Supported Grants](#all-supported-grants)
7. [Permissions Intentionally Not Covered](#permissions-intentionally-not-covered)

## 🎯 Overview

KMP Grant handles the complete grant lifecycle:

```
User Action → Check Status → Show Rationale (if needed) → Request System Dialog → Handle Result
```

### Grant States

| State | Description | Next Action |
|-------|-------------|-------------|
| `NOT_DETERMINED` | Never asked before | Request grant |
| `DENIED` | Soft denial (can ask again) | Show rationale, then request |
| `DENIED_ALWAYS` | Hard denial (can't ask) | Show settings guide |
| `PARTIAL_GRANTED` | Partial access: Android 14+ "Select photos" for the gallery grants, or "Approximate"-only location (2.3.0) | Execute feature with the partial scope; optionally offer an upgrade path |
| `GRANTED` | Grant granted | Execute feature |

## 🔄 Grant Flow

### Flow Diagram

```
┌─────────────────┐
│  User Clicks    │
│  Feature Button │
└────────┬────────┘
         │
         ▼
┌─────────────────┐
│  Check Status   │
└────────┬────────┘
         │
    ┌────┴────┐
    │         │
┌───▼──┐  ┌──▼──────┐
│GRANTED│ │NOT_DETERMINED│
└───┬──┘  └──┬──────┘
    │         │
    │    ┌────▼────┐
    │    │ Request │
    │    │ System  │
    │    └────┬────┘
    │         │
    │    ┌────┴────┐
    │    │         │
    │ ┌──▼───┐ ┌──▼────────┐
    │ │DENIED│ │DENIED_ALWAYS│
    │ └──┬───┘ └──┬────────┘
    │    │         │
    │ ┌──▼─────────▼────┐
    │ │Show Rationale or │
    │ │Settings Guide    │
    │ └──────────────────┘
    │
┌───▼─────────┐
│Run Feature  │
└─────────────┘
```

### Implementation with GrantHandler

```kotlin
// ViewModel
class FeatureViewModel(grantManager: GrantManager) : ViewModel() {
    val grantHandler = GrantHandler(
        grantManager = grantManager,
        grant = AppGrant.CAMERA,
        scope = viewModelScope
    )

    fun onButtonClick() {
        grantHandler.request {
            // Only executes when GRANTED
            runFeature()
        }
    }
}
```

The handler automatically:
1. ✅ Checks current status
2. ✅ Shows rationale if needed
3. ✅ Requests system grant
4. ✅ Shows settings guide if permanently denied
5. ✅ Calls callback only when granted

## 🧠 Intelligent Dialog Management

### Overview

One of KMP Grant's most powerful features is its **zero-configuration dialog management**. The library automatically determines which dialog to show based on the grant's current state, eliminating the need for manual state tracking.

### How It Works

#### State Detection

The library uses sophisticated logic to detect the exact grant state:

**Android:**
```kotlin
// PlatformGrantDelegate uses checkSelfPermission + shouldShowRequestPermissionRationale
val status = when {
    allGranted -> GrantStatus.GRANTED
    neverAsked -> GrantStatus.NOT_DETERMINED
    canShowRationale -> GrantStatus.DENIED
    else -> GrantStatus.DENIED_ALWAYS
}
```

**iOS:**
```kotlin
// Maps native iOS authorization statuses
val status = when (authorizationStatus) {
    AVAuthorizationStatusAuthorized -> GrantStatus.GRANTED
    AVAuthorizationStatusNotDetermined -> GrantStatus.NOT_DETERMINED
    AVAuthorizationStatusDenied -> GrantStatus.DENIED_ALWAYS
    // iOS doesn't have soft denial - always permanent
}
```

#### Dialog Decision Logic

Based on the detected state, `GrantHandler` shows the appropriate dialog:

| State | Dialog Shown | User Actions | Next Step |
|-------|--------------|--------------|-----------|
| `NOT_DETERMINED` | System Dialog | Grant/Deny | If granted → Execute callback<br>If denied → Show rationale |
| `DENIED` | Rationale Dialog | "Grant Permission" / "Cancel" | If confirmed → System dialog again<br>If cancelled → Clean up |
| `DENIED_ALWAYS` | Settings Guide Dialog | "Open Settings" / "Later" | If confirmed → Opens app settings<br>If cancelled → Clean up |
| `GRANTED` | None | N/A | Execute callback immediately |

### Platform-Specific Behavior

#### Android Multi-Permission Handling

For complex grants like `LOCATION_ALWAYS` (requires FINE + COARSE + BACKGROUND on Android 11+):

```kotlin
// Library automatically:
// 1. Requests all 3 permissions together
// 2. Android shows sequential dialogs (foreground first, then background)
// 3. Analyzes results:
grantsResult.forEach { (permission, granted) ->
    if (!granted && shouldShowRequestPermissionRationale(permission)) {
        // At least one can show rationale → DENIED (soft)
        return GrantStatus.DENIED
    }
}
// All denied permissions are permanent → DENIED_ALWAYS
```

#### Android API Level Intelligence

```kotlin
when (grant) {
    AppGrant.GALLERY -> {
        if (Build.VERSION.SDK_INT >= 33) {
            // Android 13+: Use granular media permissions
            listOf(READ_MEDIA_IMAGES, READ_MEDIA_VIDEO)
        } else {
            // Older: Use READ_EXTERNAL_STORAGE
            listOf(READ_EXTERNAL_STORAGE)
        }
    }
    AppGrant.LOCATION_ALWAYS -> {
        if (Build.VERSION.SDK_INT >= 30) {
            // Android 11+: Need foreground before background
            listOf(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, ACCESS_BACKGROUND_LOCATION)
        } else if (Build.VERSION.SDK_INT >= 29) {
            // Android 10: Can request together
            listOf(ACCESS_FINE_LOCATION, ACCESS_BACKGROUND_LOCATION)
        } else {
            // Older: No separate background permission
            listOf(ACCESS_FINE_LOCATION)
        }
    }
}
```

#### iOS Location Intelligence

```kotlin
when (status) {
    kCLAuthorizationStatusAuthorizedAlways -> GrantStatus.GRANTED
    kCLAuthorizationStatusAuthorizedWhenInUse -> {
        if (requestedAlways) {
            // User granted "While Using" but we need "Always"
            // This is a soft denial for the Always feature
            GrantStatus.DENIED
        } else {
            GrantStatus.GRANTED
        }
    }
    kCLAuthorizationStatusDenied -> GrantStatus.DENIED_ALWAYS
}
```

### Complete User Journey Example

Let's trace what happens when a user interacts with a camera feature:

#### First Time User (Happy Path)

1. **User clicks "Take Photo"**
   ```kotlin
   cameraGrant.request { openCamera() }
   ```

2. **Library checks status** → `NOT_DETERMINED`

3. **Library calls** `grantManager.request(CAMERA)`

4. **System dialog appears** → User grants

5. **Callback executes** → Camera opens ✅

#### User Denies Once (Rationale Path)

1. **User clicks "Take Photo"** (first time)

2. **System dialog appears** → User denies

3. **Rationale dialog appears automatically:**
   ```
   Title: "Grant Required"
   Message: "Camera is needed to take photos for your profile"
   Buttons: "Grant Permission" | "Cancel"
   ```

4. **User clicks "Grant Permission"**

5. **System dialog appears again** → User grants

6. **Camera opens** ✅

#### User Denies Permanently (Settings Path)

1. **User denies twice** OR **ticks "Don't ask again"**

2. **Next time user clicks "Take Photo":**

3. **Settings guide dialog appears automatically:**
   ```
   Title: "Grant Denied"
   Message: "Camera is disabled. Please enable it in Settings > Permissions"
   Buttons: "Open Settings" | "Later"
   ```

4. **User clicks "Open Settings"** → App settings opens

5. **User enables camera** → Returns to app

6. **Clicks "Take Photo"** → Camera opens ✅

### Benefits

✅ **Zero Configuration** - No need to track state manually

✅ **Platform-Aware** - Handles Android/iOS differences automatically

✅ **Smart Multi-Permission** - Correctly analyzes complex permission groups

✅ **User-Friendly** - Always shows the right message at the right time

✅ **Memory Safe** - Automatically cleans up callbacks to prevent leaks

## 🔧 Platform Setup

### Android

#### 1. Koin Setup

**DemoApplication.kt**:

```kotlin
package dev.brewkits.grant.demo

import android.app.Application
import dev.brewkits.grant.di.grantModule
import dev.brewkits.grant.di.grantPlatformModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class DemoApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        startKoin {
            androidContext(this@DemoApplication)
            modules(
                grantModule,
                grantPlatformModule
            )
        }
    }
}
```

**AndroidManifest.xml** - Register application:

```xml
<application
    android:name=".DemoApplication"
    ...>
</application>
```

#### 2. Manifest Configuration

**AndroidManifest.xml** - Declare grants:

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <!-- Camera -->
    <uses-permission android:name="android.permission.CAMERA" />

    <!-- Location -->
    <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
    <uses-permission android:name="android.permission.ACCESS_BACKGROUND_LOCATION" />

    <!-- Storage (Pre Android 13) -->
    <uses-permission android:name="android.permission.READ_EXTERNAL_STORAGE"
                     android:maxSdkVersion="32" />
    <uses-permission android:name="android.permission.WRITE_EXTERNAL_STORAGE"
                     android:maxSdkVersion="32" />

    <!-- Media (Android 13+) -->
    <uses-permission android:name="android.permission.READ_MEDIA_IMAGES" />
    <uses-permission android:name="android.permission.READ_MEDIA_VIDEO" />
    <uses-permission android:name="android.permission.READ_MEDIA_AUDIO" />

    <!-- Notifications (Android 13+) -->
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

    <!-- Bluetooth (Android 12+) -->
    <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
    <uses-permission android:name="android.permission.BLUETOOTH_SCAN" />

    <!-- Bluetooth (Pre Android 12) -->
    <uses-permission android:name="android.permission.BLUETOOTH"
                     android:maxSdkVersion="30" />
    <uses-permission android:name="android.permission.BLUETOOTH_ADMIN"
                     android:maxSdkVersion="30" />

    <!-- Audio -->
    <uses-permission android:name="android.permission.RECORD_AUDIO" />

    <!-- Contacts -->
    <uses-permission android:name="android.permission.READ_CONTACTS" />

    <!-- Calendar -->
    <uses-permission android:name="android.permission.READ_CALENDAR" />
    <uses-permission android:name="android.permission.WRITE_CALENDAR" />

    <!-- Motion/Activity -->
    <uses-permission android:name="android.permission.ACTIVITY_RECOGNITION" />

    <application ...>
        <!-- Your activities -->
    </application>
</manifest>
```

### iOS

#### Koin Setup

```kotlin
// In your shared code (commonMain)
fun initKoin() {
    startKoin {
        modules(
            grantModule,
            grantPlatformModule
        )
    }
}
```

```swift
// iOSApp.swift
import SwiftUI

@main
struct iOSApp: App {
    init() {
        KoinKt.doInitKoin()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
```

#### Info.plist Configuration

Add usage description for each grant:

```xml
<dict>
    <!-- Camera -->
    <key>NSCameraUsageDescription</key>
    <string>We need camera access to take photos and scan QR codes</string>

    <!-- Photo Library -->
    <key>NSPhotoLibraryUsageDescription</key>
    <string>We need gallery access to select and upload photos</string>

    <!-- Location When In Use -->
    <key>NSLocationWhenInUseUsageDescription</key>
    <string>We need your location to show nearby places</string>

    <!-- Location Always (Background) -->
    <key>NSLocationAlwaysAndWhenInUseUsageDescription</key>
    <string>We need background location to track your route</string>

    <!-- Notifications -->
    <key>NSUserNotificationsUsageDescription</key>
    <string>We'll send you important updates and reminders</string>

    <!-- Bluetooth -->
    <key>NSBluetoothAlwaysUsageDescription</key>
    <string>We need Bluetooth to connect to nearby devices</string>

    <!-- Microphone -->
    <key>NSMicrophoneUsageDescription</key>
    <string>We need microphone access for voice notes and calls</string>

    <!-- Contacts -->
    <key>NSContactsUsageDescription</key>
    <string>We need contacts to help you find your friends</string>

    <!-- Calendar -->
    <key>NSCalendarsUsageDescription</key>
    <string>We need calendar access to schedule events</string>

    <!-- Motion/Activity -->
    <key>NSMotionUsageDescription</key>
    <string>We need motion data for fitness tracking</string>
</dict>
```

## 💡 Best Practices

### 1. Request at the Right Time

❌ **Bad** - Request on app launch:
```kotlin
class ViewModel(manager: GrantManager) {
    init {
        requestCameraGrant() // User hasn't interacted yet!
    }
}
```

✅ **Good** - Request on user action:
```kotlin
class ViewModel(manager: GrantManager) {
    fun onTakePhotoClick() {
        cameraGrant.request { openCamera() }
    }
}
```

### 2. Provide Clear Rationale

❌ **Bad** - Generic message:
```kotlin
rationaleMessage = "We need camera"
```

✅ **Good** - Specific reason with context:
```kotlin
rationaleMessage = "We need camera access to scan QR codes for faster checkout and verify product authenticity"
```

### 3. Handle All States

❌ **Bad** - Only handle GRANTED:
```kotlin
if (status == GrantStatus.GRANTED) {
    openCamera()
}
// What if DENIED or DENIED_ALWAYS?
```

✅ **Good** - Use GrantHandler (handles all states):
```kotlin
grantHandler.request { openCamera() }
// Handler shows rationale/settings guide automatically
```

### 4. Test on Both Platforms

Grants behave differently:
- **Android**: Can re-ask after soft denial
- **iOS**: Typically can't re-ask (goes straight to DENIED_ALWAYS)

Always test your flow on both platforms!

### 5. Never Block App Features

❌ **Bad** - Blocking users:
```kotlin
if (!hasCameraGrant) {
    showFullScreenBlocker() // Can't use app!
}
```

✅ **Good** - Graceful degradation:
```kotlin
if (!hasCameraGrant) {
    showManualInputOption() // Alternative flow
}
```

## 🐛 Troubleshooting

### Issue: Grant dialog never appears (Android)

**Possible Causes**:
1. Grant not declared in AndroidManifest.xml
2. Koin not initialized properly
3. Targeting wrong API level

**Solution**:
```xml
<!-- AndroidManifest.xml -->
<uses-permission android:name="android.permission.CAMERA" />
```

```kotlin
// DemoApplication.kt
startKoin {
    androidContext(this@DemoApplication)
    modules(grantModule, grantPlatformModule)
}
```

### Issue: App crashes when requesting grant (iOS)

**Cause**: Missing Info.plist usage description

**Solution**: Add corresponding `NS*UsageDescription` key to Info.plist:
```xml
<key>NSCameraUsageDescription</key>
<string>We need camera access to take photos</string>
```

### Issue: Settings screen doesn't open

**Cause**: Incorrect settings URL

**Solution**: Use `openSettings()` from grantManager (handles platform differences automatically)

```kotlin
grantHandler.onSettingsConfirmed() // Uses correct URL
```

### Issue: Grant always returns DENIED_ALWAYS on iOS

**Cause**: iOS limits re-asking. After first denial, next request may go directly to DENIED_ALWAYS.

**Solution**:
- Show strong rationale BEFORE first request
- Consider in-app explainer before triggering system dialog
- Design flow to work without grant if possible

### Issue: Background location not working (Android 10+)

**Cause**: Background location requires two-step request

**Solution**: Use `AppGrant.LOCATION_ALWAYS` - handled automatically:

```kotlin
val locationGrant = GrantHandler(
    grantManager,
    AppGrant.LOCATION_ALWAYS, // Handles two-step flow
    viewModelScope
)
```

## 📱 All Supported Grants

### Camera
- **Android**: `CAMERA`
- **iOS**: `NSCameraUsageDescription`
- **Use cases**: Photos, video, QR scanning

```kotlin
val cameraGrant = GrantHandler(
    grantManager,
    AppGrant.CAMERA,
    scope
)
```

### Gallery/Photos
- **Android**: `READ_EXTERNAL_STORAGE` (API < 33); `READ_MEDIA_IMAGES` + `READ_MEDIA_VIDEO` (API 33+); Android 14+ "Select photos" reports `PARTIAL_GRANTED` (via `READ_MEDIA_VISUAL_USER_SELECTED`)
- **iOS**: `NSPhotoLibraryUsageDescription`
- **Use cases**: Photo selection, image upload

```kotlin
val galleryGrant = GrantHandler(
    grantManager,
    AppGrant.GALLERY,
    scope
)
```

> **Letting the user add more photos after `PARTIAL_GRANTED` (Android 14+).** There is no
> separate picker API for this — [Android's own guidance](https://developer.android.com/about/versions/14/changes/partial-photo-video-access)
> is to simply call `request()`/`requestSuspend()` again for the same grant; the system re-shows
> the exact same "select more photos / allow all" dialog it showed the first time, because the
> request still includes `READ_MEDIA_VISUAL_USER_SELECTED` alongside `READ_MEDIA_IMAGES`/
> `READ_MEDIA_VIDEO` (see `toAndroidGrants()`). Put this behind an explicit UI action (a "Manage
> photo access" button) rather than calling it automatically — Android's guidance is explicit
> that the user shouldn't be surprised by the system dialog reappearing on its own:
> ```kotlin
> Button(onClick = { galleryGrant.requestSuspend { /* updated PARTIAL_GRANTED or GRANTED */ } }) {
>     Text("Manage photo access")
> }
> ```
> No iOS equivalent is wired up here; the analogous API there is
> [`PHPhotoLibrary.presentLimitedLibraryPicker(from:)`](https://developer.apple.com/documentation/photokit/phphotolibrary/presentlimitedlibrarypicker(from:)).

> **Photo location (EXIF GPS) on Android 18.** `ACCESS_MEDIA_LOCATION` is not part of any
> `AppGrant` (request it as a `RawPermission` if you read media you did not pick). For apps
> that target Android 18 (API 38), it no longer decides whether the **Photo Picker** returns
> location: add `MediaStore.EXTRA_REQUEST_LOCATION_METADATA_ACCESS = true` to each
> `ACTION_PICK_IMAGES` / `ACTION_GET_CONTENT` launch, which shows a per-session location
> toggle, and treat the user's answer as final for that session. Without the extra, location
> is redacted. Keep `ACCESS_MEDIA_LOCATION` for devices on Android 17 and lower and for URIs
> you persisted while targeting 37 or lower. Source:
> [Android 18 behavior changes](https://developer.android.com/about/versions/18/behavior-changes-18).

### Gallery — save only (`GALLERY_ADD_ONLY`)
- **Android**: no permission on API 29+ (scoped storage lets an app insert into its own
  `MediaStore` collections), so this reports `GRANTED` with **no prompt at all**;
  `WRITE_EXTERNAL_STORAGE` on API 26-28
- **iOS**: `PHAccessLevelAddOnly`, declared with **`NSPhotoLibraryAddUsageDescription`**
  (not `NSPhotoLibraryUsageDescription`)
- **Use cases**: a camera app saving its own captures, a scanner exporting a document — any
  feature that only ever writes to the library
- **Never reports `PARTIAL_GRANTED`**: add-only access does not surface the "Limited" picker

Prefer this over `AppGrant.GALLERY` when you do not read the library. Asking for full
read/write to satisfy a save-only feature is over-asking: a larger privacy ask, denied more
often, and an invitation for App Store review to question why the library is being read.

```kotlin
val saveGrant = GrantHandler(
    grantManager,
    AppGrant.GALLERY_ADD_ONLY,
    scope
)
```

### Location
- **Android**: `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`; choosing "Approximate" in the OS dialog (coarse only) reports `PARTIAL_GRANTED` (2.3.0)
- **iOS**: `NSLocationWhenInUseUsageDescription`
- **Use cases**: Maps, nearby search, location tagging

```kotlin
val locationGrant = GrantHandler(
    grantManager,
    AppGrant.LOCATION,
    scope
)
```

#### Android 17: the location button for one-off precise location

Android 17 (API 37) adds a system **location button** that grants precise location for the
current session after a direct tap, with no permission dialog. It ships as a Jetpack library,
`androidx.core:core-locationbutton` (alpha), and falls back to the normal permission prompt on
Android 16 and lower. Google Play asks apps that **target Android 17 and only need precise
location for one-off actions** (a "near me" search, tagging one post) to use it and to declare
`ACCESS_FINE_LOCATION` with `android:usesPermissionFlags="onlyForLocationButton"`; apps that
need precise location continuously (navigation, tracking, geofencing) complete a Play Console
declaration instead. See
[Request session-based location access with the location button](https://developer.android.com/guide/topics/permissions/private-alternatives/location-button).

```xml
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION"
    android:usesPermissionFlags="onlyForLocationButton" />
<uses-permission android:name="android.permission.USE_LOCATION_BUTTON" />
```

How this fits with Grant:

- Use **`AppGrant.LOCATION`** for the approximate-location part of your app, and the location
  button for the one-off precise moments.
- With `onlyForLocationButton` declared, the permission dialog can no longer grant precise
  location, so `request(LOCATION)` ends at **`PARTIAL_GRANTED`** at best. Grant logs a one-time
  warning on Android 17+ when it sees the flag, so this is not mistaken for a user choice.
- The button's own `onPermissionResult` callback is the only signal for the session grant;
  Android documents no API to read it later, so Grant does not report it as a status.
- Grant does not wrap the button: the library is still alpha and needs Compose on Android
  only. Put it in your Android source set next to your `GrantHandler`.

### Background Location
- **Android**: `ACCESS_FINE_LOCATION` + `ACCESS_BACKGROUND_LOCATION`
- **iOS**: `NSLocationAlwaysAndWhenInUseUsageDescription`
- **Use cases**: Route tracking, geofencing

```kotlin
val backgroundLocationGrant = GrantHandler(
    grantManager,
    AppGrant.LOCATION_ALWAYS,
    scope
)
```

### Notifications
- **Android**: `POST_NOTIFICATIONS` (API 33+)
- **iOS**: `NSUserNotificationsUsageDescription`
- **Use cases**: Push notifications, alerts

```kotlin
val notificationGrant = GrantHandler(
    grantManager,
    AppGrant.NOTIFICATION,
    scope
)
```

### Microphone
- **Android**: `RECORD_AUDIO`
- **iOS**: `NSMicrophoneUsageDescription`
- **Use cases**: Voice notes, calls, audio recording

```kotlin
val microphoneGrant = GrantHandler(
    grantManager,
    AppGrant.MICROPHONE,
    scope
)
```

### Contacts
- **Android**: `READ_CONTACTS`
- **iOS**: `NSContactsUsageDescription`
- **Use cases**: Friend finder, contact sync

```kotlin
val contactsGrant = GrantHandler(
    grantManager,
    AppGrant.CONTACTS,
    scope
)
```

### Calendar
- **Android**: `READ_CALENDAR`, `WRITE_CALENDAR`
- **iOS**: `NSCalendarsUsageDescription`
- **Use cases**: Event scheduling, calendar sync

```kotlin
val calendarGrant = GrantHandler(
    grantManager,
    AppGrant.CALENDAR,
    scope
)
```

### Bluetooth
- **Android**: `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (API 31+)
- **iOS**: `NSBluetoothAlwaysUsageDescription`
- **Use cases**: Device pairing, BLE communication

```kotlin
val bluetoothGrant = GrantHandler(
    grantManager,
    AppGrant.BLUETOOTH,
    scope
)
```

### Motion/Activity
- **Android**: `ACTIVITY_RECOGNITION`
- **iOS**: `NSMotionUsageDescription`
- **Use cases**: Step counting, fitness tracking

```kotlin
val motionGrant = GrantHandler(
    grantManager,
    AppGrant.MOTION,
    scope
)
```

### Storage

A legacy alias — requests the exact same permissions as `GALLERY` on every platform, never
write access. New code should reach for `GALLERY` (or `GALLERY_IMAGES_ONLY` /
`GALLERY_VIDEO_ONLY` / `GALLERY_ADD_ONLY` for narrower scope) instead.

- **Android**: same mapping as `GALLERY` — `READ_MEDIA_IMAGES` + `READ_MEDIA_VIDEO` (API 33+,
  Android 14+ "Select photos" reports `PARTIAL_GRANTED`) or `READ_EXTERNAL_STORAGE` below that.
- **iOS**: no separate sandbox concept, so this maps to the same photo library handler as
  `GALLERY` — real `NSPhotoLibraryUsageDescription` prompt, not a no-op.
- **Use cases**: File access, downloads

```kotlin
val storageGrant = GrantHandler(
    grantManager,
    AppGrant.STORAGE,
    scope
)
```

### Nearby Wi-Fi Devices
- **Android**: `NEARBY_WIFI_DEVICES` (API 33+); `ACCESS_FINE_LOCATION` below
- **iOS**: No-op (always `GRANTED`)
- **Use cases**: Wi-Fi device discovery without location access on Android 13+

```kotlin
val nearbyWifiGrant = GrantHandler(grantManager, AppGrant.NEARBY_WIFI_DEVICES, scope)
```

### Local Network (Android 17+)
- **Android**: `ACCESS_LOCAL_NETWORK` (API 37+ — a runtime permission in the `NEARBY_DEVICES`
  group; mandatory for apps targeting Android 17). No-op (`GRANTED`) below API 37.
- **iOS**: No-op (always `GRANTED`) — iOS has no API to query or explicitly request
  local-network authorization; the OS prompts automatically on the first LAN access when
  `NSLocalNetworkUsageDescription` is present in `Info.plist`.
- **Use cases**: smart-home devices, casting receivers, printers, LAN discovery

```xml
<!-- AndroidManifest.xml -->
<uses-permission android:name="android.permission.ACCESS_LOCAL_NETWORK" />
```

```kotlin
val localNetworkGrant = GrantHandler(grantManager, AppGrant.LOCAL_NETWORK, scope)
```

> Android 17 also ships a permission-free, system-mediated **device picker** for local
> network use cases — if a picker fits your UX, you can skip the permission entirely.

### Exact Alarms (`SCHEDULE_EXACT_ALARM`)
- **Android**: `SCHEDULE_EXACT_ALARM` (API 31+) — *special app access*, not a runtime
  permission. `request()` opens the Alarms & reminders settings screen rather than a system
  dialog, since `requestPermissions()` can never grant this. The unresolved status is `DENIED`
  (special app access has no permanent-denial state), and `request()` returns as soon as
  Settings opens — re-read on resume with `GrantHandler.onReturnFromSettings()` or
  `refreshStatus()`.
- **iOS**: honest `DENIED_ALWAYS` for apps declaring `NSAlarmKitUsageDescription` (iOS 26's
  AlarmKit is consent-gated but Swift-only — Grant cannot query it from Kotlin/Native without a
  registered custom handler); `GRANTED` for apps that don't declare that key, since nothing
  gates scheduling for them.
- **Use cases**: reminder apps, alarm clocks, scheduled notifications that must fire at an
  exact time rather than a battery-optimized window.

```kotlin
val alarmGrant = GrantHandler(grantManager, AppGrant.SCHEDULE_EXACT_ALARM, scope)
```

### Full-Screen Intent (`USE_FULL_SCREEN_INTENT`, Android 14+)
- **Android**: `USE_FULL_SCREEN_INTENT` — a normal (install-time) permission through API 33;
  **API 34 (Android 14)** turned it into the same *special app access* shape as
  [Exact Alarms](#exact-alarms-schedule_exact_alarm) for apps that are not a default dialer or
  alarm app. `request()` opens the "Full screen notifications" settings screen rather than a
  system dialog — `requestPermissions()` cannot grant this. The unresolved status is `DENIED`
  (no permanent-denial state; the toggle stays in Settings forever), and `request()` returns as
  soon as Settings opens — re-read on resume with `GrantHandler.onReturnFromSettings()` or
  `refreshStatus()`. No-op (`GRANTED`) below API 34.
- **iOS**: no-op (`GRANTED`) — no separate authorization exists beyond the standard
  [Notifications](#notifications) one.
- **Use cases**: incoming-call UIs, alarm/timer apps, and anything else that needs to cover the
  lock screen with a heads-up notification.

```kotlin
val fullScreenIntentGrant = GrantHandler(grantManager, AppGrant.USE_FULL_SCREEN_INTENT, scope)
```

### App Tracking Transparency (iOS)
- **iOS**: `NSUserTrackingUsageDescription`, via `ATTrackingManager` — needs the optional
  `grant-tracking` module (linking `AppTrackingTransparency.framework` makes Apple require the
  usage-description key in *every* app that links it, so it cannot live in `grant-core`).
  **The prompt only appears while the app is foreground-active** — call it from a screen the
  user is looking at, never from launch or the background, or the one ask each install gets is
  spent for nothing.
- **Android**: no-op reporting `GRANTED` — there is no runtime gate for cross-app tracking;
  `com.google.android.gms.permission.AD_ID` is install-time with no prompt to show.
- **Use cases**: ad attribution, cross-app measurement.

```kotlin
implementation("dev.brewkits:grant-tracking:2.5.0")
```

```kotlin
GrantTracking.initialize()   // once, at startup
val trackingGrant = GrantHandler(grantManager, AppGrant.APP_TRACKING, scope)
```

```xml
<!-- Info.plist -->
<key>NSUserTrackingUsageDescription</key>
<string>Explain what tracking gives the user.</string>
```

### Contacts on Android 17: prefer the Contact Picker for read-only flows

Android 17 adds a **permission-free Contact Picker**
(`ContactsPickerSessionContract.ACTION_PICK_CONTACTS`): the user picks specific contacts and
your app gets an **ephemeral session URI** for just those rows — no grant involved, so Grant
is not needed for it. Google Play policy is moving to reserve `READ_CONTACTS` for apps that
cannot function without ongoing full access. Keep using `AppGrant.CONTACTS` /
`AppGrant.READ_CONTACTS` only for genuinely continuous contacts features (sync, CRM, dialer).

## 🚫 Permissions Intentionally Not Covered

Grant manages **runtime permissions** — the ones that trigger a system dialog and
move through the `NOT_DETERMINED → DENIED → rationale → DENIED_ALWAYS → settings`
flow. Some Android permissions are **normal / install-time** permissions instead:
they're granted automatically the moment you declare them in `AndroidManifest.xml`,
with no dialog, no "deny", and no `DENIED_ALWAYS` state. There's nothing for a
runtime-permission library to do for these, so they're intentionally out of scope.

The most common example is **foreground services**:

```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<!-- Android 14+ (API 34) also requires the typed permission for your service type: -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_CAMERA" />
<!-- ...FOREGROUND_SERVICE_MICROPHONE, _DATA_SYNC, etc. -->
```

Declaring these in the manifest is the entire job — they need no runtime request.

What **does** need a runtime grant is the underlying capability your foreground
service uses. Request that capability through Grant, then start the service:

```kotlin
// A location foreground service still needs ACCESS_FINE_LOCATION at runtime.
// (Likewise CAMERA for a camera FGS, MICROPHONE for a mic FGS, etc.)
val status = grantManager.request(AppGrant.LOCATION)
if (status == GrantStatus.GRANTED) {
    startMyForegroundService()
}
```

So a typical location foreground-service app declares `FOREGROUND_SERVICE` +
`FOREGROUND_SERVICE_LOCATION` in the manifest (install-time, automatic) **and**
requests [`AppGrant.LOCATION`](#location) through Grant at runtime.

Other normal/install-time permissions (e.g. `INTERNET`, `ACCESS_NETWORK_STATE`,
`VIBRATE`, `WAKE_LOCK`) follow the same rule: declare them in the manifest; Grant
does not request them.

Two more are worth naming explicitly, since they're not install-time permissions and are the
most common "does Grant do X?" questions this library gets:

**Biometrics (Face ID / Touch ID / Android `BiometricPrompt`).** Not a consent-and-remember
permission at all — there's no `NSUsageDescription`-style prompt gating first use, no persistent
grant to check later, and no `DENIED_ALWAYS`/Settings-guide state: `BiometricPrompt.authenticate()`
and `LocalAuthentication`'s `LAContext.evaluatePolicy` just ask "does this credential match, right
now," every single time. `GrantStatus`'s whole model (a status you check once and remember) does
not fit that shape, so this is out of scope by design, not an oversight.

**Screen recording (Android `MediaProjectionManager`).** `createScreenCaptureIntent()` returns an
`Intent` resolved via `startActivityForResult`/`ActivityResultContracts.StartActivityForResult`,
not `ActivityResultContracts.RequestPermission` — a one-shot, per-invocation user consent with no
persistent "granted" state to read back later (there is no `checkSelfPermission` equivalent), so
it does not fit `GrantManager`'s `checkStatus()`/`request()` shape either. The closest precedent
in this codebase is Windows' `ServiceManager`-only, `AppGrant`-free design for the same reason
(see `ROADMAP.md`'s Tier 2.5 notes).

## 📚 References

- [Android Grants Best Practices](https://developer.android.com/training/grants/requesting)
- [iOS Authorization Guide](https://developer.apple.com/documentation/uikit/protecting_the_user_s_privacy)
- [Android Runtime Grants](https://developer.android.com/guide/topics/grants/overview)
- [iOS App Privacy](https://developer.apple.com/app-store/user-privacy-and-data-use/)

---

**Next**: Read [ARCHITECTURE.md](ARCHITECTURE.md) to understand design decisions
