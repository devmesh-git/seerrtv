package ca.devmesh.seerrtv.viewmodel

import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import android.util.Log
import androidx.lifecycle.viewModelScope
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.data.CardMetadata
import ca.devmesh.seerrtv.data.getRequests
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import ca.devmesh.seerrtv.model.*
import kotlinx.coroutines.flow.*

// The Recently Added and Recent Requests rows, whose cards need a per-title details fetch.

/**
 * Card metadata for one home-row title: from [cardMetadataStore] when it has a fresh entry,
 * otherwise fetched from movie/{id} or tv/{id}. A fetch already running for the same title
 * (the other row asking for it) is joined instead of repeated, and at most
 * [CARD_DETAILS_CONCURRENCY] fetches run at once across both rows. Null if the fetch failed.
 */
private suspend fun SeerrViewModel.fetchCardMetadata(mediaType: String, tmdbId: String): CardMetadata? {
    // Titles and overviews are localized, so the language is part of the key.
    val key = "$mediaType/$tmdbId/${SharedPreferencesUtil.getDiscoveryLanguage(context)}"
    cardMetadataStore.get(key)?.let { return it }
    val fetch = cardDetailsLock.withLock {
        cardDetailsInFlight.getOrPut(key) {
            // LAZY: started by await() below, after the lock is released, so the finally
            // block can never try to re-take it while it is still held.
            viewModelScope.async(start = CoroutineStart.LAZY) {
                try {
                    val result = cardDetailsPermits.withPermit {
                        if (mediaType == "movie") apiService.getMovieDetails(tmdbId)
                        else apiService.getTVDetails(tmdbId)
                    }
                    (result as? ApiResult.Success)?.data?.let { d ->
                        CardMetadata(
                            id = d.id,
                            title = d.title,
                            name = d.name,
                            originalTitle = d.originalTitle,
                            overview = d.overview,
                            posterPath = d.posterPath,
                            backdropPath = d.backdropPath,
                            genreIds = d.genres.map { it.id },
                            releaseDate = d.releaseDate,
                            firstAirDate = d.firstAirDate,
                            voteAverage = d.voteAverage
                        ).also { cardMetadataStore.put(key, it) }
                    }
                } finally {
                    cardDetailsLock.withLock { cardDetailsInFlight.remove(key) }
                }
            }
        }
    }
    return fetch.await()
}

internal suspend fun SeerrViewModel.fetchRecentlyAdded(forceRefresh: Boolean): ApiResult<List<Media>> {
    return try {
        when (val response = apiService.getRecentlyAdded(reset = forceRefresh)) {
            is ApiResult.Success -> {
                val newMedia = response.data.results.mapNotNull { result ->
                    try {
                        val mediaInfo = MediaInfo(
                            createdAt = result.createdAt ?: "",
                            downloadStatus = emptyList(),
                            downloadStatus4k = emptyList(),
                            externalServiceId = null,
                            externalServiceId4k = null,
                            externalServiceSlug = null,
                            externalServiceSlug4k = null,
                            id = result.id,
                            imdbId = result.imdbId,
                            iOSPlexUrl = null,
                            issues = null,
                            lastSeasonChange = result.lastSeasonChange ?: "",
                            mediaAddedAt = null,
                            mediaType = result.mediaType,
                            plexUrl = null,
                            ratingKey = null,
                            ratingKey4k = null,
                            requests = null,
                            seasons = null,
                            serviceId = null,
                            serviceId4k = null,
                            serviceUrl = null,
                            status = result.status ?: 0,
                            status4k = result.status4k ?: 0,
                            tmdbId = result.tmdbId ?: 0,
                            tvdbId = result.tvdbId ?: 0,
                            updatedAt = result.updatedAt ?: ""
                        )
                        Media(
                            adult = null,
                            backdropPath = "",
                            createdAt = "",
                            externalServiceId = result.externalServiceId,
                            externalServiceId4k = result.externalServiceId4k,
                            externalServiceSlug = result.externalServiceSlug,
                            externalServiceSlug4k = result.externalServiceSlug4k,
                            genreIds = emptyList(),
                            id = result.tmdbId ?: 0,
                            imdbId = "",
                            iOSPlexUrl = result.iOSPlexUrl,
                            lastSeasonChange = "",
                            mediaAddedAt = "",
                            mediaInfo = mediaInfo,
                            mediaType = result.mediaType,
                            name = "",
                            originalLanguage = "",
                            originalTitle = "",
                            overview = "",
                            plexUrl = result.plexUrl,
                            popularity = 0.0,
                            posterPath = "",
                            ratingKey = result.ratingKey,
                            ratingKey4k = result.ratingKey4k,
                            releaseDate = "",
                            seasons = result.seasons,
                            serviceId = result.serviceId,
                            serviceId4k = result.serviceId4k,
                            serviceUrl = result.serviceUrl,
                            status = 0,
                            status4k = 0,
                            title = "",
                            tmdbId = 0,
                            tvdbId = 0,
                            updatedAt = "",
                            video = null,
                            voteAverage = 0.0,
                            voteCount = 0
                        )
                    } catch (e: Exception) {
                        Log.e("SeerrTV", "Error parsing MediaResult: ${e.message}")
                        null
                    }
                }

                // One async per card so the fetches overlap; awaitAll keeps the list order.
                val updatedMedia = coroutineScope {
                    newMedia.map { media ->
                        async {
                            val meta = when (media.mediaType) {
                                "movie", "tv" -> fetchCardMetadata(media.mediaType, media.id.toString())
                                else -> null
                            }
                            if (meta != null) {
                                media.copy(
                                    title = meta.title ?: meta.name ?: "",
                                    name = meta.name ?: "",
                                    posterPath = meta.posterPath ?: "",
                                    backdropPath = meta.backdropPath ?: "",
                                    overview = meta.overview,
                                    genreIds = meta.genreIds,
                                    releaseDate = meta.releaseDate,
                                    firstAirDate = meta.firstAirDate,
                                    voteAverage = meta.voteAverage
                                )
                            } else {
                                media
                            }
                        }
                    }.awaitAll()
                }
                cardMetadataStore.persist()
                ApiResult.Success(updatedMedia, response.paginationInfo)
            }

            is ApiResult.Error -> {
                Log.e("SeerrTV", "Error fetching recently added: ${response.exception.message}")
                ApiResult.Error(response.exception)
            }

            is ApiResult.Loading -> ApiResult.Loading
        }
    } catch (e: Exception) {
        // Cancelled, not failed: rethrow instead of surfacing it as an error.
        currentCoroutineContext().ensureActive()
        Log.e("SeerrTV", "Exception in fetchRecentlyAdded: ${e.message}")
        ApiResult.Error(e)
    }
}

internal suspend fun SeerrViewModel.fetchRecentRequests(forceRefresh: Boolean): ApiResult<List<Media>> {
    return try {
        // Get requests with pagination
        when (val response = apiService.getRequests(reset = forceRefresh)) {
            is ApiResult.Success<RequestResponse> -> {
                val mediaList = mutableListOf<Media>()

                // Process each request and fetch media details. One scope around the whole
                // list so the fetches overlap; a coroutineScope per item would wait for each
                // fetch before starting the next. fetchCardMetadata caps the concurrency.
                val fetchedMedia = coroutineScope {
                    response.data.results.map { request ->
                        async {
                            val mediaType = request.media.mediaType
                            val mediaId = request.media.tmdbId.toString()
                            // Get detailed media information
                            val meta = fetchCardMetadata(mediaType, mediaId)
                            if (meta != null) {
                                // Convert to Media object with all required details
                                Media(
                                    id = meta.id,
                                    mediaType = request.media.mediaType,
                                    tmdbId = request.media.tmdbId,
                                    tvdbId = request.media.tvdbId,
                                    imdbId = request.media.imdbId,
                                    status = request.media.status,
                                    status4k = request.media.status4k,
                                    createdAt = request.createdAt,
                                    updatedAt = request.updatedAt,
                                    lastSeasonChange = request.media.lastSeasonChange,
                                    mediaAddedAt = request.media.mediaAddedAt,
                                    serviceId = request.media.serviceId,
                                    serviceId4k = request.media.serviceId4k,
                                    externalServiceId = request.media.externalServiceId,
                                    externalServiceId4k = request.media.externalServiceId4k,
                                    externalServiceSlug = request.media.externalServiceSlug,
                                    externalServiceSlug4k = request.media.externalServiceSlug4k,
                                    ratingKey = request.media.ratingKey,
                                    ratingKey4k = request.media.ratingKey4k,
                                    serviceUrl = request.media.serviceUrl,
                                    title = meta.title ?: meta.name ?: "",
                                    originalTitle = meta.originalTitle ?: "",
                                    name = meta.name ?: "",
                                    overview = meta.overview,
                                    genreIds = meta.genreIds,
                                    releaseDate = meta.releaseDate,
                                    firstAirDate = meta.firstAirDate,
                                    voteAverage = meta.voteAverage,
                                    posterPath = meta.posterPath ?: "",
                                    backdropPath = meta.backdropPath ?: "",
                                    mediaInfo = request.media.copy(
                                        seasons = request.seasons.map { requestSeason ->
                                            Season(
                                                id = requestSeason.id,
                                                seasonNumber = requestSeason.seasonNumber,
                                                status = requestSeason.status,
                                                airDate = null,
                                                episodeCount = null,
                                                name = null,
                                                overview = null,
                                                posterPath = null,
                                                status4k = null,
                                                createdAt = null,
                                                updatedAt = null
                                            )
                                        },
                                        requests = null  // Keep requests as null since we'll use the request field
                                    ),
                                    request = request
                                )
                            } else {
                                Log.e(
                                    "SeerrTV",
                                    "Failed to get details for media $mediaId"
                                )
                                null
                            }
                        }
                    }.awaitAll()
                }

                // awaitAll keeps the request order; drop the items whose details failed
                mediaList.addAll(fetchedMedia.filterNotNull())
                cardMetadataStore.persist()

                ApiResult.Success(mediaList, response.paginationInfo)
            }

            is ApiResult.Error -> {
                Log.e(
                    "SeerrTV",
                    "Error fetching recent requests: ${response.exception.message}"
                )
                ApiResult.Error(response.exception)
            }

            is ApiResult.Loading -> ApiResult.Loading
        }
    } catch (e: Exception) {
        // Cancelled, not failed: rethrow instead of surfacing it as an error.
        currentCoroutineContext().ensureActive()
        Log.e("SeerrTV", "Error in fetchRecentRequests: ${e.message}")
        ApiResult.Error(e)
    }
}
