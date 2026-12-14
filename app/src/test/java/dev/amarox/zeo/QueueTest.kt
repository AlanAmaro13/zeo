package dev.amarox.zeo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class QueueTest {
    private val list = (1..20).map { "s$it" }

    @Test fun pickedSongFirstAndNothingLost() {
        val s = shuffled(list, "s7", Random(1))
        assertEquals("s7", s.first())
        assertEquals(list.sorted(), s.sorted())
        assertNotEquals(list, s)
    }

    @Test fun firstNotInListOrNull() {
        assertEquals(list.sorted(), shuffled(list, "nope", Random(2)).sorted())
        assertEquals(list.sorted(), shuffled(list, null, Random(3)).sorted())
        assertEquals(emptyList<String>(), shuffled(emptyList(), "x"))
    }
}
