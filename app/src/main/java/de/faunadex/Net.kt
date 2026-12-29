package de.faunadex

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

const val USER_AGENT = "Faunadex/2.0"

private const val PREFS = "faunadex"
fun Context.prefs(): SharedPreferences = getSharedPreferences(PREFS, Context.MODE_PRIVATE)

/** The switch "Nur im WLAN laden" and the current network, observable by the UI. */
var wifiOnly by mutableStateOf(true)
var onWifi by mutableStateOf(false)
    private set
val imagesAllowed get() = !wifiOnly || onWifi

private fun NetworkCapabilities?.isWifi() =
    this != null && (hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))

/** Asked right before every picture request, so a request can never slip onto mobile data. */
fun mayLoadImages(context: Context): Boolean {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    return !wifiOnly || manager.getNetworkCapabilities(manager.activeNetwork).isWifi()
}

fun watchNetwork(context: Context) {
    wifiOnly = context.prefs().getBoolean("wifiOnly", true)
    context.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
        object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                onWifi = capabilities.isWifi()
            }

            override fun onLost(network: Network) {
                onWifi = false
            }
        },
    )
}

data class Article(val text: String, val url: String)

/** Body of a successful response (empty for 204), null for 404; anything else throws and is not cached. */
private fun fetch(url: String): ByteArray? {
    val connection = URL(url).openConnection() as HttpURLConnection
    connection.setRequestProperty("User-Agent", USER_AGENT)
    connection.connectTimeout = 15_000
    connection.readTimeout = 20_000
    try {
        return when (val code = connection.responseCode) {
            200, 204 -> connection.inputStream.use { it.readBytes() }
            404 -> null
            else -> throw IOException("HTTP $code")
        }
    } finally {
        connection.disconnect()
    }
}

/** Reads the saved answer or loads and saves it. An empty file means "the source has nothing". */
private suspend fun cached(context: Context, dir: String, id: Int, load: () -> String): String =
    withContext(Dispatchers.IO) {
        val file = File(context.noBackupFilesDir, "$dir/$id")
        if (file.exists()) return@withContext file.readText()
        val result = load()
        file.parentFile!!.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(result)
        tmp.renameTo(file)
        result
    }

private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

suspend fun loadArticle(context: Context, species: Species): Article? {
    val saved = cached(context, "wiki", species.id) {
        val body = fetch("https://de.wikipedia.org/api/rest_v1/page/summary/${encode(species.sci.replace(' ', '_'))}")
        val json = body?.let { JSONObject(String(it)) }
        if (json == null || json.optString("type") != "standard" || json.optString("extract").isBlank()) {
            ""
        } else {
            val url = json.getJSONObject("content_urls").getJSONObject("desktop").getString("page")
            "$url\n${json.getString("extract")}"
        }
    }
    return if (saved.isEmpty()) null else Article(saved.substringAfter('\n'), saved.substringBefore('\n'))
}

/** Range grid (see [toGrid]), or null when GBIF does not know the species or has no observations. */
suspend fun loadRange(context: Context, species: Species): List<String>? {
    val saved = cached(context, "map", species.id) {
        val match = JSONObject(
            String(fetch("https://api.gbif.org/v1/species/match?kingdom=Animalia&name=${encode(species.sci)}")!!),
        )
        val key = match.optInt("acceptedUsageKey", match.optInt("usageKey"))
        // A match on genus or higher would draw the range of other species.
        if (key == 0 || match.optString("matchType") in listOf("NONE", "HIGHERRANK")) return@cached ""
        val counts = IntArray(COLS * ROWS)
        for (x in 0..1) {
            val png = fetch(
                "https://api.gbif.org/v2/map/occurrence/density/0/$x/0@1x.png?srs=EPSG:4326" +
                    "&taxonKey=$key&style=classic.point&basisOfRecord=HUMAN_OBSERVATION",
            )
            if (png == null || png.isEmpty()) continue
            val bitmap = BitmapFactory.decodeByteArray(png, 0, png.size) ?: throw IOException("broken tile")
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            countTile(pixels, bitmap.width, bitmap.height, x, counts)
        }
        val grid = toGrid(counts)
        if (grid.any { '1' in it }) grid.joinToString("\n") else ""
    }
    return if (saved.isEmpty()) null else saved.lines()
}
