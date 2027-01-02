package dev.brewkits.grant

import dev.brewkits.grant.testing.FakeGrantManager
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A throwing [GrantManager] must never escape the handler's scope, and a dropped or failed
 * request must be observable through [GrantEventListener].
 */
class GrantHandlerErrorContractTest {

    private class Recorder : GrantEventListener {
        val errors = mutableListOf<GrantPermission>()
        val ignored = mutableListOf<GrantPermission>()
        override fun onError(grant: GrantPermission, error: Throwable) { errors += grant }
        override fun onRequestIgnored(grant: GrantPermission) { ignored += grant }
    }

    private val recorder = Recorder()
    private val manager = FakeGrantManager()
    private val boom = IllegalStateException("boom")

    private fun TestScope.handler() =
        GrantHandler(manager, AppGrant.CAMERA, backgroundScope, eventListener = recorder)
            .also { runCurrent() }

    @Test
    fun `requestSuspend returns the last status and reports the error`() = runTest {
        val handler = handler()
        manager.shouldThrow = boom

        assertEquals(GrantStatus.NOT_DETERMINED, handler.requestSuspend())
        assertEquals(listOf<GrantPermission>(AppGrant.CAMERA), recorder.errors)
    }

    @Test
    fun `request reports the error and never calls onGranted`() = runTest {
        val handler = handler()
        manager.shouldThrow = boom
        var granted = 0

        handler.request { granted++ }
        runCurrent()

        assertEquals(0, granted)
        assertEquals(listOf<GrantPermission>(AppGrant.CAMERA), recorder.errors)
    }

    @Test
    fun `refreshStatus and requestWithCustomUi do not let the error escape`() = runTest {
        val handler = handler()
        manager.shouldThrow = boom

        handler.refreshStatus()
        runCurrent()
        handler.requestWithCustomUi(
            onShowRationale = { _, _, _ -> },
            onShowSettings = { _, _, _ -> },
            onGranted = {},
        )
        runCurrent()

        assertEquals(2, recorder.errors.size)
    }

    @Test
    fun `a duplicate request is reported as ignored`() = runTest {
        val handler = handler()
        manager.simulatedDelayMs = 1_000

        handler.request {}
        handler.request {}
        runCurrent()

        assertEquals(listOf<GrantPermission>(AppGrant.CAMERA), recorder.ignored)
    }

    @Test
    fun `a group request reports the error for each grant`() = runTest {
        val grants = listOf<GrantPermission>(AppGrant.CAMERA, AppGrant.MICROPHONE)
        val group = GrantGroupHandler(manager, grants, backgroundScope, eventListener = recorder)
        runCurrent()
        manager.shouldThrow = boom

        group.request { }
        runCurrent()
        group.refreshAllStatuses()
        runCurrent()

        assertEquals(grants + grants, recorder.errors)
    }
}
