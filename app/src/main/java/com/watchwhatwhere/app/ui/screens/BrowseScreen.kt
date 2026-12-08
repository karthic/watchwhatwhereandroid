package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Movie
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.repository.AdultFilter
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.Paginator
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.GenreChipRow
import com.watchwhatwhere.app.ui.components.LoadMoreEffect
import com.watchwhatwhere.app.ui.components.LoadMoreFooter
import com.watchwhatwhere.app.ui.components.PosterGridColumns
import com.watchwhatwhere.app.ui.components.SavedCopyBanner
import com.watchwhatwhere.app.ui.components.TitleCard
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BrowseUiState(
    val isLoading: Boolean = true,
    val titles: List<TitleItem> = emptyList(),
    val genres: List<String> = emptyList(),
    val selectedGenre: String? = null,
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = true,
    /** Pull to refresh is reloading the list (the titles stay meanwhile). */
    val isRefreshing: Boolean = false,
    /** The first page failed: nothing to show (full-screen error; Retry = [BrowseViewModel.retry]). */
    val error: Throwable? = null,
    /** A later page (or a refresh) failed: keep the list and offer Retry at its end ([BrowseViewModel.retry]). */
    val loadMoreError: Throwable? = null,
    /** Loaded and there are no titles (e.g. a genre with none for this type): not an error. */
    val isEmpty: Boolean = false,
    /** Some pages are copies saved on this phone (offline): when the oldest was saved. */
    val savedAt: Long? = null
)

/**
 * Whether a browse list has genre lists on the site. The site keeps none for Trending
 * (dumpeddata/type_genre has no type_trend_* files, so /jsonc/type/trend/<genre> is always {}),
 * so Trending offers no genre filter (spec F7).
 */
internal fun supportsGenres(type: String): Boolean = type != "trend"

@HiltViewModel
class BrowseViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: TitleRepository,
    private val configRepository: MobileConfigRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(BrowseUiState())
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()

    private var currentType: String? = null

    /** Pages of the current type and genre (cancelled and restarted when either changes). */
    private val paginator = Paginator<TitleItem, Long>(viewModelScope, keyOf = { it.id })

    init {
        viewModelScope.launch {
            paginator.state.collect { page ->
                // A saved copy of the first page shows at once (no spinner over it).
                val firstLoad = page.isLoadingFirstPage || (!page.loaded && page.error == null)
                // Saved pages are announced only once their refresh is over (else the notice
                // would flash while the fresh copy loads).
                val idle = page.loaded && !page.isLoadingFirstPage && !page.isLoadingMore && !page.isRefreshing
                _uiState.update {
                    it.copy(
                        isLoading = firstLoad && page.items.isEmpty(),
                        titles = page.items,
                        isLoadingMore = page.isLoadingMore,
                        // A failed refresh shows at the list's end too, with Retry.
                        canLoadMore = page.canLoadMoreUnlessFailed,
                        isRefreshing = page.isRefreshing,
                        error = page.firstPageError,
                        loadMoreError = page.footerError,
                        isEmpty = page.isEmpty,
                        savedAt = page.savedAt.takeIf { idle }
                    )
                }
            }
        }
        // The navigation argument: the list loads with the screen, not on every recomposition.
        savedStateHandle.get<String>(ARG_TYPE)?.takeIf { it.isNotBlank() }?.let { load(it) }
    }

    /**
     * Show a type. Coming back to the same type keeps the list (and scroll position); after an
     * error it loads the failed page again. The genre chosen last is restored after the app was
     * closed by the system (not for a type without genres, such as Trending).
     */
    fun load(type: String) {
        if (type == currentType) {
            if (_uiState.value.error != null || _uiState.value.loadMoreError != null) paginator.retry()
            return
        }
        val genre = if (currentType == null && supportsGenres(type)) savedStateHandle.get<String>(KEY_GENRE) else null
        if (genre == null) savedStateHandle.remove<String>(KEY_GENRE)
        currentType = type
        _uiState.update { it.copy(genres = genres(type), selectedGenre = genre) }
        paginator.restart { page -> repository.typePage(type, genre, page) }
    }

    fun selectGenre(genre: String?) {
        val type = currentType ?: return
        if (genre != null && !supportsGenres(type)) return
        if (genre == _uiState.value.selectedGenre && _uiState.value.error == null) return
        savedStateHandle[KEY_GENRE] = genre
        _uiState.update { it.copy(selectedGenre = genre) }
        paginator.restart { page -> repository.typePage(type, genre, page) }
    }

    fun loadMore() {
        paginator.loadMore()
    }

    /** Load the page that failed again. */
    fun retry() {
        paginator.retry()
    }

    /** Pull to refresh: reload from the first page. */
    fun refresh() {
        paginator.refresh()
    }

    fun getDisplayType(type: String): String {
        return configRepository.config.value?.content?.types
            ?.firstOrNull { it.key == type }?.label
            ?: when (type) {
                "isnowplaying" -> "Now Playing"
                "istoprated" -> "Top Rated"
                "isupcoming" -> "Upcoming"
                "free_movie" -> "Free Movies"
                "free_tv" -> "Free TV Shows"
                "tvSeries" -> "TV Series"
                "tvMiniSeries" -> "Mini Series"
                "tvMovie" -> "TV Movies"
                "tvSpecial" -> "TV Specials"
                "tvShort" -> "TV Shorts"
                else -> type.replaceFirstChar { it.uppercase() }
            }
    }

    /** The genre chips for [type]: none when the site has no genre lists for it. */
    private fun genres(type: String): List<String> =
        if (!supportsGenres(type)) emptyList()
        else configRepository.config.value?.content?.genres.orEmpty()
            .filterNot { it.trim().equals(AdultFilter.ADULT_GENRE, ignoreCase = true) }

    private companion object {
        /** Navigation argument of the Browse route (browse/{type}). */
        const val ARG_TYPE = "type"
        const val KEY_GENRE = "browse_genre"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    type: String,
    onTitleClick: (Long) -> Unit,
    onBackClick: () -> Unit,
    viewModel: BrowseViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Saved with the screen, so Back from a title returns to the same place.
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    // Normally already loaded by the ViewModel from the route; this only covers a missing argument.
    LaunchedEffect(type) {
        viewModel.load(type)
    }

    LoadMoreEffect(
        state = gridState,
        itemCount = uiState.titles.size,
        canLoadMore = uiState.canLoadMore,
        onLoadMore = { viewModel.loadMore() }
    )

    val displayType = viewModel.getDisplayType(type)

    Scaffold(
        modifier = Modifier.testTag(TestTags.BROWSE_SCREEN),
        contentWindowInsets = ScreenInsets.content,
        topBar = {
            TopAppBar(
                title = { Text(displayType, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            if (uiState.genres.isNotEmpty()) {
                GenreChipRow(
                    genres = uiState.genres,
                    selected = uiState.selectedGenre,
                    onSelect = { genre ->
                        scope.launch { gridState.scrollToItem(0) }
                        viewModel.selectGenre(genre)
                    },
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            uiState.savedAt?.let { savedAt ->
                SavedCopyBanner(savedAt = savedAt, onRetry = { viewModel.refresh() })
            }
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = { viewModel.refresh() },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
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
                            onRetry = { viewModel.retry() }
                        )
                    }
                    uiState.isEmpty -> {
                        val genre = uiState.selectedGenre
                        EmptyState(
                            icon = Icons.Outlined.Movie,
                            title = if (genre != null) "No $genre titles in $displayType" else "No titles here yet",
                            message = if (genre != null) "Try another genre." else null,
                            actionLabel = if (genre != null) "Show all genres" else null,
                            onAction = if (genre != null) {
                                { viewModel.selectGenre(null) }
                            } else {
                                null
                            }
                        )
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = PosterGridColumns,
                            state = gridState,
                            contentPadding = PaddingValues(Dimens.ScreenPadding),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(uiState.titles, key = { it.id }, contentType = { "title" }) { title ->
                                TitleCard(
                                    title = title,
                                    onClick = { onTitleClick(title.id) }
                                )
                            }
                            if (uiState.isLoadingMore || uiState.loadMoreError != null) {
                                item(
                                    key = "footer",
                                    span = { GridItemSpan(maxLineSpan) },
                                    contentType = "footer"
                                ) {
                                    LoadMoreFooter(
                                        isLoading = uiState.isLoadingMore,
                                        error = uiState.loadMoreError,
                                        onRetry = { viewModel.retry() }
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
