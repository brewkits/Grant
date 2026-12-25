package dev.brewkits.grant.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dev.brewkits.grant.AppGrant
import dev.brewkits.grant.utils.GrantLogger

/**
 * Utility for validating manifest permissions declarations.
 *
 * Helps developers catch missing manifest declarations at runtime.
 */
public object ManifestValidator {
    private const val TAG = "ManifestValidator"

    /**
     * Check if a specific permission is declared in AndroidManifest.xml
     *
     * @param context Android context
     * @param permission Permission string (e.g., "android.permission.CAMERA")
     * @return true if permission is declared in manifest
     */
    public fun isPermissionDeclared(context: Context, permission: String): Boolean {
        return try {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            }
            packageInfo.requestedPermissions?.contains(permission) == true
        } catch (e: Exception) {
            // "Cannot tell" is reported as "not declared", which makes request() skip the
            // permission — so say why instead of leaving a silently missing dialog.
            GrantLogger.e(TAG, "Could not read the manifest to check '$permission'", e)
            false
        }
    }

    /**
     * Whether `BLUETOOTH_SCAN` is declared with `android:usesPermissionFlags="neverForLocation"`.
     *
     * Android treats a plain `BLUETOOTH_SCAN` as capable of deriving physical location — scan
     * results reveal which devices are nearby — so an app that does not derive location is
     * expected to opt out:
     * ```xml
     * <uses-permission android:name="android.permission.BLUETOOTH_SCAN"
     *     android:usesPermissionFlags="neverForLocation" />
     * ```
     * Without the flag, the app carries a location implication reviewers and users can see,
     * for a capability it may never use.
     *
     * Read from [android.content.pm.PackageInfo.requestedPermissionsFlags], which is public
     * API. `REQUESTED_PERMISSION_NEVER_FOR_LOCATION` is spelled as its literal `0x10000`
     * because the constant is not in this project's `compileSdk` — the same convention already
     * used for `ACCESS_LOCAL_NETWORK` and `READ_MEDIA_VISUAL_USER_SELECTED`.
     *
     * Returns `null` when the answer cannot be established — the permission is not declared at
     * all, the arrays are absent, or the lookup failed. `null` means "unknown", deliberately
     * distinct from `false` ("declared, and the flag is missing"), so a caller never warns on
     * a guess.
     */
    internal fun isBluetoothScanNeverForLocation(context: Context): Boolean? =
        requestedPermissionFlag(context, BLUETOOTH_SCAN_PERMISSION, REQUESTED_PERMISSION_NEVER_FOR_LOCATION)

    /**
     * Reads one `usesPermissionFlags` bit for one declared permission from this app's own
     * [android.content.pm.PackageInfo]. `null` when it cannot be established.
     */
    private fun requestedPermissionFlag(context: Context, permission: String, flag: Int): Boolean? {
        // Same test-environment bypass as isPermissionDeclared: Robolectric's package manager
        // does not model permission flags, so any answer here would be an artefact.
        if (context.packageName == "dev.brewkits.grant.test" ||
            context.javaClass.name.contains("Shadow") ||
            System.getProperty("robolectric.enabled") == "true"
        ) {
            return null
        }

        return try {
            val packageInfo = context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.GET_PERMISSIONS,
            )
            hasRequestedPermissionFlag(
                packageInfo.requestedPermissions,
                packageInfo.requestedPermissionsFlags,
                permission,
                flag,
            )
        } catch (e: Exception) {
            null
        }
    }

    private const val BLUETOOTH_SCAN_PERMISSION = "android.permission.BLUETOOTH_SCAN"

    /**
     * Whether `ACCESS_FINE_LOCATION` is declared with
     * `android:usesPermissionFlags="onlyForLocationButton"` (Android 17, API 37).
     *
     * With that flag the app cannot get precise location from `requestPermissions()`; it can
     * only get it temporarily, one session at a time, through the system location button
     * (`androidx.core:core-locationbutton`). Google Play asks apps that target Android 17 and
     * only need precise location for one-off actions to declare it.
     *
     * Same contract as [isBluetoothScanNeverForLocation]: `null` means "cannot establish"
     * (not declared, arrays absent, lookup failed, or a test environment), never `false`.
     */
    internal fun isFineLocationOnlyForLocationButton(context: Context): Boolean? =
        requestedPermissionFlag(context, FINE_LOCATION_PERMISSION, REQUESTED_PERMISSION_ONLY_FOR_LOCATION_BUTTON)

    /**
     * Pure lookup behind the manifest-flag checks, split out so it can be tested without a
     * package manager (Robolectric does not model `requestedPermissionsFlags`).
     *
     * Returns `null` when the permission is not declared or the arrays are missing or
     * mismatched, `true`/`false` when the flag's presence can be read.
     */
    internal fun hasRequestedPermissionFlag(
        names: Array<String>?,
        flags: IntArray?,
        permission: String,
        flag: Int,
    ): Boolean? {
        if (names == null || flags == null) return null
        val index = names.indexOf(permission)
        if (index < 0 || index >= flags.size) return null
        return (flags[index] and flag) != 0
    }

    private const val FINE_LOCATION_PERMISSION = "android.permission.ACCESS_FINE_LOCATION"

    /**
     * Whether a location request should carry the location-button advisory: Android 17+ (the
     * flag does not exist below), `ACCESS_FINE_LOCATION` among the permissions being requested,
     * and the flag definitely set (`null`, "cannot tell", never warns).
     */
    internal fun shouldWarnFineLocationIsButtonOnly(
        sdkInt: Int,
        requestedPermissions: List<String>,
        onlyForLocationButton: () -> Boolean?,
    ): Boolean =
        sdkInt >= 37 &&
            FINE_LOCATION_PERMISSION in requestedPermissions &&
            onlyForLocationButton() == true

    /**
     * `PackageInfo.REQUESTED_PERMISSION_ONLY_FOR_LOCATION_BUTTON` (API 37), as a literal because
     * the constant postdates this project's compileSdk (36). Its value is `0x20000` (131072).
     */
    internal const val REQUESTED_PERMISSION_ONLY_FOR_LOCATION_BUTTON = 0x20000

    /**
     * `PackageInfo.REQUESTED_PERMISSION_NEVER_FOR_LOCATION`, as a literal because the constant
     * postdates this project's compileSdk. Verified against the API 35, 36 and 37 platform
     * jars, where it is `0x10000`.
     */
    private const val REQUESTED_PERMISSION_NEVER_FOR_LOCATION = 0x10000

    /**
     * Validate that all required permissions for a grant are declared in manifest
     *
     * @param context Android context
     * @param grant The grant to validate
     * @return ValidationResult indicating if valid or which permissions are missing
     */
    public fun validateGrant(context: Context, grant: AppGrant): ValidationResult {
        // Instantiate ephemeral delegate to access platform-specific manifest mapping
        val delegate = dev.brewkits.grant.impl.PlatformGrantDelegate(context, dev.brewkits.grant.InMemoryGrantStore())
        val requiredPermissions = with(delegate) { grant.toAndroidGrants() }
        
        val missingPermissions = requiredPermissions.filter {
            !isPermissionDeclared(context, it)
        }

        return if (missingPermissions.isEmpty()) {
            ValidationResult.Valid
        } else {
            ValidationResult.MissingPermissions(missingPermissions)
        }
    }
}

/**
 * Result of manifest validation check
 */
public sealed class ValidationResult {
    /**
     * All required permissions are declared in manifest
     */
    public object Valid : ValidationResult()

    /**
     * Some required permissions are missing from manifest
     *
     * @param permissions List of missing permission strings
     */
    public data class MissingPermissions(val permissions: List<String>) : ValidationResult()
}
