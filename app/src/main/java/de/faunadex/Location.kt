package de.faunadex

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

fun Context.granted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

fun hasLocationPermission(context: Context) = LOCATION_PERMISSIONS.any { context.granted(it) }

/** First fix from any usable provider within 12 s, else a recent last known one, else null. */
@SuppressLint("MissingPermission")
suspend fun currentLocation(context: Context): Location? {
    if (!hasLocationPermission(context)) return null
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val fine = context.granted(Manifest.permission.ACCESS_FINE_LOCATION)
    // Before Android 12 the GPS provider refuses approximate-only access.
    val providers = manager.getProviders(true).filter {
        it != LocationManager.PASSIVE_PROVIDER && (fine || Build.VERSION.SDK_INT >= 31 || it != LocationManager.GPS_PROVIDER)
    }
    val results = Channel<Location?>(Channel.UNLIMITED)
    val cancel = CancellationSignal()
    var asked = 0
    providers.forEach { provider ->
        runCatching {
            LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) {
                results.trySend(it)
            }
            asked++
        }
    }
    val fix = try {
        withTimeoutOrNull(12_000) {
            var found: Location? = null
            while (found == null && asked-- > 0) found = results.receive()
            found
        }
    } finally {
        cancel.cancel()
    }
    // a fix dated in the future (seen on the emulator) is not trustworthy either
    return fix ?: providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
        .filter { SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos in 0..120_000_000_000 }
        .maxByOrNull { it.elapsedRealtimeNanos }
}

private fun Address.label(): String? {
    val town = locality ?: subAdminArea ?: adminArea
    val parts = listOfNotNull(subLocality, town).distinct().ifEmpty { listOfNotNull(featureName) }
    val country = countryName.takeIf { countryCode != "DE" || parts.isEmpty() }
    return (parts + listOfNotNull(country)).distinct().joinToString(", ").ifEmpty { null }
}

/** null = no network or no geocoder; an empty list = nothing found. */
private suspend fun geocode(
    context: Context,
    modern: Geocoder.(Geocoder.GeocodeListener) -> Unit,
    legacy: Geocoder.() -> List<Address>?,
): List<Address>? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.GERMANY)
    return withTimeoutOrNull(10_000) {
        if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine { continuation ->
                runCatching {
                    geocoder.modern(object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) = continuation.resume(addresses)
                        override fun onError(errorMessage: String?) = continuation.resume(null)
                    })
                }.onFailure { continuation.resume(null) }
            }
        } else {
            withContext(Dispatchers.IO) { runCatching { geocoder.legacy() }.getOrNull() }
        }
    }
}

/** Name and country code ("" = none) of a position; null = cannot be looked up now. */
@Suppress("DEPRECATION")
suspend fun lookUp(context: Context, lat: Double, lon: Double): Pair<String?, String>? = geocode(
    context,
    { getFromLocation(lat, lon, 1, it) },
    { getFromLocation(lat, lon, 1) },
)?.let { found -> found.firstOrNull().let { it?.label() to it?.countryCode.orEmpty() } }

@Suppress("DEPRECATION")
suspend fun searchPlaces(context: Context, query: String): List<Place>? = geocode(
    context,
    { getFromLocationName(query, 5, it) },
    { getFromLocationName(query, 5) },
)?.filter { it.hasLatitude() && it.hasLongitude() }?.map { Place(it.latitude, it.longitude, it.label() ?: query) }?.distinctBy { it.name }

fun coordinates(lat: Double, lon: Double): String = String.format(Locale.GERMANY, "%.3f° %s, %.3f° %s",
    kotlin.math.abs(lat), if (lat < 0) "S" else "N", kotlin.math.abs(lon), if (lon < 0) "W" else "O")
