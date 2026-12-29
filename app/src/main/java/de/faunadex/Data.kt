package de.faunadex

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

fun loadSpecies(context: Context): List<Species> {
    // The install time in the name makes every app update unpack its own species.db.
    val stamp = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    val dir = context.noBackupFilesDir
    val file = File(dir, "species-$stamp.db")
    if (!file.exists()) {
        dir.listFiles { f -> f.name.startsWith("species-") }?.forEach { it.delete() }
        val tmp = File(dir, "species-tmp")
        context.assets.open("species.db").use { input -> tmp.outputStream().use(input::copyTo) }
        check(tmp.renameTo(file))
    }
    return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
        db.rawQuery(
            "SELECT id, nr, sci, name, grp, continents, photo_url, photo_credit FROM species ORDER BY nr", null,
        ).use { c ->
            List(c.count) {
                c.moveToNext()
                Species(
                    c.getInt(0), c.getInt(1), c.getString(2), c.getString(3), c.getString(4),
                    c.getString(5).split(' ').filter(String::isNotEmpty), c.getString(6), c.getString(7),
                )
            }
        }
    }
}

/** The only data the user cannot get back: separate from species.db, written synchronously. */
class SightingDb(context: Context) : SQLiteOpenHelper(context, "sightings.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) = db.execSQL(
        "CREATE TABLE sighting (species_id INTEGER PRIMARY KEY, created INTEGER NOT NULL, time INTEGER NOT NULL, " +
            "lat REAL, lon REAL, place TEXT, place_edited INTEGER NOT NULL)",
    )

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun all(): Map<Int, Sighting> = readableDatabase.rawQuery(
        "SELECT species_id, created, time, lat, lon, place, place_edited FROM sighting", null,
    ).use { c ->
        buildMap {
            while (c.moveToNext()) {
                put(
                    c.getInt(0),
                    Sighting(
                        c.getInt(0), c.getLong(1), c.getLong(2), c.doubleOrNull(3), c.doubleOrNull(4),
                        c.getString(5), c.getInt(6) != 0,
                    ),
                )
            }
        }
    }

    fun put(s: Sighting) {
        val values = ContentValues().apply {
            put("species_id", s.speciesId)
            put("created", s.created)
            put("time", s.time)
            put("lat", s.lat)
            put("lon", s.lon)
            put("place", s.place)
            put("place_edited", s.placeEdited)
        }
        writableDatabase.insertWithOnConflict("sighting", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun delete(speciesId: Int) {
        writableDatabase.delete("sighting", "species_id = $speciesId", null)
    }

    private fun Cursor.doubleOrNull(i: Int) = if (isNull(i)) null else getDouble(i)
}
