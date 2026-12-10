package ca.devmesh.seerrtv.ui.components

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.Keyword
import ca.devmesh.seerrtv.ui.KeyUtils
import ca.devmesh.seerrtv.viewmodel.MediaDiscoveryViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*

// Search-as-you-type filter screens (keywords, studios, networks), multi- and single-select.

/**
 * Keyword picker shared by the Keywords and Exclude Keywords filters.
 * Resolves names for selected IDs so their chips survive new searches.
 */
@Composable
internal fun KeywordFilterScreen(
    viewModel: MediaDiscoveryViewModel,
    selectedIds: List<Int>,
    accentColor: Color,
    onSelectionChange: (List<Int>) -> Unit,
    onBack: () -> Unit
) {
    val searchResults by viewModel.keywordSearchResults.collectAsState()
    val keywordNames by viewModel.keywordNames.collectAsState()

    LaunchedEffect(selectedIds) {
        viewModel.resolveKeywordNames(selectedIds)
    }

    val selectedKeywords = selectedIds.map { id -> Keyword(id = id, name = keywordNames[id] ?: "…") }

    FilterSearchSelection(
        searchResults = searchResults,
        selectedItems = selectedKeywords,
        itemId = { it.id },
        itemLabel = { it.name },
        accentColor = accentColor,
        searchPlaceholder = stringResource(R.string.filter_searchKeywords),
        onSearch = { query -> viewModel.searchKeywords(query) },
        onItemSelected = { keyword ->
            viewModel.rememberKeywordName(keyword)
            onSelectionChange(
                if (keyword.id in selectedIds) selectedIds - keyword.id else selectedIds + keyword.id
            )
        },
        onItemRemoved = { keyword -> onSelectionChange(selectedIds - keyword.id) },
        onClearSearch = { viewModel.clearKeywordSearch() },
        onBack = onBack
    )
}

/**
 * Multi-select search component for filters (Keywords).
 * Selected items stay visible as chips above the search field, independent of the current results.
 * Chips: Left/Right move between them, Enter removes one, Down goes to the search field.
 */
@Composable
private fun <T, ID> FilterSearchSelection(
    searchResults: List<T>,
    selectedItems: List<T>,
    itemId: (T) -> ID,
    itemLabel: (T) -> String,
    accentColor: Color,
    searchPlaceholder: String,
    onSearch: (String) -> Unit,
    onItemSelected: (T) -> Unit,
    onItemRemoved: (T) -> Unit,
    onClearSearch: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedIndex by remember { mutableIntStateOf(0) } // 0 is search bar, 1+ are results
    var chipsFocused by remember { mutableStateOf(false) }
    var chipIndex by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val searchFieldFocusRequester = remember { FocusRequester() }
    // Focus target around the text field: D-pad can land on the search bar without popping the keyboard
    val searchBoxFocusRequester = remember { FocusRequester() }
    val resultsListFocusRequester = remember { FocusRequester() }
    val chipsFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val selectedIds = selectedItems.map(itemId).toSet()
    
    // Debounce search
    LaunchedEffect(searchQuery) {
        if (searchQuery.length >= 2) {
            delay(500.milliseconds)
            onSearch(searchQuery)
        } else if (searchQuery.isEmpty()) {
            onClearSearch()
        }
    }
    
    LaunchedEffect(Unit) {
        // Straight to typing on a fresh filter; with picks already made, let the user see them first
        if (selectedItems.isEmpty()) searchFieldFocusRequester.requestFocus() else searchBoxFocusRequester.requestFocus()
    }

    // Keep the chip cursor valid as chips are removed
    LaunchedEffect(selectedItems.size) {
        if (chipIndex > selectedItems.lastIndex) chipIndex = selectedItems.lastIndex.coerceAtLeast(0)
        if (selectedItems.isEmpty() && chipsFocused) {
            selectedIndex = 0
            searchBoxFocusRequester.requestFocus()
        }
    }

    // Auto-scroll to keep selected result visible
    LaunchedEffect(selectedIndex) {
        val resultIndex = selectedIndex - 1
        if (resultIndex >= 0 && resultIndex < searchResults.size) {
            listState.animateScrollToItem(resultIndex)
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusable()
    ) {
        if (selectedItems.isNotEmpty()) {
            Text(
                text = stringResource(R.string.filter_selectedCount, selectedItems.size),
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .focusRequester(chipsFocusRequester)
                    .onFocusChanged { focusState -> chipsFocused = focusState.isFocused }
                    .focusable()
                    .onKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                        when {
                            event.key == Key.Back -> {
                                if (onBack != null) {
                                    onBack()
                                    true
                                } else false
                            }
                            event.key == Key.DirectionLeft -> {
                                if (chipIndex > 0) chipIndex--
                                true
                            }
                            event.key == Key.DirectionRight -> {
                                if (chipIndex < selectedItems.lastIndex) chipIndex++
                                true
                            }
                            event.key == Key.DirectionDown -> {
                                selectedIndex = 0
                                searchBoxFocusRequester.requestFocus()
                                true
                            }
                            event.key == Key.DirectionUp -> true
                            KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode) -> {
                                selectedItems.getOrNull(chipIndex)?.let { item ->
                                    // Removing the last chip takes this row out of composition, so
                                    // hand focus to the search bar first rather than after the fact
                                    if (selectedItems.size == 1) {
                                        selectedIndex = 0
                                        searchBoxFocusRequester.requestFocus()
                                    }
                                    onItemRemoved(item)
                                }
                                true
                            }
                            else -> false
                        }
                    }
            ) {
                selectedItems.forEachIndexed { index, item ->
                    val isChipFocused = chipsFocused && index == chipIndex
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .background(
                                if (isChipFocused) Color(0xFF2C3E50) else Color(0xFF1E2732),
                                RoundedCornerShape(16.dp)
                            )
                            .border(
                                1.dp,
                                if (isChipFocused) Color.White else accentColor.copy(alpha = 0.6f),
                                RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = itemLabel(item),
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 200.dp)
                        )
                        Text(
                            text = " ✕",
                            color = if (isChipFocused) Color.White else Color.Gray,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        // Search Bar with OutlinedTextField
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .background(if (selectedIndex == 0 && !chipsFocused) Color(0xFF2C3E50) else Color(0xFF1E2732), RoundedCornerShape(8.dp))
                .focusRequester(searchBoxFocusRequester)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) selectedIndex = 0
                }
                .focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when {
                        event.key == Key.Back -> {
                            if (onBack != null) {
                                onBack()
                                true
                            } else false
                        }
                        event.key == Key.DirectionUp -> {
                            if (selectedItems.isNotEmpty()) chipsFocusRequester.requestFocus()
                            true
                        }
                        event.key == Key.DirectionDown -> {
                            if (searchResults.isNotEmpty()) {
                                selectedIndex = 1
                                resultsListFocusRequester.requestFocus()
                            }
                            true
                        }
                        event.key == Key.DirectionLeft || event.key == Key.DirectionRight -> true
                        KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode) -> {
                            // Only an explicit Enter starts typing (and opens the keyboard)
                            searchFieldFocusRequester.requestFocus()
                            true
                        }
                        else -> false
                    }
                }
                .padding(12.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(searchPlaceholder, color = Color.Gray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = Color.White,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                ),
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 16.sp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(searchFieldFocusRequester)
                    .onFocusChanged { focusState ->
                        selectedIndex = if (focusState.isFocused) 0 else selectedIndex
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent when (event.nativeKeyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_BACK -> {
                                    if (onBack != null) {
                                        onBack()
                                        true
                                    } else false
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    // Navigate to results
                                    focusManager.clearFocus(force = true)
                                    if (searchResults.isNotEmpty()) {
                                        selectedIndex = 1
                                        resultsListFocusRequester.requestFocus()
                                        if (BuildConfig.DEBUG) {
                                            Log.d("FilterSearchSelection", "⬇️ Navigating to results, requesting focus")
                                        }
                                    } else {
                                        searchBoxFocusRequester.requestFocus()
                                    }
                                    true
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                                    // Up to the selected chips, if any
                                    focusManager.clearFocus(force = true)
                                    if (selectedItems.isNotEmpty()) {
                                        chipsFocusRequester.requestFocus()
                                    } else {
                                        searchBoxFocusRequester.requestFocus()
                                    }
                                    true
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    // Leave typing mode but stay on the search bar
                                    focusManager.clearFocus(force = true)
                                    searchBoxFocusRequester.requestFocus()
                                    true
                                }
                                else -> {
                                    if (KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode)) {
                                        // Request focus to open keyboard
                                        searchFieldFocusRequester.requestFocus()
                                        true
                                    } else {
                                        false
                                    }
                                }
                            }
                        }
                        false
                    }
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Results
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .focusRequester(resultsListFocusRequester)
                .focusable()
                .onPreviewKeyEvent { keyEvent ->
                    if (BuildConfig.DEBUG) {
                        Log.d("FilterSearchSelection", "🎮 LazyColumn key event: ${keyEvent.nativeKeyEvent.keyCode}, selectedIndex: $selectedIndex")
                    }
                    when {
                        keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown -> {
                            if (onBack != null) {
                                onBack()
                                true
                            } else false
                        }
                        keyEvent.key == Key.DirectionUp && keyEvent.type == KeyEventType.KeyDown -> {
                            if (selectedIndex > 1) {
                                selectedIndex--
                            } else if (selectedIndex == 1) {
                                selectedIndex = 0
                                searchBoxFocusRequester.requestFocus()
                            }
                            true
                        }
                        keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown -> {
                            if (selectedIndex < searchResults.size) {
                                selectedIndex++
                            }
                            true
                        }
                        KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
                            if (selectedIndex > 0 && selectedIndex <= searchResults.size) {
                                if (BuildConfig.DEBUG) {
                                    Log.d("FilterSearchSelection", "🎯 Selecting item at index ${selectedIndex - 1}")
                                }
                                onItemSelected(searchResults[selectedIndex - 1])
                            }
                            true
                        }
                        else -> false
                    }
                }
        ) {
            items(searchResults.size) { index ->
                val item = searchResults[index]
                val isSelected = itemId(item) in selectedIds
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = if (selectedIndex == index + 1) Color(0xFF2C3E50) else Color.Transparent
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
                            color = accentColor,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }
    }
}

/**
 * Search selection component for single-selection filters (Studios)
 * Similar to FilterSearchSelection but only allows one item to be selected
 */
@Composable
internal fun <T, ID> FilterSearchSelectionSingle(
    searchResults: List<T>,
    selectedItemId: ID?,
    currentSelectionLabel: String?,
    itemId: (T) -> ID,
    itemLabel: (T) -> String,
    onSearch: (String) -> Unit,
    onItemSelected: (T) -> Unit,
    onClearSelection: () -> Unit,
    onClearSearch: () -> Unit,
    searchPlaceholder: String = "Search...",
    onBack: (() -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedIndex by remember { mutableIntStateOf(if (currentSelectionLabel != null) 0 else 1) }
    val listState = rememberLazyListState()
    val searchFieldFocusRequester = remember { FocusRequester() }
    // Focus target around the text field: D-pad can land on the search bar without popping the keyboard
    val searchBoxFocusRequester = remember { FocusRequester() }
    val resultsListFocusRequester = remember { FocusRequester() }
    val currentSelectionFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    
    // Debounce search
    LaunchedEffect(searchQuery) {
        if (searchQuery.length >= 2) {
            delay(500.milliseconds)
            onSearch(searchQuery)
        } else if (searchQuery.isEmpty()) {
            onClearSearch()
        }
    }
    
    LaunchedEffect(Unit) {
        if (currentSelectionLabel != null) {
            currentSelectionFocusRequester.requestFocus()
        } else {
            searchFieldFocusRequester.requestFocus()
        }
    }
    
    // The "Current Selection" row shifts every index below it by one when it appears or goes away
    val hasSelectionRow = currentSelectionLabel != null
    var prevHasSelectionRow by remember { mutableStateOf(hasSelectionRow) }
    LaunchedEffect(hasSelectionRow) {
        if (hasSelectionRow == prevHasSelectionRow) return@LaunchedEffect
        if (hasSelectionRow) {
            selectedIndex++
        } else if (selectedIndex == 0) {
            // The focused row was the one just cleared
            searchBoxFocusRequester.requestFocus()
        } else {
            selectedIndex--
        }
        prevHasSelectionRow = hasSelectionRow
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusable()
    ) {
        // Show currently selected studio if any
        if (currentSelectionLabel != null) {
            Text(
                text = "Current Selection:",
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (selectedIndex == 0) Color(0xFF2C3E50) else Color(0xFF1E2732))
                    .padding(vertical = 8.dp, horizontal = 16.dp)
                    .focusRequester(currentSelectionFocusRequester)
                    .focusable()
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) selectedIndex = 0
                    }
                    .onKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            when {
                                event.key == Key.Back -> {
                                    if (onBack != null) {
                                        onBack()
                                        true
                                    } else false
                                }
                                event.key == Key.DirectionDown -> {
                                    selectedIndex = 1
                                    searchBoxFocusRequester.requestFocus()
                                    true
                                }
                                KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode) -> {
                                    onClearSelection()
                                    true
                                }
                                else -> false
                            }
                        } else false
                    }
            ) {
                Text(
                    text = currentSelectionLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    horizontalArrangement = Arrangement.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "✓",
                        color = Color(0xFF4CAF50),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = "Select to clear",
                        color = Color.Gray,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        
        // Search Bar with OutlinedTextField
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp)
                .background(
                    if (selectedIndex == (if (currentSelectionLabel != null) 1 else 0)) 
                        Color(0xFF2C3E50) 
                    else 
                        Color(0xFF1E2732), 
                    RoundedCornerShape(8.dp)
                )
                .focusRequester(searchBoxFocusRequester)
                .onFocusChanged { focusState ->
                    if (focusState.isFocused) selectedIndex = if (currentSelectionLabel != null) 1 else 0
                }
                .focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when {
                        event.key == Key.Back -> {
                            if (onBack != null) {
                                onBack()
                                true
                            } else false
                        }
                        event.key == Key.DirectionUp -> {
                            if (currentSelectionLabel != null) {
                                selectedIndex = 0
                                currentSelectionFocusRequester.requestFocus()
                            }
                            true
                        }
                        event.key == Key.DirectionDown -> {
                            if (searchResults.isNotEmpty()) {
                                selectedIndex = if (currentSelectionLabel != null) 2 else 1
                                resultsListFocusRequester.requestFocus()
                            }
                            true
                        }
                        event.key == Key.DirectionLeft || event.key == Key.DirectionRight -> true
                        KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode) -> {
                            // Only an explicit Enter starts typing (and opens the keyboard)
                            searchFieldFocusRequester.requestFocus()
                            true
                        }
                        else -> false
                    }
                }
                .padding(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(searchPlaceholder, color = Color.Gray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    cursorColor = Color.White,
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent
                ),
                textStyle = TextStyle(
                    color = Color.White,
                    fontSize = 16.sp
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(searchFieldFocusRequester)
                    .onFocusChanged { focusState ->
                        selectedIndex = if (focusState.isFocused) {
                            if (currentSelectionLabel != null) 1 else 0
                        } else selectedIndex
                    }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown) {
                            return@onPreviewKeyEvent when (event.nativeKeyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_BACK -> {
                                    if (onBack != null) {
                                        onBack()
                                        true
                                    } else false
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                                    if (currentSelectionLabel != null && selectedIndex == 1) {
                                        selectedIndex = 0
                                        currentSelectionFocusRequester.requestFocus()
                                        true
                                    } else {
                                        false
                                    }
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    // Navigate to results
                                    focusManager.clearFocus(force = true)
                                    if (searchResults.isNotEmpty()) {
                                        selectedIndex = (if (currentSelectionLabel != null) 2 else 1)
                                        resultsListFocusRequester.requestFocus()
                                    } else {
                                        searchBoxFocusRequester.requestFocus()
                                    }
                                    true
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_LEFT,
                                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    // Leave typing mode but stay on the search bar
                                    focusManager.clearFocus(force = true)
                                    searchBoxFocusRequester.requestFocus()
                                    true
                                }
                                else -> {
                                    if (KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode)) {
                                        // Request focus to open keyboard
                                        searchFieldFocusRequester.requestFocus()
                                        true
                                    } else {
                                        false
                                    }
                                }
                            }
                        }
                        false
                    }
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Auto-scroll to keep selected item visible
        LaunchedEffect(selectedIndex) {
            val offset = if (currentSelectionLabel != null) 2 else 1
            val resultIndex = selectedIndex - offset
            if (resultIndex >= 0 && resultIndex < searchResults.size) {
                listState.animateScrollToItem(resultIndex)
            }
        }
        
        // Results
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .focusRequester(resultsListFocusRequester)
                .focusable()
                .onPreviewKeyEvent { keyEvent ->
                    val offset = if (currentSelectionLabel != null) 2 else 1
                    when {
                        keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown -> {
                            if (onBack != null) {
                                onBack()
                                true
                            } else false
                        }
                        keyEvent.key == Key.DirectionUp && keyEvent.type == KeyEventType.KeyDown -> {
                            if (selectedIndex > offset) {
                                selectedIndex--
                            } else if (selectedIndex == offset) {
                                selectedIndex = if (currentSelectionLabel != null) 1 else 0
                                searchBoxFocusRequester.requestFocus()
                            }
                            true
                        }
                        keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown -> {
                            if (selectedIndex < searchResults.size + offset - 1) {
                                selectedIndex++
                            }
                            true
                        }
                        KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
                            val resultIndex = selectedIndex - offset
                            if (resultIndex >= 0 && resultIndex < searchResults.size) {
                                onItemSelected(searchResults[resultIndex])
                            }
                            true
                        }
                        else -> false
                    }
                }
        ) {
            items(searchResults.size) { index ->
                val item = searchResults[index]
                val isSelected = selectedItemId == itemId(item)
                val offset = if (currentSelectionLabel != null) 2 else 1
                
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            color = if (selectedIndex == index + offset) Color(0xFF2C3E50) else Color.Transparent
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
}
