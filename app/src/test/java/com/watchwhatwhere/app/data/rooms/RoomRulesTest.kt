package com.watchwhatwhere.app.data.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F14.11: what each role may do in each host mode, and the People tab. */
class RoomRulesTest {

    private val owner = "12"
    private val guest = "guest_0123456789abcdef"

    private fun permissions(
        me: String = "7",
        mode: HostMode = HostMode.ANYONE,
        activeHost: String? = null,
        flags: RoleFlags = RoleFlags()
    ) = RoomPermissions(
        myUserId = me,
        isGuest = RoomIds.isGuest(me),
        ownerId = owner,
        hostMode = mode,
        activeHostId = activeHost,
        myFlags = flags
    )

    private val host = RoleFlags(isHost = true)
    private val mod = RoleFlags(isMod = true)

    @Test
    fun whoMayQueue() {
        for (mode in listOf(HostMode.ANYONE, HostMode.HOST_ONLY)) {
            assertTrue(permissions(mode = mode).canQueue)
            assertFalse(permissions(me = guest, mode = mode).canQueue)
        }
        assertFalse(permissions(mode = HostMode.APPROVED).canQueue)
        assertTrue(permissions(mode = HostMode.APPROVED, flags = host).canQueue)
        assertTrue(permissions(mode = HostMode.APPROVED, flags = mod).canQueue)
        assertTrue(permissions(me = owner, mode = HostMode.APPROVED).canQueue)
    }

    @Test
    fun whoMayPlayAQueueItem() {
        // anyone: whoever may queue, whoever the active host is; never the playing item.
        assertTrue(permissions(activeHost = "99").canPlayAt(index = 1, playingIndex = 0))
        assertFalse(permissions(activeHost = "99").canPlayAt(index = 0, playingIndex = 0))
        // hostonly / approved: only the active host, when there is one.
        assertFalse(permissions(mode = HostMode.HOST_ONLY, activeHost = "99").canPlayAt(1, 0))
        assertTrue(permissions(mode = HostMode.HOST_ONLY, activeHost = null).canPlayAt(1, 0))
        assertTrue(permissions(mode = HostMode.HOST_ONLY, activeHost = "7").canPlayAt(1, 0))
        assertFalse(permissions(mode = HostMode.APPROVED, activeHost = null).canPlayAt(1, 0))
        assertTrue(permissions(mode = HostMode.APPROVED, activeHost = "7", flags = host).canPlayAt(1, 0))
        assertFalse(permissions(me = guest, activeHost = null).canPlayAt(1, 0))
    }

    @Test
    fun whoMayRemove() {
        assertTrue(permissions().canRemove(index = 2, playingIndex = 0))
        assertFalse(permissions().canRemove(index = 0, playingIndex = 0))
        assertFalse(permissions(mode = HostMode.APPROVED).canRemove(2, 0))
        assertFalse(permissions(me = guest).canRemove(2, 0))
    }

    @Test
    fun theActiveHostIsNeverAGuest() {
        assertTrue(permissions(activeHost = "7").isActiveHost)
        assertFalse(permissions(activeHost = "99").isActiveHost)
        assertFalse(permissions(activeHost = null).isActiveHost)
        assertFalse(permissions(me = guest, activeHost = guest).isActiveHost)
    }

    @Test
    fun theOwnerAndModeratorsModerate() {
        assertTrue(permissions(me = owner).canModerate)
        assertTrue(permissions(flags = mod).canModerate)
        assertFalse(permissions(flags = host).canModerate)
        assertFalse(permissions().canModerate)
        assertFalse(permissions(me = guest, flags = mod).canModerate)
    }

    @Test
    fun ranksDecideWhoCanActOnWhom() {
        val asOwner = permissions(me = owner, flags = RoleFlags(isHost = true, isMod = true))
        val asMod = permissions(flags = mod)
        // The owner: everyone signed in but themself.
        assertTrue(asOwner.canActOn("8", targetIsOwner = false, targetRank = 2))
        assertTrue(asOwner.canActOn("8", targetIsOwner = false, targetRank = 0))
        assertFalse(asOwner.canActOn(owner, targetIsOwner = true, targetRank = 3))
        assertFalse(asOwner.canActOn(guest, targetIsOwner = false, targetRank = 0))
        // A moderator: lower ranks only, never the owner or themself.
        assertTrue(asMod.canActOn("8", targetIsOwner = false, targetRank = 1))
        assertTrue(asMod.canActOn("8", targetIsOwner = false, targetRank = 0))
        assertFalse(asMod.canActOn("8", targetIsOwner = false, targetRank = 2))
        assertFalse(asMod.canActOn(owner, targetIsOwner = true, targetRank = 3))
        assertFalse(asMod.canActOn("7", targetIsOwner = false, targetRank = 0))
        // An approved host or a member moderates nobody.
        assertFalse(permissions(flags = host).canActOn("8", targetIsOwner = false, targetRank = 0))
        assertEquals(3, asOwner.myRank)
        assertEquals(2, asMod.myRank)
        assertEquals(1, permissions(flags = host).myRank)
        assertEquals(0, permissions().myRank)
    }

    @Test
    fun makeActiveHost() {
        val asMod = permissions(flags = mod, activeHost = "8")
        assertTrue(asMod.canMakeHost("7"))
        assertTrue(asMod.canMakeHost("9"))
        assertFalse(asMod.canMakeHost("8"))
        assertFalse(asMod.canMakeHost(guest))
        assertFalse(permissions(activeHost = "8").canMakeHost("9"))
    }

    @Test
    fun membersPanelTogglesFollowTheRanks() {
        fun row(id: String, isOwner: Boolean = false, flags: RoleFlags = RoleFlags()) = ListedMember(id, "U$id", isOwner, flags)
        val asOwner = permissions(me = owner)
        val asMod = permissions(flags = mod)
        assertFalse(asOwner.canToggle(row(owner, isOwner = true, flags = RoleFlags(isHost = true, isMod = true))))
        assertTrue(asOwner.canToggle(row("8", flags = mod)))
        assertTrue(asOwner.canToggle(row("8", flags = RoleFlags(isBanned = true))))
        // Never on my own row; a moderator never on another moderator's.
        assertFalse(asMod.canToggle(row("7", flags = mod)))
        assertFalse(asMod.canToggle(row("8", flags = mod)))
        assertTrue(asMod.canToggle(row("8", flags = host)))
        assertTrue(asMod.canToggle(row("8")))
        assertFalse(permissions().canToggle(row("8")))
    }

    @Test
    fun chatNeedsAnAccountAndNoMute() {
        assertTrue(permissions().canChat)
        assertFalse(permissions(flags = RoleFlags(isMuted = true)).canChat)
        assertFalse(permissions(me = guest).canChat)
    }

    @Test
    fun peopleAreListedOnceInRankOrder() {
        fun member(id: String, name: String, flags: RoleFlags = RoleFlags(), client: String = id) =
            RoomMember(client, id, name, RoomsJson.DEFAULT_AVATAR, flags)
        val members = listOf(
            member(guest, "Guest"),
            member("30", "zed"),
            member("31", "Amy"),
            member("20", "Hal", host),
            member("21", "Mo", mod),
            member("22", "Max", RoleFlags(isHost = true, isMod = true, isMuted = true)),
            member(owner, "Sam", RoleFlags(isHost = true, isMod = true)),
            // The same user on a second device.
            member("31", "Amy", client = "second")
        )
        val people = RoomRules.people(members, ownerId = owner, activeHostId = "20", myUserId = "31", hidden = setOf("30", guest))
        assertEquals(listOf(owner, "22", "21", "20", "31", "30", guest), people.map { it.userId })

        val sam = people[0]
        assertEquals(listOf("Owner"), sam.tags)
        assertEquals("Sam, Owner", sam.description)
        val max = people[1]
        assertEquals(listOf("Mod", "Host", "Muted"), max.tags)
        val hal = people.first { it.userId == "20" }
        assertTrue(hal.isActiveHost)
        assertEquals("Hal, Host, active host", hal.description)
        val amy = people.first { it.userId == "31" }
        assertTrue(amy.isMe)
        assertEquals("Amy (you)", amy.displayName)
        assertEquals("Amy (you)", amy.description)
        val zed = people.first { it.userId == "30" }
        assertTrue(zed.isHidden)
        assertEquals("zed, messages hidden", zed.description)
        // Guests are never hidden or the active host.
        assertFalse(people.last().isHidden)
        assertTrue(people.last().isGuest)
    }

    @Test
    fun myFlagsComeFromTheMemberList() {
        val members = listOf(RoomMember("1", "7", "Me", RoomsJson.DEFAULT_AVATAR, RoleFlags(isMuted = true)))
        assertEquals(RoleFlags(isMuted = true), RoomRules.myFlags(members, "7"))
        assertEquals(RoleFlags(), RoomRules.myFlags(members, "8"))
        assertEquals(
            listOf("Owner", "Mod", "Host", "Muted", "Banned"),
            RoomRules.listedTags(ListedMember("12", "Sam", isOwner = true, flags = RoleFlags(true, true, true, true)))
        )
    }
}
