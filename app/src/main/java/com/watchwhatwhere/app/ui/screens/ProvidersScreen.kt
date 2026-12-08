package com.watchwhatwhere.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.PageInfo
import com.watchwhatwhere.app.data.model.ProviderInfo
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.repository.AdultFilter
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.Paginator
import com.watchwhatwhere.app.data.repository.Resource
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.GenreChipRow
import com.watchwhatwhere.app.ui.components.InfoHeader
import com.watchwhatwhere.app.ui.components.LoadMoreEffect
import com.watchwhatwhere.app.ui.components.LoadMoreFooter
import com.watchwhatwhere.app.ui.components.PosterGridColumns
import com.watchwhatwhere.app.ui.components.PosterImage
import com.watchwhatwhere.app.ui.components.SavedCopyBanner
import com.watchwhatwhere.app.ui.components.TitleCard
import com.watchwhatwhere.app.ui.components.fullBleed
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.components.stateItem
import com.watchwhatwhere.app.ui.components.stateItemHeight
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.LogoTile
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import com.watchwhatwhere.app.ui.theme.StarGold
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

// ─────────────────────────────────────────────
// UI State
// ─────────────────────────────────────────────

data class ProvidersUiState(
    val providers: List<ProviderInfo> = emptyList(),
    val providerPrefs: Map<String, String> = emptyMap(),
    val selectedCost: String = "free",
    val isLoading: Boolean = true,
    /** The services couldn't be listed (Retry reloads the configuration). */
    val error: String? = null,
    // Title browsing (one service opened)
    val selectedProvider: ProviderInfo? = null,
    val titles: List<TitleItem> = emptyList(),
    /** The first page is loading and nothing is shown yet. */
    val titlesLoading: Boolean = false,
    val titlesLoadingMore: Boolean = false,
    val titlesRefreshing: Boolean = false,
    /** The first page failed (full-screen error with Retry). */
    val titlesError: Throwable? = null,
    /** A later page (or a refresh) failed (footer with Retry; the list stays). */
    val titlesLoadMoreError: Throwable? = null,
    /** Every page loaded and there are no titles (not an error). */
    val titlesEmpty: Boolean = false,
    /** Some pages shown are copies saved on this phone. */
    val titlesSavedAt: Long? = null,
    val canLoadMore: Boolean = false,
    val selectedGenre: String? = null,
    /** The opened service's info header (logo, website, description); null = none (spec F9). */
    val providerInfo: PageInfo? = null
)

/** The cost group of a service ("other" when the configuration gives none). */
private fun ProviderInfo.costKey(): String = viewcost.ifBlank { OTHER_COST }

private const val OTHER_COST = "other"

// ─────────────────────────────────────────────
// ViewModel
// ─────────────────────────────────────────────

@HiltViewModel
class ProvidersViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val configRepository: MobileConfigRepository,
    private val titleRepository: TitleRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ProvidersUiState(selectedCost = savedStateHandle.get<String>(KEY_COST) ?: "free")
    )
    val uiState: StateFlow<ProvidersUiState> = _uiState.asStateFlow()

    /** Pages of the selected service's titles (restarted, cancelling the old request, on every switch). */
    private val titlesPaginator = Paginator<TitleItem, Long>(viewModelScope, keyOf = { it.id })

    /** The signed-in user's preferences: source -> "prio" | "hide" (empty when signed out). */
    private val prefs = MutableStateFlow<Map<String, String>>(emptyMap())
    private var prefsJob: Job? = null
    private var configJob: Job? = null
    private var infoJob: Job? = null

    val genres: List<String>
        get() = configRepository.config.value?.content?.genres.orEmpty()
            .filterNot { it.trim().equals(AdultFilter.ADULT_GENRE, ignoreCase = true) }

    init {
        viewModelScope.launch { configRepository.loadLocal() }

        // The services come from the configuration (they update when a fresh one arrives),
        // sorted by the user's preferences.
        viewModelScope.launch {
            combine(configRepository.config, prefs) { config, prefsMap -> config to prefsMap }
                .collect { (config, prefsMap) ->
                    if (config == null) return@collect
                    showProviders(config.content.providers, prefsMap)
                }
        }

        // Preferences belong to the signed-in account: reload them on sign-in, drop them on sign-out.
        viewModelScope.launch {
            authRepository.authState.collect { state ->
                if (state is AuthState.Authenticated) {
                    if (prefs.value.isEmpty()) {
                        prefs.value = state.user.providerPrefs.associate { it.source to it.status }
                    }
                    refreshPrefs()
                } else {
                    prefsJob?.cancel()
                    prefs.value = emptyMap()
                }
            }
        }

        viewModelScope.launch {
            titlesPaginator.state.collect { page ->
                if (_uiState.value.selectedProvider == null) return@collect
                val firstLoad = page.isLoadingFirstPage || (!page.loaded && page.error == null)
                val idle = page.loaded && !page.isLoadingFirstPage && !page.isLoadingMore && !page.isRefreshing
                _uiState.update {
                    it.copy(
                        titles = page.items,
                        titlesLoading = firstLoad && page.items.isEmpty(),
                        titlesLoadingMore = page.isLoadingMore,
                        titlesRefreshing = page.isRefreshing,
                        titlesError = page.firstPageError,
                        // A failed refresh shows at the list's end too, with Retry.
                        titlesLoadMoreError = page.footerError,
                        titlesEmpty = page.isEmpty,
                        titlesSavedAt = page.savedAt.takeIf { idle },
                        canLoadMore = page.canLoadMoreUnlessFailed
                    )
                }
            }
        }
    }

    private fun showProviders(configProviders: List<ProviderInfo>, prefsMap: Map<String, String>) {
        // Prio first, then normal, then hidden at the end; alphabetical within each.
        val sortedProviders = configProviders
            .distinctBy { it.source }
            .sortedWith(compareBy<ProviderInfo> {
                when (prefsMap[it.source]) {
                    "prio" -> 0
                    "hide" -> 2
                    else -> 1
                }
            }.thenBy { it.label.lowercase() })
        val costs = sortedProviders.map { it.costKey() }.toSet()

        _uiState.update { state ->
            state.copy(
                providers = sortedProviders,
                providerPrefs = prefsMap,
                isLoading = false,
                error = if (sortedProviders.isEmpty()) "No streaming services are available right now." else null,
                selectedCost = if (state.selectedCost in costs) state.selectedCost
                    else orderedCosts(costs).firstOrNull() ?: state.selectedCost
            )
        }

        // Reopen the service that was open when Android closed the app in the background.
        if (_uiState.value.selectedProvider == null) {
            val source = savedStateHandle.get<String>(KEY_PROVIDER) ?: return
            val provider = sortedProviders.firstOrNull { it.source == source } ?: return
            selectProvider(provider, savedStateHandle.get<String>(KEY_GENRE))
        }
    }

    /** Reload the user's preferences (they may have changed in Provider Preferences). */
    fun refreshPrefs() {
        if (authRepository.authState.value !is AuthState.Authenticated) return
        if (prefsJob?.isActive == true) return
        prefsJob = viewModelScope.launch {
            titleRepository.getProviderPrefs().onSuccess { fresh ->
                if (authRepository.authState.value is AuthState.Authenticated) prefs.value = fresh
            }
        }
    }

    /** The services couldn't be listed: read the configuration again (from the server). */
    fun retry() {
        if (configJob?.isActive == true) return
        _uiState.update { it.copy(isLoading = true, error = null) }
        configJob = viewModelScope.launch {
            configRepository.loadLocal()
            configRepository.refresh()
            val config = configRepository.config.value
            if (config == null) {
                _uiState.update { it.copy(isLoading = false, error = "Couldn't load the streaming services.") }
            } else {
                showProviders(config.content.providers, prefs.value)
            }
        }
    }

    fun selectCost(cost: String) {
        savedStateHandle[KEY_COST] = cost
        _uiState.update { it.copy(selectedCost = cost) }
    }

    fun selectProvider(provider: ProviderInfo) = selectProvider(provider, genre = null)

    private fun selectProvider(provider: ProviderInfo, genre: String?) {
        savedStateHandle[KEY_PROVIDER] = provider.source
        savedStateHandle[KEY_GENRE] = genre
        // Another genre of the same service keeps its info header; another service loads its own.
        val sameService = _uiState.value.selectedProvider?.source == provider.source
        _uiState.update {
            it.copy(
                providerInfo = if (sameService) it.providerInfo else null,
                selectedProvider = provider,
                titles = emptyList(),
                titlesLoading = true,
                titlesLoadingMore = false,
                titlesRefreshing = false,
                titlesError = null,
                titlesLoadMoreError = null,
                titlesEmpty = false,
                titlesSavedAt = null,
                canLoadMore = false,
                selectedGenre = genre
            )
        }
        titlesPaginator.restart { page -> titleRepository.providerPage(provider.source, genre, page) }
        if (!sameService) loadProviderInfo(provider.source)
    }

    /**
     * The opened service's info header, next to its first block of titles (they never wait for
     * it). A saved copy shows first; a failure leaves the header as it is (none, or the one shown).
     */
    private fun loadProviderInfo(source: String) {
        infoJob?.cancel()
        infoJob = viewModelScope.launch {
            titleRepository.providerInfo(source).collect { result ->
                if (result is Resource.Data) {
                    _uiState.update {
                        if (it.selectedProvider?.source == source) it.copy(providerInfo = result.value) else it
                    }
                }
            }
        }
    }

    fun clearProvider() {
        titlesPaginator.cancel()
        infoJob?.cancel()
        savedStateHandle.remove<String>(KEY_PROVIDER)
        savedStateHandle.remove<String>(KEY_GENRE)
        _uiState.update {
            it.copy(
                selectedProvider = null,
                titles = emptyList(),
                titlesLoading = false,
                titlesLoadingMore = false,
                titlesRefreshing = false,
                titlesError = null,
                titlesLoadMoreError = null,
                titlesEmpty = false,
                titlesSavedAt = null,
                canLoadMore = false,
                selectedGenre = null,
                providerInfo = null
            )
        }
    }

    fun selectGenre(genre: String?) {
        val provider = _uiState.value.selectedProvider ?: return
        if (genre == _uiState.value.selectedGenre && _uiState.value.titlesError == null) return
        selectProvider(provider, genre)
    }

    fun loadMore() {
        titlesPaginator.loadMore()
    }

    /** Load the page of titles that failed again (the first one: the info header too). */
    fun retryTitles() {
        val state = _uiState.value
        val source = state.selectedProvider?.source
        if (source != null && state.titles.isEmpty()) loadProviderInfo(source)
        titlesPaginator.retry()
    }

    /** Pull to refresh the opened service's titles and its info header. */
    fun refreshTitles() {
        _uiState.value.selectedProvider?.source?.let { loadProviderInfo(it) }
        titlesPaginator.refresh()
    }

    private companion object {
        const val KEY_PROVIDER = "providers_open"
        const val KEY_GENRE = "providers_genre"
        const val KEY_COST = "providers_cost"
    }
}

// ─────────────────────────────────────────────
// Cost labels
// ─────────────────────────────────────────────

private val ProviderCostLabels = mapOf(
    "free" to "Free",
    "ads" to "Ads",
    "sub" to "Subscription",
    "plus" to "Add-on",
    "flatrate" to "Flat Rate",
    "rent" to "Rent",
    "buy" to "Buy",
    OTHER_COST to "Other"
)

/** Known cost groups in their usual order, then any others the configuration has, "other" last. */
private fun orderedCosts(costs: Set<String>): List<String> {
    val known = ProviderCostLabels.keys.filter { it != OTHER_COST && it in costs }
    val unknown = costs.filter { it !in ProviderCostLabels }.sorted()
    return known + unknown + listOfNotNull(OTHER_COST.takeIf { it in costs })
}

private fun costLabel(cost: String): String =
    ProviderCostLabels[cost] ?: cost.replaceFirstChar { it.uppercase() }

// ─────────────────────────────────────────────
// Screen composable
// ─────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProvidersScreen(
    onTitleClick: (Long) -> Unit,
    viewModel: ProvidersViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Kept here so the list keeps its place while a service is open.
    val providerGridState = rememberLazyGridState()

    // Preferences may have been changed (Account > Provider Preferences) since the last visit.
    LaunchedEffect(Unit) { viewModel.refreshPrefs() }

    // Back closes the opened service first (system and predictive Back).
    BackHandler(enabled = uiState.selectedProvider != null) { viewModel.clearProvider() }

    val provider = uiState.selectedProvider
    if (provider != null) {
        ProviderTitleBrowser(
            provider = provider,
            uiState = uiState,
            genres = viewModel.genres,
            onBack = { viewModel.clearProvider() },
            onTitleClick = onTitleClick,
            onGenreSelect = { viewModel.selectGenre(it) },
            onLoadMore = { viewModel.loadMore() },
            onRetry = { viewModel.retryTitles() },
            onRefresh = { viewModel.refreshTitles() }
        )
        return
    }

    ProviderList(
        uiState = uiState,
        gridState = providerGridState,
        onSelectCost = { viewModel.selectCost(it) },
        onSelectProvider = { viewModel.selectProvider(it) },
        onRetry = { viewModel.retry() }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderList(
    uiState: ProvidersUiState,
    gridState: LazyGridState,
    onSelectCost: (String) -> Unit,
    onSelectProvider: (ProviderInfo) -> Unit,
    onRetry: () -> Unit
) {
    Scaffold(
        modifier = Modifier.testTag(TestTags.PROVIDERS_SCREEN),
        contentWindowInsets = ScreenInsets.content,
        topBar = {
            TopAppBar(
                title = { Text("Providers") },
                windowInsets = ScreenInsets.topBar,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
        when {
            uiState.isLoading -> {
                Box(modifier = contentModifier, contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            uiState.error != null -> {
                ErrorScreen(message = uiState.error, onRetry = onRetry, modifier = contentModifier)
            }
            else -> {
                val costs = remember(uiState.providers) { orderedCosts(uiState.providers.map { it.costKey() }.toSet()) }
                val counts = remember(uiState.providers) { uiState.providers.groupingBy { it.costKey() }.eachCount() }
                val filteredProviders = remember(uiState.providers, uiState.selectedCost) {
                    uiState.providers.filter { it.costKey() == uiState.selectedCost }
                }

                Column(modifier = contentModifier) {
                    // Cost filter chips (horizontally scrollable)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        costs.forEach { cost ->
                            FilterChip(
                                selected = uiState.selectedCost == cost,
                                onClick = { onSelectCost(cost) },
                                label = {
                                    Text(
                                        text = "${costLabel(cost)} (${counts[cost] ?: 0})",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            )
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(100.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = Dimens.ScreenPadding, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredProviders, key = { it.source }, contentType = { "provider" }) { provider ->
                            ProviderItem(
                                provider = provider,
                                pref = uiState.providerPrefs[provider.source],
                                onClick = { onSelectProvider(provider) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// Provider grid item
// ─────────────────────────────────────────────

@Composable
private fun ProviderItem(
    provider: ProviderInfo,
    pref: String?,
    onClick: () -> Unit
) {
    val isHidden = pref == "hide"
    val isPrio = pref == "prio"
    Column(
        modifier = Modifier
            .testTag(TestTags.PROVIDER_ITEM)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClickLabel = "Show titles", onClick = onClick)
            .semantics {
                if (isHidden) stateDescription = "Hidden in your preferences"
                else if (isPrio) stateDescription = "Priority"
            }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            PosterImage(
                url = provider.logoUrl,
                contentScale = ContentScale.Fit,
                placeholderIcon = Icons.Outlined.LiveTv,
                tileColor = LogoTile,
                modifier = Modifier
                    .size(56.dp)
                    .alpha(if (isHidden) 0.35f else 1f)
                    .clip(RoundedCornerShape(12.dp))
            )
            if (isPrio) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = null,
                    tint = StarGold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                )
            } else if (isHidden) {
                Icon(
                    imageVector = Icons.Outlined.VisibilityOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(16.dp)
                        .background(MaterialTheme.colorScheme.background, RoundedCornerShape(8.dp))
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = provider.label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 14.sp
        )
    }
}

// ─────────────────────────────────────────────
// Provider title browser (drill-in)
// ─────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProviderTitleBrowser(
    provider: ProviderInfo,
    uiState: ProvidersUiState,
    genres: List<String>,
    onBack: () -> Unit,
    onTitleClick: (Long) -> Unit,
    onGenreSelect: (String?) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit
) {
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    LoadMoreEffect(
        state = gridState,
        itemCount = uiState.titles.size,
        canLoadMore = uiState.canLoadMore,
        onLoadMore = onLoadMore
    )

    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = provider.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to providers")
                    }
                },
                windowInsets = ScreenInsets.topBar,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            uiState.titlesSavedAt?.let { savedAt ->
                SavedCopyBanner(savedAt = savedAt, onRetry = onRefresh)
            }
            PullToRefreshBox(
                isRefreshing = uiState.titlesRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    // The info header and the genre chips scroll with the titles (spec F9.2).
                    // The loading, error and empty states fill the rest of the screen under them.
                    var headerHeight by remember { mutableStateOf(0.dp) }
                    // Under the header: the grid's 12 dp gap, and its 12 dp bottom padding.
                    val stateHeight = stateItemHeight(maxHeight, headerHeight + 24.dp)
                    val density = LocalDensity.current
                    val info = uiState.providerInfo
                    val error = uiState.titlesError
                    LazyVerticalGrid(
                        columns = PosterGridColumns,
                        state = gridState,
                        contentPadding = PaddingValues(
                            start = Dimens.ScreenPadding,
                            end = Dimens.ScreenPadding,
                            bottom = Dimens.ScreenPadding
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                            Column(
                                Modifier
                                    .fullBleed(Dimens.ScreenPadding)
                                    .onSizeChanged { headerHeight = with(density) { it.height.toDp() } }
                            ) {
                                if (info != null) {
                                    InfoHeader(
                                        info = info,
                                        name = info.name ?: provider.label,
                                        logoUrl = info.logoUrl ?: provider.logoUrl,
                                        placeholderIcon = Icons.Outlined.LiveTv,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (genres.isNotEmpty()) {
                                    GenreChipRow(
                                        genres = genres,
                                        selected = uiState.selectedGenre,
                                        onSelect = { genre ->
                                            scope.launch { gridState.scrollToItem(0) }
                                            onGenreSelect(genre)
                                        },
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                            }
                        }
                        when {
                            uiState.titlesLoading -> stateItem(stateHeight) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            error != null -> stateItem(stateHeight) {
                                ErrorScreen(message = getErrorMessage(error), onRetry = onRetry)
                            }
                            uiState.titlesEmpty || uiState.titles.isEmpty() -> stateItem(stateHeight) {
                                val genre = uiState.selectedGenre
                                EmptyState(
                                    icon = Icons.Outlined.Movie,
                                    title = if (genre != null) "No $genre titles on ${provider.label}" else "No titles found on ${provider.label}",
                                    message = if (genre != null) "Try another genre." else null,
                                    actionLabel = if (genre != null) "Show all genres" else null,
                                    onAction = if (genre != null) {
                                        { onGenreSelect(null) }
                                    } else {
                                        null
                                    }
                                )
                            }
                            else -> {
                                items(uiState.titles, key = { it.id }, contentType = { "title" }) { title ->
                                    TitleCard(
                                        title = title,
                                        onClick = { onTitleClick(title.id) }
                                    )
                                }
                                if (uiState.titlesLoadingMore || uiState.titlesLoadMoreError != null) {
                                    item(
                                        key = "footer",
                                        span = { GridItemSpan(maxLineSpan) },
                                        contentType = "footer"
                                    ) {
                                        LoadMoreFooter(
                                            isLoading = uiState.titlesLoadingMore,
                                            error = uiState.titlesLoadMoreError,
                                            onRetry = onRetry
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
