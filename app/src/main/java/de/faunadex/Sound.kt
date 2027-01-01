package de.faunadex

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10

/** What the bird model listens to; recordings are kept the same way. */
const val RATE = 32000
const val MAX_SECONDS = 30

/** Loudness values per second while recording. */
const val STEPS = 10

/** One running recording. */
class Recording {
    var levels by mutableStateOf(emptyList<Float>())
        private set

    @Volatile
    private var stopped = false

    fun stop() {
        stopped = true
    }

    /** Blocks until [stop] or the time limit. Null when the microphone cannot be used. */
    @SuppressLint("MissingPermission") // asked for before
    fun run(): ShortArray? {
        // VOICE_RECOGNITION: the one source without noise suppression, which would remove the bird
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
            maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 2 * RATE),
        )
        try {
            if (recorder.state != AudioRecord.STATE_INITIALIZED) return null
            recorder.startRecording()
            val samples = ShortArray(RATE * MAX_SECONDS)
            var size = 0
            while (!stopped && size < samples.size) {
                val read = recorder.read(samples, size, RATE / STEPS)
                if (read <= 0) return null
                levels = levels + loudness(samples, size, read)
                size += read
            }
            return samples.copyOf(size)
        } catch (e: IllegalStateException) {
            return null
        } finally {
            recorder.release()
        }
    }
}

/** The loudest sample of a part, from 0 (60 dB below the maximum) to 1. */
fun loudness(samples: ShortArray, from: Int, count: Int): Float {
    val peak = (from until minOf(from + count, samples.size)).maxOfOrNull { abs(samples[it].toInt()) } ?: 0
    return if (peak == 0) 0f else (1 + log10(peak / 32768f) / 3).coerceIn(0f, 1f)
}

// shortcut: uncompressed, about 2 MB for 30 s; AAC once recordings fill up phones
private const val HEADER = 44

fun writeWav(file: File, samples: ShortArray): Boolean = try {
    val size = 2 * samples.size
    val data = ByteBuffer.allocate(HEADER + size).order(ByteOrder.LITTLE_ENDIAN)
    data.put("RIFF".toByteArray()).putInt(HEADER - 8 + size).put("WAVEfmt ".toByteArray())
        .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(2 * RATE).putShort(2).putShort(16)
        .put("data".toByteArray()).putInt(size)
    samples.forEach(data::putShort)
    file.writeBytes(data.array())
    true
} catch (e: IOException) {
    file.delete()
    false
}

/** Only for files from [writeWav]. */
fun readWav(file: File): ShortArray {
    val data = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).position(HEADER) as ByteBuffer
    return ShortArray(data.remaining() / 2) { data.getShort() }
}

// As measured: 3 s windows, a new one every 1.5 s, four at a time.
private const val WINDOW = 3 * RATE
private const val HOP = WINDOW / 2
private const val BATCH = 4

/** Below this nothing was heard that is worth suggesting. */
private const val HEARD = 0.1f

/** Where the windows begin; the last one reaches over the end. */
internal fun windows(size: Int): List<Int> = (0 until maxOf(1, size - WINDOW + HOP) step HOP).toList()

/**
 * BirdNET+ on the device; the assets come from tools/build_sound.py. Like [Recognizer.recognize].
 * The model is small enough to be loaded for every recording.
 */
fun recognizeBird(context: Context, samples: ShortArray, counts: Map<Int, Int>): List<Match> {
    val labels = ByteBuffer.wrap(context.assets.open("birdnet-labels.bin").use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
    val ids = IntArray(labels.remaining() / 4) { labels.getInt() }
    // on pure silence, e.g. from a blocked microphone, the model makes birds up
    val starts = windows(samples.size).filter { loudness(samples, it, WINDOW) > 0 }
    val scores = openModel(context, "birdnet.onnx").use { session ->
        starts.chunked(BATCH).flatMap { part ->
            val input = ByteBuffer.allocateDirect(part.size * WINDOW * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
            part.forEachIndexed { i, start ->
                for (k in start until minOf(start + WINDOW, samples.size)) input.put(i * WINDOW + k - start, samples[k] / 32768f)
            }
            OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), input, longArrayOf(part.size.toLong(), WINDOW.toLong())).use { tensor ->
                session.run(mapOf("input" to tensor), setOf("predictions")).use { result ->
                    @Suppress("UNCHECKED_CAST")
                    (result[0].value as Array<FloatArray>).asList()
                }
            }
        }
    }
    return rankBirds(scores, ids, counts)
}

/** The region's best three by their highest score in any window; [ids] 0 = not a bird. */
internal fun rankBirds(scores: List<FloatArray>, ids: IntArray, counts: Map<Int, Int>): List<Match> =
    ids.indices.filter { ids[it] != 0 && ids[it] in counts }
        .map { i -> Match(ids[i], scores.maxOfOrNull { it[i] } ?: 0f) }
        .sortedByDescending { it.confidence }.take(3)
        .takeIf { it.isNotEmpty() && it[0].confidence >= HEARD }.orEmpty()
