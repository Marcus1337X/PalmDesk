package io.palmdesk

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PointerPacerTest {
    @Test fun congestedBurstSendsFirstAndLatestPosition() = runTest {
        var x = 0
        val sent = mutableListOf<Int>()
        val pacer = PointerPacer(this,{ currentTime }) { sent.add(x) }
        pacer.sample(40,130,0)
        for (i in 1..4) {
            x = i
            pacer.move()
            advanceTimeBy(8)
        }
        assertEquals(listOf(1),sent)
        runCurrent()
        assertEquals(listOf(1,4),sent)
    }

    @Test fun releaseDoesNotOvertakePositionAndReconnectDropsStaleMoves() = runTest {
        var x = 1
        val sent = mutableListOf<Int>()
        val pacer = PointerPacer(this,{ currentTime }) { sent.add(x) }
        pacer.sample(0,30,900)
        pacer.move()
        x = 2
        pacer.move()
        pacer.flush()
        sent.add(-1)
        x = 3
        pacer.move()
        x = 4
        pacer.move()
        pacer.reset()
        advanceUntilIdle()
        assertEquals(listOf(1,2,-1,3),sent)
        assertEquals(false,pacer.limited)
    }

    @Test fun noDelayByDefaultOrAfterRecoveryAndStaleReportExpires() = runTest {
        var sent = 0
        val pacer = PointerPacer(this,{ currentTime }) { sent++ }
        repeat(2) { pacer.move() }
        assertEquals(2,sent)
        pacer.sample(0,200,0)
        repeat(2) { pacer.move() }
        assertEquals(3,sent)
        pacer.sample(10,25,8000)
        assertEquals(4,sent)
        pacer.sample(0,0,1000)
        advanceTimeBy(15_000)
        assertEquals(false,pacer.limited)
        repeat(2) { pacer.move() }
        assertEquals(6,sent)
    }
}
