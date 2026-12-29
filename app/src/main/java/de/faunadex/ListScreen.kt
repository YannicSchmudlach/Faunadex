package de.faunadex

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private val numbers = NumberFormat.getIntegerInstance(Locale.GERMANY)
fun count(n: Int): String = synchronized(numbers) { numbers.format(n) }
fun number(nr: Int) = "Nr. " + nr.toString().padStart(3, '0')

@Composable
fun ListScreen(model: Model) {
    var sheet by rememberSaveable { mutableStateOf(false) }
    val cells = model.cells
    val species = model.species ?: return
    val seenByGroup = remember(model.sightings.keys) { model.sightings.keys.mapNotNull { species[it]?.grp }.groupingBy { it }.eachCount() }
    // On short screens (landscape) the header scrolls with the list instead of covering it.
    val compact = LocalWindowInfo.current.containerDpSize.height < 500.dp
    val header = @Composable { Header(model, seenByGroup.values.sum(), species.size) { sheet = true } }
    // The grid holds on to its first item, so a header that moves into it would start scrolled out of view.
    LaunchedEffect(compact) {
        if (compact && model.grid.firstVisibleItemIndex <= 1 && model.grid.firstVisibleItemScrollOffset == 0) {
            model.grid.requestScrollToItem(0)
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
        if (!compact) Box(Modifier.padding(horizontal = 20.dp)) { header() }
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.fillMaxSize(), model.grid,
            contentPadding = PaddingValues(
                start = 20.dp, end = 20.dp, top = 4.dp,
                bottom = 28.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(),
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (compact) item("head", span = { GridItemSpan(maxLineSpan) }) { header() }
            if (cells == null) return@LazyVerticalGrid
            items(
                cells,
                key = { if (it is Cell.Animal) it.species.id else (it as Cell.Header).grp },
                span = { GridItemSpan(if (it is Cell.Header) maxLineSpan else 1) },
                contentType = { it is Cell.Header },
            ) { cell ->
                when (cell) {
                    is Cell.Header -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                        Text(GROUPS.getValue(cell.grp), Modifier.weight(1f), style = heading(23))
                        Text("${count(seenByGroup[cell.grp] ?: 0)} / ${count(cell.total)}", color = Muted, style = heading(18))
                    }
                    is Cell.Animal -> Tile(cell.species, cell.species.id in model.sightings) { model.select(cell.species.id) }
                }
            }
            if (cells.isEmpty()) item("empty", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    "Kein Tier passt zu diesen Filtern.", Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    color = Muted, fontSize = 17.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
    if (sheet) FilterSheet(model) { sheet = false }
}

@Composable
private fun Header(model: Model, seen: Int, total: Int, openFilter: () -> Unit) {
    val focus = LocalFocusManager.current
    val filter = model.filter
    Column(Modifier.padding(top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.Bottom) {
            Text("Faunadex", style = heading(40, FontWeight.Bold))
            Text(
                "${count(seen)} von ${count(total)} gesehen",
                Modifier.background(Yellow, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
                style = heading(20),
            )
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val shape = RoundedCornerShape(12.dp)
            val text = rememberTextFieldState(filter.query)
            LaunchedEffect(text) {
                snapshotFlow { text.text.toString() }.collect { model.update(model.filter.copy(query = it)) }
            }
            BasicTextField(
                text,
                Modifier.weight(1f).semantics { contentDescription = "Tier suchen" },
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(fontFamily = Body, fontSize = 16.sp, color = Ink),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focus.clearFocus() },
                decorator = { field ->
                Row(
                    Modifier.heightIn(min = 48.dp).background(Color.White, shape)
                        .then(Modifier.border(BorderStroke(1.5.dp, Line), shape)).padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (text.text.isEmpty()) Text("Tier suchen", color = Muted, fontSize = 16.sp)
                        field()
                    }
                    if (text.text.isNotEmpty()) {
                        IconButton({ text.clearText() }) {
                            Text("✕", Modifier.semantics { contentDescription = "Suche leeren" }, color = Muted, fontSize = 18.sp)
                        }
                    }
                }
            },
            )
            val active = filter.groups.size + filter.continents.size
            Button(
                { focus.clearFocus(); openFilter() }, Modifier.fillMaxHeight().heightIn(min = 48.dp), shape = shape,
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                Icon(painterResource(R.drawable.ic_filter), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (active > 0) "Filter ($active)" else "Filter", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Row(Modifier.fillMaxWidth().background(Segment, RoundedCornerShape(12.dp)).padding(3.dp)) {
            Status.entries.forEach { status ->
                val on = filter.status == status
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) Color.White else Color.Transparent)
                        .selectable(on) { focus.clearFocus(); model.update(filter.copy(status = status)) },
                    Alignment.Center,
                ) { Text(status.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** A photo, or the paw when there is none or it cannot be loaded. Unseen animals are grey and pale. */
@Composable
fun Photo(url: String?, seen: Boolean, modifier: Modifier, description: String? = null) {
    val paw = painterResource(R.drawable.ic_paw)
    Box(modifier.background(if (seen) HeroSeen else Segment), Alignment.Center) {
        var loaded by remember(url) { mutableStateOf(false) }
        if (!loaded) Image(paw, null, Modifier.fillMaxSize(0.8f), colorFilter = ColorFilter.tint(Muted.copy(alpha = 0.45f)))
        if (url != null) {
            // Coil does not retry by itself; a new key after a pause does, only while this photo is on screen.
            var attempt by remember(url) { mutableIntStateOf(0) }
            var failed by remember(url) { mutableStateOf(false) }
            if (failed) LaunchedEffect(Unit) {
                delay(10_000)
                failed = false
                attempt++
            }
            key(attempt) {
                AsyncImage(
                    url, description, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                    onSuccess = { loaded = true },
                    onError = { failed = true },
                    alpha = if (seen) 1f else 0.55f,
                    colorFilter = if (seen) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
                )
            }
        }
    }
}

@Composable
private fun Tile(species: Species, seen: Boolean, onClick: () -> Unit) {
    val state = if (seen) "gesehen" else "noch nicht gesehen"
    Column(
        Modifier.heightIn(min = 142.dp).clip(RoundedCornerShape(14.dp))
            .background(if (seen) Color.White else UnseenTile)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
    ) {
        Text(
            number(species.nr),
            Modifier.background(if (seen) Yellow else Color.Transparent, RoundedCornerShape(5.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp),
            color = if (seen) Ink else Muted, style = heading(15),
        )
        // the small size is enough for 68dp and much lighter on iNaturalist
        Photo(
            species.photoUrl?.replace("/medium.", "/small."), seen,
            Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp, bottom = 6.dp).size(68.dp).clip(RoundedCornerShape(14.dp)),
        )
        Text(
            // without the zero width space, hyphenation splits long compounds mid-word instead of at the hyphen
            species.name.replace("-", "-\u200B"),
            Modifier.semantics { contentDescription = "${species.name}, $state" },
            color = if (seen) Ink else Muted, minLines = 2,
            style = TextStyle(
                fontFamily = Body, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp,
                hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph, localeList = LocaleList("de"),
            ),
        )
    }
}

@Composable
private fun FilterSheet(model: Model, close: () -> Unit) {
    val filter = model.filter
    ModalBottomSheet(
        close, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = Background, scrimColor = Scrim, dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filter", Modifier.weight(1f), style = heading(30, FontWeight.Bold))
                TextButton({ model.update(filter.copy(groups = emptySet(), continents = emptySet())) }) {
                    Text("Zurücksetzen", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)
                }
            }
            Chips("Tiergruppe", GROUPS, filter.groups) { model.update(filter.copy(groups = it)) }
            Chips("Kommt vor in", CONTINENTS, filter.continents) { model.update(filter.copy(continents = it)) }
            BigButton("${count(model.hits)} ${if (model.hits == 1) "Tier" else "Tiere"} anzeigen", close, Modifier.fillMaxWidth(), height = 54)
        }
    }
}

@Composable
private fun Chips(title: String, options: Map<String, String>, chosen: Set<String>, change: (Set<String>) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (key, label) ->
                val on = key in chosen
                Box(
                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(24.dp))
                        .background(if (on) Green else Color.White)
                        .border(BorderStroke(1.5.dp, if (on) Green else Line), RoundedCornerShape(24.dp))
                        .toggleable(on) { change(if (on) chosen - key else chosen + key) }
                        .padding(horizontal = 16.dp),
                    Alignment.Center,
                ) { Text(label, color = if (on) Color.White else Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
            }
        }
    }
}
