package com.watchwhatwhere.app.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F7: the site has no genre lists for Trending, so it offers no genre filter. */
class BrowseGenresTest {

    @Test
    fun trendingHasNoGenres() {
        assertFalse(supportsGenres("trend"))
    }

    @Test
    fun theOtherBrowseListsHaveThem() {
        for (type in listOf("movie", "tvSeries", "tvMiniSeries", "free", "ispopular", "istoprated", "isupcoming", "isnowplaying")) {
            assertTrue(type, supportsGenres(type))
        }
    }
}
