package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import com.watchwhatwhere.app.data.model.ArtistDetail
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.net.ConnectivityObserver
import com.watchwhatwhere.app.data.repository.NotAvailableReason
import com.watchwhatwhere.app.data.repository.Resource
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.data.repository.isNetworkError
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.TitleCarousel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ArtistUiState(
    val isLoading: Boolean = true,
    val artist: ArtistDetail? = null,
    val error: Throwable? = null,
    /** Hidden on the site or removed: show "not available" (error stays null). */
    val notAvailable: NotAvailableReason? = null,
    /** The page shown is the copy saved on this phone (epoch ms it was saved); null = fresh. */
    val savedAt: Long? = null,
    /** The fresh copy couldn't be loaded (offline when it is an IOException): the saved copy stays. */
    val refreshError: Throwable? = null
)

@HiltViewModel
class ArtistViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: TitleRepository,
    connectivity: ConnectivityObserver
) : ViewModel() {

    private val _uiState = MutableStateFlow(ArtistUiState())
    val uiState: StateFlow<ArtistUiState> = _uiState.asStateFlow()

    private var currentArtistId: Long? = null
    private var loadJob: Job? = null

    init {
        // The id comes from the navigation route: loaded once per screen, not on every Back.
        savedStateHandle.get<Long>(ARG_ARTIST_ID)?.takeIf { it > 0 }?.let { load(it) }
        // Back online: retry what failed because of the connection.
        viewModelScope.launch {
            connectivity.isOnline.drop(1).filter { it }.collect {
                val state = _uiState.value
                if (state.error?.isNetworkError() == true || state.refreshError?.isNetworkError() == true) retry()
            }
        }
    }

    /** Fallback when the route has no id (the screen passes the one it was given). */
    fun bind(artistId: Long) {
        if (currentArtistId == null && artistId > 0) load(artistId)
    }

    fun retry() {
        currentArtistId?.let { load(it, force = true) }
    }

    /** Load an artist: the saved copy at once, then the fresh one. A forced reload keeps the page shown. */
    private fun load(artistId: Long, force: Boolean = false) {
        val state = _uiState.value
        if (!force && artistId == currentArtistId &&
            (loadJob?.isActive == true || state.artist != null || state.notAvailable != null)
        ) return
        if (artistId != currentArtistId) _uiState.value = ArtistUiState(isLoading = true)
        currentArtistId = artistId
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            repository.artist(artistId).collect { result ->
                when (result) {
                    Resource.Loading -> _uiState.update { if (it.artist != null) it else ArtistUiState(isLoading = true) }
                    is Resource.Data -> _uiState.value = ArtistUiState(
                        isLoading = false,
                        artist = result.value,
                        savedAt = result.savedAt,
                        refreshError = result.refreshError
                    )
                    is Resource.NotAvailable -> _uiState.value = ArtistUiState(isLoading = false, notAvailable = result.reason)
                    is Resource.Failed -> _uiState.update {
                        if (it.artist != null) it.copy(isLoading = false, refreshError = result.error)
                        else ArtistUiState(isLoading = false, error = result.error)
                    }
                }
            }
        }
    }

    private companion object {
        const val ARG_ARTIST_ID = "artistId"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistScreen(
    artistId: Long,
    onTitleClick: (Long) -> Unit,
    onBackClick: () -> Unit,
    viewModel: ArtistViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(artistId) { viewModel.bind(artistId) }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag(TestTags.ARTIST_SCREEN),
        // Content keeps clear of side system bars and camera cutouts in landscape.
        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
        topBar = {
            TopAppBar(
                title = { Text(uiState.artist?.nama ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            val artist = uiState.artist
            val error = uiState.error
            when {
                uiState.notAvailable != null -> NotAvailableState(
                    title = "This person isn't available",
                    message = "Their page may have been removed from WatchWhatWhere.",
                    onBack = onBackClick
                )
                artist != null -> ArtistContent(
                    artist = artist,
                    savedAt = uiState.savedAt,
                    refreshError = uiState.refreshError,
                    onRetry = viewModel::retry,
                    onTitleClick = onTitleClick
                )
                error != null -> ErrorScreen(message = error.userMessage(), onRetry = viewModel::retry)
                else -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

@Composable
private fun ArtistContent(
    artist: ArtistDetail,
    savedAt: Long?,
    refreshError: Throwable?,
    onRetry: () -> Unit,
    onTitleClick: (Long) -> Unit
) {
    // Filmography rows, worked out once per page.
    val filmography: List<Pair<String, List<TitleItem>>> = remember(artist.princ) {
        artist.princ.orEmpty()
            .filter { it.data != null }
            .groupBy { it.category?.takeIf { c -> c.isNotBlank() } ?: "other" }
            .map { (category, credits) ->
                category.replace('_', ' ').replaceFirstChar { it.uppercase() } to
                    credits.mapNotNull { it.data }.distinctBy { it.id }.sortedByDescending { it.rating ?: 0.0 }
            }
            .filter { it.second.isNotEmpty() }
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        if (savedAt != null && refreshError != null) {
            item(key = "saved") {
                SavedCopyNotice(
                    savedAt = savedAt,
                    error = refreshError,
                    onRetry = onRetry,
                    modifier = Modifier.detailWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }

        item(key = "header") { ArtistHeader(artist) }

        artist.data?.biography?.takeIf { it.isNotBlank() }?.let { bio ->
            item(key = "bio") {
                var expanded by rememberSaveable { mutableStateOf(false) }
                Column(Modifier.detailWidth().padding(16.dp)) {
                    Text(
                        text = "Biography",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = bio,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (expanded) Int.MAX_VALUE else 5,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (bio.length > 300) {
                        TextButton(onClick = { expanded = !expanded }) {
                            Text(if (expanded) "Show less" else "Show more")
                        }
                    }
                }
            }
        }

        filmography.forEachIndexed { index, (category, titles) ->
            item(key = "films_$index") {
                TitleCarousel(
                    title = category,
                    items = titles,
                    onTitleClick = onTitleClick,
                    modifier = Modifier.detailWidth().padding(vertical = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun ArtistHeader(artist: ArtistDetail) {
    val data = artist.data
    Row(
        modifier = Modifier
            .detailWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        val photo = data?.profileUrl
        Box(
            modifier = Modifier
                .size(width = 120.dp, height = 160.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            if (photo != null) {
                AsyncImage(
                    model = rememberDetailImage(photo),
                    contentDescription = "Photo of ${artist.nama}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.Filled.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = artist.nama,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
            data?.knownForDepartment?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = "Known for: $it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            data?.birthday?.takeIf { it.isNotBlank() }?.let { birthday ->
                val deathday = data.deathday?.takeIf { it.isNotBlank() }
                Text(
                    text = if (deathday != null) "$birthday - $deathday" else "Born $birthday",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            data?.placeOfBirth?.takeIf { it.isNotBlank() }?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
