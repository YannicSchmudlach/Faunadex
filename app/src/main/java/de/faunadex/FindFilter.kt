package de.faunadex

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One drawn choice; [label] as written within a sentence. */
class Trait(val key: String, val label: String, val art: Int)

/** [word] stands before the choice in the chips ("Schnabel: lang") where the choice alone would not be clear. */
class Feature(val title: String, val word: String?, vararg val traits: Trait)

private val GROUP_TILES = listOf(
    Trait("s", "Säugetiere", R.drawable.trait_gruppe_saeuger), Trait("v", "Vögel", R.drawable.trait_gruppe_vogel),
    Trait("r", "Reptilien", R.drawable.trait_gruppe_reptil), Trait("a", "Amphibien", R.drawable.trait_gruppe_amphib),
    Trait("m", "Meerestiere", R.drawable.trait_gruppe_meer),
)

val COLOURS = linkedMapOf(
    "cG" to ("Grün" to Color(0xFF3F9A45)), "cY" to ("Gelb" to Color(0xFFF7CF2E)), "cR" to ("Rot" to Color(0xFFD0342C)),
    "cO" to ("Orange" to Color(0xFFEE7F22)), "cB" to ("Blau" to Color(0xFF2368C4)), "cN" to ("Braun" to Color(0xFF7A4E2D)),
    "cS" to ("Schwarz" to Color(0xFF1B1D1F)), "cW" to ("Weiß" to Color.White), "cA" to ("Grau" to Color(0xFF98A19E)),
)

private val WATER = Trait("ow", "Wasser", R.drawable.trait_ort_wasser)
private val GROUND = Trait("ob", "Boden", R.drawable.trait_ort_boden)
private val TREE = Trait("ot", "Baum", R.drawable.trait_ort_baum)
private val PLACE = Feature("Wo war es?", null, WATER, GROUND, TREE, Trait("ol", "Luft", R.drawable.trait_ort_luft))
private val PLACE_NO_AIR = Feature("Wo war es?", null, WATER, GROUND, TREE)
private val PENCIL = Trait("sb", "Bleistift", R.drawable.trait_wie_bleistift)
private val RULER = Trait("sl", "Lineal", R.drawable.trait_wie_lineal)

/** What can be told apart in each animal group; every choice matches at least one animal of Germany (see LookTest). */
val FEATURES: Map<String?, List<Feature>> = mapOf(
    null to listOf(PLACE),
    "v" to listOf(
        Feature(
            "So groß wie …", "Größe",
            Trait("s1", "Spatz", R.drawable.trait_wie_spatz), Trait("s2", "Amsel", R.drawable.trait_wie_amsel),
            Trait("s3", "Krähe", R.drawable.trait_wie_kraehe), Trait("s4", "Gans", R.drawable.trait_wie_gans),
        ),
        Feature(
            "Schnabel", "Schnabel",
            Trait("bd", "dick", R.drawable.trait_schnabel_dick), Trait("bs", "spitz", R.drawable.trait_schnabel_spitz),
            Trait("bl", "lang", R.drawable.trait_schnabel_lang), Trait("bk", "krumm", R.drawable.trait_schnabel_krumm),
            Trait("bf", "flach", R.drawable.trait_schnabel_flach),
        ),
        Feature(
            "Beine", "Beine",
            Trait("lk", "kurz", R.drawable.trait_beine_kurz), Trait("ll", "lang", R.drawable.trait_beine_lang),
            Trait("ls", "Schwimmfüße", R.drawable.trait_beine_schwimm),
        ),
        Feature(
            "Gefieder", "Gefieder",
            Trait("pe", "einfarbig", R.drawable.trait_gefieder_ein), Trait("pb", "mehrfarbig", R.drawable.trait_gefieder_bunt),
            Trait("pp", "gefleckt", R.drawable.trait_gefieder_punkt), Trait("ps", "gestreift", R.drawable.trait_gefieder_streif),
            Trait("ph", "mit Haube", R.drawable.trait_gefieder_haube),
        ),
        PLACE,
    ),
    "s" to listOf(
        Feature(
            "So groß wie …", "Größe",
            Trait("s1", "Maus", R.drawable.trait_wie_maus), Trait("s2", "Katze", R.drawable.trait_wie_katze),
            Trait("s3", "Reh", R.drawable.trait_wie_reh), Trait("s4", "Pferd", R.drawable.trait_wie_pferd),
        ),
        Feature(
            "Ohren", "Ohren",
            Trait("ek", "klein", R.drawable.trait_ohren_klein), Trait("es", "spitz", R.drawable.trait_ohren_spitz),
            Trait("el", "lang", R.drawable.trait_ohren_lang),
        ),
        Feature(
            "Schwanz", "Schwanz",
            Trait("tk", "kurz", R.drawable.trait_schwanz_kurz), Trait("td", "dünn", R.drawable.trait_schwanz_duenn),
            Trait("tb", "buschig", R.drawable.trait_schwanz_busch),
        ),
        Feature(
            "Fell", "Fell",
            Trait("pe", "einfarbig", R.drawable.trait_fell_ein), Trait("pp", "gefleckt", R.drawable.trait_fell_punkt),
            Trait("ps", "gestreift", R.drawable.trait_fell_streif),
        ),
        Feature(
            "Besonderes", null,
            Trait("xg", "Geweih", R.drawable.trait_extra_geweih), Trait("xs", "Stacheln", R.drawable.trait_extra_stacheln),
            Trait("xf", "Flügel", R.drawable.trait_extra_fluegel), Trait("xo", "Flossen", R.drawable.trait_extra_flossen),
        ),
        PLACE,
    ),
    "r" to listOf(
        Feature(
            "Körper", null,
            Trait("ks", "Schlange", R.drawable.trait_koerper_schlange), Trait("ke", "Eidechse", R.drawable.trait_gruppe_reptil),
            Trait("kt", "Schildkröte", R.drawable.trait_koerper_schildkroete),
        ),
        Feature("So lang wie …", "Länge", PENCIL, RULER, Trait("sz", "Besen", R.drawable.trait_wie_besen)),
        Feature(
            "Muster", "Muster",
            Trait("pe", "einfarbig", R.drawable.trait_muster_ein), Trait("pp", "gefleckt", R.drawable.trait_muster_punkt),
            Trait("ps", "gestreift", R.drawable.trait_muster_streif), Trait("pz", "Zickzack", R.drawable.trait_muster_zickzack),
        ),
        PLACE_NO_AIR,
    ),
    "a" to listOf( // no pattern: too often judged differently, and body and colour already leave only a few
        Feature(
            "Körper", null,
            Trait("kf", "Frosch", R.drawable.trait_gruppe_amphib), Trait("kk", "Kröte", R.drawable.trait_koerper_kroete),
            Trait("km", "Molch", R.drawable.trait_koerper_molch), Trait("ks", "Salamander", R.drawable.trait_koerper_salamander),
        ),
        Feature("So lang wie …", "Länge", Trait("sm", "Streichholz", R.drawable.trait_wie_streichholz), PENCIL, RULER),
        Feature(
            "Haut", "Haut",
            Trait("hg", "glatt", R.drawable.trait_haut_glatt), Trait("hw", "warzig", R.drawable.trait_haut_warzig),
        ),
        PLACE_NO_AIR,
    ),
)

/** What [species] looks like in words, feature to choices; empty outside Germany. */
fun traitWords(species: Species): List<Pair<String, String>> {
    val colours = "Farbe" to COLOURS.filterKeys { it in species.traits }.values.map { it.first }
    val others = (FEATURES[species.grp].orEmpty() - setOfNotNull(sizes(species.grp))).map { f ->
        (if (f.title == PLACE.title) "Wo" else f.title) to f.traits.filter { it.key in species.traits }.map { it.label }
    }
    return (listOf(colours) + others).filter { it.second.isNotEmpty() }
        .map { (title, words) -> title to words.joinToString().replaceFirstChar(Char::uppercase) }
}

/** The drawn sizes an animal of group [grp] can be compared with. */
fun sizes(grp: String): Feature? = FEATURES[grp]?.find { it.title.startsWith("So ") }

/** Filters for "Am Bild suchen"; [detailed] = the region's animals have traits, otherwise only the group can be chosen. */
@Composable
fun LookSheet(look: Look, hits: Int, detailed: Boolean, change: (Look) -> Unit, close: () -> Unit) {
    FilterFrame(hits, { change(Look(look.query)) }, close) {
        Tiles("Tiergruppe", GROUP_TILES, setOfNotNull(look.group)) { change(look.withGroup(it.takeIf { it != look.group })) }
        val features = FEATURES[look.group]
        if (features == null) Hint("Meerestiere kannst du bisher nicht genauer filtern.")
        else if (!detailed) Hint("Nach Farbe, Größe und mehr kannst du bisher nur in der Region Deutschland filtern.")
        else {
            if (look.group == null) Hint("Wähle eine Tiergruppe, dann kannst du genauer filtern, zum Beispiel nach Schnabel, Ohren oder Muster.")
            Section("Farbe") {
                COLOURS.entries.chunked(5).forEach { row ->
                    Row {
                        row.forEach { (key, c) -> Dot(c.first, c.second, key in look.traits, Modifier.weight(1f)) { change(look.toggle(key)) } }
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            features.forEach { f ->
                Tiles(f.title, f.traits.asList(), look.traits) { change(look.toggle(it)) }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(
    text, Modifier.fillMaxWidth().background(Locked, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
    color = MutedDark, fontSize = 15.sp, lineHeight = 21.sp,
)

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(title, Modifier.semantics { heading() }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun Tiles(title: String, traits: List<Trait>, chosen: Set<String>, toggle: (String) -> Unit) = Section(title) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        traits.forEach { t ->
            val on = t.key in chosen
            val shape = RoundedCornerShape(14.dp)
            Column(
                Modifier.weight(1f).heightIn(min = 94.dp).clip(shape).background(if (on) Selected else Color.White)
                    .border(if (on) BorderStroke(3.dp, Green) else BorderStroke(1.5.dp, Line), shape)
                    .toggleable(on, role = Role.Checkbox) { toggle(t.key) }.padding(horizontal = 4.dp, vertical = 7.dp),
                Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                Image(painterResource(t.art), null, Modifier.size(56.dp))
                Text(
                    t.label.replaceFirstChar(Char::uppercase), fontSize = 14.sp, maxLines = 1, autoSize = shrinking(14),
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun Dot(label: String, color: Color, on: Boolean, modifier: Modifier, toggle: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).toggleable(on, role = Role.Checkbox) { toggle() }.padding(vertical = 4.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(44.dp).border(3.dp, if (on) Green else Color.Transparent, CircleShape), Alignment.Center) {
            Box(Modifier.size(34.dp).background(color, CircleShape).border(1.dp, if (color == Color.White) Line else color, CircleShape), Alignment.Center) {
                val light = color == Color.White || color == COLOURS.getValue("cY").second
                if (on) Glyph(R.drawable.ic_check, 20, if (light) Ink else Color.White)
            }
        }
        Text(label, fontSize = 14.sp, maxLines = 1, autoSize = shrinking(14), fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
    }
}

/** The chosen filters above the pictures; a tap removes one. */
@Composable
fun LookChips(look: Look, change: (Look) -> Unit) {
    if (look.filters == 0) return
    FlowRow(Modifier.padding(bottom = 4.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        look.group?.let { Chip(GROUPS.getValue(it)) { change(look.withGroup(null)) } }
        COLOURS.forEach { (key, c) -> if (key in look.traits) Chip(c.first) { change(look.toggle(key)) } }
        FEATURES[look.group]?.forEach { f ->
            f.traits.forEach { t ->
                if (t.key in look.traits) Chip(if (f.word == null) t.label else "${f.word}: ${t.label}") { change(look.toggle(t.key)) }
            }
        }
    }
}

@Composable
private fun Chip(label: String, remove: () -> Unit) {
    Row(
        Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(Selected)
            .clickable(onClickLabel = "Entfernen", role = Role.Button, onClick = remove).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text("✕", color = MutedDark, fontSize = 16.sp)
    }
}
