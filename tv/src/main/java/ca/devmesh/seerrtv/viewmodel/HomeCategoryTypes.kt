package ca.devmesh.seerrtv.viewmodel

import android.content.Context
import androidx.annotation.StringRes
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.*
import kotlinx.coroutines.flow.*

/**
 * Server-side slider type enum matching Seerr's DiscoverSliderType.
 * Values 1-12 are built-in sliders; 13-21 are user-created custom sliders.
 */
enum class DiscoverSliderType(val value: Int) {
    RECENTLY_ADDED(1),
    RECENT_REQUESTS(2),
    PLEX_WATCHLIST(3),
    TRENDING(4),
    POPULAR_MOVIES(5),
    MOVIE_GENRES(6),
    UPCOMING_MOVIES(7),
    STUDIOS(8),
    POPULAR_TV(9),
    TV_GENRES(10),
    UPCOMING_TV(11),
    NETWORKS(12),
    TMDB_MOVIE_KEYWORD(13),
    TMDB_MOVIE_GENRE(14),
    TMDB_TV_KEYWORD(15),
    TMDB_TV_GENRE(16),
    TMDB_SEARCH(17),
    TMDB_STUDIO(18),
    TMDB_NETWORK(19),
    TMDB_MOVIE_STREAMING_SERVICES(20),
    TMDB_TV_STREAMING_SERVICES(21);

    companion object {
        fun fromValue(v: Int): DiscoverSliderType? = entries.firstOrNull { it.value == v }
    }
}

/**
 * Represents a discover slider as returned by GET /api/v1/settings/discover.
 * @property id Server-assigned slider ID (stable across sessions)
 * @property type The type of slider (built-in or custom)
 * @property order Sort position on the Seerr web UI
 * @property isBuiltIn true for system sliders, false for user-created ones
 * @property enabled Whether the slider is enabled on the server
 * @property title User-defined display name (only set for custom sliders)
 * @property data TMDB ID string used as the query parameter (e.g. keyword ID, genre ID)
 */
data class DiscoverSlider(
    val id: Int,
    val type: DiscoverSliderType,
    val order: Int,
    val isBuiltIn: Boolean,
    val enabled: Boolean,
    val title: String? = null,
    val data: String? = null
) {
    val categoryId: String
        get() = if (isBuiltIn) builtInCategoryId() else "custom_$id"

    private fun builtInCategoryId(): String = when (type) {
        DiscoverSliderType.RECENTLY_ADDED -> "recently_added"
        DiscoverSliderType.RECENT_REQUESTS -> "recent_requests"
        DiscoverSliderType.PLEX_WATCHLIST -> "watchlist"
        DiscoverSliderType.TRENDING -> "trending"
        DiscoverSliderType.POPULAR_MOVIES -> "popular_movies"
        DiscoverSliderType.MOVIE_GENRES -> "movie_genres"
        DiscoverSliderType.UPCOMING_MOVIES -> "upcoming_movies"
        DiscoverSliderType.STUDIOS -> "studios"
        DiscoverSliderType.POPULAR_TV -> "popular_series"
        DiscoverSliderType.TV_GENRES -> "series_genres"
        DiscoverSliderType.UPCOMING_TV -> "upcoming_series"
        DiscoverSliderType.NETWORKS -> "networks"
        else -> "custom_$id"
    }
}

/**
 * Represents a single row entry in the ordered home screen list.
 * Standard rows map to a fixed MediaCategory; Custom rows come from server-defined sliders.
 */
sealed class ActiveRow {
    data class Standard(val category: MediaCategory) : ActiveRow()
    data class Custom(val sliderId: Int) : ActiveRow()
}

/**
 * Data model class for Category Cards that represent discovery options like genres, studios, networks
 * @property id Unique identifier for this category
 * @property name Display name of the category
 * @property type Type of category (MOVIE_GENRE, SERIES_GENRE, STUDIO, NETWORK)
 * @property imagePath Path to the image to display (backdrop for genres, logo for studios/networks)
 * @property discoveryType The type of discovery to perform when this card is selected
 */
data class CategoryCard(
    val id: Int,
    val name: String,
    val type: MediaCategory,
    val imagePath: String? = null, // For genres, this is a backdrop path. For studios/networks, this is a logo path
    val discoveryType: DiscoveryType
)

/**
 * Discovery types for MediaDiscoveryScreen
 */
enum class DiscoveryType {
    SEARCH,
    MOVIE_KEYWORDS,
    TV_KEYWORDS,
    MOVIE_GENRE,
    SERIES_GENRE,
    STUDIO,
    NETWORK
}

enum class MediaCategory(@param:StringRes val titleResId: Int) {
    RECENTLY_ADDED(R.string.category_recentlyAdded),
    RECENT_REQUESTS(R.string.category_recentRequests),
    TRENDING(R.string.category_trending),
    POPULAR_MOVIES(R.string.category_popularMovies),
    WATCHLIST(R.string.category_watchlist),
    UPCOMING_MOVIES(R.string.category_upcomingMovies),
    POPULAR_SERIES(R.string.category_popularSeries),
    UPCOMING_SERIES(R.string.category_upcomingSeries),

    // New category types
    MOVIE_GENRES(R.string.category_movieGenres),
    SERIES_GENRES(R.string.category_seriesGenres),
    STUDIOS(R.string.category_studios),
    NETWORKS(R.string.category_networks)
}

fun getCategoryTitle(context: Context, category: MediaCategory): String {
    return context.getString(category.titleResId)
}

// Add a new data class to track carousel state changes
data class CarouselUpdateEvent(
    val category: MediaCategory,
    val itemsBefore: Int,
    val itemsAfter: Int,
    val timestamp: Long = System.currentTimeMillis()
)

// Add a comprehensive data class to track category state
data class CategoryState(
    val category: MediaCategory,
    val itemCount: Int = 0,
    val isLoading: Boolean = false,
    val hasMorePages: Boolean = true,
    val loadingStartTime: Long = 0L,
    val minimumLoadingTimeMs: Long = 2000 // Ensure placeholder shows for at least 2 seconds
)
