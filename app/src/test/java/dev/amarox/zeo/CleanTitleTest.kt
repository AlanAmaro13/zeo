package dev.amarox.zeo

import org.junit.Assert.assertEquals
import org.junit.Test

class CleanTitleTest {
    @Test
    fun dropsArtistPrefixAndUploadNoise() {
        assertEquals("Dine N' Dash" to "The Strokes", cleanTitle("The Strokes - Dine N' Dash (Audio)", "The Strokes"))
        assertEquals("Dine N' Dash" to "The Strokes", cleanTitle("The Strokes - Dine N' Dash (Audio)", null)) // untagged file: artist from the name
        assertEquals("Hello" to "Adele", cleanTitle("Adele - Hello [Official Music Video]", "Adele"))
        assertEquals("Despacito" to "Luis Fonsi", cleanTitle("Luis Fonsi - Despacito (Video Oficial) (HD)", null))
    }

    @Test
    fun keepsRealTitles() {
        assertEquals("Song (feat. Someone)" to "A", cleanTitle("Song (feat. Someone)", "A"))
        assertEquals("Live Forever (Live)" to "Oasis", cleanTitle("Live Forever (Live)", "Oasis"))
        assertEquals("Audio" to null, cleanTitle("Audio", null)) // a title that is only "noise" stays
        // a dash inside a tagged title whose left part isn't the artist stays as is
        assertEquals("Part 1 - The Beginning" to "Band", cleanTitle("Part 1 - The Beginning", "Band"))
    }
}
