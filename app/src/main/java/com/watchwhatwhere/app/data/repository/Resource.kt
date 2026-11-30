package com.watchwhatwhere.app.data.repository

/** Why a title or artist can't be shown. */
enum class NotAvailableReason {
    /** Hidden on the site (for example after a removal request) or no longer on it. */
    REMOVED,

    /** Adult content: never shown in the app (Google Play policy). */
    ADULT
}

/**
 * What a screen should show for one piece of public data, as emitted by the [TitleRepository]
 * flows. A page seen before first comes from the copy saved on the phone (instantly), then from
 * the server:
 *
 *  - no saved copy: [Loading], then [Data] (fresh), [NotAvailable] or [Failed];
 *  - with a saved copy: [Data] with savedAt set and refreshing = true, then either [Data]
 *    (fresh), [NotAvailable] (it was hidden or removed meanwhile: the saved copy is deleted), or
 *    the saved [Data] again with refreshError set (offline or server trouble: say "saved copy").
 *
 * The flow completes after its last emission. Collect it again to retry.
 */
sealed interface Resource<out T> {

    /** Nothing to show yet (no saved copy): the server is being asked. */
    data object Loading : Resource<Nothing>

    data class Data<out T>(
        val value: T,
        /** When the copy being shown was saved on this phone (epoch ms); null = fresh from the server. */
        val savedAt: Long? = null,
        /** A saved copy is shown while the server is asked for a fresh one. */
        val refreshing: Boolean = false,
        /** The refresh failed, so [value] is the saved copy. */
        val refreshError: Throwable? = null
    ) : Resource<T> {
        /** [value] is a copy saved on this phone, not fresh from the server. */
        val fromCache: Boolean get() = savedAt != null

        /** The fresh copy couldn't be fetched because the phone is offline or the site unreachable. */
        val offline: Boolean get() = refreshError?.isNetworkError() == true
    }

    /** Hidden, removed or adult: show "This title isn't available", never a saved copy. */
    data class NotAvailable(val reason: NotAvailableReason) : Resource<Nothing>

    /** Nothing to show: [error] says why (see [isNetworkError] and [userMessage]). */
    data class Failed(val error: Throwable) : Resource<Nothing> {
        val offline: Boolean get() = error.isNetworkError()
    }
}

/** The value when this is [Resource.Data], else null. */
val <T> Resource<T>.dataOrNull: T?
    get() = (this as? Resource.Data<T>)?.value

/** The same resource with [transform] applied to its value (if it has one). */
inline fun <T, R> Resource<T>.mapData(transform: (T) -> R): Resource<R> = when (this) {
    is Resource.Data -> Resource.Data(transform(value), savedAt, refreshing, refreshError)
    Resource.Loading -> Resource.Loading
    is Resource.NotAvailable -> this
    is Resource.Failed -> this
}
