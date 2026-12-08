package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.watchwhatwhere.app.BuildConfig
import com.watchwhatwhere.app.Features
import com.watchwhatwhere.app.R
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.di.SITE_BASE_URL
import com.watchwhatwhere.app.ui.SiteLinks
import com.watchwhatwhere.app.ui.openWebPage
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** The legal pages the config names (app.privacyPolicyUrl, app.termsOfServiceUrl). */
@HiltViewModel
class AboutViewModel @Inject constructor(configRepository: MobileConfigRepository) : ViewModel() {
    private val app = configRepository.config.value?.app

    val privacyUrl: String = AboutLinks.httpsOr(app?.privacyPolicyUrl, SiteLinks.privacy)
    val termsUrl: String = AboutLinks.httpsOr(app?.termsOfServiceUrl, SiteLinks.terms)
}

/** The fixed links and texts of About & Legal (spec F3). */
object AboutLinks {
    const val TMDB = "https://www.themoviedb.org"
    const val YOUTUBE_TERMS = "https://www.youtube.com/t/terms"
    const val GOOGLE_PRIVACY = "https://policies.google.com/privacy"
    val ABOUT_SITE: String = SITE_BASE_URL + "about"

    /** TMDB's required notice, word for word. */
    const val TMDB_NOTICE = "This product uses the TMDB API but is not endorsed or certified by TMDB."
    const val TRADEMARK_NOTICE =
        "All product names, logos and brands are property of their respective owners. Use does not imply endorsement."

    /** [url] when it is an https link, else [fallback] (a config value that can't be opened safely). */
    fun httpsOr(url: String?, fallback: String): String =
        url?.trim()?.takeIf { it.startsWith("https://") && it.length > "https://".length } ?: fallback
}

/**
 * About & Legal: the app version, TMDB's attribution (its logo and required notice), the YouTube
 * terms for Watch Rooms (only while it is switched on, [Features.watchRooms]), the trademark
 * notice and the site's legal and support pages. Reachable signed in (Account) and signed out
 * (the sign-in screen). Every link opens in a browser tab. [onRequestDeletion] opens the site's
 * Request Deletion page (signed in on the site when the app is).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBackClick: () -> Unit,
    onRequestDeletion: () -> Unit,
    viewModel: AboutViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val open: (String) -> Unit = { context.openWebPage(it) }

    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        topBar = {
            TopAppBar(
                title = { Text("About & Legal", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                windowInsets = ScreenInsets.topBar,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxWidth()
                    .padding(bottom = 24.dp)
            ) {
                AboutHeader()

                AboutSectionHeading("Data")
                TmdbAttribution(onClick = { open(AboutLinks.TMDB) })
                AboutText("Movie and TV details and images include data from TMDB. Watch links lead to each streaming service's own site or app.")

                // Only Watch Rooms uses YouTube API Services, so the notice shows only while Rooms does.
                if (Features.watchRooms) {
                    AboutSectionHeading("YouTube")
                    AboutText("Watch Rooms play videos with YouTube API Services. By using YouTube features in this app you agree to the YouTube Terms of Service.")
                    AboutLinkRow(Icons.Outlined.PlayCircle, "YouTube Terms of Service") { open(AboutLinks.YOUTUBE_TERMS) }
                    AboutLinkRow(Icons.Outlined.Shield, "Google Privacy Policy") { open(AboutLinks.GOOGLE_PRIVACY) }
                }

                AboutSectionHeading("Legal & Support")
                AboutLinkRow(Icons.Outlined.Policy, "Privacy Policy") { open(viewModel.privacyUrl) }
                AboutLinkRow(Icons.Outlined.Description, "Terms of Service") { open(viewModel.termsUrl) }
                AboutLinkRow(Icons.Outlined.Info, "About WatchWhatWhere") { open(AboutLinks.ABOUT_SITE) }
                AboutLinkRow(Icons.Outlined.DeleteForever, "Request Deletion", onClick = onRequestDeletion)
                AboutLinkRow(Icons.Outlined.Email, "Contact Us") { open(SiteLinks.contact) }

                Text(
                    text = AboutLinks.TRADEMARK_NOTICE,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)
                )
            }
        }
    }
}

/** The app icon, its name and version: read as one item. */
@Composable
private fun AboutHeader() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp)
            .semantics(mergeDescendants = true) {}
    ) {
        // The launcher icon: its foreground layer on its background colour, cropped to the part
        // a launcher shows (painterResource can't draw the adaptive icon itself).
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(colorResource(R.color.ic_launcher_background))
                .graphicsLayer {
                    scaleX = LAUNCHER_ICON_SCALE
                    scaleY = LAUNCHER_ICON_SCALE
                }
        )
        Text(
            text = "WatchWhatWhere",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/** An adaptive icon's visible part is the middle 72 of its 108 dp. */
private const val LAUNCHER_ICON_SCALE = 108f / 72f

@Composable
private fun AboutSectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun AboutText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

/** TMDB's logo above its notice; a tap opens themoviedb.org. */
@Composable
private fun TmdbAttribution(onClick: () -> Unit) {
    val logo = painterResource(R.drawable.tmdb_logo)
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Open themoviedb.org", role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Image(
            painter = logo,
            contentDescription = "The Movie Database (TMDB)",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(16.dp)
                .aspectRatio(logo.intrinsicSize.width / logo.intrinsicSize.height)
        )
        Text(
            text = AboutLinks.TMDB_NOTICE,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
    Spacer(Modifier.height(4.dp))
}

/**
 * A page that opens in the browser: icon, title and the "opens in browser" mark. At least 56 dp
 * high, growing with the text at large font sizes; TalkBack reads it as one button.
 */
@Composable
private fun AboutLinkRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = "Opens in browser",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
