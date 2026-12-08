package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.PageInfo
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.repository.Paginator
import com.watchwhatwhere.app.data.repository.Resource
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.InfoHeader
import com.watchwhatwhere.app.ui.components.LoadMoreEffect
import com.watchwhatwhere.app.ui.components.LoadMoreFooter
import com.watchwhatwhere.app.ui.components.PosterGridColumns
import com.watchwhatwhere.app.ui.components.TitleCard
import com.watchwhatwhere.app.ui.components.fullBleed
import com.watchwhatwhere.app.ui.components.stateItem
import com.watchwhatwhere.app.ui.components.stateItemHeight
import com.watchwhatwhere.app.ui.theme.Dimens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProdCompanyUiState(
    val isLoading: Boolean = true,
    val titles: List<TitleItem> = emptyList(),
    val companyName: String = "",
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = true,
    /** Pull to refresh is reloading the list (the titles stay shown). */
    val isRefreshing: Boolean = false,
    /** The first page failed (full-screen error; Retry = [ProdCompanyViewModel.retry]). */
    val error: Throwable? = null,
    /** A later page (or a refresh) failed: keep the list, offer Retry at its end. */
    val loadMoreError: Throwable? = null,
    /** Loaded and the company has no titles: not an error. */
    val isEmpty: Boolean = false,
    /** Some pages are copies saved on this phone (offline): when the oldest was saved. */
    val savedAt: Long? = null,
    /** The company's info header (logo, country, website, description); null = none (spec F9). */
    val info: PageInfo? = null
)

@HiltViewModel
class ProdCompanyViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: TitleRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProdCompanyUiState())
    val uiState: StateFlow<ProdCompanyUiState> = _uiState.asStateFlow()

    private var currentCompanyId: Long? = null
    private val paginator = Paginator<TitleItem, Long>(viewModelScope, keyOf = { it.id })
    private var infoJob: Job? = null

    init {
        viewModelScope.launch {
            paginator.state.collect { page ->
                // As in Browse: a saved first page shows at once (no spinner over it), and the
                // saved-copy notice waits until the refresh is over (else it would flash).
                val firstLoad = page.isLoadingFirstPage || (!page.loaded && page.error == null)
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
        // The company comes from the navigation route: loaded once per screen, not on every Back.
        savedStateHandle.get<Long>(ARG_COMPANY_ID)?.takeIf { it > 0 }?.let { id ->
            load(id, savedStateHandle.get<String>(ARG_NAME).orEmpty())
        }
    }

    /** Fallback when the route has no id (the screen passes the one it was given). */
    fun bind(companyId: Long, companyName: String) {
        if (currentCompanyId == null && companyId > 0) load(companyId, companyName)
    }

    private fun load(companyId: Long, companyName: String) {
        if (companyId == currentCompanyId) return
        currentCompanyId = companyId
        _uiState.update { it.copy(companyName = companyName, info = null) }
        paginator.restart { page -> repository.prodCompanyPage(companyId, page) }
        loadInfo(companyId)
    }

    /**
     * The info header, next to the first block of titles (they never wait for it). A saved
     * copy shows first; a failure leaves the header as it is (none, or the one shown).
     */
    private fun loadInfo(companyId: Long) {
        infoJob?.cancel()
        infoJob = viewModelScope.launch {
            repository.prodCompanyInfo(companyId).collect { result ->
                if (result is Resource.Data && currentCompanyId == companyId) {
                    _uiState.update { it.copy(info = result.value) }
                }
            }
        }
    }

    fun loadMore() {
        paginator.loadMore()
    }

    /** Load the page that failed again (the first one: the info header too). */
    fun retry() {
        if (_uiState.value.titles.isEmpty()) currentCompanyId?.let { loadInfo(it) }
        paginator.retry()
    }

    /** Pull to refresh: reload from the first page, keeping the titles shown until it arrives. */
    fun refresh() {
        currentCompanyId?.let { loadInfo(it) }
        paginator.refresh()
    }

    private companion object {
        const val ARG_COMPANY_ID = "companyId"
        const val ARG_NAME = "name"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProductionCompanyScreen(
    companyId: Long,
    companyName: String,
    onTitleClick: (Long) -> Unit,
    onBackClick: () -> Unit,
    viewModel: ProdCompanyViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    LaunchedEffect(companyId) { viewModel.bind(companyId, companyName) }

    // Infinite scroll (shared with Browse): a failed page waits for the footer's Retry.
    LoadMoreEffect(
        state = gridState,
        itemCount = uiState.titles.size,
        canLoadMore = uiState.canLoadMore,
        onLoadMore = viewModel::loadMore
    )

    val info = uiState.info
    // Without a name from the link, the info's name (spec F9.2).
    val barTitle = uiState.companyName.ifBlank { info?.name.orEmpty() }.ifBlank { "Production Company" }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // Content keeps clear of side system bars and camera cutouts in landscape.
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = barTitle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { paddingValues ->
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                // The info header scrolls with the titles (spec F9.2). The loading, error and
                // empty states fill the rest of the screen under it.
                var headerHeight by remember { mutableStateOf(0.dp) }
                // Under the header: the grid's 12 dp gap, and its 12 dp bottom padding.
                val stateHeight = stateItemHeight(maxHeight, headerHeight + 24.dp)
                val density = LocalDensity.current
                val error = uiState.error
                LazyVerticalGrid(
                    columns = PosterGridColumns,
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Dimens.ScreenPadding,
                        end = Dimens.ScreenPadding,
                        bottom = Dimens.ScreenPadding
                    ),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                    name = info.name ?: barTitle,
                                    logoUrl = info.logoUrl,
                                    placeholderIcon = Icons.Outlined.Business,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            val savedAt = uiState.savedAt
                            if (savedAt != null && !uiState.isLoading && error == null) {
                                SavedCopyNotice(
                                    savedAt = savedAt,
                                    error = null,
                                    onRetry = viewModel::refresh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = Dimens.ScreenPadding, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    when {
                        uiState.isLoading -> stateItem(stateHeight) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        error != null -> stateItem(stateHeight) {
                            ErrorScreen(message = error.userMessage(), onRetry = viewModel::retry)
                        }
                        uiState.isEmpty -> stateItem(stateHeight) {
                            EmptyState(
                                icon = Icons.Outlined.Movie,
                                title = "No titles from this company yet"
                            )
                        }
                        else -> {
                            // Titles are unique (the paginator drops repeats), so the id is a safe key.
                            items(uiState.titles, key = { it.id }, contentType = { "title" }) { title ->
                                TitleCard(
                                    title = title,
                                    onClick = { onTitleClick(title.id) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (uiState.isLoadingMore || uiState.loadMoreError != null) {
                                item(key = "footer", span = { GridItemSpan(maxLineSpan) }, contentType = "footer") {
                                    LoadMoreFooter(
                                        isLoading = uiState.isLoadingMore,
                                        error = uiState.loadMoreError,
                                        onRetry = viewModel::retry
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
