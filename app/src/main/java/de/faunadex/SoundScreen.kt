package de.faunadex

import android.app.Activity
import android.media.MediaPlayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val Idle = Color(0xFF5C8472)

private fun clock(seconds: Int) = "%d:%02d".format(seconds / 60, seconds % 60)

/** White status bar icons while a dark green area is behind them. */
@Composable
fun LightStatusIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.isAppearanceLightStatusBars = false
        onDispose { bars?.isAppearanceLightStatusBars = true }
    }
}

/** One upright bar per level (0..1), a dot for null. */
@Composable
private fun Bars(levels: List<Float?>, color: Color, width: Dp, modifier: Modifier) = Canvas(modifier) {
    val step = size.width / levels.size
    levels.forEachIndexed { i, level ->
        val x = (i + 0.5f) * step
        val half = (level ?: 0f) * (size.height - width.toPx()) / 2
        drawLine(
            if (level == null) Idle else color, Offset(x, center.y - half), Offset(x, center.y + half + 0.1f),
            width.toPx(), StrokeCap.Round,
        )
    }
}

@Composable
fun RecordScreen(model: Model, recording: Recording) {
    LightStatusIcons()
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val levels = recording.levels
    val seconds = levels.size / STEPS
    Column(Modifier.fillMaxSize().background(Green).safeDrawingPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 22.dp)) {
        BackButton(model::back, description = "Abbrechen")
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(28.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Text("Ich höre zu …", color = Color.White, style = heading(36, FontWeight.Bold))
            val seen = levels.chunked(STEPS) { it.max() }
            Bars(List(MAX_SECONDS) { seen.getOrNull(it) }, Yellow, 5.dp, Modifier.fillMaxWidth().height(150.dp))
            Text(clock(seconds), color = Color.White, style = heading(64, FontWeight.Bold))
            Text(
                "Halte das Handy ruhig in Richtung des Vogels. Nach $MAX_SECONDS Sekunden ist automatisch Schluss.",
                Modifier.widthIn(max = 300.dp), color = HeroSeen, fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center,
            )
        }
        IconButtonBig("Fertig", R.drawable.ic_stop, model::finishRecording, Modifier.fillMaxWidth())
    }
}

/** Plays one recording. */
@Composable
fun Player(file: File, modifier: Modifier = Modifier) {
    // loudness and length; null while reading
    val sound by produceState<Pair<List<Float>, Int>?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val samples = readWav(file)
                val part = (samples.size / 32).coerceAtLeast(1)
                List(32) { loudness(samples, it * part, part) } to samples.size / RATE
            }.getOrNull()
        }
    }
    var playing by remember(file) { mutableStateOf(false) }
    val player = remember(file) { MediaPlayer() }
    val ready = remember(file) {
        runCatching {
            player.setDataSource(file.path)
            player.prepare()
            player.setOnCompletionListener { playing = false }
        }.isSuccess
    }
    DisposableEffect(player) { onDispose { player.release() } }
    fun play(on: Boolean) {
        if (!ready) return
        if (on) player.start() else if (playing) player.pause()
        playing = on
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { play(false) }
    Row(
        modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(14.dp)).padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        FilledIconButton(
            { play(!playing) }, Modifier.size(48.dp), ready, CircleShape,
            IconButtonDefaults.filledIconButtonColors(containerColor = Green, contentColor = Color.White),
        ) { Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play), if (playing) "Anhalten" else "Aufnahme abspielen") }
        Bars(sound?.first ?: List(32) { 0f }, Green, 3.dp, Modifier.weight(1f).height(44.dp))
        Text(sound?.second?.let(::clock).orEmpty(), color = Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
