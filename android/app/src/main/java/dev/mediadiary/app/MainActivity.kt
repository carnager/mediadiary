package dev.mediadiary.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import java.util.Locale

class MediadiaryApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        Api.init(this)
    }

    // Images need the session as well.
    override fun newImageLoader() = ImageLoader.Builder(this).okHttpClient(Api.http).components { add(SvgDecoder.Factory()) }.crossfade(true).build()
}

class MainActivity : ComponentActivity() {
    private var language = ""

    // The language of the account can differ from the one of the device. Set
    // it here, as menus and dialogs take theirs from the activity.
    override fun attachBaseContext(base: Context) {
        language = Api.language
        val configuration = Configuration(base.resources.configuration)
        if (language.isNotEmpty() && configuration.locales[0].language != language) configuration.setLocale(Locale.forLanguageTag(language))
        super.attachBaseContext(base.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LaunchedEffect(Api.language) {
                if (Api.language == resources.configuration.locales[0].language || Api.language == language) return@LaunchedEffect
                // recreate() would keep the window, which then forgets that it is edge to edge.
                finish()
                startActivity(Intent(this@MainActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION))
            }
            val format = remember { Format(resources.configuration.locales[0], resources) }
            CompositionLocalProvider(LocalFormat provides format) {
                DiaryTheme(video = Api.me?.music == false) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { App() }
                }
            }
        }
    }
}
