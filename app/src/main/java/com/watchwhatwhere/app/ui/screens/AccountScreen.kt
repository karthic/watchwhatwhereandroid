package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.watchwhatwhere.app.BuildConfig
import com.watchwhatwhere.app.R
import com.watchwhatwhere.app.data.model.UserInfo

/**
 * Account: who is signed in, Edit profile and the public profile, streaming-service
 * preferences, the legal pages and About & Legal, sign out, and account deletion (Google Play
 * requires an in-app way to request it; it opens the site's Request Deletion page).
 * While [signingOut], Sign out shows progress and takes no more taps.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    userInfo: UserInfo,
    offline: Boolean,
    signingOut: Boolean,
    onLogout: () -> Unit,
    onProviderPrefsClick: () -> Unit,
    onRequestDeletion: () -> Unit,
    onHelp: () -> Unit,
    onPrivacy: () -> Unit,
    onTerms: () -> Unit,
    onAbout: () -> Unit,
    /** Opens Edit profile (name, photo, list privacy and emails, spec F12). */
    onEditProfile: () -> Unit,
    /** Opens the user's own public profile; null when the site hasn't sent the account's hash. */
    onPublicProfile: (() -> Unit)?
) {
    var confirmLogout by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = { TopAppBar(title = { Text("Account") }, scrollBehavior = scrollBehavior) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(16.dp))
                if (!userInfo.picture.isNullOrBlank()) {
                    AsyncImage(
                        model = userInfo.picture,
                        contentDescription = null,
                        modifier = Modifier.size(96.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    // The logo alone (the launcher icon's layer is an opaque black square).
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_monochrome),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                        modifier = Modifier.size(96.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = userInfo.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                userInfo.email?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
                userInfo.provider?.let {
                    Text(
                        text = "Signed in with ${it.replaceFirstChar { c -> c.uppercase() }}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (offline) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Offline: account details may be out of date.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(24.dp))

                AccountRow(Icons.Outlined.Edit, "Edit profile", "Name, photo, list privacy and emails", onClick = onEditProfile)
                if (onPublicProfile != null) {
                    AccountRow(Icons.Outlined.Person, "Your public profile", "What others see", onClick = onPublicProfile)
                }
                AccountRow(Icons.Filled.Tv, "Streaming services", "Choose the services you use", onClick = onProviderPrefsClick)
                AccountRow(Icons.AutoMirrored.Filled.Help, "Help and contact", null, external = true, onClick = onHelp)
                AccountRow(Icons.Filled.Policy, "Privacy policy", null, external = true, onClick = onPrivacy)
                AccountRow(Icons.Filled.Description, "Terms of service", null, external = true, onClick = onTerms)
                AccountRow(Icons.Outlined.Info, "About & Legal", null, onClick = onAbout)
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                AccountRow(
                    Icons.AutoMirrored.Filled.Logout,
                    if (signingOut) "Signing out…" else "Sign out",
                    null,
                    enabled = !signingOut,
                    busy = signingOut,
                    onClick = { confirmLogout = true }
                )
                AccountRow(
                    Icons.Filled.DeleteForever,
                    "Delete account",
                    "Request deletion of your account and its data on watchwhatwhere.com",
                    external = true,
                    destructive = true,
                    onClick = onRequestDeletion
                )

                Spacer(Modifier.height(24.dp))
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("Sign out?") },
            text = { Text("Your lists and ratings stay on your account. Sign in again any time.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLogout = false
                        onLogout()
                    },
                    enabled = !signingOut
                ) {
                    if (signingOut) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Signing out…")
                    } else {
                        Text("Sign out")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun AccountRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    external: Boolean = false,
    destructive: Boolean = false,
    enabled: Boolean = true,
    /** Its action is running: a small progress indicator at the end. */
    busy: Boolean = false,
    onClick: () -> Unit
) {
    val base = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    val color = if (enabled) base else base.copy(alpha = DISABLED_ALPHA)
    ListItem(
        headlineContent = { Text(title, color = color) },
        supportingContent = subtitle?.let { { Text(it) } },
        leadingContent = { Icon(icon, contentDescription = null, tint = color) },
        trailingContent = when {
            busy -> {
                { CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) }
            }
            external -> {
                { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Opens in browser") }
            }
            else -> null
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.background),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    )
}

/** Material's opacity for disabled content. */
private const val DISABLED_ALPHA = 0.38f
