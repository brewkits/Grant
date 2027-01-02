package dev.brewkits.grant

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Pins the "honest no-op" contract from [AppForegroundSignal]'s KDoc: a plain JVM process has
 * no universal foreground signal, so [AppForegroundSignal.isSupported] must stay `false` and
 * [AppForegroundSignal.addListener]/[AppForegroundSignal.removeListener] must be safely inert
 * rather than silently pretending to subscribe.
 */
class AppForegroundSignalJvmTest {

    @Test
    fun `isSupported is false on the JVM target`() {
        assertFalse(AppForegroundSignal.isSupported)
    }

    @Test
    fun `addListener and removeListener never invoke the listener and are safe to call twice`() {
        var callCount = 0
        val token = AppForegroundSignal.addListener { callCount++ }

        AppForegroundSignal.removeListener(token)
        AppForegroundSignal.removeListener(token) // must not throw

        assertEquals(0, callCount, "the no-op signal must never invoke its listener")
    }
}
