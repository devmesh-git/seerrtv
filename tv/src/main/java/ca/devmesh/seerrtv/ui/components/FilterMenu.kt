package ca.devmesh.seerrtv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.BrowseModels
import ca.devmesh.seerrtv.model.MediaType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*

// The filters drawer's category menu: which sections exist per media type, their titles, menu
// items, and whether each filter is active.

/**
 * Get filter sections based on media type
 */
@Composable
internal fun getFilterSections(mediaType: MediaType): List<String> {
    return if (mediaType == MediaType.MOVIE) {
        // Movies filter order
        listOf(
            stringResource(R.string.filter_releaseDate),
            stringResource(R.string.filter_studios),
            stringResource(R.string.filter_genres),
            stringResource(R.string.filter_keywords),
            stringResource(R.string.filter_excludeKeywords),
            stringResource(R.string.filter_originalLanguage),
            stringResource(R.string.filter_contentRating),
            stringResource(R.string.filter_runtime),
            stringResource(R.string.filter_userScore),
            stringResource(R.string.filter_voteCount),
            stringResource(R.string.filter_streamingServices)
        )
    } else {
        // Series filter order
        listOf(
            stringResource(R.string.filter_firstAirDate),
            stringResource(R.string.filter_genres),
            stringResource(R.string.filter_keywords),
            stringResource(R.string.filter_excludeKeywords),
            stringResource(R.string.filter_originalLanguage),
            stringResource(R.string.filter_contentRating),
            stringResource(R.string.filter_runtime),
            stringResource(R.string.filter_userScore),
            stringResource(R.string.filter_voteCount),
            stringResource(R.string.filter_streamingServices)
        )
    }
}

/**
 * Filter screen mappings by media type
 */
private val movieFilterScreens = listOf(
    FilterScreen.ReleaseDate,
    FilterScreen.Studios,
    FilterScreen.Genres,
    FilterScreen.Keywords,
    FilterScreen.ExcludeKeywords,
    FilterScreen.Language,
    FilterScreen.ContentRating,
    FilterScreen.Runtime,
    FilterScreen.UserScore,
    FilterScreen.VoteCount,
    FilterScreen.StreamingServices
)

private val seriesFilterScreens = listOf(
    FilterScreen.FirstAirDate,
    FilterScreen.Genres,
    FilterScreen.Keywords,
    FilterScreen.ExcludeKeywords,
    FilterScreen.Language,
    FilterScreen.ContentRating,
    FilterScreen.Runtime,
    FilterScreen.UserScore,
    FilterScreen.VoteCount,
    FilterScreen.StreamingServices
)

/**
 * Get filter type from index
 */
internal fun getFilterTypeFromIndex(index: Int, mediaType: MediaType): FilterScreen {
    val screens = if (mediaType == MediaType.MOVIE) movieFilterScreens else seriesFilterScreens
    return screens.getOrNull(index) ?: FilterScreen.Categories
}

/**
 * Get filter title for display
 */
@Composable
internal fun getFilterTitle(screen: FilterScreen): String {
    return when (screen) {
        FilterScreen.ReleaseDate -> stringResource(R.string.filter_releaseDate)
        FilterScreen.FirstAirDate -> stringResource(R.string.filter_firstAirDate)
        FilterScreen.Genres -> stringResource(R.string.filter_genres)
        FilterScreen.Keywords -> stringResource(R.string.filter_keywords)
        FilterScreen.ExcludeKeywords -> stringResource(R.string.filter_excludeKeywords)
        FilterScreen.Language -> stringResource(R.string.filter_originalLanguage)
        FilterScreen.ContentRating -> stringResource(R.string.filter_contentRating)
        FilterScreen.Runtime -> stringResource(R.string.filter_runtime)
        FilterScreen.UserScore -> stringResource(R.string.filter_userScore)
        FilterScreen.VoteCount -> stringResource(R.string.filter_voteCount)
        FilterScreen.Studios -> stringResource(R.string.filter_studios)
        FilterScreen.Networks -> stringResource(R.string.filter_networks)
        FilterScreen.StreamingServices -> stringResource(R.string.filter_streamingServices)
        FilterScreen.Region -> stringResource(R.string.filter_region)
        else -> "Filter"
    }
}


/**
 * Individual filter menu item matching RequestModal style
 */
@Composable
internal fun FilterMenuItem(
    title: String,
    isFocused: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = if (isFocused) Color(0xFF2C3E50) else Color.Transparent
            )
            .padding(vertical = 12.dp, horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

/**
 * Filter menu item with active indicator
 */
@Composable
internal fun FilterMenuItemWithIndicator(
    title: String,
    isFocused: Boolean,
    isActive: Boolean,
    modifier: Modifier = Modifier,
    count: Int? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                color = if (isFocused) Color(0xFF2C3E50) else Color.Transparent
            )
            .padding(vertical = 12.dp, horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.bodyLarge
        )
        
        if (isActive) {
            Text(
                // Multi-select filters show how many values are picked; the rest just a dot
                text = if (count != null && count > 0) "$count" else "●",
                color = Color(0xFF4CAF50), // Green dot
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

/**
 * Check if a filter screen has active filters
 */
private fun isFilterScreenActive(screen: FilterScreen, filters: BrowseModels.MediaFilters): Boolean {
    return when (screen) {
        FilterScreen.ReleaseDate, FilterScreen.FirstAirDate -> 
            filters.releaseFrom != null || filters.releaseTo != null
        FilterScreen.Genres -> filters.genres.isNotEmpty()
        FilterScreen.Keywords -> filters.keywords.isNotEmpty()
        FilterScreen.ExcludeKeywords -> filters.excludeKeywords.isNotEmpty()
        FilterScreen.Language -> filters.originalLanguage != null
        FilterScreen.ContentRating -> filters.contentRatings.isNotEmpty()
        FilterScreen.Runtime -> filters.runtimeMin != null || filters.runtimeMax != null
        FilterScreen.UserScore -> filters.userScoreMin != null || filters.userScoreMax != null
        FilterScreen.VoteCount -> filters.voteCountMin != null || filters.voteCountMax != null
        FilterScreen.Studios -> filters.studio != null
        FilterScreen.Networks -> filters.networks.isNotEmpty()
        FilterScreen.StreamingServices -> filters.watchProviders.isNotEmpty()
        FilterScreen.Region -> filters.region != null
        FilterScreen.Categories -> false
    }
}

/**
 * Number of values picked in a multi-select filter, or null for range/single-value filters
 */
internal fun selectionCount(screen: FilterScreen, filters: BrowseModels.MediaFilters): Int? {
    return when (screen) {
        FilterScreen.Genres -> filters.genres.size
        FilterScreen.Keywords -> filters.keywords.size
        FilterScreen.ExcludeKeywords -> filters.excludeKeywords.size
        FilterScreen.ContentRating -> filters.contentRatings.size
        FilterScreen.Networks -> filters.networks.size
        FilterScreen.StreamingServices -> filters.watchProviders.size
        else -> null
    }
}

/**
 * Map section title string to FilterScreen
 */
@Composable
internal fun getFilterScreenFromTitle(sectionTitle: String): FilterScreen? {
    return when (sectionTitle) {
        stringResource(R.string.filter_releaseDate) -> FilterScreen.ReleaseDate
        stringResource(R.string.filter_firstAirDate) -> FilterScreen.FirstAirDate
        stringResource(R.string.filter_genres) -> FilterScreen.Genres
        stringResource(R.string.filter_keywords) -> FilterScreen.Keywords
        stringResource(R.string.filter_excludeKeywords) -> FilterScreen.ExcludeKeywords
        stringResource(R.string.filter_originalLanguage) -> FilterScreen.Language
        stringResource(R.string.filter_contentRating) -> FilterScreen.ContentRating
        stringResource(R.string.filter_runtime) -> FilterScreen.Runtime
        stringResource(R.string.filter_userScore) -> FilterScreen.UserScore
        stringResource(R.string.filter_voteCount) -> FilterScreen.VoteCount
        stringResource(R.string.filter_studios) -> FilterScreen.Studios
        stringResource(R.string.filter_networks) -> FilterScreen.Networks
        stringResource(R.string.filter_streamingServices) -> FilterScreen.StreamingServices
        stringResource(R.string.filter_region) -> FilterScreen.Region
        else -> null
    }
}

/**
 * Check if a filter is active (backward compatibility)
 */
@Composable
internal fun isFilterActive(sectionTitle: String, filters: BrowseModels.MediaFilters): Boolean {
    val screen = getFilterScreenFromTitle(sectionTitle) ?: return false
    return isFilterScreenActive(screen, filters)
}
