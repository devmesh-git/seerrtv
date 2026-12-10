package ca.devmesh.seerrtv.data

import android.util.Log
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.SeerrApiService.CompanySearchResult
import ca.devmesh.seerrtv.data.SeerrApiService.PaginatedResponse
import ca.devmesh.seerrtv.model.BrowseModels
import ca.devmesh.seerrtv.model.ContentRating
import ca.devmesh.seerrtv.model.Discover
import ca.devmesh.seerrtv.model.Keyword
import ca.devmesh.seerrtv.model.MediaType
import ca.devmesh.seerrtv.model.Provider
import ca.devmesh.seerrtv.model.Region
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

// Browse (filtered discover) and the option lists behind the filters drawer.

internal fun String.encodeForOverseerr(): String {
    return URLEncoder.encode(this, StandardCharsets.UTF_8.toString())
        .replace("+", "%20") // Replace + with %20 for spaces
        .replace("*", "%2A") // Replace * with %2A for asterisks
}

/**
 * Browse media with filters and sorting
 * Maps MediaFilters and SortOption to Jellyseerr/TMDB discover endpoint parameters
 */
suspend fun SeerrApiService.browseMedia(
    mediaType: MediaType,
    filters: BrowseModels.MediaFilters,
    sort: BrowseModels.SortOption,
    loadMore: Boolean = false
): ApiResult<Discover> {
    if (!loadMore) {
        val cacheKey = "browse_${mediaType.name.lowercase()}_${filters.hashCode()}_${sort.hashCode()}"
        resetPaginationState(cacheKey)
    }

    val state = getOrCreatePaginationState("browse_${mediaType.name.lowercase()}_${filters.hashCode()}_${sort.hashCode()}")

    // Build the base endpoint
    val baseEndpoint = when (mediaType) {
        MediaType.MOVIE -> "discover/movies"
        MediaType.TV -> "discover/tv"
    }
    
    // Build query parameters
    val params = mutableListOf<String>()
    
    // Add page parameter
    params.add("page=${state.currentPage}")

    // NOTE: no `language=<discovery locale>` here, deliberately.
    //
    // `discover/movies` and `discover/tv` are the two discover routes where the server treats
    // `language` as the ORIGINAL-LANGUAGE FILTER, not the display locale:
    //     language: req.locale ?? query.language,   // display — account setting wins
    //     originalLanguage: query.language,         // -> TMDB with_original_language
    // Display locale on these two routes comes from the user's Seerr account setting and cannot
    // be overridden per-request. Sending the discovery locale here silently filtered results to
    // titles whose ORIGINAL language matched (e.g. a German user saw only German-original
    // titles) and collided with the filter below.
    //
    // Every other discover route uses the opposite precedence
    // (`req.query.language ?? req.locale`), so `language=<locale>` remains correct there —
    // do not "fix" those call sites to match this one.

    // NOTE: no `query=` here either. The server's OpenAPI validation rejects `query` as an
    // unknown parameter on `discover/movies|tv`, failing the whole request — this is what
    // emptied the Movies/Series browse grids after a main-menu search left a stale query in
    // the shared view model. Text search is the `search` endpoint's job (the browse screens'
    // search box already routes typed queries through debouncedSearch -> search).

    // Add date filters
    filters.releaseFrom?.let { params.add("${if (mediaType == MediaType.MOVIE) "primaryReleaseDateGte" else "firstAirDateGte"}=$it") }
    filters.releaseTo?.let { params.add("${if (mediaType == MediaType.MOVIE) "primaryReleaseDateLte" else "firstAirDateLte"}=$it") }
    
    // Add genre filters (using comma for multiple genres, URL encoded)
if (filters.genres.isNotEmpty()) {
    val genreValue = filters.genres.joinToString(",")
    params.add("genre=${genreValue.encodeForOverseerr()}")
}

// Add keyword filters (using comma for multiple keywords, URL encoded)
// Note: Jellyseerr uses 'keywords' not 'with_keywords' (TMDB uses with_keywords)
if (filters.keywords.isNotEmpty()) {
    val keywordValue = filters.keywords.joinToString(",")
    params.add("keywords=${keywordValue.encodeForOverseerr()}")
}
if (filters.excludeKeywords.isNotEmpty()) {
    val excludeValue = filters.excludeKeywords.joinToString(",")
    params.add("excludeKeywords=${excludeValue.encodeForOverseerr()}")
}

// Add original language filter — bare ISO 639-1 code, e.g. `language=ja`.
// The server passes this straight through as TMDB's with_original_language.
// (The previous `server|` prefix was not a Seerr convention: `server` is a sentinel in the
// Seerr web UI's language dropdown meaning "use account default", which a frontend bug lets
// leak into the query string. The API has no such token and forwards it to TMDB verbatim,
// which matches nothing.)
filters.originalLanguage?.let {
    params.add("language=${it.encodeForOverseerr()}")
}

// Add content rating filters (certification)
if (filters.contentRatings.isNotEmpty()) {
    // Always specify certification country, defaulting to US if not set
    val regionParam = filters.region ?: "US"
    params.add("certificationCountry=$regionParam")
    val certificationValue = filters.contentRatings.joinToString("|")
    params.add("certification=${certificationValue.encodeForOverseerr()}")
    params.add("certificationMode=exact")
}

// Add runtime filters
filters.runtimeMin?.let { params.add("withRuntimeGte=$it") }
filters.runtimeMax?.let { params.add("withRuntimeLte=$it") }

// Add user score filters
filters.userScoreMin?.let { params.add("voteAverageGte=$it") }
filters.userScoreMax?.let { params.add("voteAverageLte=$it") }

// Add vote count filters
filters.voteCountMin?.let { params.add("voteCountGte=$it") }
filters.voteCountMax?.let { params.add("voteCountLte=$it") }

// Add studio/network filters
if (mediaType == MediaType.MOVIE && filters.studio != null) {
    // Jellyseerr uses 'studio' parameter (singular) - only one studio allowed
    params.add("studio=${filters.studio}")
} else if (mediaType == MediaType.TV && filters.networks.isNotEmpty()) {
    params.add("with_networks=${filters.networks.joinToString("|")}")
}

// Add watch provider filters
if (filters.watchProviders.isNotEmpty()) {
    val providerValue = filters.watchProviders.joinToString("|")
    params.add("watchProviders=${providerValue.encodeForOverseerr()}")
    // Use watchRegion if set, otherwise default to US
    val regionValue = filters.watchRegion ?: "US"
    params.add("watchRegion=$regionValue")
}

// Add sort parameter
// Note: Jellyseerr uses 'sortBy' (camelCase), TMDB uses 'sort_by' (snake_case)
params.add("sortBy=${sort.apiParameter}")
    
    // Build final endpoint
    val endpoint = if (params.isNotEmpty()) {
        "$baseEndpoint?${params.joinToString("&")}"
    } else {
        baseEndpoint
    }
    
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "Browse query: $endpoint")
    }
    
    return when (val result = executeApiCall<Discover>(endpoint)) {
        is ApiResult.Success -> {
            val data = result.data
            
            // Update pagination state
            state.totalPages = data.totalPages
            state.totalResults = data.totalResults
            state.hasMorePages = state.currentPage < state.totalPages
            
            // Only increment the page counter after a successful API call with results
            if (state.hasMorePages && data.results.isNotEmpty()) {
                state.currentPage++
            }
            
            if (BuildConfig.DEBUG) {
                Log.d("SeerrApiService", "Browse results: page ${state.currentPage}/${state.totalPages}, " +
                    "results=${data.results.size}, hasMore=${state.hasMorePages}")
            }
            
            ApiResult.Success(data.withVisibleResults(), state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

/**
 * Get available regions for watch providers.
 */
suspend fun SeerrApiService.getRegions(): ApiResult<List<Region>> {
    return executeApiCall<List<Region>>("watchproviders/regions").mapData { regions ->
        regions.sortedBy { it.english_name }
    }
}

/**
 * Get available watch providers for a specific media type and region.
 */
suspend fun SeerrApiService.getWatchProviders(mediaType: MediaType, region: String): ApiResult<List<Provider>> {
    val endpoint = when (mediaType) {
        MediaType.MOVIE -> "watchproviders/movies?watchRegion=$region"
        MediaType.TV -> "watchproviders/tv?watchRegion=$region"
    }
    return executeApiCall<List<Provider>>(endpoint)
}

/**
 * Languages supported by TMDB, fetched from the Seerr API (`GET /api/v1/languages`),
 * sorted by English name. Mirrors [getRegions]; the caller treats a failure as an empty list.
 */
suspend fun SeerrApiService.getLanguages(): ApiResult<List<ca.devmesh.seerrtv.model.FilterLanguage>> {
    return executeApiCall<List<ca.devmesh.seerrtv.model.FilterLanguage>>("languages").mapData { languages ->
        languages.sortedBy { it.english_name }
    }
}

/**
 * Get content ratings.
 * Returns a static list of standard certifications.
 */
fun SeerrApiService.getContentRatings(): List<ContentRating> {
    return listOf(
        ContentRating("G", "General Audiences", 1),
        ContentRating("PG", "Parental Guidance Suggested", 2),
        ContentRating("PG-13", "Parents Strongly Cautioned", 3),
        ContentRating("R", "Restricted", 4),
        ContentRating("NC-17", "Adults Only", 5),
        ContentRating("TV-Y", "All Children", 1),
        ContentRating("TV-Y7", "Directed to Older Children", 2),
        ContentRating("TV-G", "General Audience", 3),
        ContentRating("TV-PG", "Parental Guidance Suggested", 4),
        ContentRating("TV-14", "Parents Strongly Cautioned", 5),
        ContentRating("TV-MA", "Mature Audience Only", 6)
    )
}

/**
 * Search for keywords.
 * Uses the specific keyword search endpoint if available, or falls back to general search.
 * Note: Jellyseerr/Overseerr usually proxies TMDB, so we try to hit a keyword search endpoint.
 * If that fails, we might need to adjust.
 */
suspend fun SeerrApiService.searchKeywords(query: String): ApiResult<List<Keyword>> {
    if (query.isBlank()) return ApiResult.Success(emptyList())
    
    // Try the standard TMDB-like endpoint which Overseerr often exposes
    // If this 404s, we might need to check if there's another way.
    // Based on research, Overseerr proxies TMDB search.
    val encodedQuery = query.encodeForOverseerr()
    return executeApiCall<PaginatedResponse<Keyword>>("search/keyword?query=$encodedQuery").mapData { it.results }
}

/** Single keyword by TMDB id — used to label selected keyword filters that aren't in the current search results. */
suspend fun SeerrApiService.getKeyword(keywordId: Int): ApiResult<Keyword> =
    executeApiCall<Keyword>("keyword/$keywordId")

/**
 * Search for studios/companies.
 * Uses the company search endpoint to find studios by name.
 */
suspend fun SeerrApiService.searchStudios(query: String): ApiResult<List<CompanySearchResult>> {
    if (query.isBlank()) return ApiResult.Success(emptyList())
    
    val encodedQuery = query.encodeForOverseerr()
    return executeApiCall<PaginatedResponse<CompanySearchResult>>("search/company?query=$encodedQuery").mapData { it.results }
}
