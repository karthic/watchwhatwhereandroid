package com.watchwhatwhere.app.ui.screens

import androidx.compose.runtime.saveable.SaverScope
import com.watchwhatwhere.app.data.model.UnmatchedTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Serializable

/**
 * Spec §1.7, F13.3: the open Unmatched Titles sheet keeps its entry whole across rotation and
 * process death. After the system closed the app the list starts again from the first block, so
 * the sheet comes back with the screen at once instead of waiting for its block, and it never
 * opens by itself while the user scrolls.
 */
class UnmatchedTitleSaverTest {

    /** What the saved state takes after the system closed the app (a Bundle). */
    private val bundleScope = SaverScope { it is Serializable }

    private fun save(item: UnmatchedTitle?): Any? = with(UnmatchedTitleSaver) { bundleScope.save(item) }

    private fun roundTrip(item: UnmatchedTitle): UnmatchedTitle? {
        val saved = save(item)
        assertTrue(saved is Serializable)
        return UnmatchedTitleSaver.restore(saved!!)
    }

    @Test
    fun anEntryWithEveryFieldComesBackTheSame() {
        val item = UnmatchedTitle(
            title = "The Long Night",
            year = "2019",
            source = "vudu",
            watchUrl = "https://www.vudu.com/content/movies/details/The-Long-Night/123",
            actors = listOf("Ann Lee", "Sam Roe", "Kim Park"),
            description = "A town waits for the sun.",
            imageUrl = "https://images2.vudu.com/poster2/123-168",
            viewcost = "buy",
            provider = "Vudu",
            providerLogoUrl = "https://watchwhatwhere.com/images/providers/vudu.png",
            pageUrl = "http://www.vudu.com/content/movies/details/The-Long-Night/123"
        )
        assertEquals(item, roundTrip(item))
        assertEquals(item.key, roundTrip(item)?.key)
    }

    @Test
    fun anEntryWithMissingFieldsAndNoCastComesBackTheSame() {
        val item = UnmatchedTitle(
            title = "",
            year = null,
            source = "tubi",
            watchUrl = null,
            actors = emptyList(),
            description = null,
            imageUrl = null,
            viewcost = ""
        )
        assertEquals(item, roundTrip(item))
    }

    @Test
    fun noOpenSheetSavesNothing() {
        assertNull(save(null))
    }

    @Test
    fun aSavedValueWithoutTheFieldsRestoresAsNoSheet() {
        assertNull(UnmatchedTitleSaver.restore(arrayListOf<Any?>("title", 5)))
        assertNull(UnmatchedTitleSaver.restore(arrayListOf<Any?>("title", "Heat")))
    }
}
