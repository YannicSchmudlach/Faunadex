package de.faunadex

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.DriverManager

/** The filter of "Am Bild suchen" against the species.db that ships. */
class LookTest {
    private val counts = HashMap<Int, Int>()
    private val german = DriverManager.getConnection("jdbc:sqlite:src/main/assets/species.db").use { db ->
        val rows = db.createStatement().executeQuery(
            "SELECT id, nr, sci, name, grp, traits, count FROM species JOIN region ON species_id = id WHERE region = 'DE'",
        )
        buildList {
            while (rows.next()) {
                counts[rows.getInt(1)] = rows.getInt(7)
                val traits = rows.getString(6)?.split(' ')?.toSet().orEmpty()
                add(Species(rows.getInt(1), rows.getInt(2), rows.getString(3), rows.getString(4), rows.getString(5), emptyList(), null, null, 0, traits))
            }
        }
    }

    private fun names(look: Look) = lookalikes(german, look, counts, rarities(counts)).map { it.name }

    @Test
    fun everyChoiceFindsAnAnimalAndEveryAnimalHasTraits() {
        assertEquals(emptyList<String>(), german.filter { it.traits.isEmpty() }.map { it.name })
        COLOURS.keys.forEach { assertTrue(it, names(Look(traits = setOf(it))).isNotEmpty()) }
        FEATURES.forEach { (group, features) ->
            features.forEach { f ->
                assertEquals("one letter per feature: ${f.title}", 1, f.traits.map { it.key[0] }.toSet().size)
                f.traits.forEach { assertTrue("$group ${it.key}", names(Look(group = group, traits = setOf(it.key))).isNotEmpty()) }
            }
            // otherwise a feature could never be chosen right for some animal; only whales have none of the tails
            val inGroup = german.filter { it.grp == group }
            features.filter { it.title != "Besonderes" }.forEach { f ->
                assertEquals(f.title, emptyList<String>(), inGroup.filter { s -> f.traits.none { it.key in s.traits } && !(f.title == "Schwanz" && "xo" in s.traits) }.map { it.name })
            }
        }
    }

    @Test
    fun coloursAllOtherValuesAny() {
        val kingfisher = names(Look(group = "v", traits = setOf("cB", "cO", "bl")))
        assertTrue("$kingfisher", "Eisvogel" in kingfisher && "Graureiher" !in kingfisher)
        assertTrue("one beak of two is enough", "Eisvogel" in names(Look(group = "v", traits = setOf("cB", "bl", "bk"))))
        assertEquals(listOf("Braunbrustigel"), names(Look(group = "s", traits = setOf("xs"))))
        assertEquals("Kreuzotter", names(Look(group = "r", traits = setOf("ks", "pz"))).first())
    }

    @Test
    fun seaAnimalsAreFoundByGroupAndWater() {
        assertTrue("Ohrenqualle" in names(Look(group = "m")))
        assertTrue(names(Look(traits = setOf("ow"))).containsAll(listOf("Ohrenqualle", "Eisvogel")))
    }

    @Test
    fun anotherGroupKeepsOnlyWhatFits() {
        val bird = Look("x", "v", setOf("cG", "s1", "bl", "ow", "ol"))
        assertEquals(Look("x", "s", setOf("cG", "ow", "ol")), bird.withGroup("s"))
        assertEquals("no frog in the air", Look("x", "a", setOf("cG", "ow")), bird.withGroup("a"))
        assertEquals(setOf("cG", "ow", "ol"), bird.withGroup(null).traits)
        assertEquals("sea animals can only be filtered as a group", Look("x", "m"), bird.withGroup("m"))
    }
}
