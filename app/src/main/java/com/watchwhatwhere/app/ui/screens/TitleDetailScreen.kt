package com.watchwhatwhere.app.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.StarHalf
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.CastMember
import com.watchwhatwhere.app.data.model.Episode
import com.watchwhatwhere.app.data.model.EpisodeLinks
import com.watchwhatwhere.app.data.model.EpisodeWatch
import com.watchwhatwhere.app.data.model.ProductionCompany
import com.watchwhatwhere.app.data.model.Review
import com.watchwhatwhere.app.data.model.ReviewReportReason
import com.watchwhatwhere.app.data.model.ReviewReports
import com.watchwhatwhere.app.data.model.SeriesLink
import com.watchwhatwhere.app.data.model.TitleDetail
import com.watchwhatwhere.app.data.model.UserInfo
import com.watchwhatwhere.app.data.model.Video
import com.watchwhatwhere.app.data.model.WatchUrl
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.NotAvailableReason
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.Resource
import com.watchwhatwhere.app.data.repository.ServerMessageException
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.data.repository.isNetworkError
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.di.SITE_BASE_URL
import com.watchwhatwhere.app.ui.SiteLinks
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.FreeBadge
import com.watchwhatwhere.app.ui.components.StreamingLogo
import com.watchwhatwhere.app.ui.components.TitleCarousel
import com.watchwhatwhere.app.ui.components.openWatchUrl
import com.watchwhatwhere.app.ui.components.savedAgo
import com.watchwhatwhere.app.ui.openExternal
import com.watchwhatwhere.app.ui.openWebPage
import com.watchwhatwhere.app.ui.theme.StarGold
import com.watchwhatwhere.app.ui.theme.ThumbDownRed
import com.watchwhatwhere.app.ui.theme.ThumbUpGreen
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

// ─────────────────────────────────────────────────────────────────────────────
// State
// ─────────────────────────────────────────────────────────────────────────────

data class TitleDetailUiState(
    val isLoading: Boolean = true,
    val detail: TitleDetail? = null,
    val error: Throwable? = null,
    /** Hidden/removed on the site, or adult: show "This title isn't available" (error stays null). */
    val notAvailable: NotAvailableReason? = null,
    /** The page shown is the copy saved on this phone (epoch ms it was saved); null = fresh. */
    val savedAt: Long? = null,
    /** The fresh copy couldn't be loaded (offline when it is an IOException): the saved copy stays. */
    val refreshError: Throwable? = null
)

/** The signed-in user's actions on a title. */
enum class TagAction { VOTE, WATCHLIST, SEEN, STAR, SHARE }

/**
 * Whose actions the title page offers (spec F4, §1.9): the signed-in user's, the signed-out
 * buttons that open sign-in, or neither yet while the first session check runs for an account
 * remembered on this phone (the bottom bar keeps the signed-in tabs then, and the action bar
 * shows its progress until the answer).
 */
enum class TitleAccess {
    SIGNED_IN,
    CHECKING,
    SIGNED_OUT;

    companion object {
        fun of(state: AuthState, rememberedUser: Boolean): TitleAccess = when (state) {
            is AuthState.Authenticated -> SIGNED_IN
            AuthState.Unauthenticated -> SIGNED_OUT
            // With no account remembered the check can only end signed out: no need to wait.
            AuthState.Unknown -> if (rememberedUser) CHECKING else SIGNED_OUT
        }
    }
}

/**
 * The action bar's model: the user's tags, or [requiresSignIn] when nobody is signed in (the
 * buttons show, all off, and a tap opens sign-in; no tags are asked for).
 */
data class TagState(
    val vote: String? = null,       // "up" or "down"
    val onWatchlist: Boolean = false,
    val isSeen: Boolean = false,
    val starRating: Int? = null,    // 1-5
    val isShared: Boolean = false,
    val isLoading: Boolean = true,
    /** The user's tags couldn't be loaded: the buttons would show the wrong state, so offer Retry. */
    val loadError: Throwable? = null,
    /** Actions waiting for the site's answer (their buttons show progress and are disabled). */
    val busy: Set<TagAction> = emptySet(),
    /** Nobody is signed in: every button opens sign-in instead (spec F4). */
    val requiresSignIn: Boolean = false
) {
    companion object {
        /** Signed out: the buttons, all off, each opening sign-in. */
        val SignedOut = TagState(isLoading = false, requiresSignIn = true)
    }

    /** The vote and the rating change each other on the site, so they wait for each other. */
    fun canRun(action: TagAction): Boolean {
        if (isLoading || loadError != null || action in busy) return false
        val linked = setOf(TagAction.VOTE, TagAction.STAR)
        return !(action in linked && busy.any { it in linked })
    }
}

/** The review editor (kept in the ViewModel, so the text survives rotation). */
data class ReviewEditorState(
    val text: String = "",
    val isLoading: Boolean = true,
    val hasExisting: Boolean = false,
    val isSaving: Boolean = false,
    val confirmingDelete: Boolean = false,
    val error: String? = null
)

/**
 * What the user did to their own review in this session. The title page is the site's saved
 * file, which shows the change only after the site rebuilds it, so the screen applies it itself.
 */
sealed interface OwnReviewChange {
    data class Posted(val text: String) : OwnReviewChange
    data object Deleted : OwnReviewChange
}

/**
 * A report being written: the review, the reason picked, [sending] while the site answers, and
 * [error] when the last Send failed (the dialog stays open to try again).
 */
data class ReviewReportState(
    val review: Review,
    val reason: ReviewReportReason? = null,
    val sending: Boolean = false,
    val error: String? = null
)

/** A one-off message for the Snackbar, with an optional action (e.g. Undo). */
data class DetailMessage(val text: String, val actionLabel: String? = null, val onAction: (() -> Unit)? = null)

private const val MAX_REVIEW_LENGTH = 5000

/**
 * Reviewers whose reviews this user chose to hide (Google Play user-generated content policy:
 * users can block content from other users). Kept on this device only.
 */
@Singleton
class HiddenReviewers @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _hidden = MutableStateFlow(prefs.getStringSet(KEY, null)?.toSet() ?: emptySet())
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    fun hide(key: String) = change { it + key }

    fun show(key: String) = change { it - key }

    private fun change(transform: (Set<String>) -> Set<String>) {
        val next = transform(_hidden.value)
        _hidden.value = next
        prefs.edit { putStringSet(KEY, HashSet(next)) }
    }

    companion object {
        private const val PREFS = "hidden_reviewers"
        private const val KEY = "authors"

        /** The reviewer behind [review] (source + name: the site gives no user id), or null when anonymous. */
        fun keyOf(review: Review): String? {
            val author = review.author?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            return "${review.source ?: "user"}:${author.lowercase()}"
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ViewModel
// ─────────────────────────────────────────────────────────────────────────────

@HiltViewModel
class TitleDetailViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: TitleRepository,
    private val profileRepository: ProfileRepository,
    private val configRepository: MobileConfigRepository,
    private val authRepository: AuthRepository,
    connectivity: NetworkStatus,
    private val hiddenReviewers: HiddenReviewers
) : ViewModel() {

    val baseUrl: String
        get() = configRepository.config.value?.app?.baseUrl?.trimEnd('/') ?: SITE_BASE_URL.trimEnd('/')

    val watchCostPriority: List<String>
        get() = configRepository.config.value?.content?.watchProviderTypes
            ?.takeIf { it.isNotEmpty() }
            ?: listOf("free", "sub", "plus", "rent", "buy")

    val videoTypeOrder: List<String>
        get() = configRepository.config.value?.content?.videoTypeOrder
            ?.takeIf { it.isNotEmpty() }
            ?: listOf("Teaser", "Trailer", "Clip", "Featurette", "Recap", "Opening Credits", "Behind the Scenes", "Bloopers")

    /** A working (validated) connection: the actions and the review editor need one. */
    val isOnline: StateFlow<Boolean> = connectivity.isOnline

    /** The signed-in user, or null. */
    val signedInUser: StateFlow<UserInfo?> = authRepository.authState
        .map { (it as? AuthState.Authenticated)?.user }
        .stateIn(viewModelScope, SharingStarted.Eagerly, (authRepository.authState.value as? AuthState.Authenticated)?.user)

    /** Signed in, signed out, or waiting for the first session check ([TitleAccess]). */
    val access: StateFlow<TitleAccess> = authRepository.authState
        .map { TitleAccess.of(it, authRepository.hasRememberedUser()) }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            TitleAccess.of(authRepository.authState.value, authRepository.hasRememberedUser())
        )

    val hiddenReviewAuthors: StateFlow<Set<String>> = hiddenReviewers.hidden

    private val _uiState = MutableStateFlow(TitleDetailUiState())
    val uiState: StateFlow<TitleDetailUiState> = _uiState.asStateFlow()

    private val _tagState = MutableStateFlow(
        when (access.value) {
            TitleAccess.SIGNED_IN -> TagState(isLoading = false)
            TitleAccess.CHECKING -> TagState(isLoading = true)
            TitleAccess.SIGNED_OUT -> TagState.SignedOut
        }
    )
    /**
     * The action bar: the user's tags, the signed-out buttons ([TagState.requiresSignIn]), or its
     * progress while the first session check runs ([TitleAccess.CHECKING]).
     */
    val tagState: StateFlow<TagState> = _tagState.asStateFlow()

    /**
     * Goes up whenever [tagState] is replaced as a whole ([replaceTags]): an action answered
     * after that is about a bar that is gone and must not change the new one.
     */
    private var tagsGeneration = 0

    /** The user's streaming-service preferences (source -> "prio" | "hide"), refreshed from the site. */
    private val _providerPrefs = MutableStateFlow(prefsOf(signedInUser.value))
    val providerPrefs: StateFlow<Map<String, String>> = _providerPrefs.asStateFlow()

    /** The season picked (kept across process death); -1 = the first one. */
    val selectedSeason: StateFlow<Int> = savedStateHandle.getStateFlow(KEY_SEASON, -1)

    private val _editor = MutableStateFlow<ReviewEditorState?>(null)
    val editor: StateFlow<ReviewEditorState?> = _editor.asStateFlow()

    private val _ownReview = MutableStateFlow<OwnReviewChange?>(null)
    val ownReview: StateFlow<OwnReviewChange?> = _ownReview.asStateFlow()

    /** "Share" would make the site create a public list: ask first. */
    private val _confirmShareList = MutableStateFlow(false)
    val confirmShareList: StateFlow<Boolean> = _confirmShareList.asStateFlow()

    private val _report = MutableStateFlow<ReviewReportState?>(null)
    /** The review being reported from the app (the reason dialog), or null. */
    val report: StateFlow<ReviewReportState?> = _report.asStateFlow()

    private val _messages = Channel<DetailMessage>(Channel.BUFFERED)
    val messages: Flow<DetailMessage> = _messages.receiveAsFlow()

    private var currentTitleId: Long = 0
    private var loadJob: Job? = null
    private var tagsJob: Job? = null
    private var editorJob: Job? = null
    private var reportJob: Job? = null
    private var prefsJob: Job? = null
    private var lastPrefsRefresh = 0L
    /** The streaming-preference changes ([TitleRepository.providerPrefsVersion]) already fetched. */
    private var prefsVersionSeen = repository.providerPrefsVersion.value
    /** The page is in front (between ON_RESUME and ON_PAUSE). */
    private var resumed = false
    private var shareListConfirmed = false

    init {
        // The id comes from the navigation route, so the page loads once per screen (not again
        // on Back, rotation or a restored process).
        savedStateHandle.get<Long>(ARG_TITLE_ID)?.takeIf { it > 0 }?.let { load(it) }

        viewModelScope.launch {
            // Signing in or out while the page is open, and the answer of the first session
            // check (the first value is the current state).
            access.drop(1).collect { now ->
                _providerPrefs.value = prefsOf((authRepository.authState.value as? AuthState.Authenticated)?.user)
                if (now != TitleAccess.SIGNED_OUT) {
                    if (currentTitleId > 0) loadTags()
                } else {
                    tagsJob?.cancel()
                    editorJob?.cancel()
                    reportJob?.cancel()
                    prefsJob?.cancel()
                    replaceTags(TagState.SignedOut)
                    _editor.value = null
                    _ownReview.value = null
                    _report.value = null
                    // The next account is asked again before the site creates a public list.
                    shareListConfirmed = false
                    _confirmShareList.value = false
                }
            }
        }
        // A streaming preference saved while the page is in front (e.g. the save finished
        // after the user came back to it): show it now.
        viewModelScope.launch {
            repository.providerPrefsVersion.drop(1).collect {
                if (resumed) refreshProviderPrefsIfDue()
            }
        }
        // Back online: retry what failed because of the connection.
        viewModelScope.launch {
            isOnline.drop(1).filter { it }.collect {
                val state = _uiState.value
                if (state.error?.isNetworkError() == true || state.refreshError?.isNetworkError() == true) {
                    load(currentTitleId, force = true)
                }
                if (_tagState.value.loadError != null) loadTags()
            }
        }
    }

    /** Fallback when the route has no id (the screen passes the one it was given). */
    fun bind(titleId: Long) {
        if (currentTitleId == 0L && titleId > 0) load(titleId)
    }

    /** Load again (Retry, or after an error). */
    fun retry() {
        if (currentTitleId > 0) load(currentTitleId, force = true)
    }

    /**
     * Load a title: the saved copy at once, then the fresh one. The same title again keeps what
     * is shown unless [force] (Retry) is set; a forced reload keeps the page on screen.
     */
    private fun load(titleId: Long, force: Boolean = false) {
        val state = _uiState.value
        if (!force && titleId == currentTitleId &&
            (loadJob?.isActive == true || state.detail != null || state.notAvailable != null)
        ) return
        val sameTitle = titleId == currentTitleId
        if (!sameTitle) _uiState.value = TitleDetailUiState(isLoading = true)
        currentTitleId = titleId
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            repository.title(titleId).collect { result ->
                when (result) {
                    Resource.Loading -> _uiState.update {
                        if (it.detail != null) it else TitleDetailUiState(isLoading = true)
                    }
                    is Resource.Data -> {
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                detail = result.value,
                                error = null,
                                notAvailable = null,
                                savedAt = result.savedAt,
                                refreshError = result.refreshError
                            )
                        }
                        if (result.savedAt == null) refreshProviderPrefsIfDue()
                    }
                    is Resource.NotAvailable -> _uiState.value =
                        TitleDetailUiState(isLoading = false, notAvailable = result.reason)
                    is Resource.Failed -> _uiState.update {
                        if (it.detail != null) it.copy(isLoading = false, refreshError = result.error)
                        else TitleDetailUiState(isLoading = false, error = result.error)
                    }
                }
            }
        }
        if (!sameTitle || _tagState.value.loadError != null) loadTags()
    }

    /** The screen came back to the front (e.g. from the provider preferences): pick up changes. */
    fun onResume() {
        resumed = true
        refreshProviderPrefsIfDue()
    }

    fun onPause() {
        resumed = false
    }

    /**
     * Fetch the streaming preferences again: at most every 30 s, but at once when they were
     * changed in the app since the last fetch (the Streaming services screen).
     */
    private fun refreshProviderPrefsIfDue() {
        if (signedInUser.value == null) return
        val detail = _uiState.value.detail
        if (detail?.watchurls.isNullOrEmpty() && detail?.watchEpisodes == null) return
        val version = repository.providerPrefsVersion.value
        val now = SystemClock.elapsedRealtime()
        if (lastPrefsRefresh != 0L && now - lastPrefsRefresh < PREFS_REFRESH_MS && version == prefsVersionSeen) return
        lastPrefsRefresh = now
        prefsJob?.cancel()
        prefsJob = viewModelScope.launch {
            repository.getProviderPrefs().onSuccess {
                _providerPrefs.value = it
                prefsVersionSeen = version
            }
        }
    }

    fun selectSeason(season: Int) {
        savedStateHandle[KEY_SEASON] = season
    }

    // ── Tags (vote, watchlist, seen, rating, share list) ────────────────────

    private fun loadTags() {
        val titleId = currentTitleId
        tagsJob?.cancel()
        when (access.value) {
            // Signed out: the buttons open sign-in; the site is not asked for tags.
            TitleAccess.SIGNED_OUT -> {
                replaceTags(TagState.SignedOut)
                return
            }
            // The first session check is still out for a remembered account: progress until
            // it answers (signed in: the tags load then; signed out: the sign-in buttons).
            TitleAccess.CHECKING -> {
                replaceTags(TagState(isLoading = true))
                return
            }
            TitleAccess.SIGNED_IN -> Unit
        }
        if (titleId <= 0) {
            replaceTags(TagState(isLoading = false))
            return
        }
        replaceTags(TagState(isLoading = true))
        tagsJob = viewModelScope.launch {
            profileRepository.getTags(titleId.toString()).fold(
                onSuccess = { response ->
                    replaceTags(
                        TagState(
                            vote = response.vote?.takeIf { it == "up" || it == "down" },
                            onWatchlist = response.list != null,
                            isSeen = response.seen != null,
                            starRating = (response.star ?: response.starRating)?.toIntOrNull()?.takeIf { it in 1..5 },
                            isShared = response.share != null,
                            isLoading = false
                        )
                    )
                },
                onFailure = { replaceTags(TagState(isLoading = false, loadError = it)) }
            )
        }
    }

    fun retryTags() = loadTags()

    /** Put [state] in place of the whole action bar (tags loaded, signed in or out). */
    private fun replaceTags(state: TagState) {
        tagsGeneration++
        _tagState.value = state
    }

    /**
     * Show [change] at once, then ask the site. A refusal or a network error puts back what was
     * there ([restore]) and says so in a Snackbar. An answer that comes after the bar was
     * replaced (the action itself signed the app out, F1.3, or another account's tags loaded)
     * leaves the new bar alone: signed out, its buttons stay all off (spec F4).
     */
    private fun mutateTags(
        action: TagAction,
        failText: String,
        successText: String? = null,
        change: (TagState) -> TagState,
        restore: (current: TagState, previous: TagState) -> TagState,
        request: suspend (previous: TagState) -> Result<Unit>
    ) {
        val previous = _tagState.value
        if (previous.requiresSignIn || !previous.canRun(action) || currentTitleId <= 0) return
        val generation = tagsGeneration
        _tagState.value = change(previous).copy(busy = previous.busy + action)
        viewModelScope.launch {
            val result = request(previous)
            if (generation == tagsGeneration) {
                _tagState.update { current ->
                    val base = if (result.isFailure) restore(current, previous) else current
                    base.copy(busy = base.busy - action)
                }
            }
            result.fold(
                onSuccess = { successText?.let { _messages.trySend(DetailMessage(it)) } },
                onFailure = { e -> _messages.trySend(DetailMessage("$failText ${e.userMessage()}")) }
            )
        }
    }

    fun toggleVote(direction: String) {
        val id = currentTitleId.toString()
        val generation = tagsGeneration
        mutateTags(
            action = TagAction.VOTE,
            failText = "Couldn't save your vote.",
            change = { s ->
                val removing = s.vote == direction
                val changing = !removing && s.vote != null
                s.copy(
                    vote = if (removing) null else direction,
                    // A rating belongs to the vote (stars when liked, the other scale when disliked).
                    starRating = if (removing || changing) null else s.starRating
                )
            },
            restore = { s, prev -> s.copy(vote = prev.vote, starRating = prev.starRating) },
            request = { prev ->
                val removing = prev.vote == direction
                val changing = !removing && prev.vote != null
                profileRepository.tagTitle(
                    titleId = id,
                    tag = "vote",
                    action = if (removing) "del" else "put",
                    extras = if (removing) emptyMap() else mapOf("vote" to direction)
                ).onSuccess {
                    if ((removing || changing) && prev.starRating != null) {
                        profileRepository.tagTitle(titleId = id, tag = "star", action = "del").onFailure { e ->
                            // The vote is saved; only the old rating is still there (unless the
                            // bar was replaced meanwhile, e.g. signed out).
                            if (generation == tagsGeneration) _tagState.update { it.copy(starRating = prev.starRating) }
                            _messages.trySend(DetailMessage("Couldn't clear your rating. ${e.userMessage()}"))
                        }
                    }
                }
            }
        )
    }

    fun toggleWatchlist() {
        val adding = !_tagState.value.onWatchlist
        mutateTags(
            action = TagAction.WATCHLIST,
            failText = if (adding) "Couldn't add it to your watchlist." else "Couldn't remove it from your watchlist.",
            change = { it.copy(onWatchlist = adding) },
            restore = { s, prev -> s.copy(onWatchlist = prev.onWatchlist) },
            request = { profileRepository.tagTitle(currentTitleId.toString(), "list", if (adding) "put" else "del") }
        )
    }

    fun toggleSeen() {
        val adding = !_tagState.value.isSeen
        mutateTags(
            action = TagAction.SEEN,
            failText = if (adding) "Couldn't mark it as seen." else "Couldn't remove it from your seen list.",
            change = { it.copy(isSeen = adding) },
            restore = { s, prev -> s.copy(isSeen = prev.isSeen) },
            request = { profileRepository.tagTitle(currentTitleId.toString(), "seen", if (adding) "put" else "del") }
        )
    }

    fun setStarRating(rating: Int) {
        val removing = _tagState.value.starRating == rating
        mutateTags(
            action = TagAction.STAR,
            failText = "Couldn't save your rating.",
            change = { it.copy(starRating = if (removing) null else rating) },
            restore = { s, prev -> s.copy(starRating = prev.starRating) },
            request = {
                profileRepository.tagTitle(
                    titleId = currentTitleId.toString(),
                    tag = "star",
                    action = if (removing) "del" else "put",
                    extras = if (removing) emptyMap() else mapOf("star" to rating.toString())
                )
            }
        )
    }

    /**
     * Share list: the site adds the title to the account's default share list. With no default
     * list the site creates a public "My Shares" list, so the user is asked first.
     */
    fun onShareClick() {
        val state = _tagState.value
        if (state.requiresSignIn || !state.canRun(TagAction.SHARE)) return
        if (state.isShared) {
            unshare()
            return
        }
        if (shareListConfirmed || profileRepository.defaultShareListId.value != null) {
            share()
            return
        }
        val generation = tagsGeneration
        _tagState.update { it.copy(busy = it.busy + TagAction.SHARE) }
        viewModelScope.launch {
            val result = profileRepository.refreshDefaultShareList()
            val sameBar = generation == tagsGeneration
            if (sameBar) _tagState.update { it.copy(busy = it.busy - TagAction.SHARE) }
            val listId = result.getOrNull()
            val error = result.exceptionOrNull()
            when {
                error != null -> _messages.trySend(DetailMessage("Couldn't add it to your share list. ${error.userMessage()}"))
                // Signed out (or another account) meanwhile: nothing more for this tap.
                !sameBar -> Unit
                listId != null -> share()
                else -> {
                    _confirmShareList.value = true
                }
            }
        }
    }

    fun confirmCreateShareList() {
        _confirmShareList.value = false
        shareListConfirmed = true
        share()
    }

    fun dismissCreateShareList() {
        _confirmShareList.value = false
    }

    private fun share() = mutateTags(
        action = TagAction.SHARE,
        failText = "Couldn't add it to your share list.",
        successText = "Added to your share list.",
        change = { it.copy(isShared = true) },
        restore = { s, prev -> s.copy(isShared = prev.isShared) },
        request = { profileRepository.shareTitle(currentTitleId.toString()) }
    )

    private fun unshare() = mutateTags(
        action = TagAction.SHARE,
        failText = "Couldn't remove it from your share list.",
        successText = "Removed from your share list.",
        change = { it.copy(isShared = false) },
        restore = { s, prev -> s.copy(isShared = prev.isShared) },
        request = { profileRepository.tagTitle(currentTitleId.toString(), "share", "del") }
    )

    // ── Reviews ─────────────────────────────────────────────────────────────

    fun openReviewEditor() {
        if (_editor.value != null || signedInUser.value == null || currentTitleId <= 0) return
        val posted = (_ownReview.value as? OwnReviewChange.Posted)?.text
        _editor.value = ReviewEditorState(text = posted.orEmpty(), isLoading = true, hasExisting = posted != null)
        editorJob?.cancel()
        editorJob = viewModelScope.launch {
            profileRepository.getUserReview(currentTitleId.toString()).fold(
                onSuccess = { existing ->
                    _editor.update {
                        it?.copy(
                            isLoading = false,
                            text = if (it.text.isBlank()) existing.orEmpty() else it.text,
                            hasExisting = existing != null
                        )
                    }
                },
                onFailure = { e ->
                    _editor.update { it?.copy(isLoading = false, error = "Couldn't load your review. ${e.userMessage()}") }
                }
            )
        }
    }

    fun onReviewTextChange(text: String) {
        _editor.update { it?.copy(text = text.take(MAX_REVIEW_LENGTH), error = null) }
    }

    fun closeReviewEditor() {
        if (_editor.value?.isSaving == true) return
        editorJob?.cancel()
        _editor.value = null
    }

    fun submitReview() {
        val editor = _editor.value ?: return
        val text = editor.text.trim()
        if (text.isEmpty() || editor.isSaving || editor.isLoading) return
        _editor.value = editor.copy(isSaving = true, error = null)
        editorJob?.cancel()
        editorJob = viewModelScope.launch {
            profileRepository.submitReview(currentTitleId.toString(), text).fold(
                onSuccess = {
                    _editor.value = null
                    _ownReview.value = OwnReviewChange.Posted(text)
                    _messages.trySend(DetailMessage(if (editor.hasExisting) "Your review was updated." else "Your review was posted."))
                },
                onFailure = { e -> _editor.update { it?.copy(isSaving = false, error = e.userMessage()) } }
            )
        }
    }

    fun askDeleteReview() {
        _editor.update { it?.copy(confirmingDelete = true) }
    }

    fun cancelDeleteReview() {
        _editor.update { it?.copy(confirmingDelete = false) }
    }

    fun deleteReview() {
        val editor = _editor.value ?: return
        if (editor.isSaving) return
        _editor.value = editor.copy(isSaving = true, confirmingDelete = false, error = null)
        editorJob?.cancel()
        editorJob = viewModelScope.launch {
            profileRepository.deleteReview(currentTitleId.toString()).fold(
                onSuccess = {
                    _editor.value = null
                    _ownReview.value = OwnReviewChange.Deleted
                    _messages.trySend(DetailMessage("Your review was deleted."))
                },
                onFailure = { e -> _editor.update { it?.copy(isSaving = false, error = e.userMessage()) } }
            )
        }
    }

    /** Hide every review by this reviewer (on this device), with Undo. */
    fun hideReviewer(review: Review) {
        val key = HiddenReviewers.keyOf(review) ?: return
        hiddenReviewers.hide(key)
        _messages.trySend(
            DetailMessage(
                text = "Reviews from ${review.author?.trim()} are hidden.",
                actionLabel = "Undo",
                onAction = { hiddenReviewers.show(key) }
            )
        )
    }

    fun showReviewer(review: Review) {
        HiddenReviewers.keyOf(review)?.let(hiddenReviewers::show)
    }

    // ── Reporting a review ──────────────────────────────────────────────────

    /** Can [review] be reported from the app (signed in, and the site can tell which review it is)? */
    fun canReportInApp(review: Review): Boolean =
        signedInUser.value != null && currentTitleId > 0 && ReviewReports.canSend(review)

    fun startReport(review: Review) {
        if (_report.value?.sending == true || !canReportInApp(review)) return
        _report.value = ReviewReportState(review)
    }

    fun selectReportReason(reason: ReviewReportReason) {
        _report.update { if (it == null || it.sending) it else it.copy(reason = reason) }
    }

    fun cancelReport() {
        if (_report.value?.sending != true) _report.value = null
    }

    /**
     * Send the report. Sent: the dialog closes and the Snackbar thanks the user. Failed: the
     * dialog stays open with the reason (the site's own words when it refuses), to try again.
     */
    fun sendReport() {
        val state = _report.value ?: return
        val reason = state.reason ?: return
        if (state.sending || currentTitleId <= 0) return
        _report.value = state.copy(sending = true, error = null)
        reportJob = viewModelScope.launch {
            profileRepository.reportReview(currentTitleId, state.review, reason).fold(
                onSuccess = {
                    _report.value = null
                    _messages.trySend(DetailMessage("Thanks. We'll review this report."))
                },
                onFailure = { e ->
                    val text = if (e is ServerMessageException) e.userMessage()
                        else "Couldn't send your report. ${e.userMessage()}"
                    _report.update { it?.copy(sending = false, error = text) }
                }
            )
        }
    }

    fun showMessage(text: String) {
        _messages.trySend(DetailMessage(text))
    }

    private fun prefsOf(user: UserInfo?): Map<String, String> =
        user?.providerPrefs?.associate { it.source to it.status } ?: emptyMap()

    private companion object {
        const val ARG_TITLE_ID = "titleId"
        const val KEY_SEASON = "season"
        const val PREFS_REFRESH_MS = 30_000L
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun TitleDetailScreen(
    titleId: Long,
    onArtistClick: (Long) -> Unit,
    onTitleClick: (Long) -> Unit,
    onProdCompanyClick: (Long, String) -> Unit = { _, _ -> },
    onBackClick: () -> Unit,
    /** Opens the sign-in screen; when given, "Report review" offers it to signed-out users first. */
    onSignInClick: (() -> Unit)? = null,
    viewModel: TitleDetailViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(titleId) { viewModel.bind(titleId) }
    LifecycleResumeEffect(viewModel) {
        viewModel.onResume()
        onPauseOrDispose { viewModel.onPause() }
    }
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { message ->
            val result = snackbarHostState.showSnackbar(
                message = message.text,
                actionLabel = message.actionLabel,
                withDismissAction = message.actionLabel == null,
                duration = if (message.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) message.onAction?.invoke()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag(TestTags.TITLE_DETAIL_SCREEN),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            val detail = uiState.detail
            val notAvailable = uiState.notAvailable
            val error = uiState.error
            when {
                notAvailable != null -> Column(Modifier.fillMaxSize()) {
                    DetailTopBar(title = "", showTitle = false, onBack = onBackClick)
                    NotAvailableState(
                        title = "This title isn't available",
                        message = if (notAvailable == NotAvailableReason.ADULT) {
                            "This title can't be shown in the app."
                        } else {
                            "It may have been removed from WatchWhatWhere."
                        },
                        onBack = onBackClick
                    )
                }
                detail != null -> TitleDetailContent(
                    detail = detail,
                    uiState = uiState,
                    viewModel = viewModel,
                    onArtistClick = onArtistClick,
                    onTitleClick = onTitleClick,
                    onProdCompanyClick = onProdCompanyClick,
                    onBackClick = onBackClick,
                    onSignInClick = onSignInClick
                )
                error != null -> Column(Modifier.fillMaxSize()) {
                    DetailTopBar(title = "", showTitle = false, onBack = onBackClick)
                    ErrorScreen(message = error.userMessage(), onRetry = viewModel::retry)
                }
                else -> Column(Modifier.fillMaxSize()) {
                    DetailTopBar(title = "", showTitle = false, onBack = onBackClick)
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }
        }
    }
}

/** Top bar over the backdrop: transparent at first, solid with the title once scrolled. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailTopBar(title: String, showTitle: Boolean, onBack: () -> Unit) {
    val container by animateColorAsState(
        targetValue = if (showTitle) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent,
        label = "topBarColor"
    )
    TopAppBar(
        title = {
            if (showTitle) Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        navigationIcon = {
            IconButton(
                onClick = onBack,
                colors = IconButtonDefaults.iconButtonColors(
                    // A dark disc keeps the arrow readable over a bright backdrop.
                    containerColor = if (showTitle) Color.Transparent else Color.Black.copy(alpha = 0.45f),
                    contentColor = Color.White
                )
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = container,
            scrolledContainerColor = container
        )
    )
}

@Composable
private fun TitleDetailContent(
    detail: TitleDetail,
    uiState: TitleDetailUiState,
    viewModel: TitleDetailViewModel,
    onArtistClick: (Long) -> Unit,
    onTitleClick: (Long) -> Unit,
    onProdCompanyClick: (Long, String) -> Unit,
    onBackClick: () -> Unit,
    onSignInClick: (() -> Unit)?
) {
    val context = LocalContext.current
    val tagState by viewModel.tagState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val user by viewModel.signedInUser.collectAsStateWithLifecycle()
    val prefs by viewModel.providerPrefs.collectAsStateWithLifecycle()
    val selectedSeason by viewModel.selectedSeason.collectAsStateWithLifecycle()
    val editor by viewModel.editor.collectAsStateWithLifecycle()
    val ownReview by viewModel.ownReview.collectAsStateWithLifecycle()
    val hiddenAuthors by viewModel.hiddenReviewAuthors.collectAsStateWithLifecycle()
    val confirmShareList by viewModel.confirmShareList.collectAsStateWithLifecycle()
    val report by viewModel.report.collectAsStateWithLifecycle()
    val access by viewModel.access.collectAsStateWithLifecycle()

    val signedIn = user != null
    // Known to be signed out: only then do the buttons offer sign-in (not while the first
    // session check runs for a remembered account).
    val signedOut = access == TitleAccess.SIGNED_OUT
    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.firstVisibleItemIndex > 0 } }
    // A review reported through the contact page (signed out, or one the site can't identify).
    var reportTarget by remember { mutableStateOf<Review?>(null) }

    // Work done once per page (not on every recomposition, e.g. every tap on a tag).
    val costPriority = viewModel.watchCostPriority
    val watchOptions = remember(detail.watchurls, prefs, costPriority) { sortWatchOptions(detail.watchurls.orEmpty(), prefs, costPriority) }
    val videoOrder = viewModel.videoTypeOrder
    val videos = remember(detail.videos, videoOrder) {
        val priority = videoOrder.withIndex().associate { (i, v) -> v to i }
        detail.videos.orEmpty().filter { !it.videokey.isNullOrBlank() }.sortedBy { priority[it.typa] ?: 99 }
    }
    val castTabs = remember(detail.princ) { castTabsOf(detail.princ.orEmpty()) }
    val reviews = remember(detail.reviewsSite, detail.reviews, user?.name, ownReview) {
        reviewsOf(detail, user?.name, ownReview)
    }
    val seriesLink = remember(detail) { EpisodeLinks.seriesOf(detail) }
    // Watch episodes (spec F6): worked out when the page was read; ordered by the preferences here.
    val episodeWatch = detail.watchEpisodes
    val episodeTiles = remember(episodeWatch, prefs) {
        episodeWatch?.let { EpisodeWatch.ordered(it.tiles, prefs) }.orEmpty()
    }
    // The tile whose episode sheet is open. Kept here, outside the list: a list item exists only
    // while it is on screen, so a sheet kept by the section would close when a rotation leaves it
    // off screen, and open again by itself when it scrolls back (spec §1.7).
    var openEpisodeTile by rememberSaveable { mutableStateOf<String?>(null) }
    val episodeSheetTile = EpisodeWatch.tileOf(episodeTiles, openEpisodeTile)
    LaunchedEffect(openEpisodeTile, episodeSheetTile) {
        // That tile is gone (the page was refreshed): the sheet stays closed.
        if (openEpisodeTile != null && episodeSheetTile == null) openEpisodeTile = null
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
    ) {
        val backdropHeight = (maxHeight * 0.45f).coerceIn(220.dp, 340.dp)
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item(key = "header") { TitleHeader(detail = detail, height = backdropHeight) }

            // An episode page: the series it belongs to, with its season and number.
            seriesLink?.let { link ->
                item(key = "series") {
                    SeriesRow(
                        link = link,
                        onClick = { onTitleClick(link.seriesId) },
                        modifier = Modifier.detailWidth()
                    )
                }
            }

            val savedAt = uiState.savedAt
            if (savedAt != null && uiState.refreshError != null) {
                item(key = "saved") {
                    SavedCopyNotice(
                        savedAt = savedAt,
                        error = uiState.refreshError,
                        onRetry = viewModel::retry,
                        modifier = Modifier.detailWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }

            // Ratings and lists: online only (the site must confirm every change). Signed out the
            // buttons show too, and a tap opens sign-in (back here afterwards); while the first
            // session check runs for a remembered account, the bar shows progress until it answers.
            if (isOnline && (!signedOut || onSignInClick != null)) {
                item(key = "actions") {
                    TitleActionBar(
                        tagState = tagState,
                        onVote = viewModel::toggleVote,
                        onToggleWatchlist = viewModel::toggleWatchlist,
                        onToggleSeen = viewModel::toggleSeen,
                        onSetStar = viewModel::setStarRating,
                        onShare = viewModel::onShareClick,
                        onRetry = viewModel::retryTags,
                        onSignIn = { onSignInClick?.invoke() },
                        modifier = Modifier.detailWidth()
                    )
                }
            }

            item(key = "share") {
                ShareLinks(
                    shareUrl = "${viewModel.baseUrl}/title/${detail.id}",
                    shareText = "Check out ${detail.nama} on WatchWhatWhere!",
                    modifier = Modifier.detailWidth()
                )
            }

            detail.data?.overview?.takeIf { it.isNotBlank() }?.let { overview ->
                item(key = "overview") {
                    Text(
                        text = overview,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.detailWidth().padding(16.dp)
                    )
                }
            }

            item(key = "info") { TitleInfo(detail = detail, modifier = Modifier.detailWidth()) }

            if (watchOptions.isNotEmpty()) {
                item(key = "watch") {
                    Column(Modifier.detailWidth().padding(vertical = 8.dp)) {
                        SectionTitle("Where to Watch")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(watchOptions) { watchUrl ->
                                // Tagged TestTags.WATCH_OPTION by StreamingLogo itself.
                                StreamingLogo(
                                    watchUrl = watchUrl,
                                    isHidden = prefs[watchUrl.source] == "hide"
                                )
                            }
                        }
                    }
                }
            }

            // Links to single episodes (spec F6), also when the series has no links of its own.
            if (episodeWatch != null && episodeTiles.isNotEmpty()) {
                item(key = "episode_watch") {
                    EpisodeWatchSection(
                        model = episodeWatch,
                        tiles = episodeTiles,
                        prefs = prefs,
                        onTileClick = { openEpisodeTile = it.key },
                        modifier = Modifier.detailWidth()
                    )
                }
            }

            detail.episodes?.takeIf { it.isNotEmpty() }?.let { episodes ->
                item(key = "episodes") {
                    EpisodesSection(
                        episodes = episodes,
                        freeKeys = detail.freeEpisodeKeys,
                        selectedSeason = selectedSeason,
                        onSelectSeason = viewModel::selectSeason,
                        onEpisodeClick = onTitleClick,
                        modifier = Modifier.detailWidth()
                    )
                }
            }

            if (videos.isNotEmpty()) {
                item(key = "trailers") {
                    Column(Modifier.detailWidth().padding(vertical = 8.dp)) {
                        SectionTitle("Trailers")
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(videos) { video ->
                                // The site's in-page player can't run inside the app: YouTube
                                // (the app or the browser) plays it.
                                VideoCard(video = video, onClick = { video.youtubeUrl?.let(context::openExternal) })
                            }
                        }
                    }
                }
            }

            if (castTabs.isNotEmpty()) {
                item(key = "cast") {
                    CastSection(
                        titleId = detail.id,
                        tabs = castTabs,
                        onArtistClick = onArtistClick,
                        modifier = Modifier.detailWidth()
                    )
                }
            }

            detail.prods?.takeIf { it.isNotEmpty() }?.let { prods ->
                item(key = "prods") {
                    ProductionSection(prods = prods, onClick = onProdCompanyClick, modifier = Modifier.detailWidth())
                }
            }

            detail.colls.orEmpty().forEachIndexed { index, collection ->
                val titles = collection.others.orEmpty().filter { it.id != detail.id }
                if (titles.isNotEmpty()) {
                    item(key = "coll_$index") {
                        TitleCarousel(
                            title = collection.nama ?: "Collection",
                            items = titles.sortedByDescending { it.startYear.orEmpty() },
                            onTitleClick = onTitleClick,
                            modifier = Modifier.detailWidth().padding(vertical = 16.dp)
                        )
                    }
                }
            }

            // Always shown: signed out, "Write a review" opens sign-in (no button while the
            // first session check runs).
            item(key = "reviews") {
                ReviewsSection(
                    reviews = reviews,
                    hiddenAuthors = hiddenAuthors,
                    signedIn = signedIn,
                    canWrite = signedIn && isOnline,
                    onWrite = viewModel::openReviewEditor,
                    onSignIn = onSignInClick?.takeIf { signedOut },
                    onReport = { review ->
                        if (viewModel.canReportInApp(review)) {
                            viewModel.startReport(review)
                        } else {
                            reportTarget = review
                        }
                    },
                    onHide = viewModel::hideReviewer,
                    onShow = viewModel::showReviewer,
                    modifier = Modifier.detailWidth()
                )
            }

            detail.rec?.takeIf { it.isNotEmpty() }?.let { rec ->
                item(key = "rec") {
                    TitleCarousel(
                        title = "Recommended",
                        items = rec,
                        onTitleClick = onTitleClick,
                        modifier = Modifier.detailWidth().padding(vertical = 16.dp)
                    )
                }
            }

            detail.sim?.takeIf { it.isNotEmpty() }?.let { sim ->
                item(key = "sim") {
                    TitleCarousel(
                        title = "Similar",
                        items = sim,
                        onTitleClick = onTitleClick,
                        modifier = Modifier.detailWidth().padding(vertical = 16.dp)
                    )
                }
            }
        }

        DetailTopBar(title = detail.nama, showTitle = scrolled, onBack = onBackClick)
    }

    episodeSheetTile?.let { tile ->
        EpisodeLinksSheet(
            tile = tile,
            onOpen = { row -> openWatchUrl(context, row.watchUrl) },
            onDismiss = { openEpisodeTile = null }
        )
    }

    editor?.let { state ->
        ReviewEditorDialog(
            state = state,
            onTextChange = viewModel::onReviewTextChange,
            onSubmit = viewModel::submitReview,
            onDelete = viewModel::askDeleteReview,
            onDismiss = viewModel::closeReviewEditor,
            onOpenTerms = { context.openWebPage(SiteLinks.terms) }
        )
        if (state.confirmingDelete) {
            AlertDialog(
                onDismissRequest = viewModel::cancelDeleteReview,
                title = { Text("Delete your review?") },
                text = { Text("It will be removed from WatchWhatWhere. This can't be undone.") },
                confirmButton = {
                    TextButton(onClick = viewModel::deleteReview) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = { TextButton(onClick = viewModel::cancelDeleteReview) { Text("Keep") } }
            )
        }
    }

    if (confirmShareList) {
        AlertDialog(
            onDismissRequest = viewModel::dismissCreateShareList,
            title = { Text("Create a share list?") },
            text = {
                Text(
                    "Shared titles go into a list called \"My Shares\". WatchWhatWhere creates it as a " +
                        "public list: anyone with its link can see it. You can manage it in the Lists tab."
                )
            },
            confirmButton = { TextButton(onClick = viewModel::confirmCreateShareList) { Text("Create and add") } },
            dismissButton = { TextButton(onClick = viewModel::dismissCreateShareList) { Text("Cancel") } }
        )
    }

    report?.let { state ->
        ReportReasonDialog(
            state = state,
            onSelect = viewModel::selectReportReason,
            onSend = viewModel::sendReport,
            onDismiss = viewModel::cancelReport
        )
    }

    reportTarget?.let { review ->
        ReportReviewDialog(
            review = review,
            onSignIn = onSignInClick?.takeIf { signedOut }?.let { signIn ->
                {
                    reportTarget = null
                    signIn()
                }
            },
            onDismiss = { reportTarget = null },
            onConfirm = {
                reportTarget = null
                copyReportDetails(context, detail, review, viewModel.baseUrl)
                viewModel.showMessage("Report details copied: paste them into your message.")
                context.openWebPage(SiteLinks.contact)
            }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Header, info, share links
// ─────────────────────────────────────────────────────────────────────────────

private val DislikeBrown = Color(0xFFA1887F)

@Composable
private fun TitleHeader(detail: TitleDetail, height: Dp) {
    val data = detail.data
    val background = MaterialTheme.colorScheme.background
    // The backdrop may draw behind the status bar; the text sits at its bottom, clear of it.
    Box(
        modifier = Modifier
            .detailWidth()
            .height(height)
    ) {
        AsyncImage(
            model = rememberDetailImage(data?.backdropUrl),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.5f),
                        0.3f to Color.Transparent,
                        1f to background
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        ) {
            Text(
                text = detail.nama,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .testTag(TestTags.TITLE_NAME)
                    .semantics { heading() }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val rating = data?.averageRating?.toFloatOrNull() ?: data?.voteAverage?.toFloat()
                rating?.takeIf { it > 0f }?.let { RatingStars(it) }
                data?.startYear?.takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                }
                val runtime = data?.runtimeMinutes?.toIntOrNull() ?: data?.runtime
                runtime?.takeIf { it > 0 }?.let {
                    Text("$it min", style = MaterialTheme.typography.bodyMedium)
                }
            }
            detail.genres?.takeIf { it.isNotEmpty() }?.let { genres ->
                Text(
                    text = genres.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** The site's rating out of 10 as five stars (halves rounded), read out as one value. */
@Composable
private fun RatingStars(ratingOutOf10: Float) {
    val stars = kotlin.math.round(ratingOutOf10) / 2f
    val label = "%.1f".format(ratingOutOf10)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = "Rated $label out of 10" }
    ) {
        repeat(5) { index ->
            val value = index + 1
            val icon = when {
                stars >= value -> Icons.Filled.Star
                stars >= value - 0.5f -> Icons.AutoMirrored.Filled.StarHalf
                else -> Icons.Outlined.StarOutline
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (stars >= value - 0.5f) StarGold else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(" $label/10", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun TitleInfo(detail: TitleDetail, modifier: Modifier = Modifier) {
    val data = detail.data ?: return
    val context = LocalContext.current
    val homepage = data.homepage?.takeIf { it.isNotBlank() }
    val releaseDate = (data.releaseDate ?: data.firstAirDate)?.takeIf { it.isNotBlank() }
    val status = data.status?.takeIf { it.isNotBlank() }
    val budget = data.formatMoney(data.budget)
    val revenue = data.formatMoney(data.revenue)
    if (homepage == null && releaseDate == null && status == null && budget == null && revenue == null) return

    Column(modifier.padding(horizontal = 16.dp)) {
        homepage?.let { url ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClickLabel = "Open the official website", role = Role.Button) { context.openWebPage(url) }
                    .heightIn(min = 48.dp)
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Official Website",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Visit",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        releaseDate?.let { TitleInfoRow("Release Date", it) }
        status?.let { TitleInfoRow("Status", it) }
        budget?.let { TitleInfoRow("Budget", it) }
        revenue?.let { TitleInfoRow("Revenue", it) }
    }
}

@Composable
private fun TitleInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.35f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.65f)
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/** Share the page: the system share sheet, plus the sites the website offers. */
@Composable
private fun ShareLinks(shareUrl: String, shareText: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AssistChip(
            onClick = {
                val send = Intent(Intent.ACTION_SEND)
                    .putExtra(Intent.EXTRA_TEXT, "$shareText\n$shareUrl")
                    .setType("text/plain")
                try {
                    context.startActivity(Intent.createChooser(send, "Share via"))
                } catch (e: ActivityNotFoundException) {
                    context.openExternal(shareUrl)
                }
            },
            label = { Text("Share") },
            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) }
        )
        val links = listOf(
            "X" to "https://x.com/intent/tweet?text=${Uri.encode(shareText)}&url=${Uri.encode(shareUrl)}",
            "Bluesky" to "https://bsky.app/intent/compose?text=${Uri.encode("$shareText $shareUrl")}",
            "Facebook" to "https://www.facebook.com/sharer/sharer.php?u=${Uri.encode(shareUrl)}",
            "Reddit" to "https://www.reddit.com/submit?url=${Uri.encode(shareUrl)}&title=${Uri.encode(shareText)}"
        )
        links.forEach { (name, url) ->
            AssistChip(
                onClick = { context.openExternal(url) },
                label = { Text(name) },
                modifier = Modifier.semantics { contentDescription = "Share on $name" }
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Actions (vote, seen, watchlist, share list, rating)
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Like, Dislike, Seen, Watchlist, Share list and the rating. Signed out ([TagState.requiresSignIn])
 * the five buttons show, all off, and each opens sign-in ([onSignIn]); the rating needs a vote, so
 * it is left out.
 */
@Composable
private fun TitleActionBar(
    tagState: TagState,
    onVote: (String) -> Unit,
    onToggleWatchlist: () -> Unit,
    onToggleSeen: () -> Unit,
    onSetStar: (Int) -> Unit,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val loadError = tagState.loadError
    val signIn = tagState.requiresSignIn
    when {
        tagState.isLoading -> Box(
            modifier = modifier.height(112.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
        loadError != null -> Row(
            modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Couldn't load your ratings and lists. ${loadError.userMessage()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRetry) { Text("Retry") }
        }
        else -> Column(modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val toggle = Modifier.weight(1f)
                ActionToggle(
                    icon = if (tagState.vote == "up") Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp,
                    label = "Like",
                    checked = tagState.vote == "up",
                    busy = TagAction.VOTE in tagState.busy,
                    enabled = tagState.canRun(TagAction.VOTE),
                    activeColor = ThumbUpGreen,
                    requiresSignIn = signIn,
                    onToggle = { if (signIn) onSignIn() else onVote("up") },
                    modifier = toggle
                )
                ActionToggle(
                    icon = if (tagState.vote == "down") Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown,
                    label = "Dislike",
                    checked = tagState.vote == "down",
                    busy = TagAction.VOTE in tagState.busy,
                    enabled = tagState.canRun(TagAction.VOTE),
                    activeColor = ThumbDownRed,
                    requiresSignIn = signIn,
                    onToggle = { if (signIn) onSignIn() else onVote("down") },
                    modifier = toggle
                )
                ActionToggle(
                    icon = if (tagState.isSeen) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                    label = "Seen",
                    checked = tagState.isSeen,
                    busy = TagAction.SEEN in tagState.busy,
                    enabled = tagState.canRun(TagAction.SEEN),
                    activeColor = MaterialTheme.colorScheme.primary,
                    requiresSignIn = signIn,
                    onToggle = { if (signIn) onSignIn() else onToggleSeen() },
                    modifier = toggle
                )
                ActionToggle(
                    icon = if (tagState.onWatchlist) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    label = "Watchlist",
                    checked = tagState.onWatchlist,
                    busy = TagAction.WATCHLIST in tagState.busy,
                    enabled = tagState.canRun(TagAction.WATCHLIST),
                    activeColor = Color(0xFFFFA726),
                    requiresSignIn = signIn,
                    onToggle = { if (signIn) onSignIn() else onToggleWatchlist() },
                    modifier = toggle
                )
                ActionToggle(
                    icon = if (tagState.isShared) Icons.AutoMirrored.Filled.PlaylistAddCheck else Icons.AutoMirrored.Filled.PlaylistAdd,
                    label = "Share list",
                    checked = tagState.isShared,
                    busy = TagAction.SHARE in tagState.busy,
                    enabled = tagState.canRun(TagAction.SHARE),
                    activeColor = Color(0xFFBA68C8),
                    requiresSignIn = signIn,
                    onToggle = { if (signIn) onSignIn() else onShare() },
                    modifier = toggle
                )
            }
            if (!signIn) {
                Spacer(Modifier.height(4.dp))
                RatingRow(tagState = tagState, onSetStar = onSetStar)
            }
        }
    }
}

/**
 * A labelled on/off button: announced as a checkbox with its state; shows progress while saving.
 * Signed out ([requiresSignIn]) it is a button that opens sign-in, announced "Sign in to use".
 */
@Composable
private fun ActionToggle(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    busy: Boolean,
    enabled: Boolean,
    activeColor: Color,
    requiresSignIn: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint = if (checked) activeColor else MaterialTheme.colorScheme.onSurfaceVariant
    val action = if (requiresSignIn) {
        Modifier.clickable(enabled = enabled, onClickLabel = "Sign in", role = Role.Button, onClick = onToggle)
    } else {
        Modifier.toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .then(action)
            .semantics {
                stateDescription = when {
                    requiresSignIn -> "Sign in to use"
                    busy -> "Saving"
                    checked -> "On"
                    else -> "Off"
                }
            }
            .heightIn(min = 56.dp)
            .padding(vertical = 6.dp)
            .alpha(if (enabled || busy) 1f else 0.6f)
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            if (busy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = tint)
            } else {
                Icon(icon, contentDescription = null, tint = tint)
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Your rating, 1 to 5 (on the "dislike" scale when the title is disliked). Tap again to clear. */
@Composable
private fun RatingRow(tagState: TagState, onSetStar: (Int) -> Unit) {
    val disliked = tagState.vote == "down"
    val enabled = tagState.canRun(TagAction.STAR)
    val busy = TagAction.STAR in tagState.busy
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Your rating",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp)
        )
        repeat(5) { index ->
            val value = index + 1
            val filled = (tagState.starRating ?: 0) >= value
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(
                        selected = tagState.starRating == value,
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onSetStar(value) }
                    )
                    .semantics {
                        contentDescription = if (disliked) "Dislike rating $value of 5" else "$value of 5 stars"
                    }
            ) {
                val icon = when {
                    disliked && filled -> Icons.Filled.ThumbDown
                    disliked -> Icons.Outlined.ThumbDown
                    filled -> Icons.Filled.Star
                    else -> Icons.Outlined.StarOutline
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(if (disliked) 20.dp else 24.dp),
                    tint = when {
                        !filled -> MaterialTheme.colorScheme.onSurfaceVariant
                        disliked -> DislikeBrown
                        else -> StarGold
                    }
                )
            }
        }
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Watch options, episodes, trailers, cast, production
// ─────────────────────────────────────────────────────────────────────────────

/** One option per service (its cheapest way to watch), the user's priority services first, hidden ones last. */
private fun sortWatchOptions(
    watchUrls: List<WatchUrl>,
    prefs: Map<String, String>,
    costPriority: List<String>
): List<WatchUrl> {
    fun costRank(w: WatchUrl) = costPriority.indexOf(w.viewcost).takeIf { it >= 0 } ?: costPriority.size
    return watchUrls
        .groupBy { it.source ?: it.displayName }
        .map { (_, urls) -> urls.minByOrNull(::costRank) ?: urls.first() }
        .sortedWith(
            compareBy<WatchUrl> {
                when (prefs[it.source]) {
                    "prio" -> 0
                    "hide" -> 2
                    else -> 1
                }
            }.thenBy(::costRank)
        )
}

@Composable
private fun EpisodesSection(
    episodes: List<Episode>,
    freeKeys: Set<String>?,
    selectedSeason: Int,
    onSelectSeason: (Int) -> Unit,
    onEpisodeClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val seasons = remember(episodes) { episodes.mapNotNull { it.seasonnum }.distinct().sorted() }
    val season = selectedSeason.takeIf { it in seasons } ?: seasons.firstOrNull { it >= 1 } ?: seasons.firstOrNull()
    val shown = remember(episodes, season) {
        (if (season == null) episodes else episodes.filter { it.seasonnum == season }).sortedBy { it.episodenum ?: 0 }
    }
    Column(modifier.padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Episodes")
            if (season != null && seasons.size > 1) {
                var expanded by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { expanded = true }) {
                        Text("Season $season")
                        Icon(Icons.Filled.ArrowDropDown, contentDescription = "Choose a season")
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        seasons.forEach { s ->
                            DropdownMenuItem(
                                text = { Text("Season $s") },
                                onClick = {
                                    onSelectSeason(s)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
            } else if (season != null) {
                Text(
                    "Season $season",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(shown) { episode ->
                EpisodeCard(
                    episode = episode,
                    free = EpisodeWatch.isFree(episode, freeKeys),
                    onClick = episode.titleId?.let { id -> { onEpisodeClick(id) } }
                )
            }
        }
    }
}

/**
 * An episode: its still, number and name, and the “FREE” badge when it has a free watch link
 * (spec F6.6). A tap opens the episode's own title page (cast, where to watch, reviews); an
 * episode without an id is shown but can't be opened.
 */
@Composable
private fun EpisodeCard(episode: Episode, free: Boolean, onClick: (() -> Unit)?) {
    val name = episode.name?.takeIf { it.isNotBlank() } ?: episode.nama.orEmpty()
    val position = "Season ${episode.seasonnum ?: 0}, episode ${episode.episodenum ?: 0}"
    val description = buildString {
        append(if (name.isBlank()) position else "$position: $name")
        if (free) append(", free")
    }
    val action = if (onClick != null) {
        Modifier.clickable(onClickLabel = "Open episode", role = Role.Button, onClick = onClick)
    } else {
        Modifier.semantics(mergeDescendants = true) {}
    }
    Column(
        modifier = Modifier
            .width(200.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(action)
            .semantics { contentDescription = description }
    ) {
        Box {
            AsyncImage(
                model = rememberDetailImage(episode.resolvedStillPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            )
            // TalkBack hears "free" from the card's description.
            if (free) FreeBadge(Modifier.align(Alignment.TopStart))
        }
        // Read out as the card's description instead.
        Text(
            text = "S${episode.seasonnum ?: 0} E${episode.episodenum ?: 0}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .padding(start = 8.dp, end = 8.dp, top = 6.dp)
                .clearAndSetSemantics {}
        )
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(start = 8.dp, end = 8.dp, bottom = 8.dp, top = 2.dp)
                .clearAndSetSemantics {}
        )
    }
}

/**
 * On an episode page: the series it is part of (poster, name, season and episode), opening the
 * series' page. Read as one item: "Part of <series>, Season <s>, Episode <e>".
 */
@Composable
private fun SeriesRow(link: SeriesLink, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val position = if (link.season != null && link.episode != null) "Season ${link.season}, Episode ${link.episode}" else null
    val title = link.name.ifBlank { "View series" }
    val description = buildString {
        append(if (link.name.isBlank()) "View series" else "Part of ${link.name}")
        if (position != null) append(", ").append(position)
    }
    Row(
        modifier = modifier
            .clickable(onClickLabel = "Open series", role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val poster = link.posterUrl
        if (poster != null) {
            AsyncImage(
                model = rememberDetailImage(poster),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 32.dp, height = 48.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
        } else {
            Icon(
                Icons.Outlined.VideoLibrary,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clearAndSetSemantics {}
            )
            if (position != null) {
                Text(
                    text = position,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun VideoCard(video: Video, onClick: () -> Unit) {
    val name = video.nama?.takeIf { it.isNotBlank() } ?: video.typa ?: "Video"
    Column(
        modifier = Modifier
            .width(200.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClickLabel = "Play on YouTube", role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = rememberDetailImage(video.youtubeThumbnail),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
            }
        }
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
        )
    }
}

private val CrewCategories = setOf("director", "writer", "producer", "composer", "cinematographer", "editor")

/** Cast, Crew and Other tabs (only the ones with people). */
private fun castTabsOf(members: List<CastMember>): List<Pair<String, List<CastMember>>> {
    val cast = members.filter { it.category == "actor" || it.category == "actress" }
    val crew = members.filter { it.category?.lowercase() in CrewCategories }
    val castOrCrew = (cast + crew).toHashSet()
    val other = members.filter { it !in castOrCrew }
    return buildList {
        if (cast.isNotEmpty()) add("Cast" to cast)
        if (crew.isNotEmpty()) add("Crew" to crew)
        if (other.isNotEmpty()) add("Other" to other)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CastSection(
    titleId: Long,
    tabs: List<Pair<String, List<CastMember>>>,
    onArtistClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var selected by rememberSaveable(titleId) { mutableIntStateOf(0) }
    val tab = selected.coerceIn(0, tabs.lastIndex)
    Column(modifier.padding(vertical = 8.dp)) {
        SecondaryTabRow(
            selectedTabIndex = tab,
            containerColor = Color.Transparent,
            modifier = Modifier.padding(horizontal = 16.dp)
        ) {
            tabs.forEachIndexed { index, (label, members) ->
                Tab(
                    selected = index == tab,
                    onClick = { selected = index },
                    text = { Text("$label (${members.size})", maxLines = 1) }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tabs[tab].second) { member ->
                CastCard(member = member, onClick = { member.artistid?.let(onArtistClick) })
            }
        }
    }
}

@Composable
private fun CastCard(member: CastMember, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(88.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = member.artistid != null, role = Role.Button, onClick = onClick)
            .padding(4.dp)
    ) {
        val photo = member.profileUrl
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (photo != null) {
                AsyncImage(
                    model = rememberDetailImage(photo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = member.name ?: "",
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        member.characters?.firstOrNull()?.takeIf { it.isNotBlank() }?.let { role ->
            Text(
                text = role,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProductionSection(
    prods: List<ProductionCompany>,
    onClick: (Long, String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.padding(vertical = 8.dp)) {
        SectionTitle("Production")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(prods) { company ->
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable(role = Role.Button) { onClick(company.id, company.nama) }
                        .testTag(TestTags.PRODUCTION_COMPANY)
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    company.logoUrl?.let { logo ->
                        AsyncImage(
                            model = rememberDetailImage(logo),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color.White)
                                .padding(2.dp)
                        )
                    }
                    Text(
                        text = company.nama.ifBlank { "Production company" },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Reviews
// ─────────────────────────────────────────────────────────────────────────────

/** The reviews to show: the user's own (with this session's change applied) and everyone else's. */
private data class TitleReviews(val mine: Review?, val others: List<Review>)

private fun reviewsOf(detail: TitleDetail, userName: String?, change: OwnReviewChange?): TitleReviews {
    val name = userName?.trim()?.takeIf { it.isNotEmpty() }
    val site = detail.reviewsSite.orEmpty().map { it.copy(source = "user") }
    fun isMine(r: Review) = name != null && r.author?.trim().equals(name, ignoreCase = true)
    val mine = when (change) {
        is OwnReviewChange.Posted -> Review(author = name, content = change.text, source = "user")
        OwnReviewChange.Deleted -> null
        null -> site.firstOrNull(::isMine)
    }
    val others = site.filterNot(::isMine) +
        detail.reviews.orEmpty().map { it.copy(source = it.source ?: "tmdb") }
    return TitleReviews(mine, others.filter { !it.content.isNullOrBlank() })
}

/**
 * The reviews, with "Write a review" (or "Edit your review"). Signed out the button opens sign-in
 * ([onSignIn]); signed in it needs a connection.
 */
@Composable
private fun ReviewsSection(
    reviews: TitleReviews,
    hiddenAuthors: Set<String>,
    signedIn: Boolean,
    canWrite: Boolean,
    onWrite: () -> Unit,
    onSignIn: (() -> Unit)?,
    onReport: (Review) -> Unit,
    onHide: (Review) -> Unit,
    onShow: (Review) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val count = reviews.others.size + (if (reviews.mine != null) 1 else 0)
    Column(modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (count > 0) "Reviews ($count)" else "Reviews",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
            if (signedIn) {
                FilledTonalButton(onClick = onWrite, enabled = canWrite) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (reviews.mine != null) "Edit your review" else "Write a review")
                }
            } else if (onSignIn != null) {
                FilledTonalButton(onClick = onSignIn) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Write a review")
                }
            }
        }
        if (signedIn && !canWrite) {
            Text(
                text = "You're offline: reviews can be written once you're back online.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(8.dp))

        reviews.mine?.let { mine ->
            ReviewCard(
                review = mine,
                heading = "Your review",
                expanded = true,
                menu = null
            )
            Spacer(Modifier.height(8.dp))
        }

        if (reviews.others.isEmpty()) {
            if (reviews.mine == null) {
                Text(
                    text = "No reviews yet. Be the first to write one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            val shown = if (expanded) reviews.others else reviews.others.take(1)
            shown.forEachIndexed { index, review ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                val key = HiddenReviewers.keyOf(review)
                if (key != null && key in hiddenAuthors) {
                    HiddenReviewRow(review = review, onShow = { onShow(review) }, onReport = { onReport(review) })
                } else {
                    ReviewCard(
                        review = review,
                        heading = null,
                        expanded = expanded,
                        menu = { ReviewMenu(review = review, onReport = onReport, onHide = onHide.takeIf { key != null }) }
                    )
                }
            }
            val first = reviews.others.first()
            if (reviews.others.size > 1 || (first.content?.length ?: 0) > 150) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(if (expanded) "Show less" else "Show all reviews (${reviews.others.size})")
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(
    review: Review,
    heading: String?,
    expanded: Boolean,
    menu: (@Composable () -> Unit)?
) {
    val locale = LocalConfiguration.current.locales[0]
    // TMDB reviews carry their date; member reviews only the time they were written (tima).
    val dateText = remember(review.data, review.tima, locale) { review.dateText(locale) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 12.dp, top = 4.dp, bottom = 12.dp, end = 4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    .semantics(mergeDescendants = true) {}
            ) {
                heading?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Person,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (review.source == "user") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = review.author?.takeIf { it.isNotBlank() } ?: "Anonymous",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = if (review.source == "user") "Member" else "TMDB",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                dateText?.let { date ->
                    Text(
                        text = date,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            menu?.invoke()
        }
        Text(
            text = review.content.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.87f),
            maxLines = if (expanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(end = 8.dp)
        )
    }
}

/** Report (Google Play user-generated content policy) and hide-this-reviewer actions. */
@Composable
private fun ReviewMenu(review: Review, onReport: (Review) -> Unit, onHide: ((Review) -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    val author = review.author?.trim()?.takeIf { it.isNotEmpty() } ?: "Anonymous"
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = "Options for the review by $author")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("Report review") },
                leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                onClick = {
                    open = false
                    onReport(review)
                }
            )
            onHide?.let { hide ->
                DropdownMenuItem(
                    text = { Text("Hide reviews from $author") },
                    leadingIcon = { Icon(Icons.Filled.Block, contentDescription = null) },
                    onClick = {
                        open = false
                        hide(review)
                    }
                )
            }
        }
    }
}

/** A review from a reviewer the user hid: one line, with Show (undo) and Report in its menu. */
@Composable
private fun HiddenReviewRow(review: Review, onShow: () -> Unit, onReport: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val author = review.author?.trim()?.takeIf { it.isNotEmpty() } ?: "Anonymous"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.VisibilityOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "You hid reviews from $author.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        )
        Box {
            IconButton(onClick = { open = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = "Options for the hidden review by $author")
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                DropdownMenuItem(
                    text = { Text("Show reviews from $author") },
                    leadingIcon = { Icon(Icons.Filled.Visibility, contentDescription = null) },
                    onClick = {
                        open = false
                        onShow()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Report review") },
                    leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                    onClick = {
                        open = false
                        onReport()
                    }
                )
            }
        }
    }
}

/**
 * Reporting through the contact page: for signed-out users (offered to sign in first when
 * [onSignIn] is given) and reviews the site can't identify from the app.
 */
@Composable
private fun ReportReviewDialog(
    review: Review,
    onSignIn: (() -> Unit)?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val author = review.author?.trim()?.takeIf { it.isNotEmpty() } ?: "Anonymous"
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Flag, contentDescription = null) },
        title = { Text("Report this review?") },
        text = {
            Text(
                if (onSignIn != null) {
                    "Sign in to report it from the app. You can also report it through the contact " +
                        "page: the details of this review by $author are copied, so you can paste " +
                        "them into your message and tell us what's wrong with it."
                } else {
                    "Reports go to the WatchWhatWhere team through the contact page. The details of " +
                        "this review by $author are copied, so you can paste them into your message " +
                        "and tell us what's wrong with it."
                }
            )
        },
        confirmButton = {
            if (onSignIn != null) {
                TextButton(onClick = onSignIn) { Text("Sign in to report") }
            } else {
                TextButton(onClick = onConfirm) { Text("Copy details and open") }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                if (onSignIn != null) TextButton(onClick = onConfirm) { Text("Copy details and open") }
            }
        }
    )
}

/** Report a review from the app: pick a reason, Send (POST func=report); progress while it goes. */
@Composable
private fun ReportReasonDialog(
    state: ReviewReportState,
    onSelect: (ReviewReportReason) -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit
) {
    val author = state.review.author?.trim()?.takeIf { it.isNotEmpty() } ?: "Anonymous"
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Flag, contentDescription = null) },
        title = { Text("Report this review") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("What's wrong with the review by $author?")
                Spacer(Modifier.height(8.dp))
                Column(Modifier.selectableGroup()) {
                    ReviewReportReason.entries.forEach { reason ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = state.reason == reason,
                                    enabled = !state.sending,
                                    role = Role.RadioButton,
                                    onClick = { onSelect(reason) }
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = state.reason == reason, onClick = null, enabled = !state.sending)
                            Spacer(Modifier.width(8.dp))
                            Text(reason.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                state.error?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        // Read out when it appears.
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onSend, enabled = state.reason != null && !state.sending) {
                if (state.sending) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Sending…")
                } else {
                    Text("Send")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !state.sending) { Text("Cancel") } }
    )
}

/** The review being reported, as text for the contact form (public information only). */
private fun copyReportDetails(context: Context, detail: TitleDetail, review: Review, baseUrl: String) {
    val text = buildString {
        appendLine("Report of a review on WatchWhatWhere")
        appendLine("Title: ${detail.nama} ($baseUrl/title/${detail.id})")
        appendLine("Reviewer: ${review.author?.trim()?.takeIf { it.isNotEmpty() } ?: "Anonymous"} (${if (review.source == "user") "WatchWhatWhere member" else "TMDB review"})")
        val date = review.data?.trim()?.takeIf { it.isNotEmpty() }
        when {
            date != null -> appendLine("Date: $date")
            review.tima != null -> review.dateText(context.resources.configuration.locales[0])
                ?.let { appendLine("Date: $it (tima ${review.tima})") }
        }
        appendLine("Review: ${review.content.orEmpty().take(500)}")
        append("What's wrong with it: ")
    }
    context.getSystemService(ClipboardManager::class.java)
        ?.setPrimaryClip(ClipData.newPlainText("Review report", text))
}

@Composable
private fun ReviewEditorDialog(
    state: ReviewEditorState,
    onTextChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onOpenTerms: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (state.hasExisting) "Edit your review" else "Write a review") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (state.isLoading) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(32.dp))
                    }
                } else {
                    OutlinedTextField(
                        value = state.text,
                        onValueChange = onTextChange,
                        enabled = !state.isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 280.dp),
                        placeholder = { Text("Share your thoughts...") },
                        supportingText = { Text("${state.text.length} / $MAX_REVIEW_LENGTH") }
                    )
                }
                state.error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Text(
                    text = "Reviews are public. By posting you agree to the Terms of Service.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                TextButton(onClick = onOpenTerms, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text("Read the Terms of Service")
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSubmit,
                enabled = !state.isLoading && !state.isSaving && state.text.isNotBlank()
            ) {
                if (state.isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text(if (state.hasExisting) "Update" else "Post")
                }
            }
        },
        dismissButton = {
            Row {
                if (state.hasExisting) {
                    TextButton(onClick = onDelete, enabled = !state.isSaving && !state.isLoading) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss, enabled = !state.isSaving) { Text("Cancel") }
            }
        }
    )
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared by the detail screens (title, artist, production company, search)
// ─────────────────────────────────────────────────────────────────────────────

/** Text and lists don't stretch across very wide windows (tablets, desktop windows). */
internal val DetailMaxWidth = 840.dp

internal fun Modifier.detailWidth(): Modifier = this.widthIn(max = DetailMaxWidth).fillMaxWidth()

/** An image request built once per URL (not on every recomposition). */
@Composable
internal fun rememberDetailImage(url: String?): ImageRequest {
    val context = LocalContext.current
    return remember(url) { ImageRequest.Builder(context).data(url).crossfade(true).build() }
}

/** Hidden, removed or adult: say so plainly, with a way back (never a saved copy). */
@Composable
internal fun NotAvailableState(title: String, message: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag(TestTags.NOT_AVAILABLE)
            .verticalScroll(rememberScrollState())
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Filled.VisibilityOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onBack) { Text("Go back") }
    }
}

/** "This is the copy saved on the phone" (offline, or the site couldn't be reached), with Retry. */
@Composable
internal fun SavedCopyNotice(savedAt: Long, error: Throwable?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    // Same wording as the lists' SavedCopyBanner ("just now", "5 minutes ago", "yesterday").
    val ago = remember(savedAt) { savedAgo(savedAt) }
    val text = if (error == null || error.isNetworkError()) {
        "Saved copy ($ago). You're offline or the site can't be reached."
    } else {
        "Saved copy ($ago). ${error.userMessage()}"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 8.dp)
        )
        TextButton(onClick = onRetry) { Text("Retry") }
    }
}
