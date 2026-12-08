package com.watchwhatwhere.app.ui.screens

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * The Snackbar messages of My Lists, Edit profile and the public list and profile pages (spec
 * F10.2, §1.4): each shows once. Leaving the screen while it shows uses it up, so coming back
 * doesn't show it (or its Undo) again; only a rotation shows it again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MessageSnackbarsTest {

    /** The ViewModel's message, used up as ListsViewModel.messageShown does. */
    private val message = MutableStateFlow<ListsMessage?>(null)

    /** The text of every Snackbar shown, in order. */
    private val shownTexts = mutableListOf<String>()
    private var undos = 0

    private fun used(shown: ListsMessage) {
        message.compareAndSet(shown, null)
    }

    private val removed = ListsMessage("Removed “Dune” from “Faves”.", actionLabel = "Undo", onAction = { undos++ })

    /**
     * The screen in front: its Snackbar shows each message until [answer] says how it ended
     * (true: the action was tapped; false: its time was up); null: it is still showing.
     */
    private fun TestScope.screen(rotating: Boolean = false, answer: (ListsMessage) -> Boolean? = { null }) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            showMessages(
                messages = message,
                show = {
                    shownTexts += it.text
                    answer(it) ?: awaitCancellation()
                },
                shown = ::used,
                keepForRecreation = { rotating }
            )
        }

    @Test
    fun leavingTheScreenWhileItShowsUsesItUp() = runTest {
        message.value = removed
        val first = screen()
        // The user opens a title (or another tab) before the Snackbar ends.
        first.cancel()
        runCurrent()
        assertNull(message.value)

        // Back on My Lists: nothing again, and no stale Undo.
        screen(answer = { true })
        runCurrent()
        assertEquals(listOf(removed.text), shownTexts)
        assertEquals(0, undos)
    }

    @Test
    fun aRotationShowsItAgain() = runTest {
        message.value = removed
        val before = screen(rotating = true)
        before.cancel()
        runCurrent()
        assertSame(removed, message.value)

        // The recreated screen shows it again, and Undo still works there (once).
        screen(answer = { true })
        runCurrent()
        assertEquals(listOf(removed.text, removed.text), shownTexts)
        assertEquals(1, undos)
        assertNull(message.value)
    }

    @Test
    fun aMessageShownToTheEndIsUsedUpWithoutItsAction() = runTest {
        message.value = removed
        screen(answer = { false })
        runCurrent()
        assertNull(message.value)
        assertEquals(0, undos)
        assertEquals(listOf(removed.text), shownTexts)
    }

    @Test
    fun aNewerMessageReplacesTheOneShowing() = runTest {
        message.value = removed
        val saved = ListsMessage("Order saved.")
        // “Removed …” is still showing when “Order saved.” comes; that one shows to the end.
        screen(answer = { if (it === removed) null else false })
        runCurrent()
        message.value = saved
        runCurrent()
        assertEquals(listOf(removed.text, saved.text), shownTexts)
        assertNull(message.value)
        assertEquals(0, undos)
    }
}
