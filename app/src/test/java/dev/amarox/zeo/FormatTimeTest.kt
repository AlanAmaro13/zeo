package dev.amarox.zeo

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTimeTest {
    @Test fun formats() {
        assertEquals("0:00", formatTime(0))
        assertEquals("0:00", formatTime(-5)) // C.TIME_UNSET is negative
        assertEquals("1:05", formatTime(65_000))
        assertEquals("1:02:05", formatTime(3_725_000))
    }
}
