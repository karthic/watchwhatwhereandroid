package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.cache.ResponseCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response

/** What a reply body (or a saved copy) turned out to be. */
sealed interface Parsed<out T> {
    data class Ok<out T>(val value: T) : Parsed<T>
    data class Gone(val reason: NotAvailableReason) : Parsed<Nothing>
}

/**
 * Cache-then-network loading of the site's public JSON (the one pattern every public screen
 * uses; see [Resource] for what is emitted). The server's own text is what gets saved, and only
 * after it was read successfully. A reply saying the item is gone (HTTP 404/410 or the site's
 * {"error":true}), or [present] deciding it must not be shown (adult), deletes the saved copy.
 * Network and server errors keep the saved copy and show it, marked with the error.
 */
class CachedLoader(
    private val cache: ResponseCache,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    /**
     * @param key cache key of this item.
     * @param fetch the request.
     * @param parse reads a reply body or a saved copy (throws when it can't).
     * @param notFound what HTTP 404/410 means (default: gone).
     * @param present last step before anything is shown, for both saved and fresh copies:
     *   filters (adult titles out) or turns the item into [Parsed.Gone].
     */
    fun <T> load(
        key: String,
        fetch: suspend () -> Response<ResponseBody>,
        parse: (String) -> Parsed<T>,
        notFound: Parsed<T> = Parsed.Gone(NotAvailableReason.REMOVED),
        present: suspend (T) -> Parsed<T> = { Parsed.Ok(it) }
    ): Flow<Resource<T>> = flow {
        // 1. The saved copy, at once.
        var shown: Resource.Data<T>? = null
        val entry = cache.get(key)
        if (entry != null) {
            val saved = try {
                when (val p = parse(entry.text)) {
                    is Parsed.Ok -> present(p.value)
                    is Parsed.Gone -> p
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null    // unreadable (older format): fetch again
            }
            when (saved) {
                is Parsed.Ok -> {
                    shown = Resource.Data(saved.value, savedAt = entry.savedAt, refreshing = true)
                    emit(shown)
                }
                is Parsed.Gone -> {
                    cache.remove(key)
                    emit(Resource.NotAvailable(saved.reason))
                    return@flow
                }
                null -> cache.remove(key)
            }
        }
        if (shown == null) emit(Resource.Loading)

        // 2. The server.
        val outcome: Parsed<T> = try {
            val response = fetch()
            when {
                response.code() == 404 || response.code() == 410 -> {
                    response.errorBody()?.close()
                    notFound
                }
                !response.isSuccessful -> {
                    response.errorBody()?.close()
                    throw HttpException(response)
                }
                else -> {
                    val text = response.body()?.use { it.string() } ?: ""
                    when (val p = parse(text)) {
                        is Parsed.Ok -> present(p.value).also { if (it is Parsed.Ok) cache.put(key, text) }
                        is Parsed.Gone -> p
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val saved = shown
            emit(if (saved != null) saved.copy(refreshing = false, refreshError = e) else Resource.Failed(e))
            return@flow
        }
        when (outcome) {
            is Parsed.Ok -> emit(Resource.Data(outcome.value))
            is Parsed.Gone -> {
                cache.remove(key)
                emit(Resource.NotAvailable(outcome.reason))
            }
        }
    }.flowOn(io)
}
