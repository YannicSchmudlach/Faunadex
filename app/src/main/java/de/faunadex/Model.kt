package de.faunadex

import android.app.Application
import android.database.sqlite.SQLiteException
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import coil3.SingletonImageLoader
import coil3.decode.BlackholeDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.Serializable
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executors

sealed interface Cell {
    data class Header(val grp: String, val total: Int, val seen: Int) : Cell
    data class Animal(val species: Species) : Cell
}

/** A photo or recording just taken, not yet (or just) entered. [matches] null = recognition still running. */
data class Shot(
    val file: String,
    val time: Long,
    val lat: Double? = null,
    val lon: Double? = null,
    val matches: List<Pair<Int, Float>>? = null,
    /** The app's copy is written and can be shown. */
    val ready: Boolean = false,
) : Serializable

/** Preloaded list pictures of the chosen region. */
data class Preload(val done: Int, val total: Int)

const val PRELOAD_LIMIT = 3000
private const val SURE = 0.8f

// One thread for everything that touches sightings.db: writes keep their order and outlive the screen.
private val diskExecutor = Executors.newSingleThreadExecutor()
private val disk = diskExecutor.asCoroutineDispatcher()
private val recognition = Dispatchers.Default.limitedParallelism(1)

class Model(private val app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val db = SightingDb(app)
    private val prefs = app.prefs()
    private var nextId = 0L
    private val recognizer by lazy { Recognizer(app) }

    var species by mutableStateOf<Map<Int, Species>?>(null)
        private set
    var regions by mutableStateOf(emptyList<String>())
        private set
    var region by mutableStateOf(prefs.getString("region", "DE")!!)
        private set
    var counts by mutableStateOf<Map<Int, Int>>(emptyMap())
        private set
    /** Rarity in the chosen region; empty for the whole world, where "häufig" would say nothing. */
    var rarity by mutableStateOf<Map<Int, Rarity>>(emptyMap())
        private set
    var cells by mutableStateOf<List<Cell>?>(null)
        private set
    var hits by mutableStateOf(0)
        private set
    var sightings by mutableStateOf<Map<Long, Sighting>>(emptyMap())
        private set
    var preload by mutableStateOf<Preload?>(null)
        private set

    /** The app's data cannot be read or unpacked, usually for lack of space; tried again until it works. */
    var loadFailed by mutableStateOf(false)
        private set

    /** Sightings still waiting for a position. */
    var locating by mutableStateOf(emptySet<Long>())
        private set

    var filter by mutableStateOf(
        Filter(
            saved["q"] ?: "",
            Status.entries[saved["status"] ?: 0],
            saved.get<Array<String>>("groups")?.toSet() ?: emptySet(),
            saved.get<Array<String>>("rarities")?.map(Rarity::valueOf)?.toSet() ?: emptySet(),
        ),
    )
        private set

    /** Screens on top of the list; back removes the last one. A recording does not survive the process. */
    var stack by mutableStateOf(saved.get<Array<String>>("stack")?.filter { it != "record" } ?: emptyList())
        private set

    /** The sighting whose sheet is open. */
    var editing by mutableStateOf<Long?>(saved["editing"])
        private set

    /** The automatically entered sighting, while "Rückgängig" is offered. */
    var banner by mutableStateOf<Long?>(saved["banner"])
        private set
    var shot by mutableStateOf<Shot?>(saved["shot"])
        private set

    var recording by mutableStateOf<Recording?>(null)
        private set

    /** What to do once the permission dialog is answered; survives process death. */
    var asked: String?
        get() = saved["asked"]
        set(value) {
            saved["asked"] = value
        }

    val grid = LazyGridState()

    /** "Am Bild suchen" keeps its place while a picture is looked at. */
    val findGrid = LazyGridState()
    var look by mutableStateOf(
        Look(saved["findQuery"] ?: "", saved["findGroup"], saved.get<Array<String>>("findTraits")?.toSet() ?: emptySet()),
    )
        private set
    private val ready: Job
    private var recognizing: Job? = null

    /** When the screen last changed or something was marked or deleted; see [isDoubleTap]. */
    private var changed = 0L

    init {
        ready = viewModelScope.launch {
            // Nothing that waits for [ready] may run without the data, so it completes only with it.
            while (true) {
                try {
                    load()
                    break
                } catch (e: IOException) {
                    Log.w("Faunadex", "loading failed", e)
                } catch (e: SQLiteException) {
                    Log.w("Faunadex", "loading failed", e)
                }
                loadFailed = true
                delay(3000)
            }
        }
        viewModelScope.launch {
            ready.join()
            val all = species!!.values.toList()
            var shown: Pair<Filter, String>? = null
            snapshotFlow { Triple(filter, seen(), Triple(counts, rarity, region)) }.collectLatest { (f, seen, inRegion) ->
                val (ids, rarity, name) = inRegion
                val (list, count) = withContext(Dispatchers.Default) {
                    val totals = HashMap<String, Int>()
                    val known = HashMap<String, Int>()
                    all.forEach {
                        if (it.id in ids) {
                            totals.merge(it.grp, 1, Int::plus)
                            if (it.id in seen) known.merge(it.grp, 1, Int::plus)
                        }
                    }
                    val matches = filterSpecies(all, f, seen, ids.keys, rarity)
                    val grouped = matches.groupBy { it.grp }
                    GROUPS.keys.flatMap { g ->
                        grouped[g]?.let { listOf(Cell.Header(g, totals[g] ?: 0, known[g] ?: 0)) + it.map(Cell::Animal) }.orEmpty()
                    } to matches.size
                }
                // Only a changed filter or region jumps to the top; marking and returning keep the position.
                if (shown != null && shown != f to name) grid.requestScrollToItem(0)
                shown = f to name
                cells = list
                hits = count
            }
        }
    }

    private suspend fun load() {
        val all = withContext(Dispatchers.IO) { loadSpecies(app) }
        regions = withContext(Dispatchers.IO) { loadRegions(app) }
        useRegion(if (region in regions) region else if ("DE" in regions) "DE" else "world")
        nextId = withContext(disk) { db.nextId() }
        sightings = storedSightings()
        species = all.associateBy { it.id }
    }

    private suspend fun useRegion(code: String) {
        val (loaded, rated) = withContext(Dispatchers.IO) {
            val loaded = loadCounts(app, code)
            loaded to if (code == "world") emptyMap() else loadRarities(app, code)
        }
        region = code
        counts = loaded
        rarity = rated
    }

    private suspend fun storedSightings(): Map<Long, Sighting> {
        val stored = withContext(disk) { db.all() }
        // after a restore from backup the photos and recordings are missing
        return withContext(Dispatchers.IO) {
            stored.mapValues { (_, s) -> s.copy(files = s.files.filter { mediaFile(app, it).exists() }) }
        }
    }

    fun seen(): Set<Int> = sightings.values.mapTo(HashSet()) { it.speciesId }

    fun update(f: Filter) {
        filter = f
        saved["q"] = f.query
        saved["status"] = f.status.ordinal
        saved["groups"] = f.groups.toTypedArray()
        saved["rarities"] = f.rarities.map { it.name }.toTypedArray()
    }

    fun chooseRegion(code: String) {
        prefs.edit().putString("region", code).apply()
        show(emptyList())
        find(Look()) // the traits only fit Germany
        viewModelScope.launch { useRegion(code) }
    }

    fun setWifiOnlySwitch(on: Boolean) {
        wifiOnly = on
        prefs.edit().putBoolean("wifiOnly", on).apply()
    }

    // Navigation

    private fun show(screens: List<String>) {
        changed = SystemClock.elapsedRealtime()
        stack = screens
        saved["stack"] = screens.toTypedArray()
    }

    fun open(screen: String) = show(stack + screen)

    fun openFind() {
        find(Look())
        findGrid.requestScrollToItem(0)
        open("find")
    }

    fun find(l: Look) {
        if (l == look) return // the search field reports its text on every return
        look = l
        saved["findQuery"] = l.query
        saved["findGroup"] = l.group
        saved["findTraits"] = l.traits.toTypedArray()
        findGrid.requestScrollToItem(0)
    }

    fun openSpecies(id: Int) = open("detail:$id")

    private fun doubleTap() = isDoubleTap(changed, SystemClock.elapsedRealtime())

    fun edit(sighting: Long?) {
        if (sighting == null && editing != null) changed = SystemClock.elapsedRealtime()
        editing = sighting
        saved["editing"] = sighting
        if (sighting != null) keepEntry()
    }

    fun back() {
        val top = stack.lastOrNull() ?: return
        if (top == "shot") {
            if (doubleTap()) return // the second tap on "back" from the choice must not discard the photo
            dropShot()
        }
        if (top == "record") {
            recording?.stop()
            recording = null // tells [record] to throw it away
        }
        if (top.startsWith("detail:")) {
            keepEntry()
            edit(null)
        }
        show(stack.dropLast(1))
    }

    // Sightings. All changes happen on the main thread, so read-then-write cannot interleave.

    /** Every write to the sightings; a failed one (full disk) is reported and the screen shows what is stored. */
    private fun write(work: () -> Unit) = diskExecutor.execute {
        try {
            work()
        } catch (e: SQLiteException) {
            Log.w("Faunadex", "saving failed", e)
            viewModelScope.launch { reload() }
        }
    }

    private suspend fun reload() {
        toast("Speichern nicht möglich. Ist der Speicher voll?")
        sightings = try {
            storedSightings()
        } catch (e: SQLiteException) {
            return
        }
        // the automatic entry did not make it: offer the choice again
        if (banner != null && banner !in sightings) undo()
    }

    private fun store(s: Sighting) {
        sightings = sightings + (s.id to s)
        write { db.put(s) }
    }

    private fun sighting(speciesId: Int, time: Long, lat: Double? = null, lon: Double? = null) =
        Sighting(nextId++, speciesId, System.currentTimeMillis(), time, lat, lon)

    /** Saves the sighting at once; the position follows through [locate]. Null = ignored double tap. */
    fun mark(speciesId: Int): Long? {
        if (doubleTap()) return null
        changed = SystemClock.elapsedRealtime()
        val id = sighting(speciesId, wallMillis()).also(::store).id
        // found by its picture: on to the animal's page, from where back leads to the list
        if (stack.lastOrNull() == "look:$speciesId") show(listOf("detail:$speciesId"))
        return id
    }

    fun locate(id: Long) {
        locating = locating + id
        viewModelScope.launch {
            try {
                val fix = currentLocation(app) ?: return@launch
                ready.join()
                withLocation(sightings[id], fix.latitude, fix.longitude)?.let(::store)
            } finally {
                locating = locating - id
            }
        }
    }

    /** Called by the detail page whenever it shows a position. */
    fun resolveName(s: Sighting) {
        if (s.place == null || s.country == null) viewModelScope.launch { resolve(s) }
    }

    /** Name and country of the sighting's position, the only geocoder path. False = not possible now, e.g. offline. */
    private suspend fun resolve(s: Sighting): Boolean {
        val lat = s.lat ?: return true
        val lon = s.lon ?: return true
        val (name, country) = lookUp(app, lat, lon) ?: return false
        withName(sightings[s.id], lat, lon, name, country)?.let(::store)
        return true
    }

    /** One after the other, to go easy on the geocoder; the rest follows the next time the badges are opened. */
    suspend fun findCountries() {
        sightings.values.filter { it.country == null }.forEach { if (!resolve(it)) return }
    }

    /** Rarity in each of [countries]: a find is rare where it was made, whatever region is chosen. */
    suspend fun raritiesIn(countries: Set<String>): Map<String, Map<Int, Rarity>> =
        withContext(Dispatchers.IO) { countries.associateWith { loadRarities(app, it) } }

    fun change(id: Long, time: Long? = null, place: Place? = null) {
        val s = sightings[id] ?: return
        store(edited(s, time ?: s.time, place))
    }

    private fun attach(id: Long, photo: String) {
        val s = sightings[id] ?: return
        sightings = sightings + (id to s.copy(files = s.files + photo))
        write { db.addFile(id, photo) }
    }

    fun removePhoto(id: Long, photo: String) {
        val s = sightings[id] ?: return
        val files = s.files - photo
        sightings = sightings + (id to s.copy(files = files, heard = if (isSound(photo)) files.any(::isSound) else s.heard))
        write {
            db.removeFile(id, photo)
            mediaFile(app, photo).delete()
        }
    }

    /** Removes the sighting and its files in the app; the gallery stays untouched. */
    fun delete(id: Long, keepFiles: Boolean = false) {
        val s = sightings[id] ?: return
        sightings = sightings - id
        changed = SystemClock.elapsedRealtime()
        write {
            db.delete(id)
            if (!keepFiles) s.files.forEach { mediaFile(app, it).delete() }
        }
    }

    // Camera and gallery

    /** The file the camera app writes to. Remembered on disk: the process may die while the camera is open. */
    fun newCapture(addTo: Long?): File {
        val name = newFileName(".jpg")
        prefs.edit().putString("capture", name).putLong("captureFor", addTo ?: 0).putBoolean("captured", false).apply()
        return File(captureDir(app), name)
    }

    fun captured(ok: Boolean) {
        val name = prefs.getString("capture", null) ?: return
        if (ok) {
            prefs.edit().putBoolean("captured", true).apply()
            take(name)
        } else {
            prefs.edit().remove("capture").apply()
            File(captureDir(app), name).delete()
        }
    }

    private var resumed = false

    /**
     * Picks up a photo whose handling was cut off. [fresh] = no result can arrive anymore; otherwise the
     * camera's answer is still on its way.
     */
    fun resume(fresh: Boolean) {
        if (resumed) return
        resumed = true
        val pending = prefs.getString("capture", null)
        if (pending != null && (fresh || prefs.getBoolean("captured", false))) take(pending)
        else if (shot != null) viewModelScope.launch {
            ready.join()
            if (!showEntry() && shot?.matches == null) recognize()
        }
        // originals the gallery did not get yet, e.g. for lack of the storage permission
        viewModelScope.launch(Dispatchers.IO) {
            captureDir(app).listFiles()?.forEach {
                if (it.name != prefs.getString("capture", null) && saveToGallery(app, it)) it.delete()
            }
        }
    }

    /** The pending photo or recording already is a sighting: show that animal instead of entering it again. */
    private fun showEntry(): Boolean {
        val file = shot?.file ?: return false
        val entry = enteredUnnoticed(sightings.values, file, banner) ?: return false
        banner = null
        saved["banner"] = null
        keep(null)
        show(listOf("detail:${entry.speciesId}"))
        return true
    }

    private var taking: String? = null

    private fun take(name: String) {
        if (taking == name) return
        taking = name
        val addTo = prefs.getLong("captureFor", 0).takeIf { it != 0L }
        val file = File(captureDir(app), name)
        viewModelScope.launch {
            ready.join()
            if (file.length() == 0L && !mediaFile(app, name).exists()) {
                file.delete()
                prefs.edit().remove("capture").apply()
                return@launch
            }
            val taken = file.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()
            if (addTo == null) {
                if (shot?.file != name) dropShot()
                keep(Shot(name, wallMillis(LocalDateTime.ofInstant(Instant.ofEpochMilli(taken), ZoneId.systemDefault()))))
                banner = null
                saved["banner"] = null
                edit(null)
                show(listOf("shot"))
            }
            val (copied, error) = withContext(Dispatchers.IO) {
                val inGallery = !file.exists() || saveToGallery(app, file)
                val copied = mediaFile(app, name).exists() || saveCopy(app, name) { file.inputStream() }
                val error = when {
                    !copied -> copyError { file.inputStream() }
                    !inGallery -> "Das Foto konnte nicht ins Album gespeichert werden. Es bleibt in der App."
                    else -> null
                }
                if (inGallery) file.delete()
                copied to error
            }
            prefs.edit().remove("capture").apply()
            error?.let(::toast)
            if (addTo != null) {
                if (copied && addTo in sightings) attach(addTo, name)
                return@launch
            }
            if (!copied) {
                if (shot?.file == name) {
                    keep(null)
                    show(stack - "shot")
                }
                return@launch
            }
            shot?.takeIf { it.file == name }?.let { keep(it.copy(ready = true)) }
            // a position fetched much later would not be where the photo was taken
            if (System.currentTimeMillis() - taken < 120_000) locateShot(name)
            recognize()
        }
    }

    /** The photo or recording whose position is still being looked up. */
    private var fixing: String? = null

    private fun locateShot(file: String) {
        fixing = file
        viewModelScope.launch {
            try {
                val fix = currentLocation(app) ?: return@launch
                shot?.takeIf { it.file == file }?.let { keep(it.copy(lat = fix.latitude, lon = fix.longitude)) }
                // already entered while the position was still on its way
                sightings.values.filter { file in it.files && it.lat == null }
                    .forEach { s -> withLocation(s, fix.latitude, fix.longitude)?.let(::store) }
            } finally {
                fixing = null
                locating = locating - sightings.values.filter { file in it.files }.map { it.id }.toSet()
            }
        }
    }

    fun pickedPhoto(uri: Uri?) {
        val id = editing ?: return
        if (uri == null) return
        viewModelScope.launch {
            ready.join()
            val name = newFileName(".jpg")
            val open = { app.contentResolver.openInputStream(uri) }
            val error = withContext(Dispatchers.IO) { if (saveCopy(app, name, open)) null else copyError(open) }
            if (error != null) toast(error)
            else if (id in sightings) attach(id, name)
        }
    }

    // Sound

    /** Records until [finishRecording], back or the time limit; then the bird is looked for. */
    fun record() {
        if (recording != null) return
        val r = Recording()
        recording = r
        dropShot()
        show(listOf("record"))
        val time = wallMillis()
        viewModelScope.launch {
            val samples = withContext(Dispatchers.IO) { r.run() }
            if (recording !== r) return@launch
            val file = newFileName(".wav")
            val stored = samples != null && withContext(Dispatchers.IO) { writeWav(mediaFile(app, file), samples) }
            if (recording !== r) {
                mediaFile(app, file).delete()
                return@launch
            }
            recording = null
            if (!stored) {
                toast(
                    if (samples == null) "Das Mikrofon ist gerade nicht verfügbar."
                    else "Die Aufnahme konnte nicht gespeichert werden. Ist der Speicher voll?",
                )
                show(emptyList())
                return@launch
            }
            keep(Shot(file, time, ready = true))
            show(listOf("shot"))
            locateShot(file)
            recognize()
        }
    }

    fun finishRecording() {
        if (!doubleTap()) recording?.stop()
    }

    override fun onCleared() {
        recording?.stop()
    }

    // Recognition

    private fun keep(s: Shot?) {
        shot = s
        saved["shot"] = s
    }

    private fun recognize() {
        val file = shot?.file ?: return
        recognizing?.cancel()
        recognizing = viewModelScope.launch {
            ready.join()
            val region = counts
            val matches = withContext(recognition) {
                try {
                    val path = mediaFile(app, file)
                    val found = if (isSound(file)) recognizeBird(app, readWav(path), region)
                    else recognizer.recognize(BitmapFactory.decodeFile(path.path)!!, region)
                    found.map { it.speciesId to it.confidence }
                } catch (e: Exception) {
                    Log.w("Faunadex", "recognition failed", e)
                    emptyList()
                } catch (e: OutOfMemoryError) {
                    emptyList()
                }
            }.filter { it.first in species!! }
            val current = shot?.takeIf { it.file == file } ?: return@launch
            keep(current.copy(matches = matches))
            // two birds can be sure at once: then both are offered
            matches.singleOrNull { it.second >= SURE }
                ?.takeIf { species!!.getValue(it.first).grp != "m" } // of these only 60 % would be right
                ?.let { enter(it.first, automatic = true) }
        }
    }

    /** Creates the sighting for the photo or recording just taken and shows the animal. */
    fun enter(speciesId: Int, automatic: Boolean = false) {
        val s = shot ?: return
        if (!automatic && doubleTap()) return
        val entry = sighting(speciesId, s.time, s.lat, s.lon).copy(files = listOf(s.file), heard = isSound(s.file))
        val id = entry.id
        sightings = sightings + (id to entry)
        write { db.put(entry, s.file) }
        if (fixing == s.file) locating = locating + id
        if (automatic) {
            banner = id
            saved["banner"] = id
        } else {
            keep(null)
        }
        show(listOf("detail:$speciesId"))
    }

    /** "Rückgängig": removes exactly that sighting and offers the choice for the same photo or recording. */
    fun undo() {
        val id = banner ?: return
        banner = null
        saved["banner"] = null
        delete(id, keepFiles = true)
        show(listOf("shot"))
    }

    /** The automatic entry stays; the file belongs to it now. */
    private fun keepEntry() {
        if (banner == null) return
        banner = null
        saved["banner"] = null
        keep(null)
    }

    /** Leaving the result without entering it: the app's file goes, the gallery keeps the original photo. */
    private fun dropShot() {
        val s = shot ?: return
        recognizing?.cancel()
        keep(null)
        if (sightings.values.none { s.file in it.files }) write { mediaFile(app, s.file).delete() }
    }

    fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_LONG).show()

    // Pictures

    /** Loads the region's list pictures while on Wi-Fi; cancelled when the app leaves the screen. */
    @OptIn(coil3.annotation.ExperimentalCoilApi::class) // BlackholeDecoder: fill the cache without decoding
    suspend fun preloadPictures() {
        ready.join()
        val loader = SingletonImageLoader.get(app)
        snapshotFlow { counts to onWifi }.collectLatest { (ids, wifi) ->
            preload = null
            val urls = ids.keys.mapNotNull { smallPhoto(species!![it]?.photoUrl) }
            if (ids.size > PRELOAD_LIMIT) return@collectLatest
            val missing = withContext(Dispatchers.IO) {
                urls.filter { url -> loader.diskCache?.openSnapshot(url)?.use { false } ?: true }
            }
            var done = urls.size - missing.size
            preload = Preload(done, urls.size)
            if (!wifi) return@collectLatest
            val gate = Semaphore(4)
            coroutineScope {
                missing.forEach { url ->
                    gate.acquire()
                    launch {
                        try {
                            val request = ImageRequest.Builder(app).data(url)
                                .memoryCachePolicy(CachePolicy.DISABLED).decoderFactory(BlackholeDecoder.Factory()).build()
                            if (loader.execute(request) is SuccessResult) preload = Preload(++done, urls.size)
                        } finally {
                            gate.release()
                        }
                    }
                }
            }
        }
    }
}
