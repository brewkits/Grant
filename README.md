<div align="center">

<a href="https://brewkits.dev/Grant/">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/hero-dark.svg" />
    <img src="assets/hero-light.svg" width="960" alt="Grant: permissions for Kotlin Multiplatform" />
  </picture>
</a>

<p>
  <a href="https://central.sonatype.com/artifact/dev.brewkits/grant-core"><img src="https://img.shields.io/maven-central/v/dev.brewkits/grant-core?style=flat-square&color=0369A1&label=Maven%20Central" alt="Maven Central" /></a>
  <a href="https://github.com/brewkits/Grant/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/brewkits/Grant/ci.yml?branch=main&style=flat-square&label=CI" alt="CI" /></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white" alt="Kotlin 2.4" /></a>
  <a href="#requirements"><img src="https://img.shields.io/badge/Platforms-Android%20%7C%20iOS%20%7C%20JS%20%7C%20Wasm-1E293B?style=flat-square" alt="Platforms: Android, iOS, JS and Wasm" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-2563EB?style=flat-square" alt="Apache 2.0 License" /></a>
</p>

<p>
  <a href="https://brewkits.dev/Grant/"><b>Documentation</b></a>
  &nbsp;·&nbsp;
  <a href="https://brewkits.dev/Grant/api/"><b>API Reference</b></a>
  &nbsp;·&nbsp;
  <a href="#installation"><b>Installation</b></a>
  &nbsp;·&nbsp;
  <a href="#usage"><b>Usage</b></a>
  &nbsp;·&nbsp;
  <a href="CHANGELOG.md"><b>Changelog</b></a>
</p>

</div>

Grant requests and checks permissions from shared Kotlin code. It runs the whole flow (system dialog, rationale, permanent denial, Settings) as a state machine that a ViewModel holds, with no Activity or Fragment reference.

```kotlin
class ScannerViewModel(grantManager: GrantManager) : ViewModel() {
    val camera = GrantHandler(grantManager, AppGrant.CAMERA, viewModelScope)

    fun onScanClick() = viewModelScope.launch {
        if (camera.requestSuspend() == GrantStatus.GRANTED) startScanner()
    }
}
```

```kotlin
@Composable
fun ScannerScreen(viewModel: ScannerViewModel) {
    GrantDialog(handler = viewModel.camera) // rationale and settings-guide dialogs
    Button(onClick = { viewModel.onScanClick() }) { Text("Scan") }
}
```

## Features

- **One API from shared code.** Android, iOS and the browser, from a ViewModel or a repository.
- **The full flow, not only the dialog.** Rationale, permanent denial and a settings guide that opens the right screen.
- **Nothing you did not ask for.** `grant-core` declares no Android permissions, and each privacy-sensitive iOS framework is in an opt-in module, so an unused one is never linked.
- **`Info.plist` crash guard.** A missing usage description is reported instead of crashing the app.
- **Survives process death on Android.** A request in flight is restored through `SavedStateHandle`.
- **Permission groups.** `GrantGroupHandler` asks for several permissions as one unit.
- **Service checks.** One call tells whether the permission is granted and whether GPS or Bluetooth is on.
- **24 built-in permissions**, and `RawPermission` for the rest.
- **Testable.** `grant-testing` has fakes for the manager, the services and the store.

## Installation

```kotlin
// build.gradle.kts of the shared module
kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(platform("dev.brewkits:grant-bom:3.0.2")) // one version for all modules
            implementation("dev.brewkits:grant-core")
            implementation("dev.brewkits:grant-compose")  // optional: Compose dialogs
            implementation("dev.brewkits:grant-camera")   // add only what you use
        }
        commonTest.dependencies {
            implementation("dev.brewkits:grant-testing")
        }
    }
}
```

| Artifact | Purpose | Needed |
|---|---|---|
| `grant-core` | Manager, handlers, Android, iOS, browser and JVM base | Required |
| `grant-bom` | Keeps all module versions in step | Recommended |
| `grant-compose` | Material 3 dialogs | Optional |
| `grant-core-koin` | Koin modules | Optional |
| `grant-camera` | Camera and microphone | Per permission |
| `grant-gallery` | Photo library and storage | Per permission |
| `grant-location` | Location when in use | Per permission |
| `grant-location-always` | Background location | Per permission |
| `grant-contacts` · `grant-calendar` · `grant-motion` · `grant-bluetooth` · `grant-tracking` | Contacts, calendar, motion, Bluetooth, App Tracking Transparency | Per permission |
| `grant-testing` | Test doubles | Optional |
| `grant-desktop` | macOS and Windows bridge, [preview](grant-desktop/README.md) | Optional |

### Requirements

| | Version |
|---|---|
| Kotlin | 2.4 |
| JVM target | 17 |
| Android | 8.0 or later (`minSdk` 26) |
| iOS | 15.0 or later: `iosArm64`, `iosSimulatorArm64`, `iosX64` (`grant-compose` has no `iosX64`) |
| Browser | `js` or `wasmJs`, `grant-core` only: camera, microphone, location, notifications |

## Setup

**Android** needs no setup. Grant ships a transparent Activity, so `request()` works from anywhere. To use your own `ActivityResultLauncher`, register it with `grantManager.setLauncher(...)`.

**iOS** needs one call per opt-in module at app start:

```swift
GrantCamera.shared.initialize()          // grant-camera
GrantGallery.shared.initialize()         // grant-gallery
GrantLocation.shared.initialize()        // grant-location
GrantLocationAlways.shared.initialize()  // grant-location-always
GrantContacts.shared.initialize()        // grant-contacts
GrantCalendar.shared.initialize()        // grant-calendar
GrantMotion.shared.initialize()          // grant-motion
GrantBluetooth.shared.initialize()       // grant-bluetooth
GrantTracking.shared.initialize()        // grant-tracking
```

Each permission also needs its usage description in [`Info.plist`](docs/platform-specific/ios/info-plist.md).

> [!IMPORTANT]
> Upgrading from 2.x: location, gallery, camera and microphone moved out of `grant-core` on iOS. Add the modules and call `initialize()`. Without them those permissions report `DENIED_ALWAYS` in release builds, and debug builds stop with an `AssertionError`. See the [Migration Guide](docs/MIGRATION_GUIDE.md#upgrading-from-grant-2x-to-300).

## Usage

### Several permissions at once

```kotlin
val callGrants = GrantGroupHandler(
    grantManager = grantManager,
    grants = listOf(AppGrant.CAMERA, AppGrant.MICROPHONE),
    scope = viewModelScope,
)

callGrants.request(
    rationaleMessages = mapOf(
        AppGrant.CAMERA to "Your camera is needed so others can see you.",
        AppGrant.MICROPHONE to "Your microphone is needed so others can hear you.",
    )
) {
    joinCall() // runs only when both are granted
}
```

`GrantGroupDialog(callGrants)` renders the dialogs for the group.

### Test

```kotlin
@Test
fun startsTheCameraOnceGranted() = runTest {
    val grants = FakeGrantManager()
    grants.configure(AppGrant.CAMERA, status = GrantStatus.GRANTED)
    val camera = GrantHandler(grants, AppGrant.CAMERA, this)

    assertEquals(GrantStatus.GRANTED, camera.requestSuspend())
}
```

The [Usage Guide](docs/usage.md) covers reactive flows, sequential requests, analytics events, service checks and changes made in Settings.

## Permissions

| Group | `AppGrant` |
|---|---|
| Media | `CAMERA`, `MICROPHONE`, `GALLERY`, `GALLERY_IMAGES_ONLY`, `GALLERY_VIDEO_ONLY`, `GALLERY_ADD_ONLY`, `STORAGE` |
| Location and motion | `LOCATION`, `LOCATION_ALWAYS`, `MOTION` |
| Connectivity | `BLUETOOTH`, `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE`, `NEARBY_WIFI_DEVICES`, `LOCAL_NETWORK` |
| Personal data | `CONTACTS`, `READ_CONTACTS`, `CALENDAR`, `READ_CALENDAR` |
| System | `NOTIFICATION`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, `APP_TRACKING` |

What each one does per platform is in [Supported permissions](docs/permissions.md).

## Architecture

<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/architecture-dark.svg" />
    <img src="assets/architecture-light.svg" width="960" alt="Architecture of Grant" />
  </picture>
</div>

More in [Architecture](docs/grant-core/ARCHITECTURE.md). How changes are checked before release is in [Quality and supply chain](docs/quality.md).

## Documentation

Everything is on **[brewkits.dev/Grant](https://brewkits.dev/Grant/)**, with search and the [API reference](https://brewkits.dev/Grant/api/).

| Topic | Guides |
|---|---|
| **Start** | [Installation](docs/getting-started/installation.md) · [Quick Start](docs/getting-started/quick-start.md) · [Usage Guide](docs/usage.md) · [Demo App](docs/demo/DEMO_GUIDE.md) |
| **Core** | [Permissions](docs/permissions.md) · [Service Checking](docs/grant-core/SERVICES.md) · [Architecture](docs/grant-core/ARCHITECTURE.md) · [Best Practices](docs/BEST_PRACTICES.md) |
| **iOS** | [Info.plist](docs/platform-specific/ios/info-plist.md) · [Framework Linking](docs/ios/APPLE_FRAMEWORK_LINKING_ISSUE.md) · [Simulator Limitations](docs/ios/SIMULATOR_LIMITATIONS.md) |
| **Android** | [Transparent Activity](docs/grant-core/TRANSPARENT_ACTIVITY_GUIDE.md) · [Dead Clicks](docs/FIX_DEAD_CLICK_ANDROID.md) |
| **Testing** | [Testing Guide](docs/TESTING.md) · [Manual Injection](docs/MANUAL_INJECTION.md) |
| **Releases** | [Changelog](CHANGELOG.md) · [Migration Guide](docs/MIGRATION_GUIDE.md) · [Roadmap](ROADMAP.md) · [Support Policy](SUPPORT.md) |

## Contributing

Bug reports, ideas and pull requests are welcome. [CONTRIBUTING.md](CONTRIBUTING.md) explains the setup and the checks, and the [Code of Conduct](CODE_OF_CONDUCT.md) applies. Please report security problems [in private](SECURITY.md), not as an issue.

## License

```
Copyright 2026 BrewKits

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
