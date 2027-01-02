package dev.brewkits.grant

/**
 * Observer for permission flow events across [GrantHandler], [GrantGroupHandler],
 * and [GrantAndServiceHandler].
 *
 * Attach a listener to track the user's journey through the permission funnel —
 * useful for analytics, logging, or A/B testing rationale copy.
 *
 * All callbacks are invoked on the coroutine dispatcher that drives the handler
 * (typically the `Main` dispatcher via `viewModelScope`).
 *
 * **Usage with GrantHandler:**
 * ```kotlin
 * val cameraGrant = GrantHandler(
 *     grantManager  = grantManager,
 *     grant         = AppGrant.CAMERA,
 *     scope         = viewModelScope,
 *     eventListener = object : GrantEventListener {
 *         override fun onGranted(grant: GrantPermission, status: GrantStatus) {
 *             analytics.track("camera_granted")
 *         }
 *         override fun onDenied(grant: GrantPermission, status: GrantStatus) {
 *             analytics.track("camera_denied", mapOf("permanent" to (status == GrantStatus.DENIED_ALWAYS)))
 *         }
 *     }
 * )
 * ```
 *
 * **Usage with GrantGroupHandler:**
 * ```kotlin
 * val locationGroup = GrantGroupHandler(
 *     grantManager  = grantManager,
 *     grants        = listOf(AppGrant.LOCATION, AppGrant.LOCATION_ALWAYS),
 *     scope         = viewModelScope,
 *     eventListener = MyAnalyticsGrantListener()
 * )
 * ```
 *
 * Implement only the callbacks you care about — every function has a default
 * no-op body so you are never forced to override all of them.
 */
public interface GrantEventListener {

    /**
     * Called when a permission request flow is initiated (after the initial
     * [GrantManager.checkStatus] completes and the state machine starts).
     *
     * @param grant  The permission being requested.
     * @param status The status returned by [GrantManager.checkStatus] at the
     *               start of the flow (e.g. [GrantStatus.NOT_DETERMINED] or
     *               [GrantStatus.DENIED]).
     */
    public fun onRequested(grant: GrantPermission, status: GrantStatus): Unit = Unit

    /**
     * Called when the permission is fully satisfied — the user granted access
     * either via the system dialog or by returning from Settings.
     *
     * @param grant  The permission that was granted.
     * @param status [GrantStatus.GRANTED] or [GrantStatus.PARTIAL_GRANTED].
     */
    public fun onGranted(grant: GrantPermission, status: GrantStatus): Unit = Unit

    /**
     * Called when the flow ends without the user granting the permission.
     *
     * Covers two terminal states:
     * - [GrantStatus.DENIED] — user tapped "Deny" (soft denial, can request again).
     * - [GrantStatus.DENIED_ALWAYS] — permanently denied; user must go to Settings.
     *
     * @param grant  The permission that was denied.
     * @param status [GrantStatus.DENIED] or [GrantStatus.DENIED_ALWAYS].
     */
    public fun onDenied(grant: GrantPermission, status: GrantStatus): Unit = Unit

    /**
     * Called when the rationale dialog is shown to the user.
     *
     * Only fires on platforms where rationale is supported (Android).
     * Useful for measuring rationale effectiveness.
     *
     * @param grant The permission for which the rationale is displayed.
     */
    public fun onRationaleShown(grant: GrantPermission): Unit = Unit

    /**
     * Called when the settings guide dialog is shown to the user
     * (i.e. the permission is permanently denied and the user needs to go to Settings).
     *
     * @param grant The permission that requires a settings change.
     */
    public fun onSettingsGuideShown(grant: GrantPermission): Unit = Unit

    /**
     * Called when the user confirms the settings guide and the library opens
     * the app's system settings page via [GrantManager.openSettings].
     *
     * @param grant The permission for which settings were opened.
     */
    public fun onSettingsOpened(grant: GrantPermission): Unit = Unit

    /**
     * Called when a flow ends because something in it threw: [GrantManager], or one of your own
     * callbacks running inside the flow (`onGranted`, `onAllGranted`, `onShowRationale`,
     * `onShowSettings`). The handler does not rethrow:
     * `requestSuspend` returns the last known status, so this is the only way to tell that
     * status apart from a real answer. A group request reports each grant of the group.
     *
     * Since 3.1.0.
     *
     * @param grant The permission whose flow failed.
     * @param error What was thrown.
     */
    public fun onError(grant: GrantPermission, error: Throwable): Unit = Unit

    /**
     * Called when a new request is dropped because one is already running on the same handler.
     * The dropped call's `onGranted` callback is never invoked.
     *
     * Since 3.1.0.
     *
     * @param grant The permission whose request was dropped.
     */
    public fun onRequestIgnored(grant: GrantPermission): Unit = Unit
}
