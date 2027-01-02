package dev.brewkits.grant

import dev.brewkits.grant.testing.FakeGrantManager
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.cancel
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CancellationException
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import dev.brewkits.grant.utils.GrantLogger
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

    @Test
    fun `a failure while confirming a rationale is reported by both handlers`() = runTest {
        val handler = handler()
        manager.configure(AppGrant.MICROPHONE, status = GrantStatus.DENIED)
        val group = GrantGroupHandler(manager, listOf(AppGrant.MICROPHONE), backgroundScope, recorder)
        runCurrent()
        group.request { }
        runCurrent()
        manager.shouldThrow = boom

        handler.onRationaleConfirmed()
        group.onRationaleConfirmed()
        runCurrent()

        assertEquals(listOf<GrantPermission>(AppGrant.CAMERA, AppGrant.MICROPHONE), recorder.errors)
    }

    @Test
    fun `duplicates are reported for requestSuspend custom UI and a group`() = runTest {
        val handler = handler()
        val group = GrantGroupHandler(manager, listOf(AppGrant.MICROPHONE), backgroundScope, recorder)
        runCurrent()
        manager.simulatedDelayMs = 1_000
        handler.request {}
        group.request {}
        runCurrent()

        assertEquals(GrantStatus.BUSY, handler.requestSuspend())
        handler.requestWithCustomUi(
            onShowRationale = { _, _, _ -> },
            onShowSettings = { _, _, _ -> },
            onGranted = {},
        )
        group.request {}
        runCurrent()

        assertEquals(
            listOf<GrantPermission>(AppGrant.CAMERA, AppGrant.CAMERA, AppGrant.MICROPHONE),
            recorder.ignored,
        )
    }

    @Test
    fun `cancellation is not reported as an error`() = runTest {
        val handler = handler()
        manager.shouldThrow = CancellationException("stop")

        handler.request {}
        handler.refreshStatus()
        runCurrent()

        assertTrue(recorder.errors.isEmpty())
    }

    @Test
    fun `the next request succeeds after a failed one`() = runTest {
        val handler = handler()
        manager.shouldThrow = boom
        handler.requestSuspend()
        manager.shouldThrow = null

        assertEquals(GrantStatus.GRANTED, handler.requestSuspend())
    }

    @Test
    fun `a burst of requests runs one flow and reports the rest as ignored`() = runTest {
        val handler = handler()
        manager.simulatedDelayMs = 1_000
        var granted = 0

        repeat(500) { handler.request { granted++ } }
        advanceTimeBy(5_000)
        runCurrent()

        assertEquals(1, granted)
        assertEquals(499, recorder.ignored.size)
    }

    @Test
    fun `a listener that throws does not leave requestSuspend suspended`() = runTest {
        val failing = object : GrantEventListener {
            override fun onError(grant: GrantPermission, error: Throwable): Unit = error("listener")
        }
        val escaped = mutableListOf<Throwable>()
        val scope = CoroutineScope(
            coroutineContext + SupervisorJob() + CoroutineExceptionHandler { _, e -> escaped += e },
        )
        val handler = GrantHandler(manager, AppGrant.CAMERA, scope, eventListener = failing)
        runCurrent()
        manager.shouldThrow = boom

        assertEquals(GrantStatus.NOT_DETERMINED, handler.requestSuspend())
        runCurrent()
        assertEquals(1, escaped.size)
        scope.cancel()
    }

    @Test
    fun `failure logs stay silent unless the app opts in`() = runTest {
        val enabled = GrantLogger.isEnabled
        val sink = GrantLogger.logHandler
        try {
            GrantLogger.isEnabled = false
            GrantLogger.logHandler = null
            val handler = handler()
            manager.shouldThrow = boom

            handler.requestSuspend()

            assertFalse(GrantLogger.isEnabled)
            assertNull(GrantLogger.logHandler)
        } finally {
            GrantLogger.isEnabled = enabled
            GrantLogger.logHandler = sink
        }
    }
}
