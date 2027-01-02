package dev.brewkits.grant.impl

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import dev.brewkits.grant.AppGrant
import dev.brewkits.grant.GrantHandler
import dev.brewkits.grant.GrantStatus
import dev.brewkits.grant.InMemoryGrantStore
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Below API 33 there is no notification dialog: `request` opens the notification settings.
 * The handler must not raise its own settings guide on top of that screen the first time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [32])
class NotificationPre33FlowTest {

    private val application: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `first request opens settings without a guide and the next one shows it`() = runTest {
        shadowOf(application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
            .setNotificationsEnabled(false)
        val manager = DefaultGrantManager(PlatformGrantDelegate(application, InMemoryGrantStore()))
        val handler = GrantHandler(manager, AppGrant.NOTIFICATION, backgroundScope)
        runCurrent()

        handler.request {}
        runCurrent()

        assertEquals(
            Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            shadowOf(application).nextStartedActivity?.action,
        )
        assertEquals(GrantStatus.DENIED_ALWAYS, handler.status.value)
        assertFalse(handler.state.value.isVisible)

        handler.request {}
        runCurrent()

        assertTrue(handler.state.value.showSettingsGuide)
    }
}
