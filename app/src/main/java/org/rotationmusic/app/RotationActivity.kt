package org.rotationmusic.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import okhttp3.Call
import okhttp3.OkHttpClient
import org.rotationmusic.app.core.AppIcon
import org.rotationmusic.app.core.Format
import org.rotationmusic.app.core.Session
import org.rotationmusic.app.kit.KitHost
import org.rotationmusic.app.kit.LocalPalette
import org.rotationmusic.app.kit.SystemBars
import org.rotationmusic.app.ui.LoginScreen
import org.rotationmusic.app.ui.MainScreen
import org.rotationmusic.app.ui.RecordMark
import org.rotationmusic.app.ui.RotationTheme
import org.rotationmusic.app.ui.ServerSetupScreen

class RotationActivity : ComponentActivity() {

    private lateinit var session: Session

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Format.words = this

        session = ViewModelProvider(this, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = Session(applicationContext) as T
        })[Session::class.java]

        val signedIn = session
        SingletonImageLoader.setSafe { context ->
            // Artwork comes from the same server, behind the same session.
            val bare = OkHttpClient()
            ImageLoader.Builder(context)
                .components { add(OkHttpNetworkFetcherFactory(callFactory = { Call.Factory { (signedIn.http ?: bare).newCall(it) } })) }
                .build()
        }

        setContent {
            // The colour is read here, so the whole tree redraws when Settings changes it.
            RotationTheme(accent = session.accent) {
                SystemBars(LocalPalette.current.dark)
                KitHost {
                    Box(Modifier.fillMaxSize().background(LocalPalette.current.page)) {
                        when (session.stage) {
                            Session.Stage.LOADING -> Box(Modifier.fillMaxSize(), Alignment.Center) { RecordMark(64.dp) }
                            Session.Stage.SERVER -> ServerSetupScreen(session)
                            Session.Stage.LOGIN -> LoginScreen(session)
                            Session.Stage.READY -> MainScreen(session)
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        session.stale()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) session.settings.icon?.let { AppIcon.wear(this, it) }
    }
}
