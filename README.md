<div align="center">

<img src="assets/logo.svg" height="108" alt="Grant logo" />

# Grant

**Type-safe, ViewModel-first permission management for Kotlin Multiplatform — Android, iOS & Web (JS / Wasm)**

*Zero Activity/Fragment bindings · Process-death recovery · iOS `Info.plist` crash guard · Opt-in iOS framework isolation*

[![Maven Central](https://img.shields.io/maven-central/v/dev.brewkits/grant-core?style=flat-square&color=4F46E5&label=Maven%20Central)](https://central.sonatype.com/artifact/dev.brewkits/grant-core)
[![CI](https://img.shields.io/github/actions/workflow/status/brewkits/Grant/ci.yml?branch=main&style=flat-square&label=CI)](https://github.com/brewkits/Grant/actions/workflows/ci.yml)
[![CodeQL](https://img.shields.io/github/actions/workflow/status/brewkits/Grant/codeql.yml?branch=main&style=flat-square&label=CodeQL)](https://github.com/brewkits/Grant/security/code-scanning)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.x-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Platforms](https://img.shields.io/badge/Platforms-Android%20%7C%20iOS%20%7C%20JS%20%7C%20Wasm-1F2937?style=flat-square)](https://kotlinlang.org/docs/multiplatform.html)
[![License](https://img.shields.io/badge/License-Apache%202.0-2563EB?style=flat-square)](LICENSE)

[Installation](#installation) &nbsp;·&nbsp; [Usage](#usage) &nbsp;·&nbsp; [Why Grant?](#why-grant) &nbsp;·&nbsp; [API Reference](https://brewkits.dev/Grant/) &nbsp;·&nbsp; [Documentation](docs/README.md) &nbsp;·&nbsp; [Demo App](docs/demo/DEMO_GUIDE.md)

</div>

---

Grant handles the permission edge cases that simple wrappers miss: silent deadlocks, Android process death, iOS `Info.plist` crashes, partial media/location access, and hardware service state. The API is logic-first — request permissions from a ViewModel or repository with no Activity, Fragment, or lifecycle binding.

```kotlin
class CameraViewModel(grantManager: GrantManager) : ViewModel() {
    val cameraGrant = GrantHandler(grantManager, AppGrant.CAMERA, viewModelScope)

    fun onCaptureClick() = viewModelScope.launch {
        if (cameraGrant.requestSuspend() == GrantStatus.GRANTED) {
            cameraEngine.start()
        }
    }
}
```

```kotlin
@Composable
fun CameraScreen(viewModel: CameraViewModel) {
    GrantDialog(handler = viewModel.cameraGrant)   // renders rationale / settings-guide dialogs (Material 3)

    Button(onClick = viewModel::onCaptureClick) { Text("Start camera") }
}
```

**Requirements:** Android 8.0+ (API 26) · iOS 13+ · a browser with `navigator.permissions`
(`grant-core` only — Compose Multiplatform Web or Kotlin/JS) · Kotlin 2.x · JVM 17

## Features

- **Logic-first API** — works in ViewModels, repositories, or composables. No Activity or Fragment references, no lifecycle binding.
- **Adds no permissions to your app** — `grant-core` declares zero `<uses-permission>` entries, so nothing appears on your Play listing that you did not ask for. The Android counterpart to the iOS framework isolation below.
- **iOS framework isolation** — every permission backed by a privacy-sensitive iOS framework lives in an opt-in module: Location, Gallery, Camera/Microphone, Contacts, Calendar, Motion, Bluetooth, background location, and App Tracking Transparency. Leave a module out and its framework is never linked, so Apple's static scanner never demands that module's `NSUsageDescription` key. As of 3.0.0 this includes `CoreLocation`, `Photos` and `AVFoundation`, which were built into `grant-core` until then ([#91](https://github.com/brewkits/Grant/issues/91)). CI checks it on every PR by inspecting real release binaries.
- **iOS crash guard** — validates `Info.plist` keys before requesting, turning the classic `SIGABRT` production crash into a clear error.
- **Android process-death recovery** — a request in flight survives system-initiated process death via `SavedStateHandle`, with no timeouts.
- **Deadlock-free by construction** — reentrant locking plus a `withTimeout` test policy that converts silent deadlocks into failing tests.
- **24 built-in permissions** — Camera, Gallery (incl. Android 14 partial access and a save-only mode that never prompts), Location (incl. "Approximate"-only), Bluetooth, Local Network (Android 17), App Tracking Transparency (iOS), Full-Screen Intent (Android 14+), and more — plus `RawPermission` for anything the library doesn't ship yet.
- **Browser target** (`grant-core` only) — real `navigator.permissions`/`getUserMedia`/`Notification`/`Geolocation` checks for Camera, Microphone, Location, and Notification on `js` and `wasmJs`, the latter specifically for Compose Multiplatform Web. Every other grant honestly reports unsupported rather than a fabricated `GRANTED`.
- **Permission groups as one unit** — `GrantGroupHandler` requests several permissions in a single batch, drives one `StateFlow` for the whole group, and fires `onAllGranted` only when every one is satisfied.
- **Funnel analytics** — attach an optional `GrantEventListener` to any handler and observe every stage: requested, granted, denied, rationale shown, settings guide shown, settings opened.
- **Settings guide that lands on the right screen** — `openSettings(grant)`, which `GrantHandler`'s settings guide calls, opens the screen that holds the grant's toggle: the app's notification settings for a denied notification permission, Alarms & reminders for exact alarms and Full screen notifications on Android, and the Camera or Microphone privacy page on macOS and Windows. Everything else opens the app's own settings page.
- **Service-state checks** — one call answers both "is the permission granted?" and "is GPS/Bluetooth actually on?".
- **Material 3 dialogs** — optional `grant-compose` module renders the rationale and settings-guide flow out of the box.
- **Heavily tested** — 2,100+ test executions across Android and iOS targets on every build, including concurrency-stress, regression, and process-death suites.

## Installation

Grant is published to Maven Central. Add the core module, plus only the optional modules you use.
A [BOM](#versioning-with-the-bom) keeps every module's version in sync without retyping it:

```kotlin
// shared/build.gradle.kts
kotlin {
    sourceSets {
        commonMain.dependencies {
            // 3.0.x is on Maven Central. On 2.x, drop the grant-location / grant-gallery /
            // grant-camera lines (those were in grant-core).
            implementation(platform("dev.brewkits:grant-bom:3.0.2")) // pins every dev.brewkits:grant-* line below
            implementation("dev.brewkits:grant-core")

            // Optional
            implementation("dev.brewkits:grant-compose")          // Compose dialogs (Material 3)
            implementation("dev.brewkits:grant-core-koin")        // Koin DI integration

            // Optional per-permission modules. Omitting a module means its iOS
            // framework is never linked — no phantom NSUsageDescription keys.
            // The first three were part of grant-core until 3.0.0 (see the Migration Guide).
            implementation("dev.brewkits:grant-location")         // Location, when in use (iOS CoreLocation)
            implementation("dev.brewkits:grant-gallery")          // Gallery / Storage (iOS Photos)
            implementation("dev.brewkits:grant-camera")           // Camera + Microphone (iOS AVFoundation)
            implementation("dev.brewkits:grant-contacts")         // Contacts (iOS CNContactStore)
            implementation("dev.brewkits:grant-calendar")         // Calendar (iOS EventKit)
            implementation("dev.brewkits:grant-motion")           // Motion (iOS CoreMotion)
            implementation("dev.brewkits:grant-bluetooth")        // Bluetooth (iOS CoreBluetooth)
            implementation("dev.brewkits:grant-location-always")  // Background "always" location (iOS)
        }

        commonTest.dependencies {
            implementation("dev.brewkits:grant-testing") // FakeGrantManager and friends — see Testing below
        }
    }
}
```

No BOM? Every artifact above also resolves with an explicit version, e.g.
`implementation("dev.brewkits:grant-core:3.0.2")`.

**Android** needs no setup: Grant ships a self-contained transparent Activity, so `request()` opens the system dialog from anywhere. Prefer your own `ActivityResultLauncher`? Register it once with `grantManager.setLauncher(...)` and Grant uses it instead.

**iOS** needs one call per optional module at app startup, from Swift or from your shared Kotlin
code (`GrantCamera.initialize()` etc. are no-ops on the other platforms):

```swift
// AppDelegate / @main entry point
GrantLocation.shared.initialize()        // if you added grant-location
GrantGallery.shared.initialize()         // if you added grant-gallery
GrantCamera.shared.initialize()          // if you added grant-camera
GrantContacts.shared.initialize()        // if you added grant-contacts
GrantCalendar.shared.initialize()        // if you added grant-calendar
GrantMotion.shared.initialize()          // if you added grant-motion
GrantBluetooth.shared.initialize()       // if you added grant-bluetooth
GrantLocationAlways.shared.initialize()  // if you added grant-location-always
```

> [!WARNING]
> **3.0.0 — Location, Gallery and Camera/Microphone moved out of `grant-core` on iOS.** Add
> `grant-location`, `grant-gallery` and/or `grant-camera` and call their `initialize()`. Without
> them, those permissions report `DENIED_ALWAYS` in release builds, and a debug build stops with an
> `AssertionError` naming the module to add. Android and the browser need no change. See the
> [Migration Guide](docs/MIGRATION_GUIDE.md#upgrading-from-grant-2x-to-300).

> [!WARNING]
> **2.3.0 — `grant-compose` no longer ships an `iosX64` target.** Compose Multiplatform 1.11 stopped publishing iosX64 artifacts. All other modules keep iosX64; Intel-Mac-simulator consumers of `grant-compose` should stay on 2.2.3. Details in the [Migration Guide](docs/MIGRATION_GUIDE.md).

> [!NOTE]
> **Migrating from v1.x?** Contacts, Calendar, Motion, Bluetooth, and background location are now opt-in modules: add the artifact and call `initialize()` on iOS. Android needs no code changes. Projects that also target Web/Desktop should isolate mobile-only Grant modules behind a `mobileMain` source set — see [Dependency Management](docs/DEPENDENCY_MANAGEMENT.md#desktop-and-web-projects).

### Desktop and Web projects

`grant-desktop` is published to Maven Central from **3.0.0** (which absorbs the planned 2.7.0) and is
included in the 3.0.0 BOM, as a preview. `grant-desktop:2.6.0` was never published. See the
[Desktop preview guide](grant-desktop/README.md).
Native permission requests support camera and microphone on **macOS Apple Silicon**.
The preview also adds **Windows x64 privacy status checks and Settings navigation**; these
are separate from native permission requests. [Linux roadmap](docs/LINUX_ROADMAP.md).

`grant-core` and `grant-testing` have published JVM and browser variants. On JVM,
`grant-core` alone returns `DENIED_ALWAYS` for permissions without a registered desktop
handler; it does not display native permission prompts. `grant-compose`, `grant-core-koin`,
and the optional permission modules currently target Android/iOS only.

For mixed mobile/Desktop/Web projects, keep mobile-only dependencies in `mobileMain`.
See [Desktop/Web dependency setup](docs/DEPENDENCY_MANAGEMENT.md#desktop-and-web-projects)
for a complete source-set example and the experimental macOS development path.

### Versioning with the BOM

`grant-bom` is a Maven BOM (a Gradle `java-platform`, not a code module) that pins every other
published `dev.brewkits:grant-*` artifact to the same version (`grant-desktop` is included from 3.0.0; it was excluded in 2.6.0). Add it once with `platform(...)` and every
other Grant dependency in the same source set can drop its version string — one line to bump
instead of nine, and no risk of accidentally mixing `grant-core:2.4.0` with `grant-tracking:2.3.0`
in the same build (`AppGrant`'s enum ordinals are inlined at compile time, so a version mismatch
across modules is exactly the kind of thing worth ruling out mechanically — see the
[Migration Guide](docs/MIGRATION_GUIDE.md#compatibility-note-enum-ordinals-shifted)).

### Testing

`grant-testing` ships the fakes Grant's own test suite uses internally — `FakeGrantManager`,
`FakeServiceManager`, `MultiGrantFakeManager`, and `FakeGrantStore` — as a `testImplementation`
artifact, so testing code that depends on `GrantManager`/`ServiceManager` doesn't require writing
a hand-rolled fake first:

```kotlin
class CameraViewModelTest {
    @Test
    fun `starts the camera once granted`() = runTest {
        val manager = FakeGrantManager(mockStatus = GrantStatus.NOT_DETERMINED)
        manager.configure(AppGrant.CAMERA, status = GrantStatus.GRANTED)

        val viewModel = CameraViewModel(manager)
        viewModel.onCaptureClick()

        assertTrue(manager.requestedGrants.contains(AppGrant.CAMERA))
    }
}
```

Every call is recorded (`requestedGrants`, `checkStatusCalls`, `openSettingsCalled`,
`capturedLauncher`), and `shouldThrow`/`simulatedDelayMs` let a test exercise error and latency
paths without touching a real platform API.

## Usage

### Request a permission

`GrantHandler` runs the full state machine for one permission — request, rationale, permanent denial, settings guide — and exposes it as a `StateFlow` your UI can render:

```kotlin
class CameraViewModel(grantManager: GrantManager) : ViewModel() {
    val cameraGrant = GrantHandler(
        grantManager = grantManager,
        grant = AppGrant.CAMERA,
        scope = viewModelScope,
    )

    // Suspend until the flow resolves…
    suspend fun startCapture() {
        if (cameraGrant.requestSuspend() == GrantStatus.GRANTED) cameraEngine.start()
    }

    // …or consume it reactively.
    val captureFlow = cameraGrant.requestFlow()
        .filter { it == GrantStatus.GRANTED }
        .onEach { cameraEngine.start() }
}
```

### Request several permissions as one unit

A feature that needs more than one permission — a video call needs Camera **and** Microphone — should not
ask twice and should not half-succeed. `GrantGroupHandler` batches the system prompts into one pass, then
walks any refusals individually to show the right rationale or settings guide. `onAllGranted` runs only when
every permission in the group is satisfied:

```kotlin
class CallViewModel(grantManager: GrantManager) : ViewModel() {
    val callGrants = GrantGroupHandler(
        grantManager = grantManager,
        grants = listOf(AppGrant.CAMERA, AppGrant.MICROPHONE),
        scope = viewModelScope,
    )

    fun onJoinCall() {
        callGrants.request(
            rationaleMessages = mapOf(
                AppGrant.CAMERA     to "Your camera is needed so others can see you.",
                AppGrant.MICROPHONE to "Your microphone is needed so others can hear you.",
            )
        ) {
            // Runs only when BOTH are granted.
            callEngine.join()
        }
    }
}
```

`callGrants.state` is a single `StateFlow<GrantGroupUiState>` for the whole group, and `GrantGroupDialog(callGrants)`
renders it. Per-permission results stay available through `callGrants.statuses`.

### Track the permission funnel

Every handler takes an optional `GrantEventListener`. Each method has a default empty implementation, so
override only the stages you measure — useful for finding where users actually drop off:

```kotlin
val cameraGrant = GrantHandler(
    grantManager = grantManager,
    grant = AppGrant.CAMERA,
    scope = viewModelScope,
    eventListener = object : GrantEventListener {
        override fun onRationaleShown(grant: GrantPermission) {
            analytics.track("permission_rationale_shown", grant.toString())
        }

        override fun onDenied(grant: GrantPermission, status: GrantStatus) {
            // status distinguishes DENIED from DENIED_ALWAYS
            analytics.track("permission_denied", grant.toString(), status.toString())
        }

        override fun onSettingsOpened(grant: GrantPermission) {
            analytics.track("permission_settings_opened", grant.toString())
        }
    },
)
```

### Chain sequential permissions

```kotlin
val scanFlow = grantFlow {
    val btStatus = bluetoothHandler.requestSuspend()
    if (btStatus == GrantStatus.GRANTED) {
        locationHandler.requestSuspend()   // needed for BLE scanning on some Android versions
    }
}
```

### Check permission and hardware together

A granted location permission is useless with GPS turned off. `GrantAndServiceChecker` answers both questions in one call:

```kotlin
fun startTracking() {
    viewModelScope.launch {
        when (checker.checkLocationReady()) {
            is LocationReadyStatus.Ready           -> sensor.start()
            is LocationReadyStatus.ServiceDisabled -> uiState.showEnableGps()
            is LocationReadyStatus.GrantDenied     -> requestPermission()
            is LocationReadyStatus.BothRequired    -> uiState.showBothPrompts()
        }
    }
}
```

### Catch grants changed from Settings (iOS)

A user can leave your app running in the background, flip a permission in Settings, and come
back — a `GrantHandler` constructed before that trip goes stale with no signal to catch it.
`autoRefreshOnForeground()` subscribes to the real foreground signal where one exists (iOS's
`UIApplicationDidBecomeActiveNotification`) and calls `refreshStatus()` for you on every
transition:

```kotlin
class CameraViewModel(grantManager: GrantManager, scope: CoroutineScope) {
    val cameraGrant = GrantHandler(grantManager, AppGrant.CAMERA, scope)
    private val foregroundHandle = cameraGrant.autoRefreshOnForeground()

    override fun onCleared() {
        foregroundHandle.close() // also closes automatically when `scope`'s Job completes
    }
}
```

Android, `jvm`, and browser have no equivalent OS-wide signal today, so the call is a documented
no-op there (logged once, not silently swallowed) — call `refreshStatus()` or
`onReturnFromSettings()` yourself from whatever lifecycle hook your platform offers instead.

## Why Grant?

Most KMP permission libraries are thin wrappers around the native APIs. Grant is built around the failure modes those wrappers hit in production:

| | Grant | moko-permissions | accompanist-permissions |
| :--- | :---: | :---: | :---: |
| No lifecycle binding | ✅ | ❌ needs `BindEffect` | ❌ needs Activity |
| ViewModel support | full | partial | ❌ |
| iOS crash prevention (`Info.plist`) | ✅ | ❌ | — |
| iOS framework isolation | ✅ | ❌ | — |
| Process-death recovery | built-in | ❌ | manual |
| Service checks (GPS/BT/Health) | ✅ | ❌ | ❌ |
| Android 14 partial access | ✅ | partial | ✅ |
| Browser (`js` / `wasmJs`) | ✅ | ❌ | ❌ |
| Custom permissions | ✅ | limited | limited |

## Engineering rigor

Every claim below is enforced by CI or was checked by hand on real hardware — nothing here is
aspirational.

- **Every pull request is gated**, not just merges to `main` — build, full test suite, Android
  Lint, and the API-surface check all run before a PR can land.
- **[CodeQL](https://github.com/brewkits/Grant/security/code-scanning) runs on every push** and
  currently reports zero open alerts — every finding was triaged by hand, not just silenced.
- **The public API surface is locked.** All 10 Kotlin modules use Kotlin's explicit-API mode
  plus a committed ABI dump (`checkKotlinAbi`); a PR that changes the surface without
  regenerating the dump fails CI. Two breaking changes shipped unnoticed in v2.1.0 before this
  gate existed — it hasn't happened since. (`grant-bom`, a Maven BOM, has no Kotlin surface to
  lock — its POM's `<dependencyManagement>` block *is* the whole artifact.)
- **Every published Kotlin module ships a [CycloneDX](https://cyclonedx.org/) SBOM** — answer
  "what's inside this dependency" without unpacking it.
- **Verified on real hardware, not just a simulator.** The Android 17 `ACCESS_LOCAL_NETWORK`
  mapping and the multi-process advisory in 2.4.0 were both confirmed on a physical device —
  the multi-process case specifically because a secondary-process request measured a real
  120-second timeout with the permission silently granted underneath it, a class of bug a
  simulator-only test suite would never have caught.
- **The browser target runs against real Chrome**, not a fake: 358/358 tests pass in headless
  Chrome for both the `js` and `wasmJs` targets, including the Firefox `permissions.query()`
  fallback path.

## Size and supply chain

| Artifact | Release AAR |
|---|---|
| `grant-core` | 293 KB |
| `grant-compose` | 30 KB |
| `grant-core-koin` | 7 KB |
| `grant-location` · `grant-gallery` · `grant-camera` · `grant-contacts` · `grant-calendar` · `grant-motion` · `grant-bluetooth` · `grant-location-always` · `grant-tracking` | ~2 KB each |
| `grant-testing` (test-only — see [Testing](#testing) below) | 20 KB |

Download size is not app size. In a real R8-minified build (the demo, with
`-allowaccessmodification`), Grant contributes **83 classes** out of 2,686 — the rest is
stripped. Adding an optional module such as `grant-bluetooth` costs single-digit kilobytes.

Every published module emits a **CycloneDX SBOM** (`./gradlew cyclonedxBom` →
`<module>/build/reports/bom.json`), so you can answer "what is inside this dependency?"
without unpacking it.

**No Baseline Profile is shipped, deliberately.** Grant's entire startup contribution is one
`ContentProvider.onCreate()` that registers an activity-lifecycle callback; there is no hot
path for AOT compilation to improve. The permission request path is user-triggered and gated
behind a system dialog, where JIT versus AOT is not measurable. A profile here would be
ceremony, not speed.

## Supported permissions

24 built-in permissions across Camera, Microphone, Gallery (read and save-only), Storage, Location, Notifications, Bluetooth (combined, or scan-only / connect-only separately), Contacts, Calendar, Motion, Exact Alarms, Full-Screen Intent, Nearby Wi-Fi, Local Network, and App Tracking Transparency — anything else via `RawPermission`.

<details>
<summary><strong>Full permission matrix</strong></summary>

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

**Service checks (`ServiceType`)**

| Service | Android | iOS |
| :--- | :---: | :---: |
| GPS / Location | ✅ | ✅ |
| Bluetooth | ✅ | ✅ |
| Wi-Fi | ✅ | ✅ |
| NFC | ✅ | — |
| Camera hardware | ✅ | ✅ |
| Health Connect / HealthKit | ✅ | ✅ |

</details>

## Documentation

| Guide | Description |
| :--- | :--- |
| [Quick start](docs/getting-started/quick-start.md) | Request your first permission in five minutes |
| [Architecture](docs/grant-core/ARCHITECTURE.md) | Concurrency, state machines, and the mutex flow |
| [iOS setup](docs/platform-specific/ios/info-plist.md) | `Info.plist` configuration — read before shipping |
| [Migration guide](docs/MIGRATION_GUIDE.md) | Upgrading to 3.0.0, 2.5.0, 2.4.0, and from v1.x → 2.x |
| [Service checking](docs/grant-core/SERVICES.md) | Combining permission and hardware service checks |
| [Support policy](SUPPORT.md) | Versioning, supported versions, platform support, and what Grant will not do |
| [Manual injection](docs/MANUAL_INJECTION.md) | Using Grant without a DI framework |
| [Android reliability](docs/FIX_DEAD_CLICK_ANDROID.md) | How Grant fixes "dead clicks" on Android |
| [Best practices](docs/BEST_PRACTICES.md) | Patterns for production apps |

## Contributing

Contributions are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md) and the
[Code of Conduct](CODE_OF_CONDUCT.md). New to the codebase? Start with an issue labeled
[`good first issue`](https://github.com/brewkits/Grant/issues?q=is%3Aissue+is%3Aopen+label%3A%22good+first+issue%22).
Run `./gradlew :grant-core:allTests` before submitting a PR.

## License

Apache License 2.0 — see [LICENSE](LICENSE).

---

<div align="center">

**[BrewKits](https://brewkits.dev)** &nbsp;·&nbsp; [Library Page](https://brewkits.dev/libraries/grant) &nbsp;·&nbsp; [Maven Central](https://central.sonatype.com/artifact/dev.brewkits/grant-core) &nbsp;·&nbsp; [API Reference](https://brewkits.dev/Grant/) &nbsp;·&nbsp; [Issues](https://github.com/brewkits/Grant/issues)

</div>
