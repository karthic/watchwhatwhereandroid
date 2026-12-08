package com.watchwhatwhere.app.data.repository

import android.content.ContextWrapper
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.Review
import com.watchwhatwhere.app.data.model.ReviewReportReason
import com.watchwhatwhere.app.data.testJson
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

class ProfileRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** Every getdata.php POST the repository sent. */
    private val sent = mutableListOf<Map<String, String>>()

    /** The site's reply to a POST (an empty body is what it answers when nobody is signed in). */
    private var reply: (Map<String, String>) -> String = { """{"success":true}""" }

    /** Only postAction is used by these calls; a suspend call answered at once needs no coroutine. */
    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            if (method.name != "postAction") throw UnsupportedOperationException(method.name)
            @Suppress("UNCHECKED_CAST")
            val fields = args!![0] as Map<String, String>
            sent += fields
            reply(fields).toResponseBody()
        }
    ) as WatchWhatWhereApi

    /**
     * What the session check after an empty reply finds: by default that the session ended
     * (the real one is AuthRepository, tested in SessionChecksTest).
     */
    private var sessionAnswer: () -> Exception = { NotSignedInException() }
    private var sessionChecks = 0
    private val probe = object : SessionProbe {
        override suspend fun confirmNoSession(): Exception {
            sessionChecks++
            return sessionAnswer()
        }
    }

    /** Title ids the adult filter blocks. */
    private var blocked = longArrayOf()

    private fun repository() = ProfileRepository(
        api = api,
        json = testJson,
        adultFilter = AdultFilter(
            File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() }, seed = blocked
        ),
        sessionProbe = dagger.Lazy<SessionProbe> { probe },
        context = ContextWrapper(null)
    )

    private val memberReview = Review(author = "Sam", content = "Too long.", source = "user", tima = 1732900000L)

    // ── the change signal ─────────────────────────────────────────────────

    @Test
    fun everyAcceptedChangeMovesTheSignal() = runTest {
        val repo = repository()
        assertEquals(ProfileChanges(), repo.changes.value)
        assertTrue(repo.tagTitle("1", "list").isSuccess)
        assertTrue(repo.tagTitle("1", "star", extras = mapOf("star" to "4")).isSuccess)
        assertTrue(repo.submitReview("1", "Good").isSuccess)
        assertTrue(repo.deleteReview("1").isSuccess)
        assertTrue(repo.createList("Mine").isSuccess)
        assertTrue(repo.addToList("5", "1").isSuccess)
        assertTrue(repo.removeFromList("5", "1").isSuccess)
        assertTrue(repo.renameList("5", "Ours").isSuccess)
        assertTrue(repo.deleteList("5").isSuccess)
        assertEquals(ProfileChanges(tags = 2, reviews = 2, lists = 5), repo.changes.value)
        assertEquals(9, repo.changes.value.total)
    }

    @Test
    fun everyChangeSaysWhatItTouched() = runTest {
        val repo = repository()
        val start = repo.changes.value
        assertTrue(repo.tagTitle("1", "seen").isSuccess)
        assertEquals(setOf(ProfileChange.TAGS), repo.changes.value.kindsSince(start))
        val afterSeen = repo.changes.value
        assertTrue(repo.submitReview("1", "Good").isSuccess)
        // A review can't change the watchlist, seen or rated lists.
        assertEquals(setOf(ProfileChange.REVIEWS), repo.changes.value.kindsSince(afterSeen))
        val afterReview = repo.changes.value
        // A share goes to the default share list (a custom list), not to the tags.
        assertTrue(repo.shareTitle("1").isSuccess)
        assertTrue(repo.tagTitle("1", "share", "del").isSuccess)
        assertTrue(repo.renameList("5", "Ours").isSuccess)
        assertEquals(setOf(ProfileChange.LISTS), repo.changes.value.kindsSince(afterReview))
        assertEquals(ProfileChanges(tags = 1, reviews = 1, lists = 3), repo.changes.value)
        assertEquals(
            setOf(ProfileChange.TAGS, ProfileChange.REVIEWS, ProfileChange.LISTS),
            repo.changes.value.kindsSince(start)
        )
    }

    @Test
    fun refusedOrSignedOutChangesDontMoveIt() = runTest {
        val repo = repository()
        reply = { """{"success":false,"error":"Maximum of 10 share lists allowed"}""" }
        val refused = repo.createList("Mine").exceptionOrNull()
        assertTrue(refused is ServerMessageException)
        assertEquals("Maximum of 10 share lists allowed", refused?.userMessage())
        reply = { "" }
        assertTrue(repo.tagTitle("1", "seen").exceptionOrNull() is NotSignedInException)
        assertTrue(repo.submitReview("1", "Good").exceptionOrNull() is NotSignedInException)
        assertEquals(ProfileChanges(), repo.changes.value)
    }

    @Test
    fun readingDoesntMoveIt() = runTest {
        val repo = repository()
        reply = { """{"lists":[]}""" }
        assertTrue(repo.getUserLists().isSuccess)
        reply = { "[]" }
        assertTrue(repo.getTags("1").isSuccess)
        assertEquals(ProfileChanges(), repo.changes.value)
    }

    // ── reporting a review ────────────────────────────────────────────────

    @Test
    fun aReportSendsTheSitesFieldsAndChangesNothing() = runTest {
        val repo = repository()
        assertTrue(repo.reportReview(7217391, memberReview, ReviewReportReason.HARASSMENT).isSuccess)
        assertEquals(
            mapOf(
                "func" to "report", "do" to "put", "titleid" to "7217391", "reason" to "harassment",
                "author" to "Sam", "tima" to "1732900000"
            ),
            sent.single()
        )
        assertEquals(ProfileChanges(), repo.changes.value)
    }

    @Test
    fun aRefusedReportCarriesTheSitesMessage() = runTest {
        reply = { """{"success":false,"error":"You've reported a lot of reviews today. Please try again tomorrow."}""" }
        val error = repository().reportReview(1, memberReview, ReviewReportReason.SPAM).exceptionOrNull()
        assertTrue(error is ServerMessageException)
        assertEquals("You've reported a lot of reviews today. Please try again tomorrow.", error?.userMessage())
    }

    @Test
    fun aReportWhileSignedOutOnTheSiteIsNotSignedIn() = runTest {
        reply = { "" }
        val error = repository().reportReview(1, memberReview, ReviewReportReason.SPAM).exceptionOrNull()
        assertTrue(error is NotSignedInException)
    }

    @Test
    fun aReportTheSiteDoesntRunWhileSignedInIsUnavailableNotSignedOut() = runTest {
        // The c0 outage: func=report answers nothing, but the session check says signed in.
        reply = { "" }
        sessionAnswer = { ActionUnavailableException() }
        val error = repository().reportReview(1, memberReview, ReviewReportReason.SPAM).exceptionOrNull()
        assertTrue(error is ActionUnavailableException)
        assertEquals("The site couldn't do that right now. Please try again later.", error?.userMessage())
        assertEquals(1, sessionChecks)
    }

    @Test
    fun aRefusalWithTheSitesMessageNeedsNoSessionCheck() = runTest {
        reply = { """{"success":false,"error":"List not found"}""" }
        assertTrue(repository().addToList("5", "12").exceptionOrNull() is ServerMessageException)
        assertEquals(0, sessionChecks)
    }

    // ── your own review (spec §1.3: an empty reply is confirmed) ──────────

    @Test
    fun yourReviewIsTheRowsContent() = runTest {
        reply = { """{"id":"3","userid":"42","titleid":"1","content":"Loved it.","tima":"1732900000"}""" }
        assertEquals("Loved it.", repository().getUserReview("1").getOrThrow())
        assertEquals(mapOf("func" to "review", "do" to "get", "titleid" to "1"), sent.single())
    }

    @Test
    fun noReviewIsNull() = runTest {
        val repo = repository()
        // The site's answer without a review is the JSON string "[]" (json_encode twice).
        for (body in listOf("\"[]\"", "[]", "{}", "null")) {
            reply = { body }
            assertNull(body, repo.getUserReview("1").getOrThrow())
        }
        assertEquals(0, sessionChecks)
    }

    @Test
    fun anEmptyReviewReplyIsConfirmedWithASessionCheck() = runTest {
        reply = { "" }
        val repo = repository()
        assertTrue(repo.getUserReview("1").exceptionOrNull() is NotSignedInException)
        sessionAnswer = { ActionUnavailableException() }
        assertTrue(repo.getUserReview("1").exceptionOrNull() is ActionUnavailableException)
        assertEquals(2, sessionChecks)
    }

    @Test
    fun aReviewTheSiteCantIdentifyIsNotSent() = runTest {
        val result = repository().reportReview(1, memberReview.copy(tima = null), ReviewReportReason.SPAM)
        assertTrue(result.isFailure)
        assertTrue(sent.isEmpty())
    }

    // ── custom lists: remove, Undo, order (spec F10.1, F10.2) ─────────────

    @Test
    fun removeSendsDelitem() = runTest {
        assertTrue(repository().removeFromList("5", "12").isSuccess)
        assertEquals(
            mapOf("func" to "userlist", "do" to "del", "dowhat" to "delitem", "listid" to "5", "titleid" to "12"),
            sent.single()
        )
    }

    @Test
    fun undoSendsAdditemThenTheWholeOrder() = runTest {
        val repo = repository()
        assertTrue(repo.addToList("5", "12").isSuccess)
        assertTrue(repo.reorderList("5", listOf(7L, 12L, 30L)).isSuccess)
        assertEquals(
            listOf(
                mapOf("func" to "userlist", "do" to "put", "dowhat" to "additem", "listid" to "5", "titleid" to "12"),
                mapOf("func" to "userlist", "do" to "put", "dowhat" to "reorderlist", "listid" to "5", "order" to "[7,12,30]")
            ),
            sent
        )
        assertEquals(ProfileChanges(lists = 2), repo.changes.value)
    }

    @Test
    fun anEmptyOrderIsNotSent() = runTest {
        // The site refuses it ("Invalid order").
        val repo = repository()
        assertTrue(repo.reorderList("5", emptyList()).isFailure)
        assertTrue(sent.isEmpty())
        assertEquals(ProfileChanges(), repo.changes.value)
    }

    @Test
    fun listItemsKeepTheWholeOrderButShowNoBlockedTitles() = runTest {
        blocked = longArrayOf(7)
        reply = {
            """{"items":[{"id":"12","nama":"Twelve"},{"id":7,"nama":"Blocked"},{"id":30,"nama":"Thirty"},{"id":12,"nama":"Twelve"}]}"""
        }
        val list = repository().getListItems("5").getOrThrow()
        assertEquals(listOf(12L, 30L, 12L), list.items.map { it.id })
        assertEquals(listOf(12L, 7L, 30L), list.order)
        assertEquals(
            mapOf("func" to "userlist", "do" to "get", "dowhat" to "getitems", "listid" to "5"),
            sent.single()
        )
    }

    // ── custom lists: copy titles in (spec F10.6) ───────────────────────

    @Test
    fun copyInSendsCopyitemsAndReturnsTheCount() = runTest {
        val repo = repository()
        // PDO-style numeric string, then a number.
        reply = { """{"success":true,"count":"3"}""" }
        assertEquals(3, repo.copyItems("5", ListCopy.WATCHLIST).getOrThrow())
        reply = { """{"success":true,"count":0}""" }
        assertEquals(0, repo.copyItems("5", ListCopy.SEEN).getOrThrow())
        assertEquals(
            listOf(
                mapOf("func" to "userlist", "do" to "put", "dowhat" to "copyitems", "listid" to "5", "source" to "watchlist"),
                mapOf("func" to "userlist", "do" to "put", "dowhat" to "copyitems", "listid" to "5", "source" to "seen")
            ),
            sent
        )
        assertEquals(ProfileChanges(lists = 2), repo.changes.value)
    }

    @Test
    fun copyInFromAListSendsOnlyItsHash() = runTest {
        reply = { """{"success":true,"count":0}""" }
        val link = ListCopy.parseLink("https://www.watchwhatwhere.com/list/ABC123def/?ref=share#top")
        val hash = (link as ListCopy.Link.Hash).hash
        assertEquals(0, repository().copyItems("5", hash).getOrThrow())
        assertEquals("abc123def", sent.single()["source"])
    }

    @Test
    fun aRefusedCopyCarriesTheSitesText() = runTest {
        reply = { """{"success":false,"error":"List not found or is private"}""" }
        val repo = repository()
        val error = repo.copyItems("5", "abc123").exceptionOrNull()
        assertTrue(error is ServerMessageException)
        assertEquals("List not found or is private", error?.userMessage())
        assertEquals(ProfileChanges(), repo.changes.value)
        assertEquals(0, sessionChecks)
    }

    @Test
    fun anEmptyCopyReplyIsConfirmedWithASessionCheck() = runTest {
        reply = { "" }
        val repo = repository()
        assertTrue(repo.copyItems("5", ListCopy.WATCHLIST).exceptionOrNull() is NotSignedInException)
        assertEquals(1, sessionChecks)
        assertEquals(ProfileChanges(), repo.changes.value)
    }

    @Test
    fun anEmptyListIsNoItems() = runTest {
        reply = { "[]" }
        val list = repository().getListItems("5").getOrThrow()
        assertTrue(list.items.isEmpty())
        assertTrue(list.order.isEmpty())
    }

    // ── custom lists: privacy and empty (spec F10.4, F10.5) ──────────────

    @Test
    fun privacySendsUpdateprivacyWithOneOfTheThreeValues() = runTest {
        val repo = repository()
        for (privacy in listOf("private", "link", "public")) {
            assertTrue(repo.updatePrivacy("5", privacy).isSuccess)
        }
        assertEquals(
            listOf("private", "link", "public").map {
                mapOf("func" to "userlist", "do" to "put", "dowhat" to "updateprivacy", "listid" to "5", "privacy" to it)
            },
            sent
        )
        assertEquals(ProfileChanges(lists = 3), repo.changes.value)
    }

    @Test
    fun anUnknownPrivacyIsNeverSent() = runTest {
        // The site would store anything else as public.
        val repo = repository()
        assertTrue(repo.updatePrivacy("5", "friends").isFailure)
        assertTrue(repo.updatePrivacy("5", "").isFailure)
        assertTrue(sent.isEmpty())
        assertEquals(ProfileChanges(), repo.changes.value)
    }

    @Test
    fun emptySendsEmptylist() = runTest {
        val repo = repository()
        assertTrue(repo.clearList("5").isSuccess)
        assertEquals(
            mapOf("func" to "userlist", "do" to "del", "dowhat" to "emptylist", "listid" to "5"),
            sent.single()
        )
        assertEquals(ProfileChanges(lists = 1), repo.changes.value)
    }

    @Test
    fun aReorderSendsTheShownOrderThenTheHiddenTitles() = runTest {
        val repo = repository()
        val order = ListOrder.reorderToSend(listOf(30L, 12L), fullOrder = listOf(12L, 7L, 30L))
        assertTrue(repo.reorderList("5", order).isSuccess)
        assertEquals(
            mapOf("func" to "userlist", "do" to "put", "dowhat" to "reorderlist", "listid" to "5", "order" to "[30,12,7]"),
            sent.single()
        )
    }

    @Test
    fun anEmptyPrivacyOrEmptyReplyIsConfirmedWithASessionCheck() = runTest {
        reply = { "" }
        val repo = repository()
        assertTrue(repo.updatePrivacy("5", "public").exceptionOrNull() is NotSignedInException)
        sessionAnswer = { ActionUnavailableException() }
        assertTrue(repo.clearList("5").exceptionOrNull() is ActionUnavailableException)
        assertEquals(2, sessionChecks)
        assertEquals(ProfileChanges(), repo.changes.value)
    }

    // ── Edit profile (spec F12.1) ─────────────────────────────────────────

    @Test
    fun theProfileSettingsComeFromGetprofile() = runTest {
        reply = { """{"success":true,"profile":{"email":"ann@example.com","profilename":"Ann","watchprivacy":"0"}}""" }
        val repo = repository()
        val settings = repo.getProfileSettings().getOrThrow()
        assertEquals("Ann", settings.name)
        assertEquals(false, settings.watchPublic)
        assertEquals(mapOf("func" to "profile", "do" to "get", "dowhat" to "getprofile"), sent.single())
        // Reading isn't a change to the lists.
        assertEquals(ProfileChanges(), repo.changes.value)
    }

    @Test
    fun saveSendsOneUpdateprofileAndReadsTheSavedProfile() = runTest {
        reply = { """{"success":true,"profile":{"profilename":"Ann Lee","watchprivacy":"1","seenprivacy":"0","emailoptin":"0"}}""" }
        val form = ProfileForm("Ann Lee", watchPublic = true, seenPublic = false, emailOptIn = false)
        val saved = repository().updateProfile(form, photoBase64 = "AAAA").getOrThrow()
        assertEquals(form, saved.form("Ann"))
        assertEquals(
            mapOf(
                "func" to "profile", "do" to "get", "dowhat" to "updateprofile", "profilename" to "Ann Lee",
                "watchprivacy" to "1", "seenprivacy" to "0", "emailoptin" to "0", "profileimage" to "AAAA"
            ),
            sent.single()
        )
    }

    @Test
    fun aRefusedSaveCarriesAllTheSitesReasons() = runTest {
        reply = { """{"success":false,"errors":["Invalid image data","Image must be JPEG, PNG, GIF, or WebP"]}""" }
        val form = ProfileForm("Ann", watchPublic = true, seenPublic = true, emailOptIn = true)
        val error = repository().updateProfile(form, photoBase64 = "AAAA").exceptionOrNull()
        assertTrue(error is ServerMessageException)
        assertEquals("Invalid image data, Image must be JPEG, PNG, GIF, or WebP", error?.userMessage())
        assertEquals(0, sessionChecks)
    }

    @Test
    fun anEmptyProfileReplyIsConfirmedWithASessionCheck() = runTest {
        reply = { "" }
        val repo = repository()
        assertTrue(repo.getProfileSettings().exceptionOrNull() is NotSignedInException)
        sessionAnswer = { ActionUnavailableException() }
        val form = ProfileForm("Ann", watchPublic = true, seenPublic = true, emailOptIn = true)
        assertTrue(repo.updateProfile(form, photoBase64 = null).exceptionOrNull() is ActionUnavailableException)
        assertEquals(2, sessionChecks)
    }
}
