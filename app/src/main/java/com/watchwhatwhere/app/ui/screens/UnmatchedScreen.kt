package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.mapSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.UnmatchedTitle
import com.watchwhatwhere.app.data.repository.Paginator
import com.watchwhatwhere.app.data.repository.UnmatchedRepository
import com.watchwhatwhere.app.data.repository.UnmatchedTitles
import com.watchwhatwhere.app.data.repository.refreshFailures
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.components.CostBadge
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.LoadMoreEffect
import com.watchwhatwhere.app.ui.components.LoadMoreFooter
import com.watchwhatwhere.app.ui.components.PosterGridColumns
import com.watchwhatwhere.app.ui.components.PosterImage
import com.watchwhatwhere.app.ui.components.SavedCopyBanner
import com.watchwhatwhere.app.ui.components.fullBleed
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.components.stateItem
import com.watchwhatwhere.app.ui.components.stateItemHeight
import com.watchwhatwhere.app.ui.openExternal
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.LogoTile
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class UnmatchedUiState(
    val isLoading: Boolean = true,
    val items: List<UnmatchedTitle> = emptyList(),
    val isLoadingMore: Boolean = false,
    val canLoadMore: Boolean = false,
    /** Pull to refresh is reloading from the first block (the list stays meanwhile). */
    val isRefreshing: Boolean = false,
    /** The first block failed: nothing to show (full-screen error with Try Again). */
    val error: Throwable? = null,
    /** A later block failed: the list stays, Retry at its end (a failed refresh is a Snackbar). */
    val loadMoreError: Throwable? = null,
    /** Loaded, and there are none. */
    val isEmpty: Boolean = false,
    /** Some blocks shown are copies saved on this phone: when the oldest was saved. */
    val savedAt: Long? = null
)

/**
 * Unmatched titles (spec F13): the site's blocks of 100, scrolled without end. A failed pull to
 * refresh keeps the titles shown and says so in a Snackbar ([message]); a failed next block is
 * the footer's, with Retry.
 */
@HiltViewModel
class UnmatchedViewModel @Inject constructor(
    repository: UnmatchedRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(UnmatchedUiState())
    val uiState: StateFlow<UnmatchedUiState> = _uiState.asStateFlow()

    private val _message = MutableStateFlow<ListsMessage?>(null)
    /** A Snackbar message: a failed pull to refresh (the titles shown stay). */
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    private val paginator = Paginator<UnmatchedTitle, String>(
        scope = viewModelScope,
        keyOf = { it.key },
        loader = { page -> repository.page(page) }
    )

    init {
        viewModelScope.launch {
            paginator.state.collect { page ->
                // As in Browse: a saved first block shows at once, and the saved-copy notice
                // waits until the refresh is over.
                val firstLoad = page.isLoadingFirstPage || (!page.loaded && page.error == null)
                val idle = page.loaded && !page.isLoadingFirstPage && !page.isLoadingMore && !page.isRefreshing
                _uiState.update {
                    it.copy(
                        isLoading = firstLoad && page.items.isEmpty(),
                        items = page.items,
                        isLoadingMore = page.isLoadingMore,
                        canLoadMore = page.canLoadMore,
                        isRefreshing = page.isRefreshing,
                        error = page.firstPageError,
                        loadMoreError = page.loadMoreError,
                        isEmpty = page.isEmpty,
                        savedAt = page.savedAt.takeIf { idle }
                    )
                }
            }
        }
        // Said where the user pulled, once (spec §1.4); the titles shown still page on.
        viewModelScope.launch {
            paginator.state.refreshFailures().collect { e ->
                _message.value = ListsMessage("Couldn't refresh the titles. ${e.userMessage()}")
            }
        }
        paginator.start()
    }

    fun loadMore() {
        paginator.loadMore()
    }

    /** Load the block that failed again. */
    fun retry() {
        paginator.retry()
    }

    /** Pull to refresh: from offset 0 again. */
    fun refresh() {
        paginator.refresh()
    }

    /** [message] was shown: it goes, unless a newer one replaced it already. */
    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }
}

/**
 * Unmatched Titles (route unmatched, spec F13.2): watch links the site hasn't matched to a title
 * yet, as a poster grid. A card opens a sheet with the details and a Watch button that goes
 * straight to the provider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnmatchedScreen(
    onBackClick: () -> Unit,
    viewModel: UnmatchedViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()
    val snackbarHostState = remember { SnackbarHostState() }
    // The entry whose sheet is open, saved whole: after a rotation or after the system closed the
    // app, its sheet comes back with the screen at once, even before its block loads again (the
    // list starts from the first block then), and it never opens by itself later.
    var open by rememberSaveable(stateSaver = UnmatchedTitleSaver) { mutableStateOf<UnmatchedTitle?>(null) }

    MessageSnackbars(viewModel.message, snackbarHostState, viewModel::messageShown)

    LoadMoreEffect(
        state = gridState,
        itemCount = uiState.items.size,
        canLoadMore = uiState.canLoadMore,
        onLoadMore = viewModel::loadMore
    )

    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Unmatched Titles", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                windowInsets = ScreenInsets.topBar,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            uiState.savedAt?.let { savedAt ->
                SavedCopyBanner(savedAt = savedAt, onRetry = viewModel::refresh)
            }
            PullToRefreshBox(
                isRefreshing = uiState.isRefreshing,
                onRefresh = viewModel::refresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    var introHeight by remember { mutableStateOf(0.dp) }
                    // Under the intro: the grid's 12 dp gap, and its 12 dp bottom padding.
                    val stateHeight = stateItemHeight(maxHeight, introHeight + 24.dp)
                    val density = LocalDensity.current
                    val error = uiState.error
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
                        item(key = "intro", span = { GridItemSpan(maxLineSpan) }, contentType = "intro") {
                            Text(
                                text = "Watch links that haven't been matched to a title in our database yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fullBleed(Dimens.ScreenPadding)
                                    .onSizeChanged { introHeight = with(density) { it.height.toDp() } }
                                    .padding(start = 16.dp, end = 16.dp, top = 8.dp)
                            )
                        }
                        when {
                            uiState.isLoading -> stateItem(stateHeight) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            error != null -> stateItem(stateHeight) {
                                ErrorScreen(message = getErrorMessage(error), onRetry = viewModel::retry)
                            }
                            uiState.isEmpty -> stateItem(stateHeight) {
                                EmptyState(icon = Icons.Outlined.TravelExplore, title = "No unmatched titles right now.")
                            }
                            else -> {
                                items(uiState.items, key = { it.key }, contentType = { "unmatched" }) { item ->
                                    UnmatchedCard(item = item, onClick = { open = item })
                                }
                                // Only a failed next block: a failed refresh is the Snackbar's.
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

    open?.let { item ->
        UnmatchedSheet(item = item, onDismiss = { open = null })
    }
}

/**
 * Keeps the open sheet's entry, whole, across rotation and process death (spec §1.7): every field
 * by name, the cast as an ArrayList, so it fits in the saved state. A required field missing or of
 * another type restores as no sheet.
 */
internal val UnmatchedTitleSaver = mapSaver<UnmatchedTitle?>(
    save = { item ->
        if (item == null) emptyMap()
        else mapOf(
            "title" to item.title,
            "year" to item.year,
            "source" to item.source,
            "watchUrl" to item.watchUrl,
            "actors" to ArrayList(item.actors),
            "description" to item.description,
            "imageUrl" to item.imageUrl,
            "viewcost" to item.viewcost,
            "provider" to item.provider,
            "providerLogoUrl" to item.providerLogoUrl,
            "pageUrl" to item.pageUrl
        )
    },
    restore = restore@{ map ->
        UnmatchedTitle(
            title = map["title"] as? String ?: return@restore null,
            year = map["year"] as? String,
            source = map["source"] as? String ?: return@restore null,
            watchUrl = map["watchUrl"] as? String,
            actors = (map["actors"] as? List<*>)?.filterIsInstance<String>() ?: return@restore null,
            description = map["description"] as? String,
            imageUrl = map["imageUrl"] as? String,
            viewcost = map["viewcost"] as? String ?: return@restore null,
            provider = map["provider"] as? String ?: return@restore null,
            providerLogoUrl = map["providerLogoUrl"] as? String,
            pageUrl = map["pageUrl"] as? String ?: return@restore null
        )
    }
)

/**
 * An unmatched title: the provider's poster with the cost badge and the provider's logo, the
 * title and the year. One TalkBack item: “<title>, <year>, <cost words> on <provider>”.
 */
@Composable
private fun UnmatchedCard(item: UnmatchedTitle, onClick: () -> Unit) {
    val description = remember(item) { UnmatchedTitles.cardDescription(item) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(role = Role.Button, onClickLabel = "Show details", onClick = onClick)
            .semantics { contentDescription = description }
    ) {
        Box {
            PosterImage(
                url = item.imageUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
            )
            CostBadge(
                viewcost = item.viewcost,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
            )
            item.providerLogoUrl?.let { logo ->
                ProviderLogo(
                    url = logo,
                    size = 20.dp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                )
            }
        }
        Text(
            text = item.displayTitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 6.dp)
                .clearAndSetSemantics {}
        )
        Text(
            text = item.year.orEmpty(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                .clearAndSetSemantics {}
        )
    }
}

/** A provider's logo on a white circle (decorative: the text next to it names the provider). */
@Composable
private fun ProviderLogo(url: String, size: Dp, modifier: Modifier = Modifier) {
    PosterImage(
        url = url,
        contentScale = ContentScale.Fit,
        placeholderIcon = Icons.Outlined.LiveTv,
        tileColor = LogoTile,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
    )
}

/**
 * An unmatched title's details (spec F13.3): poster, title, year and cost, the provider, the
 * description and the cast, and “Watch on <provider>”, which opens the provider's page (only for
 * an https address; unmatched links don't go through the site's /watch/ redirect).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnmatchedSheet(item: UnmatchedTitle, onDismiss: () -> Unit) {
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            Row {
                // Decorative: the title is next to it.
                PosterImage(
                    url = item.imageUrl,
                    modifier = Modifier
                        .width(120.dp)
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.displayTitle,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(8.dp))
                    // One node that says the cost in words: the badge is silent (spec §1.5).
                    val yearAndCost = remember(item) { UnmatchedTitles.yearAndCost(item) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = yearAndCost }
                    ) {
                        item.year?.let { year ->
                            Text(
                                text = year,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        CostBadge(item.viewcost)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        item.providerLogoUrl?.let { logo ->
                            ProviderLogo(url = logo, size = 24.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = item.provider,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            item.description?.let { description ->
                Spacer(Modifier.height(16.dp))
                Text(text = description, style = MaterialTheme.typography.bodyMedium)
            }
            UnmatchedTitles.castLine(item)?.let { cast ->
                Spacer(Modifier.height(12.dp))
                Text(
                    text = cast,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item.watchUrl?.let { url ->
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { context.openExternal(url) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Watch on ${item.provider}")
                }
            }
        }
    }
}
