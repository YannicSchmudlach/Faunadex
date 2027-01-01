package de.faunadex

import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

const val COLS = 90
const val ROWS = 45

val GROUPS = linkedMapOf("s" to "Säugetiere", "v" to "Vögel", "r" to "Reptilien", "a" to "Amphibien", "m" to "Meerestiere")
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

/** Without spaces and hyphens, so "see igel" finds "Seeigel" and "weissstorch" finds "Weißstorch". */
fun searchText(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC).filterNot { it == ' ' || it == '-' || it == '\u00AD' }
    .lowercase(Locale.GERMAN).replace("ß", "ss")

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

    /** Colour and place mean the same for every group, all other features belong to one; sea animals have none. */
    fun withGroup(group: String?) = copy(
        group = group,
        traits = if (group == "m") emptySet()
        else traits.filterTo(mutableSetOf()) { it[0] == 'c' || it[0] == 'o' && (it != "ol" || group != "r" && group != "a") },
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
fun largePhoto(url: String?) = url?.replace("/medium.", "/large.")

/** One thing to recognise an animal by, and where its photo shows it: middle and width as shares of the photo; width 0 = no close-up. */
data class Mark(val x: Float, val y: Float, val width: Float, val title: String, val text: String)

/** What is known about one of the most common animals, from tools/profiles_de.txt. */
class Profile(
    val marks: List<Mark>,
    /** Id of the species it is mistaken for, and how that one looks. */
    val other: Pair<Int, String>?,
    val facts: List<Pair<String, String>>,
    val extras: List<Pair<String, String>>,
)

fun parseProfile(text: String): Profile {
    val lines = text.lines()
    fun parts(sign: String) = lines.filter { it.startsWith(sign) }.map { it.drop(2).split(" | ") }
    return Profile(
        parts("+ ").map { (place, title, body) ->
            val (x, y, width) = place.split(' ').map { it.toInt() / 100f }
            Mark(x, y, width, title, body)
        },
        parts("! ").firstOrNull()?.let { (id, body) -> id.toInt() to body },
        lines.filter { it.first() !in "+!?" }.map { it.substringBefore(": ") to it.substringAfter(": ") },
        parts("? ").map { (title, body) -> title to body },
    )
}

/** How much a photo is enlarged so that [share] of its width fills the frame, without leaving a gap. */
fun closeUpScale(share: Float, photoWidth: Float, photoHeight: Float, width: Float, height: Float) =
    maxOf(width / (share * photoWidth), width / photoWidth, height / photoHeight)

/** Where a photo of [size] starts in a frame of [space] so that the spot at [share] is as near to the middle as possible. */
fun closeUpStart(share: Float, size: Int, space: Int) = (space / 2f - share * size).roundToInt().coerceIn(minOf(space - size, 0), 0)

private val MONTHS = listOf(
    "Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember",
)

/** "April bis September, am meisten im Mai" from the reports of the twelve months; a month counts from a twentieth of the best one. */
fun monthText(reports: List<Int>): String {
    val best = reports.max()
    val present = reports.map { it * 20 >= best }
    val most = "im ${MONTHS[reports.indexOf(best)]}"
    val starts = present.indices.filter { present[it] && !present[(it + 11) % 12] }
    val start = starts.singleOrNull()
    val end = present.indices.firstOrNull { present[it] && !present[(it + 1) % 12] }
    return when {
        present.all { it } -> "Das ganze Jahr, am meisten $most"
        start != null && end != null && start != end -> "${MONTHS[start]} bis ${MONTHS[end]}, am meisten $most"
        else -> "Am meisten $most"
    }
}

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
    /** ISO code of the position's country, "" = in none (at sea), null = not looked up yet. */
    val country: String? = null,
    /** Entered with a recording; stays true when a restore from the backup lost the file. */
    val heard: Boolean = false,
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
    current?.takeIf { !it.placeEdited }?.copy(lat = lat, lon = lon, place = null, country = null)

/** Result of geocoding [lat]/[lon]; keeps a name that is already there. Null = the sighting moved or was deleted. */
fun withName(current: Sighting?, lat: Double, lon: Double, name: String?, country: String): Sighting? =
    current?.takeIf { it.lat == lat && it.lon == lon }?.copy(place = current.place ?: name, country = country)

/** A user edit; [place] null keeps the stored place (and still lets a pending location arrive). */
fun edited(current: Sighting, time: Long, place: Place?): Sighting =
    if (place == null) current.copy(time = time)
    else current.copy(time = time, lat = place.lat, lon = place.lon, place = place.name, placeEdited = true, country = null)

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

/** A collectable patch with three levels; [times] = when each counted thing was first seen, oldest first. */
class Badge(
    /** Also the name of its pictures, see tools/build_badges.py; for a country its ISO code. */
    val id: String,
    val name: String,
    val rule: String,
    val goals: List<Int>,
    val times: List<Long>,
    private val one: String = "Art",
    private val many: String = "Arten",
) {
    val level = goals.count { times.size >= it }
    /** Null = everything reached. */
    val next = goals.getOrNull(level)

    fun amount(n: Int) = "${count(n)} ${if (n == 1) one else many}"
}

/** The first time of everything [what] names, each thing once; null does not count. */
private fun <T : Any> Collection<Sighting>.firstTimes(what: (Sighting) -> T?): List<Long> =
    mapNotNull { s -> what(s)?.let { it to s.time } }.groupBy({ it.first }, { it.second }).values.map { it.min() }.sorted()

/** [rarity] = country code -> rarities there: a find is rare where it was made, so one without a country never is. */
fun animalBadges(
    sightings: Collection<Sighting>, species: Map<Int, Species>, rarity: Map<String, Map<Int, Rarity>>,
): List<Badge> {
    fun kinds(counts: (Sighting) -> Boolean) = sightings.firstTimes { s -> s.speciesId.takeIf { counts(s) } }
    fun group(grp: String) = kinds { species[it.speciesId]?.grp == grp }
    return listOf(
        Badge("voegel", "Vögel", "Jede Vogelart zählt einmal.", listOf(10, 50, 150), group("v")),
        Badge("saeuger", "Säugetiere", "Jede Säugetierart zählt einmal.", listOf(5, 15, 40), group("s")),
        Badge("reptil", "Reptilien", "Jede Reptilienart zählt einmal.", listOf(2, 5, 12), group("r")),
        Badge("amphib", "Amphibien", "Jede Amphibienart zählt einmal.", listOf(2, 6, 12), group("a")),
        Badge("meer", "Meerestiere", "Zählt Quallen, Krebse, Muscheln und andere Meerestiere.", listOf(3, 15, 40), group("m")),
        Badge(
            "selten", "Seltene Funde", "Zählt Arten, die selten oder sehr selten sind.", listOf(1, 10, 30),
            kinds { rarity[it.country]?.get(it.speciesId)?.isRare == true },
        ),
        Badge(
            "wasser", "Am Wasser", "Zählt Arten, die am Wasser leben.", listOf(5, 25, 60),
            kinds { "ow" in species[it.speciesId]?.traits.orEmpty() },
        ),
        Badge(
            "nacht", "Bei Nacht", "Zählt Arten, die du zwischen 22 und 5 Uhr gesehen hast.", listOf(1, 10, 30),
            kinds { wallTime(it.time).hour.let { h -> h >= 22 || h < 5 } },
        ),
        Badge(
            "ohren", "Gute Ohren", "Zählt Vögel, die du am Gesang erkannt hast.", listOf(5, 25, 75),
            kinds { it.heard }, "Stimme", "Stimmen",
        ),
        Badge(
            "jahr", "Ganzes Jahr", "Zählt Monate, in denen du ein Tier gesehen hast.", listOf(3, 6, 12),
            sightings.firstTimes { wallTime(it.time).month }, "Monat", "Monate",
        ),
    )
}

/** One badge per country with a sighting, most species first. */
fun countryBadges(sightings: Collection<Sighting>): List<Badge> =
    sightings.filter { !it.country.isNullOrEmpty() }.groupBy { it.country!! }.map { (code, there) ->
        Badge(
            code, regionName(code), "Zählt jede Tierart, die du in diesem Land gesehen hast.", listOf(1, 10, 50),
            there.firstTimes { it.speciesId },
        )
    }.sortedWith(compareByDescending<Badge> { it.times.size }.thenBy(Collator.getInstance(Locale.GERMANY)) { it.name })
