package de.faunadex

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDate = DateTimeFormatter.ofPattern("d. MMM yyyy", Locale.GERMANY)
private val Fabric = Color(0xFFE7E2D3)
private val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
fun BadgeScreen(model: Model) {
    val sightings = model.sightings.values
    var tab by rememberSaveable { mutableStateOf("Tiere") }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val countries = remember(sightings) { countryBadges(sightings) }
    val visited = countries.map { it.id }.toSet()
    val rarity by produceState(emptyMap(), visited) { value = model.raritiesIn(visited) }
    val animals = remember(sightings, rarity) { animalBadges(sightings, model.species!!, rarity) }
    LaunchedEffect(Unit) { model.findCountries() }

    val abroad = tab == "Länder"
    Column(Modifier.fillMaxSize().background(Fabric).statusBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            TitleBar("Abzeichen", model::back)
            Segments(listOf("Tiere", "Länder").associateWith { it }, tab) { tab = it }
            Text(
                when {
                    !abroad -> "${animals.sumOf { it.level }} von ${animals.sumOf { it.goals.size }} gesammelt"
                    countries.isEmpty() -> "Noch kein Land"
                    countries.size == 1 -> "1 Land"
                    else -> "${countries.size} Länder, die meisten Arten zuerst"
                },
                style = heading(20),
            )
        }
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 14.dp, end = 14.dp, top = 4.dp,
                bottom = 24.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            items(if (abroad) countries else animals, key = { it.id }) { badge ->
                val had = badge.times.size
                if (abroad) BadgeCell(badge, badge.amount(had), had.toFloat() / countries[0].times.size) { opened = badge.id }
                else BadgeCell(badge, badge.next?.let { "${count(had)} von $it" } ?: "Alles erreicht", badge.progress()) { opened = badge.id }
            }
        }
    }
    (animals + countries).find { it.id == opened }?.let { Details(it) { opened = null } }
}

private fun Badge.progress() = next?.let { times.size.toFloat() / it } ?: 1f

@Composable
private fun BadgeCell(badge: Badge, state: String, part: Float, open: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = open).clearAndSetSemantics {
            contentDescription = "${badge.name}, ${badge.amount(badge.times.size)}, Stufe ${badge.level} von ${badge.goals.size}"
            role = Role.Button
            onClick { open(); true }
        },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Patch(badge, badge.level, 112)
        Text(
            badge.name, Modifier.padding(top = 3.dp), textAlign = TextAlign.Center,
            style = heading(19).copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph, localeList = LocaleList("de")),
        )
        Bar(part, Modifier.size(84.dp, 6.dp), Green)
        Text(state, color = MutedDark, fontSize = 14.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun Bar(part: Float, modifier: Modifier, color: Color) {
    Box(modifier.clip(RoundedCornerShape(5.dp)).background(Color.White)) {
        // the first find shows as a whole dot
        if (part > 0) Box(Modifier.fillMaxHeight().widthIn(min = 6.dp).fillMaxWidth(part).clip(RoundedCornerShape(5.dp)).background(color))
    }
}

/** The badge's picture at [level]; a country's gets its border, fabric and stars laid over it and its name written on. */
@Composable
private fun Patch(badge: Badge, level: Int, size: Int, modifier: Modifier = Modifier, filter: ColorFilter? = null) {
    if (badge.id.first().isLowerCase()) return Patch("${badge.id}-$level", size, modifier, filter)
    val assets = LocalContext.current.assets
    val own = remember(badge.id) { "${badge.id}-1.webp" in assets.list("badges").orEmpty() }
    Box(modifier, Alignment.TopCenter) {
        Patch("${if (own) badge.id else "XX"}-$level", size, filter = filter)
        Patch("rand-$level", size, filter = filter)
        // dp, not sp: the lettering belongs to the picture
        val largest = with(LocalDensity.current) { (size * 0.12f).dp.toSp() }
        Box(Modifier.padding(top = (size * 0.68f).dp).size((size * 0.74f).dp, (size * 0.135f).dp), Alignment.Center) {
            Text(
                badge.name.uppercase(Locale.GERMAN), color = if (level == 3) Ink else Color(0xFFF5EFD9), maxLines = 2,
                style = heading(1, FontWeight.Bold).copy(lineHeight = 1.em), textAlign = TextAlign.Center,
                autoSize = TextAutoSize.StepBased(2.sp, largest, 0.25.sp),
            )
        }
    }
}

@Composable
private fun Patch(file: String, size: Int, modifier: Modifier = Modifier, filter: ColorFilter? = null) =
    AsyncImage("file:///android_asset/badges/$file.webp", null, modifier.size(size.dp), colorFilter = filter)

@Composable
private fun Details(badge: Badge, close: () -> Unit) {
    ModalBottomSheet(
        close, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = Background, scrimColor = Scrim, dragHandle = null,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val had = badge.times.size
            Patch(badge, badge.level, 190)
            Text(badge.name, style = heading(32, FontWeight.Bold), textAlign = TextAlign.Center)
            Text(
                badge.rule, color = MutedDark, fontSize = 16.sp, lineHeight = 22.sp, textAlign = TextAlign.Center,
                style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading), // no single word on the last line
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.SpaceBetween) {
                Text(badge.amount(had), style = heading(20))
                Text(
                    badge.next?.let { "noch ${it - had} bis Stufe ${badge.level + 1}" } ?: "Alles erreicht",
                    color = MutedDark, style = heading(20),
                )
            }
            Bar(badge.progress(), Modifier.fillMaxWidth().height(10.dp), Yellow)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
                badge.goals.forEachIndexed { i, goal ->
                    val reached = badge.times.getOrNull(goal - 1)
                    Column(
                        Modifier.weight(1f).clearAndSetSemantics {
                            contentDescription = "Stufe ${i + 1}: ${badge.amount(goal)}, " +
                                (reached?.let { "erreicht am ${dateFormat.format(wallTime(it))}" } ?: "noch offen")
                        },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Patch(badge, i + 1, 88, if (reached == null) Modifier.alpha(0.4f) else Modifier, grey.takeIf { reached == null })
                        Text(badge.amount(goal), Modifier.padding(top = 2.dp), style = heading(18))
                        Text(
                            reached?.let { shortDate.format(wallTime(it)) } ?: "noch offen",
                            color = MutedDark, fontSize = 14.sp, lineHeight = 17.sp, textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            BigButton("Schließen", close, Modifier.fillMaxWidth())
        }
    }
}
