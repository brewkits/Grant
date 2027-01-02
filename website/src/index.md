---
layout: home
title: Grant
titleTemplate: Permissions for Kotlin Multiplatform

hero:
  name: "Grant"
  text: "Permissions, including the parts the dialog leaves to you."
  tagline: "Android, iOS and the browser from shared code. Rationale, permanent denial and Settings are handled from a ViewModel, with no Activity or Fragment."
  image:
    src: /assets/logo.svg
    alt: Grant
  actions:
    - theme: brand
      text: Get Started →
      link: /guide/getting-started/quick-start
    - theme: alt
      text: API Reference
      link: /api/index.html
      target: _self
    - theme: alt
      text: GitHub
      link: https://github.com/brewkits/Grant

features:
  - icon: 🔁
    title: The full flow
    details: GrantHandler runs request, rationale, permanent denial and the settings guide as one state machine.
    link: /guide/usage
    linkText: Usage Guide
  - icon: 🧩
    title: Only the frameworks you use
    details: Each privacy-sensitive iOS framework is in an opt-in module, so an unused one is never linked.
    link: /guide/ios/APPLE_FRAMEWORK_LINKING_ISSUE
    linkText: Framework Linking
  - icon: 🛡️
    title: No permissions added
    details: grant-core declares no Android permissions. Your store listing shows only what you declare.
    link: /guide/getting-started/installation
    linkText: Installation
  - icon: 📷
    title: 24 built-in permissions
    details: From camera and partial photo access to Local Network, with RawPermission for the rest.
    link: /guide/permissions
    linkText: Permission Matrix
  - icon: 📡
    title: Service checks
    details: Know whether the permission is granted and whether GPS or Bluetooth is switched on.
    link: /guide/grant-core/SERVICES
    linkText: Service Checking
  - icon: 🧪
    title: Testable
    details: grant-testing provides fakes for the manager, the services and the store.
    link: /guide/TESTING
    linkText: Testing Guide
---

<div class="vp-doc home-showcase">

## From shared code

::: code-group

```kotlin [ViewModel]
class ScannerViewModel(grantManager: GrantManager) : ViewModel() {
    val camera = GrantHandler(grantManager, AppGrant.CAMERA, viewModelScope)

    fun onScanClick() = viewModelScope.launch {
        if (camera.requestSuspend() == GrantStatus.GRANTED) startScanner()
    }
}
```

```kotlin [Compose]
@Composable
fun ScannerScreen(viewModel: ScannerViewModel) {
    GrantDialog(handler = viewModel.camera) // rationale and settings-guide dialogs
    Button(onClick = { viewModel.onScanClick() }) { Text("Scan") }
}
```

```kotlin [build.gradle.kts]
commonMain.dependencies {
    implementation(platform("dev.brewkits:grant-bom:3.1.0"))
    implementation("dev.brewkits:grant-core")
    implementation("dev.brewkits:grant-compose") // optional
    implementation("dev.brewkits:grant-camera")  // add only what you use
}
```

```kotlin [Unit Test (commonTest)]
@Test
fun startsTheCameraOnceGranted() = runTest {
    val grants = FakeGrantManager()
    grants.configure(AppGrant.CAMERA, status = GrantStatus.GRANTED)
    val camera = GrantHandler(grants, AppGrant.CAMERA, this)

    assertEquals(GrantStatus.GRANTED, camera.requestSuspend())
}
```

:::

## Architecture

<div class="arch-figure">
  <img class="light-only" src="/assets/architecture-light.svg" alt="Architecture of Grant" />
  <img class="dark-only" src="/assets/architecture-dark.svg" alt="Architecture of Grant" />
</div>

</div>
