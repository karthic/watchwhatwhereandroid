package com.watchwhatwhere.app.data.repository

import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * The site refused an action and said why, e.g. {"success":false,"error":"Maximum of 10 share
 * lists allowed"} or {"success":false,"errors":["Invalid source"]} (HTTP 200). [message] is the
 * site's own text: show it to the user.
 */
class ServerMessageException(message: String) : Exception(message)

/**
 * A signed-in action got the reply the site gives when nobody is signed in (an empty body), and
 * the session check that followed confirmed it ([SessionProbe]).
 */
class NotSignedInException : Exception("You're signed out. Please sign in again.")

/**
 * A signed-in action got the site's empty "nobody is signed in" reply, but a session check says
 * the user is still signed in: the site couldn't do that action right now (for example a function
 * it has stopped running). The user stays signed in.
 */
class ActionUnavailableException : Exception("The site couldn't do that right now. Please try again later.")

/**
 * A public page (a list page, someone's watch or seen list) got an empty reply: the site doesn't
 * run that function right now. Not a sign-out: those pages need no account (spec §1.3).
 */
class ContentUnavailableException : Exception("The site couldn't load this right now. Please try again later.")

/** The site answered with something the app can't read (not the JSON it expects). */
class UnexpectedResponseException(message: String) : Exception(message)

/** The phone couldn't reach the site (offline, timeout, DNS, TLS...): retrying later can work. */
fun Throwable.isNetworkError(): Boolean = this is IOException

/** A short message for the user, in place of the raw exception text. */
fun Throwable.userMessage(): String = when (this) {
    is ServerMessageException -> message ?: "The site refused that."
    is NotSignedInException -> message ?: "Please sign in again."
    is ActionUnavailableException -> message ?: "The site couldn't do that right now. Please try again later."
    is ContentUnavailableException -> message ?: "The site couldn't load this right now. Please try again later."
    is SocketTimeoutException -> "The site took too long to answer. Please try again."
    is IOException -> "No connection. Check your network and try again."
    is HttpException -> when (code()) {
        403 -> "The site refused the request. Please try again."
        429 -> "Too many requests. Please wait a minute and try again."
        in 500..599 -> "The site is having trouble right now. Please try again later."
        else -> "Something went wrong (HTTP ${code()}). Please try again."
    }
    else -> "Something went wrong. Please try again."
}

/** Like runCatching, but never swallows coroutine cancellation. */
inline fun <T> resultOf(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
