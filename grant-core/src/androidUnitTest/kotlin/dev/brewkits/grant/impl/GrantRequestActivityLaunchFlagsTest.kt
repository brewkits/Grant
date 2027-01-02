package dev.brewkits.grant.impl

import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertTrue

/**
 * Without MULTIPLE_TASK, Android delivers a new request's Intent to a [GrantRequestActivity]
 * that is still alive, and the new request never gets a result.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class GrantRequestActivityLaunchFlagsTest {

    private val application: Application = ApplicationProvider.getApplicationContext()

    @After
    fun releaseSharedState() = GrantRequestActivity.forceReleaseGuardForTest()

    @Test
    fun `every request starts its own activity`() {
        GrantRequestActivity.forceReleaseGuardForTest()

        GrantRequestActivity.requestGrants(application, listOf("android.permission.CAMERA"))

        val flags = shadowOf(application).nextStartedActivity!!.flags
        assertTrue(flags and Intent.FLAG_ACTIVITY_MULTIPLE_TASK != 0)
    }
}
