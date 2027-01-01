package de.faunadex

import androidx.compose.foundation.background
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import coil3.compose.AsyncImage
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

/** One sighting: its photos, recording, date, time and place. Every change is saved at once. */
@Composable
fun SightingSheet(model: Model, species: Species, sighting: Sighting, actions: Actions) {
    val context = LocalContext.current
    var picker by rememberSaveable { mutableIntStateOf(0) }  // 1 = date, 2 = time, 3 = place
    var confirm by rememberSaveable { mutableStateOf(false) }
    var shown by rememberSaveable { mutableStateOf<String?>(null) }  // the photo shown large
    var menu by remember { mutableStateOf(false) }
    var future by remember { mutableStateOf(false) }
    val local = wallTime(sighting.time)

    fun setTime(value: LocalDateTime) {
        val time = pickedTime(sighting.time, value)
        future = time == null
        if (time != null) model.change(sighting.id, time = time)
    }

    ModalBottomSheet(
        { model.edit(null) }, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = Background, scrimColor = Scrim, dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        val scroll = rememberScrollState()
        // the question is taller than the button it replaces
        LaunchedEffect(confirm) { if (confirm) scroll.animateScrollTo(scroll.maxValue) }
        Column(
            Modifier.verticalScroll(scroll).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column {
                Text("Sichtung", style = heading(30, FontWeight.Bold))
                Text(species.name, color = Muted, fontSize = 16.sp)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box {
                    Column(
                        Modifier.heightIn(min = 96.dp).widthIn(min = 96.dp).clip(RoundedCornerShape(12.dp)).dashedBorder()
                            .clickable(role = Role.Button) { menu = true }.padding(8.dp),
                        Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                    ) {
                        Glyph(R.drawable.ic_camera, 28)
                        Text("Foto dazu", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem({ Text("Kamera", fontSize = 17.sp) }, { menu = false; actions.camera(sighting.id) })
                        DropdownMenuItem({ Text("Galerie", fontSize = 17.sp) }, { menu = false; actions.pick() })
                    }
                }
                sighting.photos.forEach { photo ->
                    AsyncImage(
                        mediaFile(context, photo), "Foto groß ansehen",
                        Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { shown = photo },
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            sighting.sounds.forEach { Player(mediaFile(context, it)) }
            Column(Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White)) {
                Fact(R.drawable.ic_calendar, "Datum", dateFormat.format(local)) { picker = 1 }
                HorizontalDivider(color = RowLine)
                Fact(R.drawable.ic_clock, "Uhrzeit", timeFormat.format(local)) { picker = 2 }
                HorizontalDivider(color = RowLine)
                Fact(R.drawable.ic_pin, "Ort", placeText(sighting, sighting.id in model.locating)) { picker = 3 }
            }
            if (future) Text("Der Zeitpunkt liegt in der Zukunft.", color = Danger, fontSize = 15.sp)
            BigButton("Fertig", { model.edit(null) }, Modifier.fillMaxWidth(), height = 54)
            if (!confirm) {
                TextButton({ confirm = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Sichtung löschen", color = Danger, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        if (sighting.sounds.isEmpty()) "Datum, Ort und Fotos dieser Sichtung werden aus der App gelöscht."
                        else "Datum, Ort, Fotos und Aufnahme dieser Sichtung werden aus der App gelöscht. Die Aufnahme gibt es nur hier.",
                        fontSize = 16.sp,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigButton("Behalten", { confirm = false }, Modifier.weight(1f), color = null, height = 52)
                        BigButton(
                            "Löschen", { model.edit(null); model.delete(sighting.id) },
                            Modifier.weight(1f), color = Danger, height = 52,
                        )
                    }
                }
            }
        }
    }

    shown?.takeIf { it in sighting.photos }?.let { photo ->
        LargePhoto(photo, { shown = null }) {
            model.removePhoto(sighting.id, photo)
            shown = null
        }
    }
    if (picker == 3) PlaceSheet(sighting, { picker = 0 }) { model.change(sighting.id, place = it); picker = 0 }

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

@Composable
private fun Fact(icon: Int, label: String, value: String, change: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(onClickLabel = "$label ändern", role = Role.Button, onClick = change)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Glyph(icon, 24, Blue, label)
        Text(value, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Text("Ändern", color = Muted, fontSize = 15.sp)
    }
}

private fun Modifier.dashedBorder() = drawBehind {
    val stroke = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
    drawRoundRect(Dashed, style = stroke, cornerRadius = CornerRadius(12.dp.toPx()))
}

@Composable
private fun LargePhoto(photo: String, close: () -> Unit, remove: () -> Unit) {
    val context = LocalContext.current
    var ask by rememberSaveable { mutableStateOf(false) }
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                BackButton(close)
                AsyncImage(mediaFile(context, photo), "Dein Foto", Modifier.weight(1f).fillMaxWidth(), contentScale = ContentScale.Fit)
                BigButton("Foto entfernen", { ask = true }, Modifier.fillMaxWidth(), color = Color.White, textColor = Danger)
            }
        }
    }
    if (ask) {
        AlertDialog(
            { ask = false },
            confirmButton = { TextButton({ ask = false; remove() }) { Text("Entfernen", color = Danger) } },
            dismissButton = { TextButton({ ask = false }) { Text("Behalten") } },
            title = { Text("Foto entfernen?") },
            text = { Text("Es wird nur aus der App gelöscht, nicht aus deiner Galerie.") },
        )
    }
}

/** Place search and map; nothing changes before "Speichern". */
@Composable
private fun PlaceSheet(sighting: Sighting, close: () -> Unit, save: (Place) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var lat by rememberSaveable { mutableStateOf<Double?>(null) }
    var lon by rememberSaveable { mutableStateOf<Double?>(null) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }

    val place = lat?.let { Place(it, lon!!, name) }
    val shownLat = lat ?: sighting.lat
    val shownLon = lon ?: sighting.lon
    val shownName = if (place != null) name else sighting.place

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
            Text("Ort ändern", style = heading(30, FontWeight.Bold))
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
                    "Weltkarte, tippen um den Ort zu setzen", pins = listOfNotNull(shownLat?.let { it to shownLon!! }),
                    onTap = { tapLat, tapLon ->
                        focus.clearFocus()
                        choose(Place(tapLat, tapLon, null))
                    },
                )
            }
            Text("Oder tippe auf die Karte.", color = Muted, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton("Abbrechen", close, Modifier.weight(1f), color = null)
                BigButton("Speichern", { save(place!!) }, Modifier.weight(1f), enabled = place != null)
            }
        }
    }
}
