package com.watchwhatwhere.app.data.rooms

/**
 * A joined room as the app knows it: the server's state from room_state, kept up to date by the
 * messages after it ([RoomReducer]). [myUserId] and [isGuest] come from auth_ok.
 */
data class RoomModel(
    val myUserId: String = "",
    val isGuest: Boolean = true,
    val room: RoomInfo? = null,
    val activeHostId: String? = null,
    val members: List<RoomMember> = emptyList(),
    val queue: List<QueueItem> = emptyList(),
    val currentQueueIndex: Int = -1,
    val playback: Playback = Playback.IDLE,
    val isFavorite: Boolean = false,
    val chat: ChatLog = ChatLog(),
    /** The welcome lines were added (once per visit; not again after a reconnect). */
    val welcomed: Boolean = false
) {
    val permissions: RoomPermissions
        get() = RoomPermissions(
            myUserId = myUserId,
            isGuest = isGuest,
            ownerId = room?.ownerId.orEmpty(),
            hostMode = room?.hostMode ?: HostMode.ANYONE,
            activeHostId = activeHostId,
            myFlags = RoomRules.myFlags(members, myUserId)
        )

    /** The queue index that plays now (−1: none). */
    val playingIndex: Int get() = if (playback.isIdle) -1 else currentQueueIndex

    fun withSystem(text: String): RoomModel = copy(chat = chat.system(text))
}

/** What the player should do after a message (spec F14.10.3). */
enum class PlayerAction {
    NONE,

    /** Apply the model to the player. */
    APPLY,

    /** Apply it only while the user is synced (playback_control). */
    APPLY_IF_SYNCED,

    /** A sync answer arrived: apply it and the user is synced again. */
    SYNCED
}

/** The model after a message, what the player should do, and whether the room ended for the user. */
data class Reduction(
    val model: RoomModel,
    val player: PlayerAction = PlayerAction.NONE,
    val end: RoomEnd? = null
)

/**
 * The room's state after each server message (spec F14.8-F14.11, Appendix B.2). Pure: [now] is
 * room time in seconds ([RoomClock]). Messages the room screen handles itself (auth_ok, error,
 * sync_request, members_list) leave the model as it is.
 */
object RoomReducer {

    fun reduce(model: RoomModel, message: ServerMessage, now: Double): Reduction {
        if (message is ServerMessage.RoomState) return roomState(model, message, now)
        if (message is ServerMessage.Kicked) return Reduction(model, end = RoomEnd.Kicked(message.message))
        // Nothing else means anything before the room's state arrived.
        val room = model.room ?: return Reduction(model)
        return when (message) {
            is ServerMessage.MembersUpdate -> {
                var next = model.copy(members = message.members)
                if (!message.silent) {
                    message.joined?.let { next = next.withSystem(RoomTexts.joined(it.name)) }
                    message.left?.let { next = next.withSystem(RoomTexts.left(it.name)) }
                }
                Reduction(next)
            }
            is ServerMessage.Chat -> Reduction(model.copy(chat = model.chat.message(message.chat)))
            is ServerMessage.Whisper -> Reduction(model.copy(chat = model.chat.whisper(message.whisper, model.myUserId)))
            is ServerMessage.QueueUpdate -> {
                val next = model.copy(queue = message.queue, currentQueueIndex = message.currentQueueIndex)
                if (message.queue.isEmpty()) {
                    // clear_queue (or the last unavailable video removed): the server is idle with
                    // no active host and says nothing more (decision D20).
                    Reduction(next.copy(playback = Playback.IDLE, activeHostId = null), PlayerAction.APPLY)
                } else {
                    Reduction(next)
                }
            }
            is ServerMessage.VideoLoaded -> Reduction(
                model.copy(
                    playback = Playback.loaded(message.videoId, message.title, message.queueIndex, message.startedAt, now),
                    currentQueueIndex = message.queueIndex
                ).withSystem(RoomTexts.nowPlaying(message.title)),
                PlayerAction.APPLY
            )
            is ServerMessage.PlaybackControl -> {
                val playback = when (message.action) {
                    "pause" -> model.playback.pausedAt(message.time, now)
                    "resume" -> model.playback.resumedAt(message.time, now)
                    else -> model.playback.seekedTo(message.time, now)
                }
                Reduction(model.copy(playback = playback), PlayerAction.APPLY_IF_SYNCED)
            }
            ServerMessage.VideoEnded -> Reduction(
                model.copy(playback = Playback.IDLE, activeHostId = null).withSystem(RoomTexts.VIDEO_ENDED),
                PlayerAction.APPLY
            )
            is ServerMessage.ActiveHostChanged -> {
                val next = model.copy(activeHostId = message.activeHostId)
                Reduction(message.activeHostName?.let { next.withSystem(RoomTexts.activeHost(it)) } ?: next)
            }
            is ServerMessage.SyncResponse -> {
                val playback = if (message.playing) model.playback.resumedAt(message.time, now)
                else model.playback.pausedAt(message.time, now)
                Reduction(model.copy(playback = playback).withSystem(RoomTexts.SYNCED), PlayerAction.SYNCED)
            }
            is ServerMessage.HostsUpdate -> Reduction(model.copy(room = room.copy(hostMode = message.hostMode)))
            is ServerMessage.UserRoleUpdated -> {
                val roles = message.roles ?: return Reduction(model)
                Reduction(model.copy(members = model.members.map { if (it.userId == message.userId) it.copy(flags = roles) else it }))
            }
            is ServerMessage.RoomRefreshed -> Reduction(
                model.copy(room = message.room.copy(hash = message.room.hash.ifEmpty { room.hash }))
            )
            else -> Reduction(model)
        }
    }

    /**
     * room_state, on joining and again after every reconnect: the whole state is replaced, the
     * past messages not shown yet are added, and the welcome lines come only the first time.
     */
    private fun roomState(model: RoomModel, message: ServerMessage.RoomState, now: Double): Reduction {
        var chat = model.chat
        if (!model.welcomed) {
            chat = chat.system(RoomTexts.welcome(message.room.name))
            if (message.room.description.isNotBlank()) chat = chat.system(message.room.description)
        }
        chat = chat.history(message.chatHistory)
        val next = model.copy(
            room = message.room,
            activeHostId = message.activeHostId,
            members = message.members,
            queue = message.queue,
            currentQueueIndex = message.currentQueueIndex,
            playback = Playback.of(message.currentVideo, now),
            isFavorite = message.isFavorite ?: false,
            chat = chat,
            welcomed = true
        )
        return Reduction(next, PlayerAction.APPLY)
    }
}
