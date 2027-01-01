package de.faunadex

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** "Am Bild suchen": large pictures in colour, to recognise an animal there is no photo of. */
@Composable
fun FindScreen(model: Model) {
    val species = model.species ?: return
    val query = model.findQuery
    val group = model.findGroup
    val counts = model.counts
    val rarity = model.rarity
    // Not in the background: a first frame without animals would lose the scroll position on the way back.
    val found = remember(query, group, counts, rarity) { lookalikes(species.values, query, group, counts, rarity) }
    Column(Modifier.fillMaxSize().statusBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TitleBar("Welches Tier war es?", model::back)
            SearchField("Name suchen, z. B. Meise", query, { model.find(group, it) }, Modifier.fillMaxWidth())
            if (query.isBlank()) Segments(GROUPS, group) { model.find(it, query) }
            Text(
                when {
                    query.isBlank() -> "${regionName(model.region)}, häufige Tiere zuerst"
                    found.size == 1 -> "1 Tier gefunden"
                    else -> "${count(found.size)} Tiere gefunden"
                },
                color = Muted, fontSize = 15.sp,
            )
        }
        LazyVerticalGrid(
            GridCells.Adaptive(140.dp), Modifier.fillMaxSize(), model.findGrid,
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp,
                bottom = 28.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(found, key = { it.id }) { s ->
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White)
                        .clickable(role = Role.Button) { model.open("look:${s.id}") }
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp),
                ) {
                    Photo(
                        s.photoUrl, true, Modifier.fillMaxWidth().aspectRatio(1.1f).clip(RoundedCornerShape(10.dp)),
                        fallback = smallPhoto(s.photoUrl),
                    )
                    Text(s.name, Modifier.padding(top = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 19.sp)
                    rarity[s.id]?.let { RarityChip(it, Modifier.padding(top = 5.dp), small = true) }
                }
            }
            if (found.isEmpty()) item("empty", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    if (query.isBlank()) "Hier gibt es keine Tiere dieser Gruppe." else "Kein Tier mit diesem Namen.",
                    Modifier.fillMaxWidth().padding(vertical = 40.dp), color = Muted, fontSize = 17.sp, textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** One of the pictures, large: was it this animal? */
@Composable
fun LookScreen(model: Model, species: Species, actions: Actions) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Hero(species, true, 272, model::back, "Zurück zu den Bildern")
            Column(
                Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 30.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Head(model, species, "War es dieses Tier?")
                Spacer(Modifier.height(2.dp))
                BigButton(
                    if (species.id in model.seen()) "Ja, wieder gesehen" else "Ja, als gesehen markieren",
                    { actions.mark(species.id) }, Modifier.fillMaxWidth(), color = Yellow, height = 58,
                )
                BigButton("Nein, weiter suchen", model::back, Modifier.fillMaxWidth(), color = null, height = 52)
                Text(
                    "Speichert Datum, Uhrzeit und deinen Standort.", Modifier.fillMaxWidth(),
                    color = Muted, fontSize = 15.sp, textAlign = TextAlign.Center,
                )
            }
        }
        // keeps scrolled text from running under the status bar icons
        Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(HeroSeen))
    }
}
