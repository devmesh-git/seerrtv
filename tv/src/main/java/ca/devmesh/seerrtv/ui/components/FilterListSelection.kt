package ca.devmesh.seerrtv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*

// Single- and multi-select list filter screens.

/**
 * Generic list selection component for filters
 */
@Composable
internal fun <T> FilterListSelection(
    items: List<T>,
    selectedItem: T?,
    itemLabel: (T) -> String,
    onItemSelected: (T) -> Unit,
    onClear: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    var selectedIndex by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    
    // Add "Clear" option at the top
    val totalItems = items.size + 1
    
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    
    // Auto-scroll to selected item - only if item is not visible
    LaunchedEffect(selectedIndex) {
        if (selectedIndex in 0..<totalItems) {
            // Small delay to ensure UI has updated
            delay(50.milliseconds)
            
            val layoutInfo = listState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isNotEmpty()) {
                val firstVisible = listState.firstVisibleItemIndex
                val lastVisible = firstVisible + layoutInfo.visibleItemsInfo.size - 1
                
                // Only scroll if the selected item is outside the visible area
                when {
                    selectedIndex < firstVisible -> {
                        listState.animateScrollToItem(selectedIndex)
                    }
                    selectedIndex > lastVisible -> {
                        listState.animateScrollToItem(selectedIndex)
                    }
                    // Item is already visible, no need to scroll
                }
            } else {
                // Fallback: scroll if layout info not available
                listState.animateScrollToItem(selectedIndex)
            }
        }
    }
    
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
                handleVerticalNavigation(
                    keyEvent = keyEvent,
                    selectedIndex = selectedIndex,
                    maxIndex = totalItems - 1,
                    onIndexChange = { selectedIndex = it },
                    onBack = onBack,
                    onEnter = { index ->
                        if (index == 0) {
                            onClear()
                        } else {
                            onItemSelected(items[index - 1])
                        }
                    }
                )
            }
    ) {
        // Clear option
        item {
            FilterMenuItemWithIndicator(
                title = stringResource(R.string.filter_clearSelection),
                isFocused = selectedIndex == 0,
                isActive = selectedItem == null
            )
        }
        
        // Items
        items(items.size) { index ->
            val item = items[index]
            FilterMenuItemWithIndicator(
                title = itemLabel(item),
                isFocused = selectedIndex == index + 1,
                isActive = item == selectedItem
            )
        }
    }
}

/**
 * Generic multi-select list component for filters
 */
@Composable
internal fun <T> FilterMultiListSelection(
    items: List<T>,
    selectedItems: List<T>,
    itemLabel: (T) -> String,
    onItemsSelected: (List<T>) -> Unit,
    onBack: (() -> Unit)? = null
) {
    var selectedIndex by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    
    // Auto-scroll to selected item - only if item is not visible
    LaunchedEffect(selectedIndex) {
        if (selectedIndex >= 0 && selectedIndex < items.size) {
            // Small delay to ensure UI has updated
            delay(50.milliseconds)
            
            val layoutInfo = listState.layoutInfo
            if (layoutInfo.visibleItemsInfo.isNotEmpty()) {
                val firstVisible = listState.firstVisibleItemIndex
                val lastVisible = firstVisible + layoutInfo.visibleItemsInfo.size - 1
                
                // Only scroll if the selected item is outside the visible area
                when {
                    selectedIndex < firstVisible -> {
                        listState.animateScrollToItem(selectedIndex)
                    }
                    selectedIndex > lastVisible -> {
                        listState.animateScrollToItem(selectedIndex)
                    }
                    // Item is already visible, no need to scroll
                }
            } else {
                // Fallback: scroll if layout info not available
                listState.animateScrollToItem(selectedIndex)
            }
        }
    }
    
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
                handleVerticalNavigation(
                    keyEvent = keyEvent,
                    selectedIndex = selectedIndex,
                    maxIndex = items.size - 1,
                    onIndexChange = { selectedIndex = it },
                    onBack = onBack,
                    onEnter = { index ->
                        // `items` can be empty when the list failed to load (network error, or a
                        // server that returns nothing). maxIndex is then -1 while selectedIndex is
                        // still 0, so Enter arrives with an out-of-range index — guard before
                        // indexing rather than crashing on EmptyList.get(0).
                        items.getOrNull(index)?.let { item ->
                            val newSelection = if (selectedItems.contains(item)) {
                                selectedItems - item
                            } else {
                                selectedItems + item
                            }
                            onItemsSelected(newSelection)
                        }
                    }
                )
            }
    ) {
        items(items.size) { index ->
            val item = items[index]
            val isSelected = selectedItems.contains(item)
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = if (selectedIndex == index) Color(0xFF2C3E50) else Color.Transparent
                    )
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = itemLabel(item),
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
                
                if (isSelected) {
                    Text(
                        text = "✓",
                        color = Color(0xFF4CAF50),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}
