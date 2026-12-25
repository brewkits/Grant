package dev.brewkits.grant.impl

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dev.brewkits.grant.AppGrant
import dev.brewkits.grant.GrantPermission
import dev.brewkits.grant.GrantStatus
import dev.brewkits.grant.GrantStore
import dev.brewkits.grant.PlatformConfig
import dev.brewkits.grant.RawPermission
import dev.brewkits.grant.utils.GrantLogger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

import dev.brewkits.grant.utils.ReentrantMutex

import dev.brewkits.grant.GrantLauncher

public actual class PlatformGrantDelegate(
    private val context: Context,
    private val store: GrantStore
) {
    init {
        trackForegroundActivity(context)
    }

    @Volatile
    private var launcher: GrantLauncher? = null
    public actual fun setLauncher(launcher: GrantLauncher) { this.launcher = launcher }

    /**
     * One mutex per permission identifier, so requests for different permissions never
     * serialise against each other.
     *
     * `computeIfAbsent` rather than a surrounding `Mutex`: the invariant that matters is
     * "exactly one [ReentrantMutex] per identifier", and that is precisely what
     * [ConcurrentHashMap.computeIfAbsent] guarantees atomically. The previous code wrapped
     * this — and every [statusCacheMap] read and write — in a single global `mapsMutex`,
     * which serialised *all* permission checks against one another on the hot path while
     * adding nothing the concurrent map did not already provide.
     */
    private val mutexMapInternal = ConcurrentHashMap<String, ReentrantMutex>()

    private fun getMutexFor(identifier: String): ReentrantMutex =
        mutexMapInternal.computeIfAbsent(identifier) { ReentrantMutex() }

    // Notification status cache with timestamp (Android 12 and below)
    @Volatile
    private var notificationStatusCache: Pair<GrantStatus, Long>? = null

    /**
     * Short-lived status cache, bounded by [MAX_TRACKED_IDENTIFIERS].
     *
     * The bound exists because [RawPermission.identifier] is an arbitrary app-supplied string:
     * an app that mints identifiers dynamically would otherwise grow this map — and
     * [mutexMapInternal] with it — without limit for the lifetime of the process. Access-order
     * `LinkedHashMap` + `removeEldestEntry` evicts the least recently used identifier instead.
     * Eviction is safe here because an entry is only a cached *value*; losing it costs one
     * extra OS call, never correctness. [mutexMapInternal] is deliberately NOT evicted the same
     * way — dropping a mutex another coroutine currently holds would break mutual exclusion —
     * see [pruneMutexesIfNeeded].
     */
    private val statusCacheMap: MutableMap<String, Pair<GrantStatus, Long>> =
        Collections.synchronizedMap(
            object : LinkedHashMap<String, Pair<GrantStatus, Long>>(16, 0.75f, true) {
                override fun removeEldestEntry(
                    eldest: MutableMap.MutableEntry<String, Pair<GrantStatus, Long>>,
                ): Boolean = size > MAX_TRACKED_IDENTIFIERS
            }
        )

    /**
     * Drops mutexes for identifiers no longer being tracked, but only ones that are currently
     * unlocked — a held mutex must never be replaced, or two coroutines would each get their
     * own instance and mutual exclusion would silently disappear.
     *
     * Called opportunistically after a status write rather than on a timer: the map only grows
     * when new identifiers appear, so that is the only moment pruning can be needed.
     */
    private fun pruneMutexesIfNeeded() {
        if (mutexMapInternal.size <= MAX_TRACKED_IDENTIFIERS) return
        val live = statusCacheMap.keys.toSet()
        mutexMapInternal.entries.removeIf { (id, mutex) -> id !in live && !mutex.isLocked }
    }

    public companion object {
        private const val TAG = "AndroidGrantDelegate"
        private const val READ_MEDIA_VISUAL_USER_SELECTED = "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"
        // Android 17 (API 37) — string literal because compileSdk 36 predates the constant.
        private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

        // TTL for status cache. Increased for better performance,
        // but invalidated manually on every request.
        private const val STATUS_CACHE_TTL_MS = 1000L

        // Maximum time to wait for the Activity Launch Guard to clear
        private const val GUARD_CLEAR_TIMEOUT_MS = 1000L
        private const val GUARD_RETRY_INTERVAL_MS = 50L

        private const val NOTIFICATION_CACHE_TTL_MS = 200L

        /**
         * How long to wait for GrantRequestActivity to actually start before concluding the
         * system refused the launch. Normally tens of milliseconds, but a busy main thread can
         * delay `onCreate` for seconds — an instrumented run on an emulator measured ~3.8 s
         * between the system's START and the Activity's first lifecycle callback — so 4 s risked
         * reporting a launch as blocked that was merely slow. It only has to beat the 5-minute
         * dialog wait.
         */
        // Internal, not private: the R3 regression test derives its time budget from it.
        internal const val ACTIVITY_START_TIMEOUT_MS = 10_000L
        private const val SYSTEM_DIALOG_TIMEOUT_MS = 300_000L // 5 minutes (matches activity cleanup)

        /**
         * Upper bound on tracked permission identifiers. Comfortably above the 20 [AppGrant]
         * values plus any realistic set of app-defined [RawPermission]s, so a normal app never
         * evicts; it exists to cap an app that mints identifiers dynamically.
         */
        private const val MAX_TRACKED_IDENTIFIERS = 64

        /** One-shot guard for the neverForLocation advisory; see warnIfBluetoothScanLacksNeverForLocation. */
        private val neverForLocationWarned = java.util.concurrent.atomic.AtomicBoolean(false)

        /** One-shot guard for the location-button advisory; see warnIfFineLocationIsButtonOnly. */
        private val locationButtonWarned = java.util.concurrent.atomic.AtomicBoolean(false)

        /** One-shot guard for the multi-process advisory; see warnIfNotMainProcess. */
        private val multiProcessWarned = java.util.concurrent.atomic.AtomicBoolean(false)

        // Tracks which Application instances already have the lifecycle callback below
        // registered, so creating multiple PlatformGrantDelegate instances (e.g. in tests,
        // or if an app constructs its own GrantManager more than once) never double-registers.
        private val activityTrackedApps = Collections.newSetFromMap(WeakHashMap<Application, Boolean>())

        /**
         * Keeps [PlatformConfig.activity] pointed at the current foreground Activity without
         * requiring any wiring from the consuming app. Called both eagerly from [GrantInitializer]
         * (a ContentProvider that runs before any Activity is created — so it never misses the
         * first `onResume()`) and lazily from [PlatformGrantDelegate]'s constructor as a fallback;
         * the [activityTrackedApps] guard makes the second call a no-op once the first succeeds.
         *
         * Without this, apps that follow the documented pattern of providing an *Application*
         * [Context] (e.g. via Koin's `androidContext(this)`) would never have a live Activity
         * reference, so `shouldShowRequestPermissionRationale()` could never be consulted and
         * DENIED vs DENIED_ALWAYS could never be told apart — including the restart scenario
         * fixed in Issue #55, where that check is the only signal that survives process death.
         */
        @Synchronized
        internal fun trackForegroundActivity(context: Context) {
            val application = context.applicationContext as? Application ?: return
            if (!activityTrackedApps.add(application)) return

            application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                override fun onActivityResumed(activity: Activity) {
                    PlatformConfig.activity = activity
                }
                override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
                override fun onActivityStarted(activity: Activity) {}
                override fun onActivityPaused(activity: Activity) {}
                override fun onActivityStopped(activity: Activity) {}
                override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                override fun onActivityDestroyed(activity: Activity) {}
            })
        }
    }

    /**
     * The app's compiled `targetSdkVersion`, used to mirror platform behaviour changes that the
     * OS gates on the target rather than on the device's API level.
     */
    private val targetSdkVersion: Int
        get() = context.applicationInfo.targetSdkVersion

    private fun isPartialGalleryAccessGranted(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return false
        return ContextCompat.checkSelfPermission(context, READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
    }

    /** "Approximate" location granted: COARSE held while the full [AppGrant.LOCATION] set is not. */
    private fun isApproximateLocationGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * Reads the current status. **Takes no mutex.**
     *
     * It used to share the per-permission mutex with [request], which a pending system dialog
     * holds for up to [SYSTEM_DIALOG_TIMEOUT_MS] — so a UI refresh on resume (or any other
     * screen asking "is CAMERA granted?") hung until the user answered. Everything this reads
     * is either an OS query or already thread-safe ([statusCacheMap] is a synchronized map,
     * [store] guards itself), and two concurrent reads at worst both compute the same value, so
     * the lock bought nothing but the hang. The OS state during an open dialog is simply
     * "unchanged", which is exactly what an honest read should report.
     */
    public actual suspend fun checkStatus(grant: GrantPermission): GrantStatus = checkStatusInternal(grant)

    /** Cache lookup + resolution. Safe to call with or without the request mutex held. */
    private fun checkStatusInternal(grant: GrantPermission): GrantStatus {
        val identifier = grant.identifier

        val cached = statusCacheMap[identifier]?.let { (cachedStatus, timestamp) ->
            if (SystemClock.elapsedRealtime() - timestamp < STATUS_CACHE_TTL_MS) cachedStatus else null
        }
        if (cached != null) return cached

        val status = when {
            grant is RawPermission -> resolveRawPermission(grant)
            grant is AppGrant -> resolveAppGrant(grant)
            // GrantPermission is sealed, so this is unreachable; reporting NOT_DETERMINED
            // rather than throwing keeps an unknown future subtype from crashing a caller.
            else -> GrantStatus.NOT_DETERMINED
        }

        statusCacheMap[identifier] = status to SystemClock.elapsedRealtime()
        pruneMutexesIfNeeded()
        return status
    }

    /**
     * The Activity to consult for `shouldShowRequestPermissionRationale()`, or `null` when the
     * app has none in the foreground.
     *
     * [PlatformConfig.activity] is kept current by the lifecycle callback registered in
     * [trackForegroundActivity]; the cast is the fallback for an app that passed an Activity
     * as the delegate's own context.
     */
    private fun activeActivity(): Activity? =
        PlatformConfig.activity ?: (context as? Activity)

    /**
     * Classifies a permission that is not currently granted into DENIED / DENIED_ALWAYS /
     * NOT_DETERMINED.
     *
     * This ordering is the heart of Issue #55 and its follow-up, and was duplicated three
     * times before being extracted here — once per permission shape, with the copies drifting
     * apart in exactly the way that made the original bug hard to see.
     *
     * `shouldShowRequestPermissionRationale()` is consulted **first** because it is the OS's
     * own live signal and survives process death, unlike the request history in [store]. A
     * second in-session denial therefore reads as permanent immediately, instead of being
     * masked by a stale stored DENIED.
     *
     * @param noActivityFallback what to report when the permission was requested before but no
     *   Activity is available to confirm permanence. Defaults to DENIED, which keeps the
     *   rationale path open rather than sending the user to Settings on a guess.
     */
    private fun classifyDenial(
        permissions: List<String>,
        wasRequestedBefore: Boolean,
        noActivityFallback: () -> GrantStatus = { GrantStatus.DENIED },
    ): GrantStatus {
        val activity = activeActivity()
        val canShowRationale = activity != null &&
            permissions.any { activity.shouldShowRequestPermissionRationale(it) }
        return when {
            canShowRationale -> GrantStatus.DENIED
            wasRequestedBefore -> if (activity == null) noActivityFallback() else GrantStatus.DENIED_ALWAYS
            else -> GrantStatus.NOT_DETERMINED
        }
    }

    private fun resolveRawPermission(grant: RawPermission): GrantStatus {
        val permissions = grant.androidPermissions
        if (permissions.all { isGranted(it) }) return GrantStatus.GRANTED

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            isGranted(READ_MEDIA_VISUAL_USER_SELECTED)
        ) {
            return GrantStatus.PARTIAL_GRANTED
        }

        return classifyDenial(permissions, store.isRawPermissionRequested(grant.identifier))
    }

    private fun resolveAppGrant(appGrant: AppGrant): GrantStatus {
        getGrantStatusOverride(appGrant)?.let { return it }

        if (appGrant == AppGrant.LOCATION_ALWAYS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return resolveLocationAlways(appGrant)
        }

        val androidGrants = appGrant.toAndroidGrants()
        // No mapped permission on this API level means nothing to ask for — e.g. GALLERY_ADD_ONLY
        // needs no permission at all under scoped storage on API 29+.
        if (androidGrants.isEmpty()) return GrantStatus.GRANTED

        // Full access is judged on the REQUIRED permissions only — see toRequiredAndroidGrants().
        // Counting READ_MEDIA_VISUAL_USER_SELECTED here misclassified a fully-granted gallery
        // (IMAGES + VIDEO granted, USER_SELECTED not) as denied -> DENIED_ALWAYS
        // (Issue: Lam gallery P0, 2026-07-09).
        val requiredGrants = appGrant.toRequiredAndroidGrants()
        if (requiredGrants.isNotEmpty() && requiredGrants.all { isGranted(it) }) return GrantStatus.GRANTED

        if (appGrant.isGalleryRead() && isPartialGalleryAccessGranted()) return GrantStatus.PARTIAL_GRANTED

        // 2.3.0: the user picked "Approximate" in the OS dialog — COARSE is granted, FINE is not.
        // The app HAS usable (coarse) location, but the all-granted check above fails and the
        // request-history fallback used to escalate this to DENIED_ALWAYS. Same defect class as
        // the gallery USER_SELECTED misclassification. Android 17's dialog makes the
        // Precise/Approximate choice more prominent, so this state is common.
        if (appGrant == AppGrant.LOCATION && isApproximateLocationGranted()) return GrantStatus.PARTIAL_GRANTED

        return classifyDenial(
            permissions = androidGrants,
            wasRequestedBefore = store.isRequestedBefore(appGrant),
            // Requested before and no rationale -> permanently denied. With no Activity to
            // confirm, fall back to the last status actually observed. (Never requested implies
            // getStatus() is null, since setStatus only ever follows setRequested.)
            noActivityFallback = { store.getStatus(appGrant) ?: GrantStatus.DENIED },
        )
    }

    private fun resolveLocationAlways(appGrant: AppGrant): GrantStatus {
        val hasForeground = listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ).all { isGranted(it) }
        val hasBackground = isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION)

        return when {
            hasBackground -> GrantStatus.GRANTED
            hasForeground -> GrantStatus.PARTIAL_GRANTED
            else -> classifyDenial(
                permissions = listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                wasRequestedBefore = store.isRequestedBefore(appGrant),
            )
        }
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private fun AppGrant.isGalleryRead(): Boolean =
        this == AppGrant.GALLERY || this == AppGrant.STORAGE ||
            this == AppGrant.GALLERY_IMAGES_ONLY || this == AppGrant.GALLERY_VIDEO_ONLY

    public actual suspend fun request(grant: GrantPermission): GrantStatus {
        return getMutexFor(grant.identifier).withLock {
            requestInternal(grant)
        }
    }

    public actual suspend fun request(grants: List<GrantPermission>): Map<GrantPermission, GrantStatus> {
        if (grants.isEmpty()) return emptyMap()
        if (grants.size == 1) return mapOf(grants.first() to request(grants.first()))

        val sortedGrants = grants.distinctBy { it.identifier }.sortedBy { it.identifier }
        return lockAllIterative(sortedGrants) {
            requestMultipleInternal(grants)
        }
    }

    private suspend fun <T> lockAllIterative(grants: List<GrantPermission>, block: suspend () -> T): T {
        val chain: suspend () -> T = grants.foldRight(block) { grant, inner ->
            suspend { getMutexFor(grant.identifier).withLock { inner() } }
        }
        return chain()
    }

    private suspend fun requestInternal(grant: GrantPermission): GrantStatus {
        statusCacheMap.remove(grant.identifier)

        var currentStatus = checkStatusInternal(grant)
        if (currentStatus == GrantStatus.GRANTED) return currentStatus

        // SCHEDULE_EXACT_ALARM is NOT a runtime permission — its protectionLevel is
        // `signature|privileged|appop`, so requestPermissions() can never grant it and shows no
        // dialog at all. Verified on a real Android 17 device:
        //   pm grant <pkg> android.permission.SCHEDULE_EXACT_ALARM
        //   -> SecurityException: ... is not a changeable permission type
        // (the same command for CAMERA succeeds).
        //
        // Before this branch existed, request() fell through to requestPermissions(), nothing
        // happened, store.setRequested() marked it asked, and the next checkStatus() escalated
        // it to DENIED_ALWAYS -- sending the user to a Settings page that does not contain the
        // toggle. That is the exact "dead click" this library exists to prevent (Issue #55),
        // reproduced inside Grant's own enum.
        //
        // The platform's actual request flow for special app access is the dedicated Settings
        // screen, so that is what "requesting" means here.
        if (grant == AppGrant.SCHEDULE_EXACT_ALARM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return requestExactAlarmAccess(currentStatus)
        }

        // USE_FULL_SCREEN_INTENT is the same shape as SCHEDULE_EXACT_ALARM above: special app
        // access on API 34+, no requestPermissions() dialog exists for it at all.
        if (grant == AppGrant.USE_FULL_SCREEN_INTENT && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return requestFullScreenIntentAccess(currentStatus)
        }

        // Below API 33 there is no POST_NOTIFICATIONS runtime permission, so there is no dialog to
        // show; the only way to change the state is the app's notification settings screen.
        // Without this branch request() found an empty permission list below and returned
        // silently, the request was never recorded, and a user who had switched notifications
        // off stayed NOT_DETERMINED forever.
        if (grant == AppGrant.NOTIFICATION && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return requestNotificationSettings()
        }

        val allPossiblePermissions = when (grant) {
            is RawPermission -> grant.androidPermissions
            is AppGrant -> grant.toAndroidGrants()
            else -> emptyList()
        }
        
        val androidPermissions = allPossiblePermissions.filter {
            dev.brewkits.grant.util.ManifestValidator.isPermissionDeclared(context, it)
        }

        if (androidPermissions.isEmpty()) {
            return currentStatus
        }

        warnIfBluetoothScanLacksNeverForLocation(androidPermissions)
        warnIfFineLocationIsButtonOnly(androidPermissions)

        if (grant is AppGrant) store.setRequested(grant)
        else if (grant is RawPermission) store.markRawPermissionRequested(grant.identifier)

        // The verdict GrantRequestActivity computed from the live
        // shouldShowRequestPermissionRationale() — see the use after the status re-read below.
        var dialogResult: GrantRequestActivity.GrantResult? = null

        val launcher = this.launcher
        if (launcher != null) {
            val deferred = kotlinx.coroutines.CompletableDeferred<Unit>()
            launcher.launch(androidPermissions) { _ -> deferred.complete(Unit) }
            try {
                withTimeout(SYSTEM_DIALOG_TIMEOUT_MS) { deferred.await() }
            } catch (e: TimeoutCancellationException) {
                // Before CancellationException: this is our own timeout, an outcome to absorb.
                GrantLogger.e(TAG, "System dialog timed out", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                GrantLogger.e(TAG, "System dialog error", e)
            }
        } else {
            // No GrantLauncher registered — fall back to the self-contained transparent
            // GrantRequestActivity so the system dialog still opens without requiring the
            // app to bind a launcher to its Activity/Fragment lifecycle (Issue #53).
            GrantLogger.d(TAG, "No GrantLauncher registered; using GrantRequestActivity fallback.")
            dialogResult = requestViaActivity(androidPermissions)
        }

        // Invalidate cache immediately after system dialog returns
        statusCacheMap.remove(grant.identifier)

        var finalStatus = checkStatusInternal(grant)

        // The dialog's own verdict is authoritative for permanence. The re-read above has to
        // consult an Activity for shouldShowRequestPermissionRationale(), and right after the
        // dialog closes the only Activity that was resumed is the transparent
        // GrantRequestActivity — already finishing, so PlatformConfig.activity hides it. With no
        // Activity to ask, a second denial was downgraded to DENIED and the rationale loop never
        // ended. (Only the Activity fallback reports a verdict; a registered GrantLauncher does not.)
        if (dialogResult == GrantRequestActivity.GrantResult.DENIED_PERMANENTLY &&
            (finalStatus == GrantStatus.DENIED || finalStatus == GrantStatus.NOT_DETERMINED)
        ) {
            finalStatus = GrantStatus.DENIED_ALWAYS
        }

        // Handle 2-step flow for LOCATION_ALWAYS (Android 11+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && 
            grant == AppGrant.LOCATION_ALWAYS && 
            finalStatus == GrantStatus.PARTIAL_GRANTED && 
            currentStatus != GrantStatus.PARTIAL_GRANTED) {
            
            var waitTime = 0L
            while (GrantRequestActivity.isAnyActivityActive() && waitTime < GUARD_CLEAR_TIMEOUT_MS) {
                kotlinx.coroutines.delay(GUARD_RETRY_INTERVAL_MS)
                waitTime += GUARD_RETRY_INTERVAL_MS
            }

            val backgroundPermissions = (grant as AppGrant).toAndroidGrants().filter {
                dev.brewkits.grant.util.ManifestValidator.isPermissionDeclared(context, it)
            }
            
            val bgLauncher = this.launcher
            if (backgroundPermissions.isNotEmpty() && bgLauncher != null) {
                // Same mechanism as step 1. An app that bound its own launcher (multi-process,
                // custom host Activity) must not have the second dialog routed around it.
                awaitViaLauncher(bgLauncher, backgroundPermissions, "LOCATION_ALWAYS background step")
                statusCacheMap.remove(grant.identifier)
                finalStatus = checkStatusInternal(grant)
            } else if (backgroundPermissions.isNotEmpty()) {
                val bgRequestId = GrantRequestActivity.requestGrants(context, backgroundPermissions)
                val bgLaunched = GrantRequestActivity.awaitLaunched(bgRequestId, ACTIVITY_START_TIMEOUT_MS)
                if (!bgLaunched) reportBlockedLaunch(bgRequestId)
                val bgDeferred = if (bgLaunched) GrantRequestActivity.getResultDeferred(bgRequestId) else null
                
                if (bgDeferred != null) {
                    try {
                        withTimeout(SYSTEM_DIALOG_TIMEOUT_MS) { bgDeferred.await() }
                    } catch (e: TimeoutCancellationException) {
                        GrantLogger.w(TAG, "LOCATION_ALWAYS background step timed out: ${e.message}")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        GrantLogger.w(TAG, "LOCATION_ALWAYS background step failed: ${e.message}")
                    } finally {
                        GrantRequestActivity.cleanup(bgRequestId)
                    }
                    statusCacheMap.remove(grant.identifier)
                    finalStatus = checkStatusInternal(grant)
                }
            }
        }

        if (grant is AppGrant) {
            if (finalStatus == GrantStatus.GRANTED) store.clear(grant)
            else store.setStatus(grant, finalStatus)
        }

        return finalStatus
    }

    /** Shows [permissions] through the app's [GrantLauncher] and waits for its callback. */
    private suspend fun awaitViaLauncher(launcher: GrantLauncher, permissions: List<String>, what: String) {
        val deferred = kotlinx.coroutines.CompletableDeferred<Unit>()
        launcher.launch(permissions) { _ -> deferred.complete(Unit) }
        try {
            withTimeout(SYSTEM_DIALOG_TIMEOUT_MS) { deferred.await() }
        } catch (e: TimeoutCancellationException) {
            GrantLogger.w(TAG, "$what timed out: ${e.message}")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            GrantLogger.w(TAG, "$what failed: ${e.message}")
        }
    }

    private suspend fun requestMultipleInternal(grants: List<GrantPermission>): Map<GrantPermission, GrantStatus> {
        grants.forEach { statusCacheMap.remove(it.identifier) }

        val allAndroidPermissions = mutableSetOf<String>()
        grants.forEach { grant ->
            // Special-access grants have no runtime dialog; handing them to requestPermissions()
            // is the dead click the single-request path was fixed to avoid. They need their own
            // Settings screen, which cannot be chained inside one batch dialog.
            if (isSpecialAccess(grant)) {
                GrantLogger.w(
                    TAG,
                    "'${grant.identifier}' has no runtime dialog and was skipped in a batch " +
                        "request; request it individually to open its Settings screen.",
                )
                return@forEach
            }

            val permissions = when (grant) {
                is RawPermission -> grant.androidPermissions
                is AppGrant -> grant.toAndroidGrants()
                else -> emptyList()
            }
            // Filter by manifest BEFORE recording the request, as the single path does. Recording
            // first marked a permission the app never declared as "asked", which then escalated
            // to DENIED_ALWAYS and pointed the user at a Settings toggle that cannot exist.
            val declared = permissions.filter { perm ->
                dev.brewkits.grant.util.ManifestValidator.isPermissionDeclared(context, perm)
            }
            if (declared.isEmpty()) return@forEach

            if (grant is AppGrant) store.setRequested(grant)
            else if (grant is RawPermission) store.markRawPermissionRequested(grant.identifier)
            allAndroidPermissions.addAll(declared)
        }

        if (allAndroidPermissions.isEmpty()) return grants.associateWith { checkStatusInternal(it) }

        val launcher = this.launcher
        if (launcher != null) {
            val deferred = kotlinx.coroutines.CompletableDeferred<Boolean>()
            launcher.launch(allAndroidPermissions.toList()) { _ -> deferred.complete(true) }
            try {
                withTimeout(SYSTEM_DIALOG_TIMEOUT_MS) { deferred.await() }
            } catch (e: TimeoutCancellationException) {
                GrantLogger.e(TAG, "Multi-request timed out", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                GrantLogger.e(TAG, "Multi-request failed", e)
            }
        } else {
            // No GrantLauncher registered — fall back to the self-contained transparent
            // GrantRequestActivity so the system dialog still opens without lifecycle binding (Issue #53).
            GrantLogger.d(TAG, "No GrantLauncher registered; using GrantRequestActivity fallback for multi-request.")
            requestViaActivity(allAndroidPermissions.toList())
        }

        grants.forEach { statusCacheMap.remove(it.identifier) }

        return kotlinx.coroutines.coroutineScope {
            grants.map { grant ->
                async { 
                    val finalStatus = checkStatusInternal(grant)
                    if (grant is AppGrant) {
                        if (finalStatus == GrantStatus.GRANTED) store.clear(grant)
                        else store.setStatus(grant, finalStatus)
                    }
                    grant to finalStatus 
                }
            }.awaitAll().toMap()
        }
    }

    /**
     * Fallback request path used when no [GrantLauncher] has been registered via [setLauncher].
     *
     * Launches the self-contained transparent [GrantRequestActivity], which owns its own
     * [androidx.activity.result.ActivityResultLauncher], so the system permission dialog opens
     * from any context (ViewModel, Repository, etc.) without the app having to bind a launcher
     * to an Activity/Fragment lifecycle. Suspends until the dialog resolves; the caller re-reads
     * the real status via [checkStatus] afterwards. (Issue #53)
     */
    /**
     * Warns once when `request()` runs in a process other than the app's main one.
     *
     * **Why this matters, and why it is a warning rather than a fix:** every piece of state
     * that bridges a request to its result is `static`, and static means *per process*:
     * [GrantRequestActivity]'s `pendingResults` and `guardOwner`, [PlatformConfig.activity],
     * and the lifecycle-callback registration guard. The library manifest declares no
     * `android:process`, so `GrantRequestActivity` always launches in the **main** process.
     *
     * A request issued from a secondary process (`:miniapp`, `:webview`, `:push` — the normal
     * shape of a super-app) therefore puts its `CompletableDeferred` in *that* process's map,
     * while the Activity completes a lookup in the *main* process's map, which is empty. The
     * dialog appears and the user answers, but the caller's `withTimeout` runs its full five
     * minutes and then returns the old status, with nothing logged. A silent no-op — the exact
     * failure class this library exists to prevent, visible only in multi-process apps.
     *
     * Grant cannot fix that from inside: bridging processes needs IPC the consuming app has to
     * own. What it can do is stop the failure being silent, and name the one-line workaround —
     * `setLauncher()` binds an `ActivityResultLauncher` from the calling process's own
     * Activity, which never touches this static state.
     *
     * Only the [GrantRequestActivity] fallback path is affected, so this is checked there
     * rather than on every request.
     */
    private fun warnIfNotMainProcess() {
        if (!multiProcessWarned.compareAndSet(false, true)) return

        val processName = currentProcessName() ?: return  // unknown: never warn on a guess
        if (processName == context.packageName) return

        GrantLogger.w(
            TAG,
            "request() is running in process '$processName', but GrantRequestActivity always " +
                "launches in the main process ('${context.packageName}') — the library manifest " +
                "declares no android:process. The pending-result map bridging the two is static, " +
                "so it is per-process: this request will time out after " +
                "${SYSTEM_DIALOG_TIMEOUT_MS / 60_000} minutes and report the unchanged status " +
                "even if the user grants the permission. Call " +
                "GrantManager.setLauncher(...) from this process with an ActivityResultLauncher " +
                "bound to its own Activity; that path does not use the static bridge.",
        )
    }

    /**
     * The current process name, or `null` when it cannot be established.
     *
     * `Application.getProcessName()` is API 28+; below that there is no public API, and the
     * usual workarounds (reading /proc, reflecting into ActivityThread, scanning
     * `getRunningAppProcesses`) are either unreliable or restricted. Returning `null` there
     * means the advisory is simply not emitted on API 26-27 — better than warning on a guess.
     */
    private fun currentProcessName(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                Application.getProcessName()
            } catch (e: Exception) {
                null
            }
        } else {
            null
        }

    /**
     * The system did not start the dialog Activity. Verified on an Android 14 emulator: with no
     * visible Activity the platform aborts the launch (`BAL_BLOCK`) without throwing. Logged at
     * ERROR so it reaches crash reporting; the caller gets the unchanged status instead of a
     * multi-minute hang that also held the permission mutex.
     */
    private fun reportBlockedLaunch(requestId: String) {
        GrantLogger.e(
            TAG,
            "The permission dialog did not start within ${ACTIVITY_START_TIMEOUT_MS}ms. Android " +
                "blocks Activity launches from the background, so request() was aborted. Call " +
                "request() while one of the app's Activities is visible (or bind a GrantLauncher).",
        )
        GrantRequestActivity.cleanup(requestId)
    }

    private suspend fun requestViaActivity(androidPermissions: List<String>): GrantRequestActivity.GrantResult? {
        warnIfNotMainProcess()
        val requestId = GrantRequestActivity.requestGrants(context, androidPermissions)
        if (!GrantRequestActivity.awaitLaunched(requestId, ACTIVITY_START_TIMEOUT_MS)) {
            reportBlockedLaunch(requestId)
            return null
        }
        val deferred = GrantRequestActivity.getResultDeferred(requestId)
        if (deferred == null) {
            // Should not happen now that requestGrants() always leaves an entry for the
            // caller, including on the yield path. Returning quietly here is what previously
            // turned a lost launch-guard race into a request that silently never prompted,
            // so it is logged rather than swallowed.
            GrantLogger.w(
                TAG,
                "No pending result for request $requestId — the system dialog was never " +
                    "shown. Reporting the current status unchanged.",
            )
            return null
        }
        return try {
            withTimeout(SYSTEM_DIALOG_TIMEOUT_MS) { deferred.await() }
        } catch (e: TimeoutCancellationException) {
            // Must be caught BEFORE CancellationException — it is a subclass. This one is our
            // own timeout firing (the user never answered the dialog), which is a normal
            // outcome to absorb; a plain CancellationException means the caller's scope died
            // and must propagate.
            GrantLogger.e(TAG, "GrantRequestActivity fallback timed out", e)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            GrantLogger.e(TAG, "GrantRequestActivity fallback error", e)
            null
        } finally {
            GrantRequestActivity.cleanup(requestId)
        }
    }

    /**
     * Sends the user to the "Alarms & reminders" special-access screen, which is the platform's
     * actual request flow for [AppGrant.SCHEDULE_EXACT_ALARM] — see the call site in
     * [requestInternal] for why `requestPermissions()` cannot work for it.
     *
     * Returns [currentStatus] unchanged: the user is now in Settings and nothing has been
     * decided yet. This mirrors [openSettings], and like it the host is expected to re-read the
     * status when the app resumes — `GrantHandler.onReturnFromSettings()` (or `refreshStatus()`)
     * exists for exactly that. Blocking here to await a Settings round trip would mean guessing
     * when the user is finished; the resume signal the host already has is the honest one.
     */
    /**
     * Warns once when the app requests `BLUETOOTH_SCAN` without declaring
     * `android:usesPermissionFlags="neverForLocation"`.
     *
     * Android treats a plain `BLUETOOTH_SCAN` as location-capable, because scan results reveal
     * nearby devices. An app that does not derive location from them is expected to opt out,
     * and most developers only discover this during a Play review or a privacy audit — long
     * after the permission was wired in.
     *
     * A warning rather than a status change: the app is not broken, and the flag is a
     * declaration only the app itself can make in its own manifest. Logged at most once per
     * process so a repeated request does not turn into log noise.
     */
    private fun warnIfBluetoothScanLacksNeverForLocation(androidPermissions: List<String>) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (Manifest.permission.BLUETOOTH_SCAN !in androidPermissions) return
        if (!neverForLocationWarned.compareAndSet(false, true)) return

        // null means "cannot establish" (flags unavailable, or a test environment that does
        // not model them) — never warn on a guess.
        if (dev.brewkits.grant.util.ManifestValidator.isBluetoothScanNeverForLocation(context) == false) {
            GrantLogger.w(
                TAG,
                "BLUETOOTH_SCAN is declared without android:usesPermissionFlags=\"neverForLocation\". " +
                    "Android therefore treats this app as able to derive physical location from " +
                    "scan results. If it does not, add that flag to the <uses-permission> entry " +
                    "to drop the location implication. If your app only connects to already-paired " +
                    "devices, AppGrant.BLUETOOTH_CONNECT avoids requesting BLUETOOTH_SCAN entirely.",
            )
        }
    }

    /**
     * Warns once when the app requests `ACCESS_FINE_LOCATION` on Android 17+ but declared it
     * with `android:usesPermissionFlags="onlyForLocationButton"`.
     *
     * With that flag the runtime dialog can only give approximate location, so
     * `request(LOCATION)` ends at `PARTIAL_GRANTED` at best, and precise location comes only
     * from the system location button. A warning rather than a status change: what the
     * platform does with the FINE half of the request is not something Grant should guess
     * at, and the flag is the app's own, deliberate declaration.
     */
    private fun warnIfFineLocationIsButtonOnly(androidPermissions: List<String>) {
        val validator = dev.brewkits.grant.util.ManifestValidator
        val shouldWarn = validator.shouldWarnFineLocationIsButtonOnly(Build.VERSION.SDK_INT, androidPermissions) {
            validator.isFineLocationOnlyForLocationButton(context)
        }
        if (!shouldWarn) return
        if (!locationButtonWarned.compareAndSet(false, true)) return
        GrantLogger.w(
            TAG,
            "ACCESS_FINE_LOCATION is declared with android:usesPermissionFlags=\"onlyForLocationButton\". " +
                "The permission dialog can then grant approximate location only, so request(LOCATION) " +
                "reports PARTIAL_GRANTED at best. For precise location, show the system location " +
                "button (androidx.core:core-locationbutton); its grant lasts for the session.",
        )
    }

    /** Grants whose state is changed on a Settings screen rather than a runtime dialog. */
    private fun isSpecialAccess(grant: GrantPermission): Boolean = grant is AppGrant && when (grant) {
        AppGrant.SCHEDULE_EXACT_ALARM -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        AppGrant.USE_FULL_SCREEN_INTENT -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        AppGrant.NOTIFICATION -> Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        else -> false
    }

    /**
     * API < 33 notification "request": records that the user was asked, drops both status
     * caches, opens the app's notification settings, and reports the resulting status — which is
     * DENIED_ALWAYS while notifications are off — rather than the stale pre-request value.
     * Returning the stale NOT_DETERMINED would make a caller retry, reopening Settings forever.
     */
    private fun requestNotificationSettings(): GrantStatus {
        store.setRequested(AppGrant.NOTIFICATION)
        statusCacheMap.remove(AppGrant.NOTIFICATION.identifier)
        notificationStatusCache = null

        try {
            val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            GrantLogger.i(
                TAG,
                "Opened the notification settings screen (no runtime dialog below API 33). " +
                    "Re-read the status when your app resumes.",
            )
        } catch (e: Exception) {
            GrantLogger.e(TAG, "Could not open the notification settings screen", e)
        }
        return checkStatusInternal(AppGrant.NOTIFICATION)
    }

    private fun requestExactAlarmAccess(currentStatus: GrantStatus): GrantStatus {
        store.setRequested(AppGrant.SCHEDULE_EXACT_ALARM)
        statusCacheMap.remove(AppGrant.SCHEDULE_EXACT_ALARM.identifier)

        return try {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                android.net.Uri.fromParts("package", context.packageName, null)
            ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            GrantLogger.i(
                TAG,
                "Opened the exact-alarm settings screen. Re-read the status when your app " +
                    "resumes (GrantHandler.onReturnFromSettings()); this call cannot observe " +
                    "the user's choice itself.",
            )
            currentStatus
        } catch (e: Exception) {
            // Some builds (and most work profiles) do not expose the screen at all. Reporting
            // the unchanged status and logging beats pretending the request happened.
            GrantLogger.e(TAG, "Could not open the exact-alarm settings screen", e)
            currentStatus
        }
    }

    /**
     * Sends the user to the "Full screen notifications" special-access screen, the platform's
     * actual request flow for [AppGrant.USE_FULL_SCREEN_INTENT] — see the call site in
     * [requestInternal] for why `requestPermissions()` cannot work for it. Mirrors
     * [requestExactAlarmAccess] exactly, including the "unchanged status, re-read on resume"
     * contract.
     */
    private fun requestFullScreenIntentAccess(currentStatus: GrantStatus): GrantStatus {
        store.setRequested(AppGrant.USE_FULL_SCREEN_INTENT)
        statusCacheMap.remove(AppGrant.USE_FULL_SCREEN_INTENT.identifier)

        return try {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                android.net.Uri.fromParts("package", context.packageName, null)
            ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
            GrantLogger.i(
                TAG,
                "Opened the full-screen-intent settings screen. Re-read the status when your " +
                    "app resumes (GrantHandler.onReturnFromSettings()); this call cannot " +
                    "observe the user's choice itself.",
            )
            currentStatus
        } catch (e: Exception) {
            GrantLogger.e(TAG, "Could not open the full-screen-intent settings screen", e)
            currentStatus
        }
    }

    /**
     * Opens the Settings screen that actually holds [grant]'s toggle, falling back to the
     * app-details page.
     *
     * Most runtime permissions live on the app-details page, so that stays the default. Three
     * grants live elsewhere, and sending the user to app details for them is a dead end:
     * - [AppGrant.SCHEDULE_EXACT_ALARM] (API 31+): the "Alarms & reminders" special-access screen.
     * - [AppGrant.USE_FULL_SCREEN_INTENT] (API 34+): the "Full screen notifications" screen.
     * - [AppGrant.NOTIFICATION]: the app's notification settings, where the switch is on every
     *   supported API level (app details only links to it).
     *
     * Some builds and work profiles do not expose those screens; when starting one fails, the
     * app-details page opens instead, so a settings-guide flow never ends with nothing on screen.
     */
    public actual fun openSettings(grant: GrantPermission) {
        val intent = grantSettingsIntent(grant) ?: return openSettings()
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            GrantLogger.w(TAG, "Could not open the settings screen for ${grant.identifier}; opening app details instead")
            openSettings()
        }
    }

    /** The grant-specific Settings intent, or null when the app-details page is the right one. */
    private fun grantSettingsIntent(grant: GrantPermission): android.content.Intent? {
        if (grant !is AppGrant) return null
        val packageUri = android.net.Uri.fromParts("package", context.packageName, null)
        val intent = when (grant) {
            AppGrant.SCHEDULE_EXACT_ALARM ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri)
                } else null
            AppGrant.USE_FULL_SCREEN_INTENT ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri)
                } else null
            AppGrant.NOTIFICATION ->
                android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
            else -> null
        }
        return intent?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    public actual fun openSettings() {
        try {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.fromParts("package", context.packageName, null)
            ).apply { addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(intent)
        } catch (e: Exception) {
            GrantLogger.e(TAG, "Failed to open settings", e)
        }
    }

    private fun getGrantStatusOverride(grant: AppGrant): GrantStatus? {
        return when (grant) {
            AppGrant.SCHEDULE_EXACT_ALARM -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager
                    // DENIED, deliberately not DENIED_ALWAYS. Special app access has no
                    // permanent-denial state: the toggle stays available in Settings forever and
                    // Grant can re-open that exact screen on every request (see
                    // requestExactAlarmAccess). DENIED_ALWAYS would instead drive GrantHandler
                    // down the settings-guide path, whose openSettings() lands on the app-details
                    // page -- which does not contain this toggle. DENIED drives the rationale
                    // path, and re-requesting reopens the correct screen.
                    if (alarmManager != null && alarmManager.canScheduleExactAlarms()) GrantStatus.GRANTED
                    else if (store.isRequestedBefore(grant)) GrantStatus.DENIED else GrantStatus.NOT_DETERMINED
                } else GrantStatus.GRANTED
            }
            AppGrant.NOTIFICATION -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    notificationStatusCache?.let { (status, time) -> if (SystemClock.elapsedRealtime() - time < NOTIFICATION_CACHE_TTL_MS) return status }
                    val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
                    val status = if (enabled) GrantStatus.GRANTED else if (store.isRequestedBefore(grant)) GrantStatus.DENIED_ALWAYS else GrantStatus.NOT_DETERMINED
                    notificationStatusCache = status to SystemClock.elapsedRealtime()
                    status
                } else null
            }
            AppGrant.USE_FULL_SCREEN_INTENT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                    // DENIED, deliberately not DENIED_ALWAYS — same reasoning as
                    // SCHEDULE_EXACT_ALARM above: special app access has no permanent-denial
                    // state, the toggle stays in Settings forever, and re-requesting reopens the
                    // exact same screen (see requestFullScreenIntentAccess()). DENIED_ALWAYS
                    // would instead route through the settings-guide's openSettings(), which
                    // lands on the app-details page — no such toggle lives there.
                    if (notificationManager != null && notificationManager.canUseFullScreenIntent()) GrantStatus.GRANTED
                    else if (store.isRequestedBefore(grant)) GrantStatus.DENIED else GrantStatus.NOT_DETERMINED
                } else GrantStatus.GRANTED
            }
            else -> null
        }
    }

    /**
     * The permissions that must be granted for a [GrantStatus.GRANTED] (full-access) verdict.
     *
     * Differs from [toAndroidGrants] only for the gallery grants on API 34+:
     * `READ_MEDIA_VISUAL_USER_SELECTED` belongs in the REQUEST array (it is what makes the
     * Android 14 "Select photos" option appear in the system dialog) but must NOT gate full
     * access. The OS can grant `READ_MEDIA_IMAGES` + `READ_MEDIA_VIDEO` while leaving
     * `USER_SELECTED` denied (ADB `pm grant`, MDM policy, permission auto-reset edge states) —
     * that IS full access. Counting it made [checkStatus] report a fully-granted gallery as
     * denied, and the store-requested fallback escalated that to DENIED_ALWAYS
     * (found via the Lam gallery P0, 2026-07-09). `USER_SELECTED` granted alone is
     * partial access, handled by [isPartialGalleryAccessGranted].
     */
    internal fun AppGrant.toRequiredAndroidGrants(): List<String> =
        toAndroidGrants().filterNot { it == READ_MEDIA_VISUAL_USER_SELECTED }

    internal fun AppGrant.toAndroidGrants(): List<String> {
        return when (this) {
            AppGrant.CAMERA -> listOf(Manifest.permission.CAMERA)
            AppGrant.GALLERY, AppGrant.STORAGE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) 
                    listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, READ_MEDIA_VISUAL_USER_SELECTED)
                else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            // Save-only media access. Scoped storage (API 29+) lets an app insert into its own
            // MediaStore collections with no permission at all, so the list is empty there and
            // checkStatus reports GRANTED without ever showing a prompt. Only API 26-28 needs
            // WRITE_EXTERNAL_STORAGE. minSdk is 26, so no branch below that is required.
            AppGrant.GALLERY_ADD_ONLY -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) emptyList()
                else listOf(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            AppGrant.GALLERY_IMAGES_ONLY -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) 
                    listOf(Manifest.permission.READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED)
                else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                    listOf(Manifest.permission.READ_MEDIA_IMAGES)
                else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            AppGrant.GALLERY_VIDEO_ONLY -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.READ_MEDIA_VIDEO)
                else listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
            AppGrant.LOCATION -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            AppGrant.LOCATION_ALWAYS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val hasForeground = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).all {
                        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                    }
                    if (hasForeground) listOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    else listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                    listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
            AppGrant.NOTIFICATION -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
            AppGrant.SCHEDULE_EXACT_ALARM -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.SCHEDULE_EXACT_ALARM) else emptyList()
            AppGrant.BLUETOOTH -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT) else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
            // Scanning is the half that genuinely needed ACCESS_FINE_LOCATION before API 31 —
            // the platform could infer position from nearby-device results, which is exactly
            // why API 31 introduced BLUETOOTH_SCAN with its neverForLocation opt-out.
            AppGrant.BLUETOOTH_SCAN -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.BLUETOOTH_SCAN) else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
            // Connecting to an ALREADY-PAIRED device needed no runtime permission before API
            // 31: BLUETOOTH and BLUETOOTH_ADMIN are install-time. An empty list makes
            // checkStatus report GRANTED without a prompt, which is the honest answer — the OS
            // does not gate this there. Requesting ACCESS_FINE_LOCATION instead (as AppGrant
            // .BLUETOOTH still must, because it also covers scanning) would ask a connect-only
            // app for location it never needs.
            AppGrant.BLUETOOTH_CONNECT -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyList()
            AppGrant.BLUETOOTH_ADVERTISE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.BLUETOOTH_ADVERTISE) else emptyList()
            AppGrant.MICROPHONE -> listOf(Manifest.permission.RECORD_AUDIO)
            AppGrant.CONTACTS -> listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
            AppGrant.READ_CONTACTS -> listOf(Manifest.permission.READ_CONTACTS)
            AppGrant.CALENDAR -> listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
            AppGrant.READ_CALENDAR -> listOf(Manifest.permission.READ_CALENDAR)
            AppGrant.MOTION -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) listOf(Manifest.permission.ACTIVITY_RECOGNITION) else listOf("com.google.android.gms.permission.ACTIVITY_RECOGNITION")
            AppGrant.NEARBY_WIFI_DEVICES -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.NEARBY_WIFI_DEVICES) else listOf(Manifest.permission.ACCESS_FINE_LOCATION)
            // Android 17 (API 37) local-network runtime permission. String literal + numeric
            // API check because compileSdk 36 has neither the Manifest constant nor the
            // VERSION_CODES entry — same convention as READ_MEDIA_VISUAL_USER_SELECTED above.
            //
            // Gated on the app's targetSdkVersion as well as the device's API level, because
            // the platform gates enforcement on the target: ACCESS_LOCAL_NETWORK appears only
            // in "Behavior changes: apps targeting Android 17 or higher", NOT in the "all apps"
            // list. An app targeting API 36 keeps working on the local network on an Android 17
            // device without holding the permission — and, targeting 36, has no reason to
            // declare it. Mapping it there anyway made checkSelfPermission fail for an
            // undeclared permission and escalated a working feature to DENIED_ALWAYS, sending
            // the user to Settings to find a toggle that is not listed.
            //
            // Not a rare combination: Play requires a recent targetSdk but not the newest, so
            // "targets 36, runs on 17" is the norm for roughly a year after each release.
            //
            // Either condition failing → empty list → checkStatus reports GRANTED (no-op).
            // Android has no runtime permission for cross-app tracking. The advertising ID is
            // gated by com.google.android.gms.permission.AD_ID, which is install-time (normal)
            // — auto-granted, with no dialog to show. An empty list makes checkStatus report
            // GRANTED without prompting, which is honest: the OS does not gate this at runtime.
            // Users opt out in system settings, and that surfaces as a zeroed advertising ID,
            // not as a permission denial Grant could observe.
            AppGrant.APP_TRACKING -> emptyList()
            AppGrant.LOCAL_NETWORK ->
                if (Build.VERSION.SDK_INT >= 37 && targetSdkVersion >= 37) listOf(ACCESS_LOCAL_NETWORK)
                else emptyList()
            // A normal (install-time) permission through API 33; API 34 turned it into special
            // access with no requestPermissions() dialog at all — see requestInternal()'s
            // dedicated branch and getGrantStatusOverride() for the real check/request flow.
            // Kept here (as SCHEDULE_EXACT_ALARM is) for callers that introspect the mapping.
            AppGrant.USE_FULL_SCREEN_INTENT ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
                    listOf(Manifest.permission.USE_FULL_SCREEN_INTENT)
                else emptyList()
        }
    }
}
