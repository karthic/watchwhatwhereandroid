package com.watchwhatwhere.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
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
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.net.ConnectivityObserver
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.WebHandoff
import com.watchwhatwhere.app.data.repository.accountKey
import com.watchwhatwhere.app.ui.SiteLinks
import com.watchwhatwhere.app.ui.openWebPage
import com.watchwhatwhere.app.ui.screens.AboutScreen
import com.watchwhatwhere.app.ui.screens.AccountScreen
import com.watchwhatwhere.app.ui.screens.ArtistScreen
import com.watchwhatwhere.app.ui.screens.BrowseScreen
import com.watchwhatwhere.app.ui.screens.ForceUpdateScreen
import com.watchwhatwhere.app.ui.screens.HomeScreen
import com.watchwhatwhere.app.ui.screens.ListsScreen
import com.watchwhatwhere.app.ui.screens.LoginScreen
import com.watchwhatwhere.app.ui.screens.ProductionCompanyScreen
import com.watchwhatwhere.app.ui.screens.ProviderPrefsScreen
import com.watchwhatwhere.app.ui.screens.ProvidersScreen
import com.watchwhatwhere.app.ui.screens.SearchScreen
import com.watchwhatwhere.app.ui.screens.TitleDetailScreen
import dagger.hilt.android.lifecycle.HiltViewModel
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
}

private data class Tab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector
)

private val HomeTab = Tab(Screen.Home.route, "Home", Icons.Outlined.Home, Icons.Filled.Home)
private val ProvidersTab = Tab(Screen.Providers.route, "Providers", Icons.Outlined.Tv, Icons.Filled.Tv)
private val ListsTab = Tab(Screen.Lists.route, "Lists", Icons.AutoMirrored.Filled.PlaylistPlay, Icons.AutoMirrored.Filled.PlaylistPlay)
private val AccountTab = Tab(Screen.Account.route, "Account", Icons.Outlined.AccountCircle, Icons.Filled.AccountCircle)
private val SignInTab = Tab(Screen.Login.route, "Sign in", Icons.AutoMirrored.Filled.Login, Icons.AutoMirrored.Filled.Login)

/**
 * App-wide state: config, forced updates, sign-in and connectivity. Created with the activity,
 * so startup also runs when Android restores the app after killing it in the background.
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

    private val _signingOut = MutableStateFlow(false)
    /**
     * Sign out is running: it can wait for a session check in flight (startup), so the Account
     * screen shows progress meanwhile and ignores more taps on Sign out.
     */
    val signingOut: StateFlow<Boolean> = _signingOut.asStateFlow()

    init {
        viewModelScope.launch {
            configRepository.loadLocal()
            checkMinVersion()
            launch { authRepository.checkSession() }
            configRepository.refresh()
            checkMinVersion()
        }
    }

    private fun checkMinVersion() {
        val config = configRepository.config.value ?: return
        _forceUpdateUrl.value =
            if (configRepository.isUpdateRequired(BuildConfig.VERSION_NAME, config.app.minVersion)) {
                configRepository.getUpdateUrl()
            } else {
                null
            }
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

/** Every bottom-bar destination (signed in or not). */
private val TabRoutes = setOf(Screen.Home.route, Screen.Providers.route, Screen.Lists.route, Screen.Account.route, Screen.Login.route)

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
    viewModel: AppNavigationViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val authState by viewModel.authState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val forceUpdateUrl by viewModel.forceUpdateUrl.collectAsStateWithLifecycle()
    val signingOut by viewModel.signingOut.collectAsStateWithLifecycle()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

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

    val signedIn = authState is AuthState.Authenticated ||
        (authState is AuthState.Unknown && viewModel.signedInAtStart)
    val tabs = if (signedIn) listOf(HomeTab, ProvidersTab, ListsTab, AccountTab) else listOf(HomeTab, ProvidersTab, SignInTab)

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
        bottomBar = {
            NavigationBar {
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
            AppNavHost(
                // With the offline banner showing, it already covers the status bar.
                modifier = if (isOnline) Modifier else Modifier.consumeWindowInsets(WindowInsets.statusBars),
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
                onSearchClick = { navController.navigate(Screen.Search.route) }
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

        // Signed-in-only tabs. While the session check is out (startup, or a restore after the
        // app was killed) they wait for it; only a known signed-out state sends to Sign in.
        composable(Screen.Lists.route) { entry ->
            when (authState) {
                is AuthState.Authenticated -> ListsScreen(onTitleClick = { navController.navigateToTitle(it) })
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
                    onAbout = { navController.navigate(Screen.About.route) }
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
