package de.faunadex

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.format.DateTimeFormatter
import java.util.Locale

val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMANY)
val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm 'Uhr'", Locale.GERMANY)

private enum class Tab(val label: String) { MARKS("Erkennen"), FACTS("Steckbrief"), FINDS("Deine Funde") }

@Composable
fun DetailScreen(model: Model, species: Species, actions: Actions) {
    val context = LocalContext.current
    val sightings = newestFirst(model.sightings.values, species.id)
    val seen = sightings.isNotEmpty()
    var retry by remember { mutableIntStateOf(0) }
    // opened right after an entry: show what was entered
    var tab by rememberSaveable {
        mutableStateOf(if (sightings.any { System.currentTimeMillis() - it.created < 10_000 }) Tab.FINDS else Tab.MARKS)
    }
    val info = (load(0) { withContext(Dispatchers.IO) { loadProfile(context, species.id) } } as? Load.Done)?.value
    val profile = info?.first

    // Names every new position; also retries when a sighting from an offline moment is opened again.
    LaunchedEffect(sightings.map { it.lat to it.lon }, retry) { sightings.forEach(model::resolveName) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Top(model, species, seen) {
                if (seen) Segments(Tab.entries.associateWith { it.label }, tab, green = true) { tab = it }
            }
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = if (model.banner != null) 110.dp else 30.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                if (!seen) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BigButton(
                            "Als gesehen markieren", { actions.mark(species.id); tab = Tab.FINDS },
                            Modifier.fillMaxWidth(), color = Yellow, height = 58,
                        )
                        Text(
                            "Speichert Datum, Uhrzeit und deinen Standort.", Modifier.fillMaxWidth(),
                            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center,
                        )
                    }
                    if (info != null) Marks(model, species, profile, false)
                    Facts(reports(model, species))
                    Row(
                        Modifier.background(Locked, cardShape).padding(horizontal = 20.dp, vertical = 22.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Glyph(R.drawable.ic_lock, 24, Muted)
                        Text("Farbbild, Steckbrief und Weltkarte werden frei, sobald du dieses Tier gesehen hast.", color = MutedDark, fontSize = 16.sp)
                    }
                } else when (tab) {
                    Tab.MARKS -> if (info != null) Marks(model, species, profile, true)
                    Tab.FACTS -> if (info != null) FactSheet(model, species, profile, info.second, retry) { retry++ }
                    Tab.FINDS -> {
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
                    }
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
                    if (model.rarity[species.id]?.isRare == true) "Seltener Fund eingetragen!" else "Erkannt und eingetragen", Modifier.weight(1f), color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                )
                TextButton(model::undo, Modifier.heightIn(min = 48.dp)) {
                    Text("Rückgängig", color = Yellow, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    model.editing?.let { id -> model.sightings[id] }?.let { SightingSheet(model, species, it, actions) }
}

/** Names and rarity beside the picture, with [below] under them. */
@Composable
private fun Top(model: Model, species: Species, seen: Boolean, below: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(if (seen) HeroSeen else HeroUnseen).statusBarsPadding()
            .padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BackButton(model::back, description = "Zurück zur Liste")
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                // smaller for a long word; the longest ones still need a hyphen
                val longest = species.name.split(' ', '-').maxOf { it.length }
                Text(
                    species.name,
                    style = heading((420 / longest).coerceIn(22, 32), FontWeight.Bold)
                        .copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Heading, localeList = LocaleList("de")),
                )
                Text(species.sci, color = MutedDark, fontSize = 15.sp, lineHeight = 18.sp, fontStyle = FontStyle.Italic)
                model.rarity[species.id]?.let { RarityChip(it) }
            }
            Photo(
                species.photoUrl, seen, Modifier.size(104.dp).clip(RoundedCornerShape(16.dp)),
                "Foto: ${species.name}", fallback = smallPhoto(species.photoUrl),
            )
        }
        below()
    }
}

private fun credit(species: Species) = species.photoCredit?.let { "Foto: $it" } ?: "Kein freies Foto vorhanden"

/** The animal's picture for "War es dieses Tier?", with the credit its licence asks for. */
@Composable
fun Hero(species: Species, back: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(HeroSeen).statusBarsPadding()) {
        Column(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Photo(
                species.photoUrl, true, Modifier.size(272.dp).clip(RoundedCornerShape(24.dp)),
                "Foto: ${species.name}", fallback = smallPhoto(species.photoUrl),
            )
            Text(
                credit(species), Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp), color = MutedDark, fontSize = 12.sp,
                lineHeight = 15.sp, textAlign = TextAlign.Center,
            )
        }
        BackButton(back, Modifier.padding(start = 16.dp, top = 8.dp), "Zurück zu den Bildern")
    }
}

/** The count explains the rarity: an animal can be common and still hardly ever be reported. */
private fun reports(model: Model, species: Species): List<Pair<String, String>> {
    val here = model.counts[species.id]
    val reports = here ?: species.worldCount
    return listOf(
        "Nummer" to number(species.nr),
        "${if (reports == 1) "Meldung" else "Meldungen"} · ${regionName(if (here == null) "world" else model.region)}" to count(reports),
    )
}

/** Names, rarity and number of reports under the question whether it was this animal. */
@Composable
fun Head(model: Model, species: Species) {
    Column {
        Text("War es dieses Tier?", color = Muted, style = heading(18))
        Text(species.name, style = heading(36, FontWeight.Bold))
        Text(species.sci, color = Muted, fontSize = 16.sp, fontStyle = FontStyle.Italic)
        FlowRow(
            Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            model.rarity[species.id]?.let { RarityChip(it) }
            reports(model, species).last().let { (title, text) -> Text("$text $title", color = Muted, fontSize = 15.sp) }
        }
    }
}

/** What to recognise the animal by: one mark at a time as a close-up, without a profile the whole photo and its traits. */
@Composable
private fun Marks(model: Model, species: Species, profile: Profile?, seen: Boolean) {
    val marks = profile?.marks.orEmpty()
    // without close-ups every thumbnail would look the same
    val closeUps = marks.takeIf { it.any { m -> m.width > 0 } }.orEmpty()
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val mark = closeUps.getOrNull(chosen)
    val small = smallPhoto(species.photoUrl)
    val words = mark?.let { listOf(it.title to it.text) }
        ?: marks.map { it.title to it.text }.ifEmpty { traitWords(species) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White)) {
            Photo(
                largePhoto(species.photoUrl), seen, Modifier.fillMaxWidth().aspectRatio(if (mark != null) 350 / 268f else 1.5f),
                "Foto: ${mark?.title ?: species.name}", small, mark ?: Mark(0f, 0f, 0f, "", ""),
            )
            if (words.isNotEmpty()) Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                words.forEach { (title, text) ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(title, style = heading(if (mark != null) 26 else 22, FontWeight.Bold))
                        Text(text, color = MutedDark, fontSize = 17.sp, lineHeight = 23.sp)
                    }
                }
            }
        }
        if (closeUps.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            closeUps.forEachIndexed { i, m ->
                val on = i == chosen
                Photo(
                    largePhoto(species.photoUrl), seen,
                    Modifier.weight(1f).aspectRatio(1f).border(3.dp, if (on) Green else Color.Transparent, cardShape)
                        .padding(5.dp).clip(RoundedCornerShape(10.dp)).selectable(on, role = Role.Tab) { chosen = i },
                    m.title, small, m,
                )
            }
            repeat(5 - closeUps.size) { Spacer(Modifier.weight(1f)) }
        }
        val other = profile?.other?.let { (id, text) -> model.species?.get(id)?.let { it to text } }
        if (other != null) Row(
            Modifier.fillMaxWidth().clip(cardShape).background(Color.White)
                .clickable(onClickLabel = "Tier öffnen", role = Role.Button) { model.openSpecies(other.first.id) }
                .padding(start = 8.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Photo(smallPhoto(other.first.photoUrl), other.first.id in model.seen(), Modifier.size(60.dp).clip(RoundedCornerShape(10.dp)))
            Column(Modifier.weight(1f)) {
                Text("Nicht verwechseln mit", color = Muted, fontSize = 13.sp)
                Text(other.first.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
                Text(other.second, color = MutedDark, fontSize = 15.sp, lineHeight = 19.sp)
            }
            Glyph(R.drawable.ic_next, 20, Muted)
        }
        Text(
            listOfNotNull(credit(species), other?.first?.photoCredit).joinToString(" · "),
            color = Muted, fontSize = 12.sp, lineHeight = 15.sp,
        )
    }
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
            if (photo == null && sighting.sounds.isNotEmpty()) {
                Box(Modifier.fillMaxSize().background(Green, RoundedCornerShape(10.dp)), Alignment.Center) {
                    Glyph(R.drawable.ic_sound, 34, Color.White, "Deine Aufnahme")
                }
            } else if (photo == null) {
                Box(Modifier.fillMaxSize().background(Placeholder, RoundedCornerShape(10.dp)), Alignment.Center) {
                    Glyph(R.drawable.ic_pin, 28, Muted)
                }
            } else {
                AsyncImage(
                    mediaFile(context, photo), "Dein Foto", Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)),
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

/** Everything worth knowing; animals without a [profile] get the description from Wikipedia instead. */
@Composable
private fun FactSheet(model: Model, species: Species, profile: Profile?, months: List<Int>?, retry: Int, again: () -> Unit) {
    val context = LocalContext.current
    val uri = LocalUriHandler.current
    val article = load(retry) { loadArticle(context, species) }
    Section("Steckbrief") {
        Facts(
            profile?.facts ?: listOf(
                "Gruppe" to GROUPS.getValue(species.grp),
                "Kontinente" to species.continents.mapNotNull(CONTINENTS::get).joinToString().ifEmpty { "Keine Angabe" },
            ),
        )
        SizeCard(species)
        if (months != null && months.sum() >= 20) MonthCard(months)
        Facts(reports(model, species))
    }
    if (profile != null) Section("Wusstest du?") {
        profile.extras.forEach { (title, text) ->
            Card {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
                Text(text, color = MutedDark, fontSize = 16.sp, lineHeight = 22.sp)
            }
        }
    } else Section("Beschreibung") {
        when {
            article !is Load.Done -> Pending(article, again)
            article.value == null -> Text("Keine Beschreibung vorhanden.", color = MutedDark, fontSize = 17.sp)
            else -> Text(article.value.text, fontSize = 17.sp, lineHeight = 25.sp)
        }
    }
    (article as? Load.Done)?.value?.let {
        TextButton({ runCatching { uri.openUri(it.url) } }, contentPadding = PaddingValues(0.dp)) {
            Text(
                if (profile != null) "Mehr bei Wikipedia" else "Quelle: Wikipedia, CC BY-SA",
                Modifier.weight(1f), Ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            )
            Glyph(R.drawable.ic_next, 20, Muted)
        }
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().background(Color.White, cardShape).padding(horizontal = 14.dp, vertical = 12.dp),
    Arrangement.spacedBy(3.dp), content = content,
)

/** Two side by side; what the animal eats, and a last odd one, over the full width. */
@Composable
private fun Facts(facts: List<Pair<String, String>>) {
    val (wide, narrow) = facts.partition { it.first == "Futter" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (narrow.chunked(2) + wide.chunked(1)).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) -> Fact(label, value, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

/** The animal next to others everybody knows. */
@Composable
private fun SizeCard(species: Species) {
    val feature = sizes(species.grp) ?: return
    val same = feature.traits.filter { it.key in species.traits }.ifEmpty { return }
    val female = setOf("Amsel", "Krähe", "Gans", "Maus", "Katze")
    Card {
        Text(
            "Etwa ${feature.title.lowercase().removeSuffix(" …")} " +
                same.joinToString(" oder ") { (if (it.label in female) "eine " else "ein ") + it.label },
            Modifier.padding(bottom = 5.dp), color = Muted, fontSize = 14.sp,
        )
        Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            feature.traits.forEach { t ->
                Column(
                    Modifier.weight(1f).background(if (t in same) Yellow else Color.Transparent, RoundedCornerShape(10.dp)).padding(vertical = 6.dp),
                    Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally,
                ) {
                    Image(painterResource(t.art), null, Modifier.size(56.dp))
                    Text(t.label, fontSize = 14.sp, maxLines = 1, autoSize = shrinking(14), fontWeight = if (t in same) FontWeight.SemiBold else null)
                }
            }
        }
    }
}

/** When people reported the animal in Germany, as twelve bars. */
@Composable
private fun MonthCard(months: List<Int>) = Card {
    val best = months.max()
    Text("Wann gemeldet in Deutschland", color = Muted, fontSize = 14.sp)
    Text(monthText(months), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
    Row(
        Modifier.padding(top = 8.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        months.forEachIndexed { i, n ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.fillMaxWidth().height((58f * n / best).dp.coerceAtLeast(2.dp))
                        .background(if (n == best) Green else Bar, RoundedCornerShape(3.dp)),
                )
                Text("JFMAMJJASOND"[i].toString(), color = MutedDark, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) = Card(modifier) {
    Text(label, color = Muted, fontSize = 14.sp)
    Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 23.sp)
}
