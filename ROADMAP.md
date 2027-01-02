# Grant Library — Roadmap

> Last updated: 2026-12-25 · Current stable: **v3.0.2** (2026-12-25), a patch on top of 3.0.1: an Android 17
> location-button warning and Android 17/18 permission docs. 3.0.1 made Android
> `openSettings(grant)` open the right Settings screen, plus release-tooling and docs fixes. 3.0.0
> (2026-11-15, `dev.brewkits:grant-bom:3.0.0`) includes the `grant-desktop` preview (macOS Apple Silicon and
> Windows x64 camera/microphone) and moved Location, Gallery and Camera out of `grant-core`
> (#91) and absorbed the Desktop preview first shipped as the `v2.7.0-alpha01` pre-release
> (2026-11-08). What is still open is listed under **Outstanding after 3.0.0** below. See
> [validation evidence](docs/DESKTOP_PREVIEW_VALIDATION.md) and the [Linux roadmap](docs/LINUX_ROADMAP.md).
>
> The version headings further down (v2.4.x to v2.9.0) are the earlier planning buckets. They
> are kept as the record of how each decision was reached; version numbers come from the
> modules' `build.gradle.kts`, not from these labels. **Group UX** (still labelled v2.7.0) is the
> one planned feature that has not landed.

---

## 🛠️ In Progress / Upcoming

### v3.1.0 — proposed plan

*Draft. A minor release: dependency updates, clearer failure behaviour and closing verification
gaps. No issue is open against the library at the time of writing, so nothing here answers a
user report. Details of the carried items are under **Outstanding after 3.0.0** below.*

**1. Toolchain and dependencies (first, so the rest is built on them)**
- [x] Kotlin 2.4.10 → 2.4.21 and Kover 0.9.11 (#102).
- [x] Kotlin tooling group (#114): not taken. It moves to Kotlin 2.5.0, outside the 2.4.x that
  `SUPPORT.md` supports.
- [ ] Compose Multiplatform 1.11.1 → 1.13.0 (#86). Check what it requires of `compileSdk` and of the
  `grant-compose` targets before merging; it can move to a later release on its own.
- [ ] Update the GitHub Actions that still target Node.js 20 (updated, not yet seen running).

**2. Failure behaviour (each needs a decision before code)**
- [x] Error contract: neither `request` nor `requestSuspend` rethrows. Both now report through
  `GrantEventListener.onError` and `onRequestIgnored`; other paths that let an exception escape
  are caught.
- [ ] `GrantLogger`: decide between an error-level default and a one-time notice.
- [x] `GrantAndServiceChecker`: a service that cannot be read is `Unknown`, not disabled. iOS
  Wi-Fi keeps reporting `ENABLED`.

**3. Verification that needs no special hardware or certificate**
- [ ] XCUITest for iOS Precise-Location-off ⇒ `PARTIAL_GRANTED`.
- [x] Android API 26–32 notification flow: covered by a Robolectric test at API 32. The first request
  opens Settings with no dialog on top. Not observed on a device.
- [x] The `@Ignore`d `GrantRequestActivityTest` cases: a library bug in how the Activity was launched,
  now fixed. The class passed 39 of 40 runs on an API 34 emulator; the one failure was not explained.
- [ ] Run `iosX64` tests on a `macos-15-intel` job while those runners exist (job added, not yet
  seen running).
- [ ] Clear the two open CodeQL alerts (fixed in the tests; they close on the next scan of `main`).

**Release criteria**
- All tests and `checkKotlinAbi` pass; the dumps are committed with any API change.
- `CHANGELOG.md`, `docs/MIGRATION_GUIDE.md` (if behaviour changes) and the version numbers in the
  docs are updated.

**Not in 3.1.0**: Group UX priming (waits for a real consumer), new permission modules, Health
Connect/HealthKit, Linux and further desktop handlers, and the items marked **(owner)**.

### Outstanding after 3.0.0

*First recorded on 2026-11-08 after the 2.7.0-alpha01 audit (PR #90, closed without merging),
re-checked against `main` at 3.0.0 on 2026-12-25. Planning notes, not commitments. Items marked
**(owner)** need something only the maintainer has (certificates, devices).*

**Release hardening**
- [ ] **(owner)** Authenticode-sign `GrantWindowsBridge.dll` (SmartScreen/AV may warn on an unsigned DLL).
- [ ] **(owner)** Sign and notarize the macOS `libGrantDesktopBridge.dylib` for distribution.
- [x] `release.yml` sets `prerelease: false` on every `v*` tag. Derive it from the tag (`-alpha`/`-beta`/`-rc`
  ⇒ pre-release) so an alpha is never published as a full release.
- [x] `create-grant-maven-bundle-auto.sh` hides `gpg` errors and prints "No GPG key found". A stale
  `~/.gnupg/public-keys.d/pubring.db.lock` caused exactly that once; the pre-flight should print the real error.

**Dependencies**
- [ ] Kotlin 2.4.10 → 2.4.21 (#87) and Compose Multiplatform 1.11.1 → 1.12.2 (#86), open since 2026-10-01.

**Platform behaviour**
- [x] Android `openSettings(grant)` still opens the app-details page for every grant. Exact alarms,
  full-screen intents and notifications have their own screens, and the toggle is not on app details.

**Verification gaps (not observed on a device yet)**
- [ ] iOS Precise-Location-off ⇒ `PARTIAL_GRANTED` is only unit-tested with given values. Verify with an
  XCUITest (system permission alerts can be driven automatically), not manual taps.
- [ ] **(owner)** `grant-tracking` (ATT) status mapping and the foreground-active rule on a real device.
- [ ] **(owner)** Web: a Compose-for-Web sample clicked through real camera/notification prompts in Chrome and Firefox.
- [ ] **(owner)** macOS: Allow / Don't Allow / revoke through the published artifact (only the read path and
  Allow were observed).
- [ ] **(owner)** Windows: interactive Settings/privacy-toggle check, a machine with a real camera, packaged vs
  full-trust behaviour of `DeviceAccessInformation`.
- [ ] Android API 26–32 notification flow: `request(NOTIFICATION)` opens notification settings and then reports
  `DENIED_ALWAYS`, so a settings-guide dialog may appear on top of that screen. Confirm the UX on a device.

**Test infrastructure**
- [ ] Three `GrantRequestActivityTest` cases are `@Ignore`d (flaky on an API 34 emulator, also on the
  pre-change code; root cause unknown). The instrumented suite is not run in CI.
- [ ] `iosX64` tests have never executed: add a `macos-15-intel` job before those runners retire in Fall 2027.

**Design decisions to revisit**
- [ ] iOS `ServiceType.WIFI` reports `ENABLED` because iOS cannot read the radio, and `ServiceStatus.UNKNOWN`
  counts as not ready. Decide whether `GrantAndServiceChecker` should treat an unreadable service differently.
- [ ] `GrantLogger` is off by default, so every "log at minimum" in the library is invisible unless the app
  enables it. Consider an error-level default or a one-time notice.
- [x] Error contract: addressed for 3.1.0 with `onError` and `onRequestIgnored`.

**Not started, waits for a real consumer or a maintainer decision**: Group UX priming (below), Health
Connect/HealthKit (architecture choice, see v2.9.0), `grant-reminders`, Speech Recognition/HomeKit,
macOS location/contacts/calendar handlers, Intel macOS, Windows ARM64 JVM, Linux (see the Linux roadmap).

### v2.6.0 — permission-library functionality audit ✅ *shipped*

*Origin: an audit asking a "top 1% mobile PM/BA/SA/principal" review of what real permission-library functionality Grant was still missing (issue tracker had nothing open on this). Ranked findings, highest priority first; items below are what's landed so far.*

**1. `AppGrant.USE_FULL_SCREEN_INTENT`** ✅ *shipped*
- [x] **Android**: `USE_FULL_SCREEN_INTENT` — normal (install-time) through API 33; API 34 makes
  it special app access (`NotificationManager.canUseFullScreenIntent()` +
  `Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`), same shape as `SCHEDULE_EXACT_ALARM`
  with no `requestPermissions()` dialog. `DENIED`, never `DENIED_ALWAYS`, on refusal — no
  permanent-denial state exists for special app access.
- [x] **iOS**: no-op `GRANTED` — no separate authorization exists beyond `NOTIFICATION`.
- [x] Tests: `FullScreenIntentRequestTest` (Robolectric, mirrors `ExactAlarmRequestTest`) and two
  new cases in `IosGrantDelegateTest` per CONTRIBUTING.md's "every `PlatformGrantDelegate` method needs
  a real-delegate, `withTimeout`-wrapped test" rule. ABI dumps regenerated (`AppGrant` now covers
  24 permissions).

**2. `GrantHandler.autoRefreshOnForeground()`** ✅ *shipped, iOS-only real signal*
- [x] Closes the gap where a `GrantHandler` goes stale after the user changes a grant from
  Settings without going through Grant's own settings-guide flow (which already calls
  `refreshStatus()`) — real on iOS (`UIApplicationDidBecomeActiveNotification`, verified with an
  actual posted notification in `GrantHandlerForegroundIosTest`, not a fake).
- [x] **Deliberately not implemented on Android** after checking, not guessing: revoking a
  runtime permission from Settings kills the app's process in most cases (the same reason
  `SharedPreferencesGrantStore` exists — Issue #55), so a fresh `GrantHandler` already re-reads
  correct status on the next launch. The narrower case this leaves open — *granting* a
  previously-denied permission from Settings while the app stays alive in the background — is
  already covered for `GrantDialog` users (its settings-guide flow calls `refreshStatus()` after
  `openSettings()`); an app on `requestWithCustomUi()` would still need to call
  `onReturnFromSettings()` itself. Revisit if that turns out to be a real pain point.
- [x] `jvm`/`js`/`wasmJs`: honest no-op stubs, same discipline as `APP_TRACKING`'s Android side —
  `AppForegroundSignal.isSupported == false`, logged once via `GrantHandler`, never fabricated.
- [x] Shape: a method returning `AutoCloseable`, not a constructor flag — keeps `GrantHandler`'s
  five-parameter, ABI-locked constructor untouched and gives the caller explicit control over the
  subscription's lifetime (closing the returned handle, or letting the owning `scope` complete).

**3. Gallery re-selection (Android 14+)** — *no code needed; doc-only, and a self-correction*
- [x] Investigated as a candidate feature (a wrapper for re-opening the "select more photos"
  picker once already `PARTIAL_GRANTED`) and found there is **no dedicated API for this at all**:
  [Android's own guidance](https://developer.android.com/about/versions/14/changes/partial-photo-video-access)
  is to call `request()`/`requestSuspend()` again for the same grant, and that already works
  today since `toAndroidGrants()` already includes `READ_MEDIA_VISUAL_USER_SELECTED`.
- [x] **Corrected before any code was written**: an earlier pass through this audit cited
  `MediaStore.ACTION_USER_SELECT_IMAGES_FOR_APP` as the API to wrap. That constant does not
  exist — verified directly against the API 37.1 platform jar's compiled `MediaStore.class`
  (`javap`), not just recalled. Documented the real (simpler) mechanism in `GRANTS.md`'s Gallery
  section instead of shipping a wrapper around a nonexistent intent.

**4. Two "why not covered" doc entries added** ✅
- [x] Biometrics (`BiometricPrompt`/`LocalAuthentication`) and screen recording
  (`MediaProjectionManager`) — both real "does Grant do X?" questions, both a shape mismatch with
  `GrantStatus`'s check-once-remember-later model, documented in `GRANTS.md` rather than left for
  every reader to wonder about.

**4a. `AppGrant.STORAGE` partial-access misclassification** ✅ *fixed*
- [x] Found during the pre-publish doc audit: `STORAGE`'s KDoc wrongly claimed iOS
  treats it as a no-op always-`GRANTED` value — it actually shares `GALLERY`'s photo-library
  handler (real `NSPhotoLibraryUsageDescription` dialog). Chasing that doc error down to the
  Android side surfaced a real bug: `isGalleryRead()` (which routes a "Select photos"-only grant
  to `PARTIAL_GRANTED`) omitted `STORAGE`, even though `STORAGE.toAndroidGrants()` shares
  `GALLERY`'s exact API 34+ permission set — so a `STORAGE` request left at "Select photos" was
  reported `DENIED`/`DENIED_ALWAYS` instead of `PARTIAL_GRANTED`. Same defect class as the 2.3.0
  gallery/location partial-access bugs. Fixed with a failing-test repro first; both platforms'
  docs corrected to state `STORAGE` is a legacy `GALLERY` alias.

**5. Not started, needs the maintainer's call before any code** — see the four remaining rows the
audit table.

**5a. iOS Reminders (`grant-reminders`)** — new module needed, not free inside `grant-calendar`.
Verified against this project's own precedent (`grant-location-always`'s isolation rationale):
Apple's static scanner keys on *selector presence in the compiled binary*, not on which
`Info.plist` keys are declared, so adding `requestFullAccessToReminders` calls into
`grant-calendar` would make Apple require `NSRemindersFullAccessUsageDescription` from every
calendar-only consumer — the exact regression `grant-location-always` was built to avoid for
`requestAlwaysAuthorization`. Needs its own opt-in module.

**5b. Health Connect (Android) / HealthKit (iOS)** — still blocked on the architecture decision
this file's own "v2.9.0 — Newest-OS permission coverage" section further down already describes
in detail (Option A vs. B), plus a new, harder blocker found for HealthKit specifically:
`HKHealthStore.authorizationStatus(for:)` deliberately never reveals *read* authorization (Apple
hides it so apps can't infer a user's health conditions from a denial) — `GrantStatus`'s
check-and-remember model cannot represent that state honestly, so `checkStatus()` would be
permanently stuck at `NOT_DETERMINED` for any read-only HealthKit type. This strengthens rather
than changes the existing recommendation: defer both platforms, start from a real consumer ask.

**5c. Speech Recognition / HomeKit (iOS)** — same opt-in-module shape as Contacts/Calendar/Motion,
genuinely real gaps, but niche: zero issues have ever asked for either.

None of 5a–5c are started. Each is a new *published* Maven artifact (5a, 5c) or an explicit
architecture pick with lasting public-API consequences (5b) — bigger commitments than a
same-session engineering call, put to the maintainer rather than assumed.

### v2.4.1 — Pre-publish device verification

Found by actually running the demo app — iPhone 16 Pro Simulator and a physical Android 17
device — through all three scenarios (sequential, parallel, denial→rationale→settings), not
just unit tests.

**1. Calendar plist-check false alarm** ✅ *fixed*
- [x] `CalendarPermissionHandler` accepts either `NSCalendarsUsageDescription` (legacy) or
  `NSCalendarsFullAccessUsageDescription` (iOS 17+), but built that OR out of two calls to
  the shared `hasInfoPlistKey()` helper, which logs an error for *whichever one key* it was
  asked about — so an app carrying only the legacy key (a **correct** configuration) saw
  `❌ MISSING Info.plist key: 'NSCalendarsFullAccessUsageDescription' ... Returning
  DENIED_ALWAYS as a safety fallback` on every check, despite the real result being
  `NOT_DETERMINED`. Reproduced on the demo's own `Info.plist`.
- [x] Fixed by pulling the decision logic into `evaluateCalendarPlistKeys(hasLegacy, hasFull)`,
  a pure function that logs once, accurately, only when *neither* key is present. Regression
  tests in `CalendarPlistLoggingTest` drive all four (hasLegacy, hasFull) combinations
  directly — confirmed to fail against the original per-key-logs-unconditionally behavior
  before the fix landed, by temporarily reproducing it.

**2. `GrantLogger`'s console output is invisible on retail Android** — *documented, not a bug*
- [x] `println`/`System.out` is routed to Logcat only on `userdebug`/`eng` Android system
  images; a `user`-build device — verified on a physical Android 17 phone,
  `ro.build.type=user`, `ro.debuggable=0`, which is what real end-user hardware runs —
  never forwards it. `GrantLogger.isEnabled = true` alone is therefore invisible on exactly
  the devices most integrators will eventually test on.
- [x] Not a library defect: `GrantLogger.logHandler` bypasses `println` entirely and was
  confirmed to work correctly on the same device once wired to `android.util.Log`. Documented
  on `GrantLogger`'s KDoc; the demo's `DemoApplication` now installs a `Log.d`-backed handler
  so its own Logcat output works out of the box on any device, not just emulators.

**3. `GrantLogger`'s scope was misdocumented** ✅ *fixed*
- [x] The top-level KDoc read as if `GrantLogger` traced every permission-flow step
  (requested/granted/denied/rationale/settings). It does not — that is
  `GrantEventListener`, a separate mechanism. `GrantLogger` only covers the library's own
  internal diagnostics (missing plist keys, unregistered modules, Settings-navigation
  failures). Corrected, with a cross-reference distinguishing the two.

**4. `grant-core` was missing two of its own documented test categories** ✅ *fixed*
- [x] CONTRIBUTING.md's test taxonomy (`integration/ performance/ regression/ security/ system/
  stress/`) is fully present in every opt-in module (`grant-contacts`, `grant-calendar`,
  `grant-motion`, `grant-bluetooth`, `grant-location-always`) — but `grant-core`, the module
  the convention exists for, had no `performance/` or `system/` folder at all.
- [x] Added `GrantCoreSystemTest` (realistic end-to-end scenarios spanning `GrantHandler`,
  `GrantGroupHandler`, `GrantAndServiceHandler`/`Checker`, and `RawPermission` together — the
  combinations the smaller modules can't exercise since they only have `GrantHandler` on
  their surface) and `GrantCorePerformanceTest` (the same scale checks the other modules'
  `performance/` suites run — 1000-call loops, hundreds of independent handler instances —
  extended to `GrantGroupHandler` and `GrantAndServiceHandler`). 13 new tests, all passing on
  both Android and iOS Simulator.



### v2.4.0 — API Stability + Docs ✅ *merged to main in #66*
*Focus: lock the public API surface down, publish real API docs, and stop advertising a Swift distribution that never worked.*

**1. Swift Package Manager** ✅ *decided: dropped*
- [x] Investigated. `Package.swift` referenced a `1.4.2` asset with a literal `PLACEHOLDER_CHECKSUM_WILL_BE_REPLACED_BY_CI`, and **no release has ever attached an xcframework** (verified: `assets=0` on v1.4.2, v2.0.0, v2.1.0, v2.2.0, v2.2.3, v2.3.0). The SPM path never resolved once, so it had no consumers to break.
- [x] **Not repairable without giving up more.** Kotlin/Native statically copies dependency code into every framework: `IosPermissionHandlerRegistry` and `GrantLogger` — both `grant-core` classes — are present inside `GrantContacts.framework` as well. An app linking both would hold **two registry singletons with separate state**, so `GrantContacts.initialize()` would register a handler `grant-core` never sees. (Also 19 duplicate `T` symbols, including the runtime's `_IsInstance`.) One umbrella xcframework avoids that but re-links `Contacts`/`EventKit`/`CoreMotion`/`CoreBluetooth` into every consumer — a direct regression of the Issue #38 and #45 isolation work.
- [x] **Decision: drop SPM.** `Package.swift` deleted. Rationale documented in `docs/getting-started/installation.md` ("Why there is no SPM or CocoaPods support") and the stale pointer in `docs/MIGRATION_GUIDE.md` corrected.
- Supporting evidence: 0 SPM/xcframework requests across all 17 issues ever filed; a `grant-core`-only package would still leave **8 of 16 iOS-relevant permissions unreachable** (`LOCATION_ALWAYS`, `BLUETOOTH`, `BLUETOOTH_ADVERTISE`, `CONTACTS`, `READ_CONTACTS`, `MOTION`, `CALENDAR`, `READ_CALENDAR`); and KMP consumers never needed it — their iOS app already gets `grant-core` through its own shared framework.

**2. Public API stability** ✅ *done*
- [x] Enabled KGP 2.4's built-in ABI validation on all eight published modules (the standalone `binary-compatibility-validator` plugin is superseded by it and handles klib worse).
- [x] Committed 16 dumps under each module's `api/` — a `.klib.api` covering the Apple targets plus an Android `.api`. `grant-compose`'s klib dump independently confirms its `[iosArm64, iosSimulatorArm64]` target list, with no `iosX64`.
- [x] Wired `checkKotlinAbi` into `ios.yml` (macOS runner — Kotlin/Native cannot cross-compile Apple klibs on the Linux `ci.yml` runner).
- [x] Verified the gate actually bites: adding a method to `GrantFactory` failed `checkKotlinAbi` on both the klib and Android surfaces. Regenerate with `./gradlew updateKotlinAbi`.

**3. `appleMain` source-set refactor** — ❌ *deliberately not done; moved to Backlog*
- Investigated and **not done on purpose**: `appleMain` already exists as an implicit intermediate source set in KMP's default hierarchy template, so creating the physical directory while only iOS targets exist changes nothing. Worse, the move is not mechanical — `PlatformGrantDelegate.ios.kt`, `PlatformServiceDelegate.ios.kt` and `SimulatorDetector.kt` depend on **UIKit** (`UIApplicationOpenSettingsURLString`, `UIApplication.sharedApplication`, `UIDevice.currentDevice`), which does not exist on macOS. The refactor only pays for itself alongside a real macOS/watchOS target, and at that point `openSettings()` needs an AppKit/`NSWorkspace` design, not a file move.

**4. Documentation** ✅ *done*
- [x] Dokka 2.0.0 wired at the root as an aggregated publication over all eight modules (`demo` excluded); `./gradlew dokkaGenerate` → `build/dokka/html`.
- [x] Opted into the Dokka V2 Gradle plugin in `gradle.properties` — 2.0.0 still defaults to V1, which is deprecated and removed in 2.1.0.
- [x] Added `.github/workflows/docs.yml`: builds on a macOS runner and deploys to GitHub Pages on every `v*` tag. **Needs Pages enabled** in repo settings (Settings → Pages → Source: GitHub Actions) before the first run.

### v2.4.1 — Platform Accuracy

**1. `LOCAL_NETWORK` gated on `targetSdkVersion`, not device API level** ✅ *fixed*
- [x] Android gates `ACCESS_LOCAL_NETWORK` enforcement on the app's **target**: it appears only under "Behavior changes: apps targeting Android 17 or higher" and is **absent** from the "all apps" list. Grant checked `Build.VERSION.SDK_INT >= 37` only.
- [x] Consequence: an app targeting API 36 on an Android 17 device keeps working on the local network without the permission — and has no reason to declare it — yet Grant mapped it anyway, `checkSelfPermission` failed for an undeclared permission, and the request-history fallback escalated that to `DENIED_ALWAYS`, sending users to Settings to find a toggle that is not listed, for a feature that was never broken.
- [x] Not an edge case: Play requires a recent target but not the newest, so "targets 36, runs on 17" is the norm for roughly a year after each Android release.
- [x] Fixed by requiring both conditions. Regression test `LocalNetworkTargetSdkGatingTest` covers the 2×2 matrix and was **confirmed to fail against the old gate** before the fix landed.

**2. `AppGrant.GALLERY_ADD_ONLY`** ✅ *shipped*
- [x] `PhotoPermissionHandler` hardcoded `PHAccessLevelReadWrite`, so save-only access was unreachable — while the docs already referenced `NSPhotoLibraryAddUsageDescription`, the key for a mode the code could not request.
- [x] The handler now takes the access level and plist key as parameters; `GALLERY_ADD_ONLY` uses `PHAccessLevelAddOnly` + `NSPhotoLibraryAddUsageDescription`. Android needs no permission at all on API 29+ under scoped storage, so it reports `GRANTED` without prompting; `WRITE_EXTERNAL_STORAGE` on API 26-28.
- [x] Why it matters: a camera app that only saves its own captures should not have to ask to read the user's library — a larger ask, denied more often, and a likely App Store review question.
- [x] `AppGrant` now covers **20** permissions. The ABI gate from #66 caught the enum addition on both the klib and Android surfaces, exactly as intended; dumps regenerated.

**3. iOS 27 review** — *no action needed*
- [x] The widely reported "unified Privacy Management declaration" in OS 27 is an **MDM/enterprise feature** configured by IT administrators for managed apps, not a developer API. It does not change Grant's design, and `GrantGroupHandler` is not superseded by it.
- [x] Consumer coverage of "granular photo editing access" in iOS 27 could **not** be corroborated at the PhotoKit/`PHAccessLevel` level. Left unverified rather than planned around; revisit when Apple's own documentation lands.

### v2.4.1 — API and runtime guarantees ✅

**4. Validated under R8** ✅
- [x] `demo` release now builds with `isMinifyEnabled = true` and `-allowaccessmodification`; `ci.yml` runs `:demo:assembleRelease` so it stays validated. R8 had **never** been run against Grant before this.
- [x] Confirmed **no consumer ProGuard rules are needed**, with evidence rather than assumption: `GrantRequestActivity` and `GrantInitializer` keep their names (manifest-declared, so R8 keeps them), while `AppGrant`/`GrantHandler`/`GrantStatus` are renamed but present.
- [x] The finding that mattered: **enum constant name strings survive in the DEX**. `SharedPreferencesGrantStore` persists request history keyed on `AppGrant.name`, so R8 rewriting those strings would have silently broken history across builds. Checked in the release DEX, not inferred from the mapping file.
- [x] `demo/proguard-rules.pro` is deliberately free of Grant-specific keeps — a speculative keep file would disable optimisation for every consumer and hide exactly the breakage this build exists to detect.

**5. `explicitApi()` on all eight modules** ✅
- [x] Roughly 340 declarations gained explicit visibility, plus nine explicit return types (`GrantEventListener`'s no-op defaults, a `when`-expression extension, an `openSettings()` override, a mutable property, and the Koin `Module` values).
- [x] **The ABI dumps did not change by a single line.** That is the proof the churn was mechanical and no public surface moved — the reason the ABI gate was worth landing first.

**6. Privacy position pinned** ✅
- [x] `GrantLogger` defaults to `isEnabled = false` with no handler installed, so a library sitting in front of contacts, calendar and location writes nothing the host app did not ask for. Now covered by `LoggerPrivacyDefaultTest`, including that installing a handler is itself an opt-in (independent of `isEnabled`, which gates only the console branch) and that clearing the handler restores silence.

### v2.5.0 — Testing support + BOM

*Origin: a review of KRelay (another KMP library in this workspace) against its own professional-readiness checklist surfaced two gaps Grant shared: no official test-double artifact, and no Maven BOM. Per `SUPPORT.md`'s own table ("new permission, new API, new module" → minor), two brand-new modules make this a minor release on its own — it does not wait for Group UX to also be ready.*

**1. `grant-testing` module** ✅ *code-complete, awaiting Maven Central publish*
- [x] Consolidates `FakeGrantManager`, `FakeServiceManager`, `MultiGrantFakeManager`, `FakeGrantStore` — previously seven near-duplicate `internal` copies inside `grant-core`'s and five opt-in modules' own `commonTest` source sets — into one `public`, `explicitApi()`, ABI-locked artifact consumers can depend on directly.
- [x] `grant-core` and the five opt-in modules (`grant-bluetooth`, `grant-contacts`, `grant-calendar`, `grant-motion`, `grant-location-always`) now test-depend on `grant-testing` instead of a local copy; all duplicate `fakes/` packages deleted.
- [x] Matches `grant-core`'s full target set (android, jvm, js, wasmJs, 3 iOS targets) — required because `grant-core`'s own `commonTest` depends on it, and a missing target there fails that target's test-classpath resolution only, not at configure time.
- [x] Verified this is not a real circular dependency, empirically, not just by reasoning: `grant-testing` depends on `grant-core` via `api`, and `grant-core` depends on `grant-testing` only via `commonTest`'s `implementation` — two different Gradle configurations (`apiElements` vs. `testCompileClasspath`) that Gradle resolves independently. `:grant-core:allTests` passes clean.
- [x] Real Kover floor (80%, not the "100% on an untestable no-op" trap the iOS-only modules fall into) — this module's logic is plain Kotlin that runs on the JVM/Android target Kover measures.
- [x] Carries the same `dokkaJavadocJar` fix `grant-core-jvm` needed for its first Maven Central upload (Sonatype rejects a `jar`-packaged artifact with no javadoc jar) — wired up from this module's first release rather than discovered the hard way twice.

**2. `grant-bom` module** ✅ *code-complete, awaiting Maven Central publish*
- [x] A pure Maven BOM (Gradle `java-platform` plugin, no Kotlin code, no Dokka, no Kover, no lint) pinning matching versions of every published Kotlin module via `constraints { api(project(...)) }` — verified the generated POM resolves all 10 dependency versions from the actual `project(...)` reference, not a hardcoded string that could drift.
- [x] `grant-desktop` deliberately excluded from the BOM's constraints — it is Gradle-published only, not on Maven Central.
- [x] Lets a consumer write `implementation(platform("dev.brewkits:grant-bom:2.5.0"))` once and drop the version from every other `dev.brewkits:grant-*` line.

**Versioning note**: `grant-testing:2.5.0` and `grant-bom:2.5.0` are artifacts that have never been published before, so per-GAV Maven Central immutability is not the deciding factor here — the family-wide minor bump follows this project's own lock-step versioning convention (one `VERSION` value drives every module's `build.gradle.kts`) and `SUPPORT.md`'s "new module → minor" rule instead. See `docs/MIGRATION_GUIDE.md`'s 2.4.0 → 2.5.0 section for the consumer-facing summary — it is additive-only, no existing type or method changed.

### v2.7.0 — Group UX

**1. Opt-in pre-request rationale for groups**
- [ ] A single "priming" dialog that explains a whole `GrantGroupHandler` set **before** any system prompt fires, instead of the current per-permission rationale shown **after** a refusal.
- [ ] **Additive and opt-in — the default flow does not change.** Today `GrantGroupHandler` batches the system prompts first and then walks refusals individually (`rationaleMessages: Map<GrantPermission, String>`). That order deliberately follows the platform: Android's `shouldShowRequestPermissionRationale()` only returns `true` *after* a denial, so OS-native rationale is inherently post-denial. Priming is an app-level pattern layered on top, not a replacement.
- [ ] **Where it pays:** sensitive permissions where a cold prompt is expensive because the OS grants a limited number of asks — `LOCATION_ALWAYS`, `CONTACTS`, `CALENDAR`. **Where it costs:** users who would have accepted anyway now pay an extra tap, so it must never become the default.
- [ ] Needs a `GrantGroupUiState` flag for the priming stage and a `GrantEventListener` event so the funnel can measure whether priming actually reduces denials — otherwise the feature cannot be evaluated.

*Origin: an external evaluation proposed this alongside "permission funnel analytics" and "atomic batch requests". Those two already ship — `GrantEventListener` (v2.1.0) and `GrantGroupHandler` respectively — and the merged pre-request rationale was the one genuinely new idea in the proposal. That an expert reviewer missed both shipped features was itself the finding: `GrantGroupHandler` appeared **zero** times in the README and `GrantEventListener` only once, buried inside a code sample. Both now have their own Features bullet and Usage section.*

### v2.8.0 — Multi-platform expansion (JS/Wasm, macOS, Windows)

**Tier 1 (JS/Wasm) and the `jvm()` half of Tier 2 (macOS camera/microphone) actually shipped in
v2.4.0** — see the note at the top of that section above. What's left under this heading, and
what actually defines v2.8.0's remaining scope, is **Tier 2.5 (Windows)**, which shipped as a read-only
preview in 2.7.0-alpha01 and 3.0.0 (see Tier 2.5 below).

*Origin: a full-market survey found no general-purpose KMP permission library with working desktop or web support. The closest by reach, **Calf** (1642 ★), ships a `desktopMain` source set for permissions, but `launchMultiplePermissionRequest()` there is an empty function body — it compiles and does nothing. The rule this expansion follows throughout: **a platform ships only when its permission flow is real, verified on the actual OS, and covered by a test that would fail if the implementation regressed to a no-op** — never a silently-inert stub.*

**Scope decisions:**
- **JS/Wasm**: `js{browser()}` + `wasmJs{browser()}` on `grant-core`, real `navigator.permissions`/`getUserMedia`/`Notification`/`Geolocation`. Shipped (PR #71) — 358/358 tests pass on both targets in real headless Chrome. See Tier 1 below.
- **macOS**: via JVM/Compose Desktop (`jvm()` + a Kotlin/Native `.dylib` bridge to TCC via JNA), not a standalone Kotlin/Native target — serves real Compose Desktop apps, which the Kotlin/Native-klib path cannot (a klib can't be consumed by a JVM app).
- **Windows**: planned as service-check only, through `ServiceManager`/`ServiceType` — never through `GrantManager`/`AppGrant`. The only registry-readable signal (`CapabilityAccessManager\ConsentStore`) is a **global** Win32 toggle, not per-app consent; routing it through `AppGrant`/`request()` would imply a request flow that does not exist. *Superseded:* the 3.0.0 preview reads in-process WinRT device-class access instead of the registry, exposed as `WindowsPrivacyStatus` and as read-only `GrantManager` handlers (see Tier 2.5 below).
- **Linux**: out of scope — no cross-distro standard signal to read at all.

**Tier 1 — JS / Wasm (browser)** ✅ *shipped*
- [x] `grant-core` gains `js { browser() }` and `wasmJs { browser() }`, both consuming the real `navigator.permissions` / `getUserMedia` / `Notification.requestPermission` / `Geolocation.getCurrentPosition` APIs — never a stub. `wasmJs` exists specifically because Compose Multiplatform Web targets it, not the classic `js` backend; an earlier draft shipped `js`-only under a "JS/Wasm" label before this was caught — see caveat below.
- [x] All logic lives in **`webMain`**, the shared source set the KMP default hierarchy template provides for `js`+`wasmJs` since Kotlin 2.2.20 (project is on 2.4.0). `BrowserApis.kt`'s bindings are `dynamic`-free — every `external interface` extends `JsAny` (required on `wasmJs`, a harmless no-op marker on classic `js`) — which is what makes one binding file, and one delegate implementation, cover both targets instead of two copies drifting apart. Confirmed empirically (not assumed from docs): a probe `external interface : JsAny` with a `String` property compiled cleanly on both `compileKotlinJs` and `compileKotlinWasmJs` before the full rewrite.
- [x] Only **four** `AppGrant` values have a real browser equivalent: `CAMERA`, `MICROPHONE`, `LOCATION`, `NOTIFICATION`. Every other value resolves to `GrantStatus.DENIED_ALWAYS` with a logged reason — never a fabricated `GRANTED`, the same discipline `hasInfoPlistKey()` already holds iOS to.
- [x] `turbine` bumped `1.0.0 → 1.1.0` — the pinned version had no `wasmJs` published artifact; `1.1.0` was the first that did. `koin-test` and `kotest-assertions-core` already published `wasmJs` variants at the versions already in use, no bump needed there.
- [x] **358/358 tests pass on both targets**, in real headless Chrome (`jsBrowserTest` **and** `wasmJsBrowserTest`), including 9 tests in `WebGrantDelegateTest` that call through the real `PlatformGrantDelegate` — not a fake — mirroring the rule CONTRIBUTING.md already holds `IosGrantDelegateTest` to.
- [x] ABI dump regenerated: `js` and `wasmJs` share one `// Targets: [iosArm64, iosSimulatorArm64, iosX64, js, wasmJs]` block (identical public surface across both, as expected from 100%-shared `webMain` code) — confirmed the iOS-only declarations did **not** disappear, just moved to their own `// Targets: [ios]` sub-blocks, KGP's standard multi-target dump layout.
- [x] Full multi-module build (`./gradlew build allTests checkKotlinAbi`, root — not just `:grant-core`) verified green both before and after adding `wasmJs`, confirming `grant-compose`/`grant-core-koin`/the five iOS opt-in modules are unaffected.
- **Caught in review before landing, not after**: a draft of this tier shipped `js`-only while the branch/plan were labeled "JS/Wasm" — the same overclaim-by-naming this expansion exists to avoid in competitors. Corrected by actually adding `wasmJs` rather than renaming the claim down.
- [ ] **Still open before calling this tier fully done per its own verification bar**: a small Compose-for-Web sample page, run in at least Chrome and Firefox, manually clicking through a real `getUserMedia`/notification prompt — the automated headless-Chrome suite exercises the real delegate code paths (including the Firefox-`TypeError` fallback logic) but cannot itself click an OS-level consent dialog or run in Firefox. Tracked here rather than silently dropped.

**Tier 2 — macOS via JVM/Compose Desktop: camera slice ✅ verified end-to-end on real hardware**
- [x] **Bridge mechanism, revised before any handler code was written**: an earlier draft called for hand-rolled JNA `objc_msgSend` calls for everything, including completion-handler-based APIs (`requestAccessForMediaType:completionHandler:`). That needs a hand-built Objective-C `Block_literal` struct to receive the callback — an undocumented, ABI-fragile technique this plan's own bar rules out. Fixed to: a Kotlin/Native `.dylib` (`grant-desktop`'s `macosArm64` target, `binaries.sharedLib()`) whose `macosMain` cinterops AVFoundation directly, the same typed cinterop `iosMain` already uses — an Objective-C completion handler is a plain Kotlin lambda there, so the block-ABI problem never has to be solved by hand. The JVM side loads six-or-fewer `@CName`-exported C functions over JNA; camera's slice needed two (`grant_camera_status`, `grant_camera_request_blocking`).
- [x] **A subprocess helper binary was considered and rejected**: macOS TCC attributes a permission *request* to the calling process's own code-signing identity and reads `NSUsageDescription` keys from that process's own `Info.plist`. A separate helper process has neither — consent it obtained would be attributed to the helper, not the host app. This is the one option that could look like it works in an ad-hoc test and be silently wrong in a shipped app.
- [x] **`grant-core` gained a minimal `jvm()` actual**: every permission resolves through `DesktopPermissionHandlerRegistry` (new, `jvmMain`-only, mirrors `IosPermissionHandlerRegistry`'s pattern exactly); a lookup miss reports `GrantStatus.DENIED_ALWAYS` + a logged reason, never a fabricated `GRANTED`. `grant-core` itself never links JNA or any macOS framework — that isolation lives entirely in the new opt-in `grant-desktop` module, the same shape `grant-contacts`/`grant-calendar`/`grant-motion` already use for iOS. A consumer that adds only `grant-core` and calls `jvm()` gets the honest-unsupported delegate.
- [x] **ABI probe run before trusting any handler**: a throwaway test read `AVCaptureDevice.authorizationStatusForMediaType:` through the full JNA→dylib→cinterop path and confirmed a real 0–3 value, not garbage from a miscompiled call signature — the specific arm64 risk this review flagged (variadic `objc_msgSend` ABI traps), side-stepped entirely by going through cinterop instead of hand-declaring the C signature to JNA directly.
- [x] **Verification harness built before any handler was trusted**: an unbundled `jvmTest` run has no `Info.plist`/code-signing identity of its own, so macOS TCC attributes it to the `java` binary — a correct bridge and a broken one look identical there. `desktop-harness` (new, **deliberately unpublished** — no `maven-publish`, no version, named without the `grant-` prefix so `create-grant-maven-bundle-auto.sh`'s `MODULES` array is never mistaken for needing it) is a real packaged `.app` via Compose Desktop's `nativeDistributions`, with `NSCameraUsageDescription` actually in its `Info.plist` — confirmed with `plutil -p` before any Kotlin was touched.
- [x] **The actual proof, run on this machine, not simulated**: launched the packaged `.app`, clicked Check Status (NOT_DETERMINED), clicked Request Camera — **the real macOS consent dialog appeared** — clicked Allow, clicked Check Status again — **status read GRANTED**. A status that flips because a human clicked Allow on a real system dialog is the only thing that proves the ObjC-completion-handler → `NSCondition` → JVM chain doesn't deadlock and doesn't fabricate a result.
- [x] **Microphone**, sharing the camera code path rather than duplicating it (`avStatus`/`avRequestBlocking` in `CameraBridge.kt`, `AVMediaPermissionHandler.camera()`/`.microphone()` on the JVM side — the same shape `AVPermissionHandler` already uses on iOS), so what was verified for camera is literally what microphone runs through.
- [x] **`openSettings()` via `NSWorkspace`**, verified by observation rather than assumption: with System Settings quit (`pgrep` count 0), `openSettings()` brought it to 1 process and the resulting window's title was **`Camera`** — i.e. the `x-apple.systempreferences:…?Privacy_Camera` deep link resolved to the right pane, which also proves the `String` argument survives the JVM → JNA → Kotlin/Native `@CName` boundary intact. `grant-core`'s `jvm()` actual reaches it through a new `DesktopPermissionHandlerRegistry.settingsOpener` hook, so `grant-core` still links no AppKit.

**Tier 2 audit (post-implementation, before merge) — four real defects found and fixed**
- [x] **A CI-breaking test.** `NativeBridgeAbiProbeTest` asserted the dylib always loads. `ci.yml` runs `./gradlew allTests` on **ubuntu-latest**, where no `darwin-aarch64` slice is bundled, so `NativeBridgeLoader.library` is `null` and the assertion fails — as would any Intel Mac. Confirmed by forcing `os.arch=x86_64` into the test JVM: the old assertion failed with `AssertionError`, the rewritten one passes. The fix is not a skip — the non-macOS branch now *asserts* the honest-degradation contract (`library == null`), so the fallback is pinned rather than untested.
- [x] **A false-positive trap in the verification method itself — the most important finding.** Running `GrantDesktopHarness.app/Contents/MacOS/GrantDesktopHarness` directly makes macOS attribute permissions to the **responsible process** (the launching terminal or IDE), not to the app bundle. Measured directly: after `tccutil reset Camera/Microphone dev.brewkits.grant.desktopharness` — i.e. the bundle has *no* TCC record — direct execution reported `CAMERA=GRANTED MICROPHONE=GRANTED` (the IDE's grants) while `open -a … --args --headless` on the same binary reported `CAMERA=NOT_DETERMINED MICROPHONE=NOT_DETERMINED`. A bridge that read nothing at all would look like it worked under the first launch mode. Documented at the top of `CameraHarness.kt` with the exact commands, because this is invisible unless the two modes are compared.
- [x] **Three thread-safety defects on the JVM side**, none of which exist on iOS, where the equivalent registry is populated once on the main thread before any request: `DesktopPermissionHandlerRegistry`'s plain `mutableMapOf` (a `register()` at startup can overlap a `get()` from a request already on `Dispatchers.IO`) → `ConcurrentHashMap`; `settingsOpener` written on one thread and read on another → `@Volatile`; `GrantDesktop.initialize()`'s unguarded flag → `@Synchronized`.
- [x] **A doc claim that no longer matched the code** (`Dispatchers.IO` described as "the default dispatcher"), corrected along with *why* IO is right here: a thread parked on a native wait for however long a human takes to answer a dialog must not come from `Default`'s core-count-sized pool.
- [x] **Deliberate plugin-set divergence, now documented rather than silently inconsistent**: `grant-desktop` gains `dokka` (it has real public API, and it joins the root aggregation), but not `cyclonedx` (every other module's SBOM task binds `releaseRuntimeClasspath`, an Android configuration this module has no target for — copying it would fail at configuration time) and not `kover` (a coverage floor on a thin bridge whose behaviour only a signed `.app` against real TCC can exercise would measure the wrong thing).

- [ ] **Still not verified, and not claimed**: the `DENIED_ALWAYS` mapping from an actual user denial. macOS deliberately refuses synthesised clicks on a TCC dialog, so "Don't Allow" needs a human; the mapping is currently backed only by code inspection (`AVAuthorizationStatus` 1/2 → `DENIED_ALWAYS`) and the JVM-side unit tests. The microphone *dialog* likewise has not been clicked, though its status path is shared with camera's and reads correctly.
- [x] **Publishing wiring** — `grant-desktop` is in `create-grant-maven-bundle-auto.sh`'s `MODULES` and in `grant-bom`, published as a preview with 2.7.0-alpha01 and 3.0.0 (closes #88).
- [x] **Per-permission Settings deep links** — `GrantManager.openSettings(grant)` (2.7.0-alpha01); Microphone opens the Microphone privacy page instead of always Camera.
- [ ] **Still not done, tracked rather than dropped**: location/contacts/calendar handlers; the `macosX64` slice (also newly KGP-deprecated — "target will be removed in a future release" — a second, independent reason not to add it speculatively).

**Tier 2.5 — Windows privacy access — preview implementation**

- [x] In-process C++/WinRT device-class camera/microphone access queries; no registry inference.
- [x] Explicit Windows status API and per-permission Settings navigation; JVM mapping tests.
- [x] Native Windows CI and independent packaged Maven consumer workflow.
- [ ] Interactive privacy-toggle/Settings verification on the intended Windows packaging mode.
- [ ] Native permission requests/MSIX consent integration (separate scope).

Microphone privacy does not map to an existing `ServiceType`, and camera privacy is not
`CAMERA_HARDWARE`. Therefore these checks use `WindowsPrivacyStatus` rather than reporting
hardware/service availability incorrectly. `ServiceManager` remains unchanged.

**Explicitly out of scope, with reasons** (so it isn't re-litigated by assumption): general Linux Desktop support (portal-specific work is planned in [the Linux roadmap](docs/LINUX_ROADMAP.md)), watchOS/tvOS (different problem shape, stays in Backlog below), standalone Kotlin/Native `macosArm64`/`macosX64` klib target (can't be consumed by a Compose Desktop app — this is what `grant-desktop`'s `.dylib`-over-JNA approach sidesteps).

### v2.9.0 — Newest-OS permission coverage

*Origin: an audit of coverage against the newest OS releases, grounded in a connected Android 17 (API 37) device (`pm list permissions -d`, `pm grant`) and the iOS 26.5 SDK/runtime rather than recall. It produced three defect fixes (shipped in #70 and #74) and one genuine gap, below.*

**1. App Tracking Transparency** ✅ *shipped as `grant-tracking`*
- [x] `AppGrant.APP_TRACKING` (21st permission), backed on iOS by `ATTrackingManager` in a **new opt-in module**. The module boundary is forced, not stylistic: linking `AppTrackingTransparency.framework` makes Apple require `NSUserTrackingUsageDescription` in *every* app that links it, so `grant-core` must not — the same isolation reason as `grant-contacts`/`grant-calendar`/`grant-motion` (Issues #38, #45).
- [x] Feasibility verified before writing code, the same check that ruled AlarmKit out: `AppTrackingTransparency.framework/Headers/ATTrackingManager.h` is a real Objective-C header exposing `trackingAuthorizationStatus`, `requestTrackingAuthorizationWithCompletionHandler:` and the 0–3 status enum, so Kotlin/Native cinterop can bind it.
- [x] `restricted` and `denied` both map to `DENIED_ALWAYS` but are logged distinctly, because the remedy differs: `denied` is recoverable in *this app's* settings, `restricted` is a device-wide switch or MDM profile that the app's own settings page cannot change — sending the user there would be a dead end.
- [x] `request()` warns when the app is not foreground-**active**. iOS shows the ATT prompt only in that state; called during launch or from the background it returns the current status with no prompt, and the one ask an install gets is spent. Grant cannot defer the call without guessing a good moment, so it warns rather than silently burning the ask.
- [x] Android is a documented no-op reporting GRANTED — honest, not a stub: cross-app tracking is gated there by `com.google.android.gms.permission.AD_ID`, an *install-time* permission with no runtime prompt to show. Users opt out in system settings, which surfaces as a zeroed advertising ID rather than a permission denial Grant could observe.
- [ ] **Not yet verified on a device.** The status mapping and the foreground-active rule are unit-untestable — `trackingAuthorizationStatus` reads real TCC state a test cannot set, and the prompt needs a human. Must be exercised on a real device before this module is advertised as verified.

**2. Health Connect (Android)** — *deferred: blocked on a design decision, not on effort*

*Deliberately not started. The investigation below is the deliverable for now — it turns out this is an architecture choice with real trade-offs, and picking one unilaterally would have shaped the library in a way that is expensive to undo.*

**Why `RawPermission` cannot absorb this** (unlike every other uncovered Android permission): the ~200 `android.permission.health.*` permissions on API 37 do **not** go through `requestPermissions()` at all. They need `PermissionController.createRequestPermissionResultContract()`, plus a rationale Activity declared with the `androidx.health.connect.action.SHOW_PERMISSIONS_RATIONALE` intent filter. A `RawPermission` routed through the normal path would fail *silently* — the failure mode this library exists to prevent.

**Two constraints in the current design force the choice** (both verified in code):
1. **`GrantPermission` is `sealed`.** A `grant-health` module cannot add a new permission type; only `grant-core` can. Modelling ~200 `AppGrant` enum values is obviously wrong, so a new type is what this actually needs.
2. **Android has no handler registry.** iOS has `IosPermissionHandlerRegistry` and the JVM has `DesktopPermissionHandlerRegistry`, but `PlatformGrantDelegate.android.kt` resolves everything inline. There is no extension point for an opt-in Android module to plug into.

**Option A — add an Android handler registry to `grant-core`.**
Consistent with iOS and JVM, and `grant-health` would then register into it like `grant-contacts` does. Consumers keep the unified `GrantManager` / `GrantHandler` surface: one state machine, one rationale flow, one settings guide.
*Cost:* new public API in `grant-core`'s Android surface, which every consumer inherits and the ABI gate then locks in. Also unresolved: Health Connect's flow is `ActivityResultContract`-based, so it must reach a host Activity — whether the existing `GrantLauncher` abstraction covers that shape, or needs widening, has not been established.

**Option B — `grant-health` exposes its own API, bypassing `GrantManager`.**
Zero blast radius on `grant-core`; nothing to undo if Health Connect's contract changes again.
*Cost:* honest but inconsistent — consumers lose `GrantHandler`'s state machine, rationale and settings-guide handling for health permissions specifically, and have to hand-roll that UX. Two ways to ask for a permission in one library is its own kind of confusion.

**A third constraint that neither option removes:** the consuming app must declare the rationale Activity and (Android 14+) the `<queries>` entry for the Health Connect package in *its own* manifest. A library cannot do that on an app's behalf — the manifest-merger reasons this project already documented for `<uses-permission>` apply here too. So whichever option is chosen, Health Connect will always require setup steps in the host app that no other `AppGrant` needs.

**Recommendation if this is picked up:** start from a real consumer asking for it, and prefer **A** only if that consumer wants the unified handler UX; otherwise **B** is the smaller, more reversible bet. This is also, on current evidence, the least urgent item here — no issue has ever requested it, and it is irrelevant to camera/media apps, which is where Grant's coverage is strongest.

**Deliberately left to `RawPermission`** (all confirmed `dangerous` on API 37, so `checkStatus`/`request` already work on Android today): `READ_MEDIA_AUDIO`, `ACCESS_MEDIA_LOCATION`, `GET_ACCOUNTS`, `BODY_SENSORS`(+`_BACKGROUND`), `RANGING`, `UWB_RANGING`, and the SMS / phone / call-log families. Worth noting in docs that `ACCESS_MEDIA_LOCATION` is the companion to gallery reads (GPS in EXIF) and is **not** auto-granted with `READ_MEDIA_IMAGES`.

**Note on the `RawPermission` escape hatch — it is not symmetric.** On Android it is complete: `checkStatus()` and `request()` both work for any dangerous permission. On iOS `request()` **cannot** work — there is no generic request API, so it logs and returns `NOT_DETERMINED`; the only real route is implementing `PermissionHandler` and registering it via `IosPermissionHandlerRegistry`. So "missing permission X" is a documentation matter on Android and a real gap on iOS.

### v2.4.0 — Production & super-app readiness ✅

*Origin: an audit asking whether the library holds up for production apps, super-apps, and advanced Bluetooth. The Bluetooth path turned out to be correct but over-asking; the blocker was somewhere else entirely.*

**Note on scope vs. the sections below**: this release also carries `grant-core`'s new `js`,
`wasmJs`, and minimal `jvm()` targets — see **Tier 1** and the `jvm()` half of **Tier 2** under
the "v2.8.0" heading further down (originally planned as "v2.6.0" when this note was written;
renumbered twice since as other work — v2.5.0's testing/BOM, then v2.6.0's permission-library
audit — landed ahead of it). That work landed on `main` before this version (2.4.0) was cut, and
Grant's version numbers come from the 11 published modules' `build.gradle.kts` fields, not from
this roadmap's planning buckets — so it ships here, under 2.4.0, not held back to match the label
it was written under. The real macOS TCC bridge
(`grant-desktop`) is verified but stays **unpublished** — it's Gradle-only and deliberately absent
from `create-grant-maven-bundle-auto.sh`'s `MODULES` array, so nothing about it changes what
`grant-core:2.4.0` resolves to on Maven Central.

**1. Multi-process apps got a silent no-op** ✅ *detected and logged*
- [x] Every piece of state bridging a request to its result is `static` — hence **per-process**: `GrantRequestActivity`'s `pendingResults` and `guardOwner`, `PlatformConfig.activity`, the lifecycle-callback guard. The library manifest declares no `android:process`, so that Activity always launches in the **main** process.
- [x] A `request()` from a secondary process (`:miniapp`, `:webview` — the normal super-app shape) puts its `CompletableDeferred` in *that* process's map while the Activity completes a lookup in the main process's empty one. The dialog shows, the user answers, and the caller's `withTimeout` runs its full five minutes before returning the unchanged status with nothing logged.
- [x] Affects the `GrantRequestActivity` fallback only — which is the *default* path, since `setLauncher()` is optional and the fallback exists precisely so apps need not bind one (Issue #53).
- [x] Grant cannot fix it internally: bridging processes needs IPC the consuming app owns. It now **detects** the case (`Application.getProcessName()`, API 28+; silent below, never warning on a guess) and logs the one-line workaround — `setLauncher()` binds to the calling process's own Activity and never touches the static bridge.
- [x] **Verified on a real Android 17 device, with a control — and the first attempt at that control was wrong.** A probe Activity requested CAMERA without `setLauncher()`, once with `android:process=":probe"` and once in the main process, tapping Allow by coordinate in both.

  | Process | Permission actually granted | Caller saw |
  |---|---|---|
  | main | `granted=true` | `GRANTED` after **2.8s** |
  | `:probe` | `granted=true` | **`NO_RESOLUTION` after 120s** |

  Same code, same tap, one variable. The secondary-process caller never learns that the user said yes.

- [x] **A methodology error nearly produced the opposite conclusion, and is recorded because it would recur.** The first control run used a 25-second probe window while the operator was still running `uiautomator dump` to find the button — so the tap landed *after* the window expired, and the main process also reported `NO_RESOLUTION`. That reading suggested the fallback's completion path was broken in a single process, which would have been a more serious (and entirely fictional) bug. Re-running with a 120-second window and a pre-known tap coordinate showed the main process resolving in 2.8s. **A manual-tap experiment must give the operator more time than the code under test allows, or it measures the operator.**
- [x] The advisory added in this milestone is therefore correct as written, and the follow-up it once implied — "fix the fallback's completion path" — is withdrawn: there is nothing wrong with that path in a single process.

**2. Bluetooth granularity** ✅ *shipped*
- [x] `AppGrant.BLUETOOTH` requests `BLUETOOTH_SCAN` + `BLUETOOTH_CONNECT` together. Android 12 split them because they differ in sensitivity: a plain `BLUETOOTH_SCAN` is treated as **location-capable**, `BLUETOOTH_CONNECT` is not. So a connect-only app (POS, car key, scale) carried a location implication for a capability it never used.
- [x] Added `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`. `BLUETOOTH` is unchanged for apps that genuinely do both. Below API 31, connect-only now maps to **nothing** — connecting to an already-paired device never needed a runtime permission there, so the old `ACCESS_FINE_LOCATION` fallback was pure over-ask.
- [x] iOS keeps one handler for all four: it has a single Bluetooth authorization covering scan, connect and advertise. Mirroring the Android split there would invent a distinction the platform does not have.
- [x] `BluetoothGranularityTest` pins the per-API-level mapping; confirmed it bites by reverting connect-only to the combined behaviour.

**3. `neverForLocation` advisory** ✅ *shipped*
- [x] `ManifestValidator` now reads `PackageInfo.requestedPermissionsFlags` and warns once when `BLUETOOTH_SCAN` is requested without `android:usesPermissionFlags="neverForLocation"`. Verified the flag is public API before building on it (`REQUESTED_PERMISSION_NEVER_FOR_LOCATION = 0x10000`, present in the API 35/36/37 platform jars; written as a literal because it postdates this project's compileSdk, the same convention as `ACCESS_LOCAL_NETWORK`).
- [x] A warning, not a status change: the flag is a declaration only the app can make in its own manifest. `null` (flags unavailable, or a test environment) never warns — no guessing.

**Enum ordinals shifted**, and that is recorded rather than hidden: `BLUETOOTH_SCAN`/`BLUETOOTH_CONNECT` are inserted after `BLUETOOTH` rather than appended, because this enum reads as grouped-by-domain and a stranded Bluetooth value at the end would cost every future reader more than a one-time shift. Safe by construction inside Grant — `identifier` is `name` and request history is keyed on `name`, verified by grep — and documented in `MIGRATION_GUIDE.md` for the narrow cases where a consumer persisted an ordinal or mixes binary versions.

## 📋 Backlog / Considering

*Not committed to a version yet — pulled into a milestone when a consumer actually asks.*

- ✅ **Isolate the last three frameworks in `grant-core` — shipped in 3.0.0** (Issue #91). `grant-location` (CoreLocation, incl. the `LOCATION_GPS` check via the new `IosServiceRegistry` and `LocationTemporaryFullAccuracyHandler`), `grant-gallery` (Photos) and `grant-camera` (AVFoundation). Each publishes every target `grant-core` has, with a no-op `initialize()` outside iOS. A missing module fails fast in debug builds. The CI linkage check (`scripts/check-ios-linkage.sh`, camera and core-only probes) landed first and was shown to bite. 3.0.0 also absorbs the Desktop preview that was planned as 2.7.0.
  - *Superseded approach:* the earlier "Opt-in Handler Registration DSL" (PR #39, `GrantFactory.create { location(); camera() }`) relied on K/N DCE alone with the code still in `grant-core`. `docs/ios/APPLE_FRAMEWORK_LINKING_ISSUE.md` §3 records that approach as tested and found insufficient in Issue #38, so it is not the fix.
- **macOS** moved out of this list into v2.8.0 above (camera slice shipped via `grant-desktop`, a JVM/Compose Desktop module — not an `appleMain`/Kotlin-Native-target refactor; that approach was evaluated and superseded, see v2.8.0's Tier 2 notes).
- **watchOS / tvOS targets** — watchOS wants motion + location, but the UIKit-dependent files (`PlatformGrantDelegate.ios.kt`, `PlatformServiceDelegate.ios.kt`, `SimulatorDetector.kt`) must stay iOS-only, so this would still need an `appleMain` split. Each new target also multiplies the publish matrix: the `MODULES` array in `create-grant-maven-bundle-auto.sh`, the eight version bumps, and the bundle's signature-count check all scale with it.
- **Wear OS / Android TV** — minimal permission surface, sensor-only grants; `requestWithCustomUi()` examples for non-phone form factors.
- **System pickers as a first-class API** — the Android Photo Picker (`PICK_IMAGES`) needs no runtime permission at all, and Android 17 extends the same idea to the local network: adopting a system-mediated device picker skips the `ACCESS_LOCAL_NETWORK` prompt entirely. Contact Picker follows the same shape. The platform direction is clear — **pickers are replacing permissions** — so the win is an `AppGrant`-level surface that transparently chooses picker-vs-permission per API level, rather than three separate recipes. Recipes already shipped at `docs/recipes/photo-picker-fallback.md` and in the Contact Picker guidance.
- **iOS XCTest snapshot tests** for the `GrantDialog` Compose UI.
- **`iosX64`'s test suite has never actually executed, here or in CI** — only its klib compiles.
  `runs-on: macos-latest` in `ios.yml` is Apple Silicon (confirmed directly from that job's own
  run log: `iosX64Test` is Kotlin/Native-disabled with `"cannot run on the current host
  (macos-aarch64)"`), and no job here targets GitHub's one remaining hosted x86 Mac image,
  `macos-15-intel` — which is itself the *last* one, retiring with the rest of Intel-Mac hosted
  runners in Fall 2027. Closing this means adding that job before then; after, `iosX64` test
  execution isn't available from GitHub-hosted runners at all — the same pressure that already
  made `grant-compose` drop the `iosX64` target outright in 2.3.0. See the Public API surface section of
  `CONTRIBUTING.md` for the full note.

## ✅ Released

### v3.0.2 (2026-12-25)
- **Android 17 location button**: a one-time warning when `ACCESS_FINE_LOCATION` is declared with
  `onlyForLocationButton`, since `request(LOCATION)` can then only report `PARTIAL_GRANTED`. Status mapping
  is unchanged.
- Docs: the location button and its Google Play declaration, and Android 18's Photo Picker location change
  (`EXTRA_REQUEST_LOCATION_METADATA_ACCESS` in place of `ACCESS_MEDIA_LOCATION`).

### v3.0.1 (2026-12-25)
- **Android `openSettings(grant)`** opens the screen that holds the grant's toggle: Alarms & reminders for
  `SCHEDULE_EXACT_ALARM` (API 31+), Full screen notifications for `USE_FULL_SCREEN_INTENT` (API 34+), and
  the app's notification settings for `NOTIFICATION`. App details stays the default and the fallback.
- `release.yml` marks hyphenated tags as pre-releases; the Maven bundle script shows gpg's real error.
- Demo cards for Exact Alarms and Full-Screen Notifications; POM metadata, README, `CITATION.cff` and
  `SECURITY.md` refreshed.

### v3.0.0 (2026-11-15)
- **Breaking (iOS)**: Location, Gallery and Camera/Microphone moved out of `grant-core` into the opt-in
  `grant-location`, `grant-gallery` and `grant-camera` modules (#91), so a core-only app no longer links
  `CoreLocation`, `Photos` or `AVFoundation` (ITMS-90683 risk). A missing module fails fast in debug builds.
- `IosServiceRegistry`, and a CI linkage check (`scripts/check-ios-linkage.sh`) on real release binaries.
- Absorbs the Desktop preview from 2.7.0-alpha01; `grant-desktop` 3.0.0 is on Maven Central.
- Android: real-clock Activity-start timeout (#95).

### v2.7.0-alpha01 (2026-11-08, pre-release)
- **`grant-desktop` published** (preview): macOS Apple Silicon camera/microphone with the permission request,
  Windows x64 camera/microphone state through `GrantManager` (read-only), pinned by `grant-bom`. Closes #88.
- **`GrantManager.openSettings(grant)`** (additive): Camera and Microphone open their own privacy page.
- **Audit fixes** — Android: `request()` no longer hangs when the system blocks the dialog launch, `checkStatus()`
  no longer waits behind an open dialog, second denial ⇒ `DENIED_ALWAYS`, API<33 notification request, batch and
  launch-guard fixes, `LOCATION_ALWAYS` honours a registered launcher. iOS: `request(LOCATION)` no longer returns
  before the user answers, `checkStatus()` no longer queues behind a pending request. Koin (Android):
  `ServiceManager` no longer crashes without a manual `ServiceFactory.init`.
- **Behaviour changes**: iOS reduced-accuracy location ⇒ `PARTIAL_GRANTED`; iOS `LOCAL_NETWORK` ⇒ `NOT_DETERMINED`;
  uninitialised iOS optional module / unhandled iOS `RawPermission` ⇒ `DENIED_ALWAYS`. See `CHANGELOG.md`.

### v2.6.0 (2026-09-12)
- **`AppGrant.USE_FULL_SCREEN_INTENT`** — Android 14+ special-app-access permission for
  heads-up/lock-screen-covering notifications (incoming calls, alarms), same shape as
  `SCHEDULE_EXACT_ALARM`. No-op `GRANTED` on iOS and below API 34. `AppGrant` now covers 24
  permissions.
- **`GrantHandler.autoRefreshOnForeground()`** — opt-in subscription to the platform's "app
  returned to foreground" signal, real on iOS today (`UIApplicationDidBecomeActiveNotification`).
- **Fixed**: `AppGrant.STORAGE` misclassified Android 14+ "Select photos" partial access as
  `DENIED`/`DENIED_ALWAYS` instead of `PARTIAL_GRANTED` — `isGalleryRead()` omitted `STORAGE`
  despite it sharing `GALLERY`'s exact permission mapping. Same defect class as 2.3.0's
  gallery/location partial-access bugs.
- Doc corrections: `AppGrant.STORAGE`'s KDoc/`GRANTS.md` wrongly claimed iOS treats it as an
  always-`GRANTED` no-op; gallery re-selection (Android 14+) documented as needing no new API.
- `grant-core-koin` line coverage 50% → 87.5%; Kover floor raised to match.

### v2.5.0 (2026-09-05)
- **`grant-testing` module** — official test doubles (`FakeGrantManager`, `FakeServiceManager`,
  `MultiGrantFakeManager`, `FakeGrantStore`), consolidated from seven near-duplicate `internal`
  copies previously living inside `grant-core`'s and five opt-in modules' own `commonTest`
  source sets.
- **`grant-bom` module** — a Maven BOM (Gradle `java-platform`) pinning every published Kotlin
  module to a matching version.
- Purely additive: no existing type, method, or behavior changed.
- **Confirmed live on Maven Central 2026-09-05** — `maven-metadata.xml`'s `<latest>`/`<release>`
  both read 2.5.0.

### v2.4.0 (2026-09-05)
- **Bluetooth granularity**: `AppGrant.BLUETOOTH_SCAN`/`BLUETOOTH_CONNECT` split from the
  combined `BLUETOOTH`, plus a `neverForLocation` manifest advisory.
- **Multi-process advisory**: detects and logs (does not silently time out) a `request()` from a
  secondary process when `GrantRequestActivity`'s fallback dialog host is used without
  `setLauncher()` — verified on a real Android 17 device.
- **`AppGrant.APP_TRACKING`** (new opt-in `grant-tracking` module) — iOS App Tracking
  Transparency, same framework-isolation pattern as `grant-contacts`/`grant-calendar`/etc.
- **`grant-core` now targets the browser** (`js` + `wasmJs`) — real `navigator.permissions`
  checks for Camera, Microphone, Location, Notification; 358/358 tests pass in real headless
  Chrome. First KMP permission library with genuine (non-stub) browser support.
- **Fixed**: `SCHEDULE_EXACT_ALARM` was a silent no-op on Android and a fabricated `GRANTED` on
  iOS 26 (AlarmKit); iOS 17+ write-only calendar access was misreported as denied.
- CI now gates every pull request (`ci.yml`/`ios.yml`/`code-quality.yml`), not just pushes to
  `main`; CodeQL swept and clean (0 open alerts); GitHub Pages serving live Dokka docs at
  [brewkits.dev/Grant](https://brewkits.dev/Grant/) for the first time.
- Gradle bumped to 8.14.4 (ahead of Kotlin 2.5.0's minimum requirement); Kotlin 2.4.10, Koin
  4.2.2, Robolectric 4.16.1 (all merged post-release, before Maven Central upload, so the
  published artifacts already reflect them).
- **Confirmed live on Maven Central 2026-09-05** — `maven-metadata.xml`'s `<latest>`/`<release>`
  both read 2.4.0; `grant-core-jvm` and `grant-tracking` (both new this release) resolve.

### v2.3.0 (2026-07-10)
- **Kotlin 2.4 toolchain** upgrade across all modules.
- **Android 17 support**: `LOCAL_NETWORK` grant wired end-to-end (`AppGrant` now covers 19 permissions).
- Location and gallery status-mapping fixes; Contact Picker guidance added to the docs.
- **`grant-compose` dropped `iosX64`** — Compose Multiplatform 1.11 stopped publishing `iosX64` artifacts. Every other module still ships all three iOS targets.
- Full documentation pass + legacy-OS regression pins.

### v2.2.3 (2026-06-30)
- **Issue #55 follow-up**: in-session `DENIED` → `DENIED_ALWAYS` escalation now resolves correctly without an app restart.

### v2.2.2 (2026-06-26)
- **Issue #55**: a permission request was swallowed after app restart on Android. `checkStatus()` now evaluates `shouldShowRequestPermissionRationale()` first, and request history is persisted through `SharedPreferencesGrantStore` so it survives process death.

### v2.2.1 (2026-06-23)
- **HOTFIX — Issue #53**: the Android system permission dialog never opened when no launcher had been set.

### v2.2.0 (2026-06-08)
- **Issue #45 — two more iOS framework isolations**:
  - **`grant-bluetooth`** — `CoreBluetooth.framework` and the Bluetooth handler/delegate moved out of `grant-core`, so `NSBluetoothAlwaysUsageDescription` is no longer demanded of apps that don't use Bluetooth.
  - **`grant-location-always`** — the `requestAlwaysAuthorization` call path moved out of `grant-core`. Core now invokes only `requestWhenInUseAuthorization`; status checks still map `kCLAuthorizationStatusAuthorizedAlways → GRANTED`. Foreground-only apps are no longer asked for `NSLocationAlwaysAndWhenInUseUsageDescription`.
- An obfuscation approach (`performSelector(NSSelectorFromString("request" + "AlwaysAuthorization"))`) was **rejected** as a review-circumvention technique risking App Store Guideline 2.3.1. Module isolation is the transparent fix.

### v2.1.0 (2026-06-03)
- **`GrantEventListener`** — optional permission-funnel analytics on any handler (`onRequested`, `onGranted`, `onDenied`, `onRationaleShown`, `onSettingsGuideShown`, `onSettingsOpened`).
- **`GrantDialogStrings`** — i18n via `CompositionLocal`; one app-level `GrantDialogStringsProvider` replaces per-callsite string overrides.
- **Breaking (Compose only)**: individual `String` params on `GrantDialog` / `GrantGroupDialog` / `GrantAndServiceDialog` replaced by a single `strings: GrantDialogStrings`.
- **Breaking (iOS custom handler authors only)**: the `IosPermissionHandler` interface renamed to `PermissionHandler`. The registry object keeps its original name, `IosPermissionHandlerRegistry`.
- **Issue #41** — double-denial dead-end on Android: escalates to the settings guide when the OS returns `DENIED` after a rationale was already shown.
- **Issue #33** — `LOCATION_ALWAYS` PARTIAL: fixed a false-positive `onGranted` when background was denied but foreground granted.
- iOS: `requestWithCustomUi()` now emits all listener events; group-handler rationale display made consistent.

### v2.0.0 (2026-05-15)
- **iOS Framework Isolation**: `Contacts.framework`, `EventKit.framework`, `CoreMotion.framework` moved to opt-in modules (`grant-contacts`, `grant-calendar`, `grant-motion`). Apps that don't add these modules never link these frameworks — Apple's static scanner no longer requires the corresponding `NSUsageDescription` keys.
- **New modules**: `grant-contacts`, `grant-calendar`, `grant-motion` as separate Gradle/Maven artifacts.
- **`IosPermissionHandlerRegistry`**: Registry fix — `checkStatus()` for `RawPermission` now correctly dispatches to registered custom handlers.
- **Test suite expanded**: 1131 tests across 6 modules (Android JVM + iOS Simulator), 100% pass rate.
- **Breaking change**: iOS apps using Contacts/Calendar/Motion permissions must add the new optional module and call `initialize()` once. Android is unaffected.

### v1.4.2 (2026-05-13)
- **FINAL FIX**: Resolved 60s timeout in `LOCATION_ALWAYS` flow (Issue #33).
- **Hardening**: Immediate state reset in `GrantRequestActivity` and 10s fail-safe guard.
- **Logic**: Corrected `PARTIAL_GRANTED` upgrade path to allow system dialogs.
- **Android 15**: Optimized transitions and lifecycle handling.

### v1.4.1 (2026-05-12)
- HOTFIX: Initial mitigation for duplicate background location requests.

### v1.4.0 (2026-05-09)
- **Process Death Recovery**: `SavedStateHandle` integration in `GrantRequestActivity`.
- **Activity Launch Guard**: Prevented overlapping Activity instances.
- **IosPermissionHandlerRegistry**: Custom handlers for `RawPermission` on iOS.
- **NEARBY_WIFI_DEVICES**: Full Android 13+ support.
- **Material 3**: Upgraded all Compose dialogs to `BasicAlertDialog`.
- **New APIs**: `requestSuspend()` and `requestFlow()`.

### v1.3.1 (2026-05-05)
- HOTFIX: iOS `request()` mutex deadlock resolution (Issue #29).
- Regression tests for non-reentrant mutex patterns.
