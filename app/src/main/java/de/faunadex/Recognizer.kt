package de.faunadex

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sqrt

class Match(val speciesId: Int, val confidence: Float)

/** BioCLIP on the device; the assets come from tools/build_recognition.py. */
class Recognizer(context: Context) {
    private val app = context.applicationContext

    /** counts: species id -> observations in the chosen region. Best first, at most 3; empty if nothing fits. Call off the main thread. */
    fun recognize(photo: Bitmap, counts: Map<Int, Int>): List<Match> = lock.withLock {
        val engine = engine ?: load(app).also { engine = it }
        rank(engine.embed(photo), engine.ids, engine.vectors, counts)
    }

    private class Engine(val session: OrtSession, val ids: IntArray, val vectors: ByteArray) {
        /** Mean of the whole photo and its middle 60 %, both as centre squares. */
        fun embed(photo: Bitmap): FloatArray {
            val bitmap = if (photo.config == Bitmap.Config.HARDWARE) photo.copy(Bitmap.Config.ARGB_8888, false) else photo
            val input = ByteBuffer.allocateDirect(2 * 3 * SIZE * SIZE * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            preprocess(bitmap, 0, 0, bitmap.width, bitmap.height, input, 0)
            val zoom = max(1, (min(bitmap.width, bitmap.height) * 0.6).toInt())
            preprocess(bitmap, (bitmap.width - zoom) / 2, (bitmap.height - zoom) / 2, zoom, zoom, input, 3 * SIZE * SIZE)
            val shape = longArrayOf(2, 3, SIZE.toLong(), SIZE.toLong())
            val output = OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), input, shape).use { tensor ->
                session.run(mapOf("x" to tensor)).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    (result[0].value as Array<FloatArray>)
                }
            }
            val sum = FloatArray(output[0].size) { output[0][it] + output[1][it] }
            val length = sqrt(sum.fold(0f) { total, v -> total + v * v })
            return FloatArray(sum.size) { sum[it] / length }
        }
    }

    private companion object {
        val lock = ReentrantLock()
        var engine: Engine? = null
        var watching = false

        fun load(app: Context): Engine {
            val labels = app.assets.open("bioclip-labels.bin").use { it.readBytes() }
            val header = ByteBuffer.wrap(labels).order(ByteOrder.LITTLE_ENDIAN)
            val count = header.getInt()
            val dim = header.getInt()
            val ids = IntArray(count) { header.getInt() }
            val vectors = labels.copyOfRange(header.position(), header.position() + count * dim)
            // Mapped straight from the APK (stored uncompressed): no copy on disk or heap, and updates are picked up.
            val session = app.assets.openFd("bioclip.onnx").use { fd ->
                FileInputStream(fd.fileDescriptor).use { stream ->
                    val model = stream.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length)
                    OrtSession.SessionOptions().use { options ->
                        options.setIntraOpNumThreads(min(4, Runtime.getRuntime().availableProcessors()))
                        OrtEnvironment.getEnvironment().createSession(model, options)
                    }
                }
            }
            if (!watching) {
                app.registerComponentCallbacks(Release)
                watching = true
            }
            return Engine(session, ids, vectors)
        }
    }

    /** Frees the model (some 350 MB) once the app is hidden, e.g. behind the camera; the next photo loads it again. */
    private object Release : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            // Never block the main thread: if a photo is being recognised right now, keep the model.
            if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN && lock.tryLock()) {
                try {
                    engine?.session?.close()
                    engine = null
                } finally {
                    lock.unlock()
                }
            }
        }

        override fun onConfigurationChanged(newConfig: Configuration) = Unit

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() = Unit
    }
}

/**
 * Scores as measured in the accuracy test: cosine similarity x 100, plus 0.6 x ln(count / highest count),
 * softmax over the region's species and the reject labels (id 0). vectors: ids.size x image.size int8.
 */
internal fun rank(image: FloatArray, ids: IntArray, vectors: ByteArray, counts: Map<Int, Int>): List<Match> {
    val highest = counts.values.maxOrNull() ?: return emptyList()
    val scores = DoubleArray(ids.size) { Double.NEGATIVE_INFINITY }
    for (i in ids.indices) {
        val prior = if (ids[i] == 0) 0.0 else 0.6 * ln((counts[ids[i]] ?: continue).toDouble() / highest)
        var dot = 0f
        var square = 0
        val start = i * image.size
        for (j in image.indices) {
            val v = vectors[start + j].toInt()
            dot += image[j] * v
            square += v * v
        }
        scores[i] = 100.0 * dot / sqrt(square.toDouble()) + prior
    }
    val top = scores.maxOrNull() ?: return emptyList()
    var species = 0.0
    var reject = 0.0
    for (i in ids.indices) {
        scores[i] = exp(scores[i] - top)
        if (ids[i] == 0) reject += scores[i] else species += scores[i]
    }
    if (!(species > reject)) return emptyList()
    return ids.indices.filter { ids[it] != 0 && scores[it] > 0 }.sortedByDescending { scores[it] }.take(3)
        .map { Match(ids[it], (scores[it] / (species + reject)).toFloat()) }
}

private const val SIZE = 224
private val MEAN = floatArrayOf(0.48145466f, 0.4578275f, 0.40821073f)
private val STD = floatArrayOf(0.26862954f, 0.26130258f, 0.27577711f)

private class Taps(val first: Int, val weights: FloatArray)

/** Pillow's antialiased bicubic filter for output pixels from..from+SIZE of an axis resized from `source` to `target`. */
private fun taps(source: Int, target: Int, from: Int): Array<Taps> {
    val scale = source.toDouble() / target
    val stretch = max(scale, 1.0)
    return Array(SIZE) { i ->
        val center = (from + i + 0.5) * scale
        val first = max(0, (center - 2 * stretch + 0.5).toInt())
        val end = min(source, ceil(center + 2 * stretch - 0.5).toInt())
        val weights = DoubleArray(end - first) {
            val x = abs((first + it - center + 0.5) / stretch)
            when {
                x < 1 -> (1.5 * x - 2.5) * x * x + 1
                x < 2 -> (((x - 5) * x + 8) * x - 4) * -0.5
                else -> 0.0
            }
        }
        val total = weights.sum()
        Taps(first, FloatArray(weights.size) { (weights[it] / total).toFloat() })
    }
}

/** Like the accuracy test: shortest side of the rectangle to SIZE, centre square, normalised, channels first. */
private fun preprocess(photo: Bitmap, left: Int, top: Int, width: Int, height: Int, out: FloatBuffer, offset: Int) {
    val ratio = SIZE.toDouble() / min(width, height)
    val newWidth = max(SIZE, round(width * ratio).toInt())
    val newHeight = max(SIZE, round(height * ratio).toInt())
    val columns = taps(width, newWidth, (newWidth - SIZE) / 2)
    val rows = taps(height, newHeight, (newHeight - SIZE) / 2)
    val firstRow = rows.first().first
    val rowCount = rows.last().first + rows.last().weights.size - firstRow
    // horizontal pass, one source row at a time
    val line = IntArray(width)
    val narrow = IntArray(rowCount * SIZE)
    for (y in 0 until rowCount) {
        photo.getPixels(line, 0, width, left, top + firstRow + y, width, 1)
        for (x in 0 until SIZE) {
            val tap = columns[x]
            narrow[y * SIZE + x] = mix(tap.weights) { line[tap.first + it] }
        }
    }
    // vertical pass
    for (y in 0 until SIZE) {
        val tap = rows[y]
        for (x in 0 until SIZE) {
            val pixel = mix(tap.weights) { narrow[(tap.first - firstRow + it) * SIZE + x] }
            for (c in 0 until 3) {
                val value = (pixel shr (16 - 8 * c)) and 255
                out.put(offset + (c * SIZE + y) * SIZE + x, (value / 255f - MEAN[c]) / STD[c])
            }
        }
    }
}

/** Weighted sum of RGB pixels, rounded and clipped per channel like Pillow does between its passes. */
private inline fun mix(weights: FloatArray, pixel: (Int) -> Int): Int {
    var r = 0f
    var g = 0f
    var b = 0f
    for (i in weights.indices) {
        val p = pixel(i)
        r += weights[i] * ((p shr 16) and 255)
        g += weights[i] * ((p shr 8) and 255)
        b += weights[i] * (p and 255)
    }
    return (clip(r) shl 16) or (clip(g) shl 8) or clip(b)
}

private fun clip(v: Float) = (v + 0.5f).toInt().coerceIn(0, 255)
