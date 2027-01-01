package de.faunadex

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

/** The asset species.db, unpacked once per app version. */
@Synchronized
private fun <T> speciesDb(context: Context, use: (SQLiteDatabase) -> T): T {
    // The install time in the name makes every app update unpack its own species.db.
    val stamp = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
    val dir = context.noBackupFilesDir
    val file = File(dir, "species-$stamp.db")
    if (!file.exists()) {
        dir.listFiles { f -> f.name.startsWith("species-") }?.forEach { it.delete() }
        val tmp = File(dir, "species-tmp")
        try {
            context.assets.open("species.db").use { input -> tmp.outputStream().use(input::copyTo) }
            check(tmp.renameTo(file))
        } finally {
            tmp.delete() // never keep half a copy taking up a full disk
        }
    }
    return SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use(use)
}

private fun <T> SQLiteDatabase.list(sql: String, vararg args: String, row: (Cursor) -> T): List<T> =
    rawQuery(sql, args).use { c -> buildList(c.count) { while (c.moveToNext()) add(row(c)) } }

fun loadSpecies(context: Context): List<Species> = speciesDb(context) { db ->
    db.list(
        "SELECT id, nr, sci, name, grp, continents, photo_url, photo_credit, count, traits FROM species " +
            "LEFT JOIN region ON region = 'world' AND species_id = id ORDER BY nr",
    ) { c ->
        Species(
            c.getInt(0), c.getInt(1), c.getString(2), c.getString(3), c.getString(4),
            c.getString(5).split(' ').filter(String::isNotEmpty), c.getString(6), c.getString(7), c.getInt(8),
            c.getString(9)?.split(' ')?.toSet().orEmpty(),
        )
    }
}

fun loadRegions(context: Context): List<String> =
    speciesDb(context) { db -> db.list("SELECT DISTINCT region FROM region") { it.getString(0) } }

/** The profile, if the animal has one, and its reports in Germany per month, January first. */
fun loadProfile(context: Context, id: Int): Pair<Profile?, List<Int>?> = speciesDb(context) { db ->
    Pair(
        db.list("SELECT text FROM profile WHERE species_id = ?", "$id") { parseProfile(it.getString(0)) }.firstOrNull(),
        db.list("SELECT counts FROM months WHERE species_id = ?", "$id") { it.getString(0).split(' ').map(String::toInt) }.firstOrNull(),
    )
}

/** Species id -> observations in [region]. */
fun loadCounts(context: Context, region: String): Map<Int, Int> = speciesDb(context) { db ->
    db.list("SELECT species_id, count FROM region WHERE region = ?", region) { it.getInt(0) to it.getInt(1) }.toMap()
}

/** Sea animals are rated among themselves: next to the much reported birds nearly all of them would be rare. */
fun loadRarities(context: Context, region: String): Map<Int, Rarity> = speciesDb(context) { db ->
    db.list("SELECT grp, id, count FROM region JOIN species ON id = species_id WHERE region = ?", region) {
        Triple(it.getString(0), it.getInt(1), it.getInt(2))
    }.groupBy { (grp) -> grp == "m" }.values
        .fold(emptyMap()) { all, group -> all + rarities(group.associate { it.second to it.third }) }
}

val CREATE_V2 = listOf(
    // AUTOINCREMENT: an id is never reused.
    "CREATE TABLE sighting (id INTEGER PRIMARY KEY AUTOINCREMENT, species_id INTEGER NOT NULL, " +
        "created INTEGER NOT NULL, time INTEGER NOT NULL, lat REAL, lon REAL, place TEXT, place_edited INTEGER NOT NULL)",
    "CREATE TABLE photo (id INTEGER PRIMARY KEY AUTOINCREMENT, sighting_id INTEGER NOT NULL, file TEXT NOT NULL)",
)

/** Version 1 had one sighting per species, keyed by the species. */
val MIGRATE_1_2 = listOf("ALTER TABLE sighting RENAME TO sighting_v1") + CREATE_V2 + listOf(
    "INSERT INTO sighting (species_id, created, time, lat, lon, place, place_edited) " +
        "SELECT species_id, created, time, lat, lon, place, place_edited FROM sighting_v1 ORDER BY created",
    "DROP TABLE sighting_v1",
)

/** The country of a sighting, for its badge; looked up later for the sightings that are already there. */
val MIGRATE_2_3 = listOf("ALTER TABLE sighting ADD COLUMN country TEXT")

/** The only data the user cannot get back: separate from species.db, written synchronously. */
class SightingDb(context: Context) : SQLiteOpenHelper(context, "sightings.db", null, 3) {
    override fun onCreate(db: SQLiteDatabase) = (CREATE_V2 + MIGRATE_2_3).forEach(db::execSQL)

    // SQLiteOpenHelper runs the whole upgrade in one transaction: all or nothing.
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
        ((if (oldVersion < 2) MIGRATE_1_2 else emptyList()) + MIGRATE_2_3).forEach(db::execSQL)

    fun all(): Map<Long, Sighting> {
        val db = writableDatabase
        // recordings are in there too: one table for all files, so version 2 needs no change
        val files = db.list("SELECT sighting_id, file FROM photo ORDER BY id") { it.getLong(0) to it.getString(1) }
            .groupBy({ it.first }, { it.second })
        return db.list("SELECT id, species_id, created, time, lat, lon, place, place_edited, country FROM sighting") { c ->
            val own = files[c.getLong(0)].orEmpty()
            Sighting(
                c.getLong(0), c.getInt(1), c.getLong(2), c.getLong(3), c.doubleOrNull(4), c.doubleOrNull(5),
                c.getString(6), c.getInt(7) != 0, own, c.getString(8), own.any(::isSound),
            )
        }.associateBy { it.id }
    }

    /** The first id never used so far. */
    fun nextId(): Long = 1 + readableDatabase.list(
        "SELECT max(ifnull((SELECT seq FROM sqlite_sequence WHERE name = 'sighting'), 0), " +
            "ifnull((SELECT max(id) FROM sighting), 0))",
    ) { it.getLong(0) }.first()

    /** The sighting's own row; its files are written by [addFile] and [removeFile]. */
    fun put(s: Sighting) {
        val values = ContentValues().apply {
            put("id", s.id)
            put("species_id", s.speciesId)
            put("created", s.created)
            put("time", s.time)
            put("lat", s.lat)
            put("lon", s.lon)
            put("place", s.place)
            put("place_edited", s.placeEdited)
            put("country", s.country)
        }
        writableDatabase.insertWithOnConflict("sighting", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun addFile(sighting: Long, file: String) {
        val values = ContentValues().apply {
            put("sighting_id", sighting)
            put("file", file)
        }
        writableDatabase.insertOrThrow("photo", null, values)
    }

    /** A new sighting together with its photo or recording: never one without the other. */
    fun put(s: Sighting, file: String) = transaction {
        put(s)
        addFile(s.id, file)
    }

    private fun transaction(work: () -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            work()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun removeFile(sighting: Long, file: String) {
        writableDatabase.delete("photo", "sighting_id = $sighting AND file = ?", arrayOf(file))
    }

    fun delete(id: Long) = transaction {
        writableDatabase.delete("photo", "sighting_id = $id", null)
        writableDatabase.delete("sighting", "id = $id", null)
    }

    private fun Cursor.doubleOrNull(i: Int) = if (isNull(i)) null else getDouble(i)
}
