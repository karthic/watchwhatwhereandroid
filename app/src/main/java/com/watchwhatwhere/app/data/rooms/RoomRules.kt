package com.watchwhatwhere.app.data.rooms

import java.util.Locale

/**
 * What the user may do in a room (spec F14.11), from the same rules ws_server.py checks: controls
 * the server would refuse are not offered (decision D34). [myFlags] are the user's own flags
 * from the online member list (all false when the user isn't listed yet).
 */
data class RoomPermissions(
    val myUserId: String,
    val isGuest: Boolean,
    val ownerId: String,
    val hostMode: HostMode,
    val activeHostId: String?,
    val myFlags: RoleFlags
) {
    val isOwner: Boolean get() = !isGuest && myUserId.isNotEmpty() && myUserId == ownerId

    /** Queue, remove and clear (ws_server.py is_host). */
    val canQueue: Boolean
        get() = !isGuest && when (hostMode) {
            HostMode.ANYONE, HostMode.HOST_ONLY -> true
            HostMode.APPROVED -> isOwner || myFlags.isHost || myFlags.isMod
        }

    /** The one whose player drives the room. */
    val isActiveHost: Boolean get() = !isGuest && activeHostId != null && activeHostId == myUserId

    /** The owner and moderators moderate. */
    val canModerate: Boolean get() = !isGuest && (isOwner || myFlags.isMod)

    /** Owner 3, moderator 2, approved host 1, member 0. */
    val myRank: Int get() = RoomRules.rank(isOwner, myFlags.isMod, myFlags.isHost)

    /** Chat and whispers: signed in and not muted. */
    val canChat: Boolean get() = !isGuest && !myFlags.isMuted

    /** Play queue item [index] (not the one playing; in hostonly/approved only the active host, when there is one). */
    fun canPlayAt(index: Int, playingIndex: Int): Boolean =
        canQueue && index != playingIndex &&
            (hostMode == HostMode.ANYONE || activeHostId == null || activeHostId == myUserId)

    /** Remove queue item [index] (not the one playing). */
    fun canRemove(index: Int, playingIndex: Int): Boolean = canQueue && index != playingIndex

    /**
     * Moderate [userId] (roles, mute, ban, kick): a signed-in member who is not me and not the
     * owner, and, for a moderator, of a lower rank ([targetRank]).
     */
    fun canActOn(userId: String, targetIsOwner: Boolean, targetRank: Int): Boolean =
        canModerate && !RoomIds.isGuest(userId) && userId != myUserId && !targetIsOwner &&
            (isOwner || targetRank < myRank)

    /** Make [userId] the active host: moderators, for a signed-in member online who isn't already. */
    fun canMakeHost(userId: String): Boolean =
        canModerate && !RoomIds.isGuest(userId) && userId != activeHostId

    /** A toggle on a row of the Members panel (its own flags give its rank). */
    fun canToggle(row: ListedMember): Boolean =
        canActOn(row.userId, row.isOwner, RoomRules.rank(row.isOwner, row.flags.isMod, row.flags.isHost))
}

/** Someone online in the room, once however many devices they use (People tab, spec F14.11). */
data class RoomPerson(
    val userId: String,
    val name: String,
    val picture: String,
    val isOwner: Boolean,
    val flags: RoleFlags,
    val isGuest: Boolean,
    val isActiveHost: Boolean,
    val isMe: Boolean,
    val isHidden: Boolean
) {
    val rank: Int get() = RoomRules.rank(isOwner, flags.isMod, flags.isHost)

    /** “Owner”, else “Mod” and “Host” as they apply, then “Muted”. */
    val tags: List<String>
        get() = buildList {
            if (isOwner) {
                add("Owner")
            } else {
                if (flags.isMod) add("Mod")
                if (flags.isHost) add("Host")
            }
            if (flags.isMuted) add("Muted")
        }

    /** The name as shown: “ (you)” after my own. */
    val displayName: String get() = if (isMe) "$name (you)" else name

    /** TalkBack: “<name>, <tags>, active host” (and “messages hidden”). */
    val description: String
        get() = buildList {
            add(displayName)
            addAll(tags)
            if (isActiveHost) add("active host")
            if (isHidden) add("messages hidden")
        }.joinToString(", ")
}

object RoomRules {
    fun rank(isOwner: Boolean, isMod: Boolean, isHost: Boolean): Int = when {
        isOwner -> 3
        isMod -> 2
        isHost -> 1
        else -> 0
    }

    /**
     * The People tab: each user once (the server lists every connection), owner first, then
     * moderators, approved hosts, members and guests, each group by name.
     */
    fun people(
        members: List<RoomMember>,
        ownerId: String,
        activeHostId: String?,
        myUserId: String,
        hidden: Set<String>
    ): List<RoomPerson> = members
        .distinctBy { it.userId }
        .map { member ->
            val guest = member.isGuest
            RoomPerson(
                userId = member.userId,
                name = member.name,
                picture = member.picture,
                isOwner = !guest && member.userId == ownerId,
                flags = member.flags,
                isGuest = guest,
                isActiveHost = !guest && member.userId == activeHostId,
                isMe = member.userId == myUserId,
                isHidden = !guest && member.userId in hidden
            )
        }
        .sortedWith(compareBy<RoomPerson> { group(it) }.thenBy { it.name.lowercase(Locale.ROOT) }.thenBy { it.userId })

    private fun group(person: RoomPerson): Int = when {
        person.isOwner -> 0
        person.isGuest -> 4
        person.flags.isMod -> 1
        person.flags.isHost -> 2
        else -> 3
    }

    /** The user's own flags in the online member list (all false when not listed). */
    fun myFlags(members: List<RoomMember>, myUserId: String): RoleFlags =
        members.firstOrNull { it.userId == myUserId }?.flags ?: RoleFlags()

    /** Tags of a Members panel row: “Owner”, “Mod”, “Host”, “Muted”, “Banned”. */
    fun listedTags(row: ListedMember): List<String> = buildList {
        if (row.isOwner) add("Owner")
        if (row.flags.isMod) add("Mod")
        if (row.flags.isHost) add("Host")
        if (row.flags.isMuted) add("Muted")
        if (row.flags.isBanned) add("Banned")
    }
}
