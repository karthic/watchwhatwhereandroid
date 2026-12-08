package com.watchwhatwhere.app.data.repository

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull

/**
 * The account's profile as Edit profile shows it (spec F12.1: getdata.php func=profile
 * getprofile, and the same reply after updateprofile).
 */
data class ProfileSettings(
    /** The name to start the Display name field with: profilename, else name; null when neither is set. */
    val name: String?,
    /**
     * The account email to show, or null: none, or the site's placeholder for an account that
     * shared no email ([isPlaceholderEmail]).
     */
    val email: String?,
    /** How the account signs in ("google", "microsoft"...), or null when the site doesn't say. */
    val provider: String?,
    /**
     * The photo as an absolute https URL: the account's own upload (custom_picture), else the
     * sign-in provider's (provider_picture); null shows the initial.
     */
    val pictureUrl: String?,
    val watchPublic: Boolean,
    val seenPublic: Boolean,
    val emailOptIn: Boolean
) {
    /** The form these settings fill; [fallbackName] (the signed-in name) when the site has none. */
    fun form(fallbackName: String): ProfileForm = ProfileForm(
        name = ProfileSettingsJson.cleanName(name ?: fallbackName),
        watchPublic = watchPublic,
        seenPublic = seenPublic,
        emailOptIn = emailOptIn
    )
}

/** What Edit profile edits. Save sends every field (spec F12.2). */
data class ProfileForm(
    val name: String,
    val watchPublic: Boolean,
    val seenPublic: Boolean,
    val emailOptIn: Boolean
) {
    /** The name as it is sent (the site trims it too). */
    val sentName: String get() = name.trim()

    /** A blank name can't be saved (“Name cannot be empty.”). */
    val nameIsBlank: Boolean get() = sentName.isEmpty()

    /** Saving this form would change something compared with [saved] (spaces around the name don't count). */
    fun differsFrom(saved: ProfileForm): Boolean =
        sentName != saved.sentName || watchPublic != saved.watchPublic ||
            seenPublic != saved.seenPublic || emailOptIn != saved.emailOptIn
}

/**
 * Requests and replies of the profile settings (spec F12.1, checked against getdata.php
 * getData::profile). Values come as strings (users_data) or numbers; a field of the wrong type
 * counts as missing.
 */
object ProfileSettingsJson {
    /** The longest name the site keeps (it cuts longer ones; mb_strlen counts code points). */
    const val NAME_MAX = 100

    /** The Display name field shows its counter from this many characters. */
    const val NAME_COUNTER_FROM = 80

    /** Shown when the site refuses without saying why. */
    const val REFUSED = "The site couldn't do that."

    /** getprofile: the account's profile. */
    val GET_FIELDS: Map<String, String> = mapOf("func" to "profile", "do" to "get", "dowhat" to "getprofile")

    /**
     * updateprofile (do=get: the site handles it in getData) with every field of [form], and
     * profileimage when a new photo was picked ([photoBase64]: the JPEG as Base64, no prefix).
     * The privacy and email values are "1" or "0" (the site stores anything but "1" as "0").
     */
    fun updateFields(form: ProfileForm, photoBase64: String?): Map<String, String> = buildMap {
        put("func", "profile")
        put("do", "get")
        put("dowhat", "updateprofile")
        put("profilename", form.sentName)
        put("watchprivacy", flag(form.watchPublic))
        put("seenprivacy", flag(form.seenPublic))
        put("emailoptin", flag(form.emailOptIn))
        if (!photoBase64.isNullOrEmpty()) put("profileimage", photoBase64)
    }

    /** What the welcome step saves when the name is left blank (the website's js/pages/welcome.js). */
    const val WELCOME_DEFAULT_NAME = "User"

    /**
     * The welcome step's updateprofile (spec F12.5, as the website's welcome.js sends it): the
     * name (blank: [WELCOME_DEFAULT_NAME]), the email opt-in, and the photo when one was picked.
     * No privacy fields: the lists keep what they have.
     */
    fun welcomeFields(name: String, emailOptIn: Boolean, photoBase64: String?): Map<String, String> = buildMap {
        put("func", "profile")
        put("do", "get")
        put("dowhat", "updateprofile")
        put("profilename", name.trim().ifEmpty { WELCOME_DEFAULT_NAME })
        put("emailoptin", flag(emailOptIn))
        if (!photoBase64.isNullOrEmpty()) put("profileimage", photoBase64)
    }

    /**
     * Read a getprofile or updateprofile reply. Throws [NotSignedInException] for an empty reply
     * (to be confirmed with a session check), [ServerMessageException] with the site's reasons
     * when it refused (every entry of "errors" joined by ", "), and
     * [UnexpectedResponseException] for anything that isn't the profile.
     *
     * Absent values mean what the website's form shows: the watch and seen lists public, the
     * emails subscribed. The website shows a list as public only when the value is "1".
     */
    fun settings(body: String): ProfileSettings {
        if (body.isBlank()) throw NotSignedInException()
        val root = SiteJson.parse(body) as? JsonObject
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        refusal(root)?.let { throw ServerMessageException(it) }
        val profile = when (val value = root["profile"]) {
            is JsonObject -> value
            // PHP's json_encode of an empty map.
            is JsonArray -> if (value.isEmpty()) JsonObject(emptyMap())
                else throw UnexpectedResponseException("The site sent a reply the app can't read.")
            else -> throw UnexpectedResponseException("The site sent a reply the app can't read.")
        }
        return ProfileSettings(
            name = text(profile["profilename"]) ?: text(profile["name"]),
            email = text(profile["email"])?.takeUnless { isPlaceholderEmail(it) },
            provider = text(profile["provider"]),
            pictureUrl = PublicListsJson.pictureUrl(text(profile["custom_picture"]))
                ?: PublicListsJson.pictureUrl(text(profile["provider_picture"])),
            watchPublic = isOn(profile["watchprivacy"]),
            seenPublic = isOn(profile["seenprivacy"]),
            emailOptIn = isOn(profile["emailoptin"])
        )
    }

    /**
     * The site's reasons when it refused ({"success":false,"errors":[...]} or "error"), joined
     * by ", "; null when it didn't refuse.
     */
    internal fun refusal(root: JsonObject): String? {
        val success = (root["success"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.booleanOrNull
        val errors = (root["errors"] as? JsonArray).orEmpty().mapNotNull { text(it) }
        val error = (root["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
        val reasons = errors.takeIf { it.isNotEmpty() }?.joinToString(", ") ?: error
        return when {
            success == false -> reasons ?: REFUSED
            success == null -> reasons
            else -> null
        }
    }

    /**
     * [text] as the Display name field keeps it: one line (line breaks and tabs become spaces)
     * and at most [NAME_MAX] characters as the site counts them (a character outside the Basic
     * Multilingual Plane, such as an emoji, is one).
     */
    fun cleanName(text: String): String {
        val oneLine = text.replace(LINE_BREAKS, " ")
        if (nameLength(oneLine) <= NAME_MAX) return oneLine
        return oneLine.substring(0, oneLine.offsetByCodePoints(0, NAME_MAX))
    }

    /** The length of [name] as the site counts it (code points, mb_strlen). */
    fun nameLength(name: String): Int = name.codePointCount(0, name.length)

    private val LINE_BREAKS = Regex("[\\r\\n\\t]")

    private fun flag(on: Boolean): String = if (on) "1" else "0"

    /** "1" (or absent) is on, as the website's form reads it; anything else is off. */
    private fun isOn(value: JsonElement?): Boolean = (text(value) ?: "1") == "1"

    /** A trimmed, non-empty string or number's text; null otherwise. */
    private fun text(element: JsonElement?): String? =
        (element as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
}
