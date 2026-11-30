package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.Paginator
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.components.TitleCard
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
    /** The first page failed: nothing to show (full-screen error; Retry = [BrowseViewModel.retry]). */
    val error: Throwable? = null,
    /** A later page failed: keep the list and offer Retry at its end ([BrowseViewModel.retry]). */
    val loadMoreError: Throwable? = null,
    /** Loaded and there are no titles (e.g. a genre with none for this type): not an error. */
    val isEmpty: Boolean = false,
    /** Some pages are copies saved on this phone (offline): when the oldest was saved. */
    val savedAt: Long? = null
)

@HiltViewModel
class BrowseViewModel @Inject constructor(
    private val repository: TitleRepository,
    private val configRepository: MobileConfigRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(BrowseUiState())
    val uiState: StateFlow<BrowseUiState> = _uiState.asStateFlow()
    
    private var currentType: String? = null

    /** Pages of the current type and genre (cancelled and restarted when either changes). */
    private val paginator = Paginator<TitleItem, Long>(viewModelScope, keyOf = { it.id })
    
    /** Saved scroll position for restoration on back navigation */
    var savedFirstVisibleItemIndex = 0
        private set
    var savedFirstVisibleItemScrollOffset = 0
        private set

    init {
        viewModelScope.launch {
            paginator.state.collect { page ->
                _uiState.update {
                    it.copy(
                        isLoading = page.isLoadingFirstPage || (!page.loaded && page.error == null),
                        titles = page.items,
                        isLoadingMore = page.isLoadingMore,
                        canLoadMore = page.canLoadMore,
                        error = page.firstPageError,
                        loadMoreError = page.loadMoreError,
                        isEmpty = page.isEmpty,
                        savedAt = page.savedAt
                    )
                }
            }
        }
    }
    
    fun saveScrollPosition(firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
        savedFirstVisibleItemIndex = firstVisibleItemIndex
        savedFirstVisibleItemScrollOffset = firstVisibleItemScrollOffset
    }
    
    /**
     * Show a type. Back navigation to the same type keeps the list (and scroll position); after
     * an error it loads the failed page again.
     */
    fun load(type: String) {
        if (type == currentType) {
            if (_uiState.value.error != null || _uiState.value.loadMoreError != null) paginator.retry()
            return
        }
        currentType = type
        savedFirstVisibleItemIndex = 0
        savedFirstVisibleItemScrollOffset = 0
        _uiState.update {
            it.copy(genres = configRepository.config.value?.content?.genres ?: emptyList(), selectedGenre = null)
        }
        paginator.restart { page -> repository.typePage(type, null, page) }
    }
    
    fun selectGenre(genre: String?) {
        val type = currentType ?: return
        savedFirstVisibleItemIndex = 0
        savedFirstVisibleItemScrollOffset = 0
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
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    type: String,
    onTitleClick: (Long) -> Unit,
    onBackClick: () -> Unit,
    viewModel: BrowseViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = viewModel.savedFirstVisibleItemIndex,
        initialFirstVisibleItemScrollOffset = viewModel.savedFirstVisibleItemScrollOffset
    )
    var genreExpanded by remember { mutableStateOf(false) }
    
    LaunchedEffect(type) {
        viewModel.load(type)
    }
    
    // Save scroll position whenever the user scrolls
    LaunchedEffect(gridState) {
        snapshotFlow { 
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset 
        }.collect { (index, offset) ->
            viewModel.saveScrollPosition(index, offset)
        }
    }
    
    // Infinite scroll detection — load more when nearing the end
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index }
            .collect { lastIndex ->
                if (lastIndex != null && lastIndex >= uiState.titles.size - 6 && uiState.canLoadMore) {
                    viewModel.loadMore()
                }
            }
    }
    
    val displayType = viewModel.getDisplayType(type)
    
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(displayType) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    // Genre dropdown
                    Box {
                        TextButton(onClick = { genreExpanded = true }) {
                            Text(uiState.selectedGenre ?: "All Genres")
                        }
                        DropdownMenu(
                            expanded = genreExpanded,
                            onDismissRequest = { genreExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Genres") },
                                onClick = {
                                    viewModel.selectGenre(null)
                                    genreExpanded = false
                                }
                            )
                            uiState.genres.forEach { genre ->
                                DropdownMenuItem(
                                    text = { Text(genre) },
                                    onClick = {
                                        viewModel.selectGenre(genre)
                                        genreExpanded = false
                                    }
                                )
                            }
                        }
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
        ) {
            when {
                uiState.isLoading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                uiState.error != null -> {
                    ErrorScreen(
                        message = getErrorMessage(uiState.error!!),
                        onRetry = { viewModel.retry() }
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(130.dp),
                        state = gridState,
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(uiState.titles) { title ->
                            TitleCard(
                                title = title,
                                onClick = { onTitleClick(title.id) }
                            )
                        }
                        
                        if (uiState.isLoadingMore) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
