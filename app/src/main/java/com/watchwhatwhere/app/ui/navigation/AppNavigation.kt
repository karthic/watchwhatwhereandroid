package com.watchwhatwhere.app.ui.navigation

import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.watchwhatwhere.app.BuildConfig
import com.watchwhatwhere.app.Features
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.PublicUserListType
import com.watchwhatwhere.app.data.net.ConnectivityObserver
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.SessionCheckPolicy
import com.watchwhatwhere.app.data.repository.UpdateBanner
import com.watchwhatwhere.app.data.repository.Versions
import com.watchwhatwhere.app.data.repository.WebHandoff
import com.watchwhatwhere.app.data.repository.accountKey
import com.watchwhatwhere.app.ui.SiteLinks
import com.watchwhatwhere.app.ui.openExternal
import com.watchwhatwhere.app.ui.openWebPage
import com.watchwhatwhere.app.ui.screens.AboutScreen
import com.watchwhatwhere.app.ui.screens.AccountScreen
import com.watchwhatwhere.app.ui.screens.ArtistScreen
import com.watchwhatwhere.app.ui.screens.BrowseScreen
import com.watchwhatwhere.app.ui.screens.CommunityListsScreen
import com.watchwhatwhere.app.ui.screens.EditProfileScreen
import com.watchwhatwhere.app.ui.screens.ForceUpdateScreen
import com.watchwhatwhere.app.ui.screens.HomeScreen
import com.watchwhatwhere.app.ui.screens.ListsScreen
import com.watchwhatwhere.app.ui.screens.LoginScreen
import com.watchwhatwhere.app.ui.screens.ProductionCompanyScreen
import com.watchwhatwhere.app.ui.screens.ProviderPrefsScreen
import com.watchwhatwhere.app.ui.screens.ProvidersScreen
import com.watchwhatwhere.app.ui.screens.PublicListScreen
import com.watchwhatwhere.app.ui.screens.PublicProfileScreen
import com.watchwhatwhere.app.ui.screens.PublicUserListScreen
import com.watchwhatwhere.app.ui.screens.SearchScreen
import com.watchwhatwhere.app.ui.screens.TitleDetailScreen
import com.watchwhatwhere.app.ui.screens.UnmatchedScreen
import com.watchwhatwhere.app.ui.screens.WelcomeSheet
import com.watchwhatwhere.app.ui.screens.WelcomeViewModel
import com.watchwhatwhere.app.ui.screens.rooms.RoomScreen
import com.watchwhatwhere.app.ui.screens.rooms.RoomViewModel
import com.watchwhatwhere.app.ui.screens.rooms.RoomsScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Browse : Screen("browse/{type}") {
        fun createRoute(type: String) = "browse/${Uri.encode(type)}"
    }
    object Search : Screen("search")
    object TitleDetail : Screen("title/{titleId}") {
        fun createRoute(titleId: Long) = "title/$titleId"
    }
    object Artist : Screen("artist/{artistId}") {
        fun createRoute(artistId: Long) = "artist/$artistId"
    }
    object Login : Screen("login")
    /**
     * Sign in asked for by a screen (a title page's "Sign in to report"): opened on top of it,
     * not as the Sign in tab, and back to that screen once signed in.
     */
    object LoginAndReturn : Screen("login/return")
    object Lists : Screen("lists")
    object Account : Screen("account")
    /** The company name is optional (some links have none): a query argument. */
    object ProdCompany : Screen("prodcompany/{companyId}?name={name}") {
        fun createRoute(companyId: Long, companyName: String) = "prodcompany/$companyId?name=${Uri.encode(companyName)}"
    }
    object ProviderPrefs : Screen("provider_prefs")
    object Providers : Screen("providers")
    /** About & Legal (app version, TMDB attribution, legal pages): signed in or not. */
    object About : Screen("about")
    /** Community Lists: everyone's public lists (spec F11.2). */
    object CommunityLists : Screen("community_lists")
    /** A list's page by its hash (spec F11.3). */
    object PublicList : Screen("list/{hash}") {
        fun createRoute(hash: String) = "list/${Uri.encode(hash)}"
    }
    /** A member's public profile by their hash (spec F11.4). */
    object PublicProfile : Screen("user/{hash}") {
        fun createRoute(hash: String) = "user/${Uri.encode(hash)}"
    }
    /** A member's public watch list or seen list (spec F11.5). */
    object PublicUserList : Screen("user/{hash}/{listType}") {
        fun createRoute(hash: String, type: PublicUserListType) = "user/${Uri.encode(hash)}/${type.key}"
    }
    /** Unmatched titles: watch links not matched to a title yet (spec F13). */
    object Unmatched : Screen("unmatched")
    /**
     * Edit profile (spec F12.2): signed in only. Opened from the Account tab, from the user's own
     * public profile and from the Lists tab's “Your watch/seen list is private”, so it can be on
     * any tab's stack.
     */
    object EditProfile : Screen("edit_profile")
    /** Watch Rooms (spec F14.4): a bottom-bar tab, signed in or not (guests watch public rooms). */
    object Rooms : Screen("rooms")
    /** One watch room by its hash (spec F14.6); the bottom bar is hidden there. */
    object Room : Screen("room/{${RoomViewModel.ARG_HASH}}") {
        fun createRoute(hash: String) = "room/${Uri.encode(hash)}"
    }
}

private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

private val HomeTab = Tab(Screen.Home.route, "Home", Icons.Outlined.Home, Icons.Filled.Home)
private val ProvidersTab = Tab(Screen.Providers.route, "Providers", Icons.Outlined.Tv, Icons.Filled.Tv)
private val RoomsTab = Tab(Screen.Rooms.route, "Rooms", Icons.Outlined.Groups, Icons.Filled.Groups)
private val ListsTab = Tab(Screen.Lists.route, "Lists", Icons.AutoMirrored.Filled.PlaylistPlay, Icons.AutoMirrored.Filled.PlaylistPlay)
private val AccountTab = Tab(Screen.Account.route, "Account", Icons.Outlined.AccountCircle, Icons.Filled.AccountCircle)
private val SignInTab = Tab(Screen.Login.route, "Sign in", Icons.AutoMirrored.Filled.Login, Icons.AutoMirrored.Filled.Login)

/**
 * App-wide state: config, forced updates, the update banner, sign-in and connectivity. Created
 * with the activity, so startup also runs when Android restores the app after killing it in the
 * background. The session and the config are checked again when the app comes back to the front
 * ([onForeground]) and when the network comes back ([SessionCheckPolicy]).
 */
@HiltViewModel
class AppNavigationViewModel @Inject constructor(
    private val configRepository: MobileConfigRepository,
    private val authRepository: AuthRepository,
    private val webHandoff: WebHandoff,
    connectivity: ConnectivityObserver
) : ViewModel() {

    val authState: StateFlow<AuthState> = authRepository.authState
    val isOnline: StateFlow<Boolean> = connectivity.isOnline

    /**
     * Someone was signed in when the app started: while the first session check is out
     * ([AuthState.Unknown]) the bar shows the signed-in tabs, so it doesn't flicker.
     */
    val signedInAtStart: Boolean = authRepository.hasRememberedUser()

    private val _pagesToOpen = Channel<String>(Channel.BUFFERED)
    /** Site pages to open in the browser, for the activity showing when they're ready. */
    val pagesToOpen: Flow<String> = _pagesToOpen.receiveAsFlow()

    private val _forceUpdateUrl = MutableStateFlow<String?>(null)
    /** Non-null when this version is below the server's minVersion: the app must be updated. */
    val forceUpdateUrl: StateFlow<String?> = _forceUpdateUrl.asStateFlow()

    private val _updateVersion = MutableStateFlow<String?>(null)
    /** A newer app.version to offer in the update banner, or null (no banner). */
    val updateVersion: StateFlow<String?> = _updateVersion.asStateFlow()

    private val _signingOut = MutableStateFlow(false)
    /**
     * Sign out is running: it can wait for a session check in flight (startup), so the Account
     * screen shows progress meanwhile and ignores more taps on Sign out.
     */
    val signingOut: StateFlow<Boolean> = _signingOut.asStateFlow()

    /** Startup (config from disk, first session check started, live config asked) is over. */
    private var startupDone = false
    private var sessionJob: Job? = null
    private var configJob: Job? = null
    private var lastNetworkBackAt: Long? = null

    init {
        viewModelScope.launch {
            configRepository.loadLocal()
            applyConfig()
            sessionJob = launch { authRepository.checkSession() }
            configRepository.refresh()
            applyConfig()
            startupDone = true
        }
        viewModelScope.launch {
            var wasOnline = isOnline.value
            isOnline.collect { online ->
                if (online && !wasOnline) onNetworkBack()
                wasOnline = online
            }
        }
    }

    /**
     * The app came to the front (ON_START, also after a rotation): check the session after 5
     * minutes (at once after a failed check) and the config after 15 ([SessionCheckPolicy]).
     */
    fun onForeground() {
        if (!startupDone) return
        // Shown from the last known state (offline) counts as a failed check: ask again at once.
        val shownOffline = (authRepository.authState.value as? AuthState.Authenticated)?.offline == true
        val decision = SessionCheckPolicy.decide(
            now = SystemClock.elapsedRealtime(),
            lastSuccessAt = authRepository.lastSuccessfulCheckAt,
            lastFailed = authRepository.lastCheckFailed || shownOffline,
            lastConfigAt = configRepository.lastRefreshAt
        )
        if (decision.checkSession) checkSession()
        if (decision.refreshConfig) refreshConfig()
    }

    /**
     * Back online: a session shown from the last known state (offline) or a failed check is
     * checked at once, and a config the app couldn't fetch yet is fetched.
     */
    private fun onNetworkBack() {
        val now = SystemClock.elapsedRealtime()
        val previous = lastNetworkBackAt
        lastNetworkBackAt = now
        if (!SessionCheckPolicy.isNewNetworkBack(now, previous)) return
        val state = authRepository.authState.value
        if ((state is AuthState.Authenticated && state.offline) || authRepository.lastCheckFailed) checkSession()
        if (startupDone && configRepository.lastRefreshAt == null) refreshConfig()
    }

    /** One session check at a time; nobody signed in means nothing to check. */
    private fun checkSession() {
        if (authRepository.authState.value is AuthState.Unauthenticated) return
        if (sessionJob?.isActive == true) return
        sessionJob = viewModelScope.launch { authRepository.checkSession() }
    }

    private fun refreshConfig() {
        if (configJob?.isActive == true) return
        configJob = viewModelScope.launch {
            configRepository.refresh()
            applyConfig()
        }
    }

    /** The forced update (below app.minVersion) and the update banner (below app.version). */
    private fun applyConfig() {
        val config = configRepository.config.value ?: return
        val installed = BuildConfig.VERSION_NAME
        _forceUpdateUrl.value =
            if (Versions.isUpdateRequired(installed, config.app.minVersion)) configRepository.getUpdateUrl() else null
        val latest = config.app.version.trim()
        _updateVersion.value = latest.takeIf {
            UpdateBanner.shouldShow(installed, it, config.app.minVersion, configRepository.dismissedUpdateVersion())
        }
    }

    /** The store page that "Update" opens (the Play listing). */
    fun updateUrl(): String = configRepository.getUpdateUrl()

    /** "Dismiss" on the update banner: hidden until the config names another, newer version. */
    fun dismissUpdate() {
        val version = _updateVersion.value ?: return
        configRepository.dismissUpdateBanner(version)
        _updateVersion.value = null
    }

    /** Open a site page signed in as the app's account (one-time /app-web link), or plain. */
    fun openSignedIn(path: String) {
        viewModelScope.launch { _pagesToOpen.send(webHandoff.urlFor(path)) }
    }

    /** Sign out (a tap while one is running is ignored), then [done]. */
    fun logout(done: () -> Unit) {
        if (_signingOut.value) return
        _signingOut.value = true
        viewModelScope.launch {
            try {
                authRepository.logout()
                done()
            } finally {
                _signingOut.value = false
            }
        }
    }
}

fun NavHostController.navigateToTitle(titleId: Long) = navigate(Screen.TitleDetail.createRoute(titleId))

fun NavHostController.navigateToArtist(artistId: Long) = navigate(Screen.Artist.createRoute(artistId))

fun NavHostController.navigateToPublicList(hash: String) = navigate(Screen.PublicList.createRoute(hash))

fun NavHostController.navigateToProfile(hash: String) = navigate(Screen.PublicProfile.createRoute(hash))

/**
 * Edit profile: back to the one already open further down this tab's stack (its edits kept;
 * e.g. Edit profile, See your public profile, Edit profile), else a new one on top (once,
 * however often it is tapped).
 */
fun NavHostController.navigateToEditProfile() {
    if (!popBackStack(Screen.EditProfile.route, inclusive = false)) {
        navigate(Screen.EditProfile.route) { launchSingleTop = true }
    }
}

/** Every bottom-bar destination (signed in or not). */
private val TabRoutes = setOf(
    Screen.Home.route, Screen.Providers.route, Screen.Rooms.route, Screen.Lists.route, Screen.Account.route, Screen.Login.route
)

/** What a room screen tells the Rooms list when it closes (“Room deleted.”), through the list's saved state. */
private const val ROOMS_RESULT = "rooms_result"

/** Tabs that exist only signed in: everything in them belongs to the account. */
private val AccountTabRoutes = setOf(Screen.Lists.route, Screen.Account.route)

/** Switch bottom-bar tabs the standard way: one copy of each tab, its state kept. */
private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Replace the current tab's screens with [route]'s tab, without keeping them. */
private fun NavHostController.replaceTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id)
        launchSingleTop = true
    }
}

/**
 * The signed-in account ended or changed: drop its screens so none of them (or their
 * ViewModels) is ever restored. The saved stacks of the Lists, Account (with Streaming
 * services) and Providers tabs are cleared; if [currentTab] is a signed-in-only tab, its
 * screens are replaced by Sign in, or by Home when another account is signed in.
 */
private fun NavHostController.forgetAccountScreens(currentTab: String, signedIn: Boolean) {
    for (route in listOf(Screen.Lists.route, Screen.Account.route, Screen.Providers.route)) {
        // By id: clearBackStack(route) for a tab with nothing saved also drops the mark that
        // Home had nothing saved, and Home would then restore another tab's screens.
        graph.findNode(route)?.let { clearBackStack(it.id) }
    }
    if (currentTab in AccountTabRoutes) replaceTab(if (signedIn) Screen.Home.route else Screen.Login.route)
}

@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    viewModel: AppNavigationViewModel = hiltViewModel(),
    welcomeViewModel: WelcomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val forceUpdateUrl by viewModel.forceUpdateUrl.collectAsStateWithLifecycle()
    val updateVersion by viewModel.updateVersion.collectAsStateWithLifecycle()
    val signingOut by viewModel.signingOut.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // Back in front (also after a rotation): the session and config checks that are due.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onForeground() }

    forceUpdateUrl?.let { url ->
        ForceUpdateScreen(updateUrl = url)
        return
    }

    // Signed in while on the sign-in screen: go to the account tab's place in the bar, or back
    // to the screen that asked for the sign-in.
    LaunchedEffect(authState, currentDestination?.route) {
        if (authState !is AuthState.Authenticated) return@LaunchedEffect
        when (currentDestination?.route) {
            Screen.Login.route -> navController.navigate(Screen.Home.route) {
                popUpTo(Screen.Login.route) { inclusive = true }
                // Home is under Sign in: back to it, not a second Home on top.
                launchSingleTop = true
            }
            Screen.LoginAndReturn.route -> navController.popBackStack()
        }
    }

    // Pages opened with the current activity (the request may finish after a rotation).
    LaunchedEffect(viewModel, context) {
        viewModel.pagesToOpen.collect { context.openWebPage(it) }
    }

    // App-wide messages: the welcome step's failed save (its sheet is closed by then).
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(welcomeViewModel, snackbarHostState) {
        welcomeViewModel.messages.collect { snackbarHostState.showSnackbar(it, withDismissAction = true) }
    }

    val signedIn = authState is AuthState.Authenticated ||
        (authState is AuthState.Unknown && viewModel.signedInAtStart)
    // Rooms is for guests too (public rooms): five tabs signed in, four signed out (spec §1.9),
    // while it is switched on (Features.watchRooms); hidden, it has no tab.
    val roomsTab = RoomsTab.takeIf { Features.watchRooms }
    val tabs = if (signedIn) listOfNotNull(HomeTab, ProvidersTab, roomsTab, ListsTab, AccountTab)
        else listOfNotNull(HomeTab, ProvidersTab, roomsTab, SignInTab)

    // The tab the user is in: a tab's own screen, or, on a screen opened from a tab (a title,
    // Browse, Search...), the tab it was opened from, so the bar always shows where they are.
    var lastTab by rememberSaveable { mutableStateOf(Screen.Home.route) }
    val currentRoute = currentDestination?.route
    val activeTab = currentRoute?.takeIf { it in TabRoutes } ?: lastTab
    LaunchedEffect(currentRoute) {
        if (currentRoute != null && currentRoute in TabRoutes) lastTab = currentRoute
    }

    // The account last seen signed in (saved with the navigation state, so it also covers a
    // restore after the app was killed). When it signs out, its session ends on the server or
    // another account signs in, none of its screens may come back.
    var lastAccount by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(authState) {
        val account = when (val state = authState) {
            AuthState.Unknown -> return@LaunchedEffect // not known yet: no change
            AuthState.Unauthenticated -> null
            is AuthState.Authenticated -> accountKey(state.user)
        }
        val previous = lastAccount
        lastAccount = account
        if (previous != null && previous != account) {
            val route = navController.currentBackStackEntry?.destination?.route
            navController.forgetAccountScreens(
                currentTab = route?.takeIf { it in TabRoutes } ?: lastTab,
                signedIn = account != null
            )
        }
    }

    // Each screen handles the status bar itself (top app bars, backdrops drawn behind it); the
    // Scaffold only reserves room for the bottom bar.
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            // A room uses the whole screen (spec §1.9): no bottom bar there.
            if (currentRoute != Screen.Room.route) NavigationBar {
                tabs.forEach { tab ->
                    val selected = tab.route == activeTab
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            // The tab already shown: back to its first screen (Material behaviour).
                            val backToRoot = selected && currentRoute != tab.route &&
                                navController.popBackStack(tab.route, inclusive = false)
                            if (!backToRoot) {
                                lastTab = tab.route
                                navController.navigateToTab(tab.route)
                            }
                        },
                        icon = { Icon(if (selected) tab.selectedIcon else tab.icon, contentDescription = null) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            AnimatedVisibility(visible = !isOnline) {
                Text(
                    text = "You're offline. Showing pages saved on this phone.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .statusBarsPadding()
                        .padding(vertical = 6.dp, horizontal = 16.dp)
                )
            }
            AnimatedVisibility(visible = updateVersion != null) {
                UpdateAvailableBanner(
                    // Under the offline banner when that shows; else it covers the status bar.
                    coversStatusBar = isOnline,
                    onUpdate = { context.openExternal(viewModel.updateUrl()) },
                    onDismiss = viewModel::dismissUpdate
                )
            }
            AppNavHost(
                // With a banner showing, it already covers the status bar.
                modifier = if (isOnline && updateVersion == null) Modifier
                    else Modifier.consumeWindowInsets(WindowInsets.statusBars),
                navController = navController,
                authState = authState,
                signingOut = signingOut,
                onLogout = {
                    viewModel.logout {
                        navController.navigate(Screen.Home.route) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                openWeb = { context.openWebPage(it) },
                openSignedIn = { path -> viewModel.openSignedIn(path) }
            )
        }
    }

    // A new account's welcome step (spec F12.5), once, over the current screen after the
    // sign-in navigation has finished.
    val welcome by welcomeViewModel.state.collectAsStateWithLifecycle()
    val welcomeOnline by welcomeViewModel.isOnline.collectAsStateWithLifecycle()
    val onSignIn = currentRoute == Screen.Login.route || currentRoute == Screen.LoginAndReturn.route
    if (welcome.account != null && authState is AuthState.Authenticated && !onSignIn) {
        WelcomeSheet(
            state = welcome,
            online = welcomeOnline,
            onName = welcomeViewModel::setName,
            onEmailOptIn = welcomeViewModel::setEmailOptIn,
            onPickPhoto = welcomeViewModel::pickPhoto,
            onGetStarted = welcomeViewModel::getStarted,
            onSkip = welcomeViewModel::skip
        )
    }
}

@Composable
private fun AppNavHost(
    modifier: Modifier,
    navController: NavHostController,
    authState: AuthState,
    signingOut: Boolean,
    onLogout: () -> Unit,
    openWeb: (String) -> Unit,
    openSignedIn: (String) -> Unit
) {
    NavHost(navController = navController, startDestination = Screen.Home.route, modifier = modifier) {
        composable(Screen.Home.route) {
            HomeScreen(
                onTitleClick = { navController.navigateToTitle(it) },
                onBrowseClick = { type -> navController.navigate(Screen.Browse.createRoute(type)) },
                onSearchClick = { navController.navigate(Screen.Search.route) },
                onCommunityListsClick = { navController.navigate(Screen.CommunityLists.route) },
                onUnmatchedClick = { navController.navigate(Screen.Unmatched.route) }
            )
        }

        composable(Screen.Login.route) {
            LoginScreen(onAboutClick = { navController.navigate(Screen.About.route) })
        }

        composable(Screen.LoginAndReturn.route) {
            LoginScreen(onAboutClick = { navController.navigate(Screen.About.route) })
        }

        composable(Screen.About.route) {
            AboutScreen(
                onBackClick = { navController.popBackStack() },
                onRequestDeletion = {
                    // Signed in on the site in the browser tab, like the Account screen's row.
                    if (authState is AuthState.Authenticated) openSignedIn(SiteLinks.REQUEST_DELETION_PATH)
                    else openWeb(SiteLinks.requestDeletion)
                }
            )
        }

        composable(Screen.Providers.route) {
            ProvidersScreen(onTitleClick = { navController.navigateToTitle(it) })
        }

        // Hidden for now (Features.watchRooms): switched off, there is no Rooms tab and these
        // routes are not in the graph.
        if (Features.watchRooms) {
            // Watch Rooms (spec F14): signed in or not. A room closes itself when its account ends.
            composable(Screen.Rooms.route) { entry ->
                val result by entry.savedStateHandle.getStateFlow<String?>(ROOMS_RESULT, null).collectAsStateWithLifecycle()
                RoomsScreen(
                    onOpenRoom = { hash ->
                        navController.navigate(Screen.Room.createRoute(hash)) { launchSingleTop = true }
                    },
                    onSignIn = { navController.navigate(Screen.LoginAndReturn.route) { launchSingleTop = true } },
                    result = result,
                    onResultShown = { entry.savedStateHandle[ROOMS_RESULT] = null }
                )
            }

            composable(
                route = Screen.Room.route,
                arguments = listOf(navArgument(RoomViewModel.ARG_HASH) { type = NavType.StringType })
            ) { entry ->
                RoomScreen(
                    onBack = { navController.closeIfShown(entry) },
                    onClose = { message ->
                        if (navController.currentBackStackEntry?.id == entry.id) {
                            if (message != null) navController.previousBackStackEntry?.savedStateHandle?.set(ROOMS_RESULT, message)
                            navController.popBackStack()
                        }
                    },
                    onSignIn = { navController.navigate(Screen.LoginAndReturn.route) { launchSingleTop = true } }
                )
            }
        }

        // Signed-in-only tabs. While the session check is out (startup, or a restore after the
        // app was killed) they wait for it; only a known signed-out state sends to Sign in.
        composable(Screen.Lists.route) { entry ->
            when (authState) {
                is AuthState.Authenticated -> ListsScreen(
                    onTitleClick = { navController.navigateToTitle(it) },
                    onCommunityListsClick = { navController.navigate(Screen.CommunityLists.route) },
                    onOpenPublicList = { navController.navigateToPublicList(it) },
                    onEditProfile = { navController.navigateToEditProfile() }
                )
                AuthState.Unknown -> SessionCheckProgress()
                AuthState.Unauthenticated -> RedirectToSignIn(navController, entry)
            }
        }

        composable(Screen.Account.route) { entry ->
            when (val state = authState) {
                is AuthState.Authenticated -> AccountScreen(
                    userInfo = state.user,
                    offline = state.offline,
                    signingOut = signingOut,
                    onLogout = onLogout,
                    onProviderPrefsClick = { navController.navigate(Screen.ProviderPrefs.route) },
                    // Signed in on the site in the browser tab, so the request goes straight on.
                    onRequestDeletion = { openSignedIn(SiteLinks.REQUEST_DELETION_PATH) },
                    onHelp = { openWeb(SiteLinks.contact) },
                    onPrivacy = { openWeb(SiteLinks.privacy) },
                    onTerms = { openWeb(SiteLinks.terms) },
                    onAbout = { navController.navigate(Screen.About.route) },
                    onEditProfile = { navController.navigateToEditProfile() },
                    onPublicProfile = state.user.hash?.let { hash -> { navController.navigateToProfile(hash) } }
                )
                AuthState.Unknown -> SessionCheckProgress()
                AuthState.Unauthenticated -> RedirectToSignIn(navController, entry)
            }
        }

        composable(
            route = Screen.Browse.route,
            arguments = listOf(navArgument("type") { type = NavType.StringType })
        ) { entry ->
            BrowseScreen(
                type = entry.arguments?.getString("type") ?: "movie",
                onTitleClick = { navController.navigateToTitle(it) },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(Screen.Search.route) {
            SearchScreen(
                onTitleClick = { navController.navigateToTitle(it) },
                onArtistClick = { navController.navigateToArtist(it) },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.TitleDetail.route,
            arguments = listOf(navArgument("titleId") { type = NavType.LongType })
        ) { entry ->
            TitleDetailScreen(
                titleId = entry.arguments?.getLong("titleId") ?: 0L,
                onArtistClick = { navController.navigateToArtist(it) },
                onTitleClick = { navController.navigateToTitle(it) },
                onProdCompanyClick = { companyId, companyName ->
                    navController.navigate(Screen.ProdCompany.createRoute(companyId, companyName))
                },
                onBackClick = { navController.popBackStack() },
                onSignInClick = {
                    navController.navigate(Screen.LoginAndReturn.route) { launchSingleTop = true }
                }
            )
        }

        composable(
            route = Screen.Artist.route,
            arguments = listOf(navArgument("artistId") { type = NavType.LongType })
        ) { entry ->
            ArtistScreen(
                artistId = entry.arguments?.getLong("artistId") ?: 0L,
                onTitleClick = { navController.navigateToTitle(it) },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.ProdCompany.route,
            arguments = listOf(
                navArgument("companyId") { type = NavType.LongType },
                navArgument("name") { type = NavType.StringType; defaultValue = "" }
            )
        ) { entry ->
            // Navigation already decodes the argument; decoding again would break names with '%'.
            ProductionCompanyScreen(
                companyId = entry.arguments?.getLong("companyId") ?: 0L,
                companyName = entry.arguments?.getString("name").orEmpty(),
                onTitleClick = { navController.navigateToTitle(it) },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(Screen.ProviderPrefs.route) {
            ProviderPrefsScreen(onBackClick = { navController.popBackStack() })
        }

        composable(Screen.Unmatched.route) {
            UnmatchedScreen(onBackClick = { navController.popBackStack() })
        }

        // Other people's lists (spec F11): no sign-in needed, opened from the tab they're in.
        composable(Screen.CommunityLists.route) {
            CommunityListsScreen(
                onListClick = { navController.navigateToPublicList(it) },
                onOwnerClick = { navController.navigateToProfile(it) },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.PublicList.route,
            arguments = listOf(navArgument("hash") { type = NavType.StringType })
        ) {
            PublicListScreen(
                onTitleClick = { navController.navigateToTitle(it) },
                onOwnerClick = { navController.navigateToProfile(it) },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.PublicProfile.route,
            arguments = listOf(navArgument("hash") { type = NavType.StringType })
        ) {
            PublicProfileScreen(
                onUserListClick = { hash, type -> navController.navigate(Screen.PublicUserList.createRoute(hash, type)) },
                onListClick = { navController.navigateToPublicList(it) },
                onEditProfile = { navController.navigateToEditProfile() },
                onBackClick = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.PublicUserList.route,
            arguments = listOf(
                navArgument("hash") { type = NavType.StringType },
                navArgument("listType") { type = NavType.StringType }
            )
        ) {
            PublicUserListScreen(
                onTitleClick = { navController.navigateToTitle(it) },
                onOwnerClick = { navController.navigateToProfile(it) },
                onBackClick = { navController.popBackStack() }
            )
        }

        // The account's own settings (spec F12): waits for the session check like the
        // signed-in-only tabs, and closes when nobody is signed in or another account is.
        composable(Screen.EditProfile.route) { entry ->
            when (authState) {
                is AuthState.Authenticated -> EditProfileScreen(
                    onBackClick = { navController.popBackStack() },
                    onClose = { navController.closeIfShown(entry) },
                    onPublicProfileClick = { navController.navigateToProfile(it) }
                )
                AuthState.Unknown -> SessionCheckProgress()
                AuthState.Unauthenticated -> LaunchedEffect(entry) { navController.closeIfShown(entry) }
            }
        }
    }
}

/**
 * Close a signed-in-only screen opened on top of another one (Edit profile) when its account is
 * gone: only when it is the screen on top, so a screen still fading out never closes another.
 * Elsewhere in a back stack it closes itself when it is shown again.
 */
private fun NavHostController.closeIfShown(entry: NavBackStackEntry) {
    if (currentBackStackEntry?.id == entry.id) popBackStack()
}

/**
 * "A new version of WatchWhatWhere is available." with Update (the Play listing) and Dismiss
 * (spec F2). One container for TalkBack; the text wraps at large font sizes.
 */
@Composable
private fun UpdateAvailableBanner(coversStatusBar: Boolean, onUpdate: () -> Unit, onDismiss: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (coversStatusBar) Modifier.statusBarsPadding() else Modifier)
            .padding(start = 16.dp, end = 4.dp)
            .semantics { isTraversalGroup = true },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Filled.SystemUpdate,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = "A new version of WatchWhatWhere is available.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp)
        )
        TextButton(onClick = onUpdate) { Text("Update") }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, contentDescription = "Dismiss")
        }
    }
}

@Composable
private fun SessionCheckProgress() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

/**
 * A signed-in-only tab with nobody signed in: show Sign in instead, without keeping the tab's
 * screens (they were the old account's). Only from the screen on top: a tab still fading out
 * (e.g. after Sign out went to Home) must not navigate again.
 */
@Composable
private fun RedirectToSignIn(navController: NavHostController, entry: NavBackStackEntry) {
    LaunchedEffect(entry) {
        if (navController.currentBackStackEntry?.id == entry.id) navController.replaceTab(Screen.Login.route)
    }
}
