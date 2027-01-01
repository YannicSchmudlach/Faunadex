package de.faunadex

import java.text.Normalizer
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale

const val COLS = 90
const val ROWS = 45

val GROUPS = linkedMapOf("s" to "Säugetiere", "v" to "Vögel", "r" to "Reptilien", "a" to "Amphibien")
val CONTINENTS = linkedMapOf(
    "eu" to "Europa", "as" to "Asien", "af" to "Afrika", "na" to "Nordamerika",
    "sa" to "Südamerika", "au" to "Australien und Ozeanien", "an" to "Antarktis",
)

data class Species(
    val id: Int, val nr: Int, val sci: String, val name: String, val grp: String,
    val continents: List<String>, val photoUrl: String?, val photoCredit: String?, val worldCount: Int = 0,
    /** What it looks like, as feature letter + value, e.g. "cN" = brown (tools/build_species.py); only for Germany's species. */
    val traits: Set<String> = emptySet(),
) {
    val searchKey = searchText("$name $sci")
}

fun searchText(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC).replace("\u00AD", "").lowercase(Locale.GERMAN)

enum class Status(val label: String) { ALL("Alle"), SEEN("Gesehen"), OPEN("Offen") }

enum class Rarity(val label: String) {
    COMMON("Häufig"), OCCASIONAL("Gelegentlich"), RARE("Selten"), VERY_RARE("Sehr selten");

    val isRare get() = this >= RARE
}

/** Everyday animals hardly anyone reports: house mouse, dog, cow, cat, sheep, goat, horse (species ids). */
private val EVERYDAY = setOf(44705, 47144, 74113, 118552, 121578, 123070, 209233)

/** How rare each species of a region is: the most reported fifth is common, and so on; equal counts, equal rarity. */
fun rarities(counts: Map<Int, Int>): Map<Int, Rarity> {
    val rank = HashMap<Int, Int>()
    counts.values.sortedDescending().forEachIndexed { i, n -> rank.putIfAbsent(n, i) }
    return counts.mapValues { (id, n) ->
        if (id in EVERYDAY) Rarity.COMMON else Rarity.entries[minOf(rank.getValue(n) * 5 / counts.size, 3)]
    }
}

data class Filter(
    val query: String = "",
    val status: Status = Status.ALL,
    val groups: Set<String> = emptySet(),
    val rarities: Set<Rarity> = emptySet(),
)

/**
 * [region] = the species of the chosen region; "Gesehen" shows every seen animal, also from elsewhere.
 * [rarity] is empty for the whole world, where the rarity filter does not apply.
 */
fun filterSpecies(
    all: List<Species>, f: Filter, seen: Set<Int>, region: Set<Int>, rarity: Map<Int, Rarity> = emptyMap(),
): List<Species> {
    val q = searchText(f.query.trim())
    return all.filter { s ->
        (if (f.status == Status.SEEN) s.id in seen else s.id in region && (f.status == Status.ALL || s.id !in seen)) &&
            (f.groups.isEmpty() || s.grp in f.groups) &&
            (f.rarities.isEmpty() || rarity.isEmpty() || rarity[s.id] in f.rarities) &&
            (q.isEmpty() || q in s.searchKey)
    }
}

/** What someone remembers of an animal, for "Am Bild suchen"; [traits] as in [Species.traits]. */
data class Look(val query: String = "", val group: String? = null, val traits: Set<String> = emptySet()) {
    val filters get() = traits.size + if (group == null) 0 else 1

    /** Colour and place mean the same for every group, all other features belong to one. */
    fun withGroup(group: String?) = copy(
        group = group,
        traits = traits.filterTo(mutableSetOf()) { it[0] == 'c' || it[0] == 'o' && (it != "ol" || group != "r" && group != "a") },
    )

    fun toggle(trait: String) = copy(traits = if (trait in traits) traits - trait else traits + trait)
}

/**
 * The region's animals for "Am Bild suchen", the likeliest first. An animal has every chosen colour;
 * of each other feature one of the chosen values is enough.
 * Rarity before count: pets are common, though hardly anyone reports them.
 */
fun lookalikes(all: Collection<Species>, look: Look, counts: Map<Int, Int>, rarity: Map<Int, Rarity>): List<Species> {
    val q = searchText(look.query.trim())
    val (colours, others) = look.traits.partition { it[0] == 'c' }
    val features = others.groupBy { it[0] }.values
    return all.filter { s ->
        s.id in counts && (look.group == null || s.grp == look.group) && q in s.searchKey &&
            s.traits.containsAll(colours) && features.all { values -> values.any(s.traits::contains) }
    }
        .sortedWith(compareBy<Species> { rarity[it.id] }.thenByDescending { counts[it.id] })
}

fun smallPhoto(url: String?) = url?.replace("/medium.", "/small.")

/** Counts the visible pixels of one GBIF tile (tileX 0 = west, 1 = east half of the world) into [counts]. */
fun countTile(argb: IntArray, width: Int, height: Int, tileX: Int, counts: IntArray) {
    for (y in 0 until height) for (x in 0 until width) {
        if (argb[y * width + x] ushr 24 > 20) {
            val col = (tileX * width + x) * COLS / (2 * width)
            counts[y * ROWS / height * COLS + col]++
        }
    }
}

/** One string of 0/1 per row; a cell is range when at least two pixels fall into it. */
fun toGrid(counts: IntArray): List<String> =
    List(ROWS) { r -> String(CharArray(COLS) { c -> if (counts[r * COLS + c] >= 2) '1' else '0' }) }

// Map coordinates of the cropped world map: 360 x 164 units, one unit per degree, top edge 82°N.
const val MAP_WIDTH = 360f
const val MAP_HEIGHT = 164f
const val FIRST_ROW = 2

fun toMap(lat: Double, lon: Double): Pair<Float, Float> =
    (lon + 180).toFloat().coerceIn(0f, MAP_WIDTH) to (82 - lat).toFloat().coerceIn(0f, MAP_HEIGHT)

fun fromMap(x: Float, y: Float): Pair<Double, Double> =
    82.0 - y.coerceIn(0f, MAP_HEIGHT) to x.coerceIn(0f, MAP_WIDTH) - 180.0

// A sighting's time is the wall clock on site, encoded as if it were UTC, so a later zone change cannot shift it.
fun wallMillis(local: LocalDateTime = LocalDateTime.now()): Long = local.toInstant(ZoneOffset.UTC).toEpochMilli()
fun wallTime(millis: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC)

data class Sighting(
    /** Never reused, so a late location or place name cannot land on another sighting. */
    val id: Long,
    val speciesId: Int,
    val created: Long,
    /** See [wallMillis]; not a real timestamp. */
    val time: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    val place: String? = null,
    val placeEdited: Boolean = false,
    /** Names of its photos and sound recordings, see [mediaFile]. */
    val files: List<String> = emptyList(),
) {
    val photos get() = files.filterNot(::isSound)
    val sounds get() = files.filter(::isSound)
}

fun isSound(file: String) = file.endsWith(".wav")

data class Place(val lat: Double, val lon: Double, val name: String?)

fun newestFirst(all: Collection<Sighting>, speciesId: Int): List<Sighting> =
    all.filter { it.speciesId == speciesId }.sortedWith(compareByDescending<Sighting> { it.time }.thenByDescending { it.id })

/** Result of a location arriving; null = the sighting is gone or the user chose a place, so discard it. */
fun withLocation(current: Sighting?, lat: Double, lon: Double): Sighting? =
    current?.takeIf { !it.placeEdited }?.copy(lat = lat, lon = lon, place = null)

/** Result of a geocoded name for [lat]/[lon]; null = the sighting moved, was deleted or already has a name. */
fun withName(current: Sighting?, lat: Double, lon: Double, name: String): Sighting? =
    current?.takeIf { it.lat == lat && it.lon == lon && it.place == null }?.copy(place = name)

/** A user edit; [place] null keeps the stored place (and still lets a pending location arrive). */
fun edited(current: Sighting, time: Long, place: Place?): Sighting =
    if (place == null) current.copy(time = time)
    else current.copy(time = time, lat = place.lat, lon = place.lon, place = place.name, placeEdited = true)

/** The time after confirming a picker: unchanged minutes keep [old] (never "future"), null = in the future. */
fun pickedTime(old: Long, picked: LocalDateTime, now: Long = wallMillis()): Long? =
    if (picked.truncatedTo(ChronoUnit.MINUTES) == wallTime(old).truncatedTo(ChronoUnit.MINUTES)) old
    else wallMillis(picked).takeIf { it <= now }

/**
 * The sighting the pending [file] was already entered as, although the restored screen state does not know it
 * (the process died after the entry). Null = not entered yet, or it is the automatic entry [banner] still offers to undo.
 */
fun enteredUnnoticed(sightings: Collection<Sighting>, file: String, banner: Long?): Sighting? {
    val entry = sightings.filter { file in it.files }
    return entry.firstOrNull().takeIf { entry.none { it.id == banner } }
}

/** A tap this soon after the screen changed was aimed at what stood there before. */
fun isDoubleTap(changed: Long, now: Long) = now - changed < 500
