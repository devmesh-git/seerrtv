package ca.devmesh.seerrtv.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.data.SeerrApiService
import ca.devmesh.seerrtv.data.getCustomSliderMedia
import ca.devmesh.seerrtv.data.getDiscoverSliders
import ca.devmesh.seerrtv.data.getMovieGenreSlider
import ca.devmesh.seerrtv.data.getMovieGenresForFilters
import ca.devmesh.seerrtv.data.getNetworks
import ca.devmesh.seerrtv.data.getStudios
import ca.devmesh.seerrtv.data.getTVGenreSlider
import ca.devmesh.seerrtv.data.getTVGenresForFilters
import ca.devmesh.seerrtv.data.getWatchlist
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.TAG
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import ca.devmesh.seerrtv.model.*
import kotlinx.coroutines.flow.*

// Home-screen rows for SeerrViewModel: the initial load, Seerr's discover sliders, and
// refreshing a row (including the forced refreshes after a request or deletion).

fun SeerrViewModel.loadAllCategories() {
    // The splash may already have started this load right after sign-in. Cancelling it here
    // (as MainScreen's own call used to) would drop its in-flight rows, so leave it running
    // unless a refresh was asked for.
    if (activeJobs["loadAll"]?.isActive == true && !_needsRefresh.value) return
    // Cancel any existing load job
    activeJobs["loadAll"]?.cancel()

    setLastAction {
        if (!initialLoadDone || _needsRefresh.value) {
            activeJobs["loadAll"] = viewModelScope.launch {
                try {
                    // Fetch server sliders first so custom rows are known before rendering
                    launch { loadDiscoverSliders() }
                    launch { loadGenreNames() }
                    launch { refreshWatchlistMembership() }

                    // Load categories in the specified order
                    listOf(
                MediaCategory.RECENTLY_ADDED,
                MediaCategory.RECENT_REQUESTS,
                MediaCategory.TRENDING,
                MediaCategory.POPULAR_MOVIES,
                MediaCategory.WATCHLIST,
                MediaCategory.MOVIE_GENRES,
                MediaCategory.UPCOMING_MOVIES,
                MediaCategory.STUDIOS,
                MediaCategory.POPULAR_SERIES,
                MediaCategory.SERIES_GENRES,
                MediaCategory.UPCOMING_SERIES,
                MediaCategory.NETWORKS
                    ).forEach { category ->
                        launch {
                            try {
                                when (category) {
                                    // Load traditional media categories
                                    MediaCategory.RECENTLY_ADDED,
                                    MediaCategory.RECENT_REQUESTS,
                                    MediaCategory.TRENDING,
                                    MediaCategory.POPULAR_MOVIES,
                                    MediaCategory.WATCHLIST,
                                    MediaCategory.UPCOMING_MOVIES,
                                    MediaCategory.POPULAR_SERIES,
                                    MediaCategory.UPCOMING_SERIES -> {
                                        loadCategory(category, forceRefresh = true)
                                    }

                                    // Load new category card categories
                                    MediaCategory.MOVIE_GENRES,
                                    MediaCategory.SERIES_GENRES,
                                    MediaCategory.STUDIOS,
                                    MediaCategory.NETWORKS -> {
                                        loadCategoryCards(category, forceRefresh = true)
                                    }
                                }
                            } catch (e: Exception) {
                                Log.e(
                                    "SeerrTV",
                                    "Error loading category $category: ${e.message}"
                                )
                            }
                        }
                    }
                    initialLoadDone = true
                    _isInitialLoad.value = false
                    _needsRefresh.value = false
                } catch (e: Exception) {
                    Log.e("SeerrTV", "Error in loadAllCategories: ${e.message}")
                }
            }
        } else {
            Log.d("SeerrTV", "Skipping loadAllCategories - data already loaded")
        }
    }
}

/** On failure the previous names stay: the home header then just leaves unknown genres out. */
private suspend fun SeerrViewModel.loadGenreNames() = coroutineScope {
    val lists = listOf(
        async { apiService.getMovieGenresForFilters(context) },
        async { apiService.getTVGenresForFilters(context) }
    ).awaitAll()
    val names = lists.filterIsInstance<ApiResult.Success<List<SeerrApiService.GenreResponse>>>()
        .flatMap { it.data }
        .associate { it.id to it.name }
    if (names.isNotEmpty()) _genreNames.value += names
}

private suspend fun SeerrViewModel.loadDiscoverSliders() {
    try {
        when (val result = apiService.getDiscoverSliders()) {
            is ApiResult.Success -> {
                // Always respect the server's order and enabled flags
                val ordered = result.data.sortedBy { it.order }
                _discoverSliders.value = ordered

                // Optionally cache custom slider metadata locally so we can still
                // show labels if we start up offline. This cache is informational
                // only and does NOT drive ordering or enabled state.
                ordered.filter { !it.isBuiltIn }.forEach { slider ->
                    val categoryId = slider.categoryId
                    ca.devmesh.seerrtv.util.SharedPreferencesUtil.saveCustomSliderMeta(
                        context = context,
                        categoryId = categoryId,
                        title = slider.title ?: categoryId,
                        typeValue = slider.type.value,
                        data = slider.data
                    )
                }

                // Load content for each enabled custom slider
                ordered
                    .filter { !it.isBuiltIn && it.enabled && it.data != null }
                    .forEach { slider ->
                        viewModelScope.launch {
                            loadCustomSlider(slider.id, forceRefresh = true)
                        }
                    }
                Log.d(TAG, "Loaded ${ordered.size} discover sliders (${ordered.count { !it.isBuiltIn }} custom)")
            }
            is ApiResult.Error -> {
                Log.w(TAG, "Failed to load discover sliders: ${result.exception.message}")
            }
            else -> {}
        }
    } catch (e: Exception) {
        Log.e(TAG, "Error loading discover sliders: ${e.message}")
    }
}

/**
 * Loads or refreshes media content for a single custom discover slider row.
 *
 * @param sliderId The server-assigned slider ID
 * @param forceRefresh When true, clears existing data and reloads from page 1
 * @param loadMore When true, appends the next page of results
 */
fun SeerrViewModel.loadCustomSlider(sliderId: Int, forceRefresh: Boolean = false, loadMore: Boolean = false) {
    val slider = _discoverSliders.value.firstOrNull { it.id == sliderId } ?: return
    if (slider.data == null) return

    val now = System.currentTimeMillis()
    val lastUpdate = customSliderCacheTimestamps[sliderId] ?: 0L
    val cacheExpired = (now - lastUpdate) > TimeUnit.MINUTES.toMillis(5)

    if (!loadMore && !forceRefresh && !cacheExpired && _customSliderData.value[sliderId] is ApiResult.Success) {
        return
    }

    if (customSliderLoadingState[sliderId] == true && !forceRefresh) return
    customSliderLoadingState[sliderId] = true

    viewModelScope.launch {
        try {
            if (forceRefresh) {
                customSliderMediaLists[sliderId]?.clear()
            }

            val result = apiService.getCustomSliderMedia(slider, reset = forceRefresh, loadMore = loadMore)

            when (result) {
                is ApiResult.Success -> {
                    val mediaList = customSliderMediaLists.getOrPut(sliderId) { mutableListOf() }
                    if (!loadMore) {
                        mediaList.clear()
                        mediaList.addAll(result.data.results)
                    } else {
                        val existingIds = mediaList.map { it.id }.toSet()
                        mediaList.addAll(result.data.results.filter { it.id !in existingIds })
                    }
                    customSliderCacheTimestamps[sliderId] = System.currentTimeMillis()
                    _customSliderData.value = _customSliderData.value.toMutableMap().apply {
                        put(sliderId, ApiResult.Success(mediaList.toList(), result.paginationInfo))
                    }
                    Log.d(TAG, "Custom slider $sliderId (${slider.title}): loaded ${mediaList.size} items")
                }
                is ApiResult.Error -> {
                    if (!loadMore) {
                        _customSliderData.value = _customSliderData.value.toMutableMap().apply {
                            put(sliderId, result)
                        }
                    }
                    Log.e(TAG, "Error loading custom slider $sliderId: ${result.exception.message}")
                }
                else -> {}
            }
        } catch (e: Exception) {
            Log.e(TAG, "Exception loading custom slider $sliderId: ${e.message}")
        } finally {
            customSliderLoadingState[sliderId] = false
        }
    }
}

/** Returns true if the given custom slider currently has a load-more in progress. */
fun SeerrViewModel.isLoadingMoreCustomSlider(sliderId: Int): Boolean =
    customSliderLoadingState[sliderId] == true

fun SeerrViewModel.refreshAllCategories() {
    setLastAction {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                // First, refresh the list of discover sliders from the server so any
                // new/removed/reordered sliders are reflected before we reload data.
                loadDiscoverSliders()
                launch { loadGenreNames() }
                launch { refreshWatchlistMembership() }

                // Clear all loading states
                categoryLoadingState.clear()

                // Refresh categories in the specified order
                listOf(
                    MediaCategory.RECENTLY_ADDED,
                    MediaCategory.RECENT_REQUESTS,
                    MediaCategory.TRENDING,
                    MediaCategory.POPULAR_MOVIES,
                    MediaCategory.WATCHLIST,
                    MediaCategory.MOVIE_GENRES,
                    MediaCategory.UPCOMING_MOVIES,
                    MediaCategory.STUDIOS,
                    MediaCategory.POPULAR_SERIES,
                    MediaCategory.SERIES_GENRES,
                    MediaCategory.UPCOMING_SERIES,
                    MediaCategory.NETWORKS
                ).forEach { category ->
                    launch {
                        try {
                            categoryLoadingState[category] = true
                            when (category) {
                                // Refresh traditional media categories
                                MediaCategory.RECENTLY_ADDED,
                                MediaCategory.RECENT_REQUESTS,
                                MediaCategory.TRENDING,
                                    MediaCategory.POPULAR_MOVIES,
                                    MediaCategory.WATCHLIST,
                                MediaCategory.UPCOMING_MOVIES,
                                MediaCategory.POPULAR_SERIES,
                                MediaCategory.UPCOMING_SERIES -> {
                                    loadCategory(category, forceRefresh = true)
                                }

                                // Refresh new category card categories
                                MediaCategory.MOVIE_GENRES,
                                MediaCategory.SERIES_GENRES,
                                MediaCategory.STUDIOS,
                                MediaCategory.NETWORKS -> {
                                    loadCategoryCards(category, forceRefresh = true)
                                }
                            }
                        } finally {
                            categoryLoadingState[category] = false
                        }
                    }
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }
}

/**
 * Refreshes a specific category
 * This could be called by UI actions or programmatically
 */
fun SeerrViewModel.refreshCategory(category: MediaCategory) {
    setLastAction {
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                categoryLoadingState[category] = true
                when (category) {
                    // Refresh traditional media category
                    MediaCategory.RECENTLY_ADDED,
                    MediaCategory.RECENT_REQUESTS,
                    MediaCategory.TRENDING,
                                    MediaCategory.POPULAR_MOVIES,
                                    MediaCategory.WATCHLIST,
                    MediaCategory.UPCOMING_MOVIES,
                    MediaCategory.POPULAR_SERIES,
                    MediaCategory.UPCOMING_SERIES -> {
                        loadCategory(category, forceRefresh = true)
                    }

                    // Refresh new category card category
                    MediaCategory.MOVIE_GENRES,
                    MediaCategory.SERIES_GENRES,
                    MediaCategory.STUDIOS,
                    MediaCategory.NETWORKS -> {
                        loadCategoryCards(category, forceRefresh = true)
                    }
                }
            } finally {
                categoryLoadingState[category] = false
                _isRefreshing.value = false
            }
        }
    }
}

/**
 * Refreshes [category] from page 1 with its data cleared first (used after a request is
 * made, deleted or approved). Returns the job, so a caller can wait for the fresh data.
 *
 * Several paths ask for this after one action (the request handler, the request view model,
 * home on return). If a refresh of the category is already running, one more run is queued
 * after it rather than starting a second refresh alongside it; further calls share that
 * queued run.
 */
fun SeerrViewModel.refreshCategoryWithForce(category: MediaCategory?): Job? {
    if (category == null) {
        // Handle null case - just clear any current reset event
        _carouselResetEvents.value = null
        return null
    }

    val running = forcedRefreshJobs[category]?.takeIf { it.isActive }
    if (running != null) {
        if (!forcedRefreshQueued.add(category)) return running
        return viewModelScope.launch {
            running.join()
            forcedRefreshQueued.remove(category)
            runForcedRefresh(category)
        }.also { forcedRefreshJobs[category] = it }
    }
    return viewModelScope.launch { runForcedRefresh(category) }
        .also { forcedRefreshJobs[category] = it }
}

private suspend fun SeerrViewModel.runForcedRefresh(category: MediaCategory) {
    if (BuildConfig.DEBUG) {
        Log.d("SeerrTV", "🔄 Performing forced refresh for ${category.name}")
    }

    try {
        // First notify UI that we're loading
        _categoryData.value = _categoryData.value.toMutableMap().apply {
            put(category, ApiResult.Loading)
        }

        // Clear existing data completely and remove from cacheTimestamps
        clearCategoryData(category)
        cacheTimestamps.remove(category)

        // Reset API pagination
        resetApiPagination(category)

        // Force a carousel reset first to make sure the view is clean
        forceCarouselReset(category, animate = true)

        // Small delay to ensure reset is processed
        delay(200.milliseconds)

        // Load and wait for it. (This used to start refreshCategory, which only launches the
        // load, and then guess with a fixed 500 ms delay.)
        loadForcedRefresh(category)

        // Still empty: try once more
        if (categoryMediaLists[category]?.isEmpty() == true) {
            if (BuildConfig.DEBUG) {
                Log.d(
                    "SeerrTV",
                    "⚠️ No data loaded after refresh for ${category.name}, retrying..."
                )
            }
            loadForcedRefresh(category)
        }

        // Final force carousel update and reset to ensure UI is updated
        _carouselUpdates.value = CarouselUpdateEvent(
            category = category,
            itemsBefore = 0,
            itemsAfter = categoryMediaLists[category]?.size ?: 0
        )

        // Also force a final carousel reset
        forceCarouselReset(category, animate = true)

        if (BuildConfig.DEBUG) {
            Log.d("SeerrTV", "✅ Forced refresh completed for ${category.name}")
            Log.d(
                "SeerrTV",
                "📊 Category now has ${categoryMediaLists[category]?.size ?: 0} items"
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("SeerrTV", "Error during forced refresh of ${category.name}: ${e.message}", e)
    }
}

private suspend fun SeerrViewModel.loadForcedRefresh(category: MediaCategory) {
    categoryLoadingState[category] = true
    try {
        when (category) {
            MediaCategory.MOVIE_GENRES,
            MediaCategory.SERIES_GENRES,
            MediaCategory.STUDIOS,
            MediaCategory.NETWORKS -> loadCategoryCards(category, forceRefresh = true)
            else -> loadCategory(category, forceRefresh = true)
        }
    } finally {
        categoryLoadingState[category] = false
    }
}

/**
 * Resets the API pagination for a specific category
 * This ensures the next API call starts from page 1
 */
/**
 * Puts a home row's pagination back to page 1 without fetching anything. This used to
 * "reset" by fetching page 1 and throwing the result away; every caller reloads the row
 * with forceRefresh straight afterwards, which fetches page 1 itself.
 */
fun SeerrViewModel.resetApiPagination(category: MediaCategory) {
    if (BuildConfig.DEBUG) {
        Log.d("SeerrTV", "🔄 Resetting API pagination for ${category.name}")
    }
    val key = when (category) {
        MediaCategory.RECENTLY_ADDED -> "media"
        MediaCategory.RECENT_REQUESTS -> "request"
        MediaCategory.POPULAR_MOVIES -> "discover/movies"
        MediaCategory.WATCHLIST -> "discover/watchlist"
        MediaCategory.TRENDING -> "discover/trending"
        MediaCategory.UPCOMING_MOVIES -> apiService.upcomingMoviesEndpoint()
        MediaCategory.POPULAR_SERIES -> "discover/tv"
        MediaCategory.UPCOMING_SERIES -> apiService.upcomingSeriesEndpoint()
        // Card rows: their forced reload also passes reset = true, which clears their caches.
        MediaCategory.MOVIE_GENRES -> "discover/genreslider/movie"
        MediaCategory.SERIES_GENRES -> "discover/genreslider/tv"
        MediaCategory.STUDIOS -> "studios"
        MediaCategory.NETWORKS -> "networks"
    }
    apiService.resetPaginationState(key)
}

internal suspend fun SeerrViewModel.loadCategory(
    category: MediaCategory,
    forceRefresh: Boolean = false,
    loadMore: Boolean = false
) {
    val categoryTitle = getCategoryTitle(context, category)
    val currentTime = System.currentTimeMillis()
    val lastUpdateTime = cacheTimestamps[category] ?: 0L
    val cacheExpired = (currentTime - lastUpdateTime) > TimeUnit.MINUTES.toMillis(5)

    // Skip cache check if we're loading more data for pagination
    if (!loadMore) {
        if (forceRefresh) {
            // Clear existing data for this category
            if (BuildConfig.DEBUG) {
                Log.d(
                    "SeerrTV",
                    "🗑️ Force refresh: Clearing existing data for $categoryTitle (current size: ${categoryMediaLists[category]?.size ?: 0})"
                )
            }
            categoryMediaLists[category]?.clear()
            // No separate pagination reset: the fetch below passes reset = forceRefresh.
            // (A throwaway getRecentlyAdded/getRequests call used to do it, which doubled
            // /media and /request on every launch.)
        } else if (!cacheExpired && _categoryData.value[category] is ApiResult.Success) {
            Log.d("SeerrTV", "Category $categoryTitle cache is still valid, skipping")
            return
        }
    }

    Log.d(
        "SeerrTV",
        "Loading category: $categoryTitle (forceRefresh: $forceRefresh, loadMore: $loadMore)"
    )

    // Keep existing data while loading more
    if (loadMore && _categoryData.value[category] is ApiResult.Success) {
        val currentData = _categoryData.value[category] as ApiResult.Success
        _categoryData.value = _categoryData.value.toMutableMap().apply {
            put(category, ApiResult.Success(currentData.data, currentData.paginationInfo))
        }
    }

    try {
        val result = when (category) {
            MediaCategory.RECENTLY_ADDED -> fetchRecentlyAdded(forceRefresh)
            MediaCategory.RECENT_REQUESTS -> fetchRecentRequests(forceRefresh)
            MediaCategory.POPULAR_MOVIES -> apiService.discoverMovies(reset = forceRefresh)
            MediaCategory.WATCHLIST -> apiService.getWatchlist(reset = forceRefresh)
            MediaCategory.TRENDING -> apiService.getTrending(reset = forceRefresh)
            MediaCategory.UPCOMING_MOVIES -> apiService.getUpcomingMovies(reset = forceRefresh)
            MediaCategory.POPULAR_SERIES -> apiService.getPopularSeries(reset = forceRefresh)
            MediaCategory.UPCOMING_SERIES -> apiService.getUpcomingSeries(reset = forceRefresh)
            else -> throw IllegalArgumentException("Category $category should not be processed by loadCategory. Use loadCategoryCards instead.")
        }

        when (result) {
            is ApiResult.Success<*> -> {
                val mediaList = categoryMediaLists.getOrPut(category) { mutableListOf() }

                when (val data = result.data) {
                    is List<*> -> {
                        if (data.all { it is Media }) {
                            if (!loadMore) {
                                if (BuildConfig.DEBUG) {
                                    Log.d(
                                        "SeerrTV",
                                        "📋 INITIAL LOAD: Category $categoryTitle - clearing list and adding ${data.size} items"
                                    )
                                }
                                mediaList.clear()
                                val loaded = data.filterIsInstance<Media>()
                                mediaList.addAll(
                                    if (category == MediaCategory.RECENT_REQUESTS) {
                                        RequestDownloads.downloadingFirst(loaded)
                                    } else loaded
                                )
                            } else {
                                // Filter out duplicates when loading more
                                val existingIds = mediaList.map { it.id }.toSet()
                                val newItems = data.filterIsInstance<Media>()
                                    .filter { it.id !in existingIds }

                                // Debug logging for filtered duplicates
                                if (BuildConfig.DEBUG) {
                                    if (newItems.size < data.size) {
                                        Log.d(
                                            "SeerrTV",
                                            "⚠️ Filtered out ${data.size - newItems.size} duplicate items in $categoryTitle"
                                        )
                                    }
                                    Log.d(
                                        "SeerrTV",
                                        "📋 LOAD MORE: Category $categoryTitle - adding ${newItems.size} items to existing ${mediaList.size}"
                                    )
                                }

                                mediaList.addAll(newItems)
                            }
                        } else {
                            throw IllegalStateException("List contains non-Media elements")
                        }
                    }

                    is PaginatedMediaResponse -> {
                        if (!loadMore) {
                            if (BuildConfig.DEBUG) {
                                Log.d(
                                    "SeerrTV",
                                    "📋 INITIAL LOAD: Category $categoryTitle - clearing list and adding ${data.results.size} items from PaginatedResponse"
                                )
                            }
                            mediaList.clear()
                            mediaList.addAll(data.results)
                        } else {
                            // Filter out duplicates when loading more
                            val existingIds = mediaList.map { it.id }.toSet()
                            val newItems = data.results.filter { it.id !in existingIds }

                            // Debug logging for filtered duplicates
                            if (BuildConfig.DEBUG) {
                                if (newItems.size < data.results.size) {
                                    Log.d(
                                        "SeerrTV",
                                        "⚠️ Filtered out ${data.results.size - newItems.size} duplicate items in $categoryTitle"
                                    )
                                }
                                Log.d(
                                    "SeerrTV",
                                    "📋 LOAD MORE: Category $categoryTitle - adding ${newItems.size} items to existing ${mediaList.size}"
                                )
                            }

                            mediaList.addAll(newItems)
                        }
                    }

                    else -> throw IllegalStateException("Unexpected data type: ${data!!::class.java}")
                }

                if (BuildConfig.DEBUG) {
                    Log.d(
                        "SeerrTV",
                        "📦 FINAL: Category $categoryTitle now has ${mediaList.size} items"
                    )
                }

                _categoryData.value = _categoryData.value.toMutableMap().apply {
                    put(category, ApiResult.Success(mediaList.toList(), result.paginationInfo))
                }
                if (category == MediaCategory.RECENT_REQUESTS) {
                    _requestDownloadPollMs.value = RequestDownloads.pollIntervalForRow(mediaList)
                    // A fresh first page holds whatever changed on the server.
                    if (!loadMore) _requestsRowStale.value = false
                }
                if (category == MediaCategory.WATCHLIST) {
                    syncWatchlistMembershipFromMediaList(mediaList)
                }
                if (BuildConfig.DEBUG) {
                    Log.d(
                        "SeerrTV",
                        "🔄 Updated _categoryData for $categoryTitle, total categories: ${_categoryData.value.size}"
                    )
                    Log.d(
                        "SeerrTV",
                        "🔄 Current categoryData keys: ${_categoryData.value.keys.map { it.name }}"
                    )
                }
                cacheTimestamps[category] = System.currentTimeMillis()
            }

            is ApiResult.Error -> {
                Log.e(
                    "SeerrTV",
                    "Error loading category $categoryTitle: ${result.exception.message}"
                )
                if (handleApiError(result.exception, result.statusCode)) {
                    authErrorState.showError()
                }
                if (!loadMore) {
                    _categoryData.value =
                        _categoryData.value.toMutableMap().apply { put(category, result) }
                }
            }

            is ApiResult.Loading -> {
                Log.d("SeerrTV", "Category $categoryTitle still loading")
                if (!loadMore) {
                    _categoryData.value =
                        _categoryData.value.toMutableMap().apply { put(category, result) }
                }
            }
        }
    } catch (e: Exception) {
        // Cancelled, not failed: rethrow instead of surfacing it as an error.
        currentCoroutineContext().ensureActive()
        Log.e("SeerrTV", "Error loading category $categoryTitle: ${e.message}")
        if (handleApiError(e)) {
            authErrorState.showError()
        }
        if (!loadMore) {
            _categoryData.value =
                _categoryData.value.toMutableMap().apply { put(category, ApiResult.Error(e)) }
        }
    }
}

internal suspend fun SeerrViewModel.loadCategoryCards(
    category: MediaCategory,
    forceRefresh: Boolean = false,
    loadMore: Boolean = false
) {
    val categoryTitle = getCategoryTitle(context, category)
    val currentTime = System.currentTimeMillis()
    val lastUpdateTime = cacheTimestamps[category] ?: 0L
    val cacheExpired = (currentTime - lastUpdateTime) > TimeUnit.MINUTES.toMillis(5)

    // Skip cache check if we're loading more data for pagination
    if (!loadMore) {
        if (forceRefresh) {
            // Clear existing data for this category
            categoryCardLists[category]?.clear()
        } else if (!cacheExpired && _categoryCardData.value[category] is ApiResult.Success) {
            Log.d("SeerrTV", "Category cards $categoryTitle cache is still valid, skipping")
            return
        }
    }

    Log.d(
        "SeerrTV",
        "Loading category cards: $categoryTitle (forceRefresh: $forceRefresh, loadMore: $loadMore)"
    )

    try {
        val result = when (category) {
            MediaCategory.MOVIE_GENRES -> apiService.getMovieGenreSlider(
                context,
                reset = forceRefresh,
                loadMore = loadMore
            )

            MediaCategory.SERIES_GENRES -> apiService.getTVGenreSlider(
                context,
                reset = forceRefresh,
                loadMore = loadMore
            )

            MediaCategory.STUDIOS -> apiService.getStudios(
                reset = forceRefresh,
                loadMore = loadMore
            )

            MediaCategory.NETWORKS -> apiService.getNetworks(
                reset = forceRefresh,
                loadMore = loadMore
            )

            else -> throw IllegalArgumentException("Category $category is not a category card type")
        }

        when (result) {
            is ApiResult.Success<*> -> {
                val cardList = categoryCardLists.getOrPut(category) { mutableListOf() }

                when (val data = result.data) {
                    is List<*> -> {
                        // Create a set to track used backdrops for this category
                        val usedBackdrops = mutableSetOf<String>()

                        val categoryCards = data.mapNotNull { item ->
                            when (category) {
                                MediaCategory.MOVIE_GENRES -> {
                                    val genre = item as? SeerrApiService.GenreResponse
                                    genre?.let {
                                        // Get available backdrops that haven't been used yet
                                        val availableBackdrops =
                                            it.backdrops.filterNot { backdrop ->
                                                backdrop in usedBackdrops || backdrop.isBlank()
                                            }

                                        // Pick a random backdrop or fall back to first if all are used
                                        val selectedBackdrop = when {
                                            availableBackdrops.isNotEmpty() -> {
                                                // Pick random backdrop from available ones
                                                availableBackdrops.random().also { backdrop ->
                                                    usedBackdrops.add(backdrop)
                                                }
                                            }

                                            it.backdrops.isNotEmpty() -> {
                                                // Fall back to first backdrop if all are used
                                                it.backdrops.first()
                                            }

                                            else -> null
                                        }

                                        CategoryCard(
                                            id = it.id,
                                            name = it.name,
                                            type = category,
                                            imagePath = selectedBackdrop,
                                            discoveryType = DiscoveryType.MOVIE_GENRE
                                        )
                                    }
                                }

                                MediaCategory.SERIES_GENRES -> {
                                    val genre = item as? SeerrApiService.GenreResponse
                                    genre?.let {
                                        // Get available backdrops that haven't been used yet
                                        val availableBackdrops =
                                            it.backdrops.filterNot { backdrop ->
                                                backdrop in usedBackdrops || backdrop.isBlank()
                                            }

                                        // Pick a random backdrop or fall back to first if all are used
                                        val selectedBackdrop = when {
                                            availableBackdrops.isNotEmpty() -> {
                                                // Pick random backdrop from available ones
                                                availableBackdrops.random().also { backdrop ->
                                                    usedBackdrops.add(backdrop)
                                                }
                                            }

                                            it.backdrops.isNotEmpty() -> {
                                                // Fall back to first backdrop if all are used
                                                it.backdrops.first()
                                            }

                                            else -> null
                                        }

                                        CategoryCard(
                                            id = it.id,
                                            name = it.name,
                                            type = category,
                                            imagePath = selectedBackdrop,
                                            discoveryType = DiscoveryType.SERIES_GENRE
                                        )
                                    }
                                }

                                MediaCategory.STUDIOS -> {
                                    val studio = item as? SeerrApiService.StudioResponse
                                    studio?.let {
                                        CategoryCard(
                                            id = it.id,
                                            name = it.name,
                                            type = category,
                                            imagePath = it.logoPath,
                                            discoveryType = DiscoveryType.STUDIO
                                        )
                                    }
                                }

                                MediaCategory.NETWORKS -> {
                                    val network = item as? SeerrApiService.NetworkResponse
                                    network?.let {
                                        CategoryCard(
                                            id = it.id,
                                            name = it.name,
                                            type = category,
                                            imagePath = it.logoPath,
                                            discoveryType = DiscoveryType.NETWORK
                                        )
                                    }
                                }
                            }
                        }

                        if (!loadMore) {
                            if (BuildConfig.DEBUG) {
                                Log.d(
                                    "SeerrTV",
                                    "📋 INITIAL LOAD: Category $categoryTitle - clearing list and adding ${categoryCards.size} cards"
                                )
                            }
                            cardList.clear()
                            cardList.addAll(categoryCards)
                        } else {
                            // Filter out duplicates when loading more
                            val existingIds = cardList.map { it.id }.toSet()
                            val newCards = categoryCards.filter { it.id !in existingIds }

                            if (BuildConfig.DEBUG) {
                                if (newCards.size < categoryCards.size) {
                                    Log.d(
                                        "SeerrTV",
                                        "⚠️ Filtered out ${categoryCards.size - newCards.size} duplicate cards in $categoryTitle"
                                    )
                                }
                                Log.d(
                                    "SeerrTV",
                                    "📋 LOAD MORE: Category $categoryTitle - adding ${newCards.size} cards to existing ${cardList.size}"
                                )
                            }

                            cardList.addAll(newCards)
                        }
                    }

                    else -> throw IllegalStateException("Unexpected data type: ${data!!::class.java}")
                }

                if (BuildConfig.DEBUG) {
                    Log.d(
                        "SeerrTV",
                        "📦 FINAL: Category $categoryTitle now has ${cardList.size} cards"
                    )
                }

                _categoryCardData.value = _categoryCardData.value.toMutableMap().apply {
                    put(category, ApiResult.Success(cardList.toList(), result.paginationInfo))
                }
                if (BuildConfig.DEBUG) {
                    Log.d(
                        "SeerrTV",
                        "🔄 Updated _categoryCardData for $categoryTitle, total categories: ${_categoryCardData.value.size}"
                    )
                    Log.d(
                        "SeerrTV",
                        "🔄 Current categoryCardData keys: ${_categoryCardData.value.keys.map { it.name }}"
                    )
                }
                cacheTimestamps[category] = System.currentTimeMillis()
            }

            is ApiResult.Error -> {
                Log.e(
                    "SeerrTV",
                    "Error loading category cards $categoryTitle: ${result.exception.message}"
                )
                if (handleApiError(result.exception, result.statusCode)) {
                    authErrorState.showError()
                }
                if (!loadMore) {
                    _categoryCardData.value = _categoryCardData.value.toMutableMap()
                        .apply { put(category, ApiResult.Error(result.exception)) }
                }
            }

            is ApiResult.Loading -> {
                Log.d("SeerrTV", "Category cards $categoryTitle still loading")
                if (!loadMore) {
                    _categoryCardData.value =
                        _categoryCardData.value.toMutableMap().apply { put(category, result) }
                }
            }
        }
    } catch (e: Exception) {
        // Cancelled, not failed: rethrow instead of surfacing it as an error.
        currentCoroutineContext().ensureActive()
        Log.e("SeerrTV", "Error loading category cards $categoryTitle: ${e.message}")
        if (handleApiError(e)) {
            authErrorState.showError()
        }
        if (!loadMore) {
            _categoryCardData.value = _categoryCardData.value.toMutableMap()
                .apply { put(category, ApiResult.Error(e)) }
        }
    }
}
