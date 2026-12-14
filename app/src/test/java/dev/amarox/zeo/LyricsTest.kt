package dev.amarox.zeo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTest {
    @Test fun parsesStampsTagsAndRepeats() {
        val lines = parseLrc("[ar:Someone]\n[00:12.50]first\n[00:05.00][01:30.00]chorus\nno stamp\n[00:20]  spaced  ")
        assertEquals(listOf(5.0 to "chorus", 12.5 to "first", 20.0 to "spaced", 90.0 to "chorus"), lines.map { it.t to it.text })
    }

    @Test fun lineAtEdges() {
        val lines = parseLrc("[00:01.00]a\n[00:03.00]b")
        assertEquals(-1, lineAt(lines, 0.5))
        assertEquals(0, lineAt(lines, 1.0))
        assertEquals(1, lineAt(lines, 99.0))
        assertEquals(-1, lineAt(emptyList(), 5.0))
    }

    @Test fun usltFrames() {
        // latin-1: encoding 0, "eng", empty descriptor, text
        assertEquals("hello", parseUslt(byteArrayOf(0, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(), 0) + "hello".toByteArray()))
        // UTF-16 with BOM and a descriptor
        val desc = "d".toByteArray(Charsets.UTF_16) + byteArrayOf(0, 0)
        assertEquals("añ", parseUslt(byteArrayOf(1, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte()) + desc + "añ".toByteArray(Charsets.UTF_16)))
        assertNull(parseUslt(byteArrayOf(0, 1, 2)))
    }
}
