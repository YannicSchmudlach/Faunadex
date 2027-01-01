package de.faunadex

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledIconButton
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Background = Color(0xFFEDF1EE)
val Ink = Color(0xFF14211B)
val Muted = Color(0xFF55635B)
val MutedDark = Color(0xFF3C4A42)
val Green = Color(0xFF1F4D3A)
val Yellow = Color(0xFFFFC61A)
val Line = Color(0xFFA9B7AF)
val Segment = Color(0xFFD9E1DC)
val UnseenTile = Color(0xFFDFE6E2)
val Locked = Color(0xFFDDE5E0)
val HeroSeen = Color(0xFFCFE3D6)
val HeroUnseen = Color(0xFFDDE3E0)
val Blue = Color(0xFF1D4ED8)
val Orange = Color(0xFFEA8A4E)
val LandColor = Color(0xFFCAD4CE)
val Danger = Color(0xFFB42318)
val Scrim = Ink.copy(alpha = 0.55f)
val Placeholder = Color(0xFFE6ECE8)
val RowLine = Color(0xFFE6ECE8)
val Selected = Color(0xFFDDEBE2)
val Dashed = Color(0xFF7C8B83)

val Body = FontFamily(
    Font(R.font.barlow_regular),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_italic, style = FontStyle.Italic),
)
val Condensed = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
)

fun heading(size: Int, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = Condensed, fontSize = size.sp, fontWeight = weight, lineHeight = (size * 1.15f).sp)

@Composable
fun FaunaTheme(content: @Composable () -> Unit) {
    val base = Typography()
    fun TextStyle.body() = copy(fontFamily = Body, letterSpacing = 0.sp)
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Green, onPrimary = Color.White, background = Background, onBackground = Ink,
            surface = Background, onSurface = Ink, onSurfaceVariant = Muted, outline = Line,
            primaryContainer = HeroSeen, onPrimaryContainer = Ink,
            secondaryContainer = HeroSeen, onSecondaryContainer = Ink,
            tertiaryContainer = Yellow, onTertiaryContainer = Ink,
            surfaceContainer = Background, surfaceContainerLow = Background,
            surfaceContainerHigh = Background, surfaceContainerHighest = Segment,
        ),
        typography = Typography(
            displayLarge = base.displayLarge.body(), headlineLarge = base.headlineLarge.body(),
            headlineMedium = base.headlineMedium.body(), headlineSmall = base.headlineSmall.body(),
            titleLarge = base.titleLarge.body(), titleMedium = base.titleMedium.body(),
            titleSmall = base.titleSmall.body(), bodyLarge = base.bodyLarge.body(),
            bodyMedium = base.bodyMedium.body(), bodySmall = base.bodySmall.body(),
            labelLarge = base.labelLarge.body(), labelMedium = base.labelMedium.body(),
            labelSmall = base.labelSmall.body(),
        ),
        content = content,
    )
}

/** For single words in narrow places: [size] sp, smaller when they do not fit. */
fun shrinking(size: Int) = TextAutoSize.StepBased(8.sp, size.sp, 0.5.sp)

/** The rarity word on its colour; [small] for the list, where it shrinks to fit the narrow tile. */
@Composable
fun RarityChip(rarity: Rarity, modifier: Modifier = Modifier, small: Boolean = false) {
    val color = when (rarity) {
        Rarity.COMMON -> Color(0xFFC3CBC6)
        Rarity.OCCASIONAL -> Color(0xFFA6E3AE)
        Rarity.RARE -> Blue
        // darker than Yellow, which marks buttons and seen animals
        Rarity.VERY_RARE -> Color(0xFFDDA11E)
    }
    Text(
        rarity.label,
        modifier.background(color, RoundedCornerShape(15.dp))
            .padding(horizontal = if (small) 7.dp else 11.dp, vertical = if (small) 2.dp else 4.dp),
        color = if (rarity == Rarity.RARE) Color.White else Ink, fontWeight = FontWeight.SemiBold, maxLines = 1,
        fontSize = if (small) 13.sp else 16.sp, lineHeight = if (small) 16.sp else 22.sp,
        autoSize = if (small) shrinking(13) else null,
    )
}

/** The mockup's buttons: 14dp corners, filled with [color] or outlined when null. */
@Composable
fun BigButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color? = Green,
    textColor: Color = if (color == Green || color == Danger) Color.White else Ink,
    height: Int = 50,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(14.dp)
    val label = @Composable {
        Text(text, fontSize = if (height > 50) 19.sp else 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
    if (color == null) {
        OutlinedButton(
            onClick, modifier.heightIn(min = height.dp), enabled, shape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = textColor),
            border = BorderStroke(1.5.dp, Line),
        ) { label() }
    } else {
        Button(
            onClick, modifier.heightIn(min = height.dp), enabled, shape,
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = textColor),
        ) { label() }
    }
}

@Composable
fun BackButton(onClick: () -> Unit, modifier: Modifier = Modifier, description: String = "Zurück") {
    FilledIconButton(
        onClick, modifier.size(48.dp), shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White, contentColor = Ink),
    ) { Icon(painterResource(R.drawable.ic_back), description) }
}

/** A screen's head line: round back button and title. */
@Composable
fun TitleBar(title: String, back: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        BackButton(back)
        Text(title, style = heading(34, FontWeight.Bold))
    }
}

@Composable
fun Glyph(icon: Int, size: Int = 24, tint: Color = Ink, description: String? = null) {
    Icon(painterResource(icon), description, Modifier.size(size.dp), tint)
}

/** The yellow and outlined buttons with a leading icon. */
@Composable
fun IconButtonBig(
    text: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color? = Yellow, height: Int = 58,
) {
    val shape = RoundedCornerShape(14.dp)
    val content: @Composable RowScope.() -> Unit = {
        Glyph(icon, 24)
        Spacer(Modifier.width(10.dp))
        Text(
            text, fontSize = if (height > 52) 19.sp else 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
        )
    }
    if (color == null) {
        OutlinedButton(
            onClick, modifier.heightIn(min = height.dp), shape = shape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink),
            border = BorderStroke(1.5.dp, Line), content = content,
        )
    } else {
        Button(
            onClick, modifier.heightIn(min = height.dp), shape = shape,
            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Ink), content = content,
        )
    }
}

/** One of the list's three ways to enter an animal: icon over a short word. */
@Composable
fun TileButton(text: String, icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Yellow) {
    val shape = RoundedCornerShape(22.dp)
    Button(
        onClick, modifier.heightIn(min = 70.dp).shadow(6.dp, shape), shape = shape,
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Ink), contentPadding = PaddingValues(6.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Glyph(icon, 27)
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, autoSize = shrinking(15))
        }
    }
}
