package com.watchwhatwhere.app.data.model

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.net.URI
import java.util.IllformedLocaleException
import java.util.Locale

/**
 * The info header of a streaming service's or a production company's page (spec F9): what the
 * site's /jsonc/prov/<source>/info and /jsonc/prod/<id>/info files say about it. Every field
 * can be missing (null); the header leaves those out.
 */
data class PageInfo(
    /** The name the site gives it (nama). */
    val name: String?,
    /** The logo to load (the small copy of a site image). */
    val logoUrl: String?,
    /** Where the company comes from: an upper-case country code ("US"); companies only. */
    val country: String?,
    /** Its own website: an http(s) URL. */
    val homepage: String?,
    /** A few paragraphs about it (blank lines between paragraphs, *titles* in asterisks). */
    val description: String?
)

/** A piece of an info description: plain text, or a title the site marked *like this*. */
data class InfoTextSegment(val text: String, val italic: Boolean)

/**
 * The texts of an info header (spec F9.2), kept out of the UI so they can be unit-tested: the
 * description's italics, and the country's flag and name.
 */
object InfoTexts {

    /**
     * *words* in single asterisks (no line break inside, no space just inside the asterisks,
     * not part of a ** pair) become italic text without the asterisks; everything else,
     * paragraph breaks included, stays as it is. Nothing else is read as markup (no links).
     */
    fun segments(text: String): List<InfoTextSegment> {
        val segments = mutableListOf<InfoTextSegment>()
        var start = 0
        for (match in ITALIC.findAll(text)) {
            if (match.range.first > start) segments += InfoTextSegment(text.substring(start, match.range.first), italic = false)
            segments += InfoTextSegment(match.groupValues[1], italic = true)
            start = match.range.last + 1
        }
        if (start < text.length) segments += InfoTextSegment(text.substring(start), italic = false)
        return segments
    }

    /** The flag emoji of a two-letter country code ("US" → 🇺🇸), or null for anything else. */
    fun flag(code: String): String? {
        if (!TWO_LETTERS.matches(code)) return null
        return code.map { String(Character.toChars(REGIONAL_INDICATOR_A + (it - 'A'))) }.joinToString("")
    }

    /** What the header shows for a country: the flag and the code ("🇺🇸 US"), or only the code. */
    fun countryText(code: String): String = flag(code)?.let { "$it $code" } ?: code

    /**
     * The country's name in [locale] (the device language) for TalkBack, or the code itself when
     * it isn't a two-letter code or the name isn't known.
     */
    fun countryName(code: String, locale: Locale = Locale.getDefault()): String {
        if (!TWO_LETTERS.matches(code)) return code
        val name = try {
            Locale.Builder().setRegion(code).build().getDisplayCountry(locale)
        } catch (e: IllformedLocaleException) {
            null
        }
        return name?.takeIf { it.isNotBlank() } ?: code
    }

    /** "Country: United States" (spec F9.2). */
    fun countryDescription(code: String, locale: Locale = Locale.getDefault()): String =
        "Country: ${countryName(code, locale)}"

    private val ITALIC = Regex("""(?<!\*)\*([^*\s\r\n](?:[^*\r\n]*[^*\s\r\n])?)\*(?!\*)""")
    private val TWO_LETTERS = Regex("[A-Z]{2}")
    private const val REGIONAL_INDICATOR_A = 0x1F1E6
}

/**
 * Reading the info files (spec F9.1, as the website's api.js reads them): a provider's is used
 * only when it names its source, a company's only when it has an id; {} (no file), an error or
 * any other shape means no info. Text fields must be strings; others count as missing.
 */
object PageInfoJson {

    /** /jsonc/prov/<source>/info: {source, nama, logo, homepage, description}, or null. */
    fun provider(root: JsonElement): PageInfo? {
        val info = root as? JsonObject ?: return null
        val source = info["source"] as? JsonPrimitive
        if (source == null || source is JsonNull || !source.isString || source.content.isEmpty()) return null
        return PageInfo(
            name = text(info["nama"]),
            logoUrl = ImageUrls.normalize(text(info["logo"])),
            country = null,
            homepage = homepage(text(info["homepage"])),
            description = text(info["description"])
        )
    }

    /**
     * /jsonc/prod/<id>/info: {id, nama, logo_path, logo_path_small, origin_country, homepage,
     * description}, or null.
     */
    fun company(root: JsonElement): PageInfo? {
        val info = root as? JsonObject ?: return null
        if (!hasId(info["id"])) return null
        return PageInfo(
            name = text(info["nama"]),
            logoUrl = ImageUrls.small(text(info["logo_path_small"]), text(info["logo_path"])),
            country = text(info["origin_country"])?.uppercase(Locale.ROOT),
            homepage = homepage(text(info["homepage"])),
            description = text(info["description"])
        )
    }

    /** [url] when it is an http(s) address with a host, else null (it is opened in the browser). */
    fun homepage(url: String?): String? {
        val candidate = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri = try {
            URI(candidate)
        } catch (e: Exception) {
            return null
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        return candidate
    }

    /** The website's `e.id` check: a number other than 0, or a non-empty string. */
    private fun hasId(element: JsonElement?): Boolean {
        val id = element as? JsonPrimitive ?: return false
        if (id is JsonNull) return false
        if (id.isString) return id.content.isNotEmpty()
        val number = id.content.toDoubleOrNull() ?: return false
        return number != 0.0
    }

    /** A string field, trimmed; null when missing, blank or not a string. */
    private fun text(element: JsonElement?): String? {
        val value = element as? JsonPrimitive ?: return null
        if (value is JsonNull || !value.isString) return null
        return value.content.trim().takeIf { it.isNotEmpty() }
    }
}
