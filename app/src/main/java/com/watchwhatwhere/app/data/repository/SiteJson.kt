package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.TitleItem
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A list block as the site sent it: [items] it could read, [rawCount] = entries in the block. */
data class TitleList(val items: List<TitleItem>, val rawCount: Int)

/**
 * Reading the site's JSON where its shape varies (all checked against the PHP in inputs/):
 *  - list endpoints (/jsonc/type, /prov, /prod) answer {} (an object) when the list file is
 *    missing: an empty list, not an error;
 *  - hidden or removed titles and artists answer HTTP 200 {"error":true,"a":1};
 *  - PHP's json_encode sends [] for an empty map (tag get, provpref get);
 *  - getdata.php actions refuse with HTTP 200 {"success":false,"error":"..."} (or "errors":[...],
 *    or just {"error":"..."}), and answer nothing at all when nobody is signed in.
 * Anything else that isn't the expected JSON is an error ([UnexpectedResponseException]), so real
 * problems aren't hidden.
 */
object SiteJson {

    /** Parse a reply body to JSON; blank or non-JSON bodies (an HTML error page...) are errors. */
    fun parse(body: String): JsonElement {
        val text = body.trim()
        if (text.isEmpty()) throw UnexpectedResponseException("The site sent an empty reply.")
        val root = try {
            Json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            throw UnexpectedResponseException("The site sent a reply the app can't read.")
        }
        // The JSON reader accepts a bare word such as <html> as an unquoted literal: not JSON.
        if (root is JsonPrimitive && root !is JsonNull && !root.isString &&
            root.booleanOrNull == null && root.content.toDoubleOrNull() == null
        ) {
            throw UnexpectedResponseException("The site sent a reply the app can't read.")
        }
        return root
    }

    /** {"error":true} or {"error":"..."}: the site's answer for a hidden, removed or unknown item. */
    fun isErrorBody(element: JsonElement): Boolean {
        val error = (element as? JsonObject)?.get("error") as? JsonPrimitive ?: return false
        if (error is JsonNull) return false
        return error.booleanOrNull == true || (error.isString && error.content.isNotBlank())
    }

    /**
     * A list block: an array of {id,typa,nama,data:{...}} wrappers (or of plain title objects);
     * {} (no such list) is an empty list. Entries that can't be read are skipped, but a block
     * where none can be read is an error.
     */
    fun parseTitleList(json: Json, body: String): TitleList = when (val root = parse(body)) {
        is JsonArray -> {
            val items = root.mapNotNull { decodeTitleItem(json, it) }
            if (root.isNotEmpty() && items.isEmpty()) {
                throw UnexpectedResponseException("The site sent a list the app can't read.")
            }
            TitleList(items, root.size)
        }
        is JsonObject -> if (root.isEmpty()) TitleList(emptyList(), 0)
            else throw UnexpectedResponseException("The site sent a list the app can't read.")
        else -> throw UnexpectedResponseException("The site sent a list the app can't read.")
    }

    /** Title ids of a list block ({} = none). */
    fun parseIds(body: String): List<Long> = when (val root = parse(body)) {
        is JsonArray -> root.mapNotNull { idOf(it) }
        is JsonObject -> if (root.isEmpty()) emptyList()
            else throw UnexpectedResponseException("The site sent a list the app can't read.")
        else -> throw UnexpectedResponseException("The site sent a list the app can't read.")
    }

    /**
     * Check the reply to a getdata.php POST: returns the parsed JSON when the action was done,
     * throws [ServerMessageException] with the site's text when it was refused,
     * [NotSignedInException] for an empty reply (nobody signed in), and
     * [UnexpectedResponseException] for anything that isn't JSON.
     */
    fun actionReply(body: String): JsonElement {
        if (body.isBlank()) throw NotSignedInException()
        val root = parse(body)
        if (root is JsonObject) {
            val success = (root["success"] as? JsonPrimitive)?.booleanOrNull
            val error = (root["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            val errors = (root["errors"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                ?.filter { it.isNotBlank() }
            val message = (root["message"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
            if (success == false) {
                throw ServerMessageException(error ?: errors?.firstOrNull() ?: message ?: "The site couldn't do that.")
            }
            if (success == null && error != null) throw ServerMessageException(error)
        }
        return root
    }

    /** A JSON object of strings as a map; PHP's [] for an empty map (or null) is an empty map. */
    fun stringMap(element: JsonElement?): Map<String, String> = when (element) {
        is JsonObject -> element.mapNotNull { (k, v) ->
            (v as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.let { k to it }
        }.toMap()
        else -> emptyMap()
    }

    private fun idOf(element: JsonElement): Long? {
        val id = (element as? JsonObject)?.get("id") as? JsonPrimitive ?: return null
        return id.longOrNull ?: id.contentOrNull?.trim()?.toLongOrNull()
    }

    private fun decodeTitleItem(json: Json, element: JsonElement): TitleItem? {
        val obj = element as? JsonObject ?: return null
        val data = obj["data"] as? JsonObject
        // A wrapper's data object holds the card fields; the wrapper's own id/typa/nama fill gaps.
        val merged = if (data != null) JsonObject(obj.filterKeys { it != "data" } + data) else obj
        return try {
            json.decodeFromJsonElement(TitleItem.serializer(), merged)
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }
}
