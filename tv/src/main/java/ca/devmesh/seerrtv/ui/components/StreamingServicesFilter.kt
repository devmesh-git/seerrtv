package ca.devmesh.seerrtv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.SeerrTV
import ca.devmesh.seerrtv.model.BrowseModels
import ca.devmesh.seerrtv.ui.KeyUtils
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.viewmodel.MediaDiscoveryViewModel
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*

// Streaming-services filter: region picker, provider grid, and the region-change confirmation.

/**
 * Confirmation dialog for updating default streaming region
 */
@Composable
private fun RegionChangeConfirmationDialog(
    regionName: String,
    onYes: () -> Unit,
    onNo: () -> Unit
) {
    // Focus management for TV remote
    var focusedButton by remember { mutableIntStateOf(0) } // 0 = Yes, 1 = No
    val yesFocusRequester = remember { FocusRequester() }
    val noFocusRequester = remember { FocusRequester() }

    Surface(
        modifier = Modifier
            .padding(32.dp)
            .widthIn(max = 500.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF1E293B),
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .onKeyEvent { keyEvent ->
                    when {
                        keyEvent.key == Key.DirectionLeft && keyEvent.type == KeyEventType.KeyDown -> {
                            focusedButton = if (focusedButton == 0) 1 else 0 // cycle
                            true
                        }
                        keyEvent.key == Key.DirectionRight && keyEvent.type == KeyEventType.KeyDown -> {
                            focusedButton = if (focusedButton == 1) 0 else 1 // cycle
                            true
                        }
                        KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
                            if (focusedButton == 0) {
                                onYes()
                            } else {
                                onNo()
                            }
                            true
                        }
                        KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyUp -> {
                            true
                        }
                        else -> false
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            LaunchedEffect(focusedButton) {
                if (focusedButton == 0) {
                    yesFocusRequester.requestFocus()
                } else {
                    noFocusRequester.requestFocus()
                }
            }
            Text(
                text = stringResource(R.string.filter_regionChangeConfirm, regionName),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            Spacer(modifier = Modifier.height(24.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CustomButton(
                    onClick = onYes,
                    isFocused = focusedButton == 0,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(yesFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButton = 0 }
                ) {
                    Text(stringResource(R.string.common_yes), color = Color.White)
                }
                CustomButton(
                    onClick = onNo,
                    isFocused = focusedButton == 1,
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(noFocusRequester)
                        .onFocusChanged { if (it.isFocused) focusedButton = 1 }
                ) {
                    Text(stringResource(R.string.common_no), color = Color.White)
                }
            }
        }
    }
}

/**
 * Streaming Services Filter Content
 * Displays region selector and grid of streaming providers
 */
@Composable
internal fun StreamingServicesFilterContent(
    viewModel: MediaDiscoveryViewModel,
    filters: BrowseModels.MediaFilters,
    onFiltersChange: (BrowseModels.MediaFilters) -> Unit,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val imageLoader = SeerrTV.imageLoader
    val focusManager = LocalFocusManager.current
    
    val regions by viewModel.availableRegions.collectAsState()
    val watchProviders by viewModel.availableWatchProviders.collectAsState()
    val selectedWatchRegion by viewModel.selectedWatchRegion.collectAsState()
    
    var selectedProviderIndex by remember { mutableIntStateOf(0) }
    var selectedRegionIndex by remember { mutableIntStateOf(0) }
    var isRegionSelectorFocused by remember { mutableStateOf(true) } // Start with region focused
    var isRegionDropdownExpanded by remember { mutableStateOf(false) }
    var showRegionChangeDialog by remember { mutableStateOf(false) }
    var pendingRegion by remember { mutableStateOf<ca.devmesh.seerrtv.model.Region?>(null) }
    
    // Helper function to close the dialog - using remember to avoid linter warnings
    val closeDialog = remember {
        {
            showRegionChangeDialog = false
            pendingRegion = null
        }
    }
    
    val gridState = rememberLazyGridState()
    val regionListState = rememberLazyListState()
    val regionButtonFocusRequester = remember { FocusRequester() }
    val regionListFocusRequester = remember { FocusRequester() }
    val gridFocusRequester = remember { FocusRequester() }
    
    // Load providers when drawer opens or region changes
    LaunchedEffect(filters.watchRegion, filters.mediaType) {
        val defaultRegion = SharedPreferencesUtil.getDefaultStreamingRegion(context)
        val region = filters.watchRegion ?: defaultRegion
        viewModel.loadWatchProviders(filters.mediaType, region)
    }
    
    // Initialize region selector with current watchRegion or default region
    LaunchedEffect(regions, filters.watchRegion) {
        val defaultRegion = SharedPreferencesUtil.getDefaultStreamingRegion(context)
        val currentRegion = filters.watchRegion ?: defaultRegion
        val regionIndex = regions.indexOfFirst { it.iso_3166_1 == currentRegion }
        if (regionIndex >= 0) {
            selectedRegionIndex = regionIndex
        }
    }
    
    // Auto-scroll region list to keep selected item visible when expanded
    LaunchedEffect(selectedRegionIndex, isRegionDropdownExpanded) {
        if (isRegionDropdownExpanded && selectedRegionIndex >= 0 && selectedRegionIndex < regions.size) {
            regionListState.animateScrollToItem(selectedRegionIndex)
        }
    }
    
    // Request focus on list when dropdown expands
    LaunchedEffect(isRegionDropdownExpanded) {
        if (isRegionDropdownExpanded) {
            delay(50.milliseconds)
            regionListFocusRequester.requestFocus()
        }
    }
    
    // Auto-scroll grid to keep selected item visible
    LaunchedEffect(selectedProviderIndex) {
        if (!isRegionSelectorFocused && selectedProviderIndex >= 0 && selectedProviderIndex < watchProviders.size) {
            val row = selectedProviderIndex / 4
            gridState.animateScrollToItem(row * 4)
        }
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusable()
    ) {
        // Region Selector - Pulldown
        Text(
            text = "Region:",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        // Region pulldown button - shows only selected region
        val defaultRegion = SharedPreferencesUtil.getDefaultStreamingRegion(context)
        val currentRegion = regions.find { it.iso_3166_1 == (filters.watchRegion ?: defaultRegion) }
            ?: regions.find { it.iso_3166_1 == defaultRegion }
            ?: regions.firstOrNull()
        val displayRegionName = currentRegion?.english_name ?: "United States"
        
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(regionButtonFocusRequester)
                .focusable()
                .onFocusChanged { focusState ->
                    isRegionSelectorFocused = focusState.isFocused
                }
                .onPreviewKeyEvent { keyEvent ->
                    when {
                        keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown && !isRegionDropdownExpanded -> {
                            onBack()
                            true
                        }
                        KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
                            // Toggle dropdown only on Enter
                            isRegionDropdownExpanded = !isRegionDropdownExpanded
                            true
                        }
                        keyEvent.key == Key.DirectionRight && keyEvent.type == KeyEventType.KeyDown && !isRegionDropdownExpanded -> {
                            // Move focus to grid when not expanded
                            isRegionSelectorFocused = false
                            gridFocusRequester.requestFocus()
                            true
                        }
                        keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown && !isRegionDropdownExpanded -> {
                            // Move focus to grid on down arrow (don't open dropdown)
                            isRegionSelectorFocused = false
                            gridFocusRequester.requestFocus()
                            true
                        }
                        else -> false
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        color = if (isRegionSelectorFocused) Color(0xFF2C3E50) else Color(0xFF1E2732),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .border(
                        width = if (isRegionSelectorFocused) 2.dp else 1.dp,
                        color = if (isRegionSelectorFocused) Color.White else Color.Gray.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(8.dp)
                    )
                    .padding(vertical = 12.dp, horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = displayRegionName,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
                
                // Dropdown chevron
                Text(
                    text = if (isRegionDropdownExpanded) "⌄" else "⌄",
                    color = Color.Gray,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
        
        // Expanded region list
        AnimatedVisibility(
            visible = isRegionDropdownExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            LazyColumn(
                state = regionListState,
                modifier = Modifier
                    .height(200.dp)
                    .fillMaxWidth()
                    .focusRequester(regionListFocusRequester)
                    .focusable()
                    .onPreviewKeyEvent { keyEvent ->
                        when {
                            keyEvent.key == Key.DirectionUp && keyEvent.type == KeyEventType.KeyDown -> {
                                if (selectedRegionIndex > 0) {
                                    selectedRegionIndex--
                                } else {
                                    // Move focus back to button when at top
                                    isRegionDropdownExpanded = false
                                    regionButtonFocusRequester.requestFocus()
                                }
                                true
                            }
                            keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown -> {
                                if (selectedRegionIndex < regions.size - 1) {
                                    selectedRegionIndex++
                                }
                                true
                            }
                            KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
                                if (selectedRegionIndex >= 0 && selectedRegionIndex < regions.size) {
                                    val selectedRegion = regions[selectedRegionIndex]
                                    val newWatchRegion = selectedRegion.iso_3166_1
                                    val defaultRegion = SharedPreferencesUtil.getDefaultStreamingRegion(context)
                                    
                                    // Check if the selected region is different from the stored default
                                    if (newWatchRegion != defaultRegion) {
                                        // Show confirmation dialog
                                        pendingRegion = selectedRegion
                                        showRegionChangeDialog = true
                                    } else {
                                        // Just update the filter without confirmation
                                        onFiltersChange(filters.copy(watchRegion = newWatchRegion))
                                        viewModel.loadWatchProviders(filters.mediaType, newWatchRegion)
                                    }
                                    // Collapse dropdown after selection
                                    isRegionDropdownExpanded = false
                                    regionButtonFocusRequester.requestFocus()
                                }
                                true
                            }
                            keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown -> {
                                // Collapse dropdown on back; second back (on region button) will call onBack
                                isRegionDropdownExpanded = false
                                regionButtonFocusRequester.requestFocus()
                                true
                            }
                            else -> false
                        }
                    }
            ) {
                items(regions.size) { index ->
                    val region = regions[index]
                    val isSelected = filters.watchRegion == region.iso_3166_1
                    val isFocused = selectedRegionIndex == index
                    
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                color = if (isFocused) Color(0xFF2C3E50) else Color(0xFF1E2732)
                            )
                            .padding(vertical = 12.dp, horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = region.english_name,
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
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Provider Grid
        Text(
            text = "Streaming Services:",
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            state = gridState,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 16.dp),
            modifier = Modifier
                .weight(1f)
                .focusRequester(gridFocusRequester)
                .focusable()
                .onFocusChanged { focusState ->
                    isRegionSelectorFocused = !focusState.isFocused
                }
                .onPreviewKeyEvent { keyEvent ->
                    when {
                        keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown -> {
                            onBack()
                            true
                        }
                        keyEvent.key == Key.DirectionUp && keyEvent.type == KeyEventType.KeyDown -> {
                            // If in top row (indices 0-3), move focus to region pulldown
                            if (selectedProviderIndex < 4) {
                                isRegionSelectorFocused = true
                                regionButtonFocusRequester.requestFocus()
                            } else {
                                // Move up one row
                                selectedProviderIndex -= 4
                            }
                            true
                        }
                        keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown -> {
                            val maxIndex = watchProviders.size - 1
                            val nextIndex = selectedProviderIndex + 4
                            if (nextIndex <= maxIndex) {
                                selectedProviderIndex = nextIndex
                            } else if (selectedProviderIndex < maxIndex) {
                                // Move to last item if we can't go down a full row
                                selectedProviderIndex = maxIndex
                            }
                            true
                        }
                        keyEvent.key == Key.DirectionLeft && keyEvent.type == KeyEventType.KeyDown -> {
                            if (selectedProviderIndex > 0 && selectedProviderIndex % 4 != 0) {
                                selectedProviderIndex--
                            }
                            true
                        }
                        keyEvent.key == Key.DirectionRight && keyEvent.type == KeyEventType.KeyDown -> {
                            if (selectedProviderIndex < watchProviders.size - 1 && selectedProviderIndex % 4 != 3) {
                                selectedProviderIndex++
                            }
                            true
                        }
                        KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
                            if (selectedProviderIndex >= 0 && selectedProviderIndex < watchProviders.size) {
                                val provider = watchProviders[selectedProviderIndex]
                                val currentProviders = filters.watchProviders
                                val newProviders = if (currentProviders.contains(provider.id)) {
                                    currentProviders - provider.id
                                } else {
                                    currentProviders + provider.id
                                }
                                // Ensure watchRegion is set when providers are selected
                                val newWatchRegion = filters.watchRegion ?: selectedWatchRegion
                                onFiltersChange(filters.copy(
                                    watchProviders = newProviders,
                                    watchRegion = if (newProviders.isNotEmpty()) newWatchRegion else null
                                ))
                            }
                            true
                        }
                        else -> false
                    }
                }
        ) {
            items(watchProviders.size) { index ->
                val provider = watchProviders[index]
                val isSelected = filters.watchProviders.contains(provider.id)
                // Only show as focused if grid has focus AND this is the selected index
                val isFocused = !isRegionSelectorFocused && selectedProviderIndex == index
                
                // Animate scale for focused card
                val scale by animateFloatAsState(
                    targetValue = if (isFocused) 1.1f else 1.0f,
                    label = "providerCardScale"
                )
                
                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .scale(scale)
                        .background(
                            color = if (isFocused) Color(0xFF2C3E50) else Color(0xFF1E2732),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .border(
                            width = when {
                                isFocused -> 2.dp
                                isSelected -> 2.dp
                                else -> 0.dp
                            },
                            color = when {
                                isFocused -> Color.White
                                isSelected -> Color(0xFF4CAF50)
                                else -> Color.Transparent
                            },
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(8.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        // Provider Logo
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                // Drawn at 60 dp (~120 px at 1080p): w154 is the smallest TMDB logo size
                                // that covers it (w500 was about 10x the pixels)
                                .data("https://image.tmdb.org/t/p/w154${provider.logoPath}")
                                .memoryCacheKey("provider_${provider.id}")
                                .diskCacheKey("provider_${provider.id}")
                                .build(),
                            imageLoader = imageLoader,
                            contentDescription = provider.name,
                            modifier = Modifier
                                .size(60.dp)
                                .fillMaxWidth(),
                            contentScale = ContentScale.Fit
                        )
                        
                        Spacer(modifier = Modifier.height(4.dp))
                        
                        // Provider Name
                        Text(
                            text = provider.name,
                            color = Color.White,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    
                    // Selection indicator - green circle with black checkmark in bottom right
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(24.dp)
                                .background(
                                    color = Color(0xFF4CAF50),
                                    shape = CircleShape
                                )
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✓",
                                color = Color.Black,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
    
    // Request focus on region button initially
    LaunchedEffect(Unit) {
        delay(100.milliseconds) // Small delay to ensure parent has finished setup
        focusManager.clearFocus(force = true)
        regionButtonFocusRequester.requestFocus()
    }
    
    // Show confirmation dialog when user selects a different region
    val currentPendingRegion = pendingRegion
    if (showRegionChangeDialog && currentPendingRegion != null) {
        Dialog(
            onDismissRequest = closeDialog
        ) {
            RegionChangeConfirmationDialog(
                regionName = currentPendingRegion.english_name,
                onYes = {
                    // Save as default and update filter
                    SharedPreferencesUtil.setDefaultStreamingRegion(context, currentPendingRegion.iso_3166_1)
                    onFiltersChange(filters.copy(watchRegion = currentPendingRegion.iso_3166_1))
                    viewModel.loadWatchProviders(filters.mediaType, currentPendingRegion.iso_3166_1)
                    closeDialog()
                },
                onNo = {
                    // Just update filter without saving as default
                    onFiltersChange(filters.copy(watchRegion = currentPendingRegion.iso_3166_1))
                    viewModel.loadWatchProviders(filters.mediaType, currentPendingRegion.iso_3166_1)
                    closeDialog()
                }
            )
        }
    }
}
