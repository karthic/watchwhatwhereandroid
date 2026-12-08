package com.watchwhatwhere.app

import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.watchwhatwhere.app.ui.TestTags
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters

/**
 * Smoke tests of the debug build against the LIVE site (run by CI on an emulator, see
 * .github/scripts/emulator-smoke.sh). They never assert on particular titles, only that each
 * screen loads real content, and they wait generously for the network. A screenshot of every
 * step goes to the app's external files dir (screenshots/NN-name.png), which CI uploads.
 *
 * The tests run in name order, so the screenshot numbers follow the steps.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class SmokeTest {

    // Outer rule: launches MainActivity before each test and closes it after.
    @get:Rule(order = 0)
    val compose = createAndroidComposeRule<MainActivity>()

    // Inner rule: a screenshot of the screen as it was when a test failed (activity still open).
    @get:Rule(order = 1)
    val screenshotOnFailure = object : TestWatcher() {
        override fun failed(e: Throwable?, description: Description) {
            SmokeDevice.screenshot("fail-${description.methodName}")
        }
    }

    private var networkCut = false
    private var airplaneMode = false

    @After
    fun restoreNetwork() {
        if (airplaneMode) SmokeDevice.setAirplaneMode(false)
        if (networkCut) {
            SmokeDevice.setNetwork(true)
            if (!SmokeDevice.waitForOnline(true, 60_000)) Log.w(TAG, "The network did not come back within 60 s")
        }
    }

    // ── Tests ───────────────────────────────────────────────────────────────

    @Test
    fun t1_homeShowsTitleCards() {
        waitForHome(FIRST_LOAD_TIMEOUT_MS)
        assertTrue("Home shows no title cards", count(TestTags.TITLE_CARD) > 0)
        assertTrue("Home has no search entry", exists(TestTags.HOME_SEARCH))
        settle()
        shot("01-home")
    }

    @Test
    fun t2_browseShowsTitleCards() {
        waitForHome()
        val entries = tagsStartingWith(TestTags.HOME_BROWSE_PREFIX)
        assertTrue("Home has no browse entries", entries.isNotEmpty())
        val entry = entries.firstOrNull { it == TestTags.HOME_BROWSE_PREFIX + "movie" } ?: entries.first()
        compose.onNodeWithTag(entry).performScrollTo().performClick()

        waitFor("Browse ($entry) with title cards") {
            exists(TestTags.BROWSE_SCREEN) && !exists(TestTags.HOME_SCREEN) && count(TestTags.TITLE_CARD) > 0
        }
        settle()
        shot("02-browse")
        // Opened from Home: the bar still shows the Home tab as the current one.
        compose.onNode(hasText("Home") and hasClickAction()).assertIsSelected()

        // One genre: its titles, or the "no titles in this genre" empty state; never an error,
        // and the Adult genre is never offered.
        val genres = tagsStartingWith(TestTags.GENRE_CHIP_PREFIX)
        assertFalse("The Adult genre is offered", genres.any { it.equals(TestTags.GENRE_CHIP_PREFIX + "Adult", ignoreCase = true) })
        val genre = genres.firstOrNull { it == TestTags.GENRE_CHIP_PREFIX + "Action" }
            ?: genres.firstOrNull { it != TestTags.GENRE_CHIP_PREFIX + "All" }
        if (genre != null) {
            compose.onNodeWithTag(genre).performScrollTo().performClick()
            waitFor("titles of $genre") {
                count(TestTags.TITLE_CARD) > 0 || textExists("No ") || exists(TestTags.ERROR_RETRY)
            }
            settle()
            assertFalse("Browse $genre shows an error", exists(TestTags.ERROR_RETRY))
            shot("03-browse-genre")
        }
    }

    @Test
    fun t3_searchOpensTitleAndArtist() {
        waitFor("the search entry on Home") { exists(TestTags.HOME_SEARCH) }
        compose.onNodeWithTag(TestTags.HOME_SEARCH).performClick()
        waitFor("the search field") { exists(TestTags.SEARCH_FIELD) }
        compose.onNodeWithTag(TestTags.SEARCH_FIELD).performTextInput("star")
        // The keyboard's Search key: searches at once and hides the keyboard.
        compose.onNodeWithTag(TestTags.SEARCH_FIELD).performImeAction()
        waitForSearchResults()
        settle()
        shot("04-search")

        val (_, name) = openTitle(TestTags.SEARCH_RESULT_TITLE) { !exists(TestTags.SEARCH_FIELD) }
        Log.i(TAG, "Opened title \"$name\" from search")
        shot("05-title")
        compose.onNodeWithTag(TestTags.TITLE_DETAIL_SCREEN).performTouchInput { swipeUp() }
        settle()
        shot("06-title-scrolled")

        // A production company on the title page opens its titles.
        if (scrollToKey("prods")) {
            // Scrolled to the top of the list, the item sits under the title page's top bar: a
            // tap there would hit the bar, so the click action is run directly.
            compose.onAllNodesWithTag(TestTags.PRODUCTION_COMPANY)[0].performSemanticsAction(SemanticsActions.OnClick)
            waitFor("the production company's titles") {
                !exists(TestTags.TITLE_DETAIL_SCREEN) &&
                    (count(TestTags.TITLE_CARD) > 0 || textExists("No titles from this company") || exists(TestTags.ERROR_RETRY))
            }
            settle()
            shot("07-production-company")
            assertFalse("The production company's titles show an error", exists(TestTags.ERROR_RETRY))
            Espresso.pressBack()
            waitFor("the title page again") { exists(TestTags.TITLE_DETAIL_SCREEN) }
        } else {
            Log.w(TAG, "\"$name\" lists no production company: that page is not checked")
        }

        Espresso.pressBack()
        waitFor("the search results again") {
            !exists(TestTags.TITLE_DETAIL_SCREEN) && count(TestTags.SEARCH_RESULT_TITLE) > 0
        }

        // A person found by the search opens their artist page (not a title).
        if (count(TestTags.SEARCH_RESULT_ARTIST) > 0) {
            compose.onAllNodesWithTag(TestTags.SEARCH_RESULT_ARTIST)[0].performClick()
            waitFor("the artist page") {
                exists(TestTags.ARTIST_SCREEN) && !exists(TestTags.SEARCH_FIELD) &&
                    (count(TestTags.TITLE_CARD) > 0 || exists(TestTags.NOT_AVAILABLE) || exists(TestTags.ERROR_RETRY))
            }
            settle()
            shot("08-artist")
            assertFalse("The artist page shows an error", exists(TestTags.ERROR_RETRY))
            assertFalse("The artist opened as a title", exists(TestTags.TITLE_DETAIL_SCREEN))
        } else {
            Log.w(TAG, "No people in the search results: artist page not checked")
        }
    }

    @Test
    fun t4_providersTabShowsServicesAndTitles() {
        waitForHome()
        clickTab("Providers")
        waitFor("streaming services") { exists(TestTags.PROVIDERS_SCREEN) && count(TestTags.PROVIDER_ITEM) > 0 }
        settle()
        shot("09-providers")

        compose.onAllNodesWithTag(TestTags.PROVIDER_ITEM)[0].performClick()
        waitFor("the service's titles") {
            count(TestTags.PROVIDER_ITEM) == 0 &&
                (count(TestTags.TITLE_CARD) > 0 || textExists("No titles found on") || exists(TestTags.ERROR_RETRY))
        }
        settle()
        shot("10-provider-titles")
        assertFalse("The service's titles show an error", exists(TestTags.ERROR_RETRY))

        // Back closes the opened service first, not the tab.
        Espresso.pressBack()
        waitFor("the services again") { count(TestTags.PROVIDER_ITEM) > 0 }
    }

    @Test
    fun t5_signInTabShowsFourProviders() {
        waitForHome()
        // Signed out, the bar is Home, Providers and Sign in; while Watch Rooms is hidden
        // (Features.watchRooms) it has no Rooms tab.
        assertTrue("The bottom bar has no Home tab", tabExists("Home"))
        assertTrue("The bottom bar has no Sign in tab", tabExists("Sign in"))
        if (!Features.watchRooms) assertFalse("Watch Rooms is hidden but has a tab", tabExists("Rooms"))
        clickTab("Sign in")
        waitFor("the sign-in screen") { exists(TestTags.LOGIN_SCREEN) }
        for (provider in listOf("google", "microsoft", "facebook", "discord")) {
            compose.onNodeWithTag(TestTags.LOGIN_PROVIDER_PREFIX + provider).assertExists().assertIsEnabled()
        }
        settle()
        shot("11-sign-in")
    }

    /**
     * The Rooms tab loads its list (or says there are none). It never opens a room: that would
     * put a guest into a live room (spec §1.11).
     */
    @Test
    fun t5b_roomsTabShowsTheRooms() {
        assumeTrue("Watch Rooms is hidden (Features.watchRooms)", Features.watchRooms)
        waitForHome()
        clickTab("Rooms")
        waitFor("the Rooms list") {
            exists(TestTags.ROOMS_SCREEN) &&
                (count(TestTags.ROOM_CARD) > 0 || textExists("No rooms yet") || exists(TestTags.ERROR_RETRY))
        }
        settle()
        shot("11b-rooms")
        assertFalse("The Rooms list shows an error", exists(TestTags.ERROR_RETRY))
    }

    @Test
    fun t6_offlineShowsSavedTitle() {
        waitForHome()
        val (index, name) = openTitle(TestTags.TITLE_CARD) { !exists(TestTags.HOME_SCREEN) }
        Log.i(TAG, "Opened title \"$name\" from Home")

        // Cut the network while the title is open, go back, and open it again.
        networkCut = true
        SmokeDevice.setNetwork(false)
        if (!waitQuietly(OFFLINE_TIMEOUT_MS) { offlineBannerShown() }) {
            Log.w(TAG, "Still online with Wi-Fi and data off: turning on airplane mode")
            airplaneMode = true
            SmokeDevice.setAirplaneMode(true)
            waitFor("the offline banner") { offlineBannerShown() }
        }
        Espresso.pressBack()
        waitFor("Home again") {
            exists(TestTags.HOME_SCREEN) && !exists(TestTags.TITLE_DETAIL_SCREEN) && count(TestTags.TITLE_CARD) > index
        }
        settle()
        shot("12-offline-home")

        compose.onAllNodesWithTag(TestTags.TITLE_CARD)[index].performClick()
        waitFor("the saved title page") { exists(TestTags.TITLE_DETAIL_SCREEN) && exists(TestTags.TITLE_NAME) }
        assertEquals("The saved page is a different title", name, textOf(TestTags.TITLE_NAME))
        // The refresh fails offline: the page says it is the copy saved on the phone.
        waitFor("the saved-copy notice") { textExists("Saved copy") }
        settle()
        shot("13-offline-title")
    }

    // ── Steps ───────────────────────────────────────────────────────────────

    private fun waitForHome(timeoutMs: Long = TIMEOUT_MS) {
        waitFor("Home with title cards", timeoutMs) {
            exists(TestTags.HOME_SCREEN) && count(TestTags.TITLE_CARD) > 0
        }
    }

    /** Results for the search; a rate-limit answer is retried once after a pause. */
    private fun waitForSearchResults() {
        repeat(2) { attempt ->
            waitFor("search results") {
                count(TestTags.SEARCH_RESULT_TITLE) > 0 || exists(TestTags.ERROR_RETRY)
            }
            if (count(TestTags.SEARCH_RESULT_TITLE) > 0) return
            if (attempt == 0) {
                shot("04-search-error")
                Log.w(TAG, "The search failed or was rate-limited: trying again in 30 s")
                SystemClock.sleep(30_000)
                compose.onAllNodesWithTag(TestTags.ERROR_RETRY)[0].performClick()
            }
        }
        fail("The search for \"star\" showed no title results")
    }

    /**
     * Opens the first card tagged [cardTag] whose title page loads (a title the site has removed
     * since says so: go back and try the next one). [left] = the list screen is gone. Returns
     * the card's index and the title's name.
     */
    private fun openTitle(cardTag: String, left: () -> Boolean): Pair<Int, String> {
        for (index in 0 until 3) {
            compose.onAllNodesWithTag(cardTag)[index].performClick()
            waitFor("a title page") {
                left() && exists(TestTags.TITLE_DETAIL_SCREEN) &&
                    (exists(TestTags.TITLE_NAME) || exists(TestTags.NOT_AVAILABLE) || exists(TestTags.ERROR_RETRY))
            }
            if (exists(TestTags.TITLE_NAME)) {
                val name = textOf(TestTags.TITLE_NAME)
                assertTrue("The title page has no name", name.isNotBlank())
                settle()
                return index to name
            }
            assertFalse("The title page shows an error", exists(TestTags.ERROR_RETRY))
            Log.w(TAG, "Title $index isn't available: trying the next one")
            Espresso.pressBack()
            waitFor("the list again") { !exists(TestTags.TITLE_DETAIL_SCREEN) && count(cardTag) > index + 1 }
        }
        fail("None of the first three titles opened")
        error("unreachable")
    }

    /** A bottom navigation tab, by its label. */
    private fun clickTab(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
    }

    /** Whether the bottom bar has a tab labelled [label] (a node with the Tab role and that text). */
    private fun tabExists(label: String) =
        compose.onAllNodes(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .fetchSemanticsNodes().isNotEmpty()

    private fun offlineBannerShown() = textExists("You're offline")

    // ── Helpers ─────────────────────────────────────────────────────────────

    private fun exists(tag: String) = count(tag) > 0

    private fun count(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun textExists(text: String) =
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun textOf(tag: String): String =
        compose.onNodeWithTag(tag).fetchSemanticsNode().config
            .getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()

    /** Scrolls the lazy list that has an item with [key] to it; false when there is none. */
    private fun scrollToKey(key: Any): Boolean {
        val lists = compose.onAllNodes(hasScrollToKeyAction())
        val count = runCatching { lists.fetchSemanticsNodes().size }.getOrDefault(0)
        for (i in 0 until count) {
            if (runCatching { lists[i].performScrollToKey(key) }.isSuccess) return true
        }
        return false
    }

    private fun tagsStartingWith(prefix: String): List<String> =
        compose.onAllNodes(SemanticsMatcher("testTag starts with $prefix") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(prefix) == true
        }).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }

    /** Waits for [condition] (checked on the UI, errors while the UI changes count as "not yet"). */
    private fun waitFor(what: String, timeoutMs: Long = TIMEOUT_MS, condition: () -> Boolean) {
        if (!waitQuietly(timeoutMs, condition)) {
            throw AssertionError("Timed out after ${timeoutMs / 1000} s waiting for $what")
        }
    }

    private fun waitQuietly(timeoutMs: Long, condition: () -> Boolean): Boolean =
        try {
            compose.waitUntil(timeoutMs) { runCatching(condition).getOrDefault(false) }
            true
        } catch (e: ComposeTimeoutException) {
            false
        }

    /** Lets images load and animations end before a screenshot. */
    private fun settle() {
        compose.waitForIdle()
        SystemClock.sleep(SETTLE_MS)
        compose.waitForIdle()
    }

    private fun shot(name: String) = SmokeDevice.screenshot(name)

    private companion object {
        const val TAG = "SmokeTest"
        const val TIMEOUT_MS = 30_000L
        const val FIRST_LOAD_TIMEOUT_MS = 45_000L
        const val OFFLINE_TIMEOUT_MS = 20_000L
        const val SETTLE_MS = 2_500L
    }
}
