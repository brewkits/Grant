# Supported permissions

24 built-in `AppGrant` values. Anything else can be requested with `RawPermission`.
On iOS, most of them need an [opt-in module](getting-started/installation.md) and an [`Info.plist` key](platform-specific/ios/info-plist.md).

## Permission matrix

| Permission | Android | iOS | Notes |
| :--- | :---: | :---: | :--- |
| Camera | ✅ | ✅ | iOS main-thread safe + deadlock fix |
| Microphone | ✅ | ✅ | Shares the AVFoundation handler with Camera |
| Gallery (full) | ✅ | ✅ | Android 14+ partial access → `PARTIAL_GRANTED` |
| Gallery (images only) | ✅ | ✅ | `AppGrant.GALLERY_IMAGES_ONLY` |
| Gallery (video only) | ✅ | ✅ | `AppGrant.GALLERY_VIDEO_ONLY` |
| Gallery (save only) | ✅ | ✅ | `AppGrant.GALLERY_ADD_ONLY` — no prompt at all on Android 10+; `PHAccessLevelAddOnly` on iOS |
| Storage (legacy) | ✅ | ✅ | `AppGrant.STORAGE` — legacy alias for Gallery (full); same permissions, same `PARTIAL_GRANTED` behavior on both platforms |
| Location (when in use) | ✅ | ✅ | GPS service check; "Approximate"-only → `PARTIAL_GRANTED` |
| Location (always) | ✅ | ✅ | Android two-step background flow handled |
| Notifications | ✅ | ✅ | Android 13+ and legacy flows |
| Bluetooth | ✅ | ✅ | Service status check + Scan/Connect |
| Bluetooth Advertise | ✅ | ✅ | `AppGrant.BLUETOOTH_ADVERTISE` |
| Contacts (full) | ✅ | ✅ | Read + write access |
| Contacts (read-only) | ✅ | ✅ | `AppGrant.READ_CONTACTS` |
| Calendar (full) | ✅ | ✅ | iOS 17+ `FullAccess` / `WriteOnly` mapped correctly |
| Calendar (read-only) | ✅ | ✅ | `AppGrant.READ_CALENDAR` |
| Motion / Activity | ✅ | ✅ | Simulator-aware (safe mock on Simulator) |
| Schedule Exact Alarm | ✅ | ✅ | Android 12+ `SCHEDULE_EXACT_ALARM` |
| Full-Screen Intent | ✅ | ✅ | `AppGrant.USE_FULL_SCREEN_INTENT` — Android 14+ special access, same shape as Exact Alarm; no-op on iOS |
| Nearby Wi-Fi Devices | ✅ | ✅ | `NEARBY_WIFI_DEVICES` (API 33+); no-op on iOS |
| Local Network | ✅ | ✅ | Android 17+ `ACCESS_LOCAL_NETWORK`; no-op below API 37 and on iOS (OS auto-prompts) |
| App Tracking Transparency | ✅ | ✅ | `AppGrant.APP_TRACKING` — iOS `ATTrackingManager` (requires the optional `grant-tracking` module); Android has no runtime gate for cross-app tracking, so this honestly reports `GRANTED` rather than prompting |

## Service checks (`ServiceType`)

| Service | Android | iOS |
| :--- | :---: | :---: |
| GPS / Location | ✅ | ✅ |
| Bluetooth | ✅ | ✅ |
| Wi-Fi | ✅ | ✅ |
| NFC | ✅ | — |
| Camera hardware | ✅ | ✅ |
| Health Connect / HealthKit | ✅ | ✅ |
