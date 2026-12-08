package com.watchwhatwhere.app.data.rooms

import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** An open Rooms WebSocket. */
interface RoomSocket {
    /** Queue a text frame; false when the socket is closing or closed. */
    fun send(text: String): Boolean

    /** Close it normally (code 1000). Nothing is reported to the listener afterwards. */
    fun close()
}

/** What a [RoomSocket] reports, on OkHttp's thread. */
interface RoomSocketListener {
    fun onOpen()

    fun onMessage(text: String)

    /** The socket closed or failed ([error], null for a close by the server). Reported once. */
    fun onClosed(error: Throwable?)
}

/**
 * Opens the Rooms WebSocket (spec F14.3): wss://watchwhatwhere.com/websocket with the app's
 * OkHttp client (User-Agent, TLS settings) but without cookies: the server authenticates the
 * socket with a one-time token, never the session cookie, so the cookie never goes along. OkHttp
 * answers the server's pings by itself and pings every 25 s, so a dead connection is noticed.
 */
@Singleton
class RoomSocketFactory @Inject constructor(private val client: OkHttpClient) {

    private val socketClient: OkHttpClient by lazy {
        client.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .pingInterval(PING_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    fun open(listener: RoomSocketListener): RoomSocket {
        val closed = AtomicBoolean(false)
        val request = Request.Builder().url(RoomLinks.SOCKET_URL).build()
        val webSocket = socketClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (!closed.get()) listener.onOpen()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!closed.get()) listener.onMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(NORMAL_CLOSURE, null)
                if (closed.compareAndSet(false, true)) listener.onClosed(null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (closed.compareAndSet(false, true)) listener.onClosed(null)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (closed.compareAndSet(false, true)) listener.onClosed(t)
            }
        })
        return object : RoomSocket {
            override fun send(text: String): Boolean = !closed.get() && webSocket.send(text)

            override fun close() {
                if (closed.compareAndSet(false, true)) webSocket.close(NORMAL_CLOSURE, null)
            }
        }
    }

    private companion object {
        const val NORMAL_CLOSURE = 1000
        const val PING_SECONDS = 25L
    }
}
