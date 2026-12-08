package com.watchwhatwhere.app

/**
 * Features that are in the code but switched off.
 *
 * Watch Rooms (spec F14) is hidden by the owner's decision of 2026-12-07: it is the only place the
 * app plays YouTube inside the app (trailers open in YouTube, see TitleDetailScreen), and it has
 * never been tried on a real phone. Its build package was also stopped before its final checks;
 * the state it reached is on the branch `wip/android-rooms` too.
 *
 * Switched off means: no Rooms tab, no room routes, no "YouTube" section in About & Legal, and
 * the smoke test checks that the bar has no Rooms tab and skips its Rooms check. Nothing of Rooms
 * runs either: only the Rooms screens (their ViewModels) use the room socket, rooms.php,
 * room_counts.php and the player WebView with its one-time cookie clear, and nothing starts them
 * at launch. The code, its unit tests and the bundled player page (`assets/rooms_player.html`)
 * stay. To turn it on, set [watchRooms] to true and do spec F14.0's device checks first.
 */
object Features {
    /** Not `const`: a compile-time constant would make the compiler flag the branches it guards. */
    val watchRooms: Boolean = false
}
