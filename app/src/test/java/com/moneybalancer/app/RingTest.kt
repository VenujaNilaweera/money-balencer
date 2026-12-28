package com.moneybalancer.app

import com.moneybalancer.app.ui.home.sweepsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RingTest {
    @Test fun ordinarySharesAreDrawnToScale() =
        assertEquals(listOf(180f, 90f), sweepsOf(listOf(0.5f, 0.25f), smallest = 20f))

    @Test fun tinySharesStayVisibleWithoutOverflowingTheRing() {
        val sweeps = sweepsOf(listOf(0.97f, 0.01f, 0.01f, 0.01f), smallest = 20f)
        assertEquals(360f, sweeps.sum(), 0.01f)
        assertTrue(sweeps.all { it >= 19.99f })
    }

    @Test fun littleSpentFromALotStillShows() =
        assertEquals(listOf(20f), sweepsOf(listOf(0.001f), smallest = 20f))
}
