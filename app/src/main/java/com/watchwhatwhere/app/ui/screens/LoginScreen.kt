package com.watchwhatwhere.app.ui.screens

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.watchwhatwhere.app.BuildConfig
import com.watchwhatwhere.app.R
import com.watchwhatwhere.app.data.model.SignInResult
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.ui.LocalWebSignInLauncher
import com.watchwhatwhere.app.ui.SiteLinks
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.openWebPage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

// The site's Google web client: Credential Manager returns ID tokens for this audience, which
// is what the server verifies (config google_audiences). Overridden by the live mobileconfig.
private const val FALLBACK_GOOGLE_WEB_CLIENT_ID =
    "1062416956606-bqnic83qs3knun983kahmkea8m82u8n4.apps.googleusercontent.com"

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val configRepository: MobileConfigRepository
) : ViewModel() {

    val signingIn: StateFlow<Boolean> = auth.signingIn

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _googleBusy = MutableStateFlow(false)
    /**
     * True while the Google account sheet is open. Kept here with the request, so rotating the
     * phone neither loses the answer nor leaves the screen stuck on "Signing in…" (after the
     * app is killed, a new ViewModel starts at false).
     */
    val googleBusy: StateFlow<Boolean> = _googleBusy.asStateFlow()

    private val _webSignIns = Channel<String>(Channel.CONFLATED)
    /** A provider to sign in with on the website instead (the Google sheet isn't available). */
    val webSignIns: Flow<String> = _webSignIns.receiveAsFlow()

    init {
        viewModelScope.launch {
            auth.signInResults.collect { result ->
                if (result is SignInResult.Failed) _message.value = result.message
            }
        }
    }

    val googleClientId: String
        get() = configRepository.config.value?.auth?.providers
            ?.firstOrNull { it.id == "google" }?.clientIdWeb?.ifBlank { null }
            ?: FALLBACK_GOOGLE_WEB_CLIENT_ID

    /** Providers can be switched off from the live mobileconfig.json (auth.providers[].enabled). */
    fun isEnabled(provider: String): Boolean =
        configRepository.config.value?.auth?.providers?.firstOrNull { it.id == provider }?.enabled ?: true

    fun webSignInUri(provider: String?): Uri {
        _message.value = null
        return auth.startWebSignIn(provider)
    }

    /**
     * Google's account sheet, then the site sign-in with its ID token. [activity] is the screen's
     * activity, which Credential Manager needs to show the sheet: used for this call only.
     */
    fun signInWithGoogle(activity: Context) {
        if (_googleBusy.value) return
        _googleBusy.value = true
        _message.value = null
        viewModelScope.launch {
            try {
                when (val google = requestGoogleIdToken(activity, googleClientId)) {
                    is GoogleResult.Token -> {
                        val result = auth.signInWithGoogleIdToken(google.idToken)
                        if (result is SignInResult.Failed) _message.value = result.message
                    }
                    GoogleResult.Cancelled -> Unit
                    GoogleResult.Unavailable -> _webSignIns.trySend("google")
                }
            } finally {
                _googleBusy.value = false
            }
        }
    }
}

private sealed class GoogleResult {
    data class Token(val idToken: String) : GoogleResult()
    object Cancelled : GoogleResult()
    /** No Google Play services, no Google account, or not configured for this signing key. */
    object Unavailable : GoogleResult()
}

/** Android's Credential Manager "Sign in with Google" sheet, returning a Google ID token. */
private suspend fun requestGoogleIdToken(context: Context, serverClientId: String): GoogleResult {
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId).build())
        .build()
    return try {
        val credential = CredentialManager.create(context).getCredential(context, request).credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            GoogleResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } else {
            GoogleResult.Unavailable
        }
    } catch (e: GetCredentialCancellationException) {
        GoogleResult.Cancelled
    } catch (e: GetCredentialException) {
        GoogleResult.Unavailable
    } catch (e: GoogleIdTokenParsingException) {
        GoogleResult.Unavailable
    }
}

/**
 * Sign-in screen. Google uses the system sheet when it can; every provider (and Google as a
 * fallback) can sign in through the website in a secure browser tab. No provider SDKs.
 * [onAboutClick] opens About & Legal (the footer's About).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(onAboutClick: () -> Unit, viewModel: LoginViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val webSignIn = LocalWebSignInLauncher.current
    val signingIn by viewModel.signingIn.collectAsState()
    val message by viewModel.message.collectAsState()
    val googleBusy by viewModel.googleBusy.collectAsState()
    val busy = signingIn || googleBusy

    fun signInOnWeb(provider: String?) = webSignIn.launch(viewModel.webSignInUri(provider))

    // No Google sheet on this phone: the website sign-in, opened by the activity showing now.
    LaunchedEffect(viewModel, webSignIn) {
        viewModel.webSignIns.collect { signInOnWeb(it) }
    }

    Surface(
        modifier = Modifier.fillMaxSize().testTag(TestTags.LOGIN_SCREEN),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 420.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // The logo alone (the launcher icon's layer is an opaque black square).
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_monochrome),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                        modifier = Modifier.size(96.dp)
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Sign in to WatchWhatWhere",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Keep lists, rate and review titles, and choose your streaming services.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(32.dp))

                    if (viewModel.isEnabled("google")) {
                        ProviderButton("google", "Continue with Google", Color.White, Color(0xFF1F1F1F), !busy) { viewModel.signInWithGoogle(context) }
                    }
                    if (viewModel.isEnabled("microsoft")) {
                        ProviderButton("microsoft", "Continue with Microsoft", Color(0xFF2F2F2F), Color.White, !busy) { signInOnWeb("microsoft") }
                    }
                    if (viewModel.isEnabled("facebook")) {
                        ProviderButton("facebook", "Continue with Facebook", Color(0xFF1877F2), Color.White, !busy) { signInOnWeb("facebook") }
                    }
                    if (viewModel.isEnabled("discord")) {
                        ProviderButton("discord", "Continue with Discord", Color(0xFF5865F2), Color.White, !busy) { signInOnWeb("discord") }
                    }

                    message?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Microsoft, Facebook and Discord sign in on watchwhatwhere.com in a secure browser tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(24.dp))
                    // Wraps onto a second line at large font sizes instead of squeezing the labels.
                    FlowRow(horizontalArrangement = Arrangement.Center, verticalArrangement = Arrangement.Center) {
                        TextButton(onClick = { context.openWebPage(SiteLinks.terms) }) { Text("Terms") }
                        TextButton(onClick = { context.openWebPage(SiteLinks.privacy) }) { Text("Privacy") }
                        TextButton(onClick = { context.openWebPage(SiteLinks.contact) }) { Text("Help") }
                        TextButton(onClick = onAboutClick) { Text("About") }
                    }
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (busy) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.75f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                        Text("Signing in…")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderButton(
    provider: String,
    text: String,
    container: Color,
    content: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .padding(bottom = 12.dp)
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag(TestTags.LOGIN_PROVIDER_PREFIX + provider),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content)
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}
