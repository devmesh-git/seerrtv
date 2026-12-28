package ca.devmesh.seerrtv.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.SearchResult
import ca.devmesh.seerrtv.ui.MediaItem
import ca.devmesh.seerrtv.ui.FocusedItem
import coil3.ImageLoader

/**
 * Reusable grid component for displaying search results in a grid layout.
 * Extracted from MediaDiscoveryScreen to be shared across different screens.
 */
@Composable
fun DiscoveryGrid(
    modifier: Modifier = Modifier,
    results: List<SearchResult>,
    isLoading: Boolean,
    hasMoreResults: Boolean,
    gridState: LazyGridState,
    numberOfColumns: Int = 6,
    selectedRow: Int,
    selectedColumn: Int,
    focusedItem: FocusedItem,
    onEndReached: () -> Unit,
    screenKey: String,
    imageLoader: ImageLoader,
    context: Context
) {
    // Cells compare against selectedRow/selectedColumn directly. They used to be copied into
    // local state by a LaunchedEffect, which put the highlight one frame behind each D-pad press.
    val resultKeys = remember(results) { uniqueLazyKeys(results) { "${it.javaClass.simpleName}_${it.id}" } }
    
    // Handle end reached for infinite scroll - monitor scroll position
    // Use a more reliable approach that checks both visible items and scroll position
    LaunchedEffect(gridState, results.size, hasMoreResults, isLoading) {
        snapshotFlow { 
            val layoutInfo = gridState.layoutInfo
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val totalItems = layoutInfo.totalItemsCount
            Pair(lastVisibleIndex, totalItems)
        }
            .collect { (lastVisibleIndex, _) ->
                // Only proceed if we have results and more are available
                if (results.isEmpty() || !hasMoreResults || isLoading) {
                    return@collect
                }
                
                // Trigger when we're near the end (within 3 rows) or at the bottom
                val threshold = numberOfColumns * 3 // Prefetch 3 rows ahead
                val itemsRemaining = results.size - lastVisibleIndex - 1
                val isNearEnd = itemsRemaining <= threshold && lastVisibleIndex >= 0
                val isAtBottom = lastVisibleIndex >= results.size - 1
                
                if (isNearEnd || isAtBottom) {
                    onEndReached()
                }
            }
    }
    
    Box(
        modifier = modifier.fillMaxHeight()
    ) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(numberOfColumns),
            state = gridState,
            // Leaves room for six 120dp posters exactly between the screen margins
            horizontalArrangement = Arrangement.spacedBy(18.8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(
                start = SCREEN_MARGIN - POSTER_INSET,
                top = 16.dp,
                end = SCREEN_MARGIN - POSTER_INSET,
                bottom = SCREEN_TOP_MARGIN
            ),
            modifier = Modifier.fillMaxHeight()
        ) {
            items(results.size, key = { index -> resultKeys[index] }) { index ->
                val result = results[index]
                val row = index / numberOfColumns
                val column = index % numberOfColumns
                val isItemSelected = focusedItem == FocusedItem.Grid &&
                        row == selectedRow &&
                        column == selectedColumn
                MediaItem(
                    result = result,
                    imageLoader = imageLoader,
                    context = context,
                    isSelected = isItemSelected,
                    modifier = Modifier.width(120.dp)
                )
            }

            // Loading indicator when loading more items
            if (isLoading && results.isNotEmpty()) {
                item(span = { GridItemSpan(currentLineSpan = numberOfColumns) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp) // Increased height for better visibility
                            .background(Color(0xFF1A1D29).copy(alpha = 0.8f)) // Add background
                            .padding(16.dp), // Add padding
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            // Get loading text from resources
                            val loadingMoreText = stringResource(id = R.string.common_loadingMore)
                            
                            Text(
                                text = loadingMoreText,
                                color = Color.White,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        // Initial loading indicator
        if (isLoading && results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(60.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text(
                        text = stringResource(id = R.string.common_loadingMore),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}
