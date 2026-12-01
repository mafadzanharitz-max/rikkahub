package me.rerere.rikkahub.service

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Test

class BackgroundShellStartGateTest {
    @Test
    fun concurrentStartsNeverExceedPerConversationLimit() = runTest {
        val gate = BackgroundShellStartGate(maxRunningPerConversation = 5)
        var running = 0

        val results = (1..32).map {
            async {
                try {
                    gate.withSlot(runningCount = { running }) {
                        yield()
                        running++
                    }
                    true
                } catch (_: IllegalArgumentException) {
                    false
                }
            }
        }.awaitAll()

        assertEquals(5, running)
        assertEquals(5, results.count { it })
        assertEquals(27, results.count { !it })
    }

    @Test
    fun failedStartReleasesTheGate() = runTest {
        val gate = BackgroundShellStartGate(maxRunningPerConversation = 1)
        try {
            gate.withSlot(runningCount = { 0 }) { error("simulated process start failure") }
        } catch (_: IllegalStateException) {
            // The next start must still be admitted.
        }
        assertEquals(true, gate.withSlot(runningCount = { 0 }) { true })
    }
}
