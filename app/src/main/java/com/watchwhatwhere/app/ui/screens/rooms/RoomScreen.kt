package com.watchwhatwhere.app.ui.screens.rooms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.watchwhatwhere.app.data.rooms.PlayerErrors
import com.watchwhatwhere.app.data.rooms.RoomEnd
import com.watchwhatwhere.app.data.rooms.RoomLinks
import com.watchwhatwhere.app.data.rooms.RoomReport
import com.watchwhatwhere.app.data.rooms.RoomRules
import com.watchwhatwhere.app.data.rooms.RoomTexts
import com.watchwhatwhere.app.ui.SiteLinks
import com.watchwhatwhere.app.ui.openWebPage
import com.watchwhatwhere.app.ui.shareLink
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import com.watchwhatwhere.app.ui.theme.StarGold
import kotlinx.coroutines.launch
import kotlin.math.max

/** The YouTube player's smallest size (YouTube API Services policy: 200 × 200). */
private val MIN_PLAYER = 200.dp

/** Landscape: the player takes 60 % of the width, but at least this (16:9 at 200 dp high). */
private val MIN_LANDSCAPE_PLAYER_WIDTH = 356.dp

/** Landscape: a panel narrower than this isn't shown beside the player (a sheet instead). */
private val MIN_SIDE_PANEL = 240.dp

/** Portrait: the tabs and their content get at least this much height (the page scrolls when short). */
private val MIN_PANEL_HEIGHT = 320.dp

private const val TAB_CHAT = 0
private const val TAB_QUEUE = 1
private const val TAB_PEOPLE = 2

/**
 * One watch room (spec F14.6, F14.7): the open flow's screens, then the room with its player,
 * “Now playing” and the sync chip, the connection banner, and the Chat, Queue and People tabs.
 * The bottom bar is hidden here. [onClose] leaves for the Rooms list (with a message for it).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomScreen(
    onBack: () -> Unit,
    onClose: (String?) -> Unit,
    onSignIn: () -> Unit,
    viewModel: RoomViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val hidden by viewModel.hiddenUsers.collectAsStateWithLifecycle()
    val online by viewModel.isOnline.collectAsStateWithLifecycle()
    val close by viewModel.close.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val activity = LocalActivity.current
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // The app window's size (split screen and free-form windows included), in dp.
    val windowSize = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }

    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    // Landscape on a small phone: the panel can't sit beside a 356 dp player, so it is a sheet.
    val narrowLandscape = landscape &&
        windowSize.width - maxOf(windowSize.width * 0.6f, MIN_LANDSCAPE_PLAYER_WIDTH) < MIN_SIDE_PANEL

    var tab by rememberSaveable { mutableIntStateOf(TAB_CHAT) }
    var chatHidden by rememberSaveable { mutableStateOf(false) }
    var panelSheet by rememberSaveable { mutableStateOf(false) }
    var personSheet by rememberSaveable { mutableStateOf<String?>(null) }
    var report by rememberSaveable(stateSaver = ReportTargetSaver) { mutableStateOf<ReportTarget?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onStop(activity?.isChangingConfigurations == true) }

    LaunchedEffect(close) {
        close?.let { onClose(it.message) }
    }
    LaunchedEffect(message) {
        val shown = message ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(shown.text, actionLabel = shown.actionLabel, withDismissAction = true)
        if (result == SnackbarResult.ActionPerformed) shown.onAction?.invoke()
        viewModel.messageShown(shown)
    }

    val joined = state.phase == RoomPhase.Joined
    val panelBeside = !landscape || (!narrowLandscape && !chatHidden)
    val chatVisible = joined && tab == TAB_CHAT && (panelBeside || panelSheet)
    LaunchedEffect(chatVisible) { viewModel.chatShown(chatVisible) }

    val leave: () -> Unit = {
        viewModel.leave()
        onBack()
    }
    BackHandler(onBack = leave)
    val signIn: () -> Unit = {
        viewModel.requestSignIn()
        onSignIn()
    }
    val whisperTo: (String, String) -> Unit = { userId, name ->
        viewModel.startWhisper(userId, name)
        tab = TAB_CHAT
        personSheet = null
        if (landscape && !panelBeside) panelSheet = true
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            RoomTopBar(
                state = state,
                online = online,
                landscape = landscape,
                panelShown = panelBeside,
                onBack = leave,
                onFavorite = viewModel::toggleFavorite,
                onShare = {
                    val name = state.model.room?.name ?: state.roomName.orEmpty()
                    context.shareLink(RoomLinks.shareText(name, viewModel.hash), "$name - WatchWhatWhere")
                },
                onMembers = viewModel::openMembers,
                onSettings = viewModel::openSettings,
                onToggleChat = {
                    if (narrowLandscape) panelSheet = true else chatHidden = !chatHidden
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            when (val phase = state.phase) {
                is RoomPhase.Opening -> StatusContent(
                    text = if (phase.reconnecting) "Disconnected — reconnecting…" else "Connecting to room…"
                )
                is RoomPhase.Password -> PasswordContent(
                    phase = phase,
                    password = state.password,
                    online = online,
                    onPassword = viewModel::setPassword,
                    onJoin = viewModel::submitPassword,
                    onBack = leave
                )
                RoomPhase.OpenFailed -> MessageContent(
                    title = "Connection error",
                    text = "Could not connect to room.",
                    primary = "Try again" to viewModel::retryOpen,
                    onBack = leave
                )
                RoomPhase.Disconnected -> MessageContent(
                    title = null,
                    text = "Disconnected. Tap Rejoin to try again.",
                    primary = "Rejoin" to viewModel::rejoin,
                    onBack = leave
                )
                is RoomPhase.Ended -> EndedContent(
                    end = phase.end,
                    onSignIn = signIn,
                    onRetry = viewModel::retryJoin,
                    onBack = leave,
                    onClosed = { onClose(null) }
                )
                RoomPhase.Joined -> {
                    val panel: @Composable (Modifier) -> Unit = { modifier ->
                        RoomPanel(
                            state = state,
                            hidden = hidden,
                            tab = tab,
                            onTab = { tab = it },
                            viewModel = viewModel,
                            onWhisper = whisperTo,
                            onReport = { report = it },
                            onPerson = { personSheet = it },
                            onSignIn = signIn,
                            onOpenTerms = { context.openWebPage(SiteLinks.terms) },
                            modifier = modifier
                        )
                    }
                    RoomContent(
                        state = state,
                        viewModel = viewModel,
                        landscape = landscape,
                        panelBeside = panelBeside,
                        panel = panel
                    )
                    if (landscape && !panelBeside && panelSheet) {
                        val sheetState = rememberBottomSheetState(
                            initialValue = SheetValue.Hidden,
                            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
                        )
                        ModalBottomSheet(onDismissRequest = { panelSheet = false }, sheetState = sheetState) {
                            panel(
                                Modifier
                                    .fillMaxWidth()
                                    .height(maxOf(MIN_SIDE_PANEL, windowSize.height * 0.75f))
                            )
                        }
                    }
                }
            }
        }
    }

    // Sheets and dialogs of the room.
    if (joined) {
        val model = state.model
        val permissions = model.permissions
        val live = state.connection == RoomConnection.LIVE && online
        personSheet?.let { userId ->
            val people = RoomRules.people(model.members, permissions.ownerId, model.activeHostId, model.myUserId, hidden)
            val person = people.firstOrNull { it.userId == userId }
            if (person == null) {
                LaunchedEffect(userId) { personSheet = null }
            } else {
                PersonSheet(
                    person = person,
                    permissions = permissions,
                    live = live,
                    onWhisper = { whisperTo(person.userId, person.name) },
                    onMakeHost = {
                        viewModel.makeHost(person.userId)
                        personSheet = null
                    },
                    onRole = { role, value -> viewModel.setRole(person.userId, role, value) },
                    onKick = {
                        viewModel.kick(person.userId)
                        personSheet = null
                    },
                    onHide = {
                        viewModel.hideMessages(person.userId, person.name)
                        personSheet = null
                    },
                    onShow = {
                        viewModel.showMessages(person.userId)
                        personSheet = null
                    },
                    onReport = {
                        personSheet = null
                        report = ReportTarget(person.userId, person.name, null, System.currentTimeMillis())
                    },
                    onDismiss = { personSheet = null }
                )
            }
        }
        state.members?.let { panel ->
            MembersDialog(
                panel = panel,
                permissions = permissions,
                live = live,
                onFilter = viewModel::setMembersFilter,
                onPage = viewModel::membersPage,
                onRetry = viewModel::retryMembers,
                onToggle = viewModel::toggleMemberRole,
                onDismiss = viewModel::closeMembers
            )
        }
        val settings = state.settings
        if (settings != null && permissions.isOwner) {
            RoomSettingsSheet(
                sheet = settings,
                roomName = model.room?.name.orEmpty(),
                online = online,
                onForm = viewModel::editSettings,
                onPassword = viewModel::setSettingsPassword,
                onSave = viewModel::saveSettings,
                onDelete = viewModel::askDelete,
                onConfirmDelete = viewModel::deleteRoom,
                onCancelDelete = viewModel::cancelDelete,
                onDismiss = viewModel::closeSettings
            )
        }
    }
    report?.let { target ->
        ReportDialog(
            name = target.name,
            onConfirm = {
                report = null
                val text = RoomReport.text(
                    roomName = state.model.room?.name ?: state.roomName.orEmpty(),
                    hash = viewModel.hash,
                    userName = target.name,
                    userId = target.userId,
                    message = target.message,
                    timeMillis = target.timeMillis
                )
                context.getSystemService(ClipboardManager::class.java)
                    ?.setPrimaryClip(ClipData.newPlainText("Room report", text))
                context.openWebPage(SiteLinks.contact)
                // Android 13 and later show their own notice when something is copied.
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    scope.launch { snackbarHostState.showSnackbar("Details copied. Paste them into your message.") }
                }
            },
            onDismiss = { report = null }
        )
    }
}

/** Keeps an open report dialog across rotation and process death. */
private val ReportTargetSaver = listSaver<ReportTarget?, Any>(
    save = { target ->
        if (target == null) emptyList()
        else listOf(target.userId, target.name, target.message ?: "", target.message != null, target.timeMillis)
    },
    restore = { list ->
        if (list.size < 5) null
        else ReportTarget(
            userId = list[0] as String,
            name = list[1] as String,
            message = if (list[3] as Boolean) list[2] as String else null,
            timeMillis = list[4] as Long
        )
    }
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomTopBar(
    state: RoomUiState,
    online: Boolean,
    landscape: Boolean,
    panelShown: Boolean,
    onBack: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    onMembers: () -> Unit,
    onSettings: () -> Unit,
    onToggleChat: () -> Unit
) {
    val room = state.model.room.takeIf { state.phase == RoomPhase.Joined }
    val title = room?.name ?: state.roomName
    var menuOpen by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Column {
                if (title != null) {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                if (room != null) {
                    Text(
                        text = room.hostMode.subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Rooms")
            }
        },
        actions = {
            if (room != null) {
                val model = state.model
                val permissions = model.permissions
                if (!model.isGuest) {
                    val favorite = model.isFavorite
                    IconButton(onClick = onFavorite, enabled = online && !state.favoriteBusy) {
                        Icon(
                            imageVector = if (favorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (favorite) "Remove from favorites" else "Add to favorites",
                            tint = if (favorite) StarGold else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "Share room link")
                }
                val items = buildList<Pair<String, () -> Unit>> {
                    if (permissions.canModerate) add("Members" to onMembers)
                    if (permissions.isOwner) add("Room settings" to onSettings)
                    if (landscape) add((if (panelShown) "Hide chat" else "Show chat") to onToggleChat)
                }
                if (items.isNotEmpty()) {
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            items.forEach { (label, action) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        menuOpen = false
                                        action()
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        windowInsets = ScreenInsets.topBar,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}

/**
 * The room: portrait has the player on top and the tabs below (the page scrolls when the keyboard
 * leaves too little room); landscape has the player at the left (60 %) and the tabs at the right,
 * or the player alone when the chat is hidden (decision D13).
 */
@Composable
private fun RoomContent(
    state: RoomUiState,
    viewModel: RoomViewModel,
    landscape: Boolean,
    panelBeside: Boolean,
    panel: @Composable (Modifier) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        if (!landscape) {
            val playerHeight = maxOf(maxWidth * 9f / 16f, MIN_PLAYER)
            TopThenPanel(
                viewportHeight = viewportHeight,
                minPanelHeight = MIN_PANEL_HEIGHT,
                top = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        PlayerArea(state, viewModel, Modifier.fillMaxWidth().height(playerHeight))
                        UnderPlayer(state, viewModel)
                    }
                },
                panel = { panel(Modifier.fillMaxSize()) }
            )
        } else {
            val playerWidth = if (panelBeside) maxOf(maxWidth * 0.6f, MIN_LANDSCAPE_PLAYER_WIDTH) else maxWidth
            val playerHeight = maxOf(MIN_PLAYER, minOf(playerWidth * 9f / 16f, viewportHeight - 56.dp))
            Row(modifier = Modifier.fillMaxSize()) {
                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .width(playerWidth)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = viewportHeight)
                ) {
                    PlayerArea(state, viewModel, Modifier.fillMaxWidth().height(playerHeight))
                    UnderPlayer(state, viewModel)
                }
                if (panelBeside) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        val panelHeight = maxOf(maxHeight, MIN_SIDE_PANEL)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            panel(Modifier.fillMaxWidth().height(panelHeight))
                        }
                    }
                }
            }
        }
    }
}

/**
 * [top] above [panel], in a column that scrolls: the panel fills what [top] leaves of
 * [viewportHeight], but is never shorter than [minPanelHeight] (then the column scrolls, so the
 * chat input stays reachable above the keyboard).
 */
@Composable
private fun TopThenPanel(
    viewportHeight: Dp,
    minPanelHeight: Dp,
    top: @Composable () -> Unit,
    panel: @Composable () -> Unit
) {
    Layout(
        content = {
            Box { top() }
            Box { panel() }
        },
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val topPlaceable = measurables[0].measure(Constraints(minWidth = width, maxWidth = width))
        val panelHeight = max(minPanelHeight.roundToPx(), viewportHeight.roundToPx() - topPlaceable.height)
        val panelPlaceable = measurables[1].measure(Constraints.fixed(width, panelHeight))
        layout(width, topPlaceable.height + panelHeight) {
            topPlaceable.place(0, 0)
            panelPlaceable.place(0, topPlaceable.height)
        }
    }
}

/** The player, with the idle placeholder or the “couldn't load” message over it. */
@Composable
private fun PlayerArea(state: RoomUiState, viewModel: RoomViewModel, modifier: Modifier) {
    Box(modifier = modifier.background(Color.Black)) {
        RoomPlayerView(
            generation = state.playerGeneration,
            commands = viewModel.playerCommands,
            cookiesCleared = viewModel::webViewCookiesCleared,
            onCookiesCleared = viewModel::markWebViewCookiesCleared,
            onPageLoading = viewModel::onPlayerPageLoading,
            onPoll = viewModel::onPlayerPoll,
            onGone = viewModel::onPlayerGone,
            onUnavailable = viewModel::onPlayerUnavailable,
            modifier = Modifier.fillMaxSize()
        )
        when {
            state.playerFailed -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(16.dp)
            ) {
                Text(
                    text = PlayerErrors.PLAYER_FAILED,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                TextButton(onClick = viewModel::retryPlayer) { Text("Retry") }
            }
            state.model.playback.isIdle -> Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(16.dp)
            ) {
                Text(
                    text = "Add a YouTube URL to the queue to start watching!",
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

/** “Now playing: <title>” and the sync chip, then the connection banner. */
@Composable
private fun UnderPlayer(state: RoomUiState, viewModel: RoomViewModel) {
    val model = state.model
    val showSync = !model.permissions.isActiveHost
    val playing = !model.playback.isIdle
    if (playing || showSync) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            if (playing) {
                Text(
                    text = RoomTexts.nowPlaying(model.playback.title.orEmpty()),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            if (showSync) {
                Spacer(Modifier.width(8.dp))
                SyncChip(state, onSync = viewModel::requestSync)
            }
        }
    }
    ConnectionBanner(state.connection, onRejoin = viewModel::rejoin)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SyncChip(state: RoomUiState, onSync: () -> Unit) {
    val (label, icon) = when (state.connection) {
        RoomConnection.RECONNECTING, RoomConnection.REJOINING -> "Reconnecting…" to Icons.Filled.Sync
        RoomConnection.DISCONNECTED -> "Disconnected" to Icons.Filled.CloudOff
        RoomConnection.LIVE -> if (state.synced) "Synced" to Icons.Filled.Check else "Sync" to Icons.Filled.Sync
    }
    AssistChip(
        onClick = onSync,
        enabled = state.connection == RoomConnection.LIVE,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) }
    )
}

/** The banner while the room isn't connected (a polite live region, spec F14.7). */
@Composable
private fun ConnectionBanner(connection: RoomConnection, onRejoin: () -> Unit) {
    val text = when (connection) {
        RoomConnection.LIVE -> return
        RoomConnection.RECONNECTING -> "Disconnected — reconnecting…"
        RoomConnection.DISCONNECTED -> "Disconnected. Tap Rejoin to try again."
        RoomConnection.REJOINING -> "Rejoining…"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer)
            .heightIn(min = 40.dp)
            .padding(start = 16.dp, end = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )
        if (connection == RoomConnection.DISCONNECTED) {
            TextButton(onClick = onRejoin) { Text("Rejoin", color = MaterialTheme.colorScheme.onErrorContainer) }
        }
    }
}

/** The tabs: Chat (with its unread count), Queue (<n>) and People (<n>). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoomPanel(
    state: RoomUiState,
    hidden: Set<String>,
    tab: Int,
    onTab: (Int) -> Unit,
    viewModel: RoomViewModel,
    onWhisper: (String, String) -> Unit,
    onReport: (ReportTarget) -> Unit,
    onPerson: (String) -> Unit,
    onSignIn: () -> Unit,
    onOpenTerms: () -> Unit,
    modifier: Modifier
) {
    val model = state.model
    val permissions = model.permissions
    val people = remember(model.members, permissions.ownerId, model.activeHostId, model.myUserId, hidden) {
        RoomRules.people(model.members, permissions.ownerId, model.activeHostId, model.myUserId, hidden)
    }
    val rows = remember(model.chat, hidden) { model.chat.visible(hidden) }
    val live = state.connection == RoomConnection.LIVE
    Column(modifier = modifier) {
        PrimaryScrollableTabRow(
            selectedTabIndex = tab,
            edgePadding = 8.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = tab == TAB_CHAT,
                onClick = { onTab(TAB_CHAT) },
                text = {
                    val unread = state.unread
                    if (unread > 0) {
                        BadgedBox(
                            badge = { Badge { Text(if (unread > 99) "99+" else unread.toString()) } },
                            modifier = Modifier.clearAndSetSemantics {
                                contentDescription = "Chat, $unread new ${if (unread == 1) "message" else "messages"}"
                            }
                        ) {
                            Text("Chat")
                        }
                    } else {
                        Text("Chat")
                    }
                },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Tab(
                selected = tab == TAB_QUEUE,
                onClick = { onTab(TAB_QUEUE) },
                text = { Text("Queue (${model.queue.size})") },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Tab(
                selected = tab == TAB_PEOPLE,
                onClick = { onTab(TAB_PEOPLE) },
                text = { Text("People (${people.size})") },
                selectedContentColor = MaterialTheme.colorScheme.primary,
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        val content = Modifier
            .fillMaxWidth()
            .weight(1f)
        when (tab) {
            TAB_QUEUE -> QueuePanel(
                queue = model.queue,
                playingIndex = model.playingIndex,
                permissions = permissions,
                live = live,
                input = state.queueInput,
                inputError = state.queueError,
                busy = state.queueBusy,
                playlistLoading = state.playlistLoading,
                onInput = viewModel::setQueueInput,
                onAdd = viewModel::addToQueue,
                onPlay = viewModel::playAt,
                onRemove = viewModel::removeFromQueue,
                onClear = viewModel::clearQueue,
                modifier = content
            )
            TAB_PEOPLE -> PeoplePanel(
                people = people,
                permissions = permissions,
                onPerson = onPerson,
                modifier = content
            )
            else -> ChatPanel(
                rows = rows,
                myUserId = model.myUserId,
                isGuest = model.isGuest,
                muted = !model.isGuest && !permissions.canChat,
                live = live,
                slowDown = state.slowDown,
                whisperTarget = state.whisperTarget,
                actions = ChatRowActions(
                    canWhisper = permissions.canChat,
                    onWhisper = onWhisper,
                    onHide = viewModel::hideMessages,
                    onReport = onReport
                ),
                onSend = viewModel::sendChat,
                onCancelWhisper = viewModel::cancelWhisper,
                onSignIn = onSignIn,
                onOpenTerms = onOpenTerms,
                modifier = content
            )
        }
    }
}

/** “Connecting to room…” (a polite live region). */
@Composable
private fun StatusContent(text: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(16.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }
}

/** A centred message with a main action and “Back to Rooms” (scrolls when the screen is short). */
@Composable
private fun MessageContent(
    title: String?,
    text: String,
    primary: Pair<String, () -> Unit>?,
    onBack: () -> Unit,
    secondaryFirst: Pair<String, () -> Unit>? = null
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 480.dp)
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                )
                Spacer(Modifier.height(24.dp))
                secondaryFirst?.let { (label, action) ->
                    Button(onClick = action, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
                    Spacer(Modifier.height(8.dp))
                }
                primary?.let { (label, action) ->
                    if (secondaryFirst == null) {
                        Button(onClick = action, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
                    } else {
                        OutlinedButton(onClick = action, modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) { Text("Back to Rooms") }
            }
        }
    }
}

/** How a room ended (spec F14.6): a screen, or a dialog that goes back to the Rooms list. */
@Composable
private fun EndedContent(
    end: RoomEnd,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onClosed: () -> Unit
) {
    when (end) {
        RoomEnd.NotFound -> MessageContent(
            title = "Room not found",
            text = "This room doesn't exist or has been closed.",
            primary = null,
            onBack = onBack
        )
        RoomEnd.SignInRequired -> MessageContent(
            title = "Sign in to join this room",
            text = "This is a private room. Sign in to join it.",
            primary = null,
            secondaryFirst = "Sign in" to onSignIn,
            onBack = onBack
        )
        is RoomEnd.CannotJoin -> MessageContent(
            title = "Cannot join room",
            text = end.message,
            primary = if (end.canRetry) "Try again" to onRetry else null,
            onBack = onBack
        )
        is RoomEnd.Banned -> RemovedDialog(end.message, onClosed)
        is RoomEnd.Kicked -> RemovedDialog(end.message, onClosed)
    }
}

@Composable
private fun RemovedDialog(message: String, onClosed: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClosed,
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onClosed) { Text("OK") } }
    )
}

/** The private room's password screen (spec F14.6 step 2). The password is never saved. */
@Composable
private fun PasswordContent(
    phase: RoomPhase.Password,
    password: String,
    online: Boolean,
    onPassword: (String) -> Unit,
    onJoin: () -> Unit,
    onBack: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    // A refused password: the field is cleared and focused for another try.
    LaunchedEffect(phase.error) {
        if (phase.error != null) focusRequester.requestFocus()
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(24.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.widthIn(max = 480.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Private room",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Enter the password to join this room.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(16.dp))
                PasswordField(
                    value = password,
                    label = "Room password",
                    placeholder = null,
                    error = phase.error,
                    enabled = !phase.joining,
                    imeAction = ImeAction.Done,
                    onValueChange = onPassword,
                    onDone = onJoin,
                    modifier = Modifier.focusRequester(focusRequester)
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onJoin,
                    enabled = online && !phase.joining && password.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(if (phase.joining) "Joining…" else "Join room")
                }
                TextButton(
                    onClick = onBack,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Back")
                }
            }
        }
    }
}
