package de.faunadex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecognizerTest {
    private val ids = intArrayOf(1, 2, 3, 0)

    // species 1 and 2 look the same, 3 and the reject label point elsewhere
    private val vectors = byteArrayOf(127, 0, 127, 0, 0, 127, -127, 0)

    @Test
    fun frequencyBreaksTiesAndSpeciesOutsideTheRegionAreLeftOut() {
        val matches = rank(floatArrayOf(1f, 0f), ids, vectors, mapOf(1 to 10, 2 to 1000))
        assertEquals(listOf(2, 1), matches.map { it.speciesId })
        // 0.6 * ln(100) apart: 100^0.6 = 15.85 times as likely
        assertEquals(15.85f, matches[0].confidence / matches[1].confidence, 0.01f)
        assertEquals(1f, matches.sumOf { it.confidence.toDouble() }.toFloat(), 0.001f)
    }

    @Test
    fun nothingFits() {
        assertTrue(rank(floatArrayOf(-1f, 0f), ids, vectors, mapOf(1 to 5, 3 to 5)).isEmpty())
        assertTrue(rank(floatArrayOf(1f, 0f), ids, vectors, emptyMap()).isEmpty())
        assertTrue(rank(floatArrayOf(1f, 0f), ids, vectors, mapOf(99 to 5)).isEmpty())
    }
}
