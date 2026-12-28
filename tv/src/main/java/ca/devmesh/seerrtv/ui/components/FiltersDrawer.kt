package ca.devmesh.seerrtv.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import ca.devmesh.seerrtv.BuildConfig
import android.util.Log
import java.util.Locale
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.stringResource
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.BrowseModels
import ca.devmesh.seerrtv.model.MediaType
import ca.devmesh.seerrtv.util.SafeKeyEventHandler
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.ui.KeyUtils
import ca.devmesh.seerrtv.viewmodel.MediaDiscoveryViewModel
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*

/**
 * Helper function to handle vertical navigation key events
 * Returns true if the event was handled, false otherwise
 */
internal fun handleVerticalNavigation(
    keyEvent: KeyEvent,
    selectedIndex: Int,
    maxIndex: Int,
    onIndexChange: (Int) -> Unit,
    onEnter: ((Int) -> Unit)? = null,
    onBack: (() -> Unit)? = null
): Boolean {
    return when {
        keyEvent.key == Key.DirectionUp && keyEvent.type == KeyEventType.KeyDown -> {
            if (selectedIndex > 0) {
                onIndexChange(selectedIndex - 1)
            }
            true
        }
        keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown -> {
            if (selectedIndex < maxIndex) {
                onIndexChange(selectedIndex + 1)
            }
            true
        }
        KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
            onEnter?.invoke(selectedIndex)
            onEnter != null
        }
        keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown -> {
            onBack?.invoke()
            onBack != null
        }
        else -> false
    }
}

/**
 * Filter screen navigation states
 */
sealed class FilterScreen {
    object Categories : FilterScreen()
    object ReleaseDate : FilterScreen()
    object FirstAirDate : FilterScreen()
    object Genres : FilterScreen()
    object Keywords : FilterScreen()
    object ExcludeKeywords : FilterScreen()
    object Language : FilterScreen()
    object ContentRating : FilterScreen()
    object Runtime : FilterScreen()
    object UserScore : FilterScreen()
    object VoteCount : FilterScreen()
    object Studios : FilterScreen()
    object Networks : FilterScreen()
    object StreamingServices : FilterScreen()
    object Region : FilterScreen()
}

/**
 * Slide-in filters drawer panel from the left.
 * Contains all filter sections with D-pad navigation matching RequestModal style.
 */
@Composable
fun FiltersDrawer(
    modifier: Modifier = Modifier,
    isVisible: Boolean,
    viewModel: MediaDiscoveryViewModel,
    filters: BrowseModels.MediaFilters,
    onFiltersChange: (BrowseModels.MediaFilters) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    onScreenChange: (FilterScreen) -> Unit = {}
) {
    val context = LocalContext.current
    
    LaunchedEffect(isVisible, filters.mediaType) {
        if (isVisible) {
            viewModel.loadFilterOptions()
            viewModel.loadGenres(filters.mediaType)
            // Studios (movies) use the search flow (searchStudios); only the TV network
            // picker shows a preloaded list.
            if (filters.mediaType == MediaType.TV) {
                viewModel.loadNetworks()
            }
            // Load watch providers for default region or current watchRegion
            val defaultRegion = SharedPreferencesUtil.getDefaultStreamingRegion(context)
            val region = filters.watchRegion ?: defaultRegion
            viewModel.loadWatchProviders(filters.mediaType, region)
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = slideInHorizontally(initialOffsetX = { -it }),
        exit = slideOutHorizontally(targetOffsetX = { -it }),
        modifier = modifier
    ) {
        FiltersDrawerContent(
            viewModel = viewModel,
            filters = filters,
            onFiltersChange = onFiltersChange,
            onClearAll = onClearAll,
            onDismiss = onDismiss,
            onScreenChange = onScreenChange
        )
    }
}

/**
 * Main content of the filters drawer matching RequestModal style
 */
@Composable
private fun FiltersDrawerContent(
    viewModel: MediaDiscoveryViewModel,
    filters: BrowseModels.MediaFilters,
    onFiltersChange: (BrowseModels.MediaFilters) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
    onScreenChange: (FilterScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    // Derive from filters so drawer always reflects current state (fixes "Filters (1)" but no indicator/clear)
    val activeFilterCount = filters.activeCount()
    var selectedIndex by remember { mutableIntStateOf(0) }
    var currentScreen by remember { mutableStateOf<FilterScreen>(FilterScreen.Categories) }
    
    // Focus management
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()

    // Get filter sections for navigation
    val filterSections = getFilterSections(filters.mediaType)
    
    // Notify parent of screen changes
    LaunchedEffect(currentScreen) {
        if (BuildConfig.DEBUG) {
            Log.d("FiltersDrawer", "📞 Calling onScreenChange with: $currentScreen")
        }
        onScreenChange(currentScreen)
    }
    
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    
    // Restore focus when returning to Categories
    LaunchedEffect(currentScreen) {
        if (currentScreen == FilterScreen.Categories) {
            focusRequester.requestFocus()
        }
    }
    
    // When a sub-screen handles Back (key event), it sets currentScreen = Categories. The same
    // Back press can also trigger BackHandler, which would then see Categories and call onDismiss().
    // Guard: don't dismiss if we just transitioned from a sub-screen (within ~400ms).
    var lastBackFromSubscreenTime by remember { mutableLongStateOf(0L) }
    val subscreenBackGuardMs = 400L
    
    // Shared back action so both BackHandler and onKeyEvent use the same logic (avoids double-handling / stuck back)
    val performBackAction: () -> Unit = {
        when (currentScreen) {
            FilterScreen.Categories -> {
                val now = System.currentTimeMillis()
                if (now - lastBackFromSubscreenTime >= subscreenBackGuardMs) {
                    if (BuildConfig.DEBUG) {
                        Log.d("FiltersDrawer", "🔙 Back: Dismissing drawer from Categories")
                    }
                    focusManager.clearFocus(force = true)
                    onDismiss()
                } else if (BuildConfig.DEBUG) {
                    Log.d("FiltersDrawer", "🔙 Back: Ignoring dismiss - just returned from sub-screen")
                }
            }
            else -> {
                if (BuildConfig.DEBUG) {
                    Log.d("FiltersDrawer", "🔙 Back: Returning to Categories from $currentScreen")
                }
                currentScreen = FilterScreen.Categories
                selectedIndex = 0
            }
        }
    }
    
    // Debounce back to avoid double delivery on fast devices (e.g. Shield)
    var lastBackPressTime by remember { mutableLongStateOf(0L) }
    val backPressDebounceMs = 300L
    
    // Handle system Back for the drawer (e.g. from BackPressedDispatcher).
    // - From sub-screens: Back returns to Categories
    // - From Categories: Back closes the drawer via onDismiss()
    BackHandler(enabled = true) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastBackPressTime > backPressDebounceMs) {
            lastBackPressTime = currentTime
            if (BuildConfig.DEBUG) {
                Log.d("FiltersDrawer", "🔙 BackHandler: Handling back, currentScreen: $currentScreen")
            }
            performBackAction()
        } else if (BuildConfig.DEBUG) {
            Log.d("FiltersDrawer", "🔙 BackHandler: Debounced - ignoring rapid back")
        }
    }
    
    // Auto-scroll to selected item - improved to handle all items including buttons
    LaunchedEffect(selectedIndex, currentScreen, activeFilterCount) {
        if (selectedIndex >= 0 && currentScreen == FilterScreen.Categories) {
            val hasClearAllButton = activeFilterCount > 0
            val clearAllOffset = if (hasClearAllButton) 1 else 0
            val totalItems = filterSections.size + clearAllOffset + 1 // +1 for Back button
            
            // Get visible items info if available
            val layoutInfo = listState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isNotEmpty()) {
                val firstVisible = listState.firstVisibleItemIndex
                val lastVisible = firstVisible + layoutInfo.visibleItemsInfo.size - 1
                
                when {
                    // If selected item is above visible area, scroll up
                    selectedIndex < firstVisible -> {
                        listState.animateScrollToItem(selectedIndex)
                    }
                    // If selected item is below visible area, scroll down
                    selectedIndex > lastVisible -> {
                        listState.animateScrollToItem(selectedIndex)
                    }
                    // If at the bottom (Back button), ensure it's visible
                    selectedIndex >= totalItems - 1 -> {
                        // Scroll to show the Back button at the bottom
                        val targetIndex = (totalItems - 1).coerceAtLeast(0)
                        listState.animateScrollToItem(targetIndex)
                    }
                }
            } else {
                // Fallback: just scroll to the selected index if layout info not available
                if (selectedIndex < totalItems) {
                    listState.animateScrollToItem(selectedIndex)
                }
            }
        }
    }
    
    Box(
        modifier = modifier
            .width(332.dp)
            .fillMaxHeight()
            .background(Color(0xFF121827))
            .zIndex(1f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = SCREEN_MARGIN, end = 16.dp, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { _ ->
                    // Don't intercept Back - let BackHandler handle it (same approach as SortMenu)
                    // This prevents race conditions with DpadController re-registration
                    false
                }
                .onKeyEvent { keyEvent ->
                    return@onKeyEvent SafeKeyEventHandler.handleKeyEventWithContext(
                        keyEvent = keyEvent,
                        context = "FiltersDrawer"
                    ) { keyEvent ->
                        when {
                            // Consume Back here so it never propagates to parent/DpadController (fixes "stuck" back on fast devices)
                            keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown -> {
                                val now = System.currentTimeMillis()
                                if (now - lastBackPressTime > backPressDebounceMs) {
                                    lastBackPressTime = now
                                    if (BuildConfig.DEBUG) {
                                        Log.d("FiltersDrawer", "🔙 onKeyEvent: Consuming Back, currentScreen: $currentScreen")
                                    }
                                    performBackAction()
                                }
                                true
                            }
                            keyEvent.key == Key.DirectionUp && keyEvent.type == KeyEventType.KeyDown -> {
                                if (selectedIndex > 0) {
                                    selectedIndex--
                                    if (BuildConfig.DEBUG) {
                                        Log.d("FiltersDrawer", "⬆️ Up pressed, selectedIndex: $selectedIndex")
                                    }
                                }
                                true
                            }
                            keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown -> {
                                // Calculate max index dynamically
                                val hasClearAllButton = activeFilterCount > 0
                                val clearAllOffset = if (hasClearAllButton) 1 else 0
                                val maxIndex = filterSections.size + clearAllOffset // Back button is the last item
                                if (selectedIndex < maxIndex) {
                                    selectedIndex++
                                    if (BuildConfig.DEBUG) {
                                        Log.d("FiltersDrawer", "⬇️ Down pressed, selectedIndex: $selectedIndex (max: $maxIndex)")
                                    }
                                }
                                true
                            }
                            (KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) || keyEvent.key == Key.DirectionRight) && keyEvent.type == KeyEventType.KeyDown -> {
                                if (BuildConfig.DEBUG) {
                                    Log.d("FiltersDrawer", "✅ Enter pressed, selectedIndex: $selectedIndex")
                                }
                                // Handle filter section selection based on current screen
                                when (currentScreen) {
                                    FilterScreen.Categories -> {
                                        val hasClearAllButton = activeFilterCount > 0
                                        val clearAllOffset = if (hasClearAllButton) 1 else 0
                                        
                                        when {
                                            hasClearAllButton && selectedIndex == 0 -> {
                                                // Clear All button selected
                                                if (BuildConfig.DEBUG) {
                                                    Log.d("FiltersDrawer", "🗑️ Clear All Filters activated")
                                                }
                                                onClearAll()
                                            }
                                            selectedIndex < filterSections.size + clearAllOffset -> {
                                                // Filter section selected
                                                val filterIndex = selectedIndex - clearAllOffset
                                                val selectedFilter = getFilterTypeFromIndex(filterIndex, filters.mediaType)
                                                currentScreen = selectedFilter
                                                selectedIndex = 0 // Reset to first item in sub-screen
                                                if (BuildConfig.DEBUG) {
                                                    Log.d("FiltersDrawer", "🎯 Navigating to filter: $selectedFilter")
                                                }
                                            }
                                            selectedIndex == filterSections.size + clearAllOffset -> {
                                                // Back button selected (same as pressing remote back button)
                                                if (BuildConfig.DEBUG) {
                                                    Log.d("FiltersDrawer", "🔙 Back button activated")
                                                }
                                                // Clear focus before dismissing to ensure proper focus return
                                                focusManager.clearFocus(force = true)
                                                onDismiss()
                                            }
                                        }
                                    }
                                    else -> {
                                        // Sub-screens handle their own filter logic internally
                                        // No action needed here
                                    }
                                }
                                true
                            }
                            else -> false
                        }
                    }
                }
        ) {
            // Render content based on current screen
            when (currentScreen) {
                FilterScreen.Categories -> {
                    RenderCategoriesScreen(
                        filters = filters,
                        activeFilterCount = activeFilterCount,
                        selectedIndex = selectedIndex,
                        listState = listState,
                        filterSections = filterSections
                    )
                }
                else -> {
                    RenderFilterSubScreen(
                        currentScreen = currentScreen,
                        viewModel = viewModel,
                        filters = filters,
                        onFiltersChange = onFiltersChange,
                        onBackToCategories = {
                            lastBackFromSubscreenTime = System.currentTimeMillis()
                            currentScreen = FilterScreen.Categories
                            selectedIndex = 0
                        }
                    )
                }
            }
        }
    }
}

/**
 * Render the main categories screen
 */
@Composable
private fun RenderCategoriesScreen(
    filters: BrowseModels.MediaFilters,
    activeFilterCount: Int,
    selectedIndex: Int,
    listState: LazyListState,
    filterSections: List<String>,
) {
    // Header
    Text(
        text = stringResource(R.string.filter_title),
        style = MaterialTheme.typography.headlineSmall,
        color = Color.White
    )
    if (activeFilterCount > 0) {
        Text(
            text = "$activeFilterCount Active",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium
        )
    }
    Spacer(modifier = Modifier.height(12.dp))
    
    // Determine if Clear All button should be shown
    val hasClearAllButton = activeFilterCount > 0
    val clearAllOffset = if (hasClearAllButton) 1 else 0
    
    // Filter sections list with buttons included
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth()
    ) {
        // Add Clear All Filters button at the top when filters are active
        if (hasClearAllButton) {
            item {
                FilterMenuItem(
                    title = stringResource(R.string.filter_clearAll),
                    isFocused = selectedIndex == 0
                )
            }
        }
        
        // Filter sections
        items(filterSections) { sectionTitle ->
            val sectionIndex = filterSections.indexOf(sectionTitle)
            val isActive = isFilterActive(sectionTitle, filters)
            val selectionCount = getFilterScreenFromTitle(sectionTitle)?.let { selectionCount(it, filters) }
            FilterMenuItemWithIndicator(
                title = sectionTitle,
                isFocused = sectionIndex + clearAllOffset == selectedIndex,
                isActive = isActive,
                count = selectionCount
            )
        }
        
        // Spacer before button
        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
        
        // Close button - normal size, left-aligned (same style as SortMenu)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Start
            ) {
                ActionButton(
                    text = stringResource(R.string.filter_close),
                    isFocused = selectedIndex == filterSections.size + clearAllOffset,
                    backgroundColor = Color.Gray,
                    fillMaxWidth = false
                )
            }
        }
    }
}

/**
 * Render individual filter sub-screens
 */
@Composable
private fun RenderFilterSubScreen(
    currentScreen: FilterScreen,
    viewModel: MediaDiscoveryViewModel,
    filters: BrowseModels.MediaFilters,
    onFiltersChange: (BrowseModels.MediaFilters) -> Unit,
    onBackToCategories: () -> Unit
) {
    // Header with back navigation
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "← ${getFilterTitle(currentScreen)}",
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White
        )
    }
    Spacer(modifier = Modifier.height(24.dp))
    
    // Filter-specific content
    when (currentScreen) {
        FilterScreen.ReleaseDate -> {
            ReleaseDateFilterContent(
                filters = filters,
                onFiltersChange = onFiltersChange,
                onBack = onBackToCategories
            )
        }
        FilterScreen.FirstAirDate -> {
            // First Air Date uses same UI as Release Date but for series
            ReleaseDateFilterContent(
                filters = filters,
                onFiltersChange = onFiltersChange,
                onBack = onBackToCategories
            )
        }
        FilterScreen.Genres -> {
            val genres by viewModel.availableGenres.collectAsState()
            FilterMultiListSelection(
                items = genres,
                selectedItems = genres.filter { filters.genres.contains(it.id) },
                itemLabel = { it.name },
                onItemsSelected = { selectedGenres ->
                    onFiltersChange(filters.copy(genres = selectedGenres.map { it.id }))
                },
                onBack = onBackToCategories
            )
        }
        FilterScreen.Keywords -> {
            KeywordFilterScreen(
                viewModel = viewModel,
                selectedIds = filters.keywords,
                accentColor = Color(0xFF4CAF50),
                onSelectionChange = { ids ->
                    // A keyword can't be both required and excluded
                    onFiltersChange(filters.copy(keywords = ids, excludeKeywords = filters.excludeKeywords - ids.toSet()))
                },
                onBack = onBackToCategories
            )
        }
        FilterScreen.ExcludeKeywords -> {
            KeywordFilterScreen(
                viewModel = viewModel,
                selectedIds = filters.excludeKeywords,
                accentColor = Color(0xFFE57373),
                onSelectionChange = { ids ->
                    onFiltersChange(filters.copy(excludeKeywords = ids, keywords = filters.keywords - ids.toSet()))
                },
                onBack = onBackToCategories
            )
        }
        FilterScreen.Language -> {
            val results by viewModel.languageSearchResults.collectAsState()
            val allLanguages by viewModel.availableLanguages.collectAsState()
            val currentLabel = allLanguages.find { it.iso_639_1 == filters.originalLanguage }?.english_name
            FilterSearchSelectionSingle(
                searchResults = results,
                selectedItemId = filters.originalLanguage,
                currentSelectionLabel = currentLabel,
                itemId = { it.iso_639_1 },
                itemLabel = { it.english_name },
                onSearch = { query -> viewModel.searchLanguages(query) },
                searchPlaceholder = "Search languages...",
                onItemSelected = { language ->
                    val newLang = if (filters.originalLanguage == language.iso_639_1) null else language.iso_639_1
                    onFiltersChange(filters.copy(originalLanguage = newLang))
                },
                onClearSelection = { onFiltersChange(filters.copy(originalLanguage = null)) },
                onClearSearch = { viewModel.clearLanguageSearch() },
                onBack = onBackToCategories
            )
        }
        FilterScreen.ContentRating -> {
            val ratings by viewModel.contentRatings.collectAsState()
            // Multi-select for content ratings
            FilterMultiListSelection(
                items = ratings,
                selectedItems = ratings.filter { filters.contentRatings.contains(it.certification) },
                itemLabel = { "${it.certification} - ${it.meaning}" },
                onItemsSelected = { selectedRatings ->
                    onFiltersChange(filters.copy(contentRatings = selectedRatings.map { it.certification }))
                },
                onBack = onBackToCategories
            )
        }
        FilterScreen.Runtime -> {
            FilterRangeSelection(
                minValue = 0f,
                maxValue = 400f,
                currentMin = filters.runtimeMin?.toFloat(),
                currentMax = filters.runtimeMax?.toFloat(),
                step = 10f,
                onRangeChanged = { min, max ->
                    onFiltersChange(filters.copy(runtimeMin = min?.toInt(), runtimeMax = max?.toInt()))
                },
                onClear = {
                    onFiltersChange(filters.copy(runtimeMin = null, runtimeMax = null))
                },
                onBack = onBackToCategories
            )
        }
        FilterScreen.UserScore -> {
            FilterRangeSelection(
                minValue = 0f,
                maxValue = 10f,
                currentMin = filters.userScoreMin,
                currentMax = filters.userScoreMax,
                step = 0.5f,
                valueFormatter = { String.format(Locale.US, "%.1f", it) },
                onRangeChanged = { min, max ->
                    onFiltersChange(filters.copy(userScoreMin = min, userScoreMax = max))
                },
                onClear = {
                    onFiltersChange(filters.copy(userScoreMin = null, userScoreMax = null))
                },
                onBack = onBackToCategories
            )
        }
        FilterScreen.VoteCount -> {
            FilterRangeSelection(
                minValue = 0f,
                maxValue = 10000f,
                currentMin = filters.voteCountMin?.toFloat(),
                currentMax = filters.voteCountMax?.toFloat(),
                step = 100f,
                onRangeChanged = { min, max ->
                    onFiltersChange(filters.copy(voteCountMin = min?.toInt(), voteCountMax = max?.toInt()))
                },
                onClear = {
                    onFiltersChange(filters.copy(voteCountMin = null, voteCountMax = null))
                },
                onBack = onBackToCategories
            )
        }
        FilterScreen.Studios -> {
            val searchResults by viewModel.studioSearchResults.collectAsState()
            val selectedStudioName by viewModel.selectedStudioName.collectAsState()
            
            FilterSearchSelectionSingle(
                searchResults = searchResults,
                selectedItemId = filters.studio,
                currentSelectionLabel = selectedStudioName,
                itemId = { it.id },
                itemLabel = { it.name },
                onSearch = { query -> viewModel.searchStudios(query) },
                searchPlaceholder = "Search studios...",
                onItemSelected = { studio ->
                    // Single selection: set or clear
                    val newStudio = if (filters.studio == studio.id) {
                        viewModel.clearSelectedStudio()
                        null // Deselect if already selected
                    } else {
                        viewModel.setSelectedStudioName(studio.name)
                        studio.id // Set new selection
                    }
                    onFiltersChange(filters.copy(studio = newStudio))
                },
                onClearSelection = {
                    viewModel.clearSelectedStudio()
                    onFiltersChange(filters.copy(studio = null))
                },
                onClearSearch = { viewModel.clearStudioSearch() },
                onBack = onBackToCategories
            )
        }
        FilterScreen.Networks -> {
            val networks by viewModel.availableNetworks.collectAsState()
            FilterMultiListSelection(
                items = networks,
                selectedItems = networks.filter { filters.networks.contains(it.id) },
                itemLabel = { it.name },
                onItemsSelected = { selectedNetworks ->
                    onFiltersChange(filters.copy(networks = selectedNetworks.map { it.id }))
                },
                onBack = onBackToCategories
            )
        }
        FilterScreen.StreamingServices -> {
            StreamingServicesFilterContent(
                viewModel = viewModel,
                filters = filters,
                onFiltersChange = onFiltersChange,
                onBack = onBackToCategories
            )
        }
        FilterScreen.Region -> {
            val regions by viewModel.availableRegions.collectAsState()
            FilterListSelection(
                items = regions,
                selectedItem = regions.find { it.iso_3166_1 == filters.region },
                itemLabel = { it.english_name },
                onItemSelected = { region ->
                    onFiltersChange(filters.copy(region = region.iso_3166_1))
                },
                onClear = {
                    onFiltersChange(filters.copy(region = null))
                },
                onBack = onBackToCategories
            )
        }
        else -> {
            Text("Unknown Filter - ${stringResource(R.string.filter_comingSoon)}", color = Color.White)
        }
    }
}
