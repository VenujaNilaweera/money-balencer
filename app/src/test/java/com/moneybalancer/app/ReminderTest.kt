package com.moneybalancer.app

import com.moneybalancer.app.reminder.nextReminder
import com.moneybalancer.app.reminder.reminderText
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderTest {
    private val eight = 20 * 60
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute)

    @Test fun comesTodayWhenTheTimeIsStillAhead() = assertEquals(at(28, 20), nextReminder(at(28, 9, 30), eight))

    @Test fun comesTomorrowOnceTheTimeHasPassed() {
        assertEquals(at(29, 20), nextReminder(at(28, 20), eight))
        assertEquals(at(29, 20), nextReminder(at(28, 23, 59), eight))
    }

    @Test fun saysWhatIsNotedSoFar() {
        assertEquals("What did you spend today?", reminderText(0).first)
        assertEquals("Rs.\u00A0492.50 noted so far. Tap to add more.", reminderText(492_50).second)
    }
}
