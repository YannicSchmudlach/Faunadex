package de.faunadex

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.IOException
import java.util.Locale

class FaunadexApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        watchNetwork(this)
    }

    // Coil only loads species photos over the network, so this client is where "only Wi-Fi" is enforced.
    override fun newImageLoader(context: coil3.PlatformContext): ImageLoader {
        val client = OkHttpClient.Builder()
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 4 })
            .addInterceptor {
                if (!mayLoadImages(this)) throw IOException("no Wi-Fi")
                it.proceed(it.request().newBuilder().header("User-Agent", USER_AGENT).build())
            }
            .build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            // noBackupFilesDir: the system does not clear it like the cache, and it stays out of the backup.
            // Large enough that the preloaded pictures of several regions are not evicted.
            .diskCache { DiskCache.Builder().directory(noBackupFilesDir.resolve("images").toOkioPath()).maxSizeBytes(1L shl 30).build() }
            .build()
    }
}

/** What needs the activity: camera, microphone, photo picker and permission dialogs. */
interface Actions {
    /** Takes a photo for recognition, or with [addTo] for an existing sighting. */
    fun camera(addTo: Long? = null)

    /** Records a bird for recognition. */
    fun record()

    /** Gallery photo for the sighting whose sheet is open. */
    fun pick()
    fun mark(speciesId: Int)
}

class MainActivity : ComponentActivity(), Actions {
    private val model: Model by viewModels()

    // Registered as fields so that results still arrive after process death.
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { model.captured(it) }
    private val pickPicture = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { model.pickedPhoto(it) }
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val (what, value) = model.asked?.split(':') ?: return@registerForActivityResult
        model.asked = null
        if (what == "camera") startCamera(value.toLong().takeIf { it != 0L })
        else if (what == "record") {
            if (granted(Manifest.permission.RECORD_AUDIO)) model.record()
            else model.toast("Dafür braucht der Faunadex das Mikrofon. Erlaube es in den Android-Einstellungen unter Apps.")
        } else if (hasLocationPermission(this)) model.locate(value.toLong())
    }

    override fun camera(addTo: Long?) {
        val missing = buildList {
            if (addTo == null && !hasLocationPermission(this@MainActivity)) addAll(LOCATION_PERMISSIONS)
            val write = Manifest.permission.WRITE_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT <= 28 &&
                !granted(write)
            ) add(write)
        }
        if (missing.isEmpty()) return startCamera(addTo)
        model.asked = "camera:${addTo ?: 0}"
        permissions.launch(missing.toTypedArray())
    }

    private fun startCamera(addTo: Long?) {
        val uri = FileProvider.getUriForFile(this, "$packageName.files", model.newCapture(addTo))
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            model.captured(false)
            model.toast("Keine Kamera-App gefunden.")
        }
    }

    override fun record() {
        val microphone = Manifest.permission.RECORD_AUDIO
        if (granted(microphone)) return model.record()
        model.asked = "record:0"
        permissions.launch(if (hasLocationPermission(this)) arrayOf(microphone) else LOCATION_PERMISSIONS + microphone)
    }

    // In the background the microphone only delivers silence.
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) model.recording?.stop()
    }

    override fun pick() = pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    override fun mark(speciesId: Int) {
        val id = model.mark(speciesId) ?: return
        if (hasLocationPermission(this)) model.locate(id)
        else {
            model.asked = "mark:$id"
            permissions.launch(LOCATION_PERMISSIONS)
        }
    }

    // The app is German only; this also covers the Material date and time pickers.
    override fun attachBaseContext(base: Context) {
        val german = Configuration(base.resources.configuration).apply { setLocale(Locale.GERMANY) }
        super.attachBaseContext(base.createConfigurationContext(german))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model.resume(fresh = savedInstanceState == null)
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        val navScrim = 0xE6EDF1EE.toInt() // keeps 3-button navigation readable over the list
        enableEdgeToEdge(bars, SystemBarStyle.light(navScrim, navScrim))
        setContent {
            FaunaTheme {
                Surface(Modifier.fillMaxSize()) {
                    val lifecycle = LocalLifecycleOwner.current.lifecycle
                    LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { model.preloadPictures() } }
                    val species = model.species
                    val screen = model.stack.lastOrNull()
                    BackHandler(screen != null) { model.back() }
                    val looked = screen?.substringAfter("look:", "")?.toIntOrNull()?.let { species?.get(it) }
                    val selected = screen?.substringAfter("detail:", "")?.toIntOrNull()?.let { species?.get(it) }
                    when {
                        species == null -> Box(contentAlignment = Alignment.Center) {
                            if (!model.loadFailed) CircularProgressIndicator()
                            else Text(
                                "Die Daten der App konnten nicht geladen werden. Ist der Speicher voll? " +
                                    "Gib etwas Platz frei.",
                                Modifier.padding(32.dp), textAlign = TextAlign.Center, fontSize = 17.sp,
                            )
                        }
                        selected != null -> key(selected.id) { DetailScreen(model, selected, this) }
                        looked != null -> LookScreen(model, looked, this)
                        screen == "find" -> FindScreen(model)
                        screen == "badges" -> BadgeScreen(model)
                        screen == "settings" -> SettingsScreen(model)
                        screen == "region" -> RegionScreen(model)
                        screen == "sources" -> SourcesScreen(model)
                        screen == "record" && model.recording != null -> RecordScreen(model, model.recording!!)
                        screen == "shot" && model.shot != null -> ShotScreen(model, this)
                        screen == "choose" && model.shot != null -> ChooseScreen(model)
                        else -> ListScreen(model, this)
                    }
                }
            }
        }
    }
}
