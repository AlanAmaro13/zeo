package dev.amarox.zeo

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class StatsTest {
    @Test
    fun aListenIsHalfTheSongCappedAt30s() {
        assertEquals(10_000L, Stats.threshold(20_000))   // short song: half of it
        assertEquals(30_000L, Stats.threshold(355_000))  // long song: 30 s
        assertEquals(30_000L, Stats.threshold(0))        // unknown length
    }

    @Test
    fun ratingsKeepOneDecimal() {
        assertEquals(8.5f, Stats.round(8.46f))
        assertEquals("9", Stats.format(9f, Locale.ENGLISH))
        assertEquals("8.5", Stats.format(8.5f, Locale.ENGLISH))
        assertEquals("8,5", Stats.format(8.5f, Locale.forLanguageTag("es")))
        assertEquals("10", Stats.format(9.96f, Locale.ENGLISH))
    }
}
