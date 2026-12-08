package com.watchwhatwhere.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.staticCompositionLocalOf
import com.watchwhatwhere.app.di.SITE_BASE_URL

/** Opens the website sign-in page (MainActivity: Auth Tab, with the result coming back). */
interface WebSignInLauncher {
    fun launch(uri: Uri)
}

val LocalWebSignInLauncher = staticCompositionLocalOf<WebSignInLauncher> {
    error("LocalWebSignInLauncher is provided by MainActivity")
}

/** Pages of the website the app links to. */
object SiteLinks {
    val privacy: String = SITE_BASE_URL + "privacy"
    val terms: String = SITE_BASE_URL + "tos"
    /** The site's single contact form (Cloudflare Turnstile runs fine in the browser). */
    val contact: String = SITE_BASE_URL + "contact"
    /** Request Deletion: account deletion, or a title/artist removal request. */
    const val REQUEST_DELETION_PATH = "/delete"
    val requestDeletion: String = SITE_BASE_URL + "delete"
    /** The website's own profile page (name, photo, watch and seen list privacy, emails). */
    val profile: String = SITE_BASE_URL + "profile"
}

/**
 * Share a link with the system share sheet (chooser title “Share link”, spec §1.10): [url] as
 * the text, [subject] for apps that use one (email).
 */
fun Context.shareLink(url: String, subject: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, url)
        .putExtra(Intent.EXTRA_SUBJECT, subject)
    try {
        startActivity(Intent.createChooser(send, "Share link"))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "No app on this phone can share that link.", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Open a web page in a Custom Tab (stays inside the app, dark toolbar), falling back to any
 * browser, and never crashing when nothing can open it.
 */
fun Context.openWebPage(url: String) {
    val uri = Uri.parse(url)
    try {
        CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setColorScheme(CustomTabsIntent.COLOR_SCHEME_DARK)
            .setDefaultColorSchemeParams(
                CustomTabColorSchemeParams.Builder().setToolbarColor(0xFF0D0D0D.toInt()).build()
            )
            .build()
            .launchUrl(this, uri)
    } catch (e: ActivityNotFoundException) {
        openExternal(url)
    }
}

/** Open a link in whatever app handles it (a streaming app, YouTube, the store...). */
fun Context.openExternal(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(this, "No app on this phone can open that link.", Toast.LENGTH_SHORT).show()
    }
}
