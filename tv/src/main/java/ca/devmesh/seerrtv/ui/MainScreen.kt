package ca.devmesh.seerrtv.ui

import android.app.Activity
import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavController
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.model.Media
import ca.devmesh.seerrtv.model.Request
import ca.devmesh.seerrtv.navigation.NavigationManager
import ca.devmesh.seerrtv.navigation.rememberNavigationManager
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.ui.components.RefreshStrip
import ca.devmesh.seerrtv.ui.components.AuthenticationErrorHandler
import ca.devmesh.seerrtv.ui.position.ScrollPositionManager
import ca.devmesh.seerrtv.util.CommonUtil
import ca.devmesh.seerrtv.util.Permission
import ca.devmesh.seerrtv.util.TvAppInfo
import ca.devmesh.seerrtv.util.loadInstalledTvAppsWithSavedOrder
import ca.devmesh.seerrtv.util.saveAppRowOrder
import ca.devmesh.seerrtv.ui.focus.AppFocusManager
import ca.devmesh.seerrtv.ui.focus.AppFocusState
import ca.devmesh.seerrtv.ui.focus.TopBarFocus
import ca.devmesh.seerrtv.ui.focus.rememberStableDpadConfig
import ca.devmesh.seerrtv.ui.focus.DpadController
import ca.devmesh.seerrtv.ui.focus.createMainScreenDpadConfig
import ca.devmesh.seerrtv.viewmodel.ActiveRow
import ca.devmesh.seerrtv.viewmodel.CategoryCard
import ca.devmesh.seerrtv.viewmodel.DiscoveryType
import ca.devmesh.seerrtv.viewmodel.MediaCategory
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel
import coil3.ImageLoader
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds
import ca.devmesh.seerrtv.viewmodel.deleteRequest
import ca.devmesh.seerrtv.viewmodel.getMediaDetails
import ca.devmesh.seerrtv.viewmodel.isLoadingMoreCategory
import ca.devmesh.seerrtv.viewmodel.isLoadingMoreCustomSlider
import ca.devmesh.seerrtv.viewmodel.loadAllCategories
import ca.devmesh.seerrtv.viewmodel.loadCustomSlider
import ca.devmesh.seerrtv.viewmodel.loadMoreForCategory
import ca.devmesh.seerrtv.viewmodel.refreshAllCategories
import ca.devmesh.seerrtv.viewmodel.refreshCategory
import ca.devmesh.seerrtv.viewmodel.refreshCategoryWithForce
import ca.devmesh.seerrtv.viewmodel.refreshRequestDownloads
import ca.devmesh.seerrtv.viewmodel.setLoadMoreFlag
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

// Layout constants for main screen (single source of truth for row alignment and heights)
internal val MEDIA_DETAILS_AREA_HEIGHT = 168.dp

// Ordered list of categories is now derived dynamically from user preferences

// Function to check if a category is a CategoryCard category
internal fun isCategoryCardCategory(category: MediaCategory): Boolean {
    return category == MediaCategory.MOVIE_GENRES ||
            category == MediaCategory.SERIES_GENRES ||
            category == MediaCategory.STUDIOS ||
            category == MediaCategory.NETWORKS
}

// Unified focus management system - single source of truth for navigation focus
sealed class MainScreenFocusState {
    // Category row focus - no specific item selected
    data class CategoryRow(val category: MediaCategory) : MainScreenFocusState()

    // Media item focus - specific item within a category
    data class MediaItem(val category: MediaCategory, val index: Int) : MainScreenFocusState()

    /** Launcher build only: focus on the "Apps" row with a selected app index. */
    data class AppsRow(val selectedIndex: Int) : MainScreenFocusState()

    /** Focus on a custom server-defined slider row (no specific item selected). */
    data class CustomSliderRow(val sliderId: Int) : MainScreenFocusState()

    /** Focus on a specific item within a custom slider row. */
    data class CustomSliderItem(val sliderId: Int, val index: Int) : MainScreenFocusState()

    override fun toString(): String {
        return when (this) {
            is CategoryRow -> "CategoryRow(${category.name})"
            is MediaItem -> "MediaItem(${category.name}, $index)"
            is AppsRow -> "AppsRow($selectedIndex)"
            is CustomSliderRow -> "CustomSliderRow($sliderId)"
            is CustomSliderItem -> "CustomSliderItem($sliderId, $index)"
        }
    }
}

// Enum to track what type of category is currently selected
enum class CategoryType {
    MEDIA,             // Regular media (movies, TV shows)
    CATEGORY_CARD     // Category cards (genres, studios, networks)
}

// Removed duplicate updateSelectedIndex function - using the one inside MainScreen

@Composable
fun MainScreen(
    context: Context,
    selectedCategory: MutableState<MediaCategory>,
    previousCategory: MutableState<MediaCategory>,
    selectedMediaIndex: MutableState<Int>,
    viewModel: SeerrViewModel,
    imageLoader: ImageLoader,
    navController: NavController,
    appFocusManager: AppFocusManager,
    dpadController: DpadController,
    currentBackStackEntry: String? = null,
    onFocusStateChange: (isInTopBar: Boolean, isSearchFocused: Boolean, isSettingsFocused: Boolean, showRefreshHint: Boolean, isRefreshRowVisible: Boolean) -> Unit = { _, _, _, _, _ -> },
    navigationManager: NavigationManager =
        rememberNavigationManager(
            scope = rememberCoroutineScope(),
            navController = navController
        )
) {
    // Use AppFocusManager as the single source of truth for focus
    val currentAppFocus = appFocusManager.currentFocus

    // Helper function to update selected index with proper state management
    fun updateSelectedIndex(
        category: MutableState<MediaCategory>,
        index: MutableState<Int>,
        newIndex: Int,
        force: Boolean = false
    ) {
        // Validate the new index
        val currentCategory = category.value
        val maxIndex = if (isCategoryCardCategory(currentCategory)) {
            val categoryData = viewModel.categoryCardData.value[currentCategory]
            if (categoryData is ApiResult.Success) categoryData.data.size - 1 else 0
        } else {
            val categoryData = viewModel.categoryData.value[currentCategory]
            if (categoryData is ApiResult.Success) categoryData.data.size - 1 else 0
        }
        
        // Safety check: Ensure maxIndex is at least 0 to prevent coerceIn error with empty lists
        val safeMaxIndex = maxIndex.coerceAtLeast(0)
        val validIndex = newIndex.coerceIn(0, safeMaxIndex)
        
        if (validIndex != index.value || force) {
            index.value = validIndex
            
            // Update ScrollPositionManager
            ScrollPositionManager.saveUserIndex("${currentCategory.name}_index", validIndex)
            
            if (BuildConfig.DEBUG) {
                Log.d("MainScreen", "🔢 Updated index for ${currentCategory.name}: ${index.value}")
            }
        }
    }

    // Function to handle category card selection and navigation
    fun handleCategoryCardSelection(categoryCard: CategoryCard) {
        when (categoryCard.discoveryType) {
            DiscoveryType.MOVIE_GENRE -> navigationManager.navigateToMediaDiscovery(
                categoryCard.discoveryType,
                categoryCard.id.toString(),
                categoryCard.name,
                categoryCard.imagePath ?: ""
            )

            DiscoveryType.SERIES_GENRE -> navigationManager.navigateToMediaDiscovery(
                categoryCard.discoveryType,
                categoryCard.id.toString(),
                categoryCard.name,
                categoryCard.imagePath ?: ""
            )

            DiscoveryType.STUDIO -> navigationManager.navigateToMediaDiscovery(
                categoryCard.discoveryType,
                categoryCard.id.toString(),
                categoryCard.name,
                categoryCard.imagePath ?: ""
            )

            DiscoveryType.NETWORK -> navigationManager.navigateToMediaDiscovery(
                categoryCard.discoveryType,
                categoryCard.id.toString(),
                categoryCard.name,
                categoryCard.imagePath ?: ""
            )

            else -> {
                // Fallback for other discovery types
                if (BuildConfig.DEBUG) {
                    Log.d("MainScreen", "Unhandled discovery type: ${categoryCard.discoveryType}")
                }
            }
        }
    }

    // Selected state for custom slider rows (null = no custom row focused)
    // Declared here so the focus sync LaunchedEffect below can reference them
    // Saveable so coming back from details returns to the same slider card
    val selectedCustomSliderId = rememberSaveable { mutableStateOf<Int?>(null) }
    val selectedCustomSliderItemIndex = rememberSaveable { mutableIntStateOf(0) }

    // CONSOLIDATED: Bidirectional sync between AppFocusManager and local state
    LaunchedEffect(currentAppFocus, selectedCategory.value, selectedMediaIndex.value) {
        when (currentAppFocus) {
            is AppFocusState.MainScreen -> {
                when (val mainScreenFocus = currentAppFocus.focus) {
                    // TopBar focus is now handled by TopBarController
                    is MainScreenFocusState.CategoryRow -> {
                        // Clear any custom slider focus when switching to a standard row
                        selectedCustomSliderId.value = null
                        // Sync category from focus to local state
                        if (mainScreenFocus.category != selectedCategory.value) {
                            if (BuildConfig.DEBUG) {
                                Log.d("MainScreen", "🔄 Focus sync: CategoryRow - ${selectedCategory.value} -> ${mainScreenFocus.category}")
                            }
                            selectedCategory.value = mainScreenFocus.category
                            updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)
                            viewModel.forceCarouselReset(mainScreenFocus.category, animate = true)
                        }
                        // Sync local state back to focus if needed
                        else if (selectedCategory.value != mainScreenFocus.category) {
                            appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.CategoryRow(selectedCategory.value)))
                        }
                    }
                    is MainScreenFocusState.MediaItem -> {
                        // Clear any custom slider focus when switching to a standard row
                        selectedCustomSliderId.value = null
                        // Sync category and index from focus to local state
                        var needsUpdate = false
                        if (mainScreenFocus.category != selectedCategory.value) {
                            if (BuildConfig.DEBUG) {
                                Log.d("MainScreen", "🔄 Focus sync: MediaItem category - ${selectedCategory.value} -> ${mainScreenFocus.category}")
                            }
                            selectedCategory.value = mainScreenFocus.category
                            needsUpdate = true
                        }
                        if (mainScreenFocus.index != selectedMediaIndex.value) {
                            if (BuildConfig.DEBUG) {
                                Log.d("MainScreen", "🔄 Focus sync: MediaItem index - ${selectedMediaIndex.value} -> ${mainScreenFocus.index}")
                            }
                            updateSelectedIndex(selectedCategory, selectedMediaIndex, mainScreenFocus.index, force = true)
                            needsUpdate = true
                        }
                        
                        // Sync local state back to focus if needed
                        if (!needsUpdate) {
                            val shouldUpdate = mainScreenFocus.category != selectedCategory.value ||
                                    mainScreenFocus.index != selectedMediaIndex.value
                            if (shouldUpdate) {
                                appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.MediaItem(selectedCategory.value, selectedMediaIndex.value)))
                            }
                        }
                    }
                    is MainScreenFocusState.CustomSliderRow -> {
                        selectedCustomSliderId.value = mainScreenFocus.sliderId
                        selectedCustomSliderItemIndex.intValue = 0
                    }
                    is MainScreenFocusState.CustomSliderItem -> {
                        selectedCustomSliderId.value = mainScreenFocus.sliderId
                        selectedCustomSliderItemIndex.intValue = mainScreenFocus.index
                    }
                    is MainScreenFocusState.AppsRow -> {
                        // No local state to sync for Apps row; index lives in focus only
                    }
                }
            }
            is AppFocusState.TopBar -> {
                // Handle top bar focus changes - no navigation needed
                if (BuildConfig.DEBUG) {
                    Log.d("MainScreen", "🔄 Focus sync: TopBar focus - no navigation needed")
                }
            }
            else -> {
                if (BuildConfig.DEBUG) {
                    Log.d("MainScreen", "🔄 Focus sync: Other focus state - $currentAppFocus")
                }
            }
        }
    }

    // Consolidated UI state management
    val uiState = remember {
        object {
            // These are now derived from AppFocusManager but kept for backward compatibility
            var isInTopBar by mutableStateOf(false)
            var showRequestActionModal by mutableStateOf(false)
            var isRefreshRowVisible by mutableStateOf(false)
            var showRefreshHint by mutableStateOf(false)
            /** Which text the refresh strip holds; kept while it closes so the text can't change. */
            var stripShowsHint by mutableStateOf(true)
            var backPressCount by mutableIntStateOf(0)
            var ignoreKeyEvents by mutableStateOf(false)
            var enteredTopBarTime by mutableLongStateOf(0L)
            var hasShownRefreshHint by mutableStateOf(false)
            var cameFromDownNavigation by mutableStateOf(false)
            var downNavigationTimestamp by mutableLongStateOf(0L)
        }
    }

    // Consolidated media-related state
    val mediaState = remember {
        object {
            var selectedMedia by mutableStateOf<Media?>(null)
            var selectedRequest by mutableStateOf<Request?>(null)
            var selectedCategoryCard by mutableStateOf<CategoryCard?>(null)
            var selectedCategoryType by mutableStateOf(CategoryType.MEDIA)
            var preloadedMediaDetails by mutableStateOf<ApiResult<MediaDetails>?>(null)
        }
    }

    // Preload media details once when a request is selected (cache-only; no force refresh)
    LaunchedEffect(mediaState.selectedRequest) {
        mediaState.selectedRequest?.let { request ->
            val id = request.media.tmdbId.toString()
            val type = request.media.mediaType
            viewModel.getMediaDetails(id, type, forceRefresh = false).collect { result ->
                if (result !is ApiResult.Loading) {
                    mediaState.preloadedMediaDetails = result
                    return@collect
                }
            }
        }
    }

    // Access state collections directly
    val mainFocusRequester = remember { FocusRequester() }
    val coroutineScope = rememberCoroutineScope()

    // CONSOLIDATED: Top bar state management and parent notification
    LaunchedEffect(currentAppFocus, uiState.showRefreshHint, uiState.isRefreshRowVisible) {
        val isInTopBar = currentAppFocus is AppFocusState.TopBar
        
        val isSearchFocused = when (currentAppFocus) {
            is AppFocusState.TopBar -> currentAppFocus.focus == TopBarFocus.Search
            else -> false
        }
        
        val isSettingsFocused = when (currentAppFocus) {
            is AppFocusState.TopBar -> currentAppFocus.focus == TopBarFocus.Settings
            else -> false
        }
        
        // Handle top bar entry/exit for refresh hint timing
        if (isInTopBar && !uiState.isInTopBar) {
            // User just entered the top bar
            uiState.enteredTopBarTime = System.currentTimeMillis()
            uiState.hasShownRefreshHint = false
            uiState.stripShowsHint = true
            uiState.showRefreshHint = true // hidden again by the refresh hint timer
        } else if (!isInTopBar && uiState.isInTopBar) {
            // User left the top bar
            uiState.showRefreshHint = false
            uiState.hasShownRefreshHint = false
        }
        
        // Update the cached top bar state
        uiState.isInTopBar = isInTopBar
        
        // Notify parent about focus state changes
        onFocusStateChange(
            isInTopBar,
            isSearchFocused,
            isSettingsFocused,
            uiState.showRefreshHint,
            uiState.isRefreshRowVisible
        )
    }

    // Collected states
    val categoryData by viewModel.categoryData.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isInitialLoad by viewModel.isInitialLoad.collectAsState()
    val showAuthenticationError by viewModel.showAuthenticationError.collectAsState()

    // Collect the category card data
    val categoryCardData by viewModel.categoryCardData.collectAsState()

    // A row reset moves its highlight to the first card. Follow it here, or the header and OK
    // stay on the old position and open another title than the highlighted one.
    LaunchedEffect(viewModel) {
        viewModel.carouselResetEvents.collect { event ->
            val category = event?.first ?: return@collect
            if (category != selectedCategory.value || selectedMediaIndex.value == 0) return@collect
            updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)
            val focus = (appFocusManager.currentFocus as? AppFocusState.MainScreen)?.focus
            if (focus is MainScreenFocusState.MediaItem && focus.category == category) {
                appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.MediaItem(category, 0)))
            }
        }
    }

    // Custom slider state
    val discoverSliders by viewModel.discoverSliders.collectAsState()
    val customSliderData by viewModel.customSliderData.collectAsState()

    // Collect the current selected media (for category cards)
    val currentCategoryMedia by viewModel.currentSelectedMedia.collectAsState()

    // Force update counter for MediaDetailsArea - can be optimized later
    val forceDetailsUpdate = remember { mutableIntStateOf(0) }

    // CONSOLIDATED: Single selection helper function
    fun setSelection(categoryType: CategoryType) {
        appFocusManager.setFocus(
            AppFocusState.MainScreen(
                MainScreenFocusState.MediaItem(
                    selectedCategory.value,
                    selectedMediaIndex.value
                )
            )
        )
        mediaState.selectedCategoryType = categoryType
    }

    // CONSOLIDATED: Force UI update helper to reduce redundant triggers
    fun forceUIUpdate() {
        forceDetailsUpdate.intValue += 1
    }

    // BackHandler is disabled; DpadController handles back and exit confirmation
    BackHandler(enabled = false) {}

    // Combined loading and refresh effect
    LaunchedEffect(isInitialLoad) {
        if (isInitialLoad) {
            viewModel.loadAllCategories()
        }
    }

    // Launcher build: mutable list so we can reorder; order persisted via getInstalledTvAppsWithSavedOrder/saveAppRowOrder
    val installedApps = remember { mutableStateListOf<TvAppInfo>() }
    LaunchedEffect(context, BuildConfig.IS_LAUNCHER_BUILD) {
        if (BuildConfig.IS_LAUNCHER_BUILD) {
            val apps = loadInstalledTvAppsWithSavedOrder(context)
            installedApps.clear()
            installedApps.addAll(apps)
        } else {
            installedApps.clear()
        }
    }
    val isReorderMode = remember { mutableStateOf(false) }
    val enterLongPressStartTime = remember { mutableStateOf<Long?>(null) }
    val holdToReorderProgress = remember { mutableFloatStateOf(0f) }
    val isOnAppsRow = (currentAppFocus as? AppFocusState.MainScreen)?.focus is MainScreenFocusState.AppsRow
    val appsRowSelectedIndex = when (currentAppFocus) {
        is AppFocusState.MainScreen -> when (val m = currentAppFocus.focus) {
            is MainScreenFocusState.AppsRow -> m.selectedIndex
            else -> 0
        }
        else -> 0
    }

    fun mediaCategoryIdToEnum(id: String): MediaCategory? {
        return when (id) {
            "recently_added" -> MediaCategory.RECENTLY_ADDED
            "recent_requests" -> MediaCategory.RECENT_REQUESTS
            "trending" -> MediaCategory.TRENDING
            "popular_movies" -> MediaCategory.POPULAR_MOVIES
            "watchlist" -> MediaCategory.WATCHLIST
            "upcoming_movies" -> MediaCategory.UPCOMING_MOVIES
            "popular_series" -> MediaCategory.POPULAR_SERIES
            "upcoming_series" -> MediaCategory.UPCOMING_SERIES
            "movie_genres" -> MediaCategory.MOVIE_GENRES
            "series_genres" -> MediaCategory.SERIES_GENRES
            "studios" -> MediaCategory.STUDIOS
            "networks" -> MediaCategory.NETWORKS
            else -> null
        }
    }

    // Build the combined ordered row list (standard built-in rows + custom slider rows)
    // using ONLY the server-provided sliders as the source of truth for order/enabled.
    val allActiveRows: List<ActiveRow> = remember(discoverSliders, isInitialLoad, categoryData, categoryCardData, customSliderData) {
        val userPermissions = viewModel.getCurrentUserPermissions() ?: 0
        discoverSliders
            .sortedBy { it.order }
            .mapNotNull { slider ->
                // Server is the source of truth for enabled/disabled
                if (!slider.enabled) return@mapNotNull null

                if (slider.isBuiltIn) {
                    val categoryId = slider.categoryId
                    val category = mediaCategoryIdToEnum(categoryId) ?: return@mapNotNull null

                    // Permission-based filtering for built-in rows
                    if (category == MediaCategory.RECENTLY_ADDED &&
                        !CommonUtil.hasPermission(userPermissions, Permission.RECENT_VIEW)
                    ) return@mapNotNull null

                    if (!isInitialLoad) {
                        val visible = if (isCategoryCardCategory(category)) {
                            when (categoryCardData[category]) {
                                is ApiResult.Success,
                                is ApiResult.Loading,
                                is ApiResult.Error -> true
                                else -> false
                            }
                        } else {
                            when (val result = categoryData[category]) {
                                is ApiResult.Success -> result.data.isNotEmpty()
                                is ApiResult.Loading,
                                is ApiResult.Error -> true
                                else -> false
                            }
                        }
                        if (!visible) return@mapNotNull null
                    }

                    ActiveRow.Standard(category)
                } else {
                    // Custom server-defined slider
                    if (slider.data.isNullOrBlank()) return@mapNotNull null

                    if (!isInitialLoad) {
                        val result = customSliderData[slider.id]
                        if (result is ApiResult.Success && result.data.isEmpty()) return@mapNotNull null
                    }

                    ActiveRow.Custom(slider.id)
                }
            }
    }

    // Backward-compatible list of standard MediaCategory values (used by existing navigation helpers).
    // Remembered so the rows section receives the same list instance and can skip recomposing
    // when MainScreen recomposes for a focus change.
    val visibleCategories: List<MediaCategory> = remember(allActiveRows) {
        allActiveRows
            .filterIsInstance<ActiveRow.Standard>()
            .map { it.category }
    }
    
    // Helper: navigate to a row from allActiveRows by index
    fun navigateToActiveRow(row: ActiveRow) {
        when (row) {
            is ActiveRow.Standard -> {
                selectedCustomSliderId.value = null
                val oldCategory = selectedCategory.value
                previousCategory.value = oldCategory
                selectedCategory.value = row.category
                ScrollPositionManager.clearStoredIndex("${row.category.name}_index")
                ScrollPositionManager.saveScrollPosition("${row.category.name}_scroll", 0)
                viewModel.resetCarouselForNavigation(row.category, animate = true)
                updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)
                appFocusManager.setFocus(
                    AppFocusState.MainScreen(MainScreenFocusState.CategoryRow(row.category))
                )
            }
            is ActiveRow.Custom -> {
                selectedCustomSliderId.value = row.sliderId
                selectedCustomSliderItemIndex.intValue = 0
                appFocusManager.setFocus(
                    AppFocusState.MainScreen(MainScreenFocusState.CustomSliderRow(row.sliderId))
                )
            }
        }
    }

    // Returns the index of the currently focused row in allActiveRows
    fun currentActiveRowIndex(): Int {
        val customId = selectedCustomSliderId.value
        return if (customId != null) {
            allActiveRows.indexOfFirst { it is ActiveRow.Custom && it.sliderId == customId }
        } else {
            allActiveRows.indexOfFirst { it is ActiveRow.Standard && it.category == selectedCategory.value }
        }
    }

    // Navigation handlers for DpadController (defined after visibleCategories to avoid scope issues)
    val handleUp: () -> Unit = {
        when (currentAppFocus) {
            is AppFocusState.MainScreen -> {
                when (currentAppFocus.focus) {
                    is MainScreenFocusState.AppsRow -> {
                        // Launcher only: from Apps row, Up goes to TopBar
                        appFocusManager.setFocus(AppFocusState.TopBar(TopBarFocus.Search))
                    }
                    is MainScreenFocusState.CategoryRow,
                    is MainScreenFocusState.MediaItem,
                    is MainScreenFocusState.CustomSliderRow,
                    is MainScreenFocusState.CustomSliderItem -> {
                        val currentIndex = currentActiveRowIndex()
                        if (currentIndex == 0) {
                            if (BuildConfig.IS_LAUNCHER_BUILD) {
                                appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.AppsRow(appsRowSelectedIndex)))
                            } else {
                                appFocusManager.setFocus(AppFocusState.TopBar(TopBarFocus.Search))
                            }
                        } else if (currentIndex > 0) {
                            val prevRow = allActiveRows[currentIndex - 1]
                            navigateToActiveRow(prevRow)
                        }
                    }
                }
            }
            else -> {}
        }
    }
    
    val handleDown: () -> Unit = {
        when (currentAppFocus) {
            is AppFocusState.TopBar -> {
                // Launcher: Down from top bar on main route goes to apps row
                if (navController.currentDestination?.route == "main" && BuildConfig.IS_LAUNCHER_BUILD) {
                    appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.AppsRow(0)))
                }
            }
            is AppFocusState.MainScreen -> {
                when (currentAppFocus.focus) {
                    is MainScreenFocusState.AppsRow -> {
                        // Launcher only: from Apps row, Down goes to first row
                        val firstRow = allActiveRows.firstOrNull()
                        if (firstRow != null) {
                            uiState.cameFromDownNavigation = true
                            uiState.downNavigationTimestamp = System.currentTimeMillis()
                            navigateToActiveRow(firstRow)
                        }
                    }
                    is MainScreenFocusState.CategoryRow,
                    is MainScreenFocusState.MediaItem,
                    is MainScreenFocusState.CustomSliderRow,
                    is MainScreenFocusState.CustomSliderItem -> {
                        val currentIndex = currentActiveRowIndex()
                        if (currentIndex < allActiveRows.size - 1) {
                            uiState.cameFromDownNavigation = true
                            uiState.downNavigationTimestamp = System.currentTimeMillis()
                            ScrollPositionManager.setPostNavigationState(false)
                            val nextRow = allActiveRows[currentIndex + 1]
                            navigateToActiveRow(nextRow)
                            if (nextRow is ActiveRow.Standard) {
                                ScrollPositionManager.markCategoryNavigated("${nextRow.category.name}_index")
                            }
                        }
                    }
                }
            }
            else -> {}
        }
    }
    
    val handleLeft: () -> Unit = {
        if (isReorderMode.value && currentAppFocus is AppFocusState.MainScreen && currentAppFocus.focus is MainScreenFocusState.AppsRow) {
            val idx = currentAppFocus.focus.selectedIndex
            if (idx > 0 && idx < installedApps.size) {
                val a = installedApps[idx]
                installedApps[idx] = installedApps[idx - 1]
                installedApps[idx - 1] = a
                saveAppRowOrder(context, installedApps.map { it.packageName })
                appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.AppsRow(idx - 1)))
            }
        } else when (currentAppFocus) {
            is AppFocusState.MainScreen -> {
                when (currentAppFocus.focus) {
                    is MainScreenFocusState.AppsRow -> {
                        val idx = currentAppFocus.focus.selectedIndex
                        if (idx > 0) {
                            appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.AppsRow(idx - 1)))
                        }
                    }
                    // TopBar navigation is now handled by TopBarController
                    is MainScreenFocusState.CategoryRow, is MainScreenFocusState.MediaItem -> {
                        // Get the appropriate data for the current category
                        val currentCategory = selectedCategory.value
                        
                        // Special fast path for moving to index 0 - don't block this for usability
                        if (selectedMediaIndex.value == 1) {
                            // Going from index 1 to 0 should never be blocked
                            updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)
                            
                            if (BuildConfig.DEBUG) {
                                Log.d("MainScreen", "⬅️ Fast path to index 0 in ${currentCategory.name}")
                            }
                            
                            // Update the selection
                            setSelection(CategoryType.MEDIA)
                        }
                        // For other position changes, use standard navigation with reset check
                        else if (selectedMediaIndex.value > 1) {
                            // Standard left navigation for indices > 1
                            updateSelectedIndex(selectedCategory, selectedMediaIndex, selectedMediaIndex.value - 1)
                            
                            if (BuildConfig.DEBUG) {
                                Log.d("MainScreen", "⬅️ Moving left in ${currentCategory.name}, to index ${selectedMediaIndex.value}")
                            }
                            
                            // Update the selection
                            setSelection(CategoryType.MEDIA)
                        }
                    }
                    is MainScreenFocusState.CustomSliderRow, is MainScreenFocusState.CustomSliderItem -> {
                        val sliderId = selectedCustomSliderId.value
                        if (sliderId != null) {
                            val newIndex = (selectedCustomSliderItemIndex.intValue - 1).coerceAtLeast(0)
                            selectedCustomSliderItemIndex.intValue = newIndex
                            appFocusManager.setFocus(
                                AppFocusState.MainScreen(
                                    MainScreenFocusState.CustomSliderItem(sliderId, newIndex)
                                )
                            )
                        }
                    }
                }
            }
            else -> {
                // Other focus states don't affect MainScreen navigation
            }
        }
    }
    
    val handleRight: () -> Unit = {
        if (isReorderMode.value && currentAppFocus is AppFocusState.MainScreen && currentAppFocus.focus is MainScreenFocusState.AppsRow) {
            val idx = currentAppFocus.focus.selectedIndex
            if (idx >= 0 && idx < installedApps.size - 1) {
                val a = installedApps[idx]
                installedApps[idx] = installedApps[idx + 1]
                installedApps[idx + 1] = a
                saveAppRowOrder(context, installedApps.map { it.packageName })
                appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.AppsRow(idx + 1)))
            }
        } else {
        if (BuildConfig.DEBUG) {
            Log.d("MainScreen", "🔄 handleRight called - currentAppFocus: $currentAppFocus")
        }
        when (currentAppFocus) {
            is AppFocusState.MainScreen -> {
                when (currentAppFocus.focus) {
                    is MainScreenFocusState.AppsRow -> {
                        val idx = currentAppFocus.focus.selectedIndex
                        if (idx < installedApps.size - 1) {
                            appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.AppsRow(idx + 1)))
                        }
                    }
                    // TopBar navigation is now handled by TopBarController
                    is MainScreenFocusState.CategoryRow, is MainScreenFocusState.MediaItem -> {
                        // Get the current category and check if it was recently reset
                        val currentCategory = selectedCategory.value
                        if (isCategoryCardCategory(currentCategory)) {
                            val currentCategoryData = viewModel.categoryCardData.value[currentCategory]
                            if (currentCategoryData is ApiResult.Success) {
                                val mediaCount = currentCategoryData.data.size
                                
                                // Check if we're at the last item and if more data is being loaded
                                val isAtLastItem = selectedMediaIndex.value >= mediaCount - 1
                                val isLoadingMore = viewModel.isLoadingMoreCategory(currentCategory)
                                val hasMorePages = currentCategoryData.paginationInfo?.hasMorePages != false
                                
                                // Only allow moving right if not at last item, or we've reached the absolute end
                                if (!isAtLastItem || !hasMorePages) {
                                    // Use updateSelectedIndex to ensure ScrollPositionManager is updated
                                    val newIndex = (selectedMediaIndex.value + 1).coerceAtMost(mediaCount - 1)
                                    updateSelectedIndex(selectedCategory, selectedMediaIndex, newIndex)
                                    
                                    if (BuildConfig.DEBUG) {
                                        Log.d("MainScreen", "➡️ Moving right in ${currentCategory.name}, to index $newIndex")
                                    }
                                    
                                    // Update the selection
                                    setSelection(CategoryType.CATEGORY_CARD)
                                }
                                
                                if (BuildConfig.DEBUG && isAtLastItem) {
                                    Log.d("MainScreen", "🔚 At end of category cards: ${currentCategory.name}, loading=${isLoadingMore}, hasMore=${hasMorePages}")
                                }
                                
                                // Check if we need to load more data
                                if (isAtLastItem && hasMorePages && !isLoadingMore) {
                                    if (BuildConfig.DEBUG) {
                                        Log.d("MainScreen", "📊 Triggering load more for category cards: ${currentCategory.name}")
                                    }
                                    
                                    // Set loading flag directly here for immediate UI feedback
                                    viewModel.setLoadMoreFlag(currentCategory, true)
                                    
                                    viewModel.loadMoreForCategory(context, currentCategory)
                                }
                            }
                        } else {
                            val currentCategoryData = categoryData[currentCategory]
                            if (currentCategoryData is ApiResult.Success) {
                                val mediaCount = currentCategoryData.data.size
                                
                                // Check if we're at the last item and if more data is being loaded
                                val isAtLastItem = selectedMediaIndex.value >= mediaCount - 1
                                val isLoadingMore = viewModel.isLoadingMoreCategory(currentCategory)
                                val hasMorePages = currentCategoryData.paginationInfo?.hasMorePages != false
                                
                                // Only allow moving right if not at last item, or we've reached the absolute end
                                if (!isAtLastItem || !hasMorePages) {
                                    // Use updateSelectedIndex to ensure ScrollPositionManager is updated
                                    val newIndex = (selectedMediaIndex.value + 1).coerceAtMost(mediaCount - 1)
                                    updateSelectedIndex(selectedCategory, selectedMediaIndex, newIndex)
                                    
                                    if (BuildConfig.DEBUG) {
                                        Log.d("MainScreen", "➡️ Moving right in ${currentCategory.name}, to index $newIndex")
                                    }
                                    
                                    // Update the selection
                                    setSelection(CategoryType.MEDIA)
                                }
                                
                                if (BuildConfig.DEBUG && isAtLastItem) {
                                    Log.d("MainScreen", "🔚 At end of media: ${currentCategory.name}, loading=${isLoadingMore}, hasMore=${hasMorePages}")
                                }
                                
                                // Check if we need to load more data
                                if (isAtLastItem && hasMorePages && !isLoadingMore) {
                                    if (BuildConfig.DEBUG) {
                                        Log.d("MainScreen", "📊 Triggering load more for media: ${currentCategory.name}")
                                    }
                                    
                                    // Set loading flag directly here for immediate UI feedback
                                    viewModel.setLoadMoreFlag(currentCategory, true)
                                    
                                    viewModel.loadMoreForCategory(context, currentCategory)
                                }
                            }
                        }
                    }
                    is MainScreenFocusState.CustomSliderRow, is MainScreenFocusState.CustomSliderItem -> {
                        val sliderId = selectedCustomSliderId.value
                        if (sliderId != null) {
                            val sliderResult = customSliderData[sliderId]
                            if (sliderResult is ApiResult.Success) {
                                val mediaCount = sliderResult.data.size
                                val isAtLastItem = selectedCustomSliderItemIndex.intValue >= mediaCount - 1
                                val hasMorePages = sliderResult.paginationInfo?.hasMorePages != false
                                val isLoadingMore = viewModel.isLoadingMoreCustomSlider(sliderId)
                                if (!isAtLastItem || !hasMorePages) {
                                    val newIndex = (selectedCustomSliderItemIndex.intValue + 1).coerceAtMost(mediaCount - 1)
                                    selectedCustomSliderItemIndex.intValue = newIndex
                                    appFocusManager.setFocus(
                                        AppFocusState.MainScreen(MainScreenFocusState.CustomSliderItem(sliderId, newIndex))
                                    )
                                }
                                if (isAtLastItem && hasMorePages && !isLoadingMore) {
                                    viewModel.loadCustomSlider(sliderId, forceRefresh = false, loadMore = true)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                // Other focus states don't affect MainScreen navigation
                if (BuildConfig.DEBUG) {
                    Log.d("MainScreen", "🔄 handleRight: Other focus state - $currentAppFocus")
                }
            }
        }
        }
    }
    
    val handleEnter: () -> Unit = {
        if (isReorderMode.value) {
            isReorderMode.value = false
            Toast.makeText(context, context.getString(R.string.mainScreen_appOrderSaved), Toast.LENGTH_SHORT).show()
        } else when (currentAppFocus) {
            is AppFocusState.MainScreen -> {
                when (currentAppFocus.focus) {
                    is MainScreenFocusState.AppsRow -> {
                        if (appsRowSelectedIndex in installedApps.indices) {
                            try {
                                val app = installedApps[appsRowSelectedIndex]
                                context.startActivity(app.launchIntent)
                            } catch (e: Exception) {
                                if (BuildConfig.DEBUG) Log.e("MainScreen", "Failed to launch app", e)
                                Toast.makeText(context, "Could not open app", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    // TopBar actions are now handled by TopBarController
                    is MainScreenFocusState.CategoryRow, is MainScreenFocusState.MediaItem -> {
                        // Handle media/category card selection
                        val currentCategory = selectedCategory.value
                        val currentIndex = selectedMediaIndex.value
                        
                        if (isCategoryCardCategory(currentCategory)) {
                            val categoryCardData = viewModel.categoryCardData.value[currentCategory]
                            if (categoryCardData is ApiResult.Success && currentIndex < categoryCardData.data.size) {
                                val selectedCard = categoryCardData.data[currentIndex]
                                handleCategoryCardSelection(selectedCard)
                            }
                        } else {
                            val mediaData = categoryData[currentCategory]
                            if (mediaData is ApiResult.Success && currentIndex < mediaData.data.size) {
                                val selectedItem = mediaData.data[currentIndex]
                                if (currentCategory == MediaCategory.RECENT_REQUESTS) {
                                    uiState.showRequestActionModal = true
                                    mediaState.selectedRequest = selectedItem.request
                                } else {
                                    navigationManager.navigateToDetails(
                                        selectedItem.id.toString(),
                                        selectedItem.mediaType
                                    )
                                }
                            }
                        }
                    }
                    is MainScreenFocusState.CustomSliderRow, is MainScreenFocusState.CustomSliderItem -> {
                        val sliderId = selectedCustomSliderId.value
                        if (sliderId != null) {
                            val currentIndex = selectedCustomSliderItemIndex.intValue
                            val sliderResult = customSliderData[sliderId]
                            if (sliderResult is ApiResult.Success && currentIndex < sliderResult.data.size) {
                                val selectedItem = sliderResult.data[currentIndex]
                                navigationManager.navigateToDetails(
                                    selectedItem.id.toString(),
                                    selectedItem.mediaType
                                )
                            }
                        }
                    }
                }
            }
            else -> {
                // Other focus states don't affect MainScreen navigation
            }
        }
    }
    
    // Debug logging (only in debug builds)
    if (BuildConfig.DEBUG) {
        LaunchedEffect(categoryData, categoryCardData) {
            // Debug logging can be added here if needed
        }
    }

    // Register MainScreen with the centralized DpadController
    val dpadConfig = rememberStableDpadConfig(createMainScreenDpadConfig(
        route = "main",
        focusManager = appFocusManager,
        onUp = handleUp,
        onDown = handleDown,
        onLeft = handleLeft,
        onRight = handleRight,
        onEnter = handleEnter,
        onEnterLongPress = if (BuildConfig.IS_LAUNCHER_BUILD) {
            {
                isReorderMode.value = true
                Toast.makeText(context, context.getString(R.string.mainScreen_reorderModeHint), Toast.LENGTH_SHORT).show()
            }
        } else null,
        onEnterLongPressProgress = if (BuildConfig.IS_LAUNCHER_BUILD) { { started, startTimeMillis ->
            enterLongPressStartTime.value = if (started) startTimeMillis else null
        } } else null,
        onRefresh = {
            // Handle refresh when triggered by DpadController
            uiState.showRefreshHint = false
            uiState.stripShowsHint = false
            uiState.isRefreshRowVisible = true

            // Launcher: reload installed apps so new/removed apps appear. Off the main thread and
            // in its own coroutine so the package-manager scan neither janks the refresh nor
            // delays the category reload below.
            if (BuildConfig.IS_LAUNCHER_BUILD) {
                coroutineScope.launch {
                    val apps = loadInstalledTvAppsWithSavedOrder(context)
                    installedApps.clear()
                    installedApps.addAll(apps)
                }
            }

            // Trigger the actual refresh (spinner shows while isRefreshing=true)
            coroutineScope.launch {
                viewModel.refreshAllCategories()
                // After refresh: launcher goes to apps row, else first category
                if (BuildConfig.IS_LAUNCHER_BUILD) {
                    appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.AppsRow(0)))
                } else {
                    if (visibleCategories.isNotEmpty()) {
                        selectedCategory.value = visibleCategories[0]
                        updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)
                        viewModel.forceCarouselReset(selectedCategory.value, animate = true)
                        mediaState.selectedCategoryType = CategoryType.MEDIA
                    }
                    appFocusManager.setFocus(AppFocusState.MainScreen(MainScreenFocusState.CategoryRow(selectedCategory.value)))
                }
            }

            // Fallback auto-hide in case isRefreshing callback is missed
            coroutineScope.launch {
                delay(3000.milliseconds)
                if (uiState.isRefreshRowVisible) uiState.isRefreshRowVisible = false
            }
        },
        onBack = {
            if (isReorderMode.value) {
                isReorderMode.value = false
                Toast.makeText(context, context.getString(R.string.mainScreen_appOrderSaved), Toast.LENGTH_SHORT).show()
            } else if (BuildConfig.IS_LAUNCHER_BUILD) {
                // Launcher is the home screen; don't offer to exit (Back is consumed, no-op)
            } else {
                // Show exit confirmation on MainScreen via double-back (non-launcher app only)
                uiState.backPressCount++
                if (uiState.backPressCount == 1) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.mainScreen_pressBackAgainToExit),
                        Toast.LENGTH_SHORT
                    ).show()
                    coroutineScope.launch {
                        delay(2000.milliseconds)
                        uiState.backPressCount = 0
                    }
                } else if (uiState.backPressCount == 2) {
                    (context as? Activity)?.finish()
                }
            }
        }
    ))
    
    // Register the screen configuration with the DpadController
    LaunchedEffect(dpadConfig) {
        dpadController.registerScreen(dpadConfig)
    }

    // Drive hold-to-reorder progress (0..1 over 1.2s) while Enter is held on Apps row
    LaunchedEffect(enterLongPressStartTime.value) {
        val start = enterLongPressStartTime.value ?: run {
            holdToReorderProgress.floatValue = 0f
            return@LaunchedEffect
        }
        repeat(25) {
            delay(50.milliseconds)
            holdToReorderProgress.floatValue = min(1f, (System.currentTimeMillis() - start) / 1200f)
        }
        holdToReorderProgress.floatValue = 0f
    }

    // CONSOLIDATED: UI state management effects (refresh hint, modal handling, navigation)
    LaunchedEffect(Unit) {
        // Effect for refresh hint timer
        launch {
            // collectLatest: leaving and coming back starts the time over
            snapshotFlow { uiState.showRefreshHint }
                .collectLatest { showRefreshHint ->
                    if (showRefreshHint) {
                        delay(3000.milliseconds)
                        uiState.showRefreshHint = false
                    }
                }
        }

        // Effect for modal state management
        launch {
            snapshotFlow { uiState.showRequestActionModal }
                .collect { showModal ->
                    if (!showModal) {
                        // Modal was just closed, temporarily ignore key events
                        uiState.ignoreKeyEvents = true
                        delay(300.milliseconds) // Match the modal exit animation duration
                        uiState.ignoreKeyEvents = false
                        mainFocusRequester.requestFocus()
                    }
                }
        }

        // Effect for handling navigation events
        launch {
            navController.currentBackStackEntryFlow.collect { backStackEntry ->
                if (backStackEntry.destination.route == "main") {
                    // Only reset focus if we're not returning from discovery
                    if (currentBackStackEntry != "discovery_to_main") {
                        val sliderId = selectedCustomSliderId.value
                        // The slider can be gone by now, e.g. after switching profiles
                        val sliderStillShown = allActiveRows.any { it is ActiveRow.Custom && it.sliderId == sliderId }
                        appFocusManager.setFocus(
                            AppFocusState.MainScreen(
                                if (sliderId != null && sliderStillShown) {
                                    MainScreenFocusState.CustomSliderItem(sliderId, selectedCustomSliderItemIndex.intValue)
                                } else {
                                    MainScreenFocusState.CategoryRow(selectedCategory.value)
                                }
                            )
                        )
                        mainFocusRequester.requestFocus()
                        if (selectedMediaIndex.value == -1) {
                            updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)
                        }
                        
                        if (BuildConfig.DEBUG) {
                            Log.d("MainScreen", "🔙 Back to main route, focusing category ${selectedCategory.value.name}")
                        }
                    } else if (BuildConfig.DEBUG) {
                        Log.d("MainScreen", "🔙 Back to main route from discovery - skipping focus reset")
                    }
                }
            }
        }
    }

    // Combined comprehensive effect for handling all currentBackStackEntry related logic
    LaunchedEffect(currentBackStackEntry) {
        // Log the current entry and refresh state immediately
        Log.d(
            "MainScreen",
            "🚀 NAVIGATION ENTRY: Processing $currentBackStackEntry with refreshRequired=${viewModel.refreshRequired().value}"
        )

        if (currentBackStackEntry == "discovery_to_main" || currentBackStackEntry == "details_to_main" || currentBackStackEntry == "settings_to_main") {

            // Common setup for both navigation types
            ScrollPositionManager.setPostNavigationState(true)

            // For discovery_to_main specifically with category cards - special handling
            if (currentBackStackEntry == "discovery_to_main" && isCategoryCardCategory(
                    selectedCategory.value
                )
            ) {
                // Force save the current index for this category to ensure it's available
                val categoryKey = "${selectedCategory.value.name}_index"

                // Get the current index or the saved index, whichever is higher
                val currentIndex = selectedMediaIndex.value
                val savedIndex = ScrollPositionManager.getUserIndex(categoryKey)
                val bestIndex = maxOf(currentIndex, savedIndex)

                // Save whichever index is highest to ensure we don't lose our position

                // Always use the forced save to ensure it overrides any automatic saves
                ScrollPositionManager.saveUserIndex(categoryKey, bestIndex)

                // Also update the selectedMediaIndex to ensure UI consistency
                if (bestIndex != currentIndex) {
                    selectedMediaIndex.value = bestIndex
                }

                // After saving, force the UI to respect this value
                forceUIUpdate()
                
                // Set focus to the specific media item to preserve selection
                appFocusManager.setFocus(
                    AppFocusState.MainScreen(
                        MainScreenFocusState.MediaItem(selectedCategory.value, bestIndex)
                    )
                )

                // CRITICAL SOLUTION:
                // Since previous approaches couldn't prevent index 0 from grabbing focus,
                // wait for a bit and then force the right index with a series of delayed corrections
                if (bestIndex > 0) {
                    // First attempt - after UI has settled
                    coroutineScope.launch {
                        delay(100.milliseconds)
                        // Only update if we have a valid saved index
                        updateSelectedIndex(
                            selectedCategory,
                            selectedMediaIndex,
                            bestIndex,
                            force = true
                        )
                        forceUIUpdate()

                        // Second attempt - a bit later to override any subsequent focus
                        delay(200.milliseconds)
                        updateSelectedIndex(
                            selectedCategory,
                            selectedMediaIndex,
                            bestIndex,
                            force = true
                        )
                        forceUIUpdate()

                        // Third attempt - final override after everything else is done
                        delay(500.milliseconds)
                        updateSelectedIndex(
                            selectedCategory,
                            selectedMediaIndex,
                            bestIndex,
                            force = true
                        )
                        forceUIUpdate()

                    }
                }
            }
            // For category cards (applies to both navigation scenarios)
            else if (isCategoryCardCategory(selectedCategory.value)) {
                val categoryKey = "${selectedCategory.value.name}_index"
                val savedIndex = ScrollPositionManager.getUserIndex(categoryKey)

                if (savedIndex >= 0) {
                    // Force the saved index to be selected

                    // Critical: Override the selection index immediately, BEFORE LazyRow composition
                    updateSelectedIndex(selectedCategory, selectedMediaIndex, savedIndex, force = true)
                    forceUIUpdate()

                    // After a brief delay, force it again to ensure it takes effect
                    coroutineScope.launch {
                        delay(100.milliseconds)
                        updateSelectedIndex(selectedCategory, selectedMediaIndex, savedIndex, force = true)
                        forceUIUpdate()

                    }
                }
            }

            // Ensure we restore proper selection state based on category type
            if (isCategoryCardCategory(selectedCategory.value)) {
                // For category card categories, make sure the selection type is CATEGORY_CARD
                setSelection(CategoryType.CATEGORY_CARD)

                // For discovery screen returns specifically, we need to update the selection with additional debug
                if (currentBackStackEntry == "discovery_to_main") {
                    // Force visual highlight update by triggering a counter update
                    forceUIUpdate()

                    if (BuildConfig.DEBUG) {
                        Log.d(
                            "MainScreen",
                            "🔍 Discovery->Main: initial forcing update for category card, index=${selectedMediaIndex.value}"
                        )
                    }

                    // Force carousel scroll to show the selected item
                    coroutineScope.launch {
                        delay(150.milliseconds) // Short delay to ensure state is updated

                        // Force a recomposition of the category rows
                        forceUIUpdate()

                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "MainScreen",
                                "🎯 Discovery->Main: second forcing selection update for category card at index ${selectedMediaIndex.value}"
                            )
                        }
                    }
                }

                if (BuildConfig.DEBUG) {
                    Log.d(
                        "MainScreen",
                        "🔢 Restored category card selection at index ${selectedMediaIndex.value} for ${selectedCategory.value.name}"
                    )
                }
            } else {
                // For media categories, make sure the selection type is MEDIA_CARD
                mediaState.selectedCategoryType = CategoryType.MEDIA

                if (BuildConfig.DEBUG) {
                    Log.d(
                        "MainScreen",
                        "🔢 Restored media selection at index ${selectedMediaIndex.value} for ${selectedCategory.value.name}"
                    )
                }
            }

            // Only refresh if a request was made
            if (viewModel.refreshRequired().value) {
                Log.d(
                    "MainScreen",
                    "🔄 Request was made, refreshing RECENT_REQUESTS category"
                )

                // Block key events until the refresh has landed. This waits for the refresh job
                // itself; it used to wait a fixed 2 s "for the server" plus 1.5 s for the load
                // (3.5 s with the D-pad dead) although Seerr saves a request before answering
                // and the request handler already refreshed this row when it succeeded.
                uiState.ignoreKeyEvents = true
                val refresh = viewModel.refreshCategoryWithForce(MediaCategory.RECENT_REQUESTS)

                coroutineScope.launch {
                    try {
                        // Capped at the old fixed wait: a slow or unreachable server must not
                        // leave the remote dead. A refresh still running lands in the row later.
                        if (withTimeoutOrNull(3500L) { refresh?.join(); true } == null) {
                            Log.w("MainScreen", "RECENT_REQUESTS refresh still running after 3.5 s; re-enabling keys")
                        }

                        // Force a final UI update
                        forceUIUpdate()

                        // If user is already on RECENT_REQUESTS, show the newest request first
                        if (selectedCategory.value == MediaCategory.RECENT_REQUESTS) {
                            val categoryResult = categoryData[MediaCategory.RECENT_REQUESTS]
                            if (categoryResult is ApiResult.Success) {
                                updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)
                                if (categoryResult.data.isNotEmpty()) {
                                    mediaState.selectedMedia = categoryResult.data[0]
                                }
                                forceUIUpdate()
                                Log.d("MainScreen", "🔄 Selection reset to show newest request")
                            }
                        }

                        Log.d("MainScreen", "✅ RECENT_REQUESTS refresh completed")
                    } catch (e: Exception) {
                        Log.e("MainScreen", "Error refreshing RECENT_REQUESTS: ${e.message}", e)
                    } finally {
                        // Re-enable key events
                        uiState.ignoreKeyEvents = false
                    }
                }

                // Clear the refresh required flag
                viewModel.clearRefreshRequired()
            }

            // Force an immediate update based on the current selection
            val category = selectedCategory.value
            val index = selectedMediaIndex.value

            if (isCategoryCardCategory(category)) {
                // For category cards, update the selection
                val categoryCardData = viewModel.categoryCardData.value[category]
                if (categoryCardData is ApiResult.Success) {
                    if (index >= 0 && index < categoryCardData.data.size) {
                        // Get the current card
                        val card = categoryCardData.data[index]

                        // Update the selected card
                        mediaState.selectedCategoryCard = card

                        // Update the view model's current media
                        val categoryMedia = viewModel.categoryCardToMedia(card)
                        viewModel.updateCurrentMedia(categoryMedia)

                        // Force details area to update
                        forceUIUpdate()

                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "MainScreen",
                                "🎯 Immediately restored category card selection on return: ${card.name}"
                            )
                        }
                    }
                }
            } else {
                // This is the existing code for regular media
                val currentCategoryData = categoryData[category]
                if (currentCategoryData is ApiResult.Success) {
                    if (index >= 0 && index < currentCategoryData.data.size) {
                        // Update selected media directly without waiting for recomposition
                        val media = currentCategoryData.data[index]
                        mediaState.selectedMedia = media

                        // Ensure correct selection type is set
                        if (isCategoryCardCategory(category)) {
                            mediaState.selectedCategoryType = CategoryType.CATEGORY_CARD
                        } else {
                            mediaState.selectedCategoryType = CategoryType.MEDIA
                        }

                        // Force details area to update
                        forceUIUpdate()

                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "MainScreen",
                                "🎯 Immediately restored selection on return from details: ${media.title ?: media.name}"
                            )
                        }
                    }
                }
            }

            // Add a brief delay before allowing scrolling animations
            // This helps prevent flickering when returning from details screen
            delay(300.milliseconds)

            // Log refresh status when returning from any screen for debugging
            Log.d(
                "MainScreen",
                "🚨 CHECKING REFRESH FLAG: refreshRequired=${viewModel.refreshRequired().value}"
            )

            // Only refresh if a request was made
        }
    }

    // OPTIMIZED: Combined category and selection type management
    LaunchedEffect(selectedCategory.value) {
        // Handle category changes
        if (selectedCategory.value != previousCategory.value) {
            // Get the category key for index storage
            val categoryKey = "${selectedCategory.value.name}_index"

            // Check if we came from DOWN navigation
            val fromDownNavigation = uiState.cameFromDownNavigation &&
                    (System.currentTimeMillis() - uiState.downNavigationTimestamp < 500)

            // Check if there's a saved index for this category
            val savedIndex = ScrollPositionManager.getUserIndex(categoryKey)

            // Only restore the saved index if NOT from DOWN navigation AND the category wasn't 
            // recently reset AND there's a valid-saved index greater than 0
            if (savedIndex > 0 && !fromDownNavigation) {
                if (BuildConfig.DEBUG) {
                    Log.d(
                        "MainScreen",
                        "🔢 Restored index $savedIndex for ${selectedCategory.value.name} during category switch"
                    )
                }
                updateSelectedIndex(selectedCategory, selectedMediaIndex, savedIndex, force = true)
            } else {
                // No saved index or category was reset or from DOWN navigation - use index 0
                updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)

                if (BuildConfig.DEBUG) {
                    if (fromDownNavigation) {
                        Log.d(
                            "MainScreen",
                            "🔄 Keeping index at 0 for ${selectedCategory.value.name} due to DOWN navigation"
                        )
                    }
                }
            }

            // Mark this category as navigated to for index protection
            ScrollPositionManager.markCategoryNavigated(categoryKey)

            previousCategory.value = selectedCategory.value

            // Update the selection type based on category type
            if (isCategoryCardCategory(selectedCategory.value)) {
                mediaState.selectedCategoryType = CategoryType.CATEGORY_CARD
            } else {
                mediaState.selectedCategoryType = CategoryType.MEDIA
            }

            // Reset the DOWN navigation flag after processing
            if (fromDownNavigation) {
                uiState.cameFromDownNavigation = false
            }
        }
    }

    // The highlighted custom slider item. The selection state below only tracks built-in rows, so
    // the details area and backdrop read this first.
    val focusedSliderMedia = selectedCustomSliderId.value?.let { sliderId ->
        (customSliderData[sliderId] as? ApiResult.Success)?.data?.getOrNull(selectedCustomSliderItemIndex.intValue)
    }

    // OPTIMIZED: Combined media selection effects into a single LaunchedEffect with multiple conditions
    LaunchedEffect(
        selectedCategory.value,
        selectedMediaIndex.value,
        categoryData,
        categoryCardData,
        forceDetailsUpdate.intValue
    ) {
        // 1. Handle regular media selection
        val currentCategoryData = categoryData[selectedCategory.value]
        if (!isCategoryCardCategory(selectedCategory.value) && currentCategoryData is ApiResult.Success) {
            val newMedia = currentCategoryData.data.getOrNull(selectedMediaIndex.value)

            // Add debug logging for selection updates
            if (BuildConfig.DEBUG) {
                Log.d(
                    "MainScreen",
                    "🔄 Selection check: category=${selectedCategory.value.name}, index=${selectedMediaIndex.value}, " +
                            "forceUpdate=${forceDetailsUpdate.intValue}, mediaListSize=${currentCategoryData.data.size}"
                )
                Log.d(
                    "MainScreen",
                    "🔄 Current media: ${mediaState.selectedMedia?.title ?: mediaState.selectedMedia?.name}, " +
                            "New media: ${newMedia?.title ?: newMedia?.name}"
                )
            }

            // Update selection when needed
            if (newMedia != null && (newMedia != mediaState.selectedMedia || forceDetailsUpdate.intValue > 0)) {
                if (BuildConfig.DEBUG) {
                    Log.d(
                        "MainScreen",
                        "✅ Updating selected media: ${mediaState.selectedMedia?.title ?: mediaState.selectedMedia?.name} -> ${newMedia.title ?: newMedia.name}"
                    )
                }
                // Save previous media
                // Store previous media if needed
                // Update selected media
                mediaState.selectedMedia = newMedia

                // Also update the ViewModel's currentSelectedMedia
                viewModel.updateCurrentMedia(newMedia)

                // Ensure correct selection type is set
                mediaState.selectedCategoryType = CategoryType.MEDIA
            }
        }

        // 2. Handle category card selection
        if (isCategoryCardCategory(selectedCategory.value)) {
            val currentCategoryCardData = categoryCardData[selectedCategory.value]
            if (currentCategoryCardData is ApiResult.Success) {
                val cardList = currentCategoryCardData.data
                if (cardList.isNotEmpty() && selectedMediaIndex.value < cardList.size) {
                    // Get the currently highlighted category card
                    val selectedCard = cardList[selectedMediaIndex.value]
                    // Update the selectedCategoryCard
                    mediaState.selectedCategoryCard = selectedCard
                    // Convert it to a Media object and update the ViewModel
                    val categoryMedia = viewModel.categoryCardToMedia(selectedCard)
                    viewModel.updateCurrentMedia(categoryMedia)

                    // Ensure the correct selection type is set
                    setSelection(CategoryType.CATEGORY_CARD)

                    if (BuildConfig.DEBUG) {
                        Log.d(
                            "MainScreen",
                            "🎭 Updating selected category card: ${selectedCard.name}, ${selectedCategory.value.name}, index=${selectedMediaIndex.value}"
                        )
                    }
                }
            }
        } else {
            // Clear the category card selection when not in a category card category
            mediaState.selectedCategoryCard = null
        }
    }

    // OPTIMIZED: Combined backdrop update effects
    LaunchedEffect(selectedCategory.value, mediaState.selectedMedia, mediaState.selectedCategoryCard) {
        if (BuildConfig.DEBUG) {
            Log.d(
                "MainScreen", "🔄 Selection change detected: category=${selectedCategory.value}, " +
                        "media=${mediaState.selectedMedia?.title ?: mediaState.selectedMedia?.name ?: "none"}, " +
                        "card=${mediaState.selectedCategoryCard?.name ?: "none"}"
            )
        }

        // Ensure backdrop is updated based on selection
        if (isCategoryCardCategory(selectedCategory.value) && mediaState.selectedCategoryCard != null) {
            // For category cards, create media representation
            val categoryMedia = viewModel.categoryCardToMedia(mediaState.selectedCategoryCard!!)
            viewModel.updateCurrentMedia(categoryMedia)
        } else if (mediaState.selectedMedia != null) {
            // For regular media
            viewModel.updateCurrentMedia(mediaState.selectedMedia)
        }
    }

    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) {
            // Refresh has completed; briefly show "Refreshed" message if the row is visible
            // and then hide the refresh row after a short delay
            selectedCategory.value = selectedCategory.value
            if (uiState.isRefreshRowVisible) {
                // Allow the "Refreshed" text to be visible before hiding
                delay(1500.milliseconds)
                uiState.isRefreshRowVisible = false
            }
        }
    }

    // Handle config navigation
    fun handleConfigNavigation() {
        navigationManager.navigateToConfig()
    }

    // Request focus to the main container when the screen is first composed
    LaunchedEffect(Unit) {
        // Request focus once to the main container
        mainFocusRequester.requestFocus()

        if (BuildConfig.DEBUG) {
            Log.d("MainScreen", "🎯 Requested focus to main container")
        }
    }

    // Set initial focus when data becomes available
    LaunchedEffect(allActiveRows, isInitialLoad, categoryData, currentBackStackEntry) {
        if (BuildConfig.DEBUG) {
            Log.d("MainScreen", "🔍 LaunchedEffect(initialFocus): currentBackStackEntry=$currentBackStackEntry, skipDiscovery=${currentBackStackEntry == "discovery_to_main"}, skipSettings=${currentBackStackEntry == "settings_to_main"}")
        }
        // Main can still be composed after navigating away: a cold-start deep link passes through
        // it on the way to its target and the rows finish loading during the exit transition.
        // Setting focus then would take it from the screen the deep link opened.
        if (navController.currentDestination?.route != "main") return@LaunchedEffect
        // Only set initial focus when we have data loaded and not in initial load state
        // Skip this logic when returning from discovery/settings/details to preserve restored focus state
        if (!isInitialLoad && allActiveRows.isNotEmpty() && currentBackStackEntry != "discovery_to_main" && currentBackStackEntry != "settings_to_main" && currentBackStackEntry != "details_to_main") {
            // Check if selectedCategory is null or not in visible categories
            val currentCategory = selectedCategory.value
            val shouldSetInitialFocus = currentCategory == MediaCategory.RECENTLY_ADDED || currentCategory !in visibleCategories
            if (BuildConfig.DEBUG) {
                Log.d("MainScreen", "🔍 LaunchedEffect(initialFocus): shouldSetInitialFocus=$shouldSetInitialFocus (currentCategory=$currentCategory)")
            }
            if (shouldSetInitialFocus) {
                if (BuildConfig.IS_LAUNCHER_BUILD) {
                    // Launcher: default to apps row when screen first loads
                    appFocusManager.setFocus(
                        AppFocusState.MainScreen(MainScreenFocusState.AppsRow(0))
                    )
                    if (BuildConfig.DEBUG) {
                        Log.d("MainScreen", "🚀 LAUNCHER: Initial focus set to Apps row")
                    }
                } else {
                    // Non-launcher: focus the first active row (standard or custom)
                    when (val firstRow = allActiveRows[0]) {
                        is ActiveRow.Standard -> {
                            val targetCategory = firstRow.category
                            if (targetCategory != selectedCategory.value) {
                                selectedCategory.value = targetCategory
                                updateSelectedIndex(selectedCategory, selectedMediaIndex, 0, force = true)
                            }
                            appFocusManager.setFocus(
                                AppFocusState.MainScreen(
                                    MainScreenFocusState.CategoryRow(targetCategory)
                                )
                            )
                        }
                        is ActiveRow.Custom -> {
                            selectedCustomSliderId.value = firstRow.sliderId
                            appFocusManager.setFocus(
                                AppFocusState.MainScreen(MainScreenFocusState.CustomSliderRow(firstRow.sliderId))
                            )
                        }
                    }
                    if (BuildConfig.DEBUG) {
                        val target = (allActiveRows.firstOrNull() as? ActiveRow.Standard)?.category ?: selectedCategory.value
                        Log.d("MainScreen", "🚀 NAVIGATION ENTRY: Initial focus set to first active row")
                        Log.d("MainScreen", "🔙 Back to main route, focusing $target")
                    }
                }
            }
        } else if (currentBackStackEntry == "discovery_to_main") {
            if (BuildConfig.DEBUG) {
                Log.d("MainScreen", "🚀 NAVIGATION ENTRY: Skipping initial focus setup - preserving restored focus state from discovery")
            }
        }
    }

    // Add lifecycle observer to detect when app comes back from background
    val lifecycleOwner = LocalLifecycleOwner.current

    // Keeps the Requests row current while home is the visible screen (STARTED): download
    // progress is patched into the cards in place, and requests made or deleted elsewhere
    // reload the row.
    val requestDownloadPollMs by viewModel.requestDownloadPollMs.collectAsState()
    LaunchedEffect(lifecycleOwner, requestDownloadPollMs) {
        val interval = requestDownloadPollMs ?: return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // Refresh first: coming back from details or another app should show current numbers.
            while (true) {
                viewModel.refreshRequestDownloads()
                delay(interval)
            }
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    // Clear any navigation locks when the app is resumed
                    // This prevents navigation from getting stuck in locked state
                    ScrollPositionManager.clearAllNavigationLocks()

                    // Also reset any UI state that might be blocking navigation
                    uiState.ignoreKeyEvents = false

                    // Launcher: reload installed apps so newly installed/removed apps appear.
                    // This runs on every resume, i.e. every time the user comes home from another
                    // app — the exact moment the window is being re-added and focused. Scanning
                    // PackageManager here synchronously blocked the main thread through that
                    // handoff; keep it on IO and publish the result when it lands.
                    if (BuildConfig.IS_LAUNCHER_BUILD) {
                        coroutineScope.launch {
                            val apps = loadInstalledTvAppsWithSavedOrder(context)
                            installedApps.clear()
                            installedApps.addAll(apps)
                        }
                    }

                    if (BuildConfig.DEBUG) {
                        Log.d("MainScreen", "🔄 App resumed, cleared navigation locks")
                    }
                }

                else -> { /* Ignore other lifecycle events */
                }
            }
        }

        // Register the observer
        lifecycleOwner.lifecycle.addObserver(observer)

        // Clean up when the composable leaves the composition
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Main UI container with centralized key handling
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(mainFocusRequester)
            .focusable()
    ) {
        // Backdrop with crossfade. The target is debounced: holding RIGHT used to start a
        // full-screen w1280 download, decode and crossfade for every card passed. Now only the
        // card focus settles on gets one; the first backdrop still shows immediately.
        val backdropTarget = focusedSliderMedia ?: currentCategoryMedia ?: mediaState.selectedMedia
        var settledBackdrop by remember { mutableStateOf(backdropTarget) }
        LaunchedEffect(backdropTarget) {
            if (settledBackdrop != null) delay(BACKDROP_SETTLE_DELAY)
            settledBackdrop = backdropTarget
        }
        Crossfade(
            targetState = settledBackdrop,
            modifier = Modifier.fillMaxSize(),
            label = ""
        ) { media -> MediaBackdrop(context, media, imageLoader) }
        // Drawn once over the crossfade rather than inside each backdrop layer.
        Box(modifier = Modifier.fillMaxSize().background(BackdropScrim).background(HeaderScrim))

        // Content: three regions – (1) Top bar in MainActivity, (2) Media details fixed height, (3) Rows fill rest
        Column(modifier = Modifier.fillMaxSize()) {
            RefreshStrip(visible = uiState.showRefreshHint || uiState.isRefreshRowVisible) {
                when {
                    uiState.stripShowsHint -> Text(
                        stringResource(id = R.string.mainScreen_pressUpToRefresh),
                        color = Color.White,
                        maxLines = 1
                    )
                    isRefreshing -> CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(24.dp)
                    )
                    else -> Text(stringResource(id = R.string.mainScreen_refreshed), color = Color.White)
                }
            }

            // Region 2: Media details – fixed height slot (content or empty when on apps row)
            val mediaToDisplay = if (selectedCustomSliderId.value != null) focusedSliderMedia else remember(
                selectedCategory.value,
                selectedMediaIndex.value,
                categoryCardData,
                categoryData,
                forceDetailsUpdate.intValue
            ) {
                // Get the currently selected category
                val currentCategory = selectedCategory.value

                // For CategoryCard categories, get the card at the current index
                if (isCategoryCardCategory(currentCategory)) {
                    val apiResult = categoryCardData[currentCategory]
                    if (apiResult is ApiResult.Success) {
                        val cardList = apiResult.data
                        // Ensure valid index before accessing the list
                        if (cardList.isNotEmpty() && selectedMediaIndex.value >= 0 && selectedMediaIndex.value < cardList.size) {
                            // Get the currently highlighted category card and convert to media
                            return@remember viewModel.categoryCardToMedia(cardList[selectedMediaIndex.value])
                        }
                    }
                    // Fallback to null if we can't get a card
                    null
                } else {
                    // For regular media categories, get the media at the current index
                    val apiResult = categoryData[currentCategory]
                    if (apiResult is ApiResult.Success) {
                        val mediaList = apiResult.data
                        // Ensure valid index before accessing the list
                        if (mediaList.isNotEmpty() && selectedMediaIndex.value >= 0 && selectedMediaIndex.value < mediaList.size) {
                            // Get the currently highlighted media
                            return@remember mediaList[selectedMediaIndex.value]
                        }
                    }
                    // Fallback to null if we can't get media
                    null
                }
            }

            Box(modifier = Modifier.height(MEDIA_DETAILS_AREA_HEIGHT)) {
                val showMediaDetails = !(BuildConfig.IS_LAUNCHER_BUILD && isOnAppsRow)
                if (showMediaDetails) {
                    val genreNames by viewModel.genreNames.collectAsState()
                    MediaDetailsArea(mediaToDisplay, genreNames, forceDetailsUpdate.intValue)
                }
            }

            val isInTopBarNow = remember(currentAppFocus) { currentAppFocus is AppFocusState.TopBar }
            if (BuildConfig.DEBUG) {
                Log.d("MainScreen", "➡️ Passing isInTopBar=$isInTopBarNow to ScrollableCategoriesSection (focus=$currentAppFocus)")
            }
            Box(modifier = Modifier.weight(1f)) {
                ScrollableCategoriesSection(
                    categories = visibleCategories.also {
                        if (BuildConfig.DEBUG) {
                            Log.d("MainScreen", "🎬 Rendering ScrollableCategoriesSection with ${it.size} categories + ${allActiveRows.count { r -> r is ActiveRow.Custom }} custom rows")
                        }
                    },
                    categoryData = categoryData,
                    categoryCardData = categoryCardData,
                    selectedCategory = selectedCategory,
                    selectedMediaIndex = selectedMediaIndex,
                    context = context,
                    imageLoader = imageLoader,
                    viewModel = viewModel,
                    isInTopBar = isInTopBarNow,
                    installedApps = if (BuildConfig.IS_LAUNCHER_BUILD) installedApps else null,
                    appsRowSelectedIndex = appsRowSelectedIndex,
                    isOnAppsRow = isOnAppsRow,
                    isReorderMode = isReorderMode.value,
                    holdToReorderProgress = holdToReorderProgress.floatValue,
                    allActiveRows = allActiveRows,
                    customSliderData = customSliderData,
                    selectedCustomSliderId = selectedCustomSliderId,
                    selectedCustomSliderItemIndex = selectedCustomSliderItemIndex,
                    discoverSliders = discoverSliders
                )
            }
        }

        // Add authentication error handler
        AuthenticationErrorHandler(
            isVisible = showAuthenticationError,
            onRetry = {
                viewModel.hideAuthenticationError()
                viewModel.retryLastAction()
            },
            onReconfigure = {
                viewModel.hideAuthenticationError()
                handleConfigNavigation()
            }
        )

        // Add RequestActionModal
        mediaState.selectedRequest?.let { request ->
            if (BuildConfig.DEBUG) {
                Log.d(
                    "MainScreen",
                    "🎬 Rendering modal for request ID: ${request.id}, Media TMDB ID: ${request.media.tmdbId}"
                )
            }
            val currentUserPermissions = viewModel.getCurrentUserPermissions() ?: 0
            val canDeleteRequest =
                remember(currentUserPermissions, request.requestedBy.id) {
                    CommonUtil.canDeleteRequest(
                        userPermissions = currentUserPermissions,
                        isRequestor =
                            viewModel.getCurrentUserId() == request.requestedBy.id,
                        isRequestPending = false
                    )
                }
            RequestActionModal(
                isVisible = uiState.showRequestActionModal,
                request = request,
                imageLoader = imageLoader,
                onDismiss = {
                    if (BuildConfig.DEBUG) {
                        Log.d("MainScreen", "🔚 Dismissing modal for request ID: ${request.id}")
                    }
                    uiState.showRequestActionModal = false
                    mediaState.selectedRequest =
                        null  // Reset the selected request when modal is dismissed
                    // Request focus back to main screen after modal is dismissed
                    mainFocusRequester.requestFocus()
                },
                onDelete = {
                    coroutineScope.launch {
                        viewModel.deleteRequest(request.id)
                        uiState.showRequestActionModal = false
                        viewModel.refreshCategory(MediaCategory.RECENT_REQUESTS)
                    }
                },
                onMediaClick = { mediaId, mediaType ->
                    uiState.showRequestActionModal = false
                    navigationManager.navigateToDetails(mediaId, mediaType)
                },
                canDeleteRequest = canDeleteRequest,
                viewModel = viewModel,
                initialMediaDetails = mediaState.preloadedMediaDetails
            )
        }
    }

    // CONSOLIDATED: Timeout management for various UI flags
    LaunchedEffect(uiState.cameFromDownNavigation, uiState.ignoreKeyEvents) {
        when {
            uiState.cameFromDownNavigation -> {
                // Keep the flag active for 1 second to ensure effects complete
                delay(1000.milliseconds)
                uiState.cameFromDownNavigation = false
                
                if (BuildConfig.DEBUG) {
                    Log.d("MainScreen", "🔄 Reset DOWN navigation flag (1 second timeout)")
                }
            }
            uiState.ignoreKeyEvents -> {
                // Safety timeout - never block key events for more than 300 ms
                delay(300.milliseconds)
                if (uiState.ignoreKeyEvents) {
                    uiState.ignoreKeyEvents = false
                    if (BuildConfig.DEBUG) {
                        Log.d("MainScreen", "⚠️ SAFETY: Reset ignoreKeyEvents flag after 300 ms timeout")
                    }
                }
            }
        }
    }
}

// Gets or creates a row's selected-index state. A plain (non-composable) function, so the state
// it creates for the remembered selectedMediaIndices map isn't flagged as unremembered by lint.
internal fun MutableMap<MediaCategory, MutableState<Int>>.indexStateFor(category: MediaCategory): MutableState<Int> =
    getOrPut(category) { mutableIntStateOf(0) }
