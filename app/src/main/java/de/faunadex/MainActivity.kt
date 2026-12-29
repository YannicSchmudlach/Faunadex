package de.faunadex

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.util.Locale

class FaunadexApp : Application(), SingletonImageLoader.Factory {
    override fun newImageLoader(context: coil3.PlatformContext): ImageLoader {
        val client = OkHttpClient.Builder()
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = 4 })
            .addInterceptor { it.proceed(it.request().newBuilder().header("User-Agent", USER_AGENT).build()) }
            .build()
        return ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            // noBackupFilesDir: the system does not clear it like the cache, and it stays out of the backup
            .diskCache { DiskCache.Builder().directory(noBackupFilesDir.resolve("images").toOkioPath()).maxSizeBytes(500L shl 20).build() }
            .build()
    }
}

class MainActivity : ComponentActivity() {
    // The app is German only; this also covers the Material date and time pickers.
    override fun attachBaseContext(base: Context) {
        val german = Configuration(base.resources.configuration).apply { setLocale(Locale.GERMANY) }
        super.attachBaseContext(base.createConfigurationContext(german))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        val navScrim = 0xE6EDF1EE.toInt() // keeps 3-button navigation readable over the list
        enableEdgeToEdge(bars, SystemBarStyle.light(navScrim, navScrim))
        setContent {
            FaunaTheme {
                Surface(Modifier.fillMaxSize()) {
                    val model: Model = viewModel()
                    val species = model.species
                    val selected = species?.get(model.selected)
                    when {
                        species == null -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        selected == null -> ListScreen(model)
                        else -> {
                            BackHandler { model.select(null) }
                            key(selected.id) { DetailScreen(model, selected) }
                        }
                    }
                }
            }
        }
    }
}
