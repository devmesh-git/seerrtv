package ca.devmesh.seerrtv.data

import android.util.Log
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.SeerrApiService.Companion.DEFAULT_PAGE_SIZE
import ca.devmesh.seerrtv.model.Discover
import ca.devmesh.seerrtv.model.Media
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.model.MediaRequestBody
import ca.devmesh.seerrtv.model.Request
import ca.devmesh.seerrtv.model.RequestResponse
import io.ktor.http.HttpMethod
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.coroutines.awaitAll

// Media requests (create, list, approve/decline, delete) and the user's watchlist.

@Serializable
private data class WatchlistRequestBody(
    val tmdbId: Int,
    val mediaType: String,
    val title: String? = null
)

/**
 * Returns the "Your Watchlist" media for the current user.
 *
 * This uses Overseerr/Seerr's /discover/watchlist endpoint. The watchlist API returns
 * minimal data (tmdbId, title, mediaType) without artwork, overview or status. We enrich
 * items missing poster data by fetching full details from the movie/tv endpoints.
 */
suspend fun SeerrApiService.getWatchlist(reset: Boolean = false): ApiResult<List<Media>> {
    val endpoint = "discover/watchlist"
    if (reset) resetPaginationState(endpoint)
    return when (val result = fetchSinglePage(endpoint)) {
        is ApiResult.Success -> ApiResult.Success(
            data = enrichWatchlist(result.data.results),
            paginationInfo = result.paginationInfo
        )
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

/**
 * Fetches the details of watchlist items that came without them.
 * The Seerr discover/watchlist API returns only tmdbId, title, mediaType.
 */
private suspend fun SeerrApiService.enrichWatchlist(results: List<Media>): List<Media> = coroutineScope {
    results.map { media ->
        async {
            val base = media.tmdbId?.let { tid ->
                if (tid > 0 && media.id != tid) media.copy(id = tid) else media
            } ?: media
            if (base.posterPath.isNullOrBlank()) {
                // Same sentinel as main-screen rows: tmdbId may be 0 while id is the real TMDB id.
                val tmdbKey =
                    (base.tmdbId?.takeIf { it > 0 } ?: base.id.takeIf { it > 0 } ?: base.tmdbId ?: base.id).toString()
                val details = when (base.mediaType.lowercase()) {
                    "movie" -> getMovieDetails(tmdbKey)
                    "tv" -> getTVDetails(tmdbKey)
                    else -> null
                }
                if (details is ApiResult.Success) base.withDetails(details.data) else base
            } else base
        }
    }.awaitAll()
}

/** Everything the card and the home header show, including the status. */
private fun Media.withDetails(details: MediaDetails): Media = copy(
    title = details.title ?: title,
    name = details.name ?: name,
    overview = details.overview,
    genreIds = details.genres.map { it.id },
    releaseDate = details.releaseDate,
    firstAirDate = details.firstAirDate,
    voteAverage = details.voteAverage,
    posterPath = details.posterPath,
    backdropPath = details.backdropPath,
    mediaInfo = mediaInfo ?: details.mediaInfo
)

suspend fun SeerrApiService.requestMedia(requestBody: MediaRequestBody): ApiResult<Boolean> {
    val jsonPayload = json.encodeToString(requestBody)
    Log.d("SeerrApiService", "Request Media Payload: $jsonPayload")
    return executeApiCall("request", HttpMethod.Post, jsonPayload)
}

suspend fun SeerrApiService.getRequests(
    reset: Boolean = false,
    sort: String = "modified"
): ApiResult<RequestResponse> {
    val endpoint = "request"
    if (reset) resetPaginationState(endpoint)
    
    val state = getOrCreatePaginationState(endpoint)
    val skip = (state.currentPage - 1) * DEFAULT_PAGE_SIZE
    
    return when (val result = executeApiCall<RequestResponse>("$endpoint?filter=all&take=$DEFAULT_PAGE_SIZE&sort=$sort&skip=$skip")) {
        is ApiResult.Success -> {
            state.totalResults = result.data.pageInfo.results
            state.totalPages = result.data.pageInfo.pages
            
            // Calculate total items retrieved so far
            val itemsRetrievedSoFar = (state.currentPage - 1) * DEFAULT_PAGE_SIZE + result.data.results.size
            
            // More accurate check for hasMorePages: compare items retrieved so far with total results
            state.hasMorePages = itemsRetrievedSoFar < state.totalResults
            
            if (BuildConfig.DEBUG) {
                Log.d("SeerrApiService", "Request pagination: page ${state.currentPage}/${state.totalPages}, " +
                    "items so far: $itemsRetrievedSoFar/${state.totalResults}, " +
                    "hasMorePages: ${state.hasMorePages}")
            }
            
            // Only increment the page counter after a successful API call with results
            if (state.hasMorePages && result.data.results.isNotEmpty()) {
                state.currentPage++
            }

            ApiResult.Success(result.data, state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

/**
 * One page of approved requests whose media isn't fully available yet — everything that can
 * be downloading. Separate from [getRequests] so polling never moves the Requests row's
 * pagination. Seerr fills each media's downloadStatus from its once-a-minute download sync.
 */
suspend fun SeerrApiService.getProcessingRequests(take: Int = 100): ApiResult<RequestResponse> =
    executeApiCall("request?filter=processing&take=$take&skip=0&sort=modified")

/**
 * The newest request and the total count, for spotting requests made or deleted elsewhere
 * (the web app, another device) without reloading the Requests row on every check.
 */
suspend fun SeerrApiService.getNewestRequest(): ApiResult<RequestResponse> =
    executeApiCall("request?filter=all&take=1&skip=0&sort=added")

suspend fun SeerrApiService.addToWatchlist(
    tmdbId: Int,
    mediaType: String,
    title: String? = null
): ApiResult<Boolean> {
    val body = json.encodeToString(
        WatchlistRequestBody(
            tmdbId = tmdbId,
            mediaType = mediaType.lowercase(),
            title = title
        )
    )
    return executeApiCall("watchlist", HttpMethod.Post, body)
}

suspend fun SeerrApiService.removeFromWatchlist(tmdbId: Int, mediaType: String): ApiResult<Unit> {
    val withQuery = "watchlist/$tmdbId?mediaType=${mediaType.lowercase()}"
    return when (val result = executeApiCall<Unit>(withQuery, HttpMethod.Delete)) {
        is ApiResult.Error -> {
            val msg = result.exception.message.orEmpty()
            val openApiRejectedQuery =
                result.statusCode == 400 &&
                    msg.contains("Unknown query parameter", ignoreCase = true)
            if (openApiRejectedQuery) {
                executeApiCall("watchlist/$tmdbId", HttpMethod.Delete)
            } else {
                result
            }
        }
        else -> result
    }
}

suspend fun SeerrApiService.getWatchlistMembershipItems(): ApiResult<List<Media>> {
    val membershipItems = mutableListOf<Media>()
    var page = 1
    var totalPages = 1

    while (page <= totalPages) {
        when (val result = executeApiCall<Discover>("discover/watchlist?page=$page")) {
            is ApiResult.Success -> {
                membershipItems.addAll(result.data.results)
                totalPages = result.data.totalPages.coerceAtLeast(1)
                page++
            }
            is ApiResult.Error -> return result
            is ApiResult.Loading -> return result
        }
    }

    return ApiResult.Success(membershipItems)
}

suspend fun SeerrApiService.deleteRequest(requestId: Int): ApiResult<Unit> {
    return executeApiCall("request/$requestId", HttpMethod.Delete)
}

/**
 * Update the status of a request.
 * Permission Requirements:
 * - MANAGE_REQUESTS (16) permission required
 * - ADMIN (2) permission also grants this ability
 *
 * @param requestId The ID of the request to update
 * @param status The new status: 2 (APPROVED) or 3 (DECLINED)
 */
suspend fun SeerrApiService.updateRequestStatus(requestId: Int, status: Int): ApiResult<Request> {
    require(status in listOf(2, 3)) {
        "Status must be either 2 (APPROVED) or 3 (DECLINED)"
    }
    // Convert the integer status to the appropriate string value for the API
    val statusString = when (status) {
        2 -> "approve"
        3 -> "decline"
        else -> throw IllegalArgumentException("Invalid status value")
    }
    return executeApiCall("request/$requestId/$statusString", HttpMethod.Post)
}

/** Without is4k the server deletes the HD copy, also for a 4K request. */
internal fun mediaFileEndpoint(mediaId: String, is4k: Boolean) = "media/$mediaId/file?is4k=$is4k"

/** Removes one tier of a title from Radarr or Sonarr, files included. */
suspend fun SeerrApiService.deleteMediaFile(mediaId: String, is4k: Boolean): ApiResult<Unit> {
    return executeApiCall(mediaFileEndpoint(mediaId, is4k), HttpMethod.Delete)
}
