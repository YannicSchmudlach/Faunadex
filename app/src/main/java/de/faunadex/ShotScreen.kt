package de.faunadex

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The photo or recording just taken: being recognised, unsure, or not recognised. */
@Composable
fun ShotScreen(model: Model, actions: Actions) {
    val context = LocalContext.current
    val shot = model.shot ?: return
    val matches = shot.matches
    val species = model.species ?: return
    val scroll = rememberScrollState()
    val sound = isSound(shot.file)
    val top = if (sound) Green else HeroUnseen
    if (sound) LightStatusIcons()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            if (sound) Column(
                Modifier.fillMaxWidth().background(top).statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    BackButton(model::back, description = "Abbrechen")
                    Text("Deine Aufnahme", color = Color.White, style = heading(23))
                }
                Player(mediaFile(context, shot.file))
            } else Box(Modifier.fillMaxWidth().background(top).statusBarsPadding()) {
                AsyncImage(
                    mediaFile(context, shot.file).takeIf { shot.ready }, "Dein Foto",
                    Modifier.fillMaxWidth().height(if (matches?.isEmpty() == true) 310.dp else 268.dp),
                    contentScale = ContentScale.Crop,
                )
                BackButton(model::back, Modifier.padding(start = 16.dp, top = 8.dp), "Abbrechen")
                Text(
                    "Dein Foto",
                    Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 14.dp)
                        .background(Ink, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
            }
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 26.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                when {
                    matches == null -> Row(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator()
                        Text("Wird erkannt …", style = heading(30, FontWeight.Bold))
                    }
                    matches.isEmpty() -> {
                        Text(if (sound) "Keinen Vogel erkannt" else "Leider nicht erkannt", style = heading(36, FontWeight.Bold))
                        Text(
                            if (sound) "Geh näher heran oder warte, bis es ruhiger ist. Wind, Autos und Stimmen stören am meisten."
                            else "Der Faunadex kennt Säugetiere, Vögel, Reptilien, Amphibien und Meerestiere wie Krebse oder Quallen. Ist so ein Tier auf dem Bild, " +
                                "versuch es näher dran oder bei mehr Licht.",
                            color = MutedDark, fontSize = 17.sp, lineHeight = 25.sp,
                        )
                        if (sound) IconButtonBig("Neue Aufnahme", R.drawable.ic_mic, actions::record, Modifier.fillMaxWidth())
                        else IconButtonBig("Neues Foto", R.drawable.ic_camera, { actions.camera() }, Modifier.fillMaxWidth())
                        BigButton("Selbst suchen", { model.open("choose") }, Modifier.fillMaxWidth(), color = null, height = 52)
                    }
                    else -> {
                        val best = species.getValue(matches[0].first)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            // a heard bird has no photo to compare the name with
                            if (sound) Photo(smallPhoto(best.photoUrl), true, Modifier.size(112.dp).clip(RoundedCornerShape(14.dp)))
                            Column {
                                Text("Nicht ganz sicher", color = Muted, style = heading(18))
                                // "ein"/"eine" depends on a gender the data does not have
                                Text("Ist das: ${best.name}?", style = heading(if (sound) 32 else 36, FontWeight.Bold))
                            }
                        }
                        BigButton("Ja, eintragen", { model.enter(best.id) }, Modifier.fillMaxWidth(), color = Yellow, height = 58)
                        Text(
                            if (sound) "Speichert die Aufnahme mit Zeit und Ort." else "Speichert dein Foto mit Datum, Uhrzeit und Ort.", Modifier.fillMaxWidth(),
                            color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center,
                        )
                        if (matches.size > 1) {
                            Text(if (sound) "Oder einer davon?" else "Oder eins davon?", style = heading(23))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                matches.drop(1).forEach { (id, _) -> SpeciesRow(species.getValue(id)) { model.enter(id) } }
                            }
                        }
                        BigButton(if (sound) "Keiner davon, selbst suchen" else "Keins davon, selbst suchen", { model.open("choose") }, Modifier.fillMaxWidth(), color = null, height = 52)
                    }
                }
            }
        }
        // keeps scrolled content from running under the status bar icons
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(top))
    }
}

@Composable
private fun SpeciesRow(species: Species, choose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).clip(RoundedCornerShape(14.dp)).background(Color.White)
            .clickable(onClickLabel = "Eintragen", role = Role.Button, onClick = choose)
            .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Photo(smallPhoto(species.photoUrl), true, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
        Column(Modifier.weight(1f)) {
            Text(species.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 21.sp)
            Text(species.sci, color = Muted, fontSize = 14.sp, fontStyle = FontStyle.Italic)
        }
        Glyph(R.drawable.ic_next, 20, Muted)
    }
}

/** "Selbst suchen": every species worldwide; a tap attaches the photo or recording and creates the sighting. */
@Composable
fun ChooseScreen(model: Model) {
    var query by rememberSaveable { mutableStateOf("") }
    val species = model.species ?: return
    val grid = rememberLazyGridState()
    val seen = model.seen()
    val cells by produceState(emptyList<Cell>(), query) {
        value = withContext(Dispatchers.Default) {
            val all = species.values.sortedBy { it.nr }
            val everywhere = filterSpecies(all, Filter(query), emptySet(), species.keys).groupBy { it.grp }
            GROUPS.keys.flatMap { g ->
                everywhere[g]?.let { listOf(Cell.Header(g, it.size, 0)) + it.map(Cell::Animal) }.orEmpty()
            }
        }
        grid.requestScrollToItem(0)
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TitleBar("Tier wählen", model::back)
            Text(
                if (model.shot?.let { isSound(it.file) } == true) "Wen hast du gehört? Tippe das Tier an." else "Welches Tier ist auf deinem Foto? Tippe es an.",
                color = MutedDark, fontSize = 16.sp)
            SearchField("Tier suchen", query, { query = it }, Modifier.fillMaxWidth())
        }
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.fillMaxSize(), grid,
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 4.dp,
                bottom = 28.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            animals(cells, seen, onlyCount = true) { model.enter(it) }
            if (cells.isEmpty()) item("empty", span = { GridItemSpan(maxLineSpan) }) {
                Text("Kein Tier gefunden.", color = Muted, fontSize = 17.sp)
            }
        }
    }
}
