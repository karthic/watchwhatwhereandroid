package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.ContentType
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.PrefetchManager
import com.watchwhatwhere.app.data.repository.Resource
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.data.repository.isNetworkError
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.SavedCopyBanner
import com.watchwhatwhere.app.ui.components.TitleCarousel
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val isLoading: Boolean = true,
    val categories: List<Pair<String, List<TitleItem>>> = emptyList(),
    val error: Throwable? = null,
    /** The rows shown are the copy saved on this phone (epoch ms it was saved); null = fresh. */
    val savedAt: Long? = null,
    /** A saved copy is shown while the fresh one loads. */
    val refreshing: Boolean = false,
    /** The fresh copy couldn't be loaded (offline when it is an IOException): the saved copy stays. */
    val refreshError: Throwable? = null,
    /** The user pulled to refresh: the indicator shows until the fresh rows (or a failure) arrive. */
    val pullRefreshing: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: TitleRepository,
    private val configRepository: MobileConfigRepository,
    private val prefetchManager: PrefetchManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    /** The lists the user can browse (Movies, TV Series, Trending...), from the configuration. */
    val browseTypes: StateFlow<List<ContentType>> = configRepository.config
        .map { config -> config?.content?.types?.takeIf { it.isNotEmpty() } ?: FALLBACK_TYPES }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            configRepository.config.value?.content?.types?.takeIf { it.isNotEmpty() } ?: FALLBACK_TYPES
        )

    private var loadJob: Job? = null

    init {
        loadHome()
    }

    /** Pull to refresh (or Retry): ask the server again, keeping the rows on screen meanwhile. */
    fun refresh() = loadHome(pulled = true)

    /** Load (or reload) the home rows: the saved copy at once, then the fresh one. */
    fun loadHome(pulled: Boolean = false) {
        loadJob?.cancel()
        if (pulled) _uiState.update { it.copy(pullRefreshing = true) }
        loadJob = viewModelScope.launch {
            repository.home().collect { result ->
                when (result) {
                    Resource.Loading -> _uiState.update { it.copy(isLoading = it.categories.isEmpty(), error = null) }
                    is Resource.Data -> {
                        val categories = result.value.toCategories()
                        _uiState.update {
                            HomeUiState(
                                isLoading = false,
                                categories = categories,
                                savedAt = result.savedAt,
                                refreshing = result.refreshing,
                                refreshError = result.refreshError,
                                pullRefreshing = it.pullRefreshing && result.refreshing
                            )
                        }
                        if (!result.fromCache) {
                            // Save the first home titles for offline use (Wi-Fi, once a day, capped).
                            prefetchManager.onHomeLoaded(categories.flatMap { it.second }.map { it.id })
                        }
                    }
                    is Resource.Failed -> _uiState.update {
                        if (it.categories.isEmpty()) HomeUiState(isLoading = false, error = result.error)
                        else it.copy(isLoading = false, refreshing = false, refreshError = result.error, pullRefreshing = false)
                    }
                    is Resource.NotAvailable -> _uiState.update { it.copy(isLoading = false, pullRefreshing = false) }
                }
            }
            _uiState.update { it.copy(pullRefreshing = false, refreshing = false) }
        }
    }

    /** The Browse list behind a home row ("See all"). */
    fun typeForCategory(categoryName: String): String =
        browseTypes.value.firstOrNull { it.label == categoryName }?.key
            ?: when (categoryName) {
                "Trending" -> "trend"
                "Free to Watch" -> "free"
                "Free Movies" -> "free_movie"
                "Free TV Shows" -> "free_tv"
                "Now Playing" -> "isnowplaying"
                "Popular" -> "ispopular"
                "Top Rated" -> "istoprated"
                "Upcoming" -> "isupcoming"
                "Movies" -> "movie"
                "TV Movies" -> "tvMovie"
                "TV Series" -> "tvSeries"
                "Mini Series" -> "tvMiniSeries"
                "TV Specials" -> "tvSpecial"
                "TV Shorts" -> "tvShort"
                "Shorts" -> "short"
                "Videos" -> "video"
                "Video Games" -> "videoGame"
                else -> "movie"
            }

    private companion object {
        /** Used only if the configuration has no list types. */
        val FALLBACK_TYPES = listOf(
            ContentType("trend", "Trending"),
            ContentType("free", "Free to Watch"),
            ContentType("movie", "Movies"),
            ContentType("tvSeries", "TV Series"),
            ContentType("tvMiniSeries", "Mini Series")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onTitleClick: (Long) -> Unit,
    onBrowseClick: (String) -> Unit,
    onSearchClick: () -> Unit,
    onCommunityListsClick: () -> Unit,
    onUnmatchedClick: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val browseTypes by viewModel.browseTypes.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        modifier = Modifier
            .testTag(TestTags.HOME_SCREEN)
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = ScreenInsets.content,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "WatchWhatWhere",
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                actions = {
                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier.testTag(TestTags.HOME_SEARCH)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search titles and people"
                        )
                    }
                },
                windowInsets = ScreenInsets.topBar,
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        PullToRefreshBox(
            isRefreshing = uiState.pullRefreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                uiState.isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                uiState.error != null -> {
                    ErrorScreen(
                        message = getErrorMessage(uiState.error),
                        onRetry = { viewModel.loadHome() }
                    )
                }
                uiState.categories.isEmpty() -> {
                    EmptyState(
                        icon = Icons.Outlined.Movie,
                        title = "Nothing to show right now",
                        message = "Please try again in a moment.",
                        actionLabel = "Try again",
                        onAction = { viewModel.refresh() }
                    )
                }
                else -> {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val savedAt = uiState.savedAt
                        val refreshError = uiState.refreshError
                        if (savedAt != null && refreshError != null) {
                            item(key = "saved_copy", contentType = "banner") {
                                SavedCopyBanner(
                                    savedAt = savedAt,
                                    offline = refreshError.isNetworkError(),
                                    onRetry = { viewModel.refresh() }
                                )
                            }
                        }
                        item(key = "browse", contentType = "browse") {
                            BrowseEntries(
                                types = browseTypes,
                                onBrowseClick = onBrowseClick,
                                onCommunityListsClick = onCommunityListsClick,
                                onUnmatchedClick = onUnmatchedClick
                            )
                        }
                        items(
                            uiState.categories,
                            key = { it.first },
                            contentType = { "row" }
                        ) { (categoryName, titles) ->
                            TitleCarousel(
                                title = categoryName,
                                items = titles,
                                onTitleClick = onTitleClick,
                                onSeeAllClick = { onBrowseClick(viewModel.typeForCategory(categoryName)) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * One chip per list type (tagged [TestTags.HOME_BROWSE_PREFIX] + type key) that opens Browse,
 * then “Community Lists” ([TestTags.HOME_EXPLORE_LISTS]) and “Unmatched Titles”
 * ([TestTags.HOME_EXPLORE_UNMATCHED]), with icons so they read as links to other pages rather
 * than list types.
 */
@Composable
private fun BrowseEntries(
    types: List<ContentType>,
    onBrowseClick: (String) -> Unit,
    onCommunityListsClick: () -> Unit,
    onUnmatchedClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        types.forEach { type ->
            AssistChip(
                onClick = { onBrowseClick(type.key) },
                label = { Text(type.label) },
                modifier = Modifier.testTag(TestTags.HOME_BROWSE_PREFIX + type.key)
            )
        }
        AssistChip(
            onClick = onCommunityListsClick,
            label = { Text("Community Lists") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Public,
                    contentDescription = null,
                    modifier = Modifier.size(AssistChipDefaults.IconSize)
                )
            },
            modifier = Modifier.testTag(TestTags.HOME_EXPLORE_LISTS)
        )
        AssistChip(
            onClick = onUnmatchedClick,
            label = { Text("Unmatched Titles") },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.TravelExplore,
                    contentDescription = null,
                    modifier = Modifier.size(AssistChipDefaults.IconSize)
                )
            },
            modifier = Modifier.testTag(TestTags.HOME_EXPLORE_UNMATCHED)
        )
    }
}
