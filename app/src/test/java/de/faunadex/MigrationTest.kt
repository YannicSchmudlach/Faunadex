package de.faunadex

import org.junit.Assert.assertEquals
import org.junit.Test
import java.sql.DriverManager
import java.sql.Statement

class MigrationTest {
    private fun Statement.rows(sql: String) = executeQuery(sql).let { r ->
        buildList { while (r.next()) add((1..r.metaData.columnCount).map { r.getObject(it)?.toString() }) }
    }

    @Test
    fun everySightingSurvivesVersion2() = DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
        db.createStatement().use { sql ->
            // the table exactly as version 1 created it
            sql.execute(
                "CREATE TABLE sighting (species_id INTEGER PRIMARY KEY, created INTEGER NOT NULL, time INTEGER NOT NULL, " +
                    "lat REAL, lon REAL, place TEXT, place_edited INTEGER NOT NULL)",
            )
            sql.execute("INSERT INTO sighting VALUES (42069, 200, 1000, 52.5, 13.4, 'Berlin', 1)")
            sql.execute("INSERT INTO sighting VALUES (46001, 100, 900, NULL, NULL, NULL, 0)")
            val columns = "species_id, created, time, lat, lon, place, place_edited"
            val before = sql.rows("SELECT $columns FROM sighting ORDER BY species_id")

            MIGRATE_1_2.forEach(sql::execute)

            assertEquals(before, sql.rows("SELECT $columns FROM sighting ORDER BY species_id"))
            assertEquals(listOf(listOf("1", "46001"), listOf("2", "42069")), sql.rows("SELECT id, species_id FROM sighting ORDER BY id"))
            // several sightings of one species are possible now, and ids are not reused
            sql.execute("DELETE FROM sighting WHERE id = 2")
            sql.execute("INSERT INTO sighting (species_id, created, time, place_edited) VALUES (46001, 300, 1100, 0)")
            assertEquals(listOf(listOf("1"), listOf("3")), sql.rows("SELECT id FROM sighting WHERE species_id = 46001 ORDER BY id"))
            assertEquals(emptyList<Any>(), sql.rows("SELECT * FROM photo"))
        }
    }

    @Test
    fun everySightingSurvivesVersion3() = DriverManager.getConnection("jdbc:sqlite::memory:").use { db ->
        db.createStatement().use { sql ->
            CREATE_V2.forEach(sql::execute)
            sql.execute("INSERT INTO sighting VALUES (7, 42069, 200, 1000, 52.5, 13.4, 'Berlin', 1)")
            sql.execute("INSERT INTO photo VALUES (1, 7, 'a.wav')")

            MIGRATE_2_3.forEach(sql::execute)

            assertEquals(listOf(listOf("7", "42069", "200", "1000", "52.5", "13.4", "Berlin", "1", null)), sql.rows("SELECT * FROM sighting"))
            assertEquals(listOf(listOf("1", "7", "a.wav")), sql.rows("SELECT * FROM photo"))
        }
    }
}
