package de.faunadex

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

private fun utcDay(millis: Long) = wallTime(millis).toLocalDate()

/** "Ändern": date, time and place of a sighting. [save] gets place = null when it was not touched. */
@Composable
fun EditSheet(sighting: Sighting, close: () -> Unit, save: (time: Long, place: Place?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var time by rememberSaveable { mutableLongStateOf(sighting.time) }
    var lat by rememberSaveable { mutableStateOf<Double?>(null) }
    var lon by rememberSaveable { mutableStateOf<Double?>(null) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var picker by rememberSaveable { mutableIntStateOf(0) }  // 1 = date, 2 = time

    val local = wallTime(time)
    // An untouched time is never "in the future", even after travelling west.
    val future = time != sighting.time && time > wallMillis()
    val place = lat?.let { Place(it, lon!!, name) }
    val shownLat = lat ?: sighting.lat
    val shownLon = lon ?: sighting.lon
    val shownName = if (place != null) name else sighting.place

    fun setTime(value: LocalDateTime) {
        time = wallMillis(value)
    }

    fun choose(p: Place) {
        lat = p.lat
        lon = p.lon
        name = p.name
        results = emptyList()
        message = null
    }

    fun search() {
        if (query.isBlank()) return
        message = "Suche läuft …"
        results = emptyList()
        scope.launch {
            val found = searchPlaces(context, query.trim())
            message = when {
                found == null -> "Ortssuche nicht möglich. Bist du offline?"
                found.isEmpty() -> "Kein Ort gefunden."
                else -> null
            }
            results = found.orEmpty()
        }
    }

    ModalBottomSheet(
        close, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = Background, scrimColor = Scrim, dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        // The sheet is its own window, so its focus manager has to be read in here to close the keyboard.
        val focus = LocalFocusManager.current
        fun submit() {
            focus.clearFocus()
            search()
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Sichtung ändern", style = heading(30, FontWeight.Bold))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(dateFormat.format(local), { picker = 1 }, Modifier.weight(1.4f), color = Color.White)
                BigButton(timeFormat.format(local), { picker = 2 }, Modifier.weight(1f), color = Color.White)
            }
            if (future) Text("Der Zeitpunkt liegt in der Zukunft.", color = Danger, fontSize = 15.sp)

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    query, { query = it }, Modifier.weight(1f), singleLine = true,
                    label = { Text("Ort suchen") }, shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                )
                BigButton("Suchen", ::submit)
            }
            message?.let { Text(it, color = MutedDark, fontSize = 15.sp) }
            results.forEach { found ->
                BigButton(found.name!!, { choose(found) }, Modifier.fillMaxWidth(), color = null)
            }
            Text(
                "Ort: " + (shownName ?: shownLat?.let { coordinates(it, shownLon!!) } ?: "unbekannt"),
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            )
            Column(Modifier.background(Color.White, RoundedCornerShape(14.dp)).padding(12.dp)) {
                WorldMap(
                    "Weltkarte, tippen um den Ort zu setzen", pin = shownLat?.let { it to shownLon!! },
                    onTap = { tapLat, tapLon ->
                        focus.clearFocus()
                        choose(Place(tapLat, tapLon, null))
                    },
                )
            }
            Text("Oder tippe auf die Karte.", color = Muted, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("Abbrechen", close, Modifier.weight(1f), color = null)
                BigButton("Speichern", { save(time, place) }, Modifier.weight(1f), enabled = !future)
            }
        }
    }

    if (picker == 1) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = wallMillis(local.toLocalDate().atStartOfDay()),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = !utcDay(utcTimeMillis).isAfter(LocalDate.now())
                override fun isSelectableYear(year: Int) = year <= LocalDate.now().year
            },
        )
        DatePickerDialog(
            { picker = 0 },
            confirmButton = {
                TextButton({
                    state.selectedDateMillis?.let { setTime(LocalDateTime.of(utcDay(it), local.toLocalTime())) }
                    picker = 0
                }) { Text("OK") }
            },
            dismissButton = { TextButton({ picker = 0 }) { Text("Abbrechen") } },
        ) {
            // the picker is taller than a landscape screen
            DatePicker(state, Modifier.verticalScroll(rememberScrollState()))
        }
    }
    if (picker == 2) {
        val state = rememberTimePickerState(local.hour, local.minute, is24Hour = true)
        Dialog({ picker = 0 }) {
            Surface(shape = RoundedCornerShape(24.dp), color = Background) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    TimePicker(state)
                    Row(Modifier.align(Alignment.End)) {
                        TextButton({ picker = 0 }) { Text("Abbrechen") }
                        TextButton({
                            setTime(LocalDateTime.of(local.toLocalDate(), LocalTime.of(state.hour, state.minute)))
                            picker = 0
                        }) { Text("OK") }
                    }
                }
            }
        }
    }
}
