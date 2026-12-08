package com.watchwhatwhere.app.data.model

/**
 * A watch link the site hasn't matched to a title in its catalogue yet (spec F13): the
 * provider's own title, poster and page. It has no title id, so it opens nothing in the app;
 * its Watch button goes straight to the provider.
 */
data class UnmatchedTitle(
    /** The title as the provider gives it, trimmed ("" when blank: shown as “Untitled”). */
    val title: String,
    /** The first four-digit group of releasedate, or null. */
    val year: String?,
    /** The provider's source id ("" when the entry has none). */
    val source: String,
    /** The provider's page for it, only when it is an https address (else no Watch button). */
    val watchUrl: String?,
    /** Cast names, without blank ones. */
    val actors: List<String>,
    val description: String?,
    /** The poster on the provider's host, always https (http:// is upgraded), or null. */
    val imageUrl: String?,
    /** As the site sends it ("free", "sub", "buy"...; "" when none). */
    val viewcost: String,
    /** The provider's name: its label in the config, else the source id (UnmatchedTitles.withProvider). */
    val provider: String = source,
    /** The provider's logo from the config, or null. */
    val providerLogoUrl: String? = null,
    /** The page link as sent (with the source, this entry's identity). */
    val pageUrl: String = ""
) {
    /** One entry in the list (the grid's key; the list drops repeats). */
    val key: String get() = "$source\n$pageUrl\n$title"

    /** The name to show. */
    val displayTitle: String get() = title.ifBlank { "Untitled" }
}

/** One block of /jsonc/unmatched/<offset>: the entries read, and how many the block had. */
data class UnmatchedPage(val items: List<UnmatchedTitle>, val rawCount: Int)
