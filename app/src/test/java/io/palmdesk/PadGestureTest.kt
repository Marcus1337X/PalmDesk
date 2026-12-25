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
        assertEquals(0f,pad.moveFraction(2f,lifting = true),0f)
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
                assertEquals(10.75f,12f*pad.moveFraction(12f),.001f)
                pad.up()
                advanceTimeBy(2100)
                assertEquals(true,pad.locked)
            }
            pad.down(releaseX,200)
            pad.moveFraction(1f)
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

    @Test fun motionStartsEarlyAndKeepsFineAdjustments() = runTest {
        val pad = gesture()
        pad.down(105f,200)
        assertEquals(0f,pad.moveFraction(1.25f),0f)
        assertEquals(.05f,1.3f*pad.moveFraction(1.3f),.001f)
        assertEquals(1f,pad.moveFraction(.25f),0f)
        pad.up()
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun firstSampleDoesNotChangeTravelOrCarryOverBetweenStrokes() = runTest {
        val pad = gesture()
        for (first in listOf(1.5f,4f,10f)) {
            pad.down(40f,200)
            val rest = 10f-first
            val travel = first*pad.moveFraction(first) + rest*pad.moveFraction(rest)
            assertEquals(8.75f,travel,.001f)
            pad.up()
        }
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun repositionStartsEarlierButPreservesTapOnLift() = runTest {
        val pad = gesture()
        pad.down(80f,200)
        assertEquals(.5f,pad.moveFraction(1f,resuming = true),.001f)
        pad.up()
        pad.down(80f,200)
        assertEquals(0f,pad.moveFraction(2f,lifting = true,resuming = true),0f)
        pad.up()
        assertEquals(listOf(PadAction.Left),actions)
    }

    @Test fun crossingCenterInEitherDirectionDoesNotRestartOrClick() = runTest {
        val pad = gesture()
        for (sign in listOf(-1f,1f)) {
            var x = 100f-2f*sign
            pad.down(x,200)
            for (step in listOf(1.75f,.5f,.25f,-1f)) {
                val next = x+step*sign
                val fraction = pad.moveFraction(kotlin.math.abs(next-x))
                if (step != 1.75f) assertEquals(1f,fraction,0f)
                assertEquals(true,pad.moving)
                x = next
            }
            pad.up()
        }
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun holdingEitherHalfBeforeMovingNeverStartsDrag() = runTest {
        val pad = gesture()
        for (x in listOf(20f,180f)) {
            pad.down(x,200)
            advanceTimeBy(2500)
            assertEquals(1.75f,3f*pad.moveFraction(3f),.001f)
            pad.up()
        }
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun cancellationDropsClick() = runTest {
        val pad = gesture()
        pad.down(20f,200)
        pad.cancel()
        pad.up()
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun oneTimesSpeedMovesThirtyPercentFurtherAtEveryZoom() {
        assertEquals(10,Option.Speed.initial)
        for (scale in listOf(.75f,1f,1.5f,2f)) {
            assertEquals(13f,10f*pointerGain(Option.Speed.initial,scale)*scale,.001f)
            assertEquals(6.5f,10f*pointerGain(5,scale)*scale,.001f)
            assertEquals(26f,10f*pointerGain(20,scale)*scale,.001f)
        }
    }
}
