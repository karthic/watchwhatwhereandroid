package com.watchwhatwhere.app.data.rooms

/** The create and settings forms (spec F14.5, F14.12): limits, checks and the fields sent. */
object RoomForms {
    const val NAME_MAX = 100
    const val DESCRIPTION_MAX = 500
    const val PASSWORD_MAX = 50

    const val NAME_BLANK = "Enter a room name."
    const val NAME_TOO_LONG = "Room name is too long."
    const val PASSWORD_BLANK = "Enter a password for the private room."

    /** The name's problem, or null: blank, or over 100 characters or 100 UTF-8 bytes (the server's strlen). */
    fun nameError(name: String): String? {
        val trimmed = name.trim()
        return when {
            trimmed.isEmpty() -> NAME_BLANK
            trimmed.length > NAME_MAX || trimmed.toByteArray(Charsets.UTF_8).size > NAME_MAX -> NAME_TOO_LONG
            else -> null
        }
    }

    /**
     * The password's problem, or null. A private room needs one when it is created, or when a
     * public room is made private ([wasPrivate] false); a room that stays private keeps its own
     * when the field is left blank. The server trims it, so spaces alone are blank.
     */
    fun passwordError(form: RoomForm, password: String, wasPrivate: Boolean): String? =
        if (form.isPrivate && !wasPrivate && password.trim().isEmpty()) PASSWORD_BLANK else null

    /** createroom's fields. */
    fun createFields(form: RoomForm, password: String): Map<String, String> =
        mapOf("dowhat" to "createroom") + formFields(form, password)

    /** updateroom's fields (a blank password keeps the current one; a public room has none). */
    fun updateFields(hash: String, form: RoomForm, password: String): Map<String, String> =
        mapOf("dowhat" to "updateroom", "hash" to hash) + formFields(form, password)

    private fun formFields(form: RoomForm, password: String): Map<String, String> = mapOf(
        "nama" to form.name.trim(),
        "description" to form.description.trim(),
        "privacy" to if (form.isPrivate) "private" else "public",
        "host_mode" to form.hostMode.key,
        "password" to if (form.isPrivate) password.trim() else ""
    )
}

/** Adding a playlist to the queue (spec F14.9, decision D19). */
object QueueAdd {
    /** ws_server.py MAX_QUEUE. */
    const val MAX_QUEUE = 500

    const val NOT_A_LINK = "Paste a YouTube video or playlist link."
    const val ALREADY_QUEUED = "This video is already in the queue"
    const val NO_VIDEOS = "No videos found in playlist"
    const val PLAYLIST_FAILED = "❌ Failed to load playlist"

    /**
     * The playlist's videos to send ([toAdd], in its order), how many were [duplicates] (already
     * queued, or listed twice) and how many were [leftOut] so the queue stays at 500.
     */
    data class Plan(val toAdd: List<PlaylistVideo>, val duplicates: Int, val leftOut: Int, val total: Int)

    fun plan(videos: List<PlaylistVideo>, queue: List<QueueItem>): Plan {
        val seen = queue.mapTo(HashSet()) { it.videoId }
        val fresh = ArrayList<PlaylistVideo>()
        var duplicates = 0
        for (video in videos) {
            if (seen.add(video.videoId)) fresh += video else duplicates++
        }
        val room = (MAX_QUEUE - queue.size).coerceAtLeast(0)
        val toAdd = fresh.take(room)
        return Plan(toAdd, duplicates, fresh.size - toAdd.size, videos.size)
    }

    /** The system line after an import. */
    fun message(plan: Plan): String {
        if (plan.toAdd.isEmpty() && plan.leftOut == 0 && plan.duplicates > 0) {
            return "📋 All ${plan.total} videos from this playlist are already in the queue"
        }
        return buildString {
            append("📋 Added ").append(plan.toAdd.size).append(if (plan.toAdd.size == 1) " video" else " videos")
            append(" from playlist")
            if (plan.duplicates > 0) {
                append(" (").append(plan.duplicates).append(if (plan.duplicates == 1) " duplicate" else " duplicates")
                append(" skipped)")
            }
            if (plan.leftOut > 0) append(" (").append(plan.leftOut).append(" left out: the queue holds 500 videos)")
        }
    }

    /** The line when youtube.php refused the playlist ([reason] its text, or none). */
    fun refused(reason: String?): String = "❌ " + (reason?.takeIf { it.isNotBlank() } ?: NO_VIDEOS)
}
