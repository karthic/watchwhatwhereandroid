package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.Provider
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.PosterImage
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.LogoTile
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import com.watchwhatwhere.app.ui.theme.StarGold
import dagger.hilt.android.lifecycle.HiltViewModel
import java.text.Normalizer
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProviderWithPref(
    val provider: Provider,
    val status: String? = null // null = default, "prio", "hide"
)

/** The cost group of a service ("other" when it has none). */
private fun Provider.costKey(): String = viewcost?.takeIf { it.isNotBlank() } ?: "other"

data class ProviderPrefsUiState(
    val isLoading: Boolean = true,
    val providers: List<ProviderWithPref> = emptyList(),
    val selectedCost: String = "free",
    val error: Throwable? = null,
    /** Services whose change is being saved: their buttons wait until the site answers. */
    val saving: Set<String> = emptySet()
) {
    val costCounts: Map<String, Int>
        get() = providers.groupingBy { it.provider.costKey() }.eachCount()

    /** The cost groups to offer, in the usual order, then any others, "other" last. */
    val costs: List<String>
        get() {
            val present = costCounts.keys
            val known = CostOrder.filter { it != "other" && it in present }
            val unknown = present.filter { it !in CostOrder }.sorted()
            return known + unknown + listOfNotNull("other".takeIf { it in present })
        }

    val filteredProviders: List<ProviderWithPref>
        get() = providers
            .filter { it.provider.costKey() == selectedCost }
            .sortedWith(ScreenOrder)

    /**
     * The services matching a search, from every cost group: the groups in the chips' order, each
     * in the screen's usual order. Empty for a blank [query] (the cost chips apply then).
     */
    fun searchResults(query: String): List<ProviderWithPref> {
        if (!ProviderSearch.isActive(query)) return emptyList()
        val groupRank = costs.withIndex().associate { (index, cost) -> cost to index }
        return providers
            .filter { ProviderSearch.matches(it.provider, query) }
            .sortedWith(compareBy<ProviderWithPref> { groupRank[it.provider.costKey()] ?: Int.MAX_VALUE }.then(ScreenOrder))
    }

    private companion object {
        /** Priority services first, hidden ones last, then by name. */
        val ScreenOrder: Comparator<ProviderWithPref> = compareBy<ProviderWithPref> {
            when (it.status) {
                "prio" -> 0
                "hide" -> 2
                else -> 1
            }
        }.thenBy { it.provider.displayName.lowercase() }
    }
}

/**
 * The "Search providers" filter (spec F8): a service matches when its name or its source id
 * contains the query, ignoring case and accents ("Telé" finds "Tele 5", "plex" finds
 * "plexfree").
 */
object ProviderSearch {
    private val COMBINING_MARKS = Regex("\\p{Mn}+")

    /** A query that filters (anything but spaces). */
    fun isActive(query: String): Boolean = query.isNotBlank()

    fun matches(provider: Provider, query: String): Boolean {
        val q = fold(query.trim())
        if (q.isEmpty()) return true
        return fold(provider.displayName).contains(q) || fold(provider.source).contains(q)
    }

    /** Lower case (locale-independent) without accents. */
    private fun fold(text: String): String =
        COMBINING_MARKS.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase(Locale.ROOT)
}

@HiltViewModel
class ProviderPrefsViewModel @Inject constructor(
    private val repository: TitleRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProviderPrefsUiState())
    val uiState: StateFlow<ProviderPrefsUiState> = _uiState.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    /** A one-off message (a change the site refused, with its reason). */
    val message: StateFlow<String?> = _message.asStateFlow()

    private var loadJob: Job? = null

    init {
        reload()
    }

    fun messageShown() {
        _message.value = null
    }

    /** Load the services and the user's preferences (also the error screen's Try Again). */
    fun reload() {
        if (loadJob?.isActive == true) return
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            repository.getProviders()
                .onSuccess { providers ->
                    val fresh = repository.getProviderPrefs()
                    val prefsMap = fresh.getOrNull()
                        ?: (authRepository.authState.value as? AuthState.Authenticated)
                            ?.user?.providerPrefs?.associate { it.source to it.status }
                        ?: emptyMap()
                    fresh.exceptionOrNull()?.let {
                        _message.value = "Couldn't load your saved preferences. ${it.userMessage()}"
                    }

                    val merged = providers.distinctBy { it.source }.map { provider ->
                        ProviderWithPref(provider = provider, status = prefsMap[provider.source])
                    }
                    _uiState.update { state ->
                        val costs = merged.map { it.provider.costKey() }.toSet()
                        state.copy(
                            isLoading = false,
                            providers = merged,
                            error = null,
                            selectedCost = if (state.selectedCost in costs) state.selectedCost
                                else CostOrder.firstOrNull { it in costs } ?: costs.firstOrNull() ?: state.selectedCost
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update { it.copy(isLoading = false, error = e) }
                }
        }
    }

    fun selectCost(cost: String) {
        _uiState.update { it.copy(selectedCost = cost) }
    }

    /** Star: default -> priority, priority or hidden -> default. */
    fun togglePref(source: String, currentStatus: String?) {
        change(source, currentStatus, if (currentStatus == null) "prio" else null)
    }

    /** Hide: default or priority -> hidden, hidden -> default. */
    fun toggleHide(source: String, currentStatus: String?) {
        change(source, currentStatus, if (currentStatus == "hide") null else "hide")
    }

    /**
     * Show the change at once, save it, and put it back with the site's reason when it fails
     * (e.g. "Invalid source": the site refuses some long service ids).
     */
    private fun change(source: String, previous: String?, next: String?) {
        if (source in _uiState.value.saving) return
        updateLocal(source, next)
        _uiState.update { it.copy(saving = it.saving + source) }
        viewModelScope.launch {
            val result = if (next == null) repository.deleteProviderPref(source)
                else repository.setProviderPref(source, next)
            result.onFailure { e ->
                updateLocal(source, previous)
                val name = _uiState.value.providers.firstOrNull { it.provider.source == source }
                    ?.provider?.displayName ?: source
                _message.value = "Couldn't save $name. ${e.userMessage()}"
            }
            _uiState.update { it.copy(saving = it.saving - source) }
        }
    }

    private fun updateLocal(source: String, newStatus: String?) {
        _uiState.update { state ->
            state.copy(
                providers = state.providers.map {
                    if (it.provider.source == source) it.copy(status = newStatus) else it
                }
            )
        }
    }
}

val CostLabels = mapOf(
    "free" to "Free",
    "sub" to "Subscription",
    "plus" to "Add-on",
    "buy" to "Buy",
    "rent" to "Rent",
    "other" to "Other"
)

val CostOrder = listOf("free", "sub", "plus", "buy", "rent", "other")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderPrefsScreen(
    onBackClick: () -> Unit,
    viewModel: ProviderPrefsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    // The search survives rotation and the app being closed by the system.
    var query by rememberSaveable { mutableStateOf("") }
    val searching = ProviderSearch.isActive(query)
    val shown = if (searching) uiState.searchResults(query) else uiState.filteredProviders

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.message.filterNotNull().collectLatest { text ->
            viewModel.messageShown()
            snackbarHostState.showSnackbar(text)
        }
    }

    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Provider Preferences") },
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
                        message = getErrorMessage(uiState.error),
                        onRetry = { viewModel.reload() }
                    )
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(128.dp),
                        contentPadding = PaddingValues(horizontal = Dimens.ScreenPadding, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item(key = "intro", span = { GridItemSpan(maxLineSpan) }, contentType = "intro") {
                            Column {
                                Text(
                                    text = "Star the services you use so they're listed first on title pages. " +
                                        "Hide the ones you don't want to see.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                                ProviderSearchField(query = query, onQueryChange = { query = it })
                                // While searching, every cost group is searched: no cost chips.
                                if (!searching) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        uiState.costs.forEach { cost ->
                                            FilterChip(
                                                selected = uiState.selectedCost == cost,
                                                onClick = { viewModel.selectCost(cost) },
                                                label = {
                                                    Text(
                                                        "${CostLabels[cost] ?: cost.replaceFirstChar { it.uppercase() }} (${uiState.costCounts[cost] ?: 0})",
                                                        maxLines = 1
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (searching && shown.isEmpty()) {
                            item(key = "no_match", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                                Text(
                                    text = "No providers match your search.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 32.dp)
                                        .semantics { liveRegion = LiveRegionMode.Polite }
                                )
                            }
                        }

                        items(
                            shown,
                            key = { it.provider.source },
                            contentType = { "provider" }
                        ) { item ->
                            ProviderCard(
                                item = item,
                                saving = item.provider.source in uiState.saving,
                                onTogglePrio = { viewModel.togglePref(item.provider.source, item.status) },
                                onToggleHide = { viewModel.toggleHide(item.provider.source, item.status) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * "Search providers": a single-line field with a search icon; the keyboard's Search key closes
 * the keyboard, and "Clear search" empties it.
 */
@Composable
private fun ProviderSearchField(query: String, onQueryChange: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        placeholder = { Text("Search providers") },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                }
            }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .semantics { contentDescription = "Search providers" }
    )
}

@Composable
private fun ProviderCard(
    item: ProviderWithPref,
    saving: Boolean,
    onTogglePrio: () -> Unit,
    onToggleHide: () -> Unit
) {
    val isPrio = item.status == "prio"
    val isHidden = item.status == "hide"
    val name = item.provider.displayName
    val borderColor = when {
        isPrio -> StarGold
        isHidden -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                stateDescription = when {
                    isPrio -> "Priority"
                    isHidden -> "Hidden"
                    else -> "Default"
                }
            },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = BorderStroke(
            width = if (isPrio) 2.dp else 1.dp,
            color = borderColor
        )
    ) {
        Column(
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 10.dp, bottom = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            PosterImage(
                url = item.provider.logoUrl,
                contentScale = ContentScale.Fit,
                placeholderIcon = Icons.Outlined.LiveTv,
                tileColor = LogoTile,
                modifier = Modifier
                    .size(56.dp)
                    .alpha(if (isHidden) 0.5f else 1f)
                    .clip(RoundedCornerShape(10.dp))
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                color = if (isHidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconToggleButton(
                    checked = isPrio,
                    onCheckedChange = { onTogglePrio() },
                    enabled = !saving
                ) {
                    Icon(
                        imageVector = if (isPrio) Icons.Filled.Star else Icons.Outlined.StarOutline,
                        contentDescription = "Priority: $name",
                        tint = if (isPrio) StarGold else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (saving) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    }
                }

                IconToggleButton(
                    checked = isHidden,
                    onCheckedChange = { onToggleHide() },
                    enabled = !saving
                ) {
                    Icon(
                        imageVector = if (isHidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = "Hide: $name",
                        tint = if (isHidden) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
