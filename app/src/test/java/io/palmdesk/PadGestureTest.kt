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

    @Test fun fineMotionHasConstantGainEvenAfterFastMotion() {
        val curve = PadAcceleration()
        curve.gain(18f,10,false,false)
        assertEquals(3.5f,curve.gain(36f,20,false,false),.001f)
        for (distance in listOf(.1f,.8f,1.5f,2.2f)) {
            assertEquals(.60f,curve.gain(distance,10,false,false),.001f)
        }
    }

    @Test fun defaultMotionIsLinear() {
        assertEquals(0,Option.Acceleration.initial)
        assertEquals(10,Option.Speed.initial)
    }

    @Test fun liftingCannotAccelerateAndCorrectionsStartSlow() {
        val curve = PadAcceleration()
        curve.gain(18f,10,false,false)
        assertEquals(.60f,curve.gain(5f,4,true,false),.001f)
        assertEquals(.60f,curve.gain(2f,4,false,false),.001f)
        curve.gain(18f,10,false,false)
        assertEquals(.60f,curve.gain(3f,1,false,true),.001f)
    }

    @Test fun tinyFastCorrectionsStayLinearAndShortSwipesAreSampleRateIndependent() {
        assertEquals(.60f,PadAcceleration().gain(3f,2,false,false),.001f)
        fun swipe(interval: Int): Float {
            val curve = PadAcceleration()
            var pixels = 0f
            repeat(48/interval) {
                pixels += interval*curve.gain(interval.toFloat(),interval.toLong(),false,false)
            }
            return pixels
        }
        assertEquals(swipe(4),swipe(16),.001f)
        assertEquals(swipe(8),swipe(12),.001f)
    }
}
