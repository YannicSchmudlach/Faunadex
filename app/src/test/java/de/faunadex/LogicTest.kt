package de.faunadex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.util.TimeZone

class LogicTest {
    private val all = listOf(
        Species(1, 1, "Vulpes vulpes", "Rotfuchs", "s", listOf("eu", "na"), null, null),
        Species(2, 2, "Strix aluco", "Waldkauz", "v", listOf("eu"), null, null),
        Species(3, 3, "Iguana iguana", "Grüner Leguan", "r", emptyList(), null, null),
    )

    private fun ids(f: Filter) = filterSpecies(all, f, setOf(2)).map { it.id }

    @Test
    fun filters() {
        assertEquals(listOf(1, 2, 3), ids(Filter()))
        assertEquals(listOf(3), ids(Filter(query = " GRÜN ")))
        assertEquals("decomposed input", listOf(3), ids(Filter(query = "gru\u0308n")))
        assertEquals(listOf(1), ids(Filter(query = "vulpes")))
        assertEquals(listOf(2), ids(Filter(status = Status.SEEN)))
        assertEquals(listOf(1, 3), ids(Filter(status = Status.OPEN)))
        assertEquals(listOf(1, 3), ids(Filter(groups = setOf("s", "r"))))
        assertEquals(listOf(1), ids(Filter(continents = setOf("na", "af"))))
        assertEquals(emptyList<Int>(), ids(Filter(continents = setOf("eu"), groups = setOf("r"))))
    }

    @Test
    fun tileReduction() {
        val counts = IntArray(COLS * ROWS)
        val pixels = IntArray(512 * 512)
        val opaque = 0xFF000000.toInt()
        pixels[0] = opaque
        pixels[1] = opaque
        pixels[511 * 512 + 511] = opaque // a single pixel is not enough
        countTile(pixels, 512, 512, 0, counts)
        countTile(pixels, 512, 512, 1, counts)
        val grid = toGrid(counts)
        assertEquals(ROWS, grid.size)
        assertEquals('1', grid[0][0])
        assertEquals('1', grid[0][45])
        assertEquals('0', grid[44][44])
        assertEquals(2, grid.sumOf { row -> row.count { it == '1' } })
    }

    @Test
    fun mapCoordinates() {
        assertEquals(193.4f to 29.5f, toMap(52.5, 13.4))
        val (lat, lon) = fromMap(193.4f, 29.5f)
        assertEquals(52.5, lat, 0.001)
        assertEquals(13.4, lon, 0.001)
        assertEquals(0f to MAP_HEIGHT, toMap(-90.0, -180.0))
    }

    @Test
    fun lateLocation() {
        val marked = Sighting(1, created = 100, time = 100)
        assertEquals(52.0, withLocation(marked, 100, 52.0, 13.0)!!.lat!!, 0.0)
        assertNull("deleted", withLocation(null, 100, 52.0, 13.0))
        assertNull("marked again", withLocation(marked.copy(created = 200), 100, 52.0, 13.0))
        assertNull("place edited", withLocation(edited(marked, 90, Place(1.0, 2.0, "Ort")), 100, 52.0, 13.0))
        val timeOnly = withLocation(edited(marked, 90, null), 100, 52.0, 13.0)!!
        assertEquals(90L, timeOnly.time)
        assertEquals(13.0, timeOnly.lon!!, 0.0)
    }

    @Test
    fun wallClockSurvivesZoneChange() {
        val before = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Australia/Sydney"))
            val onSite = LocalDateTime.of(2026, 3, 29, 2, 30) // does not exist in Berlin (DST gap)
            val stored = wallMillis(onSite)
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
            assertEquals(onSite, wallTime(stored))
        } finally {
            TimeZone.setDefault(before)
        }
    }

    @Test
    fun lateName() {
        val s = Sighting(1, 100, 100, 52.0, 13.0)
        assertEquals("Berlin", withName(s, 52.0, 13.0, "Berlin")!!.place)
        assertNull(withName(null, 52.0, 13.0, "Berlin"))
        assertNull("moved", withName(s.copy(lat = 1.0), 52.0, 13.0, "Berlin"))
        assertNull("already named", withName(s.copy(place = "Eigener"), 52.0, 13.0, "Berlin"))
    }
}
