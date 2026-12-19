package io.palmdesk

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PadGestureTest {
    private val actions = mutableListOf<PadAction>()
    private fun TestScope.gesture() = PadGesture(this) { actions.add(it) }

    @Test fun singleTapWaitsForDoubleTap() = runTest {
        val pad = gesture()
        pad.down(0)
        pad.up(60)
        advanceTimeBy(199)
        assertEquals(emptyList<PadAction>(),actions)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(PadAction.Left),actions)
    }

    @Test fun doubleTapOnlySendsRightClick() = runTest {
        val pad = gesture()
        pad.down(0)
        pad.up(50)
        advanceTimeBy(150)
        pad.down(200)
        advanceTimeBy(100)
        pad.up(300)
        advanceUntilIdle()
        assertEquals(listOf(PadAction.Right),actions)
    }

    @Test fun movementCancelsHoldAndClick() = runTest {
        val pad = gesture()
        pad.down(0)
        advanceTimeBy(300)
        pad.move()
        advanceTimeBy(600)
        pad.up(900)
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun longPressDragsUntilLift() = runTest {
        val pad = gesture()
        pad.down(0)
        advanceTimeBy(599)
        assertEquals(emptyList<PadAction>(),actions)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(PadAction.Drag),actions)
        pad.move()
        pad.move()
        pad.up(1000)
        advanceUntilIdle()
        assertEquals(listOf(PadAction.Drag,PadAction.Release),actions)
    }

    @Test fun cancellationDropsClicksAndReleasesDragOnce() = runTest {
        val pad = gesture()
        pad.down(0)
        pad.up(40)
        pad.cancel()
        pad.down(100)
        pad.cancel()
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
        pad.down(900)
        advanceTimeBy(650)
        pad.cancel()
        pad.cancel()
        assertEquals(listOf(PadAction.Drag,PadAction.Release),actions)
    }
}
