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
        assertEquals(false,pad.move(2f))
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
            pad.move(1f)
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

    @Test fun motionStartsAboveTwoDpAndKeepsFineAdjustments() = runTest {
        val pad = gesture()
        pad.down(105f,200)
        assertEquals(false,pad.move(2f))
        assertEquals(true,pad.move(2.1f))
        assertEquals(true,pad.move(.25f))
        pad.up()
        advanceUntilIdle()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun holdingEitherHalfBeforeMovingNeverStartsDrag() = runTest {
        val pad = gesture()
        for (x in listOf(20f,180f)) {
            pad.down(x,200)
            advanceTimeBy(2500)
            assertEquals(true,pad.move(3f))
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

    @Test fun fineMotionHasConstantGainEvenAfterFastMotion() {
        val curve = PadAcceleration()
        assertEquals(3.5f,curve.gain(36f,20,false,false),.001f)
        for (distance in listOf(.1f,.8f,1.5f)) {
            assertEquals(.60f,curve.gain(distance,10,false,false),.001f)
        }
    }

    @Test fun shortSlowStrokeMovesAsSoonAsItClearsTapSlop() = runTest {
        val pad = gesture()
        pad.down(30f,200)
        assertEquals(false,pad.move(1.9f))
        assertEquals(true,pad.move(2.1f))
        assertEquals(.60f,PadAcceleration().gain(2.1f,50,false,false),.001f)
        pad.up()
        assertEquals(emptyList<PadAction>(),actions)
    }

    @Test fun liftingCannotAccelerateAndCorrectionsStartSlow() {
        val curve = PadAcceleration()
        val before = curve.gain(6f,16,false,false)
        assertEquals(before,curve.gain(3f,1,false,true),.001f)
        assertEquals(.60f,curve.gain(5f,4,true,false),.001f)
    }
}
