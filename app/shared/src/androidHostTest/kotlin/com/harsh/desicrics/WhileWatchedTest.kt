package com.harsh.desicrics

import com.harsh.desicrics.util.whileWatched
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A screen's live feed runs while the screen collects its state, and stops a little after it stops. */
@OptIn(ExperimentalCoroutinesApi::class)
class WhileWatchedTest {

    @Test
    fun theFeedRunsOnlyWhileTheStateIsWatched() = runTest {
        val state = MutableStateFlow(0)
        var starts = 0
        var running = 0
        val feed = flow<Int> {
            starts++
            running++
            try {
                awaitCancellation()
            } finally {
                running--
            }
        }
        backgroundScope.launch { state.whileWatched { feed }.collect {} }
        runCurrent()
        assertEquals(0, running, "Nobody is watching yet")

        val screen = backgroundScope.launch { state.collect {} }
        runCurrent()
        assertEquals(1, running)

        // Turning the phone: the screen comes back within the grace, so the feed carries on.
        screen.cancel()
        advanceTimeBy(2_000)
        val again = backgroundScope.launch { state.collect {} }
        runCurrent()
        assertEquals(1, starts)
        assertEquals(1, running)

        // Backgrounded or covered by another screen: the feed stops after the grace.
        again.cancel()
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(0, running)

        // Back on show: it starts again from the top.
        backgroundScope.launch { state.collect {} }
        runCurrent()
        assertEquals(2, starts)
        assertEquals(1, running)
    }
}
