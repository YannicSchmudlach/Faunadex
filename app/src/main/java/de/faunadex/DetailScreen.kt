package de.faunadex

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.clickable
import coil3.compose.AsyncImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
fun DetailScreen(model: Model, species: Species, actions: Actions) {
    val sightings = newestFirst(model.sightings.values, species.id)
    val seen = sightings.isNotEmpty()
    val rarity = model.rarity[species.id]
    var retry by remember { mutableIntStateOf(0) }

    // Names every new position; also retries when a sighting from an offline moment is opened again.
    LaunchedEffect(sightings.map { it.lat to it.lon }, retry) { sightings.forEach(model::resolveName) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Box(Modifier.fillMaxWidth().background(if (seen) HeroSeen else HeroUnseen).statusBarsPadding()) {
                Column(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    key(retry) {
                        Photo(
                            species.photoUrl, seen, Modifier.size(216.dp).clip(RoundedCornerShape(24.dp)),
                            "Foto: ${species.name}", fallback = smallPhoto(species.photoUrl),
                        )
                    }
                    Text(
                        species.photoCredit?.let { "Foto: $it" } ?: "Kein freies Foto vorhanden",
                        Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), color = MutedDark, fontSize = 12.sp,
                        lineHeight = 15.sp, textAlign = TextAlign.Center,
                    )
                }
                BackButton(model::back, Modifier.padding(start = 16.dp, top = 8.dp), "Zurück zur Liste")
            }
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = if (model.banner != null) 110.dp else 30.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column {
                    Text("${number(species.nr)} · ${GROUPS[species.grp]}", color = Muted, style = heading(18))
                    Text(species.name, style = heading(36, FontWeight.Bold))
                    Text(species.sci, color = Muted, fontSize = 16.sp, fontStyle = FontStyle.Italic)
                    FlowRow(
                        Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (rarity != null) {
                            Text(
                                rarity.label,
                                Modifier.background(if (rarity.isRare) Yellow else Locked, RoundedCornerShape(15.dp))
                                    .padding(horizontal = 11.dp, vertical = 4.dp),
                                fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                            )
                        }
                        // the count explains the word: an animal can be common and still hardly ever be reported
                        val here = model.counts[species.id]
                        val reports = here ?: species.worldCount
                        Text(
                            "${count(reports)} ${if (reports == 1) "Meldung" else "Meldungen"} · " +
                                regionName(if (here == null) "world" else model.region),
                            color = Muted, fontSize = 15.sp,
                        )
                    }
                }
                if (!seen) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton("Als gesehen markieren", { actions.mark(species.id) }, Modifier.fillMaxWidth(), color = Yellow, height = 58)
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
                    Section(if (sightings.size == 1) "Deine Sichtung" else "Deine ${count(sightings.size)} Sichtungen") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            sightings.forEach { s -> SightingRow(s, s.id in model.locating) { model.edit(s.id) } }
                            IconButtonBig(
                                "Wieder gesehen", R.drawable.ic_plus, { actions.mark(species.id) },
                                Modifier.fillMaxWidth(), color = null, height = 52,
                            )
                        }
                    }
                    RangeSection(species, sightings, retry) { retry++ }
                    Facts(species, retry) { retry++ }
                }
            }
        }
        // keeps scrolled text from running under the status bar icons
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(if (seen) HeroSeen else HeroUnseen))
        if (model.banner != null) {
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 18.dp)
                    .fillMaxWidth().heightIn(min = 64.dp).background(Ink, RoundedCornerShape(16.dp))
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Glyph(R.drawable.ic_check, 26, Yellow)
                Text(
                    if (rarity?.isRare == true) "Seltener Fund eingetragen!" else "Erkannt und eingetragen", Modifier.weight(1f), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
                TextButton(model::undo, Modifier.heightIn(min = 48.dp)) {
                    Text("Rückgängig", color = Yellow, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    model.editing?.let { id -> model.sightings[id] }?.let { SightingSheet(model, species, it, actions) }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = heading(23))
        content()
    }
}

private val cardShape = RoundedCornerShape(14.dp)

fun placeText(s: Sighting, locating: Boolean) = when {
    s.place != null -> s.place
    s.lat != null && s.lon != null -> coordinates(s.lat, s.lon)
    locating -> "Standort wird ermittelt …"
    else -> "Ort unbekannt"
}

@Composable
private fun SightingRow(sighting: Sighting, locating: Boolean, open: () -> Unit) {
    val context = LocalContext.current
    val time = wallTime(sighting.time)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 84.dp).clip(cardShape).background(Color.White)
            .clickable(onClickLabel = "Sichtung öffnen", role = Role.Button, onClick = open)
            .padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(64.dp)) {
            val photo = sighting.photos.firstOrNull()
            if (photo == null) {
                Box(Modifier.fillMaxSize().background(Placeholder, RoundedCornerShape(10.dp)), Alignment.Center) {
                    Glyph(R.drawable.ic_pin, 28, Muted)
                }
            } else {
                AsyncImage(
                    photoFile(context, photo), "Dein Foto", Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            if (sighting.photos.size > 1) {
                Text(
                    "${sighting.photos.size}",
                    Modifier.align(Alignment.BottomEnd).offset(4.dp, 4.dp).background(Ink, RoundedCornerShape(10.dp))
                        .padding(horizontal = 7.dp, vertical = 1.dp)
                        .semantics { contentDescription = "${sighting.photos.size} Fotos" },
                    color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(placeText(sighting, locating), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp)
            Text("${dateFormat.format(time)}, ${timeFormat.format(time)}", color = Muted, fontSize = 15.sp, lineHeight = 19.sp)
        }
        Glyph(R.drawable.ic_next, 20, Muted)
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
private fun RangeSection(species: Species, sightings: List<Sighting>, retry: Int, again: () -> Unit) {
    val context = LocalContext.current
    val range = load(retry) { loadRange(context, species) }
    val pins = sightings.mapNotNull { s -> s.lat?.let { lat -> s.lon?.let { lat to it } } }
    Section("Hier lebt es") {
        Column(Modifier.fillMaxWidth().background(Color.White, cardShape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            WorldMap(
                "Weltkarte" + listOfNotNull(
                    "Verbreitungsgebiet".takeIf { range is Load.Done && range.value != null },
                    "den Orten deiner Sichtungen".takeIf { pins.isNotEmpty() },
                ).joinToString(" und ").let { if (it.isEmpty()) "" else " mit $it" },
                (range as? Load.Done)?.value, pins,
            )
            when {
                range !is Load.Done -> Pending(range, again)
                range.value == null -> Text("Keine Verbreitungsdaten vorhanden.", color = MutedDark, fontSize = 15.sp)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                if (range is Load.Done && range.value != null) Legend(Orange, "Verbreitung")
                if (pins.isNotEmpty()) Legend(Blue, "Hier hast du es gesehen")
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
