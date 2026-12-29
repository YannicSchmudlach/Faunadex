package de.faunadex

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.format.DateTimeFormatter
import java.util.Locale

val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMANY)
val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm 'Uhr'", Locale.GERMANY)

@Composable
fun DetailScreen(model: Model, species: Species) {
    val context = LocalContext.current
    val sighting = model.sightings[species.id]
    val seen = sighting != null
    var confirm by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val scroll = rememberScrollState()

    // The launcher result can arrive after a rotation, so the pending marking is saveable.
    var pending by rememberSaveable { mutableLongStateOf(0L) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasLocationPermission(context)) model.locate(species.id, pending)
    }
    fun mark() {
        confirm = false
        val created = model.mark(species.id).created
        if (hasLocationPermission(context)) model.locate(species.id, created)
        else {
            pending = created
            ask.launch(LOCATION_PERMISSIONS)
        }
    }

    // Names every new position; also retries when a sighting from an offline moment is opened again.
    LaunchedEffect(species.id, sighting?.lat, sighting?.lon, retry) { model.resolveName(species.id) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().background(if (seen) HeroSeen else HeroUnseen).statusBarsPadding()) {
                Column(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    key(retry) {
                        Photo(species.photoUrl, seen, Modifier.size(216.dp).clip(RoundedCornerShape(24.dp)), "Foto: ${species.name}")
                    }
                    Text(
                        species.photoCredit?.let { "Foto: $it" } ?: "Kein freies Foto vorhanden",
                        Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), color = MutedDark, fontSize = 12.sp,
                        lineHeight = 15.sp, textAlign = TextAlign.Center,
                    )
                }
                FilledIconButton(
                    { model.select(null) }, Modifier.padding(start = 16.dp, top = 8.dp).size(48.dp), shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Ink),
                ) { Icon(painterResource(R.drawable.ic_back), "Zurück zur Liste") }
            }
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 30.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column {
                    Text("${number(species.nr)} · ${GROUPS[species.grp]}", color = Muted, style = heading(18))
                    Text(species.name, style = heading(36, FontWeight.Bold))
                    Text(species.sci, color = Muted, fontSize = 16.sp, fontStyle = FontStyle.Italic)
                }
                if (sighting == null) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton("Als gesehen markieren", ::mark, Modifier.fillMaxWidth(), color = Yellow, height = 58)
                        Text(
                            "Speichert Datum, Uhrzeit und deinen Standort.", Modifier.fillMaxWidth(),
                            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center,
                        )
                    }
                    Row(
                        Modifier.background(Locked, RoundedCornerShape(14.dp)).padding(horizontal = 20.dp, vertical = 22.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_lock), null, tint = Muted)
                        Text("Farbbild, Weltkarte und Fakten werden frei, sobald du dieses Tier gesehen hast.", color = MutedDark, fontSize = 16.sp)
                    }
                } else {
                    SightingCard(sighting, sighting.created in model.locating) { editing = true }
                    RangeSection(species, sighting, retry) { retry++ }
                    Facts(species, retry) { retry++ }
                    if (!confirm) {
                        BigButton("Doch nicht gesehen", { confirm = true }, Modifier.fillMaxWidth(), color = null)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Datum, Uhrzeit und Ort dieser Sichtung werden gelöscht.", fontSize = 16.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                BigButton("Abbrechen", { confirm = false }, Modifier.weight(1f), color = null)
                                BigButton("Löschen", { confirm = false; model.delete(species.id) }, Modifier.weight(1f), color = Danger)
                            }
                        }
                    }
                }
            }
        }
        // keeps scrolled text from running under the status bar icons
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(if (seen) HeroSeen else HeroUnseen))
    }
    // Scroll the confirmation buttons into view; they are taller than the button they replace.
    LaunchedEffect(confirm) { if (confirm) scroll.animateScrollTo(scroll.maxValue) }
    if (editing && sighting != null) {
        EditSheet(sighting, { editing = false }) { time, place ->
            model.edit(species.id, time, place)
            editing = false
        }
    }
}

@Composable
private fun Section(title: String, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = heading(23))
            action()
        }
        content()
    }
}

private val cardShape = RoundedCornerShape(14.dp)

@Composable
private fun SightingCard(sighting: Sighting, locating: Boolean, edit: () -> Unit) {
    val time = wallTime(sighting.time)
    val place = when {
        sighting.place != null -> sighting.place
        sighting.lat != null && sighting.lon != null -> coordinates(sighting.lat, sighting.lon)
        locating -> "Standort wird ermittelt …"
        else -> "Ort unbekannt"
    }
    Section("Deine Sichtung", {
        TextButton(edit) { Text("Ändern", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline) }
    }) {
        Column(Modifier.fillMaxWidth().background(Color.White, cardShape).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_calendar), "Zeitpunkt", tint = Blue)
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(dateFormat.format(time), Modifier.padding(end = 12.dp), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(timeFormat.format(time), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_pin), "Ort", tint = Blue)
                Text(place, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private sealed interface Load<out T> {
    data object Busy : Load<Nothing>
    data object Failed : Load<Nothing>
    data class Done<T>(val value: T?) : Load<T>
}

@Composable
private fun <T> load(retry: Int, block: suspend () -> T?): Load<T> = produceState<Load<T>>(Load.Busy, retry) {
    if (value is Load.Done) return@produceState
    value = Load.Busy
    value = try {
        Load.Done(block())
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        Load.Failed
    }
}.value

@Composable
private fun Pending(state: Load<*>, retry: () -> Unit) {
    if (state is Load.Failed) {
        Column {
            Text("Konnte nicht geladen werden. Bist du offline?", color = MutedDark, fontSize = 15.sp)
            TextButton(retry) { Text("Erneut versuchen", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
        }
    } else {
        Text("Wird geladen …", color = Muted, fontSize = 15.sp)
    }
}

@Composable
private fun RangeSection(species: Species, sighting: Sighting, retry: Int, again: () -> Unit) {
    val context = LocalContext.current
    val range = load(retry) { loadRange(context, species) }
    val pin = sighting.lat?.let { lat -> sighting.lon?.let { lat to it } }
    Section("Hier lebt es") {
        Column(Modifier.fillMaxWidth().background(Color.White, cardShape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WorldMap(
                "Weltkarte" + listOfNotNull(
                    "Verbreitungsgebiet".takeIf { range is Load.Done && range.value != null },
                    "dem Ort deiner Sichtung".takeIf { pin != null },
                ).joinToString(" und ").let { if (it.isEmpty()) "" else " mit $it" },
                (range as? Load.Done)?.value, pin,
            )
            when {
                range !is Load.Done -> Pending(range, again)
                range.value == null -> Text("Keine Verbreitungsdaten vorhanden.", color = MutedDark, fontSize = 15.sp)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                if (range is Load.Done && range.value != null) Legend(Orange, "Verbreitung")
                if (pin != null) Legend(Blue, "Hier hast du es gesehen")
            }
            Text("Kartendaten: GBIF", color = Muted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Legend(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(11.dp).clip(CircleShape).background(color))
        Text(label, color = MutedDark, fontSize = 14.sp)
    }
}

@Composable
private fun Facts(species: Species, retry: Int, again: () -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val article = load(retry) { loadArticle(context, species) }
    Section("Fakten") {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fact("Gruppe", GROUPS.getValue(species.grp), Modifier.weight(1f).fillMaxHeight())
            Fact(
                "Kontinente", species.continents.mapNotNull(CONTINENTS::get).joinToString().ifEmpty { "Keine Angabe" },
                Modifier.weight(1f).fillMaxHeight(),
            )
        }
        when {
            article !is Load.Done -> Pending(article, again)
            article.value == null -> Text("Keine Beschreibung vorhanden.", color = MutedDark, fontSize = 17.sp)
            else -> {
                Text(article.value.text, fontSize = 17.sp, lineHeight = 25.sp)
                TextButton({ runCatching { uri.openUri(article.value.url) } }, contentPadding = PaddingValues(0.dp)) {
                    Text("Quelle: Wikipedia, CC BY-SA", color = Muted, fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(modifier.background(Color.White, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(label, color = Muted, fontSize = 13.sp)
        Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp)
    }
}
