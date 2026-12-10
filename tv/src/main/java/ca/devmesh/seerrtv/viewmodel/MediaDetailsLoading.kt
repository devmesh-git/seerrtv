package ca.devmesh.seerrtv.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.CachedMediaDetails
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.CachedRatings
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.DEFAULT_CACHE_TIME_MS
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.MAX_CACHE_SIZE
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.TAG
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ca.devmesh.seerrtv.model.*
import kotlinx.coroutines.flow.*

// Media details for SeerrViewModel: the details cache, ratings, and similar titles.

internal suspend fun SeerrViewModel.getRatingsCached(
    mediaId: String,
    mediaType: String,
    cacheTimeMs: Long = DEFAULT_CACHE_TIME_MS
): ApiResult<RatingsResponse> {
    val key = "$mediaId-$mediaType"
    val now = System.currentTimeMillis()

    // If cacheTimeMs is 0, only return cached data, don't fetch
    if (cacheTimeMs == 0L) {
        val cached = ratingsCache[key]
        if (cached != null) {
            return ApiResult.Success(cached.data)
        }
        return ApiResult.Error(Exception("No cached ratings available"))
    }

    // Check if we already know this media item has no ratings available
    if (noRatingsAvailable.contains(key)) {
        Log.d(TAG, "⏭️ Skipping ratings fetch for $key - previously returned 404 (no ratings available)")
        return ApiResult.Error(Exception("Ratings not available - previously returned 404"))
    }

    val cached = ratingsCache[key]
    if (cached != null && (now - cached.timestamp) < cacheTimeMs) {
        return ApiResult.Success(cached.data)
    }

    val existing = ratingsJobs[key]
    if (existing?.isActive == true) {
        existing.join()
        val after = ratingsCache[key]
        return if (after != null) ApiResult.Success(after.data) else ApiResult.Error(Exception("Ratings not available after join"))
    }

    val job = viewModelScope.launch {
        val result = apiService.getRatingsData(mediaId, mediaType)
        if (BuildConfig.DEBUG) Log.d(TAG, "Ratings API response: $result")
        if (result is ApiResult.Success) {
            ratingsCache[key] = CachedRatings(result.data, System.currentTimeMillis())
        } else if (result is ApiResult.Error) {
            if (result.statusCode == 404) {
                // Record that this media item has no ratings available
                noRatingsAvailable.add(key)
                Log.d(TAG, "📝 Recorded $key as having no ratings available (404 response)")
            } else {
                Log.d(TAG, "❌ Ratings fetch failed for $key with status ${result.statusCode}: ${result.exception.message}")
            }
        }
    }
    ratingsJobs[key] = job
    job.join()
    ratingsJobs.remove(key)

    val finalCached = ratingsCache[key]
    return if (finalCached != null) ApiResult.Success(finalCached.data) else ApiResult.Error(Exception("Ratings fetch failed"))
}

/**
 * Clear the no-ratings tracking for a specific media item.
 * This allows us to try fetching ratings again when the media details screen is reopened.
 */
fun SeerrViewModel.clearNoRatingsTracking(mediaId: String, mediaType: String) {
    val key = "$mediaId-$mediaType"
    val removed = noRatingsAvailable.remove(key)
    if (removed) {
        Log.d(TAG, "🗑️ Cleared no-ratings tracking for $key - will try fetching again on next request")
    } else {
        Log.d(TAG, "ℹ️ No-ratings tracking not found for $key (either never set or already cleared)")
    }
}

private fun SeerrViewModel.cleanupMediaDetailsCache() {
    val currentTime = System.currentTimeMillis()
    _mediaDetailsCache.update { cache ->
        // Remove expired entries
        val cleanedCache = cache.filterValues { cached ->
            (currentTime - cached.timestamp) < cached.cacheTimeMs
        }

        // If still too large, remove oldest entries
        if (cleanedCache.size > MAX_CACHE_SIZE) {
            cleanedCache.toList()
                .sortedBy { it.second.timestamp }
                .drop(cleanedCache.size - MAX_CACHE_SIZE)
                .toMap()
        } else {
            cleanedCache
        }
    }
}

/**
 * Update the media details cache with new data from polling
 * This ensures that status updates are reflected in the main UI
 */
fun SeerrViewModel.updateMediaDetailsCache(mediaId: String, mediaType: String, mediaDetails: MediaDetails) {
    val cacheKey = "$mediaId-$mediaType"
    val currentTime = System.currentTimeMillis()
    
    Log.d(TAG, "Updating media details cache for $cacheKey with status: ${mediaDetails.mediaInfo?.status}, status4k: ${mediaDetails.mediaInfo?.status4k}")
    
    // Update the main cache
    _mediaDetailsCache.update { cache ->
        cache + (cacheKey to CachedMediaDetails(
            details = ApiResult.Success(mediaDetails),
            timestamp = currentTime,
            cacheTimeMs = DEFAULT_CACHE_TIME_MS
        ))
    }
    
    // Also update the current media details if this is the currently displayed media
    if (currentMediaId == mediaId && currentMediaType == mediaType) {
        _currentMediaDetails.value = ApiResult.Success(mediaDetails)
        Log.d(TAG, "Updated current media details for $mediaId ($mediaType)")
    }
}

fun SeerrViewModel.getMediaDetails(
    mediaId: String,
    mediaType: String,
    cacheTimeMinutes: Long =  (DEFAULT_CACHE_TIME_MS / 60_000L).coerceAtLeast(1),
    forceRefresh: Boolean = false
): StateFlow<ApiResult<MediaDetails>> {
    val cacheKey = "$mediaId-$mediaType"
    
    // Check if we're already fetching this media
    val cache = _mediaDetailsCache.value[cacheKey]
    val now = System.currentTimeMillis()
    val cacheFresh = cache != null && (now - cache.timestamp) < cache.cacheTimeMs
    val shouldRefresh = when {
        forceRefresh && !cacheFresh -> true // honor refresh only if stale
        mediaId != currentMediaId || mediaType != currentMediaType -> true
        else -> false
    }

    if (shouldRefresh) {
        // Atomically ensure only one job is created per key
        synchronized(mediaDetailsJobs) {
            val active = mediaDetailsJobs[cacheKey]?.isActive == true
            val now = System.currentTimeMillis()
            val cooldownUntil = inCooldownUntilMs[cacheKey] ?: 0L
            if (active || now < cooldownUntil) {
                return _currentMediaDetails
            }
            // Begin cooldown window so immediate followers bail out
            inCooldownUntilMs[cacheKey] = now + 1000L
        }

        // Double-check not to recreate after leaving synchronized block
        currentMediaId = mediaId
        currentMediaType = mediaType
        
        // Register the job BEFORE launching to prevent race conditions
        val job = viewModelScope.launch {
            try {
                val lock = synchronized(fetchLocks) { fetchLocks.getOrPut(cacheKey) { Mutex() } }
                lock.withLock {
                    val currentTime = System.currentTimeMillis()

                    // Clean up cache before checking
                    cleanupMediaDetailsCache()

                    val cachedResult = _mediaDetailsCache.value[cacheKey]

                    // Check if polling is already active for this media - if so, don't make duplicate API calls
                    // BUT only skip if we already have data in cache or current state
                    val isPollingActive = _isPollingActive.value && pollingTmdbId == mediaId && pollingMediaType == mediaType

                    if (!forceRefresh && cachedResult != null) {
                        val timeSinceCache = currentTime - cachedResult.timestamp
                        val effectiveCacheTimeMs = minOf(TimeUnit.MINUTES.toMillis(cacheTimeMinutes), cachedResult.cacheTimeMs)

                        if (timeSinceCache < effectiveCacheTimeMs) {
                            if (effectiveCacheTimeMs < cachedResult.cacheTimeMs) {
                                _mediaDetailsCache.update { cache ->
                                    cache + (cacheKey to CachedMediaDetails(
                                        details = cachedResult.details,
                                        timestamp = cachedResult.timestamp,
                                        cacheTimeMs = effectiveCacheTimeMs
                                    ))
                                }
                            }
                            _currentMediaDetails.value = cachedResult.details
                        } else if (!isPollingActive) {
                            // Fetch if polling is not active OR if we don't have data yet
                            val lastStart = lastFetchStartMs[cacheKey] ?: 0L
                            if (currentTime - lastStart >= 1000L) {
                                lastFetchStartMs[cacheKey] = currentTime
                                fetchMediaDetails(
                                mediaId,
                                mediaType,
                                cacheKey,
                                currentTime,
                                effectiveCacheTimeMs
                                )
                            }
                        }
                    } else {
                        // Always fetch on initial load, even if polling is active
                        // The polling will handle subsequent updates
                        val ttlMs = TimeUnit.MINUTES.toMillis(cacheTimeMinutes)
                        val lastStart = lastFetchStartMs[cacheKey] ?: 0L
                        if (currentTime - lastStart >= 1000L) {
                            lastFetchStartMs[cacheKey] = currentTime
                            fetchMediaDetails(mediaId, mediaType, cacheKey, currentTime, ttlMs)
                        }
                    }
                }
            } finally {
                // Clean up the job when done
                mediaDetailsJobs.remove(cacheKey)
            }
        }
        // Register job immediately to close race window
        mediaDetailsJobs[cacheKey] = job
    }
    return _currentMediaDetails
}

private suspend fun SeerrViewModel.fetchMediaDetails(
    mediaId: String,
    mediaType: String,
    cacheKey: String,
    currentTime: Long,
    cacheTimeMs: Long
) {
    _currentMediaDetails.value = ApiResult.Loading
    logDebug("Fetching media details for mediaId: $mediaId, mediaType: $mediaType")
    Log.d("SeerrViewModel", "fetchMediaDetails: mediaId=$mediaId, mediaType=$mediaType")

    // Check if there's already an active job for this media
    val existingJob = mediaDetailsJobs[cacheKey]
    if (existingJob?.isActive == true) {
        Log.d("SeerrViewModel", "Media details fetch already in progress for $cacheKey, waiting for completion")
        // Wait for the existing job to complete and return the result
        existingJob.join()
        return
    }

    // Start new job
    mediaDetailsJobs[cacheKey] = viewModelScope.launch {
        try {
            val result = when (mediaType.lowercase()) {
                "movie", "tv" -> coroutineScope {
                    // Ratings come from Seerr's slow RT/IMDb proxy, so start them alongside
                    // the details instead of after them. getRatingsCached is the only place
                    // ratings are fetched, so the screen makes one ratings call, not two.
                    val type = mediaType.lowercase()
                    val ratings = async { getRatingsCached(mediaId, type, DEFAULT_CACHE_TIME_MS) }
                    val details = if (type == "movie") fetchMovieDetails(mediaId) else fetchTVDetails(mediaId)
                    if (details is ApiResult.Success) {
                        when (val r = ratings.await()) {
                            is ApiResult.Success -> ApiResult.Success(details.data.copy(ratings = r.data))
                            else -> details
                        }
                    } else {
                        ratings.cancel()
                        details
                    }
                }
                else -> ApiResult.Error(Exception("Invalid media type: $mediaType"))
            }
            // Whole-object dumps (cast, crew, seasons) only in debug builds: they run on every
            // details open and every poll.
            if (BuildConfig.DEBUG) Log.d("SeerrViewModel", "fetchMediaDetails result: $result")

            if (result is ApiResult.Success) {
                _mediaDetailsCache.update {
                    it + (cacheKey to CachedMediaDetails(
                        result,
                        currentTime,
                        cacheTimeMs
                    ))
                }
            }
            _currentMediaDetails.value = result
            logDebug("Media details fetched for mediaId: $mediaId, mediaType: $mediaType")
        } catch (e: Exception) {
            // Cancelled, not failed: rethrow instead of surfacing it as an error.
            currentCoroutineContext().ensureActive()
            logError("Error fetching media details: ${e.message}", e)
            _currentMediaDetails.value = ApiResult.Error(e)
        } finally {
            // Remove the job when it's done
            mediaDetailsJobs.remove(cacheKey)
        }
    }
}

// Details only, like fetchTVDetails. Ratings are merged in by the callers through
// getRatingsCached, so they are fetched once per screen and never by the polling loop.
internal suspend fun SeerrViewModel.fetchMovieDetails(mediaId: String): ApiResult<MediaDetails> {
    return try {
        when (val movieDetails = apiService.getMovieDetails(mediaId)) {
            is ApiResult.Success -> ApiResult.Success(movieDetails.data.copy(mediaType = MediaType.MOVIE))

            is ApiResult.Error -> {
                logError("Error fetching movie details: ${movieDetails.exception}")
                movieDetails
            }

            is ApiResult.Loading -> ApiResult.Loading
        }
    } catch (e: Exception) {
        // Cancelled, not failed: rethrow instead of surfacing it as an error.
        currentCoroutineContext().ensureActive()
        logError("Exception in fetchMovieDetails: ${e.message}", e)
        ApiResult.Error(e)
    }
}

internal suspend fun SeerrViewModel.fetchTVDetails(mediaId: String): ApiResult<MediaDetails> {
    return try {
        when (val tvDetails = apiService.getTVDetails(mediaId)) {
            is ApiResult.Success -> {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrViewModel", "TV Details API response: ${tvDetails.data}")
                    Log.d("SeerrViewModel", "TV Details mediaInfo: ${tvDetails.data.mediaInfo}")
                    Log.d("SeerrViewModel", "TV Details mediaInfo.id: ${tvDetails.data.mediaInfo?.id}")
                }
                // Legacy TV ratings fetch removed; handled by getRatingsCached path above
                ApiResult.Success(tvDetails.data.copy(mediaType = MediaType.TV))
            }

            is ApiResult.Error -> {
                logError("Error fetching TV details: ${tvDetails.exception}")
                tvDetails
            }

            is ApiResult.Loading -> ApiResult.Loading
        }
    } catch (e: Exception) {
        // Cancelled, not failed: rethrow instead of surfacing it as an error.
        currentCoroutineContext().ensureActive()
        logError("Exception in fetchTVDetails: ${e.message}", e)
        ApiResult.Error(e)
    }
}

fun SeerrViewModel.forceRefreshMediaDetails(mediaId: String, mediaType: String) {
    val cacheKey = "$mediaId-$mediaType"
    val existingJob = mediaDetailsJobs[cacheKey]
    
    if (existingJob?.isActive == true) {
        // Job is already running, don't start another one
        Log.d(TAG, "Media details fetch already in progress for $mediaId ($mediaType)")
        return
    }

    // Launch a new job
    mediaDetailsJobs[cacheKey] = viewModelScope.launch {
        try {
            // Clear the cache for this media
            _mediaDetailsCache.update { cache ->
                cache - cacheKey
            }

            // Fetch fresh data directly without re-entering getMediaDetails
            val currentTime = System.currentTimeMillis()
            fetchMediaDetails(mediaId, mediaType, cacheKey, currentTime, DEFAULT_CACHE_TIME_MS)
        } catch (e: Exception) {
            if (e is CancellationException) {
                // Log cancellation but don't treat it as an error
                Log.d(TAG, "Media details fetch cancelled for $mediaId ($mediaType)")
            } else {
                Log.e(TAG, "Error refreshing media details for $mediaId ($mediaType): ${e.message}", e)
                // Don't clear the cache on error, keep existing data if available
                val cachedResult = _mediaDetailsCache.value[cacheKey]
                if (cachedResult != null) {
                    _currentMediaDetails.value = cachedResult.details
                } else {
                    _currentMediaDetails.value = ApiResult.Error(e)
                }
            }
        } finally {
            // Always remove the job when it's done
            mediaDetailsJobs.remove(cacheKey)
        }
    }
}

/**
 * Live details for one title as the shared poller refreshes them, for views that open with a
 * snapshot (the request modal) and need to follow the download afterwards.
 */
fun SeerrViewModel.liveMediaDetails(mediaId: String, mediaType: String): Flow<MediaDetails?> =
    _mediaDetailsCache
        .map { (it["$mediaId-$mediaType"]?.details as? ApiResult.Success<MediaDetails>)?.data }
        .distinctUntilChanged()

// Similar media methods
suspend fun SeerrViewModel.getSimilarMedia(mediaId: Int, mediaType: String, page: Int = 1) {
    try {
        // Check if we already have this page loaded
        if (similarMediaPages.containsKey(page)) return

        // Check if we've reached the limit
        if (page > maxSimilarMediaPages) return

        val result = when (mediaType.lowercase()) {
            "movie" -> apiService.getSimilarMovies(mediaId, page)
            "tv" -> apiService.getSimilarTVShows(mediaId, page)
            else -> throw IllegalArgumentException("Unsupported media type: $mediaType")
        }

        when (result) {
            is ApiResult.Success -> {
                similarMediaPages[page] = result.data.results
                // Combine all loaded pages
                val allItems = similarMediaPages.values.flatten()
                _similarMediaState.value = ApiResult.Success(allItems)
            }

            is ApiResult.Error -> {
                _similarMediaState.value = ApiResult.Error(result.exception)
            }

            is ApiResult.Loading -> {
                _similarMediaState.value = ApiResult.Loading
            }
        }
    } catch (e: Exception) {
        // Cancelled, not failed: rethrow instead of surfacing it as an error.
        currentCoroutineContext().ensureActive()
        _similarMediaState.value = ApiResult.Error(e)
    }
}

// Load next page when user approaches end of carousel
suspend fun SeerrViewModel.loadNextSimilarMediaPage(mediaId: Int, mediaType: String, currentIndex: Int) {
    val currentPage = (currentIndex / 20) + 1
    val nextPage = currentPage + 1

    // Load next page if we haven't reached the limit and are near the end of current page
    if (nextPage <= maxSimilarMediaPages && currentIndex % 20 >= 15) {
        getSimilarMedia(mediaId, mediaType, nextPage)
    }
}

// Clear similar media pages when navigating to new media
fun SeerrViewModel.clearSimilarMediaPages() {
    similarMediaPages.clear()
    _similarMediaState.value = null
}
