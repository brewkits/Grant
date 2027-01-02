# Changelog

All notable changes to the Grant library will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

---

## [Unreleased]

## [3.1.0] - 2027-01-03

Minor release: request failures and dropped duplicates can be observed, and an Android request
that could hang is fixed. No public signature changed or was removed. Built with Kotlin 2.4.21.

### Added

- `GrantEventListener.onError` and `onRequestIgnored` (both default to doing nothing), so a
  request that failed or was dropped as a duplicate can be observed.

### Fixed

- Android: a request made while an earlier `GrantRequestActivity` was still alive could be
  delivered to that old Activity and never get a result. Each request now starts its own.
- An exception from `GrantManager` in `GrantHandler.refreshStatus()` or `requestWithCustomUi()`,
  or in `GrantGroupHandler`, no longer escapes the handler's scope. It is logged and passed to
  `onError`. The same catch covers your own callbacks (`onGranted`, `onAllGranted`,
  `onShowRationale`, `onShowSettings`) on those paths: if one of them throws, the app no longer
  crashes, so watch `onError`.

### Changed

- `GrantAndServiceChecker.checkLocationReady()` and `checkBluetoothReady()` handle
  `ServiceStatus.UNKNOWN`: they return `Unknown` when the permission is granted and
  `GrantDenied` when it is not, instead of `ServiceDisabled` or `BothRequired`.

## [3.0.2] - 2026-12-25

Patch release: an Android 17 location-button warning and platform docs. No public API change.

### Added (Android)

- One-time warning on Android 17+ when `ACCESS_FINE_LOCATION` is declared with
  `android:usesPermissionFlags="onlyForLocationButton"`: the permission dialog can then grant
  approximate location only, so `request(LOCATION)` reports `PARTIAL_GRANTED` at best, and
  precise location comes from the system location button. Status mapping is unchanged.

### Docs

- Android 17 location button: when to use it, the manifest declaration Google Play asks for,
  and how it sits next to `AppGrant.LOCATION`.
- Android 18: `ACCESS_MEDIA_LOCATION` no longer governs Photo Picker location for apps
  targeting API 38; use `MediaStore.EXTRA_REQUEST_LOCATION_METADATA_ACCESS`.
- Installation guide and roadmap brought up to date after 3.0.1 (desktop targets, current release).

## [3.0.1] - 2026-12-25

Patch release: an Android settings fix, release tooling fixes, and docs. No public API change.

### Changed (Android)

- `openSettings(grant)` opens the screen that holds the grant's toggle: "Alarms & reminders" for
  `SCHEDULE_EXACT_ALARM` (API 31+), "Full screen notifications" for `USE_FULL_SCREEN_INTENT`
  (API 34+) and the app's notification settings for `NOTIFICATION`. It used to open the
  app-details page, where none of these toggles are. `GrantHandler`'s settings guide uses this
  call, so its "Open Settings" button now lands on the right screen. Other grants still open app
  details, and app details is the fallback if a screen cannot be started.

### Build and release

- `release.yml` marks a tag with a SemVer hyphen (`v3.1.0-rc1`) as a GitHub pre-release instead of
  always `prerelease: false`.
- `create-grant-maven-bundle-auto.sh` prints gpg's own error (for example a stale keyring lock)
  instead of always "No GPG key found".

### Docs and demo

- ROADMAP and CHANGELOG brought in line with 3.0.0; 2.7.0-alpha01 got its own CHANGELOG section.
- The demo app has Exact Alarm and Full-Screen Intent cards, so the settings guide for special
  app access can be tried on a device.

## [3.0.0] - 2026-11-15

3.0.0 absorbs the Desktop preview that was planned as 2.7.0-alpha01 (its entries follow the
breaking change below). See the [Migration Guide](docs/MIGRATION_GUIDE.md#upgrading-from-grant-2x-to-300).

### 💥 Breaking (iOS)

- **Location, Gallery and Camera/Microphone moved out of `grant-core` into opt-in modules**
  ([#91](https://github.com/brewkits/Grant/issues/91)): `grant-location` (`LOCATION`,
  `ServiceType.LOCATION_GPS`, `LocationTemporaryFullAccuracyHandler`), `grant-gallery`
  (`GALLERY*`, `STORAGE`) and `grant-camera` (`CAMERA`, `MICROPHONE`). Until now, every iOS app
  using `grant-core` linked `CoreLocation`, `Photos` and `AVFoundation`. App Store Connect could
  then ask it for location, photo or camera purpose strings it did not need (ITMS-90683). Add the
  module and call its `initialize()`. Android and the browser are unaffected.
- Without its module, an affected permission throws `AssertionError` in **debug** builds (an
  `Error`, so `GrantHandler` cannot swallow it) and reports `DENIED_ALWAYS` with an error log in
  release builds. `ServiceType.LOCATION_GPS` reports `UNKNOWN`. Older opt-in modules keep their
  existing log-and-deny behaviour.

### Added

- `grant-location`, `grant-gallery`, `grant-camera`, with every target `grant-core` has, so they
  can live in `commonMain`. Included in `grant-bom`.
- `IosServiceRegistry` in `grant-core`: lets a module supply an iOS service check.
- CI linkage check (`scripts/check-ios-linkage.sh`, two probe apps) that inspects real release
  binaries and fails if a framework from an unused opt-in module is linked.

- Desktop preview publication and BOM entry, with macOS Apple Silicon camera/microphone
  handlers and bundled Windows x64 privacy bridge. The preview has not been uploaded to Central.
- `GrantDesktop.isSupported(AppGrant)` for native permission-request capability checks.
- `GrantDesktop.checkWindowsPrivacyStatus(AppGrant)` with explicit Windows device-class
  access states. It reads WinRT in-process without capturing media or showing a consent dialog.
- `GrantDesktop.openSettings(AppGrant)` for camera/microphone privacy pages on supported hosts.
- Windows x64 camera/microphone state is also exposed through `GrantManager` (read-only handlers), and
  `GrantManager.openSettings(grant)` opens the Camera or Microphone privacy page on Windows and macOS.
- Native Windows tests, cross-host artifact checks, and a standalone Maven consumer/demo.
- [Linux Portal roadmap](docs/LINUX_ROADMAP.md) with environment and resource-lifecycle gates.

### Fixed

- Upgraded Android Lint independently to 9.5.1 so it can analyze Kotlin 2.4 metadata without
  changing the Android Gradle plugin.
- Clarified the unpublished Desktop module in 2.6.0 and restored mixed mobile/Desktop/Web
  dependency setup (`mobileMain`), addressing #88.

### Limitations

- Windows has no consent dialog: `GrantManager.request()` reports the current state and cannot prompt.
  Use `GrantDesktop.openSettings(grant)` / `GrantManager.openSettings(grant)` to guide the user.
- Interactive consent/privacy-toggle and distribution validation remain separate release gates.
- Intel macOS, Windows ARM64 JVM and Linux native permission handlers are not included.

## [2.7.0-alpha01] - 2026-11-08 (pre-release)

Everything in this section also ships in 3.0.0. It was listed as "Unreleased" until now,
although the 2.7.0-alpha01 pre-release and 3.0.0 both carry it.

### ✨ Added

- **`GrantManager.openSettings(grant)`** — opens the settings page for a specific permission where the platform
  can tell them apart. `GrantHandler`, `GrantGroupHandler` and `GrantAndServiceHandler` now call it with the
  grant they are guiding the user through. Android, iOS and web have one per-app page, so they delegate to
  `openSettings()`. On desktop, `DesktopPermissionHandlerRegistry.permissionSettingsOpener` receives the grant;
  `grant-desktop` uses it so Microphone opens the Microphone privacy page (macOS) instead of always Camera.
  It is a default method, so existing `GrantManager` implementations compile unchanged, but one compiled against
  an older Grant must be recompiled or `openSettings(grant)` will not resolve on it.
  `FakeGrantManager`/`MultiGrantFakeManager` expose `lastOpenSettingsGrant`.

### ⚠️ Behaviour changes

These make a status honest where the platform cannot back the old answer. Code that matched on the
old value needs a look.

- **iOS `LOCATION` with "Precise Location: Off"** now reports `PARTIAL_GRANTED` (was `GRANTED`),
  matching Android's "Approximate" choice. `GrantHandler`/`GrantGroupHandler` already treat
  `PARTIAL_GRANTED` as satisfied for `LOCATION`, so flows keep working; code comparing against
  `GRANTED` alone will now see the reduced-accuracy case.
- **iOS `LOCAL_NETWORK`** reports `NOT_DETERMINED` (was a fabricated `GRANTED`). iOS lets the user deny
  Local Network access but exposes no API to read it. The system still prompts on first LAN use.
- **iOS optional module not initialised** (`grant-contacts`, `-calendar`, `-motion`, `-bluetooth`,
  `-location-always`, `-tracking`): `checkStatus`/`request` report `DENIED_ALWAYS` with an ERROR log
  (was `NOT_DETERMINED` with a warning). No prompt can appear until `initialize()` is called.
- **iOS `RawPermission` with no registered handler**: `request()` reports `DENIED_ALWAYS` with an ERROR
  log (was a permanent `NOT_DETERMINED`).

### 🐛 Fixed (iOS)

- `request(LOCATION)` no longer returns `NOT_DETERMINED` before the user has answered the dialog.
  iOS 14+ reports the current status as soon as a delegate is assigned, and that was taken as the answer
  (measured on an iPhone 14 Pro Max, iOS 26.6.2: returned after 19 ms with the dialog still on screen, so
  `GrantHandler` showed a refusal the user had not given). It now waits for a determined status, and
  returns immediately only when Location Services are switched off system-wide, where no dialog can appear.
- `checkStatus()` no longer waits behind an open permission dialog for the same permission (same defect as
  the Android fix below).

### 🐛 Fixed (Android)

- `request()` no longer hangs for up to 5 minutes when the system refuses to start the permission
  dialog because the app has no visible Activity (`BAL_BLOCK`). It now returns the unchanged status
  after 10 s with an ERROR log. Call `request()` while an Activity is visible, or bind a `GrantLauncher`.
- `checkStatus()` no longer waits behind an open permission dialog for the same permission.
- A second denial reported by the dialog is now `DENIED_ALWAYS` instead of `DENIED`, ending the
  rationale loop.
- API < 33: `request(NOTIFICATION)` opens the app's notification settings and records the request
  (it was a silent no-op that left the status at `NOT_DETERMINED`).
- Batch `request(list)`: filters by manifest before recording a request, and skips Settings-only
  grants (`SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, API < 33 `NOTIFICATION`) instead of
  passing them to the runtime dialog. Request them individually.
- The launch guard no longer treats a dialog the user is still reading as stale after 60 s.
- All platforms: `GrantGroupHandler.onSettingsConfirmed()` never fired `onSettingsOpened` (it cleared
  `currentGrant` before reading it); it now does.
- **Koin (Android)**: `grantModule` no longer crashes with "ServiceFactory not initialized" when `ServiceManager`
  or `GrantAndServiceChecker` is resolved with only the documented setup (`androidContext` + `grantModule` +
  `grantPlatformModule`). The module now initialises `ServiceFactory` from the Koin `Context`.
- `LOCATION_ALWAYS`: the background (second) dialog now goes through the registered `GrantLauncher`, like the
  first, instead of always bypassing it via `GrantRequestActivity`.

---

## [2.6.0] - 2026-09-12

### ✨ Added

- **`AppGrant.USE_FULL_SCREEN_INTENT`** — the same special-app-access shape as
  `SCHEDULE_EXACT_ALARM`: a normal (install-time) permission through Android 13, turned into a
  special-access one on **Android 14 (API 34)** for apps that are not a default dialer or alarm
  app. `request()` opens the dedicated "Full screen notifications" settings screen — there is no
  `requestPermissions()` dialog for it — and an unresolved status reports `DENIED`, never
  `DENIED_ALWAYS`, since the toggle has no permanent-denial state. No-op (`GRANTED`) below API 34
  and on iOS, which has no separate authorization for it. `AppGrant` now covers 24 permissions.
- **`GrantHandler.autoRefreshOnForeground()`** — opt-in subscription to the platform's "app
  returned to foreground" signal that calls `refreshStatus()` automatically, so a permission
  changed from Settings while the app stayed alive is picked up without the host wiring a
  lifecycle observer to `onReturnFromSettings()` itself. Real only on iOS today
  (`UIApplicationDidBecomeActiveNotification`) — Android, `jvm`, and `js`/`wasmJs` log once and
  return an inert handle, since the highest-value case this closes (a grant changing behind a
  live process) is narrower on those platforms. Returns an `AutoCloseable`; closing it (or
  letting the owning `CoroutineScope` complete) unsubscribes.

### 🐛 Fixed

- **`AppGrant.STORAGE` reported DENIED/DENIED_ALWAYS instead of `PARTIAL_GRANTED` on Android 14+
  "Select photos".** `STORAGE.toAndroidGrants()` maps to the exact same `[IMAGES, VIDEO,
  USER_SELECTED]` set as `GALLERY` on API 34+ (they share one `when` branch), but the internal
  `isGalleryRead()` check that routes a USER_SELECTED-only grant to `PARTIAL_GRANTED` only
  listed `GALLERY`/`GALLERY_IMAGES_ONLY`/`GALLERY_VIDEO_ONLY` — `STORAGE` fell through to
  `classifyDenial()` instead, misclassifying a real partial grant as denied. Same defect class
  as the 2.3.0 gallery/location partial-access bugs. Found while auditing `STORAGE`'s docs (see
  below), confirmed with a failing-test repro before fixing. Regression tests added to
  `PlatformGrantDelegateGalleryFullAccessTest`.

### 📝 Documentation

- **Gallery re-selection (Android 14+).** Clarified that letting a user add more photos after
  `PARTIAL_GRANTED` needs no new API — [Android's own guidance](https://developer.android.com/about/versions/14/changes/partial-photo-video-access)
  is to call `request()`/`requestSuspend()` again for the same grant, which already works today
  since `toAndroidGrants()` includes `READ_MEDIA_VISUAL_USER_SELECTED`. (An earlier internal note
  referenced a `MediaStore.ACTION_USER_SELECT_IMAGES_FOR_APP` intent for this — that constant does
  not exist in the Android SDK, verified directly against the API 37.1 platform jar; corrected
  before any code was written against it.)
- **Two "why not covered" entries added**: biometrics (`BiometricPrompt`/`LocalAuthentication` —
  a one-shot credential check with no persistent grant state, not a `GrantStatus` shape at all)
  and screen recording (`MediaProjectionManager` — a one-shot `startActivityForResult` consent,
  same shape mismatch that already keeps Windows `ServiceManager`-only).
- **Corrected `AppGrant.STORAGE`'s KDoc and `GRANTS.md` entry** on both platforms: iOS was wrongly
  documented as a no-op that's always `GRANTED` (it isn't — see above, it needs
  `NSPhotoLibraryUsageDescription` and shows a real dialog); Android was documented as
  `READ_EXTERNAL_STORAGE`/`WRITE_EXTERNAL_STORAGE` only, missing the API 33+ `READ_MEDIA_*`
  behavior and wrongly implying write access is ever requested (`STORAGE` never requests write
  access on either platform). Both docs now state plainly that `STORAGE` is a legacy alias for
  `GALLERY` and point new code at `GALLERY` instead.
- **README**: documented `autoRefreshOnForeground()` (added earlier in this Unreleased section
  but previously had zero README presence).

### 🧪 Testing

- Pinned `AppForegroundSignal`'s "honest no-op" contract with an explicit
  `isSupported == false` test on Android, `jvm`, and browser (`webTest`, shared by `js`/`wasmJs`)
  — previously only implied by `GrantHandlerTest`'s cross-platform `autoRefreshOnForeground`
  tests, never asserted directly.
- **`grant-core-koin`**: added `GrantPlatformModuleAndroidTest` (Robolectric-backed, real
  `Context`), closing the 0%-covered `GrantPlatformModule_androidKt` gap called out in that
  module's `build.gradle.kts`. Line coverage rose from 50% (8/16, set at 2.5.0) to 87.5%
  (14/16); the Kover floor was raised from 50 to 87 to match.

### 📝 Notes

- Whole family bumps to 2.6.0 together (this project releases in lock-step) per `SUPPORT.md`'s
  "new permission, new API → minor" policy — see `CONTRIBUTING.md`'s Publishing section.

## [2.5.0] - 2026-09-05

### ✨ Added

- **`grant-testing` module** — official test doubles (`FakeGrantManager`, `FakeServiceManager`,
  `MultiGrantFakeManager`, `FakeGrantStore`), consolidated from seven near-duplicate `internal`
  copies previously living inside `grant-core`'s and five opt-in modules' own `commonTest`
  source sets. `explicitApi()`, ABI-locked, 80%+ real Kover coverage.
- **`grant-bom` module** — a Maven BOM (Gradle `java-platform`) pinning every published Kotlin
  module to a matching version via `constraints { api(project(...)) }`. `grant-desktop` is
  deliberately excluded (Gradle-published only, not on Maven Central).

### 📝 Notes

- Purely additive: no existing type, method, or behavior changed. The whole family bumps to
  2.5.0 together (this project releases in lock-step) per `SUPPORT.md`'s "new module → minor"
  policy — see `docs/MIGRATION_GUIDE.md`'s 2.4.0 → 2.5.0 section for the full rationale.

## [2.4.0] - 2026-09-05

### ✨ Added

- **`grant-core` now targets the browser** (`js { browser() }` + `wasmJs { browser() }`),
  through a real `navigator.permissions`/`getUserMedia`/`Notification.requestPermission`/
  `Geolocation` implementation shared by both targets via the `webMain` intermediate source
  set — never a stub. Only `CAMERA`, `MICROPHONE`, `LOCATION`, `NOTIFICATION` have a browser
  equivalent; every other `AppGrant` resolves to `GrantStatus.DENIED_ALWAYS` with a logged
  reason. `wasmJs` is included because Compose Multiplatform Web targets it, not the classic
  `js` backend. See `docs/MIGRATION_GUIDE.md` for the per-grant browser-API mapping.
- **`AppGrant.BLUETOOTH_SCAN` and `AppGrant.BLUETOOTH_CONNECT`** — Android 12 splits these by
  sensitivity (`BLUETOOTH_SCAN` is treated as location-capable, `BLUETOOTH_CONNECT` is not);
  `AppGrant.BLUETOOTH` is unchanged for apps that need both. iOS keeps one handler for all
  values — it has a single Bluetooth authorization. A `neverForLocation` advisory now warns
  once when `BLUETOOTH_SCAN` is requested without the manifest opt-out flag.
- **Multi-process detection and logging.** `GrantRequestActivity`'s fallback dialog host and its
  request-bridging state are per-process; a `request()` issued from a secondary process
  (`:miniapp`, `:webview`) now gets a logged, actionable warning pointing at `setLauncher()`
  instead of silently timing out after 5 minutes with the permission actually granted.
  Measured on a real Android 17 device: same tap, same result, only the caller's process
  differs — main resolves in 2.8s, secondary times out.
- **`AppGrant.APP_TRACKING`** (new opt-in `grant-tracking` module) — iOS App Tracking
  Transparency via `ATTrackingManager`, isolated the same way `grant-contacts`/`grant-calendar`/
  `grant-motion` isolate their frameworks. No-op reporting `GRANTED` on Android, which has no
  runtime gate for cross-app tracking (`AD_ID` is install-time). Logs a warning if requested
  while the app isn't foreground-active, since iOS spends the one-per-install ask silently in
  that case.

### 🐛 Fixed

- **`SCHEDULE_EXACT_ALARM` was a silent no-op on Android.** It is *special app access*, not a
  runtime permission — `requestPermissions()` can never grant it. `request()` now opens the
  Alarms & reminders screen, the platform's real flow. The no-longer-granted status is now
  `DENIED` rather than `DENIED_ALWAYS` (special app access has no permanent-denial state).
- **`SCHEDULE_EXACT_ALARM` fabricated `GRANTED` on iOS 26.** iOS 26 introduced AlarmKit, which is
  consent-gated — Grant previously reported `GRANTED` unconditionally, which was only correct
  through iOS 25. Apps declaring `NSAlarmKitUsageDescription` now get an honest `DENIED_ALWAYS`
  (AlarmKit is Swift-only; a custom handler can be registered via
  `IosPermissionHandlerRegistry` for a real answer). Apps that don't declare the key see no
  change.
- **iOS 17+ write-only calendar access misreported as denied.** An app declaring only
  `NSCalendarsWriteOnlyAccessUsageDescription` (the minimal-scope choice for an add-only app)
  saw `DENIED_ALWAYS` before EventKit was ever consulted. That key is now accepted.
- Android: an unowned `AtomicBoolean` launch guard let a request that lost a launch race free
  the winner's guard, allowing a second `GrantRequestActivity` to launch over a live system
  dialog; `SharedPreferencesGrantStore` moved its disk/binder I/O off the constructor and behind
  `by lazy` (with a public `warmUp()`), since it was previously running on the main thread from
  `Application.onCreate()`.

### ⚠️ Compatibility note (not breaking)

- **`AppGrant` enum ordinals shifted** — `BLUETOOTH_SCAN`/`BLUETOOTH_CONNECT` were inserted
  after `BLUETOOTH` rather than appended, shifting the ordinal of the 8 values below them by 2.
  Grant identifies permissions by `name`, never ordinal, so this affects nothing in normal use;
  it matters only if you persisted a raw ordinal or mix modules compiled against different Grant
  versions. See `docs/MIGRATION_GUIDE.md`.

### 📝 Also in this release

- `checkKotlinAbi`/`updateKotlinAbi` (KGP 2.4 built-in ABI validation) now covers 9 published
  modules (`grant-tracking` joined the original 8).
- CI (`ci.yml`, `ios.yml`, `code-quality.yml`) now gates every pull request into `main`, not
  just pushes to it.
- A macOS camera/microphone permission bridge for Compose Desktop apps (`grant-desktop`) was
  built and verified end-to-end on real hardware, but ships **unpublished** — it's Gradle-only
  and deliberately absent from the Maven Central bundle. See `ROADMAP.md`.

---

## [2.3.0] - 2026-07-10

### ⚠️ Breaking (grant-compose only)

- **`grant-compose` no longer publishes the `iosX64` target.** Compose Multiplatform 1.11
  stopped publishing `iosX64` artifacts, so the target can no longer resolve its compose
  dependencies. This affects only Intel-Mac-simulator consumers of `grant-compose`; **every
  other module (`grant-core`, `grant-core-koin`, `grant-contacts`, `grant-calendar`,
  `grant-motion`, `grant-bluetooth`, `grant-location-always`) keeps `iosX64`.** Apps needing
  `grant-compose` on an Intel-Mac simulator must stay on 2.2.3.

### ✨ Added

- **`AppGrant.LOCAL_NETWORK`** — Android 17 (API 37) introduced the `ACCESS_LOCAL_NETWORK`
  runtime permission (NEARBY_DEVICES group; enforcement is mandatory for apps targeting 37)
  for talking to LAN devices — smart home, casting receivers, printers. Below API 37 and on
  iOS the grant is a no-op (`GRANTED`); on iOS the OS prompts automatically on first LAN
  access when `NSLocalNetworkUsageDescription` is present. The Android mapping uses a string
  literal + numeric API check because compileSdk 36 predates the constant. Note: Robolectric
  does not support SDK 37 yet, so the API-37 mapping branch is documented as awaiting a
  Robolectric upgrade for unit-test coverage — but it IS device-verified end-to-end on a
  physical Pixel 6 Pro running Android 17: the demo's Local Network card launches the real
  NEARBY_DEVICES-group system dialog, and Allow lands as `ACCESS_LOCAL_NETWORK: granted=true`
  (dumpsys-confirmed) with the grant reporting GRANTED.
- **Android 17 Contact Picker guidance** — KDoc on `CONTACTS`/`READ_CONTACTS` now points
  read-only "pick a few contacts" flows to the new permission-free Contact Picker
  (`ContactsPickerSessionContract.ACTION_PICK_CONTACTS`, ephemeral session URI — no grant
  involved); Play policy is moving to reserve `READ_CONTACTS` for apps that cannot function
  without ongoing access.

### 🐛 Fixed

- **Approximate-only location misreported as denied.** `AppGrant.LOCATION` maps to
  `[ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION]` and full access requires both — but a
  user who picks "Approximate" in the OS dialog grants ONLY coarse. The app held usable
  (coarse) location while `checkStatus()` failed the all-granted check and the
  request-history fallback escalated to `DENIED_ALWAYS`. Same defect class as the gallery
  `USER_SELECTED` fix below; Android 17 makes the Precise/Approximate choice more prominent,
  so this state gets more common. Coarse-only now reports `PARTIAL_GRANTED`.
  Regression: 3-state classification tests, mutation-verified.

- **`requestSuspend()` suspended forever when no dialog host was attached**
  On a DENIED / DENIED_ALWAYS grant, the `StateBased` flow raises rationale / settings-guide
  dialog state and parks until the dialog host (`GrantDialog` or a custom renderer of
  `GrantHandler.state`) resumes it. When the app rendered no dialog for that handler — e.g. a
  headless `requestSuspend()` pre-check before a screen loads — nothing could ever resume the
  flow and the caller suspended **forever** (real-world case: it silently wedged a consuming
  app's gallery on its loading skeleton). `requestSuspend` now detects "parked on a dialog
  with no collector attached to `state`", clears the unrenderable dialog state (mirroring
  `onDismiss`, including the rationale memory), and completes with the current status. The
  callback-based `request()` flow is unchanged — raising dialog state without a live collector
  remains a supported pattern there. Regression: `RequestSuspendNoHostTest`.

- **Android 14+: fully-granted gallery misreported as `DENIED_ALWAYS`**
  `GALLERY.toAndroidGrants()` includes `READ_MEDIA_VISUAL_USER_SELECTED` on API 34+ so the
  system dialog offers "Select photos" — but `checkStatus()` also counted it when judging
  full access (`all { granted }`). The OS can grant `READ_MEDIA_IMAGES` + `READ_MEDIA_VIDEO`
  while leaving `USER_SELECTED` denied (ADB `pm grant`, MDM policy, permission auto-reset
  edge states); that fully-usable state failed the all-granted check, and with the grant
  already in the request history it escalated to `DENIED_ALWAYS`. Full access is now judged
  on the required permissions only (`toRequiredAndroidGrants()`); `USER_SELECTED` alone still
  reports `PARTIAL_GRANTED`. Regression: `PlatformGrantDelegateGalleryFullAccessTest`.

### 🔧 Toolchain

| Component | From | To |
|---|---|---|
| Kotlin | 2.1.0 | 2.4.0 |
| Compose Multiplatform | 1.9.3 | 1.11.1 |
| kotlinx-coroutines | 1.10.2 | 1.11.0 |
| Kover | 0.7.5 | 0.9.8 |
| atomicfu | 0.27.0 | 0.33.0 |
| kotlinx-datetime (transitive force-pin) | 0.6.0 | 0.8.0 |

- Kover config migrated to the 0.9 DSL. Note for future edits: report filters must live in
  `reports.total.filtersAppend { }` — the top-level `reports.filters { }` block does not
  affect `koverVerify`/`koverXmlReport` in 0.9.8 (verified empirically). The 85% line floor
  is unchanged; `GrantRequestActivity` (an OS-driven transparent Activity only exercisable
  by on-device instrumented tests, which Kover does not measure) is now explicitly excluded
  to keep the floor comparable with what 0.7 measured.
- The `compose.*` dependency accessors are deprecated by the Compose 1.11 Gradle plugin;
  they still resolve to the correct per-target artifacts and are `@Suppress`ed at each use
  site — full migration to direct coordinates is tracked separately.
- `grant-compose`'s old 85% kover rule was **removed, not migrated**: under 0.7 it never
  actually enforced anything (the module's single logic test measures 0.0% under 0.9's
  merged report — a real gate would have failed every release). A real floor returns once
  the dialogs get Robolectric compose tests. `grant-core`'s enforced 85% floor is unchanged.

### 🐛 Demo fixes

- Scenario 3 "Test Grant Denial Flow" was mis-wired to `requestGalleryGrant()` — the
  denial → rationale → settings walkthrough never actually ran. Now requests
  `READ_CONTACTS` as the card describes (verified on a Pixel 6 Pro: deny → rationale
  dialog → deny again → settings guide).
- The iOS demo project links against whichever framework directory the search path finds
  first; building for a physical device from the CLI needs
  `FRAMEWORK_SEARCH_PATHS=.../iosArm64/debugFramework` (the project lists the simulator
  path first).

---

## [2.2.3] - 2026-06-30

### 🐛 Fixed

- **Android: settings guide shown as rationale again after a permanent denial, within the same session ([#55](https://github.com/brewkits/Grant/issues/55) follow-up)**
  After a permission was permanently denied, dismissing the settings guide and requesting again re-showed the **rationale** dialog instead of the **settings** guide — but only in-session; an app restart behaved correctly. `checkStatus()` short-circuited on the in-memory status cache before consulting the OS-persisted `shouldShowRequestPermissionRationale()` flag, so the second (permanent) denial was masked by the first denial's cached `DENIED` and never became `DENIED_ALWAYS` until the cache was cleared on process death. The OS rationale flag is now consulted first — matching the `RawPermission` and `LOCATION_ALWAYS` branches — so the `DENIED → DENIED_ALWAYS` transition is detected immediately. Verified on a physical Pixel 6 Pro (Android 16); iOS (iPhone XS Max, iOS 18.7.9) is unaffected by design, since it reads the live OS status and has no rationale step.

---

## [2.2.2] - 2026-06-27

### 🐛 Fixed

- **Android permission request swallowed after app restart ([#55](https://github.com/brewkits/Grant/issues/55))**
  After denying a permission and restarting the app, the first request tap could silently do nothing instead of showing the rationale (soft denial) or the settings guide (permanent denial). Two root causes were fixed:
  - `checkStatus()` now consults the OS-persisted `shouldShowRequestPermissionRationale()` flag **before** the in-memory request history, so a *soft* denial is recovered after a restart.
  - The request history itself is now persisted on Android via the new **`SharedPreferencesGrantStore`** (file `grant_request_history`), so a *permanent* denial is recovered after a restart and correctly reported as `DENIED_ALWAYS` (routing to Settings) instead of `NOT_DETERMINED`.

### ⚠️ Behavior Change (Android)

- **`SharedPreferencesGrantStore` is now the default `GrantStore` on Android** (iOS remains `InMemoryGrantStore`). It persists **only** the immutable "has been requested" fact — never the permission status, which is always re-read from the OS — so there is no state desync. The backing file is excluded from backup and device-to-device transfer, so fresh installs start clean. Apps can opt back into the old behavior with `GrantFactory.create(context, store = InMemoryGrantStore())`. Verified on a physical Pixel 6 Pro (Android 16). See [GrantStore Architecture](docs/architecture/grant-store.md).

---

## [2.2.1] - 2026-06-25

### 🐛 Fixed

- **Android: system permission dialog never opened without a registered `GrantLauncher` ([#53](https://github.com/brewkits/Grant/issues/53))**
  When no launcher was registered (e.g. requesting from a ViewModel without wiring `rememberLauncherForActivityResult`), the request fell through to the transparent `GrantRequestActivity` fallback, which now opens the system dialog correctly.

---

## [2.2.0] - 2026-06-21

### ✨ iOS Framework Isolation (continued — [#45](https://github.com/brewkits/Grant/issues/45))

Two more frameworks moved out of `grant-core` into opt-in modules, so apps that don't use them are not flagged by Apple's static scanner for the corresponding `NSUsageDescription` keys:

- **`grant-bluetooth`** — `CoreBluetooth.framework` and the Bluetooth handler/delegate moved out of core; removes the `NSBluetoothAlwaysUsageDescription` requirement for apps that don't use Bluetooth.
- **`grant-location-always`** — the `requestAlwaysAuthorization` (background location) call path moved out of core; `grant-core` now invokes only `requestWhenInUseAuthorization`. Apps using only foreground location are no longer asked for `NSLocationAlwaysAndWhenInUseUsageDescription`.

Both follow the same transparent module-isolation approach as the v2.0.0 `grant-contacts` / `grant-calendar` / `grant-motion` split (an obfuscation-based alternative was rejected as App Store review circumvention).

---

## [2.1.0] - 2026-06-03

### ⚠️ Breaking Changes (Compose UI layer only)

- **`GrantDialog` / `GrantGroupDialog` / `GrantAndServiceDialog` — string params replaced by `GrantDialogStrings`**
  The six individual `String` parameters on each dialog composable (`rationaleTitle`, `rationaleConfirm`, `rationaleDismiss`, `settingsTitle`, `settingsConfirm`, `settingsDismiss`) have been replaced by a single `strings: GrantDialogStrings` parameter. See [Upgrading from Grant 2.0.0 to 2.1.0](docs/MIGRATION_GUIDE.md#upgrading-from-grant-200-to-210) for the one-time callsite update.

- **`IosPermissionHandler` renamed to `PermissionHandler`** *(iOS custom handler authors only)*
  The interface used to implement custom `RawPermission` handlers on iOS has been renamed from `IosPermissionHandler` to `PermissionHandler`. `IosPermissionHandlerRegistry` retains its name. Affects only apps that implemented their own handler classes — update the `implements` clause from `IosPermissionHandler` to `PermissionHandler`.

### ✨ New: `GrantEventListener` — Permission Funnel Analytics

Attach an optional listener to any handler to observe the full permission flow lifecycle. Zero overhead when not used (null by default).

```kotlin
val cameraGrant = GrantHandler(
    grantManager  = grantManager,
    grant         = AppGrant.CAMERA,
    scope         = viewModelScope,
    eventListener = object : GrantEventListener {
        override fun onRequested(grant: GrantPermission, status: GrantStatus) {
            analytics.track("perm_requested", mapOf("grant" to grant.identifier, "initial_status" to status.name))
        }
        override fun onGranted(grant: GrantPermission, status: GrantStatus) {
            analytics.track("perm_granted")
        }
        override fun onDenied(grant: GrantPermission, status: GrantStatus) {
            analytics.track("perm_denied", mapOf("permanent" to (status == GrantStatus.DENIED_ALWAYS)))
        }
        override fun onRationaleShown(grant: GrantPermission) { analytics.track("perm_rationale_shown") }
        override fun onSettingsGuideShown(grant: GrantPermission) { analytics.track("perm_settings_guide_shown") }
        override fun onSettingsOpened(grant: GrantPermission) { analytics.track("perm_settings_opened") }
    }
)
```

All six callbacks have default no-op bodies — implement only what you need. `GrantGroupHandler` and `GrantAndServiceHandler` also accept `eventListener`.

### ✨ New: `GrantDialogStrings` — i18n via CompositionLocal

Replace per-callsite string overrides with a single app-level provider. The library now ships English as a last-resort fallback only; translation is the host app's responsibility.

```kotlin
// Set once in your app theme / root composable
GrantDialogStringsProvider(
    GrantDialogStrings(
        rationaleTitle   = stringResource(R.string.grant_rationale_title),
        rationaleConfirm = stringResource(R.string.grant_ok),
        rationaleDismiss = stringResource(R.string.grant_cancel),
        settingsTitle    = stringResource(R.string.grant_settings_title),
        settingsConfirm  = stringResource(R.string.grant_open_settings),
        settingsDismiss  = stringResource(R.string.grant_cancel),
        // Body fallbacks — shown when caller omits rationaleMessage / settingsMessage
        rationaleMessage = stringResource(R.string.grant_rationale_body),
        settingsMessage  = stringResource(R.string.grant_settings_body),
    )
) {
    MyAppContent()
}

// Every GrantDialog() below this point picks up the strings above — zero boilerplate.
GrantDialog(handler = viewModel.cameraGrant)
```

### 🐛 Bug Fixes

- **Issue #41 — Double-denial dead-end (Android)**: After denying a permission twice, the rationale dialog's "Continue" button appeared to do nothing. The OS returns `DENIED` (not `DENIED_ALWAYS`) when re-requesting a blocked permission. Both `GrantHandler` and `GrantGroupHandler` now escalate to the settings guide when the OS returns `DENIED` after a rationale has already been shown. `GrantGroupHandler` no longer loops the rationale infinitely. ([regression test](grant-core/src/commonTest/kotlin/dev/brewkits/grant/regression/Issue41DoubleDenialSettingsTest.kt))

- **Issue #33 follow-up — `LOCATION_ALWAYS` PARTIAL stuck on `refreshStatus`**: `GrantDialog` calls `refreshStatus()` on every `ON_RESUME`. For `LOCATION_ALWAYS`, after the user granted foreground but denied background, returning to the app caused `refreshStatus()` to treat `PARTIAL_GRANTED` as success and fire `onGranted` — a false positive. `PARTIAL_GRANTED` is now correctly treated as unsatisfied for permissions that require a background upgrade. ([regression test](grant-core/src/commonTest/kotlin/dev/brewkits/grant/regression/Issue33RefreshStatusPartialTest.kt))

- **iOS — `requestWithCustomUi` missing events**: The custom-UI flow was not emitting `GrantEventListener` events (`onGranted`, `onDenied`, `onRationaleShown`, `onSettingsGuideShown`). Also fixed missing `resetState()` and `hasShownRationaleDialog = false` in the `GRANTED`/`PARTIAL_GRANTED` branches, and removed a spurious `refreshStatus()` call after re-requesting through the custom-UI rationale path.

- **iOS — rationale skipped for `GrantGroupHandler` on iOS**: `GrantGroupHandler` was showing its app-level rationale on all platforms, inconsistent with `GrantHandler` which already gates rationale on `PlatformConfig.isRationaleSupported`. Group handler now routes directly to the settings guide on iOS.

- **iOS — spurious `requestWhenInUseAuthorization()` before `requestAlwaysAuthorization()`**: On iOS 15+, calling `requestAlwaysAuthorization()` directly shows the correct dialog. The prior pre-call to `requestWhenInUseAuthorization()` was synchronous but resolved asynchronously, causing the Always dialog to fire before the WhenInUse dialog closed — resulting in flicker or instant-dismiss on older devices.

- **iOS Contacts — `CNAuthorizationStatusLimited` magic literal**: The iOS 18 Contacts partial access status was matched with the magic literal `4L`. Replaced with the proper named constant `CNAuthorizationStatusLimited` (available in Kotlin/Native interop since iOS 18.0).

### ♻️ Internal Refactoring

- **Unified state machine**: `handleStatus()` and `handleStatusWithCustomUi()` (~200 lines of duplicated logic) merged into a single `handleStatus(status, ui: UiStrategy)` via a `sealed class UiStrategy`. Future bug fixes apply once, benefit both Compose-state and custom-UI paths. This was the source of Issues #29, #33, and #41 — each required a manual mirror fix.

- **`IosPermissionHandler` → `PermissionHandler`**: The `Ios` prefix is redundant in `iosMain` source sets per KMP convention. Renamed across all 14 handler files. `IosPermissionHandlerRegistry` keeps its name (public API used by optional modules).

### ✅ Test Suite

- 610 Android / 578 iOS tests, 0 failures across all 6 modules.
- New: `GrantEventListenerTest` (15 tests covering all 6 events × 2 handlers × platform variants).
- New: `Issue41DoubleDenialSettingsTest`, `Issue33RefreshStatusPartialTest`.
- New: iOS `request()` withTimeout tests for `LOCATION_ALWAYS`, `GALLERY_IMAGES_ONLY`, `GALLERY_VIDEO_ONLY`, `BLUETOOTH_ADVERTISE`, `NEARBY_WIFI_DEVICES`.

---

## [2.0.0] - 2026-05-14

### ⚠️ Breaking Changes (iOS only)

- **iOS framework isolation** — `Contacts.framework`, `EventKit.framework`, and `CoreMotion.framework` are now opt-in modules. Apps that request these permissions on iOS must add the corresponding Gradle artifact and call `initialize()` once at startup. Android is completely unaffected.

### New Modules

| Artifact | iOS Framework | Initialize |
|---|---|---|
| `dev.brewkits:grant-contacts:2.0.0` | `Contacts.framework` | `GrantContacts.initialize()` |
| `dev.brewkits:grant-calendar:2.0.0` | `EventKit.framework` | `GrantCalendar.initialize()` |
| `dev.brewkits:grant-motion:2.0.0` | `CoreMotion.framework` | `GrantMotion.initialize()` |

### Why This Change

Apple's App Store static scanner rejects apps that link frameworks without declaring the corresponding `NSUsageDescription` keys in `Info.plist`. When `grant-core` directly imported `CNContactStore`, `EKEventStore`, and `CMMotionActivityManager`, those symbols appeared in every app's binary — even apps that never requested those permissions. The only correct fix is to move each framework's import to a separate Gradle module.

### Migration from 1.x

See [Upgrading from Grant 1.x to 2.0.0](docs/MIGRATION_GUIDE.md#upgrading-from-grant-1x-to-200) in the migration guide.

---

## [1.4.2] - 2026-05-14

### 🐛 Critical Bug Fixes

- **`AndroidGrantLauncher` — Callback Never Invoked (Root Cause of Issue #33)**: The `launch()` method was silently discarding the `onResult` callback passed by `PlatformGrantDelegate`. The `ActivityResultLauncher` inside was registered with a fixed callback at construction time via `from()`, meaning the per-call `onResult` that drives `deferred.complete()` was never called. Every `request()` on Android would hang for the full 5-minute timeout. Fixed by replacing the broken constructor-capture pattern with a `@Volatile pendingCallback` that is set in `launch()` and consumed by the registered `ActivityResultLauncher` callback.

- **`BindGrantsController` No-Op on Android (Demo/Consumer Wiring Broken)**: The Android `actual` implementation of `BindGrantsController` was an empty no-op, meaning `PlatformGrantDelegate.setLauncher()` was never called. Every `request()` in the demo app returned `DENIED` immediately (the explicit early-return guard when `launcher == null`). Fixed by implementing `BindGrantsController` with `rememberLauncherForActivityResult` and `SideEffect` to register and wire the `ActivityResultLauncher` into `GrantManager` on every composition, including after Activity recreation.

- **`ReentrantMutex` Context Key Collision on iOS**: Fixed a bug where nested locks from different `ReentrantMutex` instances overwrote each other's coroutine context keys, causing silent deadlocks in concurrent batch `request()` calls on iOS.

### 🛠️ Architecture & API

- **`GrantLauncher` Interface**: Introduced as the abstraction between `PlatformGrantDelegate` and the Activity Result API. Allows consumers to wire their own launcher without coupling to a specific Activity lifecycle.

- **`AndroidGrantLauncher`**: New public class implementing `GrantLauncher`. Created via `AndroidGrantLauncher.from(activity)` or `from(fragment)`. Handles the mutable-callback bridge between the Kotlin coroutine `deferred` and the Android `ActivityResultLauncher`.

- **`LOCATION_ALWAYS` Two-Step Flow Integrity**: The step-1 (foreground) / step-2 (background) separation introduced in v1.4.2 is now end-to-end functional. Step 1 uses `GrantLauncher` (now correctly wired); step 2 continues to use `GrantRequestActivity` directly, which is correct since background location on Android 11+ requires a separate transparent-Activity launch to avoid overlapping system dialogs.

### ✅ Verified on Device

Full `LOCATION_ALWAYS` flow tested end-to-end on Pixel 6 Pro (Android 16):
1. Request `LOCATION_ALWAYS` from `NOT_DETERMINED` → system foreground dialog appears
2. Grant "While using the app" → library detects `PARTIAL_GRANTED`, auto-triggers step 2
3. `GrantRequestActivity` opens Android Location Settings
4. Select "Allow all the time" → Back → app receives `GRANTED`

No timeout, no crash, no `DENIED` short-circuit.

### 🧹 Code Quality

- Removed all `// FIX N:` labels and temporary work-in-progress comments from production source
- Removed Vietnamese-language inline comments
- Removed stale `// Simplified demo app while we fix the grant implementation` comment from `DemoApp.kt`
- Removed unused `requestIssue33LocationAlways()` / `issue33Result` dead code from demo `GrantDemoViewModel`
- Cleaned version-tagged `// v1.2.0 new` inline comment from `GrantDemoScreen`
- Updated `GrantsBinder.kt` KDoc to accurately describe Android behavior

### 🧪 Test Suite

- Updated `PlatformGrantDelegateStatusTest` to advance `ShadowSystemClock` by 1001ms to correctly account for the 1000ms status cache TTL
- Fixed `Issue33HotfixDuplicateRequestTest` to inject a `GrantLauncher` mock that correctly calls `onResult`, matching the refactored architecture
- Updated `IosGrantDelegateTest` to validate the full `GrantStatus` enum including `BUSY`
- Added `ReentrantMutexTest` covering reentrant locking, non-reentrant behaviour, and concurrent access

---

## [1.4.2] - 2026-05-13

### 🐛 Critical Bug Fixes
- **LOCATION_ALWAYS Timeout (Final Fix)**: Completely resolved the 60-second timeout on Android 11+ by addressing a race condition where sequential background requests launched before the previous Activity fully closed.
- **State Integrity**: Re-engineered `GrantRequestActivity` to reset internal state in `finishAndCleanup()` instead of `onDestroy()`, ensuring immediate availability for subsequent requests.
- **Fail-safe Recovery**: Implemented a 10-second automatic reset for internal permission locks to prevent permanent deadlocks if an Activity is killed unexpectedly.
- **Partial Upgrade Logic**: Fixed `GrantHandler` and `GrantAndServiceHandler` to correctly attempt an OS-level request when a permission is in `PARTIAL_GRANTED` status, instead of jumping prematurely to the Settings guide.

### 🛠️ Stability & Performance
- **Android 15 Optimizations**: Disabled redundant Activity animations during the 2-step location flow to improve speed and reliability.
- **Concurrent Request Guard**: Added strict mutex-based serialization for all native request calls to prevent UI spam and activity leakage.

## [1.4.1] - 2026-05-12

### 🐛 Bug Fixes
- **LOCATION_ALWAYS Flow**: Initial mitigation for a regression introduced in 1.4.0 where duplicate background location requests could cause timeouts. (Full resolution in v1.4.2).

---

## [1.4.0] - 2026-05-09

### 🚀 Enterprise Hardening & Extensibility
- **Process Death Recovery**: `GrantRequestActivity` now integrates `SavedStateHandle` to preserve active permission requests if the Android OS kills the app in the background.
- **Activity Launch Guard**: Prevents multiple overlapping `GrantRequestActivity` instances during rapid concurrent calls.
- **Robust Locking Strategy**: Introduced a custom `ReentrantMutex` across iOS and Android delegates to resolve edge-case deadlocks globally.
- **IosPermissionHandlerRegistry**: Developers can now register custom implementations for `RawPermission` on iOS, eliminating "Not Implemented" limitations.

### ✨ New APIs & Features
- **Core APIs**: Introduced `requestSuspend()` and `requestFlow()` to provide non-callback alternatives perfectly tailored for modern Kotlin Coroutines.
- **GrantFlow DSL**: A new builder DSL (`grantFlow { ... }`) allows you to fluently orchestrate complex, multi-step sequential permission flows.
- **NEARBY_WIFI_DEVICES**: Full support for Android 13+ nearby Wi-Fi hardware permissions.
- **iOS Location Precision**: Added support for `NSLocationTemporaryFullAccuracyUsageDescriptionKey` via `LocationTemporaryFullAccuracyHandler`.
- **Material 3 Dialogs**: Upgraded `GrantRationaleDialog` and `GrantSettingsDialog` in `grant-compose` to use the new Compose Multiplatform `BasicAlertDialog`, adhering strictly to Material 3 design guidelines.

### 🛠️ Performance & Quality
- **Parallel Status Checks**: `GrantAndServiceChecker` and handlers now check OS permissions and hardware services concurrently using `async`/`awaitAll`, minimizing UI latency.
- **SPM Support**: Added a `Package.swift` configuration to support distributing the library via Swift Package Manager.
- **Expanded Documentation**: New recipes added for Android 16 Photo Picker, `UsbManager`, and iOS 18 Limited Contacts (`CNContactPickerViewController`).
- **Testing**: Raised Kover minimum coverage threshold to 85% and added new Robolectric suites for Android 10 `LOCATION_ALWAYS` 2-step flows.

## [1.3.1] - 2026-05-05

### 🛡️ Critical Bug Fix: iOS Deadlock
- **iOS Mutex Re-entrancy Fix**: Resolved a critical deadlock in `PlatformGrantDelegate.ios.kt` where calling `request()` would hang indefinitely. This occurred because `requestInternal()` incorrectly called the public `checkStatus()` (which acquires a per-permission Mutex) while the same Mutex was already held by the parent `request()` call.
- **Regression Safety**: Added `Issue29IosMutexDeadlockTest` to ensure this class of deadlock is automatically detected in the future using `withTimeout` guards.

## [1.3.0] - 2026-04-29

### 🚀 Major Architectural Shift: Koin Decoupling
- **`grant-core-koin` Module**: To resolve critical Kotlin/Native linker issues, all Koin-related code has been extracted into a dedicated artifact.
- **Pure Core**: `grant-core` is now 100% free of Koin dependencies, ensuring a zero-overhead experience for developers using other DI frameworks (Hilt, Dagger) or manual injection.
- **iOS Linker Fix**: Resolved a `NullPointerException` during iOS framework linking caused by `compileOnly` Koin dependencies in previous versions.

### ✨ New Features: HealthCheck Support
- **Health Services Monitoring**: Added `ServiceType.HEALTH` for monitoring system-level health data availability.
- **Android Health Connect**: Intelligent detection of Health Connect availability via intent resolution.
- **Apple HealthKit**: Seamless integration with `HKHealthStore.isHealthDataAvailable()`.

### 🛡️ Production Hardening (QA & Senior Review)
- **iOS Status Cache Thread-Safety**: Fixed a potential TOCTOU (Time-Of-Check to Time-Of-Use) race condition in `PlatformGrantDelegate` by implementing per-permission mutex locking.
- **iOS App Extension Safety**: Refactored `PlatformServiceDelegate` to use KVC reflection when accessing `UIApplication.sharedApplication`, preventing crashes and build errors in App Extensions (Widgets, Share Extensions).
- **Test Suite Optimization**: Reached **430+ automated tests** with 100% pass rate across Android and iOS Simulator.
- **Sample App Overhaul**: Updated the Demo application to showcase the latest unified `GrantAndServiceHandler` pattern.

---

## [1.2.1] - 2026-04-10
... rest of changelog ...
