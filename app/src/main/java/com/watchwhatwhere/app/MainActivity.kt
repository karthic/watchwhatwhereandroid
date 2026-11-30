package com.watchwhatwhere.app

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.browser.auth.AuthTabIntent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.ui.LocalWebSignInLauncher
import com.watchwhatwhere.app.ui.WebSignInLauncher
import com.watchwhatwhere.app.ui.navigation.AppNavigation
import com.watchwhatwhere.app.ui.theme.WatchWhatWhereTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var authRepository: AuthRepository
    @Inject lateinit var configRepository: MobileConfigRepository

    // Registered in onCreate so a result still arrives if Android recreated the activity (or
    // the process) while the browser tab was open.
    private lateinit var authTabLauncher: ActivityResultLauncher<Intent>

    private val webSignInLauncher = object : WebSignInLauncher {
        override fun launch(uri: Uri) = openWebSignIn(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // System splash (Android 12+ style on every version) until the config is in memory.
        // It comes from disk or the bundled copy, so this is a few milliseconds, never a
        // network wait.
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { configRepository.config.value == null }

        // The app is always dark: light status/navigation bar icons on every device setting.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )

        authTabLauncher = AuthTabIntent.registerActivityResultLauncher(this, ::onAuthTabResult)

        setContent {
            WatchWhatWhereTheme {
                CompositionLocalProvider(LocalWebSignInLauncher provides webSignInLauncher) {
                    AppNavigation()
                }
            }
        }

        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Sign-in callback through the intent filter (browsers without Auth Tab). */
    private fun handleIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (authRepository.isSignInCallback(uri)) {
            authRepository.completeWebSignIn(uri)
            // Don't process the same ticket again after a configuration change.
            setIntent(Intent(intent).setData(null))
        }
    }

    /** Sign-in callback through Auth Tab, which returns it straight to this app. */
    private fun onAuthTabResult(result: AuthTabIntent.AuthResult) {
        val uri = result.resultUri
        if (result.resultCode == AuthTabIntent.RESULT_OK && authRepository.isSignInCallback(uri)) {
            authRepository.completeWebSignIn(uri!!)
        } else {
            // Closed, or a browser that fell back to a Custom Tab: in that case the ticket
            // still arrives through the intent filter, so the pending attempt is kept.
            authRepository.cancelWebSignIn()
        }
    }

    private fun openWebSignIn(uri: Uri) {
        try {
            AuthTabIntent.Builder().build().launch(authTabLauncher, uri, BuildConfig.AUTH_SCHEME)
        } catch (e: ActivityNotFoundException) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (e2: ActivityNotFoundException) {
                Toast.makeText(this, "Install or enable a web browser to sign in.", Toast.LENGTH_LONG).show()
                authRepository.cancelWebSignIn()
            }
        }
    }
}
