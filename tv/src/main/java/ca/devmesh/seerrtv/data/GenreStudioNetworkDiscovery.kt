package ca.devmesh.seerrtv.data

import android.content.Context
import android.util.Log
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.SeerrApiService.GenreResponse
import ca.devmesh.seerrtv.data.SeerrApiService.NetworkResponse
import ca.devmesh.seerrtv.data.SeerrApiService.StudioResponse
import ca.devmesh.seerrtv.model.Discover
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import kotlin.math.min
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll

// Genre, studio, network and keyword discovery for SeerrApiService: sliders, filter lists and
// the paged discover-by-X endpoints.

suspend fun SeerrApiService.discoverMoviesByKeyword(keywordId: String, loadMore: Boolean = false): ApiResult<Discover> {
    if (!loadMore) {
        resetPaginationState("movie_keywords")
    }
    val state = getOrCreatePaginationState("movie_keywords")
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    // Build the endpoint string with parameters
    val endpoint = "discover/movies"
    val pageEndpoint = "$endpoint?keywords=$keywordId&page=${state.currentPage}"
    val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "Fetching movies for keyword $keywordId, page ${state.currentPage}")
    }
    return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
        is ApiResult.Success -> {
            // Update pagination info
            state.totalPages = result.data.totalPages
            state.totalResults = result.data.totalResults
            state.hasMorePages = state.currentPage < state.totalPages
            
            // Only increment the page counter after a successful API call with results
            if (state.hasMorePages && result.data.results.isNotEmpty()) {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Successfully loaded keyword page ${state.currentPage}, incrementing to next page")
                }
                state.currentPage++
            } else {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Not incrementing keyword page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                }
            }
            
            ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

suspend fun SeerrApiService.discoverTVByKeyword(keywordId: String, loadMore: Boolean = false): ApiResult<Discover> {
    if (!loadMore) {
        resetPaginationState("tv_keywords")
    }
    val state = getOrCreatePaginationState("tv_keywords")
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    // Build the endpoint string with parameters
    val endpoint = "discover/tv"
    val pageEndpoint = "$endpoint?keywords=$keywordId&page=${state.currentPage}"
    val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
    return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
        is ApiResult.Success -> {
            // Update pagination info
            state.totalPages = result.data.totalPages
            state.totalResults = result.data.totalResults
            state.hasMorePages = state.currentPage < state.totalPages
            
            // Only increment the page counter after a successful API call with results
            if (state.hasMorePages && result.data.results.isNotEmpty()) {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Successfully loaded keyword page ${state.currentPage}, incrementing to next page")
                }
                state.currentPage++
            } else {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Not incrementing keyword page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                }
            }
            
            ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

/**
 * Paginated movie genres from `discover/genreslider/movie` (backdrop images for the home-screen carousel).
 * For the full TMDB genre list used in browse filters, use [getMovieGenresForFilters].
 *
 * @param reset Whether to reset pagination state
 * @param loadMore Whether to load more items (next page)
 */
suspend fun SeerrApiService.getMovieGenreSlider(context: Context, loadMore: Boolean = false, reset: Boolean = false): ApiResult<List<GenreResponse>> {
    val endpoint = "discover/genreslider/movie"
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    
    if (reset) {
        resetPaginationState(endpoint)
        // Clear cache if resetting
        cachedMovieGenreSlider = null
        cachedMovieGenreSliderLanguage = null
    }
    
    if (!loadMore) {
        getOrCreatePaginationState(endpoint).currentPage = 1
    } else {
        // CRITICAL FIX: Increment the page counter BEFORE fetching more data
        // This ensures we don't get the same page twice
        getOrCreatePaginationState(endpoint).currentPage++
        
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "🔢 Movie genres: Incrementing page to ${getOrCreatePaginationState(endpoint).currentPage} before fetching")
        }
    }
    
    val pageState = getOrCreatePaginationState(endpoint)
    val pageSize = 8
    
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "Fetching movie genres, page ${pageState.currentPage}")
    }
    
    // If cache is empty or language changed, fetch all genres again
    if (cachedMovieGenreSlider == null || cachedMovieGenreSliderLanguage != locale) {
        val apiEndpoint = "discover/genreslider/movie"
        val localizedEndpoint = appendDisplayLocale(apiEndpoint, locale)
        
        // Decode straight to the target type — executeApiCall already handles parse failures
        // and logs the raw body on mismatch.
        when (val result = executeApiCall<List<GenreResponse>>(localizedEndpoint)) {
            is ApiResult.Success -> {
                cachedMovieGenreSlider = result.data
                cachedMovieGenreSliderLanguage = locale
                Log.d("SeerrApiService", "Cached ${cachedMovieGenreSlider?.size} movie genre slider items")
            }

            is ApiResult.Error -> {
                Log.e("SeerrApiService", "Error fetching movie genres: ${result.exception.message}")
                return ApiResult.Error(result.exception, result.statusCode)
            }

            is ApiResult.Loading -> {
                return ApiResult.Loading
            }
        }
    }
    
    // Calculate pagination based on our cached data
    val allGenres = cachedMovieGenreSlider ?: emptyList()
    val startIndex = (pageState.currentPage - 1) * pageSize
    
    if (startIndex >= allGenres.size) {
        return ApiResult.Success(emptyList(), PaginationInfo(
            currentPage = pageState.currentPage,
            totalPages = (allGenres.size + pageSize - 1) / pageSize, // Ceiling division
            totalResults = allGenres.size,
            hasMorePages = false
        ))
    }
    
    val endIndex = min(startIndex + pageSize, allGenres.size)
    val pagedGenres = allGenres.subList(startIndex, endIndex)
    
    val hasMorePages = endIndex < allGenres.size

    // Log the current page info
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "🔢 Returning movie genres: page=${pageState.currentPage}, " +
            "showing items ${startIndex+1}-${endIndex} of ${allGenres.size}, " +
            "hasMore=$hasMorePages")
    }
    
    return ApiResult.Success(pagedGenres, PaginationInfo(
        currentPage = pageState.currentPage,
        totalPages = (allGenres.size + pageSize - 1) / pageSize, // Ceiling division
        totalResults = allGenres.size,
        hasMorePages = hasMorePages
    ))
}

/**
 * Paginated TV genres from `discover/genreslider/tv` (backdrop images for the home-screen carousel).
 * For the full TMDB genre list used in browse filters, use [getTVGenresForFilters].
 *
 * @param reset Whether to reset pagination state
 * @param loadMore Whether to load more items (next page)
 */
suspend fun SeerrApiService.getTVGenreSlider(context: Context, loadMore: Boolean = false, reset: Boolean = false): ApiResult<List<GenreResponse>> {
    val endpoint = "discover/genreslider/tv"
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    
    if (reset) {
        resetPaginationState(endpoint)
        // Clear cache if resetting
        cachedTVGenreSlider = null
        cachedTVGenreSliderLanguage = null
    }
    
    if (!loadMore) {
        getOrCreatePaginationState(endpoint).currentPage = 1
    } else {
        // CRITICAL FIX: Increment the page counter BEFORE fetching more data
        // This ensures we don't get the same page twice
        getOrCreatePaginationState(endpoint).currentPage++
        
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "🔢 TV genres: Incrementing page to ${getOrCreatePaginationState(endpoint).currentPage} before fetching")
        }
    }
    
    val pageState = getOrCreatePaginationState(endpoint)
    val pageSize = 8
    
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "Fetching TV genres, page ${pageState.currentPage}")
    }
    
    // If cache is empty or language changed, fetch all genres again
    if (cachedTVGenreSlider == null || cachedTVGenreSliderLanguage != locale) {
        val apiEndpoint = "discover/genreslider/tv"
        val localizedEndpoint = appendDisplayLocale(apiEndpoint, locale)
        
        // Decode straight to the target type — executeApiCall already handles parse failures
        // and logs the raw body on mismatch.
        when (val result = executeApiCall<List<GenreResponse>>(localizedEndpoint)) {
            is ApiResult.Success -> {
                cachedTVGenreSlider = result.data
                cachedTVGenreSliderLanguage = locale
                Log.d("SeerrApiService", "Cached ${cachedTVGenreSlider?.size} TV genre slider items")
            }

            is ApiResult.Error -> {
                Log.e("SeerrApiService", "Error fetching TV genres: ${result.exception.message}")
                return ApiResult.Error(result.exception, result.statusCode)
            }

            is ApiResult.Loading -> {
                return ApiResult.Loading
            }
        }
    }
    
    // Calculate pagination based on our cached data
    val allGenres = cachedTVGenreSlider ?: emptyList()
    val startIndex = (pageState.currentPage - 1) * pageSize
    
    if (startIndex >= allGenres.size) {
        return ApiResult.Success(emptyList(), PaginationInfo(
            currentPage = pageState.currentPage,
            totalPages = (allGenres.size + pageSize - 1) / pageSize, // Ceiling division
            totalResults = allGenres.size,
            hasMorePages = false
        ))
    }
    
    val endIndex = min(startIndex + pageSize, allGenres.size)
    val pagedGenres = allGenres.subList(startIndex, endIndex)
    
    val hasMorePages = endIndex < allGenres.size

    // Log the current page info
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "🔢 Returning TV genres: page=${pageState.currentPage}, " +
            "showing items ${startIndex+1}-${endIndex} of ${allGenres.size}, " +
            "hasMore=$hasMorePages")
    }
    
    return ApiResult.Success(pagedGenres, PaginationInfo(
        currentPage = pageState.currentPage,
        totalPages = (allGenres.size + pageSize - 1) / pageSize, // Ceiling division
        totalResults = allGenres.size,
        hasMorePages = hasMorePages
    ))
}

/**
 * Full movie genre list from `genres/movie` for the browse filters drawer (matches the Seerr web app).
 * For the home-screen genre carousel with backdrop art, use [getMovieGenreSlider].
 */
suspend fun SeerrApiService.getMovieGenresForFilters(context: Context): ApiResult<List<GenreResponse>> {
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    val apiEndpoint = "genres/movie"
    val localizedEndpoint = appendDisplayLocale(apiEndpoint, locale)

    return executeApiCall<List<GenreResponse>>(localizedEndpoint).also { result ->
        when (result) {
            is ApiResult.Success ->
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Loaded ${result.data.size} movie genres from genres/movie")
                }
            is ApiResult.Error ->
                Log.e("SeerrApiService", "Error fetching movie genres for filters: ${result.exception.message}")
            is ApiResult.Loading -> Unit
        }
    }
}

/**
 * Full TV genre list from `genres/tv` for the browse filters drawer (matches the Seerr web app).
 * For the home-screen genre carousel with backdrop art, use [getTVGenreSlider].
 */
suspend fun SeerrApiService.getTVGenresForFilters(context: Context): ApiResult<List<GenreResponse>> {
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    val apiEndpoint = "genres/tv"
    val localizedEndpoint = appendDisplayLocale(apiEndpoint, locale)

    return executeApiCall<List<GenreResponse>>(localizedEndpoint).also { result ->
        when (result) {
            is ApiResult.Success ->
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Loaded ${result.data.size} TV genres from genres/tv")
                }
            is ApiResult.Error ->
                Log.e("SeerrApiService", "Error fetching TV genres for filters: ${result.exception.message}")
            is ApiResult.Loading -> Unit
        }
    }
}

/**
 * Fetches studios with logo images.
 * Fetches individual studio details and creates a paginated response.
 * 
 * @param reset Whether to reset the pagination state.
 * @param loadMore Whether to load the next page of studios.
 * @return A paginated list of studios with logo images.
 */
suspend fun SeerrApiService.getStudios(reset: Boolean = false, loadMore: Boolean = false): ApiResult<List<StudioResponse>> {
    val endpoint = "studios"
    
    if (reset) {
        resetPaginationState(endpoint)
    }
    
    if (!loadMore) {
        getOrCreatePaginationState(endpoint).currentPage = 1
    }
    
    val pageState = getOrCreatePaginationState(endpoint)
    val pageSize = 6 // Display 6 items per page as per requirements
    
    // Calculate which IDs to fetch for this page
    val startIndex = (pageState.currentPage - 1) * pageSize
    if (startIndex >= studioIds.size) {
        return ApiResult.Success(emptyList(), PaginationInfo(
            currentPage = pageState.currentPage,
            totalPages = (studioIds.size + pageSize - 1) / pageSize, // Ceiling division
            totalResults = studioIds.size,
            hasMorePages = false
        ))
    }
    
    val endIndex = min(startIndex + pageSize, studioIds.size)
    val pageIds = studioIds.subList(startIndex, endIndex)
    
    // Fetch the page's studio details (using cache when available), in parallel; they used
    // to load one after another. awaitAll keeps the page order; failures are skipped.
    val pageStudios = coroutineScope {
        pageIds.map { id ->
            async {
                cachedStudios[id] ?: when (val result = getStudioDetails(id)) {
                    is ApiResult.Success -> result.data.also { cachedStudios[id] = it }
                    is ApiResult.Error -> {
                        Log.e("SeerrApiService", "Failed to fetch studio with ID $id: ${result.exception.message}")
                        null
                    }
                    is ApiResult.Loading -> null
                }
            }
        }.awaitAll().filterNotNull()
    }
    
    // Update pagination state
    val totalPages = (studioIds.size + pageSize - 1) / pageSize // Ceiling division
    pageState.totalPages = totalPages
    pageState.totalResults = studioIds.size
    pageState.hasMorePages = pageState.currentPage < totalPages
    
    if (pageState.hasMorePages) {
        pageState.currentPage++
    }
    
    return ApiResult.Success(
        data = pageStudios,
        paginationInfo = pageState.toImmutable()
    )
}

/**
 * Fetches details for a specific studio.
 * @param studioId The ID of the studio to fetch.
 * @return Details for the requested studio.
 */
suspend fun SeerrApiService.getStudioDetails(studioId: Int): ApiResult<StudioResponse> {
    val endpoint = "studio/$studioId"
    return executeApiCall(endpoint)
}

/**
 * Fetches networks with logo images.
 * Fetches individual network details and creates a paginated response.
 * 
 * @param reset Whether to reset the pagination state.
 * @param loadMore Whether to load the next page of networks.
 * @return A paginated list of networks with logo images.
 */
suspend fun SeerrApiService.getNetworks(reset: Boolean = false, loadMore: Boolean = false): ApiResult<List<NetworkResponse>> {
    val endpoint = "networks"
    
    if (reset) {
        resetPaginationState(endpoint)
    }
    
    if (!loadMore) {
        getOrCreatePaginationState(endpoint).currentPage = 1
    }
    
    val pageState = getOrCreatePaginationState(endpoint)
    val pageSize = 6 // Display 6 items per page as per requirements
    
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "Fetching networks, page ${pageState.currentPage}")
    }
    
    // Calculate which IDs to fetch for this page
    val startIndex = (pageState.currentPage - 1) * pageSize
    if (startIndex >= networkIds.size) {
        return ApiResult.Success(emptyList(), PaginationInfo(
            currentPage = pageState.currentPage,
            totalPages = (networkIds.size + pageSize - 1) / pageSize, // Ceiling division
            totalResults = networkIds.size,
            hasMorePages = false
        ))
    }
    
    val endIndex = min(startIndex + pageSize, networkIds.size)
    val pageIds = networkIds.subList(startIndex, endIndex)
    
    // Fetch the page's network details (using cache when available), in parallel; they used
    // to load one after another. awaitAll keeps the page order; failures are skipped.
    val pageNetworks = coroutineScope {
        pageIds.map { id ->
            async {
                cachedNetworks[id] ?: when (val result = getNetworkDetails(id)) {
                    is ApiResult.Success -> result.data.also { cachedNetworks[id] = it }
                    is ApiResult.Error -> {
                        Log.e("SeerrApiService", "Failed to fetch network with ID $id: ${result.exception.message}")
                        null
                    }
                    is ApiResult.Loading -> null
                }
            }
        }.awaitAll().filterNotNull()
    }
    
    // Update pagination state
    val totalPages = (networkIds.size + pageSize - 1) / pageSize // Ceiling division
    pageState.totalPages = totalPages
    pageState.totalResults = networkIds.size
    pageState.hasMorePages = pageState.currentPage < totalPages
    
    // Only increment the page counter after a successful API call with results
    if (pageState.hasMorePages && pageNetworks.isNotEmpty()) {
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Successfully loaded network page ${pageState.currentPage}, incrementing to next page")
        }
        pageState.currentPage++
    } else {
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Not incrementing network page: hasMore=${pageState.hasMorePages}, results=${pageNetworks.size}")
        }
    }
    
    return ApiResult.Success(
        data = pageNetworks,
        paginationInfo = pageState.toImmutable()
    )
}

/**
 * Fetches details for a specific network.
 * @param networkId The ID of the network to fetch.
 * @return Details for the requested network.
 */
suspend fun SeerrApiService.getNetworkDetails(networkId: Int): ApiResult<NetworkResponse> {
    val endpoint = "network/$networkId"
    return executeApiCall(endpoint)
}

/**
 * Discovers movies by genre.
 * @param genreId The ID of the genre to search for.
 * @param loadMore Whether to load the next page of results.
 * @return A list of movies matching the specified genre.
 */
suspend fun SeerrApiService.discoverMoviesByGenre(genreId: String, loadMore: Boolean = false): ApiResult<Discover> {
    if (!loadMore) {
        resetPaginationState("movie_genre")
    }
    val state = getOrCreatePaginationState("movie_genre")
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    // Build the endpoint string with parameters
    val endpoint = "discover/movies"
    val pageEndpoint = "$endpoint?genre=$genreId&page=${state.currentPage}"
    val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "🔄 Fetching movies for genre $genreId, page ${state.currentPage}")
    }
    return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
        is ApiResult.Success -> {
            // Update pagination info
            state.totalPages = result.data.totalPages
            state.totalResults = result.data.totalResults
            state.hasMorePages = state.currentPage < state.totalPages
            
            // Only increment the page counter after a successful API call with results
            if (state.hasMorePages && result.data.results.isNotEmpty()) {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "✅ Successfully loaded page ${state.currentPage}, incrementing to next page")
                }
                state.currentPage++  // Increment by 1
            } else {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "⚠️ Not incrementing page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                }
            }
            
            ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

/**
 * Discovers TV series by genre.
 * @param genreId The ID of the genre to search for.
 * @param loadMore Whether to load the next page of results.
 * @return A list of TV series matching the specified genre.
 */
suspend fun SeerrApiService.discoverTVByGenre(genreId: String, loadMore: Boolean = false): ApiResult<Discover> {
    if (!loadMore) {
        resetPaginationState("tv_genre")
    }
    val state = getOrCreatePaginationState("tv_genre")
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    // Build the endpoint string with parameters
    val endpoint = "discover/tv"
    val pageEndpoint = "$endpoint?genre=$genreId&page=${state.currentPage}"
    val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "Fetching TV shows for genre $genreId, page ${state.currentPage}")
    }
    return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
        is ApiResult.Success -> {
            // Update pagination info
            state.totalPages = result.data.totalPages
            state.totalResults = result.data.totalResults
            state.hasMorePages = state.currentPage < state.totalPages
            
            // Only increment the page counter after a successful API call with results
            if (state.hasMorePages && result.data.results.isNotEmpty()) {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Successfully loaded TV genre page ${state.currentPage}, incrementing to next page")
                }
                state.currentPage++
            } else {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Not incrementing TV genre page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                }
            }
            
            ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

/**
 * Discovers movies by studio.
 * @param studioId The ID of the studio to search for.
 * @param loadMore Whether to load the next page of results.
 * @return A list of movies from the specified studio.
 */
suspend fun SeerrApiService.discoverMoviesByStudio(studioId: String, loadMore: Boolean = false): ApiResult<Discover> {
    if (!loadMore) {
        resetPaginationState("studio")
    }
    val state = getOrCreatePaginationState("studio")
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    // Build the endpoint string with parameters
    val endpoint = "discover/movies/studio/$studioId"
    val pageEndpoint = "$endpoint?page=${state.currentPage}"
    val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "Fetching movies for studio $studioId, page ${state.currentPage}")
    }
    return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
        is ApiResult.Success -> {
            // Update pagination info
            state.totalPages = result.data.totalPages
            state.totalResults = result.data.totalResults
            state.hasMorePages = state.currentPage < state.totalPages
            
            // Only increment the page counter after a successful API call with results
            if (state.hasMorePages && result.data.results.isNotEmpty()) {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Successfully loaded studio page ${state.currentPage}, incrementing to next page")
                }
                state.currentPage++
            } else {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Not incrementing studio page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                }
            }
            
            ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}

/**
 * Discovers TV series by network.
 * @param networkId The ID of the network to search for.
 * @param loadMore Whether to load the next page of results.
 * @return A list of TV series from the specified network.
 */
suspend fun SeerrApiService.discoverTVByNetwork(networkId: String, loadMore: Boolean = false): ApiResult<Discover> {
    if (!loadMore) {
        resetPaginationState("network")
    }
    val state = getOrCreatePaginationState("network")
    val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
    // Build the endpoint string with parameters
    val endpoint = "discover/tv/network/$networkId"
    val pageEndpoint = "$endpoint?page=${state.currentPage}"
    val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
    if (BuildConfig.DEBUG) {
        Log.d("SeerrApiService", "Fetching TV shows for network $networkId, page ${state.currentPage}")
    }
    return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
        is ApiResult.Success -> {
            // Update pagination info
            state.totalPages = result.data.totalPages
            state.totalResults = result.data.totalResults
            state.hasMorePages = state.currentPage < state.totalPages
            
            // Only increment the page counter after a successful API call with results
            if (state.hasMorePages && result.data.results.isNotEmpty()) {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Successfully loaded network page ${state.currentPage}, incrementing to next page")
                }
                state.currentPage++
            } else {
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Not incrementing network page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                }
            }
            
            ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
        }
        is ApiResult.Error -> result
        is ApiResult.Loading -> result
    }
}
