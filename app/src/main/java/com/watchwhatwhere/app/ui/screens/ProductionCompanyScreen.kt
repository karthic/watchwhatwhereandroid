package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.repository.Paginator
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.TitleCard
import dagger.hilt.android.lifecycle.HiltViewModel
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
    /** A later page failed: keep the list, offer Retry at its end. */
    val loadMoreError: Throwable? = null,
    /** Loaded and the company has no titles: not an error. */
    val isEmpty: Boolean = false,
    /** Some pages are copies saved on this phone (offline): when the oldest was saved. */
    val savedAt: Long? = null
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

    init {
        viewModelScope.launch {
            paginator.state.collect { page ->
                _uiState.update {
                    it.copy(
                        isLoading = page.isLoadingFirstPage || (!page.loaded && page.error == null),
                        titles = page.items,
                        isLoadingMore = page.isLoadingMore,
                        canLoadMore = page.canLoadMore,
                        isRefreshing = page.isRefreshing,
                        error = page.firstPageError,
                        loadMoreError = page.loadMoreError,
                        isEmpty = page.isEmpty,
                        savedAt = page.savedAt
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
        _uiState.update { it.copy(companyName = companyName) }
        paginator.restart { page -> repository.prodCompanyPage(companyId, page) }
    }

    fun loadMore() {
        paginator.loadMore()
    }

    /** Load the page that failed again. */
    fun retry() {
        paginator.retry()
    }

    /** Pull to refresh: reload from the first page, keeping the titles shown until it arrives. */
    fun refresh() {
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

    // Infinite scroll: ask for the next page when the last rows come into view.
    val nearEnd by remember {
        derivedStateOf {
            val info = gridState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 7
        }
    }
    LaunchedEffect(nearEnd, uiState.canLoadMore, uiState.titles.size) {
        if (nearEnd && uiState.canLoadMore) viewModel.loadMore()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // Content keeps clear of side system bars and camera cutouts in landscape.
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = uiState.companyName.ifBlank { "Production Company" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
        ) {
            val error = uiState.error
            when {
                uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                error != null -> ErrorScreen(message = error.userMessage(), onRetry = viewModel::retry)
                uiState.isEmpty -> Text(
                    text = "No titles from this company yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp)
                )
                else -> PullToRefreshBox(
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize()
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(130.dp),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        val savedAt = uiState.savedAt
                        if (savedAt != null) {
                            item(key = "saved", span = { GridItemSpan(maxLineSpan) }) {
                                SavedCopyNotice(savedAt = savedAt, error = null, onRetry = viewModel::refresh)
                            }
                        }
                        // Titles are unique (the paginator drops repeats), so the id is a safe key.
                        items(uiState.titles, key = { it.id }) { title ->
                            TitleCard(
                                title = title,
                                onClick = { onTitleClick(title.id) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        val loadMoreError = uiState.loadMoreError
                        when {
                            uiState.isLoadingMore -> item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                }
                            }
                            loadMoreError != null -> item(key = "more_error", span = { GridItemSpan(maxLineSpan) }) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Couldn't load more. ${loadMoreError.userMessage()}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    TextButton(onClick = viewModel::retry) { Text("Retry") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
