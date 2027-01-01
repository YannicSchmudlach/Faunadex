package de.faunadex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File
import java.sql.DriverManager
import java.time.LocalDateTime
import java.util.TimeZone

class LogicTest {
    private val all = listOf(
        Species(1, 1, "Vulpes vulpes", "Rotfuchs", "s", listOf("eu", "na"), null, null),
        Species(2, 2, "Strix aluco", "Waldkauz", "v", listOf("eu"), null, null),
        Species(3, 3, "Iguana iguana", "Grüner Leguan", "r", emptyList(), null, null),
    )

    private fun ids(f: Filter, region: Set<Int> = setOf(1, 2, 3)) = filterSpecies(all, f, setOf(2), region).map { it.id }

    @Test
    fun filters() {
        assertEquals(listOf(1, 2, 3), ids(Filter()))
        assertEquals(listOf(3), ids(Filter(query = " GRÜN ")))
        assertEquals("weissstorch", searchText("Weißstorch"))
        assertEquals("westatlantischereiterkrabbe", searchText("Westatlantische Reiter-Krabbe"))
        assertEquals("decomposed input", listOf(3), ids(Filter(query = "gru\u0308n")))
        assertEquals(listOf(1), ids(Filter(query = "vulpes")))
        assertEquals(listOf(2), ids(Filter(status = Status.SEEN)))
        assertEquals(listOf(1, 3), ids(Filter(status = Status.OPEN)))
        assertEquals(listOf(1, 3), ids(Filter(groups = setOf("s", "r"))))
    }

    @Test
    fun regionAndSeen() {
        assertEquals(listOf(1), ids(Filter(), setOf(1)))
        assertEquals(listOf(1), ids(Filter(status = Status.OPEN), setOf(1, 2)))
        assertEquals("seen elsewhere stays under Gesehen", listOf(2), ids(Filter(status = Status.SEEN), setOf(1)))
        assertEquals(emptyList<Int>(), ids(Filter(status = Status.SEEN, groups = setOf("s")), setOf(1)))
    }

    @Test
    fun rarityByFifths() {
        // ten species: two common, two occasional, two rare, the rest very rare; equal counts share the better one
        val r = rarities(listOf(900, 800, 70, 60, 50, 5, 5, 2, 1, 1).withIndex().associate { (i, n) -> i to n })
        assertEquals("0011222333", (0..9).joinToString("") { "${r.getValue(it).ordinal}" })
        assertEquals("a cat is never rare", Rarity.COMMON, rarities(mapOf(1 to 9, 2 to 8, 3 to 7, 118552 to 1)).getValue(118552))
        assertEquals(emptyMap<Int, Rarity>(), rarities(emptyMap()))
    }

    @Test
    fun rarityFilter() {
        val rarity = mapOf(1 to Rarity.COMMON, 3 to Rarity.RARE)
        fun ids(f: Filter, rarity: Map<Int, Rarity>) = filterSpecies(all, f, setOf(2), setOf(1, 3), rarity).map { it.id }
        val rare = Filter(rarities = setOf(Rarity.RARE, Rarity.VERY_RARE))
        assertEquals(listOf(3), ids(rare, rarity))
        assertEquals("seen elsewhere has no rarity here", emptyList<Int>(), ids(rare.copy(status = Status.SEEN), rarity))
        assertEquals("whole world: no rarity, no filter", listOf(1, 3), ids(rare, emptyMap()))
    }

    @Test
    fun lookalikesLikeliestFirst() {
        val birds = listOf(
            Species(4, 4, "Parus major", "Kohlmeise", "v", emptyList(), null, null),
            Species(5, 5, "Cyanistes caeruleus", "Blaumeise", "v", emptyList(), null, null),
            Species(6, 6, "Gallus gallus", "Haushuhn", "v", emptyList(), null, null),
        )
        val counts = mapOf(1 to 50, 2 to 10, 4 to 20, 5 to 30, 6 to 1)
        val rarity = mapOf(1 to Rarity.COMMON, 2 to Rarity.RARE, 4 to Rarity.COMMON, 5 to Rarity.COMMON, 6 to Rarity.COMMON)
        fun ids(look: Look, rarity: Map<Int, Rarity>) = lookalikes(all + birds, look, counts, rarity).map { it.id }
        assertEquals("a pet stays before rare animals", listOf(5, 4, 6, 2), ids(Look(group = "v"), rarity))
        assertEquals("whole world: by count alone", listOf(5, 4, 2, 6), ids(Look(group = "v"), emptyMap()))
        assertEquals("every group", listOf(1, 5, 4, 6, 2), ids(Look(), rarity))
        assertEquals(listOf(1), ids(Look(" FUCHS"), rarity))
        assertEquals("name and filter together", emptyList<Int>(), ids(Look("fuchs", "v"), rarity))
        assertEquals("not in this region", emptyList<Int>(), ids(Look(group = "r"), rarity))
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

    private fun sighting(id: Long, time: Long = 100) = Sighting(id, 1, created = time, time = time)

    @Test
    fun lateLocationAndUndoWithSeveralSightings() {
        var all = listOf(sighting(1, 100), sighting(2, 300), sighting(3, 200)).associateBy { it.id }
        assertEquals(listOf(2L, 3L, 1L), newestFirst(all.values, 1).map { it.id })
        all = all - 2L // undo / delete removes exactly that one
        assertEquals(listOf(3L, 1L), newestFirst(all.values, 1).map { it.id })
        assertNull("deleted", withLocation(all[2L], 52.0, 13.0))
        assertEquals(1L, withLocation(all[1L], 52.0, 13.0)!!.id)
        assertNull("place chosen", withLocation(edited(all.getValue(3L), 90, Place(1.0, 2.0, "Ort")), 52.0, 13.0))
        val timeOnly = withLocation(edited(all.getValue(1L), 90, null), 52.0, 13.0)!!
        assertEquals(90L, timeOnly.time)
        assertEquals(13.0, timeOnly.lon!!, 0.0)
    }

    @Test
    fun unchangedTimeIsNeverInTheFuture() {
        val stored = wallMillis(LocalDateTime.of(2026, 5, 1, 12, 30, 45))
        val earlier = stored - 3_600_000 // travelled west: "now" lies before the stored time
        assertEquals(stored, pickedTime(stored, LocalDateTime.of(2026, 5, 1, 12, 30), earlier))
        assertNull(pickedTime(stored, LocalDateTime.of(2026, 5, 1, 12, 31), earlier))
        val before = LocalDateTime.of(2026, 5, 1, 9, 0)
        assertEquals(wallMillis(before), pickedTime(stored, before, earlier))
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
        val s = Sighting(1, 1, 100, 100, 52.0, 13.0)
        assertEquals("Berlin", withName(s, 52.0, 13.0, "Berlin", "DE")!!.place)
        assertNull(withName(null, 52.0, 13.0, "Berlin", "DE"))
        assertNull("moved", withName(s.copy(lat = 1.0), 52.0, 13.0, "Berlin", "DE"))
        val named = withName(s.copy(place = "Eigener"), 52.0, 13.0, "Berlin", "DE")!!
        assertEquals("already named, only the country is new", "Eigener" to "DE", named.place to named.country)
        // a new position drops the country of the old one
        assertNull(edited(named, 100, Place(1.0, 2.0, "Ort")).country)
        assertNull(withLocation(named, 1.0, 2.0)!!.country)
        assertEquals("DE", edited(named, 90, null).country)
    }

    @Test
    fun aPhotoIsEnteredOnlyOnce() {
        val entry = Sighting(3, 42069, 0, 0, files = listOf("a.jpg"))
        // not entered yet, e.g. killed during recognition or after "Rückgängig"
        assertNull(enteredUnnoticed(listOf(entry), "b.jpg", null))
        // entered, but the restored state still waits for it
        assertEquals(entry, enteredUnnoticed(listOf(entry), "a.jpg", null))
        assertEquals(entry, enteredUnnoticed(listOf(entry), "a.jpg", 2))
        // the automatic entry with "Rückgängig" still offered stays as it is
        assertNull(enteredUnnoticed(listOf(entry), "a.jpg", 3))
    }

    @Test
    fun onlyATapRightAfterAChangeIsADoubleTap() {
        assertTrue(isDoubleTap(1000, 1150))
        assertTrue(isDoubleTap(1000, 1450))
        assertFalse(isDoubleTap(1000, 1500))
    }

    private fun at(day: Int, hour: Int, month: Int = 5) = wallMillis(LocalDateTime.of(2026, month, day, hour, 0))

    @Test
    fun animalBadgesCountEachThingOnce() {
        val species = (all + Species(4, 4, "Alcedo atthis", "Eisvogel", "v", listOf("eu"), null, null, traits = setOf("ow")))
            .associateBy { it.id }
        val sightings = listOf(
            Sighting(1, 2, 0, at(9, 23), country = "DE", heard = true),
            Sighting(2, 2, 0, at(3, 4), country = "AT"), // the same owl earlier, entered later
            Sighting(3, 1, 0, at(4, 5)),
            Sighting(4, 4, 0, at(1, 21, month = 6), country = "DE"),
        )
        val rarity = mapOf("DE" to mapOf(2 to Rarity.COMMON, 4 to Rarity.RARE), "AT" to mapOf(2 to Rarity.VERY_RARE))
        val badges = animalBadges(sightings, species, rarity).associateBy { it.id }
        assertEquals("first time counts", listOf(at(3, 4), at(1, 21, month = 6)), badges.getValue("voegel").times)
        assertEquals("rare only in Austria", listOf(at(3, 4), at(1, 21, month = 6)), badges.getValue("selten").times)
        assertEquals("5 o'clock is no longer night", listOf(at(3, 4)), badges.getValue("nacht").times)
        assertEquals(listOf(at(1, 21, month = 6)), badges.getValue("wasser").times)
        assertEquals(1, badges.getValue("ohren").times.size)
        assertEquals(2, badges.getValue("jahr").times.size)
        assertEquals("two rare finds are not enough for level 1", 0 to 10, badges.getValue("selten").let { it.level to it.next })
        assertEquals(0 to 10, badges.getValue("voegel").let { it.level to it.next })
    }

    @Test
    fun countryBadgesMostSpeciesFirst() {
        fun seen(id: Long, species: Int, country: String?) = Sighting(id, species, 0, id, country = country)
        val badges = countryBadges(
            listOf(seen(1, 1, "AT"), seen(2, 1, "AT"), seen(3, 1, "DE"), seen(4, 2, "DE"), seen(5, 3, ""), seen(6, 3, null)),
        )
        assertEquals(listOf("Deutschland" to 2, "Österreich" to 1), badges.map { it.name to it.times.size })
        val sameSize = countryBadges(listOf(seen(1, 1, "CY"), seen(2, 1, "EG"), seen(3, 1, "AL")))
        assertEquals(listOf("Ägypten", "Albanien", "Zypern"), sameSize.map { it.name })
        fun level(n: Int) = countryBadges((1..n).map { seen(it.toLong(), it, "GB") }).single().level
        assertEquals(listOf(0, 1, 1, 2, 2, 3), listOf(9, 10, 49, 50, 99, 100).map(::level))
        val all = countryBadges((1..100).map { seen(it.toLong(), it, "GB") }).single()
        assertEquals("Großbritannien", all.name)
        assertEquals(3, all.level)
        assertNull(all.next)
    }

    @Test
    fun everyBadgeHasItsPictures() {
        val names = File("src/main/assets/badges").list()!!.toSet()
        val themes = animalBadges(emptyList(), emptyMap(), emptyMap())
        val countries = DriverManager.getConnection("jdbc:sqlite:src/main/assets/species.db").use { db ->
            val found = db.createStatement().executeQuery("SELECT DISTINCT region FROM region WHERE region = upper(region)")
            buildList { while (found.next()) add(found.getString(1)) }
        }
        assertTrue(countries.size > 200)
        val needed = themes.flatMap { b -> (0..b.goals.size).map { "${b.id}-$it.webp" } } +
            (countries + "XX" + "rand").flatMap { c -> (1..3).map { "$c-$it.webp" } }
        assertEquals(emptySet<String>(), needed.toSet() - names)
    }
}
