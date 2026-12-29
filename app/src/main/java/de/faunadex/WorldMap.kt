package de.faunadex

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

private var land: List<Offset>? = null

private fun landPoints(context: Context) =
    land ?: points(context.assets.open("land.txt").bufferedReader().readLines()).also { land = it }

/** Centres of the set cells inside the cropped map. */
private fun points(grid: List<String>): List<Offset> = grid.drop(FIRST_ROW).take((MAP_HEIGHT / 4).toInt()).flatMapIndexed { y, row ->
    row.indices.filter { row[it] == '1' }.map { x -> Offset(x * 4f + 2, y * 4f + 2) }
}

@Composable
fun WorldMap(
    description: String,
    range: List<String>? = null,
    pins: List<Pair<Double, Double>> = emptyList(),
    onTap: ((lat: Double, lon: Double) -> Unit)? = null,
) {
    val context = LocalContext.current
    val ground = remember { landPoints(context) }
    val area = remember(range) { range?.let(::points).orEmpty() }
    var modifier = Modifier.fillMaxWidth().aspectRatio(MAP_WIDTH / MAP_HEIGHT).semantics { contentDescription = description }
    if (onTap != null) {
        modifier = modifier.pointerInput(onTap) {
            detectTapGestures {
                val (lat, lon) = fromMap(it.x * MAP_WIDTH / size.width, it.y * MAP_HEIGHT / size.height)
                onTap(lat, lon)
            }
        }
    }
    Canvas(modifier) {
        scale(size.width / MAP_WIDTH, Offset.Zero) {
            drawPoints(ground, PointMode.Points, LandColor, 3.2f, StrokeCap.Round)
            drawPoints(area, PointMode.Points, Orange, 3.8f, StrokeCap.Round)
            pins.forEach { pin ->
                val (x, y) = toMap(pin.first, pin.second)
                drawCircle(Color.White, 6f, Offset(x, y))
                drawCircle(Blue, 4f, Offset(x, y))
            }
        }
    }
}
