package ca.devmesh.seerrtv.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.data.addToWatchlist
import ca.devmesh.seerrtv.data.deleteMedia
import ca.devmesh.seerrtv.data.deleteMediaFile
import ca.devmesh.seerrtv.data.deleteRequest
import ca.devmesh.seerrtv.data.getNewestRequest
import ca.devmesh.seerrtv.data.getProcessingRequests
import ca.devmesh.seerrtv.data.getRequests
import ca.devmesh.seerrtv.data.getWatchlistMembershipItems
import ca.devmesh.seerrtv.data.removeFromWatchlist
import ca.devmesh.seerrtv.data.updateRequestStatus
import kotlinx.coroutines.launch
import ca.devmesh.seerrtv.model.*
import kotlinx.coroutines.flow.*

// Request and watchlist actions (delete, approve/decline, add/remove) and the Requests row's
// download-progress refresh.

private fun SeerrViewModel.reloadRequestsRowIfStale() {
    if (!_requestsRowStale.value) return
    _requestsRowStale.value = false
    Log.d("SeerrTV", "⬇️ Reloading Requests row for server-side changes")
    refreshCategoryWithForce(MediaCategory.RECENT_REQUESTS)
}

/**
 * Re-reads Seerr's processing requests and patches download progress into the Requests row
 * in place. Never reorders or reloads the row, so the focused card stays put.
 */
suspend fun SeerrViewModel.refreshRequestDownloads() {
    val category = MediaCategory.RECENT_REQUESTS
    if (categoryLoadingState[category] == true) return
    val processing = when (val result = apiService.getProcessingRequests()) {
        is ApiResult.Success -> result.data.results
        else -> return
    }
    _requestDownloadPollMs.value = RequestDownloads.pollIntervalForProcessing(processing)

    // The row lists every request, so a request made or deleted anywhere else (web app,
    // another device) means it is out of date. Compared by total count and newest request.
    (apiService.getNewestRequest() as? ApiResult.Success)?.data?.let { newest ->
        val latest = newest.pageInfo.results to newest.results.firstOrNull()?.id
        val previous = requestsSnapshot
        requestsSnapshot = latest
        if (previous != null && previous != latest) {
            Log.d("SeerrTV", "⬇️ Requests changed on the server ($previous -> $latest)")
            _requestsRowStale.value = true
        }
    }

    val current = categoryMediaLists[category] ?: return
    val snapshot = current.toList()
    val patch = RequestDownloads.patch(snapshot, processing)
    var items = patch.items
    // A download that left the queue was imported (or removed): fetch its real availability
    // so the card's status icon changes too, not just the progress bar disappearing.
    for (info in patch.finished) {
        val details = if (info.mediaType == "movie") {
            apiService.getMovieDetails(info.tmdbId.toString())
        } else {
            apiService.getTVDetails(info.tmdbId.toString())
        }
        (details as? ApiResult.Success)?.data?.mediaInfo?.let { fresh ->
            items = RequestDownloads.applyStatus(items, fresh)
        }
    }
    // A download the row doesn't show yet also means a reload, so it appears (sorted first).
    // Remembered per title, so one that never makes the row's first page can't loop reloads.
    val unseen = patch.newDownloads - reloadedForDownloads
    if (unseen.isNotEmpty()) {
        reloadedForDownloads += unseen
        Log.d("SeerrTV", "⬇️ New download not in Requests row (${unseen.size})")
        _requestsRowStale.value = true
    }
    // The row shows the server's current requests, even while the user is on it.
    if (_requestsRowStale.value) {
        reloadRequestsRowIfStale()
        return
    }
    if (!patch.changed) return
    // The row may have reloaded while we were waiting on the network.
    if (categoryLoadingState[category] == true || current != snapshot) return
    Log.d("SeerrTV", "⬇️ Requests row download progress updated (${processing.size} processing)")
    current.clear()
    current.addAll(items)
    val pagination = (_categoryData.value[category] as? ApiResult.Success)?.paginationInfo
    _categoryData.value = _categoryData.value.toMutableMap().apply {
        put(category, ApiResult.Success(items, pagination))
    }
}

suspend fun SeerrViewModel.deleteRequest(requestId: Int) {
    Log.d("SeerrTV", "Deleting request $requestId")
    try {
        when (val result = apiService.deleteRequest(requestId)) {
            is ApiResult.Success -> {
                // Refresh the categories after deleting the request
                refreshAllCategories()
            }

            is ApiResult.Error -> {
                Log.e(
                    "SeerrTV",
                    "Failed to delete request $requestId: ${result.exception.message}"
                )
                if (handleApiError(result.exception, result.statusCode)) {
                    authErrorState.showError()
                }
            }

            is ApiResult.Loading -> {}
        }
    } catch (e: Exception) {
        Log.e("SeerrTV", "Error deleting request: ${e.message}")
    }
}

private fun SeerrViewModel.toWatchlistKey(mediaType: String?, tmdbId: Int?): String? {
    if (tmdbId == null) return null
    val normalizedType = when (mediaType?.lowercase()) {
        "movie" -> "movie"
        "tv", "series", "show" -> "tv"
        else -> return null
    }
    return "$normalizedType:$tmdbId"
}

internal fun SeerrViewModel.syncWatchlistMembershipFromMediaList(items: List<Media>) {
    val membership = items.mapNotNull { item ->
        val tmdbId = item.tmdbId ?: item.id
        toWatchlistKey(item.mediaType, tmdbId)
    }.toSet()
    _watchlistMembership.value = membership
}

fun SeerrViewModel.isInWatchlist(tmdbId: Int?, mediaType: String?): Boolean {
    val key = toWatchlistKey(mediaType, tmdbId) ?: return false
    return _watchlistMembership.value.contains(key)
}

suspend fun SeerrViewModel.refreshWatchlistMembership(): ApiResult<Unit> {
    return when (val result = apiService.getWatchlistMembershipItems()) {
        is ApiResult.Success -> {
            syncWatchlistMembershipFromMediaList(result.data)
            ApiResult.Success(Unit)
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

suspend fun SeerrViewModel.addToWatchlist(tmdbId: Int, mediaType: String, title: String? = null): ApiResult<Unit> {
    val key = toWatchlistKey(mediaType, tmdbId)
    val previousMembership = _watchlistMembership.value
    if (key != null) {
        _watchlistMembership.value = previousMembership + key
    }

    return when (val result = apiService.addToWatchlist(tmdbId, mediaType, title)) {
        is ApiResult.Success -> {
            refreshCategory(MediaCategory.WATCHLIST)
            ApiResult.Success(Unit)
        }
        is ApiResult.Error -> {
            _watchlistMembership.value = previousMembership
            result
        }
        is ApiResult.Loading -> result
    }
}

suspend fun SeerrViewModel.removeFromWatchlist(tmdbId: Int, mediaType: String): ApiResult<Unit> {
    val key = toWatchlistKey(mediaType, tmdbId)
    val previousMembership = _watchlistMembership.value
    if (key != null) {
        _watchlistMembership.value = previousMembership - key
    }

    return when (val result = apiService.removeFromWatchlist(tmdbId, mediaType)) {
        is ApiResult.Success -> {
            refreshCategory(MediaCategory.WATCHLIST)
            ApiResult.Success(Unit)
        }
        is ApiResult.Error -> {
            _watchlistMembership.value = previousMembership
            result
        }
        is ApiResult.Loading -> result
    }
}

fun SeerrViewModel.getRequestForMedia(mediaId: Int, is4k: Boolean? = null): Request? {
    // First check the media info's requests
    _currentMediaDetails.value.let { result ->
        if (result is ApiResult.Success) {
            val requests = result.data.mediaInfo?.requests
            if (requests != null) {
                // If is4k is specified, filter by that; otherwise return first request
                val filteredRequest = if (is4k != null) {
                    requests.find { it.is4k == is4k }
                } else {
                    requests.firstOrNull()
                }
                filteredRequest?.let { return it }
            }
        }
    }

    // Then check recent requests category
    _categoryData.value[MediaCategory.RECENT_REQUESTS]?.let { result ->
        if (result is ApiResult.Success) {
            val mediaItem = result.data.find { it.mediaInfo?.tmdbId == mediaId }
            val request = mediaItem?.request
            if (request != null) {
                // If is4k is specified, check if it matches; otherwise return the request
                return if (is4k == null || request.is4k == is4k) {
                    request
                } else {
                    null
                }
            }
        }
    }

    return null
}

/**
 * Get both regular and 4K requests for a specific media item
 * @param mediaId The TMDB ID of the media
 * @return Pair of (regularRequest, fourKRequest) - either can be null
 */
fun SeerrViewModel.getRequestsForMedia(mediaId: Int): Pair<Request?, Request?> {
    // First check the media info's requests
    _currentMediaDetails.value.let { result ->
        if (result is ApiResult.Success) {
            val requests = result.data.mediaInfo?.requests
            if (requests != null) {
                val regularRequest = requests.find { !it.is4k }
                val fourKRequest = requests.find { it.is4k }
                return Pair(regularRequest, fourKRequest)
            }
        }
    }

    // Then check recent requests category
    _categoryData.value[MediaCategory.RECENT_REQUESTS]?.let { result ->
        if (result is ApiResult.Success) {
            val mediaItem = result.data.find { it.mediaInfo?.tmdbId == mediaId }
            val request = mediaItem?.request
            if (request != null) {
                return if (request.is4k) {
                    Pair(null, request)
                } else {
                    Pair(request, null)
                }
            }
        }
    }

    return Pair(null, null)
}

fun SeerrViewModel.deleteMediaFile(mediaId: String) {
    setLastAction {
        viewModelScope.launch {
            try {
                Log.d("SeerrTV", "🗑️ Deleting media file: $mediaId")

                // Store the current items in the list before deletion
                val beforeSize = categoryMediaLists[MediaCategory.RECENT_REQUESTS]?.size ?: 0

                // Delete the media file
                apiService.deleteMediaFile(mediaId)

                // We'll need to refresh the category, but we can't do it without a context
                // So we'll set a flag that MainScreen can check
                setRefreshRequired(true)

                // 1. Clear the existing data
                categoryMediaLists[MediaCategory.RECENT_REQUESTS]?.clear()

                // 2. Reset the API pagination
                apiService.getRequests(reset = true)

                // 3. Force a carousel reset
                forceCarouselReset(MediaCategory.RECENT_REQUESTS, animate = true)

                // 4. Check the current size and log for debugging
                val afterSize = categoryMediaLists[MediaCategory.RECENT_REQUESTS]?.size ?: 0
                Log.d(
                    "SeerrTV",
                    "📊 RECENT_REQUESTS size change after media file deletion: $beforeSize -> $afterSize"
                )

                // 5. Emit a carousel update event to force recomposition
                _carouselUpdates.value = CarouselUpdateEvent(
                    category = MediaCategory.RECENT_REQUESTS,
                    itemsBefore = beforeSize,
                    itemsAfter = afterSize
                )

            } catch (e: Exception) {
                Log.e("SeerrTV", "Error deleting media file: ${e.message}")
                if (handleApiError(e)) {
                    authErrorState.showError()
                }
            }
        }
    }
}

fun SeerrViewModel.deleteMedia(mediaId: String) {
    setLastAction {
        viewModelScope.launch {
            try {
                Log.d("SeerrTV", "🗑️ Deleting media: $mediaId")

                // Store the current items in the list before deletion
                val beforeSize = categoryMediaLists[MediaCategory.RECENT_REQUESTS]?.size ?: 0

                // Delete the media
                apiService.deleteMedia(mediaId)

                // We'll need to refresh the category, but we can't do it without a context
                // So we'll set a flag that MainScreen can check
                setRefreshRequired(true)

                // 1. Clear the existing data
                categoryMediaLists[MediaCategory.RECENT_REQUESTS]?.clear()

                // 2. Reset the API pagination
                apiService.getRequests(reset = true)

                // 3. Force a carousel reset
                forceCarouselReset(MediaCategory.RECENT_REQUESTS, animate = true)

                // 4. Check the current size and log for debugging
                val afterSize = categoryMediaLists[MediaCategory.RECENT_REQUESTS]?.size ?: 0
                Log.d(
                    "SeerrTV",
                    "📊 RECENT_REQUESTS size change after media deletion: $beforeSize -> $afterSize"
                )

                // 5. Emit a carousel update event to force recomposition
                _carouselUpdates.value = CarouselUpdateEvent(
                    category = MediaCategory.RECENT_REQUESTS,
                    itemsBefore = beforeSize,
                    itemsAfter = afterSize
                )

            } catch (e: Exception) {
                Log.e("SeerrTV", "Error deleting media: ${e.message}")
                if (handleApiError(e)) {
                    authErrorState.showError()
                }
            }
        }
    }
}

suspend fun SeerrViewModel.updateRequestStatus(requestId: Int, status: Int) {
    try {
        when (val result = apiService.updateRequestStatus(requestId, status)) {
            is ApiResult.Success -> {
                // Refresh the categories after updating the request
                refreshAllCategories()
            }

            is ApiResult.Error -> {
                Log.e(
                    "SeerrTV",
                    "Failed to update request $requestId status: ${result.exception.message}"
                )
                if (handleApiError(result.exception, result.statusCode)) {
                    authErrorState.showError()
                }
            }

            is ApiResult.Loading -> {}
        }
    } catch (e: Exception) {
        Log.e("SeerrTV", "Error updating request status: ${e.message}")
    }
}
