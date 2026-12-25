package dev.brewkits.grant.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Reading `android:usesPermissionFlags="onlyForLocationButton"` (Android 17, API 37).
 *
 * Robolectric does not model `PackageInfo.requestedPermissionsFlags`, so the lookup is tested
 * on its pure core. `null` must stay distinct from `false`: the advisory only fires on a
 * definite `true`, never on a guess.
 */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [33], manifest = org.robolectric.annotation.Config.NONE)
class LocationButtonFlagTest {

    private val fine = "android.permission.ACCESS_FINE_LOCATION"
    private val coarse = "android.permission.ACCESS_COARSE_LOCATION"
    private val flag = ManifestValidator.REQUESTED_PERMISSION_ONLY_FOR_LOCATION_BUTTON

    @Test
    fun `flag value matches PackageInfo REQUESTED_PERMISSION_ONLY_FOR_LOCATION_BUTTON`() {
        assertEquals(0x20000, flag)
        assertEquals(131072, flag)
    }

    @Test
    fun `fine location declared with the flag reads true`() {
        val names = arrayOf(coarse, fine)
        val flags = intArrayOf(0, flag)
        assertTrue(ManifestValidator.hasRequestedPermissionFlag(names, flags, fine, flag) == true)
    }

    @Test
    fun `fine location declared without the flag reads false`() {
        val names = arrayOf(coarse, fine)
        val flags = intArrayOf(0, 0x2) // REQUESTED_PERMISSION_GRANTED only
        assertFalse(ManifestValidator.hasRequestedPermissionFlag(names, flags, fine, flag) == true)
        assertEquals(false, ManifestValidator.hasRequestedPermissionFlag(names, flags, fine, flag))
    }

    @Test
    fun `another permission carrying the same bit does not count`() {
        val names = arrayOf(coarse, fine)
        val flags = intArrayOf(flag, 0)
        assertEquals(false, ManifestValidator.hasRequestedPermissionFlag(names, flags, fine, flag))
    }

    @Test
    fun `undeclared permission or missing arrays read null, never false`() {
        assertNull(ManifestValidator.hasRequestedPermissionFlag(arrayOf(coarse), intArrayOf(0), fine, flag))
        assertNull(ManifestValidator.hasRequestedPermissionFlag(null, intArrayOf(0), fine, flag))
        assertNull(ManifestValidator.hasRequestedPermissionFlag(arrayOf(fine), null, fine, flag))
        assertNull(ManifestValidator.hasRequestedPermissionFlag(arrayOf(coarse, fine), intArrayOf(0), fine, flag))
    }

    @Test
    fun `neverForLocation bit is not mistaken for the location-button bit`() {
        val neverForLocation = 0x10000
        val names = arrayOf(fine)
        assertEquals(false, ManifestValidator.hasRequestedPermissionFlag(names, intArrayOf(neverForLocation), fine, flag))
    }

    @Test
    fun `advisory fires only on API 37+ with fine location requested and the flag set`() {
        val withFine = listOf(coarse, fine)
        assertTrue(ManifestValidator.shouldWarnFineLocationIsButtonOnly(37, withFine) { true })
        assertTrue(ManifestValidator.shouldWarnFineLocationIsButtonOnly(38, withFine) { true })
        assertFalse(ManifestValidator.shouldWarnFineLocationIsButtonOnly(36, withFine) { true })
        assertFalse(ManifestValidator.shouldWarnFineLocationIsButtonOnly(37, listOf(coarse)) { true })
        assertFalse(ManifestValidator.shouldWarnFineLocationIsButtonOnly(37, withFine) { false })
        assertFalse(ManifestValidator.shouldWarnFineLocationIsButtonOnly(37, withFine) { null })
    }

    @Test
    fun `flag is not read below API 37 or without fine location`() {
        var reads = 0
        ManifestValidator.shouldWarnFineLocationIsButtonOnly(36, listOf(fine)) { reads++; true }
        ManifestValidator.shouldWarnFineLocationIsButtonOnly(37, listOf(coarse)) { reads++; true }
        assertEquals(0, reads, "the package manager lookup must be skipped when it cannot matter")
    }

    @Test
    fun `manifest readers return null under Robolectric instead of guessing`() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        assertNull(ManifestValidator.isFineLocationOnlyForLocationButton(context))
        assertNull(ManifestValidator.isBluetoothScanNeverForLocation(context))
    }
}
