package de.faunadex

import android.app.Application
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Cell {
    data class Header(val grp: String, val total: Int) : Cell
    data class Animal(val species: Species) : Cell
}

class Model(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val db = SightingDb(app)

    var species by mutableStateOf<Map<Int, Species>?>(null)
        private set
    var cells by mutableStateOf<List<Cell>?>(null)
        private set
    var hits by mutableIntStateOf(0)
        private set
    var sightings by mutableStateOf(db.all())
        private set

    /** Sightings (by [Sighting.created]) still waiting for a position. */
    var locating by mutableStateOf(emptySet<Long>())
        private set

    var filter by mutableStateOf(
        Filter(
            saved["q"] ?: "",
            Status.entries[saved["status"] ?: 0],
            saved.get<Array<String>>("groups")?.toSet() ?: emptySet(),
            saved.get<Array<String>>("continents")?.toSet() ?: emptySet(),
        ),
    )
        private set
    var selected by mutableStateOf<Int?>(saved["selected"])
        private set

    val grid = LazyGridState()

    init {
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) { loadSpecies(app) }
            species = all.associateBy { it.id }
            val totals = all.groupingBy { it.grp }.eachCount()
            var shown: Filter? = null
            snapshotFlow { filter to sightings.keys.toSet() }.collectLatest { (f, seen) ->
                val (list, count) = withContext(Dispatchers.Default) {
                    val matches = filterSpecies(all, f, seen)
                    val grouped = matches.groupBy { it.grp }
                    GROUPS.keys.flatMap { g ->
                        grouped[g]?.let { listOf(Cell.Header(g, totals.getValue(g))) + it.map(Cell::Animal) }.orEmpty()
                    } to matches.size
                }
                // Only a changed filter jumps to the top; marking and returning keep the position.
                if (shown != null && shown != f) grid.requestScrollToItem(0)
                shown = f
                cells = list
                hits = count
            }
        }
    }

    fun update(f: Filter) {
        filter = f
        saved["q"] = f.query
        saved["status"] = f.status.ordinal
        saved["groups"] = f.groups.toTypedArray()
        saved["continents"] = f.continents.toTypedArray()
    }

    fun select(id: Int?) {
        selected = id
        saved["selected"] = id
    }

    // All sighting writes happen on the main thread, so read-then-write cannot interleave.
    private fun store(s: Sighting) {
        db.put(s)
        sightings = sightings + (s.speciesId to s)
    }

    /** Saves the sighting at once; the position follows through [locate]. */
    fun mark(speciesId: Int): Sighting {
        return Sighting(speciesId, System.currentTimeMillis(), wallMillis()).also(::store)
    }

    fun locate(speciesId: Int, created: Long) {
        locating = locating + created
        viewModelScope.launch {
            try {
                val fix = currentLocation(getApplication()) ?: return@launch
                val s = withLocation(sightings[speciesId], created, fix.latitude, fix.longitude) ?: return@launch
                store(s)
            } finally {
                locating = locating - created
            }
        }
    }

    /** Called by the detail page whenever it shows a position; the only geocoder path. */
    fun resolveName(speciesId: Int) {
        val s = sightings[speciesId] ?: return
        val lat = s.lat ?: return
        val lon = s.lon ?: return
        if (s.place != null) return
        viewModelScope.launch {
            val name = placeName(getApplication(), lat, lon) ?: return@launch
            withName(sightings[speciesId], lat, lon, name)?.let(::store)
        }
    }

    fun edit(speciesId: Int, time: Long, place: Place?) {
        store(edited(sightings[speciesId] ?: return, time, place))
    }

    fun delete(speciesId: Int) {
        db.delete(speciesId)
        sightings = sightings - speciesId
    }
}
