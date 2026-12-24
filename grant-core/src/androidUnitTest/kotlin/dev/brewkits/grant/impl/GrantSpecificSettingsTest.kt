package dev.brewkits.grant.impl

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import dev.brewkits.grant.AppGrant
import dev.brewkits.grant.InMemoryGrantStore
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * `openSettings(grant)` must land on the screen that holds the grant's toggle.
 *
 * Exact alarms, full-screen intents and notifications are not switched on the app-details
 * page, so a settings guide that opened app details for them sent the user somewhere the
 * toggle does not exist. Everything else keeps the app-details page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class GrantSpecificSettingsTest {

    private lateinit var context: Context
    private lateinit var delegate: PlatformGrantDelegate

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        delegate = PlatformGrantDelegate(context, InMemoryGrantStore())
    }

    private fun nextStarted(): Intent {
        val intent = shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
        assertNotNull(intent, "openSettings(grant) must start a Settings screen")
        return intent
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.S])
    fun `exact alarm opens the alarms and reminders screen`() {
        delegate.openSettings(AppGrant.SCHEDULE_EXACT_ALARM)
        val intent = nextStarted()
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, intent.action)
        assertEquals("package:${context.packageName}", intent.dataString)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R])
    fun `exact alarm below API 31 opens app details`() {
        delegate.openSettings(AppGrant.SCHEDULE_EXACT_ALARM)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, nextStarted().action)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
    fun `full screen intent opens its special access screen`() {
        delegate.openSettings(AppGrant.USE_FULL_SCREEN_INTENT)
        val intent = nextStarted()
        assertEquals(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, intent.action)
        assertEquals("package:${context.packageName}", intent.dataString)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `full screen intent below API 34 opens app details`() {
        delegate.openSettings(AppGrant.USE_FULL_SCREEN_INTENT)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, nextStarted().action)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.TIRAMISU])
    fun `notification opens the app notification settings on API 33`() {
        delegate.openSettings(AppGrant.NOTIFICATION)
        val intent = nextStarted()
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, intent.action)
        assertEquals(context.packageName, intent.getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.P])
    fun `notification opens the app notification settings below API 33 too`() {
        delegate.openSettings(AppGrant.NOTIFICATION)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, nextStarted().action)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
    fun `runtime permissions keep the app details page`() {
        listOf(AppGrant.CAMERA, AppGrant.LOCATION, AppGrant.CONTACTS).forEach { grant ->
            delegate.openSettings(grant)
            assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, nextStarted().action, "for $grant")
        }
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.UPSIDE_DOWN_CAKE])
    fun `every started settings intent is a new task`() {
        listOf(AppGrant.SCHEDULE_EXACT_ALARM, AppGrant.USE_FULL_SCREEN_INTENT, AppGrant.NOTIFICATION).forEach { grant ->
            delegate.openSettings(grant)
            val flags = nextStarted().flags
            assertEquals(Intent.FLAG_ACTIVITY_NEW_TASK, flags and Intent.FLAG_ACTIVITY_NEW_TASK, "for $grant")
        }
    }
}
