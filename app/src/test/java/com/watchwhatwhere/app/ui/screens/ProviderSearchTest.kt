package com.watchwhatwhere.app.ui.screens

import com.watchwhatwhere.app.data.model.Provider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F8: "Search providers" in the streaming-service preferences. */
class ProviderSearchTest {

    private val netflix = Provider(source = "netflix", viewcost = "sub", label = "Netflix")
    private val plex = Provider(source = "plexfree", viewcost = "free", label = "Plex")
    private val tele = Provider(source = "tele5", viewcost = "free", label = "Télé 5")
    private val noLabel = Provider(source = "amazon_prime", viewcost = "plus")

    @Test
    fun theNameMatchesIgnoringCaseAndAccents() {
        assertTrue(ProviderSearch.matches(netflix, "NETF"))
        assertTrue(ProviderSearch.matches(tele, "tele"))
        assertTrue(ProviderSearch.matches(tele, "Télé"))
        assertTrue(ProviderSearch.matches(netflix, "  flix "))
        assertFalse(ProviderSearch.matches(netflix, "hulu"))
    }

    @Test
    fun theSourceIdMatchesToo() {
        assertTrue(ProviderSearch.matches(plex, "plexfree"))
        assertTrue(ProviderSearch.matches(noLabel, "amazon prime"))
        assertTrue(ProviderSearch.matches(noLabel, "amazon_"))
    }

    @Test
    fun aBlankQueryDoesntSearch() {
        assertFalse(ProviderSearch.isActive(""))
        assertFalse(ProviderSearch.isActive("   "))
        assertTrue(ProviderSearch.isActive(" n "))
        assertTrue(ProviderSearch.matches(netflix, "  "))
    }

    @Test
    fun aSearchCoversEveryCostGroupInTheScreensOrder() {
        val state = ProviderPrefsUiState(
            isLoading = false,
            providers = listOf(
                ProviderWithPref(netflix),
                ProviderWithPref(plex, status = "hide"),
                ProviderWithPref(tele),
                ProviderWithPref(noLabel, status = "prio")
            ),
            selectedCost = "sub"
        )
        // Every group although Subscription is the chip picked: Free, then Subscription, then
        // Add-on; in a group priority first, hidden last, then by name.
        assertEquals(
            listOf("tele5", "plexfree", "netflix", "amazon_prime"),
            state.searchResults("e").map { it.provider.source }
        )
        assertEquals(emptyList<ProviderWithPref>(), state.searchResults(" "))
        assertEquals(listOf("netflix"), state.searchResults("NET").map { it.provider.source })
    }
}
