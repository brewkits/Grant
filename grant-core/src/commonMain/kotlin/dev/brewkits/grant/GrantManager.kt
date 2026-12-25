package dev.brewkits.grant

/**
 * Core interface for grant management.
 *
 * This is the ONLY interface that ViewModels and feature modules should depend on.
 * Implementation details are hidden behind this abstraction.
 *
 * **Design Pattern**: Wrapper/Adapter Pattern
 * **Benefits**:
 * - Easy to swap underlying implementation
 * - No coupling between business logic and platform-specific code
 * - Simplified testing (mock this interface)
 *
 * @see DefaultGrantManager for the default implementation
 * @see GrantHandler for ViewModel usage patterns
 */
public interface GrantManager {
    /**
     * Checks the current status of a permission WITHOUT showing any UI.
     *
     * Use this to check before triggering features or to update UI state.
     *
     * **Supports both built-in and custom permissions:**
     * - AppGrant enum values (recommended for common permissions)
     * - RawPermission for custom/platform-specific permissions
     *
     * @param grant The permission to check (AppGrant or RawPermission)
     * @return Current status (GRANTED, DENIED, DENIED_ALWAYS, NOT_DETERMINED)
     *
     * **Example (built-in permission)**:
     * ```kotlin
     * val status = grantManager.checkStatus(AppGrant.CAMERA)
     * if (status == GrantStatus.GRANTED) {
     *     openCamera()
     * }
     * ```
     *
     * **Example (custom permission)**:
     * ```kotlin
     * val customPermission = RawPermission(
     *     identifier = "CUSTOM_FEATURE",
     *     androidPermissions = listOf("com.company.permission.CUSTOM"),
     *     iosUsageKey = "NSCustomUsageDescription"
     * )
     * val status = grantManager.checkStatus(customPermission)
     * ```
     */
    public suspend fun checkStatus(grant: GrantPermission): GrantStatus

    /**
     * Requests a permission from the user.
     *
     * This function will:
     * - Show system permission dialog (if first time or previously denied softly)
     * - Return immediately if already granted
     * - Suspend until user makes a choice
     *
     * **Supports both built-in and custom permissions:**
     * - AppGrant enum values (recommended for common permissions)
     * - RawPermission for custom/platform-specific permissions
     *
     * @param grant The permission to request (AppGrant or RawPermission)
     * @return Status after the request (GRANTED if approved, DENIED/DENIED_ALWAYS if rejected)
     *
     * **Example (built-in permission)**:
     * ```kotlin
     * val result = grantManager.request(AppGrant.CAMERA)
     * when (result) {
     *     GrantStatus.GRANTED -> openCamera()
     *     GrantStatus.DENIED -> showRationaleDialog()
     *     GrantStatus.DENIED_ALWAYS -> showGoToSettingsDialog()
     *     else -> {}
     * }
     * ```
     *
     * **Example (custom permission)**:
     * ```kotlin
     * val customPermission = RawPermission(
     *     identifier = "CUSTOM_FEATURE",
     *     androidPermissions = listOf("com.company.permission.CUSTOM"),
     *     iosUsageKey = "NSCustomUsageDescription"
     * )
     * val result = grantManager.request(customPermission)
     * ```
     */
    public suspend fun request(grant: GrantPermission): GrantStatus

    /**
     * Request multiple grants from the system at once.
     *
     * **Platform Behavior**:
     * - **Android**: Shows a single system dialog flow for all requested grants.
     *   Better UX for related permissions (e.g. FINE + COARSE Location).
     * - **iOS**: Requests each permission sequentially (iOS native behavior).
     *
     * @param grants List of grants to request
     * @return Map of each grant to its final status
     */
    public suspend fun request(grants: List<GrantPermission>): Map<GrantPermission, GrantStatus>

    /**
     * Opens the app's settings page where user can manually enable grants.
     *
     * Use this when grant is DENIED_ALWAYS and must be enabled via Settings.
     *
     * **Platform Behavior**:
     * - Android: Opens App Info > Grants
     * - iOS: Opens Settings > [Your App]
     *
     * **Example**:
     * ```kotlin
     * // In UI when showing "Go to Settings" dialog
     * Button("Open Settings") {
     *     grantManager.openSettings()
     * }
     * ```
     */
    public fun openSettings()

    /**
     * Opens the settings page for [grant] specifically, where the platform can tell them apart.
     *
     * [openSettings] has no idea which permission the user is being sent to fix. On desktop that
     * matters: Windows and macOS keep separate Camera and Microphone privacy pages, and the
     * no-argument call can only open one of them. Handlers call this overload with the grant they
     * are guiding the user through.
     *
     * On Android, exact alarms, full-screen intents and notifications open their own Settings
     * screens, because their toggles are not on the app-details page; every other grant opens
     * app details. iOS and web have a single per-app settings page, so they delegate to
     * [openSettings]. The default implementation also delegates, so existing implementations of
     * [GrantManager] need no change.
     */
    public fun openSettings(grant: GrantPermission) {
        openSettings()
    }

    /**
     * Set the launcher for permission requests.
     * This must be called from the host activity or fragment.
     */
    public fun setLauncher(launcher: GrantLauncher)
}
