package ca.devmesh.seerrtv.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.FAST_UPDATE_INTERVAL_MS
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.MAX_FAILURE_COUNT
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.MIN_UPDATE_INTERVAL_MS
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.REUSE_SCREEN_FETCH_MS
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.SETTLED_MEDIA_STATUSES
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.SETTLED_UPDATE_INTERVAL_MS
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.SLOW_UPDATE_INTERVAL_MS
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel.Companion.TAG
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import ca.devmesh.seerrtv.model.*
import kotlinx.coroutines.flow.*

// Polls the open title's details so request/download status updates while the screen is open.

// ============================================================================
// POLLING FUNCTIONALITY FOR AUTOMATIC MEDIA DETAILS UPDATES
// ============================================================================

/**
 * Start tracking media details with automatic updates
 */
fun SeerrViewModel.startPollingMediaDetails(tmdbId: String, mediaType: String, initialDetails: MediaDetails? = null) {
    if (_isPollingActive.value && tmdbId == pollingTmdbId && mediaType == pollingMediaType) {
        Log.d(TAG, "⚠️ Already polling media $tmdbId, skipping duplicate start")
        return
    }
    
    // Only stop existing polling if it's for a different media
    if (_isPollingActive.value && (tmdbId != pollingTmdbId || mediaType != pollingMediaType)) {
        Log.d(TAG, "🔄 Switching polling from $pollingTmdbId ($pollingMediaType) to $tmdbId ($mediaType)")
        stopPollingMediaDetails()
    }
    
    // Set current polling parameters
    pollingTmdbId = tmdbId
    pollingMediaType = mediaType
    _isPollingActive.value = true
    pollingCycleCount = 0
    pollingFailureCount = 0
    lastPollingUpdateTimeMs = 0L
    isCollectingPollingFlow = false
    
    // Set initial details if provided
    if (initialDetails != null) {
        updateMediaDetailsCache(tmdbId, mediaType, initialDetails)
    }
    
    _pollingLoadingState.value = LoadingState.LOADING
    
    // Start polling job
    pollingJob = viewModelScope.launch {
        try {
            Log.d(TAG, "🚀 Starting polling for media $tmdbId ($mediaType)")
            
            // Initial load
            val initialSuccess = fetchMediaDetailsForPolling(isInitialLoad = true)
            
            // Wait for data to settle
            delay(1000.milliseconds)
            
            // Continue polling if successful
            if (initialSuccess && _isPollingActive.value) {
                startPollingLoop()
            } else {
                Log.d(TAG, "⚠️ Skipping continuous polling: initialSuccess=$initialSuccess, isActive=${_isPollingActive.value}")
            }
        } catch (_: CancellationException) {
            Log.d(TAG, "🚫 Polling main loop cancelled")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Fatal error in polling main loop: ${e.message}", e)
        }
    }
}

/**
 * Stop polling and cancel any pending updates
 */
fun SeerrViewModel.stopPollingMediaDetails() {
    if (!_isPollingActive.value) {
        return
    }
    
    Log.d(TAG, "🛑 Stopping polling for media $pollingTmdbId (ratings optimization: ${noRatingsAvailable.size} items tracked as no-ratings)")
    _isPollingActive.value = false
    
    // Cancel polling job
    pollingJob?.cancel()
    pollingJob = null
    
    // Reset state
    _pollingLoadingState.value = LoadingState.IDLE
    pollingTmdbId = null
    pollingMediaType = null
}

/**
 * Start the polling loop
 */
private suspend fun SeerrViewModel.startPollingLoop() {
    try {
        Log.d(TAG, "🔄 Starting continuous polling loop")
        
        while (_isPollingActive.value) {
            // Determine the appropriate update interval
            val updateInterval = determinePollingInterval()
            
            // Log waiting time
            Log.d(TAG, "⏱️ Waiting ${updateInterval}ms until next polling update (next will be cycle #${pollingCycleCount + 1})")
            
            // Wait before next update
            delay(updateInterval.milliseconds)
            
            // Only update if still active
            if (_isPollingActive.value) {
                Log.d(TAG, "🔔 Time's up! Running polling cycle #${pollingCycleCount + 1}")
                fetchMediaDetailsForPolling(isInitialLoad = false)
            } else {
                Log.d(TAG, "⚠️ Polling deactivated during wait, stopping loop")
                break
            }
        }
        
        Log.d(TAG, "🏁 Polling loop finished after $pollingCycleCount cycles")
    } catch (_: CancellationException) {
        Log.d(TAG, "🚫 Polling loop cancelled")
    } catch (e: Exception) {
        Log.e(TAG, "❌ Error in polling loop: ${e.message}", e)
    }
}

/**
 * Determine the appropriate polling interval based on current state
 */
private fun SeerrViewModel.determinePollingInterval(): Long {
    // Decide from the title being polled. _currentMediaDetails is whatever home or details
    // last showed, which for the request modal is a different title (it read 120 s while the
    // modal's own download was running).
    val currentDetails = (pollingTmdbId to pollingMediaType).let { (id, type) ->
        (_mediaDetailsCache.value["$id-$type"]?.details as? ApiResult.Success<MediaDetails>)?.data
    }

    // Either tier downloading counts: a 4K-only download used to get the slow interval.
    val hasDownloadStatus = currentDetails?.mediaInfo?.hasActiveDownload() == true
    
    // Each poll makes Seerr fetch the title from TMDB, so titles with nothing in progress
    // (in either tier) are checked less often. A request made here refreshes right away.
    val mediaInfo = currentDetails?.mediaInfo
    val isSettled = mediaInfo == null ||
        (mediaInfo.status in SETTLED_MEDIA_STATUSES && mediaInfo.status4k in SETTLED_MEDIA_STATUSES)

    val interval = if (hasDownloadStatus) {
        // Faster updates for content being downloaded
        Log.d(TAG, "⏱️ Using fast polling interval (${FAST_UPDATE_INTERVAL_MS}ms) for downloading content")
        FAST_UPDATE_INTERVAL_MS
    } else if (isSettled) {
        SETTLED_UPDATE_INTERVAL_MS
    } else {
        // Slower updates for non-downloading content
        Log.d(TAG, "⏱️ Using slow polling interval (${SLOW_UPDATE_INTERVAL_MS}ms) for non-downloading content")
        SLOW_UPDATE_INTERVAL_MS
    }
    
    // Always return a positive interval to prevent immediate re-fetching
    return maxOf(MIN_UPDATE_INTERVAL_MS, interval)
}

/**
 * Fetch media details for polling
 * @return true if fetch was successful, false otherwise
 */
private suspend fun SeerrViewModel.fetchMediaDetailsForPolling(isInitialLoad: Boolean): Boolean {
    val tmdbId = pollingTmdbId ?: return false
    val mediaType = pollingMediaType ?: return false
    
    // Skip if too soon after last update and not initial load
    val now = System.currentTimeMillis()
    if (!isInitialLoad && now - lastPollingUpdateTimeMs < MIN_UPDATE_INTERVAL_MS && pollingCycleCount > 0) {
        Log.d(TAG, "⏭️ Skipping polling update: too soon after last update")
        return true // Considering this a "success" for continued polling
    }
    
    // Prevent concurrent collection of the same flow
    if (isCollectingPollingFlow) {
        Log.d(TAG, "⏭️ Skipping polling update: already collecting flow")
        return true // Considering this a "success" for continued polling
    }
    
    // Increment cycle count and update timestamp
    pollingCycleCount++
    lastPollingUpdateTimeMs = now
    
    Log.d(TAG, "📝 Starting polling cycle #$pollingCycleCount for media $tmdbId (ratings optimization: ${noRatingsAvailable.size} items tracked as no-ratings)")
    
    var success = false
    isCollectingPollingFlow = true
    val startTime = System.currentTimeMillis()
    
    try {
        _pollingLoadingState.value = if (isInitialLoad) LoadingState.LOADING else LoadingState.REFRESHING
        
        // Use withTimeout to ensure the API call doesn't hang indefinitely
        withTimeout(15000.milliseconds) {
            // Use the shared fetchMediaDetails method to avoid duplicate API calls
            val cacheKey = "$tmdbId-$mediaType"
            val currentTime = System.currentTimeMillis()
            
            // Check for an existing job and enforce cooldown atomically
            val decision = synchronized(mediaDetailsJobs) {
                val active = mediaDetailsJobs[cacheKey]?.isActive == true
                if (active) {
                    // Another fetch is in progress; we'll wait below
                    Triple(true, false, mediaDetailsJobs[cacheKey])
                } else {
                    val cooldownUntil = inCooldownUntilMs[cacheKey] ?: 0L
                    if (currentTime < cooldownUntil) {
                        // Respect cooldown: skip fetching
                        Triple(false, true, null)
                    } else {
                        // Begin cooldown window so immediate followers bail out
                        inCooldownUntilMs[cacheKey] = currentTime + 1000L
                        Triple(false, false, null)
                    }
                }
            }
            val existingJob = decision.third
            if (decision.second) {
                Log.d(TAG, "⏭️ Skipping polling fetch for $cacheKey due to cooldown")
                // Treat as success to keep polling schedule without spamming network
                success = true
                return@withTimeout
            }
            // The details screen fetched this title moments before polling started; on the
            // first cycle reuse that result instead of fetching the same details again.
            // Only a fetch from the last few seconds counts: the request modal opens from
            // details preloaded when the card was focused, often a minute old, which showed
            // older download progress than the Requests row behind it until the next cycle.
            val freshFromScreen = if (isInitialLoad) {
                _mediaDetailsCache.value[cacheKey]
                    ?.takeIf { currentTime - it.timestamp < REUSE_SCREEN_FETCH_MS }
                    ?.details
            } else null
            val result = if (freshFromScreen != null && existingJob?.isActive != true) {
                Log.d(TAG, "♻️ Initial polling cycle reusing details fetched by the screen for $cacheKey")
                freshFromScreen
            } else if (existingJob?.isActive == true) {
                Log.d(TAG, "⏳ Waiting for existing fetchMediaDetails job to complete for $cacheKey")
                // Wait for the existing job to complete instead of skipping
                existingJob.join()
                // Check if we now have data
                val currentResult = _currentMediaDetails.value
                Log.d(TAG, if (currentResult is ApiResult.Success) "✅ Existing job completed successfully" else "⚠️ Existing job completed but no data")
                currentResult
            } else {
                // Use the shared fetchMediaDetails logic
                when (mediaType.lowercase()) {
                    "movie" -> {
                        // Don't fetch ratings during polling - only during initial load
                        // Ratings are static data that doesn't change frequently
                        val md = fetchMovieDetails(tmdbId)
                        if (md is ApiResult.Success) {
                            // Check if we already have cached ratings from initial load
                            val cachedRatings = getRatingsCached(tmdbId, "movie", 0L) // 0L = check cache only, no fetching
                            when (cachedRatings) {
                                is ApiResult.Success -> ApiResult.Success(md.data.copy(ratings = cachedRatings.data))
                                else -> md // Return without ratings during polling - they weren't available initially
                            }
                        } else md
                    }
                    "tv" -> {
                        // Don't fetch ratings during polling - only during initial load
                        // Ratings are static data that doesn't change frequently
                        val md = fetchTVDetails(tmdbId)
                        if (md is ApiResult.Success) {
                            // Check if we already have cached ratings from initial load
                            val cachedRatings = getRatingsCached(tmdbId, "tv", 0L) // 0L = check cache only, no fetching
                            when (cachedRatings) {
                                is ApiResult.Success -> ApiResult.Success(md.data.copy(ratings = cachedRatings.data))
                                else -> md // Return without ratings during polling - they weren't available initially
                            }
                        } else md
                    }
                    else -> ApiResult.Error(Exception("Invalid media type: $mediaType"))
                }
            }
            
            // Process result
            when (result) {
                is ApiResult.Success -> {
                    // Check if the media has download status
                    val hasDownloadStatus = result.data.mediaInfo?.downloadStatus?.isNotEmpty() == true
                    val duration = System.currentTimeMillis() - startTime
                    Log.d(TAG, "📝 Polling cycle #$pollingCycleCount: Updated data (hasDownloadStatus=$hasDownloadStatus, ratings cached only) in ${duration}ms")
                    
                    // Update the cache with the new data
                    updateMediaDetailsCache(tmdbId, mediaType, result.data)
                    
                    pollingFailureCount = 0  // Reset failure count on success
                    _pollingLoadingState.value = LoadingState.IDLE
                    success = true // Mark as successful
                }
                is ApiResult.Error -> {
                    pollingFailureCount++
                    Log.e(TAG, "❌ Polling cycle #$pollingCycleCount: Exception during update (failure #$pollingFailureCount): ${result.exception.message}", result.exception)
                    _pollingLoadingState.value = LoadingState.ERROR
                    
                    // Stop polling after too many failures
                    if (pollingFailureCount >= MAX_FAILURE_COUNT) {
                        Log.e(TAG, "🛑 Stopping polling after $pollingFailureCount consecutive failures")
                        _isPollingActive.value = false
                    }
                }
                is ApiResult.Loading -> {
                    // If we're still loading on initial load, consider it a success to continue polling
                    if (isInitialLoad) {
                        Log.d(TAG, "⏳ Initial load still in progress, will continue polling")
                        success = true
                    } else {
                        Log.w(TAG, "⚠️ Polling cycle #$pollingCycleCount: Unexpected Loading result")
                    }
                }
            }
        }
    } catch (_: TimeoutCancellationException) {
        pollingFailureCount++
        Log.e(TAG, "⏰ Polling cycle #$pollingCycleCount: Timeout after 15 seconds (failure #$pollingFailureCount)")
        _pollingLoadingState.value = LoadingState.ERROR
        
        // Stop polling after too many failures
        if (pollingFailureCount >= MAX_FAILURE_COUNT) {
            Log.e(TAG, "🛑 Stopping polling after $pollingFailureCount consecutive failures")
            _isPollingActive.value = false
        }
    } catch (e: Exception) {
        // Cancelled, not failed: rethrow instead of surfacing it as an error.
        currentCoroutineContext().ensureActive()
        pollingFailureCount++
        Log.e(TAG, "❌ Polling cycle #$pollingCycleCount: Exception during update (failure #$pollingFailureCount): ${e.message}", e)
        _pollingLoadingState.value = LoadingState.ERROR
        
        // Stop polling after too many failures
        if (pollingFailureCount >= MAX_FAILURE_COUNT) {
            Log.e(TAG, "🛑 Stopping polling after $pollingFailureCount consecutive failures")
            _isPollingActive.value = false
        }
    } finally {
        isCollectingPollingFlow = false
    }
    
    return success
}


/**
 * Loading state enum for polling operations
 */
enum class LoadingState {
    IDLE,
    LOADING,
    REFRESHING,
    ERROR
}
