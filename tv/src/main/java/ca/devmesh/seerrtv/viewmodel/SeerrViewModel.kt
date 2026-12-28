package ca.devmesh.seerrtv.viewmodel

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateMapOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.data.CardMetadata
import ca.devmesh.seerrtv.data.CardMetadataStore
import ca.devmesh.seerrtv.data.SeerrApiService
import ca.devmesh.seerrtv.ui.position.ScrollPositionManager
import ca.devmesh.seerrtv.BuildConfig
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlin.time.Duration.Companion.milliseconds
import ca.devmesh.seerrtv.data.getCachedRadarrData
import ca.devmesh.seerrtv.data.getCachedSonarrData
import ca.devmesh.seerrtv.model.*
import kotlinx.coroutines.flow.*

@HiltViewModel
class SeerrViewModel @Inject constructor(
    internal val apiService: SeerrApiService,
    @param:ApplicationContext internal val context: Context
) : ViewModel() {
    internal data class CachedMediaDetails(
        val details: ApiResult<MediaDetails>,
        val timestamp: Long,
        val cacheTimeMs: Long
    )

    companion object {
        internal const val MAX_CACHE_SIZE = 100
        internal const val DEFAULT_CACHE_TIME_MS = 10_000L

        // Parallel per-card details fetches for the Recently Added and Recent Requests rows,
        // shared by both. Below the API client's 8 requests per host so the other rows and the
        // splash's Sonarr/Radarr calls still get a connection.
        internal const val CARD_DETAILS_CONCURRENCY = 4
        internal const val TAG = "SeerrViewModel"

        // Polling constants for automatic media details updates
        internal const val MIN_UPDATE_INTERVAL_MS = 5000L         // Minimum time between updates
        // Same cadence as the Requests row (see DownloadPolling)
        internal const val FAST_UPDATE_INTERVAL_MS = DownloadPolling.ACTIVE_MS
        internal const val SLOW_UPDATE_INTERVAL_MS = DownloadPolling.WAITING_MS
        internal const val SETTLED_UPDATE_INTERVAL_MS = 120_000L  // Nothing pending or downloading (see determinePollingInterval)
        // Seerr MediaStatus values with nothing in progress: UNKNOWN (never requested), AVAILABLE,
        // BLOCKLISTED, DELETED. PENDING (2), PROCESSING (3) and PARTIALLY_AVAILABLE (4) can still change.
        internal val SETTLED_MEDIA_STATUSES = setOf(1, 5, 6, 7)
        internal const val REUSE_SCREEN_FETCH_MS = 5_000L
        internal const val MAX_FAILURE_COUNT = 3                  // Max failures before stopping updates
    }

    internal val _categoryData =
        MutableStateFlow<Map<MediaCategory, ApiResult<List<Media>>>>(emptyMap())
    val categoryData: StateFlow<Map<MediaCategory, ApiResult<List<Media>>>> =
        _categoryData.asStateFlow()

    internal val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    internal val cacheTimestamps = mutableMapOf<MediaCategory, Long>()
    internal val categoryMediaLists = mutableMapOf<MediaCategory, MutableList<Media>>()
    internal val _mediaDetailsCache = MutableStateFlow<Map<String, CachedMediaDetails>>(emptyMap())

    // Card metadata for the Recently Added and Recent Requests rows, kept between launches (see
    // CardMetadataStore). Rows read only the title, artwork and overview from it — request and
    // availability status come from the list itself — so day-old metadata is harmless.
    internal val cardMetadataStore = CardMetadataStore(File(context.cacheDir, "card-metadata-v2.json"))
    internal val cardDetailsInFlight = mutableMapOf<String, Deferred<CardMetadata?>>()
    internal val cardDetailsLock = Mutex()
    internal val cardDetailsPermits = Semaphore(CARD_DETAILS_CONCURRENCY)
    internal val _currentMediaDetails =
        MutableStateFlow<ApiResult<MediaDetails>>(ApiResult.Loading)
    internal var currentMediaId: String? = null
    internal var currentMediaType: String? = null
    internal var initialLoadDone = false
    internal val _needsRefresh = MutableStateFlow(false)
    internal val _isInitialLoad = MutableStateFlow(true)
    val isInitialLoad: StateFlow<Boolean> = _isInitialLoad.asStateFlow()
    internal val authErrorState = AuthenticationErrorState()
    val showAuthenticationError = authErrorState.showAuthenticationError
    private var lastAction: (() -> Unit)? = null
    private var _requestMade = MutableStateFlow(false)
    private val _mediaToRefresh = MutableStateFlow<MediaDetails?>(null)
    
    // Polling state for automatic media details updates
    internal val _isPollingActive = MutableStateFlow(false)
    internal val _pollingLoadingState = MutableStateFlow(LoadingState.IDLE)
    internal var pollingJob: Job? = null
    internal var pollingCycleCount = 0
    internal var pollingFailureCount = 0
    internal var lastPollingUpdateTimeMs = 0L
    internal var isCollectingPollingFlow = false
    internal var pollingTmdbId: String? = null
    internal var pollingMediaType: String? = null

    // Add job tracking
    internal val activeJobs = mutableMapOf<String, Job>()
    internal val mediaDetailsJobs = mutableMapOf<String, Job>()
    internal val fetchLocks = mutableMapOf<String, Mutex>()
    internal val lastFetchStartMs = mutableMapOf<String, Long>()
    internal val inCooldownUntilMs = mutableMapOf<String, Long>()

    // Ratings caching and in-flight coordination
    internal data class CachedRatings(
        val data: RatingsResponse,
        val timestamp: Long
    )
    internal val ratingsCache = mutableMapOf<String, CachedRatings>()
    internal val ratingsJobs = mutableMapOf<String, Job>()

    // Track media items that have no ratings available (404 responses) to avoid repeated fetches
    internal val noRatingsAvailable = mutableSetOf<String>()

    // Add Radarr and Sonarr data states from RequestViewModel
    private val _radarrData = MutableStateFlow<RadarrServerInfo?>(null)
    val radarrData: StateFlow<RadarrServerInfo?> = _radarrData

    private val _sonarrData = MutableStateFlow<SonarrServerInfo?>(null)
    val sonarrData: StateFlow<SonarrServerInfo?> = _sonarrData

    // Similar media state management
    internal val _similarMediaState = MutableStateFlow<ApiResult<List<SimilarMediaItem>>?>(null)
    val similarMediaState: StateFlow<ApiResult<List<SimilarMediaItem>>?> =
        _similarMediaState.asStateFlow()

    // Similar media pagination management
    internal val similarMediaPages = mutableMapOf<Int, List<SimilarMediaItem>>()
    internal val maxSimilarMediaPages = 5 // Limit to 100 items (5 pages of 20)

    // Track loading state per category to prevent concurrent loads
    internal val categoryLoadingState = mutableStateMapOf<MediaCategory, Boolean>()

    // State to track which categories are currently loading more data
    internal val loadingMoreCategories = mutableStateMapOf<MediaCategory, Boolean>()

    internal val _categoryCardData =
        MutableStateFlow<Map<MediaCategory, ApiResult<List<CategoryCard>>>>(emptyMap())
    val categoryCardData: StateFlow<Map<MediaCategory, ApiResult<List<CategoryCard>>>> =
        _categoryCardData.asStateFlow()

    // Track category cards for pagination/caching
    internal val categoryCardLists = mutableMapOf<MediaCategory, MutableList<CategoryCard>>()

    private val _currentSelectedMedia = MutableStateFlow<Media?>(null)
    val currentSelectedMedia: StateFlow<Media?> = _currentSelectedMedia
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    internal val _carouselUpdates = MutableStateFlow<CarouselUpdateEvent?>(null)
    val carouselUpdates: StateFlow<CarouselUpdateEvent?> = _carouselUpdates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    internal val _categoryStates = MutableStateFlow<Map<MediaCategory, CategoryState>>(emptyMap())
    val categoryStates: StateFlow<Map<MediaCategory, CategoryState>> = _categoryStates
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    internal val _showPlaceholders = MutableStateFlow<Map<MediaCategory, Boolean>>(emptyMap())
    val showPlaceholders: StateFlow<Map<MediaCategory, Boolean>> = _showPlaceholders
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    internal val _carouselResetEvents = MutableStateFlow<Pair<MediaCategory, Boolean>?>(null)
    val carouselResetEvents: StateFlow<Pair<MediaCategory, Boolean>?> = _carouselResetEvents
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )

    // -------------------------------------------------------------------------
    // Dynamic discover sliders (from GET /api/v1/settings/discover)
    // -------------------------------------------------------------------------

    internal val _discoverSliders = MutableStateFlow<List<DiscoverSlider>>(emptyList())
    /** All sliders returned by the server (built-in + custom), ordered by server order. */
    val discoverSliders: StateFlow<List<DiscoverSlider>> = _discoverSliders.asStateFlow()

    /** Media data for custom (non-built-in) slider rows, keyed by server slider ID. */
    internal val _customSliderData =
        MutableStateFlow<Map<Int, ApiResult<List<Media>>>>(emptyMap())
    val customSliderData: StateFlow<Map<Int, ApiResult<List<Media>>>> =
        _customSliderData.asStateFlow()

    /** Genre names by TMDB id, in the discovery language. Lists only carry genre ids. */
    internal val _genreNames = MutableStateFlow<Map<Int, String>>(emptyMap())
    val genreNames: StateFlow<Map<Int, String>> = _genreNames.asStateFlow()

    internal val _watchlistMembership = MutableStateFlow<Set<String>>(emptySet())
    val watchlistMembership: StateFlow<Set<String>> = _watchlistMembership.asStateFlow()

    /** The server and user these caches were filled for, or null before the first authentication. */
    private var cachesFilledFor: SeerrApiService.AuthenticatedUser? = null

    /**
     * Drops every per-user cache the moment the API service reports a different connection — a
     * profile switch, a different server, or new credentials.
     *
     * This ViewModel outlives a profile switch: `activateProfile` calls `Activity.recreate()`,
     * which preserves the ViewModel store, so the rows otherwise stayed exactly as the previous
     * account left them. That became visible once results were filtered per user *before* being
     * cached — blocklisted titles are dropped for accounts that may not see them, so switching to
     * an account holding blocklist permission kept showing the filtered rows until the 5 minute
     * cache expired or the user forced a refresh by scrolling up past the top.
     *
     * It has to be push-based rather than checked on the next load: `MainScreen` only calls
     * [loadAllCategories] while [isInitialLoad] is true, so after a switch nothing ever asks to
     * load again and a lazy check would never run. Resetting [isInitialLoad] makes that screen's
     * `LaunchedEffect` fire again against the now-empty caches.
     */
    init {
        viewModelScope.launch {
            apiService.authenticatedUser.filterNotNull().collect { user ->
                val previousUser = cachesFilledFor
                if (previousUser == user) return@collect
                cachesFilledFor = user
                if (previousUser == null) return@collect

                Log.d("SeerrTV", "Signed in as a different user or server; discarding cached rows, sliders and category cards")
                discardCachesForNewConnection()
                // `loadAllCategories` is a no-op once `initialLoadDone` is set, and `MainScreen`
                // only calls it while `isInitialLoad` is true — both have to be reopened or the
                // cleared rows would simply stay empty.
                initialLoadDone = false
                _needsRefresh.value = true
                _isInitialLoad.value = true
                loadAllCategories()
            }
        }
    }

    private fun discardCachesForNewConnection() {
        _categoryData.value = emptyMap()
        cacheTimestamps.clear()
        categoryMediaLists.clear()
        _categoryCardData.value = emptyMap()
        categoryCardLists.clear()
        _customSliderData.value = emptyMap()
        customSliderCacheTimestamps.clear()
        _mediaDetailsCache.value = emptyMap()
        viewModelScope.launch { cardMetadataStore.clear() }
        _watchlistMembership.value = emptySet()
    }

    internal val customSliderMediaLists = mutableMapOf<Int, MutableList<Media>>()
    internal val customSliderLoadingState = mutableStateMapOf<Int, Boolean>()
    internal val customSliderCacheTimestamps = mutableMapOf<Int, Long>()

    init {
        // Initialize category states
        val initialStates = MediaCategory.entries.associateWith { category -> CategoryState(category) }
        _categoryStates.value = initialStates

        // Initialize placeholder visibility
        _showPlaceholders.value = MediaCategory.entries.associateWith { category -> false }

        MediaCategory.entries.forEach { category ->
            _categoryData.value = _categoryData.value.toMutableMap().apply {
                put(category, ApiResult.Loading)
            }
        }

        // Initialize category card data for new category types
        listOf(
            MediaCategory.MOVIE_GENRES,
            MediaCategory.SERIES_GENRES,
            MediaCategory.STUDIOS,
            MediaCategory.NETWORKS
        ).forEach { category ->
            _categoryCardData.value = _categoryCardData.value.toMutableMap().apply {
                put(category, ApiResult.Loading)
            }
        }

        // Initialize category media lists for non-card categories
        listOf(
            MediaCategory.RECENTLY_ADDED,
            MediaCategory.RECENT_REQUESTS,
            MediaCategory.TRENDING,
            MediaCategory.POPULAR_MOVIES,
            MediaCategory.UPCOMING_MOVIES,
            MediaCategory.POPULAR_SERIES,
            MediaCategory.UPCOMING_SERIES
        ).forEach { category ->
            categoryMediaLists[category] = mutableListOf()
        }
    }

    /**
     * Refreshes a category with stronger force options, including a complete data clear
     * This is used for critical refresh operations like after a request is submitted
     */
    // Forced refreshes per category: the running one, and whether one more is queued after it.
    internal val forcedRefreshJobs = mutableMapOf<MediaCategory, Job>()
    internal val forcedRefreshQueued = mutableSetOf<MediaCategory>()

    override fun onCleared() {
        // Cancel all active jobs
        activeJobs.values.forEach { it.cancel() }
        mediaDetailsJobs.values.forEach { it.cancel() }
        pollingJob?.cancel()
        activeJobs.clear()
        mediaDetailsJobs.clear()

        // Clean up ScrollPositionManager when the ViewModel is cleared
        ScrollPositionManager.cleanup()
    }

    fun setNeedsRefresh(value: Boolean) {
        _needsRefresh.value = value
    }

    fun hideAuthenticationError() {
        authErrorState.hideError()
    }

    fun retryLastAction() {
        lastAction?.invoke()
    }

    internal fun setLastAction(action: () -> Unit) {
        lastAction = action
        action.invoke()
    }

    fun setMediaToRefresh(mediaDetails: MediaDetails) {
        Log.d(
            "SeerrTV",
            "Setting media to refresh - ID: ${mediaDetails.id}, Status: ${mediaDetails.mediaInfo?.status}"
        )
        // Update the categories immediately with the new media details
        viewModelScope.launch {
            updateMediaInCategories(mediaDetails)
        }
        // Store the media details for any components that need it
        _mediaToRefresh.value = mediaDetails
    }

    fun updateMediaInCategories(mediaDetails: MediaDetails) {
        Log.d("SeerrTV", "Updating media ${mediaDetails.id} in categories")
        // Create a new map instance to force recomposition
        val newMap = mutableMapOf<MediaCategory, ApiResult<List<Media>>>()
        // Update the media item in each category if found
        MediaCategory.entries.forEach { category ->
            val categoryResult = _categoryData.value[category]
            if (categoryResult is ApiResult.Success) {
                val updatedList = categoryResult.data.map { media ->
                    if (media.id == mediaDetails.id) {
                        // Create a new MediaInfo instance with updated fields
                        val updatedMediaInfo = mediaDetails.mediaInfo?.let { info ->
                            MediaInfo(
                                createdAt = info.createdAt,
                                downloadStatus = info.downloadStatus,
                                downloadStatus4k = info.downloadStatus4k,
                                externalServiceId = info.externalServiceId,
                                externalServiceId4k = info.externalServiceId4k,
                                externalServiceSlug = info.externalServiceSlug,
                                externalServiceSlug4k = info.externalServiceSlug4k,
                                id = info.id,
                                imdbId = info.imdbId,
                                iOSPlexUrl = info.iOSPlexUrl,
                                issues = info.issues,
                                lastSeasonChange = info.lastSeasonChange,
                                mediaAddedAt = info.mediaAddedAt,
                                mediaType = info.mediaType,
                                plexUrl = info.plexUrl,
                                ratingKey = info.ratingKey,
                                ratingKey4k = info.ratingKey4k,
                                requests = info.requests,
                                seasons = info.seasons,
                                serviceId = info.serviceId,
                                serviceId4k = info.serviceId4k,
                                serviceUrl = info.serviceUrl,
                                status = info.status,
                                status4k = info.status4k,
                                tmdbId = info.tmdbId,
                                tvdbId = info.tvdbId,
                                updatedAt = info.updatedAt
                            )
                        }

                        // Update the media item with new details
                        media.copy(
                            mediaInfo = updatedMediaInfo,
                            status = updatedMediaInfo?.status,
                            status4k = updatedMediaInfo?.status4k,
                            plexUrl = updatedMediaInfo?.plexUrl,
                            iOSPlexUrl = updatedMediaInfo?.iOSPlexUrl
                        )
                    } else {
                        media
                    }
                }
                newMap[category] = ApiResult.Success(updatedList)
            } else if (categoryResult != null) {
                newMap[category] = categoryResult
            }
        }
        // Update the state with the new map instance
        _categoryData.value = newMap
    }

    internal var requestsSnapshot: Pair<Int, Int?>? = null
    // Set when Seerr has requests the Requests row doesn't show yet (or no longer has).
    internal val _requestsRowStale = MutableStateFlow(false)

    internal val _requestDownloadPollMs = MutableStateFlow<Long?>(null)
    internal val reloadedForDownloads = mutableSetOf<String>()

    /** How often the home screen should refresh download progress in the Requests row; null = never. */
    val requestDownloadPollMs: StateFlow<Long?> = _requestDownloadPollMs.asStateFlow()

    fun getCurrentUserId(): Int? {
        return apiService.getCurrentUserInfo()?.id
    }

    fun getCurrentUserPermissions(): Int? {
        val permissions = apiService.getCurrentUserInfo()?.permissions
        return permissions
    }

    fun getDataForMediaType(mediaType: String) {
        viewModelScope.launch {
            when (mediaType.uppercase()) {
                "MOVIE" -> {
                    _radarrData.value = apiService.getCachedRadarrData()
                }

                "TV" -> {
                    _sonarrData.value = apiService.getCachedSonarrData()
                }

                else -> Log.e("SeerrTV", "Invalid media type: $mediaType")
            }
        }
    }

    fun setRefreshRequired(made: Boolean) {
        _requestMade.value = made
    }

    fun refreshRequired(): StateFlow<Boolean> {
        return _requestMade.asStateFlow()
    }

    fun clearRefreshRequired() {
        _requestMade.value = false
    }

    fun getServerType(): SeerrApiService.ServerType {
        return apiService.getServerType()
    }

    // Method to update the currently selected media (for category cards and regular media)
    fun updateCurrentMedia(media: Media?) {
        // Only update if it's actually different to avoid unnecessary recompositions
        if (media != _currentSelectedMedia.value) {
            _currentSelectedMedia.value = media
            if (BuildConfig.DEBUG) {
                val mediaType = when {
                    media?.genreName != null -> "Genre"
                    media?.studioName != null -> "Studio"
                    media?.networkName != null -> "Network"
                    else -> "Media"
                }
                val mediaName =
                    media?.genreName ?: media?.studioName ?: media?.networkName ?: media?.title
                    ?: media?.name ?: "null"
                Log.d("SeerrViewModel", "Updated current $mediaType: $mediaName")
            }
        }
    }

    // Convenient method to convert a CategoryCard to a Media object for backdrop purposes
    fun categoryCardToMedia(card: CategoryCard): Media {
        return Media(
            id = card.id,
            mediaType = when (card.discoveryType) {
                DiscoveryType.MOVIE_GENRE -> "movie"
                DiscoveryType.SERIES_GENRE -> "tv"
                DiscoveryType.STUDIO -> "movie"
                DiscoveryType.NETWORK -> "tv"
                else -> "unknown"
            },
            // Set the appropriate category name field
            genreName = if (card.discoveryType in listOf(
                    DiscoveryType.MOVIE_GENRE,
                    DiscoveryType.SERIES_GENRE
                )
            ) card.name else null,
            studioName = if (card.discoveryType == DiscoveryType.STUDIO) card.name else null,
            networkName = if (card.discoveryType == DiscoveryType.NETWORK) card.name else null,
            // For genres, use backdrop path. For studios/networks, use logo
            backdropPath = if (card.discoveryType in listOf(
                    DiscoveryType.MOVIE_GENRE,
                    DiscoveryType.SERIES_GENRE
                )
            ) card.imagePath else null,
            logoPath = if (card.discoveryType in listOf(
                    DiscoveryType.STUDIO,
                    DiscoveryType.NETWORK
                )
            ) card.imagePath else null
        )
    }

    // Add a function to clear carousel updates
    fun clearCarouselUpdate() {
        _carouselUpdates.value = null
    }

    /**
     * Resets carousel position for ordinary row navigation without emitting fake data changes.
     * The selection/scroll reset and animation are identical to forceCarouselReset, but the
     * underlying item list is untouched because Up/Down navigation does not change its data.
     */
    fun resetCarouselForNavigation(category: MediaCategory, animate: Boolean = true) {
        viewModelScope.launch {
            ScrollPositionManager.resetPositionFor("${category.name}_index")
            ScrollPositionManager.resetPositionFor("${category.name}_scroll")
            _carouselResetEvents.value = Pair(category, animate)
            delay(100.milliseconds)
            _carouselResetEvents.value = null
        }
    }

    /**
     * Forces a reset of carousel display state for a category
     * This is used to ensure the carousel is properly refreshed after data changes
     */
    fun forceCarouselReset(category: MediaCategory?, animate: Boolean = false) {
        if (category == null) {
            // Handle null case - just clear any current reset event
            _carouselResetEvents.value = null
            return
        }

        viewModelScope.launch {
            if (BuildConfig.DEBUG) {
                Log.d(
                    "SeerrViewModel",
                    "🔄 Forcing carousel reset for ${category.name}, animate=$animate"
                )
            }

            // Reset the scroll position manager state for this category
            ScrollPositionManager.resetPositionFor("${category.name}_index")
            ScrollPositionManager.resetPositionFor("${category.name}_scroll")

            // Notify of size change for the carousel to trigger a recomposition
            val currentSize = categoryMediaLists[category]?.size ?: 0
            Log.d(
                "SeerrTV",
                "📊 ${category.name} size change after media deletion: $currentSize -> 0"
            )

            // Force data state update by emitting a carousel update event
            emitCarouselUpdateEvent(category, itemsBefore = currentSize, itemsAfter = 0)

            // Set the carousel reset event
            _carouselResetEvents.value = Pair(category, animate)

            // Small delay to allow UI to catch up
            delay(100.milliseconds)

            // Reset to null to allow future events to be triggered
            _carouselResetEvents.value = null

            // Now trigger a final update with the correct size
            delay(50.milliseconds)
            emitCarouselUpdateEvent(category, itemsBefore = 0, itemsAfter = currentSize)
        }
    }

    /**
     * Emits a carousel update event to notify UI of data changes
     */
    private fun emitCarouselUpdateEvent(
        category: MediaCategory,
        itemsBefore: Int = 0,
        itemsAfter: Int = 0
    ) {
        _carouselUpdates.value = CarouselUpdateEvent(
            category = category,
            itemsBefore = itemsBefore,
            itemsAfter = itemsAfter
        )
    }

    /**
     * Clears all data for a specific category, forcing a complete refresh on next load
     */
    fun clearCategoryData(category: MediaCategory) {
        if (BuildConfig.DEBUG) {
            val existingSize = categoryMediaLists[category]?.size ?: 0
            Log.d(
                "SeerrViewModel",
                "🗑️ Explicitly clearing all data for $category (size: $existingSize)"
            )
        }

        // Clear the data in the backing storage
        categoryMediaLists[category]?.clear()

        // Remove the cache timestamp to force refresh
        cacheTimestamps.remove(category)

        // Reset the API pagination for this category (state only, no fetch)
        if (category == MediaCategory.RECENT_REQUESTS) {
            apiService.resetPaginationState("request")
        }

        // Update the state flow to show loading
        _categoryData.value = _categoryData.value.toMutableMap().apply {
            put(category, ApiResult.Loading)
        }

        // Emit explicit carousel update event
        _carouselUpdates.value = CarouselUpdateEvent(
            category = category,
            itemsBefore = categoryMediaLists[category]?.size ?: 0,
            itemsAfter = 0
        )

        // Force a carousel reset
        forceCarouselReset(category, animate = true)

        Log.d("SeerrViewModel", "🔄 Category $category fully reset")
    }

    internal fun logError(message: String, throwable: Throwable? = null) {
        if (BuildConfig.DEBUG) {
            if (throwable != null) {
                Log.e(TAG, message, throwable)
            } else {
                Log.e(TAG, message)
            }
        }
    }

    internal fun logDebug(message: String) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, message)
        }
    }

    private fun handleApiError(exception: Exception, statusCode: Int? = null): Boolean {
        val isAuthError = when {
            statusCode == 401 -> true
            statusCode == 403 -> true
            exception.message?.contains("Unauthorized", ignoreCase = true) == true -> true
            exception.message?.contains("Forbidden", ignoreCase = true) == true -> true
            else -> false
        }

        if (isAuthError) {
            logError("Authentication error occurred: ${exception.message}")
            authErrorState.showError()
        } else {
            logError("API error occurred: ${exception.message}", exception)
        }

        return isAuthError
    }

}
