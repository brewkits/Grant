# Usage guide

The patterns below build on `GrantHandler`, which must be scoped to `viewModelScope`.

## Request a permission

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

## Request several permissions as one unit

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

## Track the permission funnel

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

        // Since 3.1.0. Handlers do not rethrow, so this is where a failure shows up.
        override fun onError(grant: GrantPermission, error: Throwable) {
            crashReporter.record(error)
        }
    },
)
```

## Chain sequential permissions

```kotlin
val scanFlow = grantFlow {
    val btStatus = bluetoothHandler.requestSuspend()
    if (btStatus == GrantStatus.GRANTED) {
        locationHandler.requestSuspend()   // needed for BLE scanning on some Android versions
    }
}
```

## Check permission and hardware together

A granted location permission is useless with GPS turned off. `GrantAndServiceChecker` answers both questions in one call:

```kotlin
fun startTracking() {
    viewModelScope.launch {
        when (checker.checkLocationReady()) {
            is LocationReadyStatus.Ready           -> sensor.start()
            is LocationReadyStatus.ServiceDisabled -> uiState.showEnableGps()
            is LocationReadyStatus.GrantDenied     -> requestPermission()
            is LocationReadyStatus.BothRequired    -> uiState.showBothPrompts()
            is LocationReadyStatus.Unknown         -> uiState.showRetry()
        }
    }
}
```

From 3.1.0, a service whose state cannot be read (`ServiceStatus.UNKNOWN`) gives `Unknown` when the
permission is granted and `GrantDenied` when it is not.

## Catch grants changed from Settings (iOS)

A user can leave your app running in the background, flip a permission in Settings, and come
back — a `GrantHandler` constructed before that trip goes stale with no signal to catch it.
`autoRefreshOnForeground()` subscribes to the real foreground signal where one exists (iOS's
`UIApplicationDidBecomeActiveNotification`) and calls `refreshStatus()` for you on every
transition:

```kotlin
class CameraViewModel(grantManager: GrantManager) : ViewModel() {
    val cameraGrant = GrantHandler(grantManager, AppGrant.CAMERA, viewModelScope)
    private val foregroundHandle = cameraGrant.autoRefreshOnForeground()

    override fun onCleared() {
        foregroundHandle.close() // also closes automatically when `scope`'s Job completes
    }
}
```

Android, `jvm`, and browser have no equivalent OS-wide signal today, so the call is a documented
no-op there (logged once, not silently swallowed) — call `refreshStatus()` or
`onReturnFromSettings()` yourself from whatever lifecycle hook your platform offers instead.
