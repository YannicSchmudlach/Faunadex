package de.faunadex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.DriverManager

/** The animal page against the species.db that ships. */
class ProfileTest {
    private fun <T> rows(sql: String, read: (java.sql.ResultSet) -> T): List<T> =
        DriverManager.getConnection("jdbc:sqlite:src/main/assets/species.db").use { db ->
            val rows = db.createStatement().executeQuery(sql)
            buildList { while (rows.next()) add(read(rows)) }
        }

    @Test
    fun everyProfileIsComplete() {
        val ids = rows("SELECT id FROM species") { it.getInt(1) }.toSet()
        val profiles = rows("SELECT species_id, name, text, photo_credit FROM profile JOIN species ON id = species_id") {
            Triple(it.getInt(1), it.getString(2) to it.getString(4), parseProfile(it.getString(3)))
        }
        assertTrue("${profiles.size}", profiles.size >= 120)
        profiles.forEach { (id, about, p) ->
            val (name, credit) = about
            assertTrue(name, p.marks.size in 2..5 && p.extras.size >= 2 && p.facts.any { it.first == "Futter" })
            p.marks.forEach { assertTrue("$name ${it.title}", it.x in 0f..1f && it.y in 0f..1f && it.width in 0f..1f && it.text.isNotBlank()) }
            p.other?.let { assertTrue(name, it.first in ids && it.first != id) }
            assertTrue("$name: no cut-outs from a photo that forbids them", "-ND" !in credit || p.marks.all { it.width == 0f })
        }
    }

    @Test
    fun monthsInWords() {
        rows("SELECT counts FROM months") { it.getString(1).split(' ').map(String::toInt) }.forEach { assertEquals(12, it.size) }
        assertEquals("Das ganze Jahr, am meisten im März", monthText(listOf(5, 5, 9, 5, 5, 5, 5, 5, 5, 5, 5, 5)))
        assertEquals("April bis September, am meisten im Mai", monthText(listOf(0, 0, 1, 50, 99, 80, 70, 60, 50, 4, 0, 0)))
        assertEquals("across the new year", "November bis Februar, am meisten im Januar", monthText(listOf(9, 5, 0, 0, 0, 0, 0, 0, 0, 0, 3, 4)))
        assertEquals("with a gap", "Am meisten im Oktober", monthText(listOf(0, 0, 0, 8, 0, 0, 0, 0, 0, 9, 0, 0)))
        assertEquals("one month only", "Am meisten im Mai", monthText(listOf(0, 0, 0, 0, 7, 0, 0, 0, 0, 0, 0, 0)))
    }

    @Test
    fun closeUpFillsTheFrame() {
        // a quarter of a 1000 x 600 photo in a 350 x 268 frame
        val scale = closeUpScale(.25f, 1000f, 600f, 350f, 268f)
        assertEquals(1.4f, scale, .001f)
        assertEquals("spot in the middle", 175 - 700, closeUpStart(.5f, 1400, 350))
        assertEquals("never beyond the left edge", 0, closeUpStart(.02f, 1400, 350))
        assertEquals("nor the right one", 350 - 1400, closeUpStart(.99f, 1400, 350))
        assertEquals("a flat photo is enlarged to the height", 268 / 300f, closeUpScale(1f, 1000f, 300f, 350f, 268f), .001f)
        assertEquals("rounding must not crash", 0, closeUpStart(.5f, 349, 350))
    }
}
