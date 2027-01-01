package de.faunadex

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.Collator
import java.util.Locale

private val card = RoundedCornerShape(14.dp)

/** A scrolling page below a back button and title. */
@Composable
private fun Page(title: String, back: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding()
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        TitleBar(title, back)
        content()
    }
}

@Composable
private fun LinkRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(card).background(Color.White)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        content()
        Glyph(R.drawable.ic_next, 20, Muted)
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

@Composable
private fun Hint(text: String) = Text(text, Modifier.padding(horizontal = 2.dp), color = Muted, fontSize = 15.sp, lineHeight = 21.sp)

@Composable
fun SettingsScreen(model: Model) {
    val name = regionName(model.region)
    Page("Einstellungen", model::back) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Welche Tiere?", style = heading(23))
            LinkRow({ model.open("region") }) {
                Glyph(R.drawable.ic_pin, 24, Green)
                // the name moves below its label instead of breaking inside a word at large font sizes
                FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label("Tiere aus", Modifier.padding(end = 12.dp))
                    Text(name, color = Muted, fontSize = 17.sp)
                }
            }
            Hint("Tiere, die du anderswo gesehen hast, bleiben immer unter „Gesehen“.")
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Bilder", style = heading(23))
            Column(Modifier.fillMaxWidth().background(Color.White, card).padding(horizontal = 14.dp, vertical = 6.dp)) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .toggleable(wifiOnly, role = Role.Switch, onValueChange = model::setWifiOnlySwitch),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Label("Nur im WLAN laden", Modifier.weight(1f))
                    Switch(wifiOnly, null)
                }
                val preload = model.preload
                val status = when {
                    model.counts.size > PRELOAD_LIMIT -> null
                    preload == null -> "Bilder werden geprüft …"
                    preload.done == preload.total -> "Alle Bilder für $name geladen"
                    else -> "${count(preload.done)} von ${count(preload.total)} Bildern geladen" +
                        if (onWifi) "" else ". Weiter geht es im WLAN."
                }
                if (status != null) {
                    HorizontalDivider(color = UnseenTile)
                    Row(
                        Modifier.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (preload != null && preload.done == preload.total) Glyph(R.drawable.ic_check, 22, Green)
                        Text(status, color = Green, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Hint(
                if (model.counts.size > PRELOAD_LIMIT) {
                    "Diese Region hat ${count(model.counts.size)} Arten. Ihre Bilder werden erst beim Ansehen geladen."
                } else {
                    "Die App lädt die Bilder deiner Region im WLAN vor. So siehst du sie draußen auch ohne Internet."
                },
            )
        }
        LinkRow({ model.open("sources") }) { Label("Quellen und Lizenzen", Modifier.weight(1f)) }
    }
}

private val SOURCES = listOf(
    Triple("iNaturalist", "Artenliste und Fotos; Urheber und Lizenz stehen beim jeweiligen Foto.", "https://www.inaturalist.org"),
    Triple("GBIF", "Verbreitungskarten.", "https://www.gbif.org"),
    Triple("WoRMS", "Welche Tiere im Meer leben, CC BY.", "https://www.marinespecies.org"),
    Triple("Wikipedia", "Beschreibungen, CC BY-SA. Grundlage für Steckbrief und „Wusstest du?“.", "https://de.wikipedia.org"),
    Triple("AVONET", "Größe, Schnabel und Beine der Vögel, CC BY 4.0.", "https://doi.org/10.6084/m9.figshare.16586228"),
    Triple("EltonTraits", "Größe der Säugetiere, CC0.", "https://doi.org/10.6084/m9.figshare.c.3306933"),
    Triple("BioCLIP", "Erkennung auf dem Gerät, MIT-Lizenz.", "https://github.com/Imageomics/bioclip"),
    Triple("BirdNET+ V3.0", "Erkennung der Vogelstimmen auf dem Gerät, Apache-Lizenz 2.0.", "https://zenodo.org/records/24362980"),
    Triple("Barlow", "Schrift, SIL Open Font License (OFL).", "https://github.com/jpt/barlow"),
    Triple("ONNX Runtime", "Ausführung der Erkennung, MIT-Lizenz.", "https://github.com/microsoft/onnxruntime"),
    Triple("Coil", "Laden der Bilder, Apache-Lizenz 2.0.", "https://github.com/coil-kt/coil"),
    Triple("OkHttp", "Netzwerkzugriff für die Bilder, Apache-Lizenz 2.0.", "https://github.com/square/okhttp"),
)

@Composable
fun SourcesScreen(model: Model) {
    val uri = LocalUriHandler.current
    Page("Quellen und Lizenzen", model::back) {
        SOURCES.forEach { (name, text, url) ->
            Column(
                Modifier.fillMaxWidth().clip(card).background(Color.White)
                    .clickable(onClickLabel = "Webseite öffnen") { runCatching { uri.openUri(url) } }.padding(14.dp),
            ) {
                Label(name)
                Text(text, color = MutedDark, fontSize = 15.sp)
                Text("Webseite", color = Muted, fontSize = 13.sp, textDecoration = TextDecoration.Underline)
            }
        }
    }
}

private val AREAS = listOf("world", "eu", "af", "as", "na", "sa", "au", "an")

@Composable
fun RegionScreen(model: Model) {
    var query by rememberSaveable { mutableStateOf("") }
    val collator = remember { Collator.getInstance(Locale.GERMANY) }
    val countries = remember(model.regions) {
        model.regions.filter { it.length == 2 && it == it.uppercase(Locale.ROOT) }.map { it to regionName(it) }
            .sortedWith { a, b -> collator.compare(a.second, b.second) }
    }
    val areas = remember(model.regions) { AREAS.filter { it in model.regions }.map { it to regionName(it) } }
    val q = searchText(query.trim())
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            TitleBar("Tiere aus", model::back)
            SearchField("Land suchen", query, { query = it }, Modifier.fillMaxWidth())
        }
        // While searching only the matches; otherwise the current choice stands first, where it is seen at once.
        val current = if (q.isEmpty()) (areas + countries).filter { it.first == model.region } else emptyList()
        // "USA" and "Großbritannien" are also found by their official names
        val sections = listOf(null to current, "Größere Gebiete" to areas, "Länder" to countries).map { (title, all) ->
            title to if (title == null) all else all.filter {
                it !in current && (q in searchText(it.second) || it.first == "US" && q in "vereinigtestaaten" ||
                    it.first == "GB" && q in "vereinigteskönigreich")
            }
        }.filter { it.second.isNotEmpty() }
        LazyColumn(contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 28.dp)) {
            if (sections.isEmpty() && model.regions.isNotEmpty()) item("none") {
                Text("Kein Land gefunden.", color = Muted, fontSize = 17.sp)
            }
            sections.forEach { (title, shown) ->
                if (title != null) item(title) { Text(title, Modifier.padding(top = 6.dp, bottom = 8.dp), style = heading(23)) }
                itemsIndexed(shown, key = { _, it -> it.first }) { i, (code, name) ->
                    val on = code == model.region
                    val top = if (i == 0) 14.dp else 0.dp
                    val bottom = if (i == shown.lastIndex) 14.dp else 0.dp
                    Column(Modifier.clip(RoundedCornerShape(top, top, bottom, bottom)).background(if (on) Selected else Color.White)) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 50.dp).selectable(on) { model.chooseRegion(code) }
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                name, Modifier.weight(1f), fontSize = 17.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            if (on) Glyph(R.drawable.ic_check, 22, Green, "ausgewählt")
                        }
                        if (i != shown.lastIndex) HorizontalDivider(color = RowLine)
                    }
                }
                item { Spacer(Modifier.height(14.dp)) }
            }
        }
    }
}
