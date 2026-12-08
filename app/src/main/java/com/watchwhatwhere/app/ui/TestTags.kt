package com.watchwhatwhere.app.ui

/**
 * Modifier.testTag names used by the instrumented smoke tests (app/src/androidTest). Screens
 * set these on the matching elements; keep the names stable.
 */
object TestTags {
    const val HOME_SCREEN = "home_screen"
    const val HOME_SEARCH = "home_search"
    const val HOME_BROWSE_PREFIX = "home_browse_"      // + type key, e.g. home_browse_movie
    const val HOME_EXPLORE_LISTS = "home_explore_lists" // the Community Lists chip after the browse chips
    const val HOME_EXPLORE_UNMATCHED = "home_explore_unmatched" // the Unmatched Titles chip after it
    const val TITLE_CARD = "title_card"                // every poster card in any list/grid/row
    const val BROWSE_SCREEN = "browse_screen"
    const val GENRE_CHIP_PREFIX = "genre_chip_"         // + genre name
    const val SEARCH_FIELD = "search_field"
    const val SEARCH_RESULT_TITLE = "search_result_title"
    const val SEARCH_RESULT_ARTIST = "search_result_artist"
    const val TITLE_DETAIL_SCREEN = "title_detail_screen"
    const val TITLE_NAME = "title_name"
    const val WATCH_OPTION = "watch_option"            // each where-to-watch entry
    const val ARTIST_SCREEN = "artist_screen"
    const val PRODUCTION_COMPANY = "production_company" // each company on a title page
    const val PROVIDERS_SCREEN = "providers_screen"
    const val PROVIDER_ITEM = "provider_item"
    const val LOGIN_SCREEN = "login_screen"
    const val LOGIN_PROVIDER_PREFIX = "login_provider_" // + google|microsoft|facebook|discord
    const val ROOMS_SCREEN = "rooms_screen"            // the Rooms tab
    const val ROOM_CARD = "room_card"                  // each room in the Rooms list
    const val ERROR_RETRY = "error_retry"
    const val NOT_AVAILABLE = "not_available"           // hidden/removed or adult title/artist
}
