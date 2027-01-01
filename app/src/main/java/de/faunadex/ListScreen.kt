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
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale

private val numbers = NumberFormat.getIntegerInstance(Locale.GERMANY)
fun count(n: Int): String = synchronized(numbers) { numbers.format(n) }
fun number(nr: Int) = "Nr. " + nr.toString().padStart(5, '0')

fun regionName(code: String): String = when (code) {
    "world" -> "Ganze Welt"
    "US" -> "USA"
    "GB" -> "Großbritannien"
    else -> CONTINENTS[code] ?: Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.GERMANY)
}

@Composable
fun ListScreen(model: Model, actions: Actions) {
    var sheet by rememberSaveable { mutableStateOf(false) }
    val cells = model.cells
    val species = model.species ?: return
    val seen = model.seen()
    // On short screens (landscape) the header scrolls with the list instead of covering it.
    val compact = LocalWindowInfo.current.containerDpSize.height < 500.dp
    val header = @Composable { Header(model, seen.count { it in model.counts }, model.counts.size) { sheet = true } }
    // The grid holds on to its first item, so a header that moves into it would start scrolled out of view.
    LaunchedEffect(compact) {
        if (compact && model.grid.firstVisibleItemIndex <= 1 && model.grid.firstVisibleItemScrollOffset == 0) {
            model.grid.requestScrollToItem(0)
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
            if (!compact) Box(Modifier.padding(horizontal = 20.dp)) { header() }
            LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.fillMaxSize(), model.grid,
                contentPadding = PaddingValues(
                    start = 20.dp, end = 20.dp, top = 4.dp,
                    // room for the buttons over the last row
                    bottom = 120.dp + WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (compact) item("head", span = { GridItemSpan(maxLineSpan) }) { header() }
                if (cells == null) return@LazyVerticalGrid
                animals(cells, seen, model.filter.status == Status.SEEN, model.rarity, model::openSpecies)
                if (cells.isEmpty()) item("empty", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (model.filter.query.isBlank() || model.filter.status == Status.SEEN || model.region == "world") "Kein Tier passt zu diesen Filtern."
                        else "Kein Tier aus dieser Region passt dazu. Oben kannst du eine andere wählen, zum Beispiel „Ganze Welt“.",
                        Modifier.fillMaxWidth().padding(vertical = 40.dp),
                        color = Muted, fontSize = 17.sp, textAlign = TextAlign.Center,
                    )
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 22.dp)
                .widthIn(max = 420.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TileButton("Fotografieren", R.drawable.ic_camera, { actions.camera() }, Modifier.weight(1f))
            TileButton("Vogel hören", R.drawable.ic_mic, actions::record, Modifier.weight(1f))
            TileButton("Tier finden", R.drawable.ic_search, model::openFind, Modifier.weight(1f), Color.White)
        }
    }
    if (sheet) FilterSheet(model) { sheet = false }
}

/** Group headers and tiles; [onlyCount] shows the number of tiles instead of "seen / total". */
fun LazyGridScope.animals(
    cells: List<Cell>, seen: Set<Int>, onlyCount: Boolean, rarity: Map<Int, Rarity> = emptyMap(), open: (Int) -> Unit,
) {
    items(
        cells,
        key = { if (it is Cell.Animal) it.species.id else (it as Cell.Header).grp },
        span = { GridItemSpan(if (it is Cell.Header) maxLineSpan else 1) },
        contentType = { it is Cell.Header },
    ) { cell ->
        when (cell) {
            is Cell.Header -> Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                Text(GROUPS.getValue(cell.grp), Modifier.weight(1f), style = heading(23))
                Text(
                    if (onlyCount) count(cells.count { it is Cell.Animal && it.species.grp == cell.grp })
                    else "${count(cell.seen)} / ${count(cell.total)}",
                    color = Muted, style = heading(18),
                )
            }
            is Cell.Animal -> Tile(cell.species, cell.species.id in seen, rarity[cell.species.id], rarity.isNotEmpty()) { open(cell.species.id) }
        }
    }
}

@Composable
private fun Header(model: Model, seen: Int, total: Int, openFilter: () -> Unit) {
    val focus = LocalFocusManager.current
    val filter = model.filter
    Column(Modifier.padding(top = 10.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Faunadex", Modifier.weight(1f), style = heading(40, FontWeight.Bold))
                IconButton({ focus.clearFocus(); model.open("badges") }, Modifier.offset(x = 10.dp).size(48.dp)) {
                    Glyph(R.drawable.ic_badge, 28, description = "Abzeichen")
                }
                IconButton({ focus.clearFocus(); model.open("settings") }, Modifier.offset(x = 10.dp).size(48.dp)) {
                    Glyph(R.drawable.ic_gear, 28, description = "Einstellungen")
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                        .clickable(onClickLabel = "Region wählen", role = Role.Button) { focus.clearFocus(); model.open("region") }
                        .padding(end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Glyph(R.drawable.ic_pin, 24, Green)
                    Text(regionName(model.region), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Glyph(R.drawable.ic_down, 18)
                }
                Text(
                    "${count(seen)} von ${count(total)} gesehen",
                    Modifier.background(Yellow, RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 3.dp),
                    style = heading(20),
                )
            }
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SearchField("Tier suchen", filter.query, { model.update(model.filter.copy(query = it)) }, Modifier.weight(1f))
            val active = filter.groups.size + if (model.rarity.isEmpty()) 0 else filter.rarities.size
            FilterButton(active, openFilter)
        }
        Segments(Status.entries.associateWith { it.label }, filter.status) { focus.clearFocus(); model.update(filter.copy(status = it)) }
    }
}

/** Beside a search field, in a row as high as its tallest child. */
@Composable
fun FilterButton(active: Int, open: () -> Unit) {
    val focus = LocalFocusManager.current
    Button(
        { focus.clearFocus(); open() }, Modifier.fillMaxHeight().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        Glyph(R.drawable.ic_filter, 18, Color.White)
        Spacer(Modifier.width(8.dp))
        Text(if (active > 0) "Filter ($active)" else "Filter", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** One of a few choices side by side; long words shrink to fit. [green] for the head of the animal page. */
@Composable
fun <T> Segments(options: Map<T, String>, chosen: T, green: Boolean = false, choose: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().background(if (green) TabsGreen else Segment, RoundedCornerShape(12.dp)).padding(3.dp)) {
        options.forEach { (key, label) ->
            val on = key == chosen
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
                    .background(if (!on) Color.Transparent else if (green) Green else Color.White)
                    .selectable(on, role = Role.Tab) { choose(key) }.padding(horizontal = 4.dp),
                Alignment.Center,
            ) { Text(label, color = if (on && green) Color.White else Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, autoSize = shrinking(16)) }
        }
    }
}

@Composable
fun SearchField(label: String, initial: String, change: (String) -> Unit, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    val shape = RoundedCornerShape(12.dp)
    val text = rememberTextFieldState(initial)
    val changed by rememberUpdatedState(change)
    LaunchedEffect(text) { snapshotFlow { text.text.toString() }.collect { changed(it) } }
    BasicTextField(
        text,
        modifier.semantics { contentDescription = label },
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = TextStyle(fontFamily = Body, fontSize = 16.sp, color = Ink),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { focus.clearFocus() },
        decorator = { field ->
            Row(
                Modifier.heightIn(min = 48.dp).background(Color.White, shape)
                    .border(BorderStroke(1.5.dp, Line), shape).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    if (text.text.isEmpty()) Text(label, color = Muted, fontSize = 16.sp)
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
}

/** Shows the part of a photo that [mark] describes. */
private data class CloseUp(val mark: Mark) : ContentScale, Alignment {
    override fun computeScaleFactor(srcSize: Size, dstSize: Size) =
        closeUpScale(mark.width, srcSize.width, srcSize.height, dstSize.width, dstSize.height).let { ScaleFactor(it, it) }

    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection) =
        IntOffset(closeUpStart(mark.x, size.width, space.width), closeUpStart(mark.y, size.height, space.height))
}

/**
 * A photo, or the paw when there is none or it cannot be loaded. Unseen animals are grey and pale.
 * With [mark] only the part it describes, or the whole photo uncropped when it has no close-up.
 */
@Composable
fun Photo(
    url: String?, seen: Boolean, modifier: Modifier, description: String? = null, fallback: String? = null, mark: Mark? = null,
) {
    val context = LocalContext.current
    val closeUp = mark?.takeIf { it.width > 0 }?.let(::CloseUp)
    val scale = closeUp ?: if (mark != null) ContentScale.Fit else ContentScale.Crop
    val alignment = closeUp ?: Alignment.Center
    // enlarged, a photo loaded at the size of its frame would be blurred
    fun source(photo: String): Any =
        if (closeUp == null) photo else ImageRequest.Builder(context).data(photo).size(coil3.size.Size.ORIGINAL).build()
    val paw = painterResource(R.drawable.ic_paw)
    val gray = if (seen) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    val alpha = if (seen) 1f else 0.55f
    Box(modifier.background(if (seen) HeroSeen else Segment), Alignment.Center) {
        var loaded by remember(url) { mutableStateOf(false) }
        var loadedSmall by remember(fallback) { mutableStateOf(false) }
        if (!loaded && !loadedSmall) Image(paw, null, Modifier.fillMaxSize(0.8f), colorFilter = ColorFilter.tint(Muted.copy(alpha = 0.45f)))
        // the small picture stands in while the large one is missing, e.g. without Wi-Fi
        if (fallback != null && !loaded) {
            AsyncImage(
                source(fallback), description, Modifier.fillMaxSize(), contentScale = scale, alignment = alignment,
                onSuccess = { loadedSmall = true }, alpha = alpha, colorFilter = gray,
            )
        }
        if (url != null) {
            // Coil does not retry by itself; a new key after a pause does, only while this photo is on screen
            // and loading is allowed at all.
            var attempt by remember(url) { mutableIntStateOf(0) }
            var failed by remember(url) { mutableStateOf(false) }
            val allowed = imagesAllowed
            if (failed && allowed) LaunchedEffect(Unit) {
                delay(10_000)
                failed = false
                attempt++
            }
            key(attempt) {
                AsyncImage(
                    source(url), description, Modifier.fillMaxSize(), contentScale = scale, alignment = alignment,
                    onSuccess = { loaded = true },
                    onError = { failed = true },
                    alpha = alpha,
                    colorFilter = gray,
                )
            }
        }
    }
}

@Composable
private fun Tile(species: Species, seen: Boolean, rarity: Rarity?, rated: Boolean, onClick: () -> Unit) {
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
            smallPhoto(species.photoUrl), seen,
            Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp, bottom = 6.dp).size(68.dp).clip(RoundedCornerShape(14.dp)),
        )
        // always room for two lines, longer names shrink, so that the rarity is at the same place in all tiles
        Text(
            // without the zero width space, hyphenation splits long compounds mid-word instead of at the hyphen
            species.name.replace("-", "-\u200B"),
            // not 34.sp: large fonts enlarge big sp values less than the text
            Modifier.height(with(LocalDensity.current) { 8.5.sp.toDp() * 4 })
                .semantics { contentDescription = "${species.name}, $state" },
            color = if (seen) Ink else Muted, maxLines = 2, overflow = TextOverflow.Ellipsis, autoSize = shrinking(14),
            style = TextStyle(
                fontFamily = Body, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp,
                hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph, localeList = LocaleList("de"),
            ),
        )
        // invisible for animals from outside the region, so that their tiles are as high as the others
        if (rated) RarityChip(
            rarity ?: Rarity.COMMON,
            (if (rarity == null) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier).padding(top = 5.dp), small = true,
        )
    }
}

@Composable
private fun FilterSheet(model: Model, close: () -> Unit) {
    val filter = model.filter
    FilterFrame(model.hits, { model.update(filter.copy(groups = emptySet(), rarities = emptySet())) }, close) {
        Chips("Tiergruppe", GROUPS, filter.groups) { model.update(filter.copy(groups = it)) }
        if (model.rarity.isNotEmpty()) {
            Chips("Seltenheit", Rarity.entries.associateWith { it.label }, filter.rarities) { model.update(filter.copy(rarities = it)) }
        }
    }
}

/** The sheet around filters: title, reset and the button with the number of [hits] stay, [content] scrolls. */
@Composable
fun FilterFrame(hits: Int, reset: () -> Unit, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        close, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded)),
        containerColor = Background, scrimColor = Scrim, dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Filter", Modifier.weight(1f), style = heading(30, FontWeight.Bold))
            ResetButton(reset)
        }
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp), content = content,
        )
        HorizontalDivider(color = Segment)
        BigButton(
            "${count(hits)} ${if (hits == 1) "Tier" else "Tiere"} anzeigen", close,
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 22.dp), height = 54,
        )
    }
}

@Composable
fun ResetButton(reset: () -> Unit) = TextButton(reset) {
    Text("Zurücksetzen", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline)
}

@Composable
private fun <T> Chips(title: String, options: Map<T, String>, chosen: Set<T>, change: (Set<T>) -> Unit) {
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
