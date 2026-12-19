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
        assertEquals(true,pad.move(6.1f))
        advanceTimeBy(2000)
        pad.up(2300)
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun longPressDragsUntilLift() = runTest {
        val pad = gesture()
        pad.down(0)
        advanceTimeBy(1999)
        assertEquals(emptyList<PadAction>(),actions)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(PadAction.Drag),actions)
        assertEquals(true,pad.move(.25f))
        assertEquals(true,pad.move(1f))
        pad.up(2400)
        advanceUntilIdle()
        assertEquals(listOf(PadAction.Drag,PadAction.Release),actions)
    }

    @Test fun slightWobbleDoesNotRestartHoldOrMovePointer() = runTest {
        val pad = gesture()
        pad.down(0)
        for (distance in listOf(2f,4f,1f,6f,3f,5.5f)) {
            advanceTimeBy(300)
            assertEquals(false,pad.move(distance))
        }
        assertEquals(emptyList<PadAction>(),actions)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(listOf(PadAction.Drag),actions)
        pad.up(2100)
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
        advanceTimeBy(2050)
        pad.cancel()
        pad.cancel()
        assertEquals(listOf(PadAction.Drag,PadAction.Release),actions)
    }
}
