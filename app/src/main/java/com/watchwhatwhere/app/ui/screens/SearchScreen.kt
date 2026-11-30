package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.watchwhatwhere.app.data.model.ArtistSearchResult
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.SearchOutcome
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.TitleCard
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val isLoading: Boolean = false,
    /** Title results by type (movie, tvSeries, tvEpisode...), in the site's order: they open the title page. */
    val resultsByType: Map<String, List<TitleItem>> = emptyMap(),
    /** Artist results: they open the artist page (their ids are artist ids, not title ids). */
    val artists: List<ArtistSearchResult> = emptyList(),
    /** A search has finished for the results shown (so "no results" isn't shown before one). */
    val searched: Boolean = false,
    /** The query the results shown are for. */
    val searchedQuery: String = "",
    /** The site ran out of time and sent only part of the matches. */
    val incomplete: Boolean = false,
    /** Too many searches from this connection: "wait a minute and try again". */
    val rateLimited: Boolean = false,
    val error: Throwable? = null
) {
    val hasResults: Boolean get() = resultsByType.isNotEmpty() || artists.isNotEmpty()
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: TitleRepository,
    private val configRepository: MobileConfigRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState(query = savedStateHandle.get<String>(KEY_QUERY).orEmpty()))
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var typingJob: Job? = null

    init {
        // Coming back after Android closed the app in the background: show the same search again
        // (the site's answer is cached on the phone for a few minutes).
        val restored = _uiState.value.query.trim()
        if (restored.length >= MIN_CHARS) runSearch(restored)
    }

    /** Typing searches by itself after a short pause (the site allows 30 searches a minute). */
    fun onQueryChange(query: String) {
        _uiState.update { it.copy(query = query) }
        savedStateHandle[KEY_QUERY] = query
        typingJob?.cancel()
        val q = query.trim()
        when {
            q.isEmpty() -> {
                searchJob?.cancel()
                _uiState.value = SearchUiState(query = query)
            }
            q.length >= MIN_CHARS && q != _uiState.value.searchedQuery -> {
                typingJob = viewModelScope.launch {
                    delay(TYPING_PAUSE_MS)
                    runSearch(q)
                }
            }
        }
    }

    /** The keyboard's Search key or Retry: search now. */
    fun search() {
        typingJob?.cancel()
        val q = _uiState.value.query.trim()
        if (q.isNotEmpty()) runSearch(q)
    }

    fun clearQuery() {
        typingJob?.cancel()
        searchJob?.cancel()
        savedStateHandle[KEY_QUERY] = ""
        _uiState.value = SearchUiState()
    }

    /** A search for [query]; one still running for an older query is cancelled. */
    private fun runSearch(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null, rateLimited = false) }
            when (val outcome = repository.search(query)) {
                is SearchOutcome.Results -> _uiState.update {
                    it.copy(
                        isLoading = false,
                        resultsByType = outcome.titles.groupBy { title -> title.typa },
                        artists = outcome.artists,
                        searched = true,
                        searchedQuery = query,
                        incomplete = outcome.incomplete
                    )
                }
                SearchOutcome.RateLimited -> _uiState.update { it.copy(isLoading = false, rateLimited = true) }
                is SearchOutcome.Failed -> _uiState.update { it.copy(isLoading = false, error = outcome.error) }
            }
        }
    }

    /** "Movies", "TV Series"... for a type key (the configuration's labels, then built-in ones). */
    fun typeLabel(type: String): String {
        configRepository.config.value?.content?.types
            ?.firstOrNull { it.key == type && it.group == "titleType" }
            ?.label?.takeIf { it.isNotBlank() }
            ?.let { return it }
        return TypeLabels[type] ?: type.replaceFirstChar { it.uppercase() }
    }

    private companion object {
        const val KEY_QUERY = "query"
        const val MIN_CHARS = 2
        const val TYPING_PAUSE_MS = 600L
        val TypeLabels = mapOf(
            "movie" to "Movies",
            "tvSeries" to "TV Series",
            "tvMiniSeries" to "TV Mini Series",
            "tvMovie" to "TV Movies",
            "tvEpisode" to "Episodes",
            "tvSpecial" to "TV Specials",
            "tvShort" to "TV Shorts",
            "short" to "Shorts",
            "video" to "Videos",
            "videoGame" to "Video Games"
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onTitleClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit,
    onBackClick: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // Ready to type when the screen opens (not again when coming back from a result).
    var focusedOnce by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!focusedOnce && uiState.query.isEmpty()) {
            withFrameMillis { }     // the field is laid out by then
            try {
                focusRequester.requestFocus()
            } catch (e: IllegalStateException) {
                // Not attached (yet): the user can tap the field.
            }
        }
        focusedOnce = true
    }

    val submit = {
        keyboard?.hide()
        focusManager.clearFocus()
        viewModel.search()
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // Content keeps clear of side system bars and camera cutouts in landscape.
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            TopAppBar(
                title = { Text("Search") },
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .consumeWindowInsets(paddingValues)
                // Results stay above the keyboard.
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OutlinedTextField(
                value = uiState.query,
                onValueChange = viewModel::onQueryChange,
                modifier = Modifier
                    .detailWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .focusRequester(focusRequester)
                    .testTag(TestTags.SEARCH_FIELD),
                placeholder = { Text("Movies, TV shows, people...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (uiState.query.isNotEmpty()) {
                        IconButton(onClick = {
                            viewModel.clearQuery()
                            focusRequester.requestFocus()
                        }) {
                            Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
                singleLine = true
            )

            // A new search running over results already shown: a thin bar, the results stay.
            if (uiState.isLoading && uiState.hasResults) {
                LinearProgressIndicator(modifier = Modifier.detailWidth().padding(horizontal = 16.dp))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val error = uiState.error
                when {
                    uiState.rateLimited -> SearchMessage(
                        icon = Icons.Filled.HourglassEmpty,
                        text = "Too many searches from this connection. Please wait a minute and try again.",
                        actionLabel = "Try again",
                        onAction = submit
                    )
                    error != null && !uiState.hasResults -> ErrorScreen(message = error.userMessage(), onRetry = submit)
                    uiState.isLoading && !uiState.hasResults -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    uiState.searched && !uiState.hasResults -> SearchMessage(
                        icon = Icons.Filled.Search,
                        text = "No results for “${uiState.searchedQuery}”. Check the spelling or try other words."
                    )
                    uiState.hasResults -> SearchResults(
                        state = uiState,
                        typeLabel = viewModel::typeLabel,
                        onTitleClick = onTitleClick,
                        onArtistClick = onArtistClick
                    )
                    else -> SearchMessage(
                        icon = Icons.Filled.Search,
                        text = "Search for movies, TV shows and people."
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResults(
    state: SearchUiState,
    typeLabel: (String) -> String,
    onTitleClick: (Long) -> Unit,
    onArtistClick: (Long) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)
    ) {
        val error = state.error
        if (error != null) {
            item(key = "error") {
                SearchNotice("Couldn't search for “${state.query.trim()}”. ${error.userMessage()}")
            }
        }
        if (state.incomplete) {
            item(key = "incomplete") {
                SearchNotice("The search took too long, so some results may be missing. Try more specific words.")
            }
        }
        if (state.artists.isNotEmpty()) {
            item(key = "people") {
                ResultRow(title = "People") {
                    items(state.artists, key = { "a${it.id}" }) { artist ->
                        ArtistResult(artist = artist, onClick = { onArtistClick(artist.id) })
                    }
                }
            }
        }
        state.resultsByType.forEach { (type, titles) ->
            item(key = "type_$type") {
                ResultRow(title = typeLabel(type)) {
                    items(titles, key = { "t${it.id}" }) { title ->
                        Box(
                            modifier = Modifier
                                .width(130.dp)
                                .testTag(TestTags.SEARCH_RESULT_TITLE)
                        ) {
                            TitleCard(
                                title = title,
                                onClick = { onTitleClick(title.id) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A titled horizontal row of results. */
@Composable
private fun ResultRow(title: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    Column(Modifier.detailWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics { heading() }
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/** A person found by search: opens their artist page. */
@Composable
private fun ArtistResult(artist: ArtistSearchResult, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(TestTags.SEARCH_RESULT_ARTIST)
            .padding(4.dp)
    ) {
        val photo = artist.profileUrl
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (photo != null) {
                AsyncImage(
                    model = rememberDetailImage(photo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Filled.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = artist.name,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchNotice(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .detailWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp)
    )
}

@Composable
private fun SearchMessage(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(48.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAction, modifier = Modifier.testTag(TestTags.ERROR_RETRY)) { Text(actionLabel) }
        }
    }
}
