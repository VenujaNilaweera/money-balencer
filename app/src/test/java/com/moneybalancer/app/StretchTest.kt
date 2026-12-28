package com.moneybalancer.app

import com.moneybalancer.app.ui.motion.timeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StretchTest {
    @Test fun thePageKeepsUpWithTheFinger() {
        assertEquals(0f, timeFor(0f), 0f)
        assertEquals(1f, timeFor(1f), 0.001f)
        assertTrue((1..9).all { timeFor(it / 10f) < timeFor((it + 1) / 10f) })
    }
}
