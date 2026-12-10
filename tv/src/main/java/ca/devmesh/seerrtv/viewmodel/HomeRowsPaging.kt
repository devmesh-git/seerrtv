package ca.devmesh.seerrtv.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.viewModelScope
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.ApiResult
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import ca.devmesh.seerrtv.model.*
import kotlinx.coroutines.flow.*

// Loading further pages of a home-screen row, and the per-row loading/size state.

fun SeerrViewModel.loadMoreForCategory(context: Context, category: MediaCategory) {
    // Set the loading flag - will also update category state and show placeholder
    setLoadMoreFlag(category, true)

    viewModelScope.launch {
        // Check if category is already loading
        if (categoryLoadingState[category] == true) {
            Log.d(
                "SeerrTV",
                "🔄 Category ${getCategoryTitle(context, category)} is already loading, skipping"
            )
            return@launch
        }

        // Capture the initial item count for the category
        val initialCount = when (category) {
            MediaCategory.MOVIE_GENRES,
            MediaCategory.SERIES_GENRES,
            MediaCategory.STUDIOS,
            MediaCategory.NETWORKS -> getCategoryCardList(category).size

            else -> getCategoryMediaList(category).size
        }

        if (BuildConfig.DEBUG) {
            Log.d(
                "SeerrTV",
                "📊 Starting loadMore for ${category.name} with initial count: $initialCount"
            )
        }

        when (category) {
            // Handle loading more for traditional media categories
            MediaCategory.RECENTLY_ADDED,
            MediaCategory.RECENT_REQUESTS,
            MediaCategory.TRENDING,
            MediaCategory.POPULAR_MOVIES,
            MediaCategory.WATCHLIST,
            MediaCategory.UPCOMING_MOVIES,
            MediaCategory.POPULAR_SERIES,
            MediaCategory.UPCOMING_SERIES -> {
                val currentData = _categoryData.value[category]
                val currentMediaList = categoryMediaLists[category]?.toList() ?: emptyList()

                // Log pagination state before loading more
                if (BuildConfig.DEBUG) {
                    val mediaCount = getCategoryMediaList(category).size
                    if (currentData is ApiResult.Success) {
                        val paginationInfo = currentData.paginationInfo
                        Log.d(
                            "SeerrTV", "📑 Category ${getCategoryTitle(context, category)}: " +
                                    "Current Items: $mediaCount, " +
                                    "Page: ${paginationInfo?.currentPage ?: "unknown"}/${paginationInfo?.totalPages ?: "unknown"}, " +
                                    "Has more: ${paginationInfo?.hasMorePages}"
                        )
                    } else {
                        Log.d(
                            "SeerrTV", "⚠️ Category ${getCategoryTitle(context, category)}: " +
                                    "Current Items: $mediaCount, No pagination info available"
                        )
                    }
                }

                // Explicitly handle null pagination info case - only don't load if hasMorePages is explicitly false
                if (currentData is ApiResult.Success && currentData.paginationInfo?.hasMorePages != false) {
                    try {
                        categoryLoadingState[category] = true

                        // Keep showing existing data while loading more
                        if (currentMediaList.isNotEmpty()) {
                            _categoryData.value = _categoryData.value.toMutableMap().apply {
                                put(
                                    category,
                                    ApiResult.Success(
                                        currentMediaList,
                                        currentData.paginationInfo
                                    )
                                )
                            }
                        }

                        Log.d(
                            "SeerrTV",
                            "📥 Starting to load more data for ${
                                getCategoryTitle(
                                    context,
                                    category
                                )
                            }"
                        )

                        // Load new data in a separate coroutine to avoid blocking
                        launch {
                            loadCategory(category, forceRefresh = false, loadMore = true)

                            // After loading, track the carousel update
                            val finalCount = getCategoryMediaList(category).size
                            val hasMorePages =
                                (_categoryData.value[category] as? ApiResult.Success)?.paginationInfo?.hasMorePages != false

                            // Update category state with new counts and pagination info
                            updateCategoryState(category, finalCount, hasMorePages)

                            val newItems = finalCount - initialCount

                            // Always emit an update event, even if no new items were added
                            // This helps the UI know that the loading process has completed
                            if (newItems > 0) {
                                // High priority update for new items - critical for scrolling
                                _carouselUpdates.value = CarouselUpdateEvent(
                                    category = category,
                                    itemsBefore = initialCount,
                                    itemsAfter = finalCount
                                )

                                // Ensure update is noticed by clearing and sending again after a tiny delay
                                delay(50.milliseconds)
                                _carouselUpdates.value = null
                                delay(50.milliseconds)
                                _carouselUpdates.value = CarouselUpdateEvent(
                                    category = category,
                                    itemsBefore = initialCount,
                                    itemsAfter = finalCount
                                )
                            } else {
                                // Still send at least one update
                                _carouselUpdates.value = CarouselUpdateEvent(
                                    category = category,
                                    itemsBefore = initialCount,
                                    itemsAfter = finalCount
                                )
                            }

                            if (BuildConfig.DEBUG) {
                                if (newItems > 0) {
                                    Log.d(
                                        "SeerrTV",
                                        "✅ CAROUSEL UPDATE: Category ${
                                            getCategoryTitle(
                                                context,
                                                category
                                            )
                                        } added $newItems new items"
                                    )
                                } else {
                                    Log.d(
                                        "SeerrTV",
                                        "ℹ️ CAROUSEL UPDATE: Category ${
                                            getCategoryTitle(
                                                context,
                                                category
                                            )
                                        } no new items added, finished loading"
                                    )
                                }
                            }
                        }
                    } finally {
                        categoryLoadingState[category] = false

                        // Clear the loading flag after a delay to ensure UI has time to process the results
                        // This will also ensure the placeholder stays visible for the minimum time
                        delay(500.milliseconds)
                        setLoadMoreFlag(category, false)

                        // Make sure we always emit a final update event after the placeholder is removed
                        // This ensures the carousel recalculates its position even in edge cases
                        viewModelScope.launch {
                            delay(100.milliseconds)  // Very short delay after placeholder is removed
                            _carouselUpdates.value = CarouselUpdateEvent(
                                category = category,
                                itemsBefore = getCategoryMediaList(category).size,
                                itemsAfter = getCategoryMediaList(category).size
                            )

                            if (BuildConfig.DEBUG) {
                                Log.d(
                                    "SeerrTV",
                                    "🔄 FINAL UPDATE: Category ${
                                        getCategoryTitle(
                                            context,
                                            category
                                        )
                                    } final position update, item count: ${
                                        getCategoryMediaList(
                                            category
                                        ).size
                                    }"
                                )
                            }
                        }
                    }
                } else {
                    // No more pages available, clear loading flag and update state
                    setLoadMoreFlag(category, false)
                    updateCategoryState(category, getCategoryMediaList(category).size, false)

                    // Still emit an update to inform the UI that loading is complete
                    _carouselUpdates.value = CarouselUpdateEvent(
                        category = category,
                        itemsBefore = initialCount,
                        itemsAfter = initialCount
                    )

                    if (BuildConfig.DEBUG) {
                        Log.d(
                            "SeerrTV",
                            "🛑 CAROUSEL UPDATE: Category ${
                                getCategoryTitle(
                                    context,
                                    category
                                )
                            } reached end of data"
                        )
                    }
                }
            }

            // Handle loading more for category card categories
            MediaCategory.MOVIE_GENRES,
            MediaCategory.SERIES_GENRES,
            MediaCategory.STUDIOS,
            MediaCategory.NETWORKS -> {
                val currentData = _categoryCardData.value[category]
                val currentCardList = categoryCardLists[category]?.toList() ?: emptyList()

                // Log pagination state before loading more
                if (BuildConfig.DEBUG) {
                    val cardCount = getCategoryCardList(category).size
                    if (currentData is ApiResult.Success) {
                        val paginationInfo = currentData.paginationInfo
                        Log.d(
                            "SeerrTV",
                            "📑 Category Cards ${getCategoryTitle(context, category)}: " +
                                    "Current Items: $cardCount, " +
                                    "Page: ${paginationInfo?.currentPage ?: "unknown"}/${paginationInfo?.totalPages ?: "unknown"}, " +
                                    "Has more: ${paginationInfo?.hasMorePages}"
                        )
                    } else {
                        Log.d(
                            "SeerrTV",
                            "⚠️ Category Cards ${getCategoryTitle(context, category)}: " +
                                    "Current Items: $cardCount, No pagination info available"
                        )
                    }
                }

                // Only load more if there are more pages available
                if (currentData is ApiResult.Success && currentData.paginationInfo?.hasMorePages != false) {
                    try {
                        categoryLoadingState[category] = true

                        // Keep showing existing data while loading more
                        if (currentCardList.isNotEmpty()) {
                            _categoryCardData.value =
                                _categoryCardData.value.toMutableMap().apply {
                                    put(
                                        category,
                                        ApiResult.Success(
                                            currentCardList,
                                            currentData.paginationInfo
                                        )
                                    )
                                }
                        }

                        Log.d(
                            "SeerrTV",
                            "📥 Starting to load more category cards for ${
                                getCategoryTitle(
                                    context,
                                    category
                                )
                            }"
                        )

                        // Load new data in a separate coroutine to avoid blocking
                        launch {
                            loadCategoryCards(category, forceRefresh = false, loadMore = true)

                            // After loading, track the carousel update
                            val finalCount = getCategoryCardList(category).size
                            val hasMorePages =
                                (_categoryCardData.value[category] as? ApiResult.Success)?.paginationInfo?.hasMorePages != false

                            // Update category state with new counts and pagination info
                            updateCategoryState(category, finalCount, hasMorePages)

                            val newItems = finalCount - initialCount

                            // Always emit an update event, even if no new items were added
                            // This helps the UI know that the loading process has completed
                            if (newItems > 0) {
                                // High priority update for new items - critical for scrolling
                                _carouselUpdates.value = CarouselUpdateEvent(
                                    category = category,
                                    itemsBefore = initialCount,
                                    itemsAfter = finalCount
                                )

                                // Ensure update is noticed by clearing and sending again after a tiny delay
                                delay(50.milliseconds)
                                _carouselUpdates.value = null
                                delay(50.milliseconds)
                                _carouselUpdates.value = CarouselUpdateEvent(
                                    category = category,
                                    itemsBefore = initialCount,
                                    itemsAfter = finalCount
                                )
                            } else {
                                // Still send at least one update
                                _carouselUpdates.value = CarouselUpdateEvent(
                                    category = category,
                                    itemsBefore = initialCount,
                                    itemsAfter = finalCount
                                )
                            }

                            if (BuildConfig.DEBUG) {
                                if (newItems > 0) {
                                    Log.d(
                                        "SeerrTV",
                                        "✅ CAROUSEL UPDATE: Category ${
                                            getCategoryTitle(
                                                context,
                                                category
                                            )
                                        } added $newItems new category cards"
                                    )
                                } else {
                                    Log.d(
                                        "SeerrTV",
                                        "ℹ️ CAROUSEL UPDATE: Category ${
                                            getCategoryTitle(
                                                context,
                                                category
                                            )
                                        } no new category cards added, finished loading"
                                    )
                                }
                            }
                        }
                    } finally {
                        categoryLoadingState[category] = false

                        // Clear the loading flag after a delay to ensure UI has time to process the results
                        // This will also ensure the placeholder stays visible for the minimum time
                        delay(500.milliseconds)
                        setLoadMoreFlag(category, false)

                        // Make sure we always emit a final update event after the placeholder is removed
                        // This ensures the carousel recalculates its position even in edge cases
                        viewModelScope.launch {
                            delay(100.milliseconds)  // Very short delay after placeholder is removed
                            _carouselUpdates.value = CarouselUpdateEvent(
                                category = category,
                                itemsBefore = getCategoryCardList(category).size,
                                itemsAfter = getCategoryCardList(category).size
                            )

                            if (BuildConfig.DEBUG) {
                                Log.d(
                                    "SeerrTV",
                                    "🔄 FINAL UPDATE: Category ${
                                        getCategoryTitle(
                                            context,
                                            category
                                        )
                                    } final position update, item count: ${
                                        getCategoryCardList(
                                            category
                                        ).size
                                    }"
                                )
                            }
                        }
                    }
                } else {
                    // No more pages available, clear loading flag and update state
                    setLoadMoreFlag(category, false)
                    updateCategoryState(category, getCategoryCardList(category).size, false)

                    // Still emit an update to inform the UI that loading is complete
                    _carouselUpdates.value = CarouselUpdateEvent(
                        category = category,
                        itemsBefore = initialCount,
                        itemsAfter = initialCount
                    )

                    if (BuildConfig.DEBUG) {
                        Log.d(
                            "SeerrTV",
                            "🛑 CAROUSEL UPDATE: Category ${
                                getCategoryTitle(
                                    context,
                                    category
                                )
                            } reached end of data"
                        )
                    }
                }
            }
        }
    }
}

/**
 * Get the current media list for a specific category
 * @param category The category to get the media list for
 * @return The list of media items for the category, or an empty list if none are loaded
 */
fun SeerrViewModel.getCategoryMediaList(category: MediaCategory): List<Media> {
    val mediaList = categoryMediaLists[category] ?: emptyList()

    // Log the media list size to help with debugging
    if (BuildConfig.DEBUG) {
        Log.d("SeerrTV", "📋 getCategoryMediaList for ${category.name}: ${mediaList.size} items")
    }

    return mediaList
}

/**
 * Get the current category card list for a specific category
 * @param category The category to get the card list for
 * @return The list of category cards for the category, or an empty list if none are loaded
 */
fun SeerrViewModel.getCategoryCardList(category: MediaCategory): List<CategoryCard> {
    val cardList = categoryCardLists[category] ?: emptyList()

    // Log the card list size to help with debugging
    if (BuildConfig.DEBUG) {
        Log.d("SeerrTV", "📋 getCategoryCardList for ${category.name}: ${cardList.size} items")
    }

    return cardList
}

/**
 * Update the size of a category's media list
 * This method is used to ensure all components have the latest list size
 * @param category The category to update
 * @param size The new size to set
 */
fun SeerrViewModel.updateCategorySize(category: MediaCategory, size: Int) {
    // Only update if this is a meaningful size change
    val currentData = _categoryData.value[category]
    if (currentData is ApiResult.Success && currentData.data.size != size) {
        if (BuildConfig.DEBUG) {
            Log.d(
                "SeerrTV",
                "📊 Updating size for ${category.name}: ${currentData.data.size} → $size"
            )
        }

        // Create a new media list with the updated size
        val mediaList = getCategoryMediaList(category)

        // Update the category data with the new size
        _categoryData.value = _categoryData.value.toMutableMap().apply {
            put(category, ApiResult.Success(mediaList, currentData.paginationInfo))
        }
    }
}

// Update the loading flag setting to maintain a minimum loading time
fun SeerrViewModel.setLoadMoreFlag(category: MediaCategory, isLoading: Boolean) {
    // Don't set loading flag during initial app load
    if (_isInitialLoad.value && isLoading) {
        if (BuildConfig.DEBUG) {
            Log.d(
                "SeerrTV",
                "🚫 Ignoring load more request during initial load for ${category.name}"
            )
        }
        return
    }

    // Update the loading flag
    loadingMoreCategories[category] = isLoading

    // Update the category state
    if (isLoading) {
        // Start loading - capture current time
        val currentState = _categoryStates.value[category] ?: CategoryState(category)
        _categoryStates.value = _categoryStates.value.toMutableMap().apply {
            put(
                category, currentState.copy(
                    isLoading = true,
                    loadingStartTime = System.currentTimeMillis()
                )
            )
        }

        // Show the placeholder
        _showPlaceholders.value = _showPlaceholders.value.toMutableMap().apply {
            put(category, true)
        }
    } else {
        // Finished loading - ensure we've shown the placeholder for at least the minimum time
        val currentState = _categoryStates.value[category] ?: CategoryState(category)
        val currentTime = System.currentTimeMillis()
        val elapsedTime = currentTime - currentState.loadingStartTime

        // Update the state to not loading
        _categoryStates.value = _categoryStates.value.toMutableMap().apply {
            put(category, currentState.copy(isLoading = false))
        }

        // If we haven't shown the placeholder for long enough, delay hiding it
        if (elapsedTime < currentState.minimumLoadingTimeMs) {
            viewModelScope.launch {
                delay((currentState.minimumLoadingTimeMs - elapsedTime).milliseconds)
                _showPlaceholders.value = _showPlaceholders.value.toMutableMap().apply {
                    put(category, false)
                }
            }
        } else {
            // We've shown it long enough, hide it immediately
            _showPlaceholders.value = _showPlaceholders.value.toMutableMap().apply {
                put(category, false)
            }
        }
    }

    if (BuildConfig.DEBUG) {
        Log.d("SeerrTV", "🚩 Setting load more flag for ${category.name} to $isLoading")
    }
}

// Enhanced version that includes more data state information
fun SeerrViewModel.isLoadingMoreCategory(category: MediaCategory): Boolean {
    return loadingMoreCategories[category] == true
}

// Update category state with counts and pagination info
private fun SeerrViewModel.updateCategoryState(
    category: MediaCategory,
    itemCount: Int,
    hasMorePages: Boolean
) {
    val currentState = _categoryStates.value[category] ?: CategoryState(category)
    _categoryStates.value = _categoryStates.value.toMutableMap().apply {
        put(
            category, currentState.copy(
                itemCount = itemCount,
                hasMorePages = hasMorePages
            )
        )
    }
}
