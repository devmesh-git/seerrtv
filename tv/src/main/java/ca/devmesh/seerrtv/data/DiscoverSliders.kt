package ca.devmesh.seerrtv.data

import ca.devmesh.seerrtv.model.Discover
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import kotlinx.serialization.Serializable

// Seerr's configured discover sliders (home-screen rows) and their media.

/**
 * Raw JSON model for a single slider entry from GET /api/v1/settings/discover.
 * Maps 1:1 to the server's DiscoverSlider entity.
 */
@Serializable
data class DiscoverSliderDto(
    val id: Int,
    val type: Int,
    val order: Int,
    val isBuiltIn: Boolean,
    val enabled: Boolean,
    val title: String? = null,
    val data: String? = null
)

/**
 * Fetches the full list of discover sliders configured on the server,
 * including both built-in sliders and any custom sliders the user has added
 * via the Seerr web UI.
 *
 * Endpoint: GET /api/v1/settings/discover
 */
suspend fun SeerrApiService.getDiscoverSliders(): ApiResult<List<ca.devmesh.seerrtv.viewmodel.DiscoverSlider>> {
    return when (val result = executeApiCall<List<DiscoverSliderDto>>("settings/discover")) {
        is ApiResult.Success -> ApiResult.Success(
            result.data.mapNotNull { dto ->
                val type = ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.fromValue(dto.type)
                    ?: return@mapNotNull null
                ca.devmesh.seerrtv.viewmodel.DiscoverSlider(
                    id = dto.id,
                    type = type,
                    order = dto.order,
                    isBuiltIn = dto.isBuiltIn,
                    enabled = dto.enabled,
                    title = dto.title,
                    data = dto.data
                )
            }
        )
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

/**
 * Fetches media items for a custom discover slider row on the home screen.
 * Each slider gets its own pagination state keyed by "custom_slider_{id}" so
 * multiple custom sliders of the same type don't share page counters.
 *
 * @param slider The custom slider to fetch content for
 * @param reset When true, resets pagination to page 1
 * @param loadMore When true, fetches the next page
 */
suspend fun SeerrApiService.getCustomSliderMedia(
    slider: ca.devmesh.seerrtv.viewmodel.DiscoverSlider,
    reset: Boolean = false,
    loadMore: Boolean = false
): ApiResult<Discover> {
    val paginationKey = "custom_slider_${slider.id}"
    if (reset || !loadMore) resetPaginationState(paginationKey)
    val state = getOrCreatePaginationState(paginationKey)
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    val dataId = slider.data ?: return ApiResult.Error(Exception("Custom slider has no data ID"))

    val baseEndpoint = when (slider.type) {
        ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_MOVIE_KEYWORD ->
            "discover/movies?keywords=$dataId"
        ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_TV_KEYWORD ->
            "discover/tv?keywords=$dataId"
        ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_MOVIE_GENRE ->
            "discover/movies?genre=$dataId"
        ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_TV_GENRE ->
            "discover/tv?genre=$dataId"
        ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_STUDIO ->
            "discover/movies/studio/$dataId"
        ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_NETWORK ->
            "discover/tv/network/$dataId"
        ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_MOVIE_STREAMING_SERVICES ->
            streamingServicesEndpoint("discover/movies", dataId)
        ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_TV_STREAMING_SERVICES ->
            streamingServicesEndpoint("discover/tv", dataId)
        else -> return ApiResult.Error(Exception("Unsupported custom slider type: ${slider.type}"))
    }

    val pageEndpoint = if (baseEndpoint.contains("?")) {
        "$baseEndpoint&page=${state.currentPage}"
    } else {
        "$baseEndpoint?page=${state.currentPage}"
    }
    val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)

    return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
        is ApiResult.Success -> {
            state.totalPages = result.data.totalPages
            state.totalResults = result.data.totalResults
            state.hasMorePages = state.currentPage < state.totalPages
            if (state.hasMorePages && result.data.results.isNotEmpty()) {
                state.currentPage++
            }
            ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}
