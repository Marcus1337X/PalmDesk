package io.palmdesk

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PadGestureTest {
    private val actions = mutableListOf<PadAction>()
    private fun TestScope.gesture() = PadGesture(this) { actions.add(it) }

    @Test fun leftIsImmediateAndRightWaitsForSecondTap() = runTest {
        val pad = gesture()
        pad.down(99f,200)
        assertEquals(false,pad.move(4f))
        pad.up()
        assertEquals(listOf(PadAction.Left),actions)
        pad.down(100f,200)
        pad.up()
        advanceTimeBy(249)
        assertEquals(listOf(PadAction.Left),actions)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(PadAction.Left,PadAction.Right),actions)
    }

    @Test fun doubleTapLeftSendsTwoLeftClicks() = runTest {
        val pad = gesture()
        repeat(2) {
            pad.down(30f,200)
            pad.up()
            advanceTimeBy(80)
        }
        assertEquals(listOf(PadAction.Left,PadAction.Left),actions)
    }

    private fun TestScope.lock(pad: PadGesture) {
        pad.down(170f,200)
        pad.up()
        advanceTimeBy(180)
        pad.down(150f,200)
        advanceTimeBy(90)
        pad.up()
    }

    @Test fun rightDoubleTapLocksAcrossStrokesAndEitherHalfReleasesWithoutClick() = runTest {
        val pad = gesture()
        for (releaseX in listOf(20f,180f)) {
            actions.clear()
            lock(pad)
            assertEquals(listOf(PadAction.Lock),actions)
            for (x in listOf(30f,170f)) {
                pad.down(x,200)
                assertEquals(true,pad.move(12f))
                pad.up()
                advanceTimeBy(2100)
                assertEquals(true,pad.locked)
            }
            pad.down(releaseX,200)
            pad.move(3f)
            pad.up()
            advanceUntilIdle()
            assertEquals(false,pad.locked)
            assertEquals(listOf(PadAction.Lock,PadAction.Release),actions)
        }
    }

    @Test fun cancellationDropsPendingRightClickAndClearsLockOnce() = runTest {
        val pad = gesture()
        pad.down(170f,200)
        pad.up()
        pad.cancel()
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
        lock(pad)
        pad.cancel()
        pad.cancel()
        advanceUntilIdle()
        assertEquals(listOf(PadAction.Lock,PadAction.Release),actions)
    }

    @Test fun movementCancelsHoldAndClick() = runTest {
        val pad = gesture()
        pad.down(105f,200)
        advanceTimeBy(300)
        assertEquals(true,pad.move(6.1f))
        advanceTimeBy(2000)
        pad.up()
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun longPressDragsUntilLift() = runTest {
        val pad = gesture()
        pad.down(180f,200)
        advanceTimeBy(1999)
        assertEquals(emptyList<PadAction>(),actions)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(PadAction.Drag),actions)
        assertEquals(true,pad.move(.25f))
        assertEquals(true,pad.move(1f))
        pad.up()
        advanceUntilIdle()
        assertEquals(listOf(PadAction.Drag,PadAction.Release),actions)
    }

    @Test fun slightWobbleDoesNotRestartHoldOrMovePointer() = runTest {
        val pad = gesture()
        pad.down(20f,200)
        for (distance in listOf(2f,4f,1f,6f,3f,5.5f)) {
            advanceTimeBy(300)
            assertEquals(false,pad.move(distance))
        }
        assertEquals(emptyList<PadAction>(),actions)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(listOf(PadAction.Drag),actions)
        pad.up()
        assertEquals(listOf(PadAction.Drag,PadAction.Release),actions)
    }

    @Test fun cancellationDropsClicksAndReleasesDragOnce() = runTest {
        val pad = gesture()
        pad.down(20f,200)
        pad.cancel()
        pad.up()
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
        pad.down(20f,200)
        advanceTimeBy(2050)
        pad.cancel()
        pad.cancel()
        assertEquals(listOf(PadAction.Drag,PadAction.Release),actions)
    }
}
