package de.faunadex

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SoundTest {
    @Test
    fun windowsCoverTheWholeRecording() {
        assertEquals(listOf(0), windows(0))
        assertEquals(listOf(0), windows(3 * RATE))
        assertEquals(listOf(0, 3 * RATE / 2), windows(3 * RATE + 1))
        assertEquals(19, windows(30 * RATE).size)
        for (size in 1..MAX_SECONDS * RATE step 7919) assertTrue(windows(size).last() + 3 * RATE >= size)
    }

    @Test
    fun theBestMomentCountsAndOnlyBirdsOfTheRegion() {
        val ids = intArrayOf(1, 0, 2, 3, 4, 5)
        val scores = listOf(floatArrayOf(.2f, .9f, .1f, .1f, .9f, .05f), floatArrayOf(.3f, .9f, .7f, .1f, .9f, .05f))
        val found = rankBirds(scores, ids, mapOf(1 to 9, 2 to 1, 3 to 5, 5 to 5))
        assertEquals(listOf(2 to .7f, 1 to .3f, 3 to .1f), found.map { it.speciesId to it.confidence })
        assertTrue(rankBirds(scores, ids, mapOf(5 to 5)).isEmpty())
        assertTrue(rankBirds(emptyList(), ids, mapOf(1 to 9)).isEmpty())
    }

    @Test
    fun aRecordingSurvivesItsFile() {
        val file = File.createTempFile("sound", ".wav")
        val samples = shortArrayOf(0, 1, -1, Short.MAX_VALUE, Short.MIN_VALUE)
        assertTrue(writeWav(file, samples))
        assertArrayEquals(samples, readWav(file))
        assertEquals(44L + 2 * samples.size, file.length())
        file.delete()
        assertEquals(1f, loudness(samples, 0, samples.size), 0f)
        assertEquals(0f, loudness(samples, 0, 1), 0f)
    }
}
