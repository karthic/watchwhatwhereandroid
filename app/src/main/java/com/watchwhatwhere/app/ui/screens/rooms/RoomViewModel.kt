package com.watchwhatwhere.app.ui.screens.rooms

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.ActionUnavailableException
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.NotSignedInException
import com.watchwhatwhere.app.data.repository.ServerMessageException
import com.watchwhatwhere.app.data.repository.accountKey
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.data.rooms.ChatLog
import com.watchwhatwhere.app.data.rooms.ChatRateGuard
import com.watchwhatwhere.app.data.rooms.ChatRow
import com.watchwhatwhere.app.data.rooms.ClientMessages
import com.watchwhatwhere.app.data.rooms.EchoWindow
import com.watchwhatwhere.app.data.rooms.HostMode
import com.watchwhatwhere.app.data.rooms.JoinErrorAction
import com.watchwhatwhere.app.data.rooms.JoinRoomOutcome
import com.watchwhatwhere.app.data.rooms.JoinStage
import com.watchwhatwhere.app.data.rooms.ListedMember
import com.watchwhatwhere.app.data.rooms.PlayState
import com.watchwhatwhere.app.data.rooms.PlaybackDecisions
import com.watchwhatwhere.app.data.rooms.PlayerAction
import com.watchwhatwhere.app.data.rooms.PlayerCommand
import com.watchwhatwhere.app.data.rooms.PlayerErrorGuard
import com.watchwhatwhere.app.data.rooms.PlayerErrors
import com.watchwhatwhere.app.data.rooms.PlayerEvent
import com.watchwhatwhere.app.data.rooms.PlayerStates
import com.watchwhatwhere.app.data.rooms.PlayerStatus
import com.watchwhatwhere.app.data.rooms.PlaylistRefusedException
import com.watchwhatwhere.app.data.rooms.QueueAdd
import com.watchwhatwhere.app.data.rooms.RoomClock
import com.watchwhatwhere.app.data.rooms.RoomEnd
import com.watchwhatwhere.app.data.rooms.RoomFlow
import com.watchwhatwhere.app.data.rooms.RoomForm
import com.watchwhatwhere.app.data.rooms.RoomForms
import com.watchwhatwhere.app.data.rooms.RoomLinks
import com.watchwhatwhere.app.data.rooms.RoomModel
import com.watchwhatwhere.app.data.rooms.RoomPrefs
import com.watchwhatwhere.app.data.rooms.RoomReducer
import com.watchwhatwhere.app.data.rooms.RoomSocket
import com.watchwhatwhere.app.data.rooms.RoomSocketFactory
import com.watchwhatwhere.app.data.rooms.RoomSocketListener
import com.watchwhatwhere.app.data.rooms.RoomTexts
import com.watchwhatwhere.app.data.rooms.RoomToken
import com.watchwhatwhere.app.data.rooms.RoomsJson
import com.watchwhatwhere.app.data.rooms.RoomsNotLoggedInException
import com.watchwhatwhere.app.data.rooms.RoomsRepository
import com.watchwhatwhere.app.data.rooms.ServerMessage
import com.watchwhatwhere.app.data.rooms.YouTubeLinks
import com.watchwhatwhere.app.data.rooms.RoomMessages
import com.watchwhatwhere.app.ui.screens.ListsMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import kotlin.math.ceil
import kotlin.math.max

/** What the Room screen shows (spec F14.6). */
sealed interface RoomPhase {
    /**
     * Preparing, connecting, authenticating or joining before the room shows: “Connecting to
     * room…”, or, while a reconnect attempt waits or runs, “Disconnected — reconnecting…”.
     */
    data class Opening(val reconnecting: Boolean = false) : RoomPhase

    /** A private room: the password screen ([joining] while joinroom runs). */
    data class Password(val error: String? = null, val joining: Boolean = false) : RoomPhase

    /** The site couldn't be reached while opening: “Connection error”. */
    data object OpenFailed : RoomPhase

    /** Every reconnect attempt failed before the room ever showed. */
    data object Disconnected : RoomPhase

    data class Ended(val end: RoomEnd) : RoomPhase

    /** The room shows (also while it reconnects: see [RoomConnection]). */
    data object Joined : RoomPhase
}

/** The connection of a room that shows (the banner, spec F14.7). */
enum class RoomConnection { LIVE, RECONNECTING, DISCONNECTED, REJOINING }

/** The moderators' Members panel (spec F14.11): one page of one filter. */
data class MembersPanel(
    val filter: String = "all",
    val page: Int = 0,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val rows: List<ListedMember> = emptyList(),
    val total: Int = 0
) {
    val pages: Int get() = max(1, ceil(total / MEMBERS_PAGE_SIZE.toDouble()).toInt())

    companion object {
        const val MEMBERS_PAGE_SIZE = 20
        val FILTERS = listOf("all" to "All", "mods" to "Mods", "hosts" to "Hosts", "banned" to "Banned", "muted" to "Muted")
    }
}

/** The owner's “Room settings” sheet (spec F14.12). [password] is kept in memory only. */
data class SettingsSheet(
    val form: RoomForm,
    val wasPrivate: Boolean,
    val password: String = "",
    val nameError: String? = null,
    val passwordError: String? = null,
    val error: String? = null,
    val saving: Boolean = false,
    val deleting: Boolean = false,
    val confirmDelete: Boolean = false
) {
    val busy: Boolean get() = saving || deleting
}

/** Whom the next message is whispered to. */
data class WhisperTarget(val userId: String, val name: String)

/** The room screen closes; [message] is for the Rooms list (“Room deleted.”). */
data class RoomClose(val message: String?)

data class RoomUiState(
    val phase: RoomPhase = RoomPhase.Opening(),
    val connection: RoomConnection = RoomConnection.LIVE,
    /** The room's name from joinroom, before room_state brings it. */
    val roomName: String? = null,
    val model: RoomModel = RoomModel(),
    /** Playback follows the room (the sync chip, spec F14.10.4). */
    val synced: Boolean = true,
    val playerFailed: Boolean = false,
    /** Changes when the player must be made again (Retry, a crashed WebView). */
    val playerGeneration: Int = 0,
    val favoriteBusy: Boolean = false,
    /** At the chat limit: Send is off and “Slow down! Too many messages.” shows. */
    val slowDown: Boolean = false,
    val whisperTarget: WhisperTarget? = null,
    /** The password screen's field (memory only: never saved). */
    val password: String = "",
    val queueInput: String = "",
    val queueError: String? = null,
    /** A title fetch or a playlist import runs. */
    val queueBusy: Boolean = false,
    val playlistLoading: Boolean = false,
    /** New chat messages while the Chat tab isn't showing. */
    val unread: Int = 0,
    val members: MembersPanel? = null,
    val settings: SettingsSheet? = null
)

/**
 * One watch room (spec F14.6-F14.14): the open flow (joinroom, a fresh one-time token, the
 * WebSocket, auth, join_room), the room's state ([RoomReducer]), synced playback through the
 * player page, chat, queue, moderation, reconnects and the background rules. The socket lives
 * here, so it survives rotation; the player WebView is made again with the activity and reports
 * through [onPlayerPoll]. Everything runs on the main thread.
 */
@HiltViewModel
class RoomViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: RoomsRepository,
    private val socketFactory: RoomSocketFactory,
    private val authRepository: AuthRepository,
    private val prefs: RoomPrefs,
    network: NetworkStatus
) : ViewModel() {

    /** The room (the route's argument, lower-case hex). */
    val hash: String = savedStateHandle.get<String>(ARG_HASH)?.trim()?.lowercase(Locale.ROOT).orEmpty()

    private val _state = MutableStateFlow(RoomUiState(settings = restoreSettings()))
    val state: StateFlow<RoomUiState> = _state.asStateFlow()

    /** Users whose chat messages are hidden on this device (spec F14.14). */
    val hiddenUsers: StateFlow<Set<String>> = prefs.hiddenUsers

    val isOnline: StateFlow<Boolean> = network.isOnline

    private val _close = MutableStateFlow<RoomClose?>(null)
    /** Set when the screen must close (another account, the room deleted). */
    val close: StateFlow<RoomClose?> = _close.asStateFlow()

    private val _message = MutableStateFlow<ListsMessage?>(null)
    /** A Snackbar (“Messages from <name> are hidden.” with Undo). */
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    private val commands = Channel<PlayerCommand>(Channel.UNLIMITED)
    /** What the player page should do, for the player view showing now. */
    val playerCommands: Flow<PlayerCommand> = commands.receiveAsFlow()

    // ── connection ──────────────────────────────────────────────────────────

    private enum class Stage { IDLE, CONNECTING, AUTHENTICATING, JOINING, JOINED }

    private sealed interface Signal {
        val serial: Int

        data class Opened(override val serial: Int) : Signal
        data class Text(override val serial: Int, val text: String) : Signal
        data class Closed(override val serial: Int) : Signal
    }

    private val signals = Channel<Signal>(Channel.UNLIMITED)
    private var socket: RoomSocket? = null
    /** Events of older sockets are ignored. */
    private var socketSerial = 0
    private var stage = Stage.IDLE
    private var token: RoomToken? = null
    private var authRetried = false
    private var asGuest = false
    /** The account the connection belongs to (null: a guest). */
    private var connectedAs: String? = null
    /** The room showed in this visit (reconnects keep it). */
    private var everJoined = false
    /** The current reconnect attempt (0: none). */
    private var attempt = 0
    /** Left because the screen stayed in the background (rejoins when it starts again). */
    private var suspended = false
    private var started = false
    /** A real stop (not a rotation) happened: the next start resumes playback. */
    private var resumeOnStart = false
    private var clockOffset = 0.0

    private var openJob: Job? = null
    private var reconnectJob: Job? = null
    private var graceJob: Job? = null
    private var syncTimeoutJob: Job? = null
    private var membersTimeoutJob: Job? = null
    private var membersRefreshJob: Job? = null
    private var slowDownJob: Job? = null
    private var readyTimeoutJob: Job? = null
    private var queueJob: Job? = null
    private var favoriteJob: Job? = null
    private var settingsJob: Job? = null

    /** The user tapped one of this screen's sign-in buttons: signing in reopens the room as the account. */
    private var signInRequested: Boolean
        get() = savedStateHandle.get<Boolean>(KEY_SIGN_IN) == true
        set(value) {
            savedStateHandle[KEY_SIGN_IN] = value
        }

    // ── player ──────────────────────────────────────────────────────────────

    private val echo = EchoWindow()
    private val errorGuard = PlayerErrorGuard()
    private val rateGuard = ChatRateGuard()
    private var lastPlayer: PlayerStatus? = null
    /** A player page is loading and hasn't said it is ready (the 15 s limit runs while started). */
    private var pageLoading = false
    private var playerReady = false
    /** The video the app last asked the player to load (its video until it reports another). */
    private var requestedVideoId: String? = null
    private var endedSentFor: String? = null
    /** A load at a start of 1 s or more: checked once the duration is known (already over?). */
    private var endCheck: Pair<String, Double>? = null
    private var syncPending = false
    private var chatVisible = true

    init {
        viewModelScope.launch {
            for (signal in signals) onSignal(signal)
        }
        if (!RoomLinks.isHash(hash)) {
            _state.update { it.copy(phase = RoomPhase.Ended(RoomEnd.NotFound)) }
        } else {
            viewModelScope.launch {
                authRepository.authState
                    .filter { it !is AuthState.Unknown }
                    .map { accountOf(it) }
                    .distinctUntilChanged()
                    .collectIndexed { index, account -> if (index == 0) prepare(account) else onAccountChanged(account) }
            }
            // Back online on the “Connection error” screen: try again by itself.
            viewModelScope.launch {
                isOnline.drop(1).filter { it }.collect {
                    if (started && _state.value.phase == RoomPhase.OpenFailed) prepare(accountOf(authRepository.authState.value))
                }
            }
        }
    }

    // ── screen lifecycle ────────────────────────────────────────────────────

    /** The screen started (ON_START): resume within the grace period, or rejoin after it. */
    fun onStart() {
        started = true
        graceJob?.cancel()
        graceJob = null
        if (_close.value != null) return
        if (pageLoading && !_state.value.playerFailed) startReadyTimeout()
        if (suspended) {
            suspended = false
            resumeOnStart = false
            if (everJoined) {
                attempt = 1
                _state.update { it.copy(connection = RoomConnection.REJOINING) }
                connect(asGuest)
            } else {
                prepare(accountOf(authRepository.authState.value))
            }
            return
        }
        if (resumeOnStart) {
            resumeOnStart = false
            if (stage == Stage.JOINED) {
                apply()
                val model = _state.value.model
                if (!model.permissions.isActiveHost && model.playback.state == PlayState.PLAYING) requestSync()
            }
        }
    }

    /**
     * The screen stopped (ON_STOP; the app went to the background, a browser tab or sign-in
     * covers it). A rotation is ignored. The player pauses without telling the room; after
     * [GRACE_MS] the app leaves the room (decision D15).
     */
    fun onStop(changingConfigurations: Boolean) {
        if (changingConfigurations) return
        started = false
        resumeOnStart = true
        readyTimeoutJob?.cancel()
        if (stage == Stage.JOINED) {
            echo.open(SystemClock.elapsedRealtime())
            commands.trySend(PlayerCommand.Pause)
        }
        // No reconnects while stopped.
        if (reconnectJob?.isActive == true) suspendNow()
        graceJob?.cancel()
        graceJob = viewModelScope.launch {
            delay(GRACE_MS)
            if (!started) suspendNow()
        }
    }

    /** “Back to Rooms”: leave on purpose. */
    fun leave() {
        closeSocket(sendLeave = true)
        stage = Stage.IDLE
        cancelConnectionJobs()
    }

    // ViewModel.onCleared is empty (@EmptySuper): nothing to call after leaving.
    override fun onCleared() {
        leave()
    }

    // ── open flow (spec F14.6) ──────────────────────────────────────────────

    /** “Try again” on “Connection error”. */
    fun retryOpen() = prepare(accountOf(authRepository.authState.value))

    /** “Try again” on “Cannot join room” (from Connecting). */
    fun retryJoin() {
        attempt = 0
        setPhase(RoomPhase.Opening())
        connect(asGuest)
    }

    /** “Rejoin” after every reconnect attempt failed: attempt 1 at once. */
    fun rejoin() {
        if (stage != Stage.IDLE || reconnectJob?.isActive == true) return
        attempt = 1
        if (everJoined) _state.update { it.copy(connection = RoomConnection.RECONNECTING) }
        else setPhase(RoomPhase.Opening(reconnecting = true))
        connect(asGuest)
    }

    fun setPassword(password: String) {
        _state.update { it.copy(password = password) }
    }

    /** “Join room” on the password screen. */
    fun submitPassword() {
        val phase = _state.value.phase as? RoomPhase.Password ?: return
        if (phase.joining) return
        val password = _state.value.password.trim()
        if (password.isEmpty()) return
        setPhase(phase.copy(joining = true, error = null))
        openJob?.cancel()
        openJob = viewModelScope.launch {
            repository.joinRoom(hash, password).fold(
                onSuccess = { name ->
                    _state.update { it.copy(password = "", roomName = name ?: it.roomName) }
                    connect(guest = false)
                },
                onFailure = { e -> joinRoomFailed(e, fromPassword = true) }
            )
        }
    }

    /** One of this screen's sign-in buttons was tapped: once signed in, the room opens as the account. */
    fun requestSignIn() {
        signInRequested = true
    }

    private fun prepare(account: String?) {
        if (_close.value != null) return
        closeSocket(sendLeave = true)
        cancelConnectionJobs()
        stage = Stage.IDLE
        connectedAs = account
        everJoined = false
        attempt = 0
        suspended = false
        _state.update { it.copy(phase = RoomPhase.Opening(), connection = RoomConnection.LIVE, members = null) }
        if (account == null) {
            connect(guest = true)
            return
        }
        openJob = viewModelScope.launch {
            repository.joinRoom(hash, "").fold(
                onSuccess = { name ->
                    _state.update { it.copy(roomName = name ?: it.roomName) }
                    connect(guest = false)
                },
                onFailure = { e -> joinRoomFailed(e, fromPassword = false) }
            )
        }
    }

    private suspend fun joinRoomFailed(error: Throwable, fromPassword: Boolean) {
        when (val outcome = RoomFlow.joinRoomOutcome(error)) {
            JoinRoomOutcome.Connect -> connect(guest = false)
            is JoinRoomOutcome.AskPassword -> {
                if (fromPassword) _state.update { it.copy(password = "") }
                setPhase(RoomPhase.Password(error = outcome.error))
            }
            JoinRoomOutcome.NotFound -> end(RoomEnd.NotFound)
            JoinRoomOutcome.NotLoggedIn -> {
                // Go on as a guest whatever the check finds (it signs the app out when the
                // session ended); the connection is a guest's from here, so that is no account change.
                connectedAs = null
                repository.confirmNoSession()
                connect(guest = true)
            }
            JoinRoomOutcome.NetworkError ->
                if (fromPassword) setPhase(RoomPhase.Password(error = CONNECTION_ERROR_TRY_AGAIN))
                else setPhase(RoomPhase.OpenFailed)
            is JoinRoomOutcome.Refused ->
                if (fromPassword) {
                    _state.update { it.copy(password = "") }
                    setPhase(RoomPhase.Password(error = outcome.message))
                } else {
                    end(RoomEnd.CannotJoin(outcome.message, canRetry = false))
                }
        }
    }

    /** A fresh token, then the socket (decision D16). */
    private fun connect(guest: Boolean) {
        closeSocket(sendLeave = false)
        asGuest = guest
        authRetried = false
        stage = Stage.CONNECTING
        openJob?.cancel()
        openJob = viewModelScope.launch {
            val fresh = fetchToken().getOrElse {
                connectFailed()
                return@launch
            }
            useToken(fresh)
            openSocket()
        }
    }

    /** getauth (getguestauth for a guest); “Not logged in” is checked, then the token is a guest's. */
    private suspend fun fetchToken(): Result<RoomToken> {
        if (asGuest) return repository.guestToken()
        val result = repository.memberToken()
        if (result.exceptionOrNull() is RoomsNotLoggedInException) {
            connectedAs = null
            asGuest = true
            repository.confirmNoSession()
            return repository.guestToken()
        }
        return result
    }

    private fun useToken(fresh: RoomToken) {
        token = fresh
        clockOffset = RoomClock.offsetSeconds(fresh.serverDateMillis, fresh.receivedAtMillis)
    }

    private fun openSocket() {
        val serial = ++socketSerial
        stage = Stage.CONNECTING
        socket = socketFactory.open(object : RoomSocketListener {
            override fun onOpen() {
                signals.trySend(Signal.Opened(serial))
            }

            override fun onMessage(text: String) {
                signals.trySend(Signal.Text(serial, text))
            }

            override fun onClosed(error: Throwable?) {
                signals.trySend(Signal.Closed(serial))
            }
        })
    }

    private fun onSignal(signal: Signal) {
        if (signal.serial != socketSerial || socket == null) return
        when (signal) {
            is Signal.Opened -> {
                stage = Stage.AUTHENTICATING
                token?.let { send(ClientMessages.auth(it.token)) }
            }
            is Signal.Text -> RoomMessages.parse(signal.text)?.let(::onServerMessage)
            is Signal.Closed -> onSocketClosed()
        }
    }

    private fun onServerMessage(message: ServerMessage) {
        when (message) {
            is ServerMessage.AuthOk -> if (stage == Stage.AUTHENTICATING) {
                stage = Stage.JOINING
                _state.update { it.copy(model = it.model.copy(myUserId = message.userId, isGuest = message.isGuest)) }
                send(ClientMessages.joinRoom(hash))
            }
            is ServerMessage.Error -> onServerError(message.message)
            is ServerMessage.RoomState -> if (stage == Stage.JOINING || stage == Stage.JOINED) onRoomState(message)
            is ServerMessage.Kicked -> end(RoomEnd.Kicked(message.message))
            is ServerMessage.SyncRequest -> if (stage == Stage.JOINED) answerSync(message.requester)
            is ServerMessage.MembersList -> if (stage == Stage.JOINED) onMembersList(message)
            // Before room_state nothing else is about this visit.
            else -> if (stage == Stage.JOINED) reduce(message)
        }
    }

    private fun onRoomState(message: ServerMessage.RoomState) {
        stage = Stage.JOINED
        attempt = 0
        everJoined = true
        suspended = false
        syncPending = false
        syncTimeoutJob?.cancel()
        reconnectJob?.cancel()
        _state.update {
            it.copy(phase = RoomPhase.Joined, connection = RoomConnection.LIVE, synced = true, roomName = message.room.name)
        }
        reduce(message)
    }

    private fun onServerError(message: String) {
        when (stage) {
            Stage.AUTHENTICATING -> if (message == RoomFlow.INVALID_TOKEN) retryAuth() else joinFailedWith(message)
            Stage.JOINING -> joinFailedWith(message)
            Stage.JOINED -> when (val action = RoomFlow.joinError(message, JoinStage.JOINED)) {
                is JoinErrorAction.End -> end(action.end)
                is JoinErrorAction.Notice -> {
                    addSystem(action.text)
                    // No host to sync from: play from the room's state instead (spec F14.10.4).
                    if (message == RoomTexts.NO_HOST_TO_SYNC && syncPending) {
                        syncPending = false
                        syncTimeoutJob?.cancel()
                        apply()
                    }
                }
                JoinErrorAction.Retry -> attemptFailed()
            }
            else -> Unit
        }
    }

    /** “Invalid or expired auth token”: a new token, once, on the same socket; a second failure reconnects. */
    private fun retryAuth() {
        if (authRetried) {
            attemptFailed()
            return
        }
        authRetried = true
        val serial = socketSerial
        openJob?.cancel()
        openJob = viewModelScope.launch {
            val fresh = fetchToken().getOrElse {
                if (serial == socketSerial) attemptFailed()
                return@launch
            }
            if (serial != socketSerial || socket == null) return@launch
            useToken(fresh)
            send(ClientMessages.auth(fresh.token))
        }
    }

    private fun joinFailedWith(message: String) {
        val joinStage = if (everJoined || attempt > 0) JoinStage.RECONNECT else JoinStage.FIRST_OPEN
        when (val action = RoomFlow.joinError(message, joinStage)) {
            JoinErrorAction.Retry -> attemptFailed()
            is JoinErrorAction.End -> end(action.end)
            is JoinErrorAction.Notice -> addSystem(action.text)
        }
    }

    private fun onSocketClosed() {
        val was = stage
        socket = null
        socketSerial++
        stage = Stage.IDLE
        if (_close.value != null || _state.value.phase is RoomPhase.Ended) return
        val firstOpen = !everJoined && attempt == 0
        if (firstOpen && (was == Stage.CONNECTING || was == Stage.AUTHENTICATING)) setPhase(RoomPhase.OpenFailed)
        else attemptFailed()
    }

    /** The token request of a connection failed. */
    private fun connectFailed() {
        stage = Stage.IDLE
        if (!everJoined && attempt == 0) setPhase(RoomPhase.OpenFailed) else attemptFailed()
    }

    /**
     * A connection or reconnect attempt failed: the next one follows the schedule (1, 2, 4, 8,
     * 16, 30, 30, 30 s; network coming back skips the wait), and after the 8th the room is
     * Disconnected until “Rejoin”. Never while the screen is stopped.
     */
    private fun attemptFailed() {
        closeSocket(sendLeave = false)
        stage = Stage.IDLE
        if (_state.value.phase is RoomPhase.Ended || _close.value != null) return
        if (!started) {
            suspendNow()
            return
        }
        attempt++
        if (attempt > RoomFlow.MAX_RECONNECT_ATTEMPTS) {
            attempt = 0
            if (everJoined) _state.update { it.copy(connection = RoomConnection.DISCONNECTED) }
            else setPhase(RoomPhase.Disconnected)
            return
        }
        if (everJoined) _state.update { it.copy(connection = RoomConnection.RECONNECTING) }
        else setPhase(RoomPhase.Opening(reconnecting = true))
        val waitMs = RoomFlow.reconnectDelaySeconds(attempt) * 1000L
        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            withTimeoutOrNull(waitMs) { isOnline.dropWhile { it }.first { it } }
            connect(asGuest)
        }
    }

    /** Leave the room for the background (or a failure while stopped); [onStart] rejoins. */
    private fun suspendNow() {
        val phase = _state.value.phase
        if (phase !is RoomPhase.Joined && phase !is RoomPhase.Opening) return
        closeSocket(sendLeave = true)
        cancelConnectionJobs()
        stage = Stage.IDLE
        suspended = true
    }

    /** The room ended for the user: nothing reconnects. */
    private fun end(end: RoomEnd) {
        closeSocket(sendLeave = true)
        stage = Stage.IDLE
        cancelConnectionJobs()
        suspended = false
        clearSettings()
        _state.update { it.copy(phase = RoomPhase.Ended(end), members = null, settings = null, whisperTarget = null) }
        commands.trySend(PlayerCommand.Stop)
    }

    /** Signed out, the session ended or another account: this screen belonged to the old one. */
    private fun onAccountChanged(account: String?) {
        if (_close.value != null || account == connectedAs) return
        if (connectedAs == null && account != null && signInRequested) {
            signInRequested = false
            prepare(account)
            return
        }
        leave()
        _close.value = RoomClose(null)
    }

    private fun closeSocket(sendLeave: Boolean) {
        val current = socket ?: return
        if (sendLeave && stage == Stage.JOINED) current.send(ClientMessages.leaveRoom())
        current.close()
        socket = null
        socketSerial++
    }

    private fun cancelConnectionJobs() {
        openJob?.cancel()
        reconnectJob?.cancel()
        syncTimeoutJob?.cancel()
        membersTimeoutJob?.cancel()
        membersRefreshJob?.cancel()
        syncPending = false
    }

    private fun send(text: String): Boolean = socket?.send(text) == true

    // ── the room's state ────────────────────────────────────────────────────

    private fun reduce(message: ServerMessage) {
        val before = _state.value.model
        val reduction = RoomReducer.reduce(before, message, serverNow())
        reduction.end?.let {
            end(it)
            return
        }
        val after = reduction.model
        val fresh = if (chatVisible) 0 else newMessages(before.chat, after.chat, after.myUserId)
        _state.update { it.copy(model = after, unread = if (chatVisible) 0 else it.unread + fresh) }
        if (message is ServerMessage.VideoLoaded || after.playback.videoId != before.playback.videoId) {
            endedSentFor = null
            endCheck = null
        }
        when (reduction.player) {
            PlayerAction.NONE -> Unit
            PlayerAction.APPLY -> apply()
            PlayerAction.APPLY_IF_SYNCED -> if (_state.value.synced) apply()
            PlayerAction.SYNCED -> {
                syncPending = false
                syncTimeoutJob?.cancel()
                _state.update { it.copy(synced = true) }
                apply()
            }
        }
        val permissions = after.permissions
        // Lost the moderator role: the Members panel closes (spec F14.11).
        if (_state.value.members != null && !permissions.canModerate) closeMembers()
        if (_state.value.settings != null && !permissions.isOwner) closeSettings()
        if (_state.value.whisperTarget != null && !permissions.canChat) cancelWhisper()
    }

    /** Chat messages and whispers from others that arrived between [before] and [after] and show. */
    private fun newMessages(before: ChatLog, after: ChatLog, myUserId: String): Int {
        val hidden = hiddenUsers.value
        return after.rows.count { row ->
            row.seq >= before.nextSeq && ChatLog.isVisible(row, hidden) && when (row) {
                is ChatRow.Message -> row.userId != myUserId
                is ChatRow.Whisper -> !row.mine
                is ChatRow.System -> false
            }
        }
    }

    private fun addSystem(text: String) {
        _state.update { it.copy(model = it.model.withSystem(text)) }
    }

    private fun setPhase(phase: RoomPhase) {
        _state.update { it.copy(phase = phase) }
    }

    /** Room time (seconds): the device clock corrected by the server's Date ([RoomClock]). */
    private fun serverNow(): Double = System.currentTimeMillis() / 1000.0 + clockOffset

    // ── player (spec F14.10, Appendix C) ────────────────────────────────────

    /** The player page (re)loads: nothing is loaded in it yet. */
    fun onPlayerPageLoading() {
        pageLoading = true
        playerReady = false
        requestedVideoId = null
        lastPlayer = null
        endCheck = null
        if (_state.value.playerFailed) _state.update { it.copy(playerFailed = false) }
        if (started) startReadyTimeout()
    }

    /** “Retry” after the player failed: the player is made again. */
    fun retryPlayer() {
        _state.update { it.copy(playerFailed = false, playerGeneration = it.playerGeneration + 1) }
    }

    /** The WebView's renderer is gone: a new player, which applies the room when ready. */
    fun onPlayerGone() {
        _state.update { it.copy(playerGeneration = it.playerGeneration + 1) }
    }

    /** No WebView on this phone (missing or updating): the player can't show. */
    fun onPlayerUnavailable() {
        playerFailed()
    }

    fun webViewCookiesCleared(): Boolean = prefs.webViewCookiesCleared

    fun markWebViewCookiesCleared() {
        prefs.webViewCookiesCleared = true
    }

    /** A `ww.poll()` result (every 250 ms while the screen is started). */
    fun onPlayerPoll(status: PlayerStatus) {
        lastPlayer = status
        for (event in status.events) onPlayerEvent(event)
        checkAlreadyOver(status)
    }

    private fun onPlayerEvent(event: PlayerEvent) {
        when (event) {
            PlayerEvent.Ready -> {
                pageLoading = false
                playerReady = true
                readyTimeoutJob?.cancel()
                if (_state.value.playerFailed) _state.update { it.copy(playerFailed = false) }
                // The page loaded what it was asked to (or nothing): the poll says which.
                requestedVideoId = null
                if (stage == Stage.JOINED) apply()
            }
            PlayerEvent.ApiError -> playerFailed()
            is PlayerEvent.StateChange -> onPlayerState(event.state, event.time)
            is PlayerEvent.Error -> onPlayerError(event.code)
        }
    }

    private fun startReadyTimeout() {
        readyTimeoutJob?.cancel()
        readyTimeoutJob = viewModelScope.launch {
            delay(PLAYER_READY_TIMEOUT_MS)
            if (!playerReady) playerFailed()
        }
    }

    private fun playerFailed() {
        pageLoading = false
        readyTimeoutJob?.cancel()
        _state.update { it.copy(playerFailed = true) }
    }

    private fun onPlayerState(state: Int, time: Double) {
        val nowMs = SystemClock.elapsedRealtime()
        val echoOpen = echo.isOpen(nowMs)
        echo.onPlayerState(state)
        if (stage != Stage.JOINED) return
        val model = _state.value.model
        val permissions = model.permissions
        if (state == PlayerStates.PLAYING) errorGuard.onPlaying()
        if (state == PlayerStates.ENDED) {
            if (permissions.isActiveHost) reportEnded()
            return
        }
        val report = PlaybackDecisions.hostReport(state, echoOpen, permissions.isActiveHost)
        if (report != null) {
            if (model.playback.isIdle) return
            send(ClientMessages.playbackControl(report, time))
            // The server tells everyone else: the host's own model takes the same change.
            val now = serverNow()
            val playback = if (report == "pause") model.playback.pausedAt(time, now) else model.playback.resumedAt(time, now)
            _state.update { it.copy(model = it.model.copy(playback = playback)) }
            return
        }
        if (_state.value.synced && PlaybackDecisions.drifted(state, echoOpen, permissions.isActiveHost, model.playback.isIdle)) {
            _state.update { it.copy(synced = false) }
        }
    }

    /** The active host's player ended the video: the room plays the next one (once per video). */
    private fun reportEnded() {
        val videoId = _state.value.model.playback.videoId ?: return
        if (endedSentFor == videoId) return
        endedSentFor = videoId
        send(ClientMessages.videoEnded())
    }

    /** After a load at 1 s or more: a video already over is reported as ended (the website's check). */
    private fun checkAlreadyOver(status: PlayerStatus) {
        val (videoId, start) = endCheck ?: return
        if (status.videoId != videoId || status.duration <= 0.0) return
        endCheck = null
        if (stage == Stage.JOINED && _state.value.model.permissions.isActiveHost &&
            PlaybackDecisions.alreadyOver(start, status.duration)
        ) {
            reportEnded()
        }
    }

    private fun onPlayerError(code: Int) {
        if (stage != Stage.JOINED) return
        addSystem(PlayerErrors.text(code))
        val model = _state.value.model
        val videoId = model.playback.videoId
        val mayReport = errorGuard.onError(videoId)
        if (!model.permissions.isActiveHost) return
        if (!mayReport) {
            errorGuard.takeNotice()?.let(::addSystem)
            return
        }
        val removes = PlayerErrors.removesVideo(code)
        addSystem(if (removes) PlayerErrors.REMOVING else PlayerErrors.SKIPPING)
        viewModelScope.launch {
            delay(PlayerErrors.REPORT_DELAY_MS)
            val now = _state.value.model
            if (stage == Stage.JOINED && now.permissions.isActiveHost && now.playback.videoId == videoId) {
                send(if (removes) ClientMessages.videoUnavailable() else ClientMessages.videoEnded())
            }
        }
    }

    /** Make the player show the room's playback (spec F14.10.3). */
    private fun apply() {
        val nowMs = SystemClock.elapsedRealtime()
        val playback = _state.value.model.playback
        val videoId = playback.videoId
        if (playback.isIdle || videoId == null) {
            echo.open(nowMs)
            requestedVideoId = null
            endCheck = null
            commands.trySend(PlayerCommand.Stop)
            return
        }
        val position = playback.expectedPosition(serverNow())
        val player = lastPlayer
        val playerVideo = requestedVideoId ?: player?.videoId
        if (!playerReady || player == null || playerVideo != videoId) {
            echo.openForLoad(nowMs)
            requestedVideoId = videoId
            endCheck = if (position >= 1.0) videoId to position else null
            commands.trySend(PlayerCommand.Load(videoId, position, playback.state == PlayState.PLAYING))
            return
        }
        echo.open(nowMs)
        val state = player.state
        if (playback.state == PlayState.PLAYING) {
            if (PlaybackDecisions.isOff(player.time, position)) commands.trySend(PlayerCommand.Seek(position))
            if (state != PlayerStates.PLAYING) commands.trySend(PlayerCommand.Play)
        } else {
            if (state == PlayerStates.PLAYING || state == PlayerStates.BUFFERING) commands.trySend(PlayerCommand.Pause)
            // seekTo would start a cued video; the cue already starts at the right place.
            val cued = state == null || state == PlayerStates.CUED || state == PlayerStates.UNSTARTED
            if (!cued && PlaybackDecisions.isOff(player.time, playback.anchorPos)) {
                commands.trySend(PlayerCommand.Seek(playback.anchorPos))
            }
        }
    }

    /** The sync chip: synced again, and the room's host is asked where it is (5 s, then the room's state). */
    fun requestSync() {
        if (stage != Stage.JOINED) return
        _state.update { it.copy(synced = true) }
        if (!send(ClientMessages.requestSync())) {
            apply()
            return
        }
        syncPending = true
        syncTimeoutJob?.cancel()
        syncTimeoutJob = viewModelScope.launch {
            delay(SYNC_TIMEOUT_MS)
            if (syncPending) {
                syncPending = false
                apply()
            }
        }
    }

    /** The server asks this phone where the video is (for someone who tapped Sync). */
    private fun answerSync(requester: String) {
        val player = lastPlayer ?: return
        if (!started || !playerReady || player.videoId == null) return
        send(ClientMessages.syncResponse(requester, player.time, player.state == PlayerStates.PLAYING))
    }

    // ── chat (spec F14.8) ───────────────────────────────────────────────────

    /** Send [text] as a chat message, or a whisper in whisper mode. True when it went out (clear the field). */
    fun sendChat(text: String): Boolean {
        val message = text.trim().take(MAX_CHAT_LENGTH)
        if (message.isEmpty() || stage != Stage.JOINED) return false
        if (!_state.value.model.permissions.canChat) return false
        val nowMs = SystemClock.elapsedRealtime()
        if (!rateGuard.canSend(nowMs)) {
            updateSlowDown(nowMs)
            return false
        }
        val target = _state.value.whisperTarget
        val frame = if (target != null) ClientMessages.whisper(target.userId, message) else ClientMessages.chat(message)
        if (!send(frame)) return false
        rateGuard.record(nowMs)
        if (target != null) _state.update { it.copy(whisperTarget = null) }
        updateSlowDown(nowMs)
        return true
    }

    /** Whisper mode: the next message goes to [userId] only. */
    fun startWhisper(userId: String, name: String) {
        val permissions = _state.value.model.permissions
        if (!permissions.canChat || userId == permissions.myUserId) return
        _state.update { it.copy(whisperTarget = WhisperTarget(userId, name)) }
    }

    fun cancelWhisper() {
        _state.update { it.copy(whisperTarget = null) }
    }

    /** Whether the Chat tab is what the user sees (new messages count as unread otherwise). */
    fun chatShown(shown: Boolean) {
        chatVisible = shown
        if (shown && _state.value.unread != 0) _state.update { it.copy(unread = 0) }
    }

    private fun updateSlowDown(nowMs: Long) {
        val next = rateGuard.nextAllowedAt(nowMs)
        _state.update { it.copy(slowDown = next != null) }
        slowDownJob?.cancel()
        if (next != null) {
            slowDownJob = viewModelScope.launch {
                delay((next - nowMs).coerceAtLeast(1L))
                updateSlowDown(SystemClock.elapsedRealtime())
            }
        }
    }

    // ── queue (spec F14.9) ──────────────────────────────────────────────────

    fun setQueueInput(text: String) {
        _state.update { it.copy(queueInput = text, queueError = null) }
    }

    /** “Add”: a video (with its title) or a whole playlist. */
    fun addToQueue() {
        val state = _state.value
        if (state.queueBusy || stage != Stage.JOINED || !state.model.permissions.canQueue) return
        val text = state.queueInput.trim()
        if (text.isEmpty()) return
        val videoId = YouTubeLinks.videoId(text)
        if (videoId != null) {
            if (state.model.queue.any { it.videoId == videoId }) {
                _state.update { it.copy(queueError = QueueAdd.ALREADY_QUEUED) }
                return
            }
            _state.update { it.copy(queueBusy = true, queueError = null) }
            queueJob = viewModelScope.launch {
                val title = repository.videoTitle(videoId) ?: RoomsJson.DEFAULT_VIDEO_TITLE
                val sent = send(ClientMessages.queueVideo(videoId, title))
                _state.update { it.copy(queueBusy = false, queueInput = if (sent) "" else it.queueInput) }
            }
            return
        }
        val playlistId = YouTubeLinks.playlistId(text)
        if (playlistId == null) {
            _state.update { it.copy(queueError = QueueAdd.NOT_A_LINK) }
            return
        }
        _state.update { it.copy(queueBusy = true, playlistLoading = true, queueError = null) }
        queueJob = viewModelScope.launch {
            val line = repository.playlist(playlistId).fold(
                onSuccess = { videos ->
                    if (videos.isEmpty()) {
                        QueueAdd.refused(null)
                    } else {
                        val plan = QueueAdd.plan(videos, _state.value.model.queue)
                        plan.toAdd.forEach { send(ClientMessages.queueVideo(it.videoId, it.title)) }
                        QueueAdd.message(plan)
                    }
                },
                onFailure = { e -> if (e is PlaylistRefusedException) QueueAdd.refused(e.reason) else QueueAdd.PLAYLIST_FAILED }
            )
            addSystem(line)
            _state.update { it.copy(queueBusy = false, playlistLoading = false, queueInput = "") }
        }
    }

    fun playAt(index: Int) {
        val model = _state.value.model
        if (stage == Stage.JOINED && model.permissions.canPlayAt(index, model.playingIndex)) send(ClientMessages.playAtIndex(index))
    }

    fun removeFromQueue(index: Int) {
        val model = _state.value.model
        if (stage == Stage.JOINED && model.permissions.canRemove(index, model.playingIndex)) send(ClientMessages.removeQueue(index))
    }

    fun clearQueue() {
        if (stage == Stage.JOINED && _state.value.model.permissions.canQueue) send(ClientMessages.clearQueue())
    }

    // ── people and moderation (spec F14.11) ─────────────────────────────────

    fun makeHost(userId: String) {
        if (stage == Stage.JOINED && _state.value.model.permissions.canMakeHost(userId)) send(ClientMessages.makeHost(userId))
    }

    /** [role] "ishost", "ismod", "ismuted" or "isbanned". */
    fun setRole(userId: String, role: String, value: Boolean) {
        if (stage == Stage.JOINED && _state.value.model.permissions.canModerate) send(ClientMessages.setUserRole(userId, role, value))
    }

    fun kick(userId: String) {
        if (stage == Stage.JOINED && _state.value.model.permissions.canModerate) send(ClientMessages.kickUser(userId))
    }

    /** Hide [userId]'s chat messages on this device (spec F14.14), with Undo. */
    fun hideMessages(userId: String, name: String) {
        prefs.hide(userId)
        _message.value = ListsMessage("Messages from $name are hidden.", actionLabel = "Undo", onAction = { prefs.show(userId) })
    }

    fun showMessages(userId: String) {
        prefs.show(userId)
    }

    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }

    fun openMembers() {
        if (stage != Stage.JOINED || !_state.value.model.permissions.canModerate) return
        _state.update { it.copy(members = MembersPanel()) }
        requestMembers()
    }

    fun closeMembers() {
        membersTimeoutJob?.cancel()
        membersRefreshJob?.cancel()
        _state.update { it.copy(members = null) }
    }

    fun setMembersFilter(filter: String) {
        val panel = _state.value.members ?: return
        if (panel.filter == filter) return
        _state.update { it.copy(members = MembersPanel(filter = filter)) }
        requestMembers()
    }

    fun membersPage(page: Int) {
        val panel = _state.value.members ?: return
        if (page < 0 || page >= panel.pages || page == panel.page) return
        _state.update { it.copy(members = panel.copy(page = page, rows = emptyList())) }
        requestMembers()
    }

    fun retryMembers() = requestMembers()

    /** A toggle in the Members panel: the change, then the same page again 300 ms later. */
    fun toggleMemberRole(userId: String, role: String, value: Boolean) {
        setRole(userId, role, value)
        membersRefreshJob?.cancel()
        membersRefreshJob = viewModelScope.launch {
            delay(MEMBERS_REFRESH_MS)
            requestMembers()
        }
    }

    private fun requestMembers() {
        val panel = _state.value.members ?: return
        _state.update { it.copy(members = panel.copy(loading = true, failed = false)) }
        send(ClientMessages.getMembersList(panel.filter, panel.page))
        membersTimeoutJob?.cancel()
        membersTimeoutJob = viewModelScope.launch {
            delay(MEMBERS_TIMEOUT_MS)
            _state.update { state ->
                val open = state.members
                if (open != null && open.loading) state.copy(members = open.copy(loading = false, failed = true)) else state
            }
        }
    }

    private fun onMembersList(list: ServerMessage.MembersList) {
        val panel = _state.value.members ?: return
        if (list.filter != panel.filter || list.page != panel.page) return
        membersTimeoutJob?.cancel()
        _state.update {
            it.copy(members = panel.copy(loading = false, failed = false, rows = list.members, total = list.total))
        }
    }

    // ── favorites and settings (spec F14.12) ────────────────────────────────

    fun toggleFavorite() {
        val state = _state.value
        if (state.favoriteBusy || state.model.isGuest || stage != Stage.JOINED) return
        _state.update { it.copy(favoriteBusy = true) }
        favoriteJob = viewModelScope.launch {
            repository.toggleFavorite(hash).fold(
                onSuccess = { favorite ->
                    _state.update {
                        it.copy(
                            favoriteBusy = false,
                            model = it.model.copy(isFavorite = favorite)
                                .withSystem(if (favorite) RoomTexts.ADDED_FAVORITE else RoomTexts.REMOVED_FAVORITE)
                        )
                    }
                },
                onFailure = { e ->
                    _state.update { it.copy(favoriteBusy = false) }
                    addSystem(RoomTexts.warning(favoriteError(e)))
                }
            )
        }
    }

    private fun favoriteError(e: Throwable): String = when (e) {
        is ServerMessageException, is NotSignedInException, is ActionUnavailableException ->
            e.message?.takeIf { it.isNotBlank() } ?: RoomTexts.FAVORITE_FAILED
        else -> RoomTexts.FAVORITE_FAILED
    }

    fun openSettings() {
        val model = _state.value.model
        val room = model.room ?: return
        if (!model.permissions.isOwner) return
        val sheet = SettingsSheet(
            form = RoomForm(room.name, room.description, room.isPrivate, room.hostMode),
            wasPrivate = room.isPrivate
        )
        _state.update { it.copy(settings = sheet) }
        saveSettingsDraft(sheet)
    }

    fun closeSettings() {
        settingsJob?.cancel()
        clearSettings()
        _state.update { it.copy(settings = null) }
    }

    fun editSettings(form: RoomForm) {
        val sheet = _state.value.settings ?: return
        if (sheet.busy) return
        val next = sheet.copy(form = form, nameError = null, error = null)
        _state.update { it.copy(settings = next) }
        saveSettingsDraft(next)
    }

    fun setSettingsPassword(password: String) {
        _state.update { state -> state.copy(settings = state.settings?.copy(password = password, passwordError = null, error = null)) }
    }

    /** “Save”: updateroom, then refresh_room so everyone in the room gets the new settings. */
    fun saveSettings() {
        val sheet = _state.value.settings ?: return
        if (sheet.busy) return
        val nameError = RoomForms.nameError(sheet.form.name)
        val passwordError = RoomForms.passwordError(sheet.form, sheet.password, sheet.wasPrivate)
        if (nameError != null || passwordError != null) {
            _state.update { it.copy(settings = sheet.copy(nameError = nameError, passwordError = passwordError)) }
            return
        }
        _state.update { it.copy(settings = sheet.copy(saving = true, error = null)) }
        settingsJob = viewModelScope.launch {
            repository.updateRoom(hash, sheet.form, sheet.password).fold(
                onSuccess = {
                    send(ClientMessages.refreshRoom())
                    closeSettings()
                    addSystem(RoomTexts.SETTINGS_UPDATED)
                },
                onFailure = { e ->
                    _state.update { state -> state.copy(settings = state.settings?.copy(saving = false, error = e.userMessage())) }
                }
            )
        }
    }

    fun askDelete() {
        _state.update { state -> state.copy(settings = state.settings?.takeIf { !it.busy }?.copy(confirmDelete = true) ?: state.settings) }
    }

    fun cancelDelete() {
        _state.update { state -> state.copy(settings = state.settings?.copy(confirmDelete = false)) }
    }

    /** “Delete”: deleteroom, then out of the room and back to the list (“Room deleted.”). */
    fun deleteRoom() {
        val sheet = _state.value.settings ?: return
        if (sheet.busy) return
        _state.update { it.copy(settings = sheet.copy(confirmDelete = false, deleting = true, error = null)) }
        settingsJob = viewModelScope.launch {
            repository.deleteRoom(hash).fold(
                onSuccess = {
                    clearSettings()
                    _state.update { it.copy(settings = null) }
                    leave()
                    _close.value = RoomClose(ROOM_DELETED)
                },
                onFailure = { e ->
                    _state.update { state -> state.copy(settings = state.settings?.copy(deleting = false, error = e.userMessage())) }
                }
            )
        }
    }

    private fun restoreSettings(): SettingsSheet? {
        if (savedStateHandle.get<Boolean>(KEY_SETTINGS_OPEN) != true) return null
        return SettingsSheet(
            form = RoomForm(
                name = savedStateHandle.get<String>(KEY_SETTINGS_NAME).orEmpty(),
                description = savedStateHandle.get<String>(KEY_SETTINGS_DESCRIPTION).orEmpty(),
                isPrivate = savedStateHandle.get<Boolean>(KEY_SETTINGS_PRIVATE) == true,
                hostMode = HostMode.of(savedStateHandle.get<String>(KEY_SETTINGS_MODE))
            ),
            wasPrivate = savedStateHandle.get<Boolean>(KEY_SETTINGS_WAS_PRIVATE) == true
        )
    }

    /** The settings form (not the password) survives the system closing the app. */
    private fun saveSettingsDraft(sheet: SettingsSheet) {
        savedStateHandle[KEY_SETTINGS_OPEN] = true
        savedStateHandle[KEY_SETTINGS_NAME] = sheet.form.name
        savedStateHandle[KEY_SETTINGS_DESCRIPTION] = sheet.form.description
        savedStateHandle[KEY_SETTINGS_PRIVATE] = sheet.form.isPrivate
        savedStateHandle[KEY_SETTINGS_MODE] = sheet.form.hostMode.key
        savedStateHandle[KEY_SETTINGS_WAS_PRIVATE] = sheet.wasPrivate
    }

    private fun clearSettings() {
        SETTINGS_KEYS.forEach { savedStateHandle.remove<Any>(it) }
    }

    private fun accountOf(state: AuthState): String? = (state as? AuthState.Authenticated)?.user?.let(::accountKey)

    companion object {
        /** The route's argument. */
        const val ARG_HASH = "hash"

        const val ROOM_DELETED = "Room deleted."
        const val CONNECTION_ERROR_TRY_AGAIN = "Connection error. Try again."

        /** In the background this long, the app leaves the room (decision D15). */
        const val GRACE_MS = 30_000L
        const val PLAYER_READY_TIMEOUT_MS = 15_000L
        const val SYNC_TIMEOUT_MS = 5_000L
        const val MEMBERS_TIMEOUT_MS = 5_000L
        const val MEMBERS_REFRESH_MS = 300L
        const val MAX_CHAT_LENGTH = 500

        private const val KEY_SIGN_IN = "sign_in_requested"
        private const val KEY_SETTINGS_OPEN = "settings_open"
        private const val KEY_SETTINGS_NAME = "settings_name"
        private const val KEY_SETTINGS_DESCRIPTION = "settings_description"
        private const val KEY_SETTINGS_PRIVATE = "settings_private"
        private const val KEY_SETTINGS_MODE = "settings_mode"
        private const val KEY_SETTINGS_WAS_PRIVATE = "settings_was_private"
        private val SETTINGS_KEYS = listOf(
            KEY_SETTINGS_OPEN, KEY_SETTINGS_NAME, KEY_SETTINGS_DESCRIPTION,
            KEY_SETTINGS_PRIVATE, KEY_SETTINGS_MODE, KEY_SETTINGS_WAS_PRIVATE
        )
    }
}
