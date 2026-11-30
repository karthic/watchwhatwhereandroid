package com.watchwhatwhere.app.data.model

/**
 * Image URLs as the app should load them. The site serves only small images (owner's rule):
 * every /cachedimages/<path> is answered with /cachedimagessmall/<path> (same file name), so
 * the app always asks for the small copy directly. That way one image has one cache entry in
 * Coil and at Cloudflare (no second download of the same bytes under the "big" URL), and no
 * www. redirect is followed.
 */
object ImageUrls {
    private const val BIG = "/cachedimages/"
    private const val SMALL = "/cachedimagessmall/"
    private const val WWW = "https://www.watchwhatwhere.com/"
    private const val APEX = "https://watchwhatwhere.com/"

    /** The small image: [small] when the server gave one, otherwise [big] turned into its small copy. */
    fun small(small: String?, big: String? = null): String? =
        normalize(small) ?: normalize(big)

    /** A site image URL with the www. host and the big-image path replaced; null when blank. */
    fun normalize(url: String?): String? {
        val u = url?.trim()
        if (u.isNullOrEmpty()) return null
        val apex = if (u.startsWith(WWW, ignoreCase = true)) APEX + u.substring(WWW.length) else u
        return if (apex.startsWith(APEX) && apex.contains(BIG)) apex.replaceFirst(BIG, SMALL) else apex
    }
}
