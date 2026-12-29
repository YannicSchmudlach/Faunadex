package de.faunadex

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
