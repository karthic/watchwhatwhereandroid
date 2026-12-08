package com.watchwhatwhere.app.ui.screens.rooms

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.watchwhatwhere.app.data.rooms.PlayerBridge
import com.watchwhatwhere.app.data.rooms.PlayerCommand
import com.watchwhatwhere.app.data.rooms.PlayerStatus
import com.watchwhatwhere.app.ui.openExternal
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.util.Locale

/**
 * The YouTube player (spec Appendix C): the bundled rooms_player.html in a WebView whose page
 * origin is https://watchwhatwhere.com, as the website's player has. The app drives it with
 * evaluateJavascript only ([commands]; no JavaScript interface, so nothing in the page can call
 * into the app) and reads it with `ww.poll()` every 250 ms while the screen is started.
 *
 * The WebView has its own cookie store, which never gets a site cookie: what app versions before
 * 1.1.0 left in it is cleared once before the first player is made. Every navigation away from
 * the page is blocked (YouTube's own links open outside). [generation] makes a new player
 * (Retry, a crashed renderer).
 */
@Composable
internal fun RoomPlayerView(
    generation: Int,
    commands: Flow<PlayerCommand>,
    cookiesCleared: () -> Boolean,
    onCookiesCleared: () -> Unit,
    onPageLoading: () -> Unit,
    onPoll: (PlayerStatus) -> Unit,
    onGone: () -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val started = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val currentOnPoll by rememberUpdatedState(onPoll)
    val currentOnGone by rememberUpdatedState(onGone)
    val currentOnPageLoading by rememberUpdatedState(onPageLoading)
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    var cookiesReady by remember { mutableStateOf(cookiesCleared()) }

    LaunchedEffect(Unit) {
        if (cookiesReady) return@LaunchedEffect
        val cleared = try {
            CookieManager.getInstance().removeAllCookies {
                onCookiesCleared()
                cookiesReady = true
            }
            true
        } catch (e: RuntimeException) {
            // No WebView on this phone (missing or being updated).
            false
        }
        if (!cleared) currentOnUnavailable()
    }

    val html = remember { playerHtml(context) }
    if (!cookiesReady || html == null) {
        if (html == null) LaunchedEffect(Unit) { currentOnUnavailable() }
        Box(modifier.background(Color.Black))
    } else {
        key(generation) {
            PlayerWebView(
                html = html,
                started = started,
                commands = commands,
                onPageLoading = { currentOnPageLoading() },
                onPoll = { currentOnPoll(it) },
                onGone = { currentOnGone() },
                onUnavailable = { currentOnUnavailable() },
                modifier = modifier
            )
        }
    }
}

/** One player WebView, made by the factory (a new one if the view is ever made again). */
@Composable
private fun PlayerWebView(
    html: String,
    started: Boolean,
    commands: Flow<PlayerCommand>,
    onPageLoading: () -> Unit,
    onPoll: (PlayerStatus) -> Unit,
    onGone: () -> Unit,
    onUnavailable: () -> Unit,
    modifier: Modifier
) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    val view = webView
    if (view != null) {
        // Polling only while the screen is started (spec F14.13).
        LaunchedEffect(view, started) {
            if (!started) return@LaunchedEffect
            while (true) {
                view.evaluateJavascript(PlayerBridge.POLL) { raw ->
                    PlayerBridge.parsePoll(raw)?.let(onPoll)
                }
                delay(POLL_MS)
            }
        }
        LaunchedEffect(view) {
            commands.collect { command -> view.evaluateJavascript(PlayerBridge.script(command), null) }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { view.onResume() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { view.onPause() }
    }
    AndroidView(
        factory = { context ->
            val created = try {
                createPlayerWebView(context = context, onExternal = { url -> context.openExternal(url) }, onGone = onGone)
            } catch (e: RuntimeException) {
                // No WebView on this phone (missing or being updated).
                null
            }
            if (created == null) {
                onUnavailable()
                FrameLayout(context).apply { setBackgroundColor(android.graphics.Color.BLACK) }
            } else {
                onPageLoading()
                created.loadDataWithBaseURL(PAGE_BASE_URL, html, "text/html", "utf-8", null)
                webView = created
                created
            }
        },
        modifier = modifier,
        onRelease = { released ->
            if (released is WebView) {
                if (webView === released) webView = null
                released.stopLoading()
                released.destroy()
            }
        }
    )
}

private const val PAGE_BASE_URL = "https://watchwhatwhere.com/rooms-player"
private const val PLAYER_ASSET = "rooms_player.html"
private const val POLL_MS = 250L

/** Hosts whose links (YouTube's logo and title) open outside, in the YouTube app or the browser. */
private val YOUTUBE_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "youtu.be")

private fun playerHtml(context: Context): String? = try {
    context.assets.open(PLAYER_ASSET).bufferedReader().use { it.readText() }
} catch (e: java.io.IOException) {
    null
}

// JavaScript runs only the bundled page and YouTube's player; no interface is exposed to it.
@SuppressLint("SetJavaScriptEnabled")
private fun createPlayerWebView(context: Context, onExternal: (String) -> Unit, onGone: () -> Unit): WebView =
    WebView(context).apply {
        setBackgroundColor(android.graphics.Color.BLACK)
        contentDescription = "YouTube player"
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        webViewClient = PlayerWebViewClient(onExternal, onGone)
    }

/**
 * Keeps the WebView on the player page: every main-frame navigation is blocked (YouTube links
 * open outside); inside the frame, https loads (the player, YouTube's consent page) and every
 * other scheme (intent:, market:, http:) is blocked.
 */
private class PlayerWebViewClient(
    private val onExternal: (String) -> Unit,
    private val onGone: () -> Unit
) : WebViewClient() {

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url
        val https = url.scheme.equals("https", ignoreCase = true)
        if (request.isForMainFrame) {
            if (https && url.host?.lowercase(Locale.ROOT) in YOUTUBE_HOSTS) onExternal(url.toString())
            return true
        }
        return !https
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
        onGone()
        return true
    }
}
