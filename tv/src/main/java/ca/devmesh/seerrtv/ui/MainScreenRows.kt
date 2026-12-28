package ca.devmesh.seerrtv.ui

import android.content.Context
import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.model.Media
import ca.devmesh.seerrtv.ui.components.uniqueLazyKeys
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.util.TvAppInfo
import ca.devmesh.seerrtv.viewmodel.ActiveRow
import ca.devmesh.seerrtv.viewmodel.CategoryCard
import ca.devmesh.seerrtv.viewmodel.MediaCategory
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel
import ca.devmesh.seerrtv.viewmodel.loadCustomSlider
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*

// The home screen's rows: the scrollable category list, custom slider rows and category cards.

private const val INACTIVE_ROW_ALPHA = 0.25f

/** Fades a whole row back while the focus is somewhere else. */
@Composable
private fun RowFade(isActive: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    // Read inside graphicsLayer, so the fade redraws the row without recomposing it
    val alpha = animateFloatAsState(if (isActive) 1f else INACTIVE_ROW_ALPHA, tween(200), label = "rowFade")
    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha.value
            // The default draws into a buffer the size of the row, cutting off the enlarged card
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }
    ) { content() }
}

@Composable
fun ScrollableCategoriesSection(
    categories: List<MediaCategory>,
    categoryData: Map<MediaCategory, ApiResult<List<Media>>>,
    categoryCardData: Map<MediaCategory, ApiResult<List<CategoryCard>>>,
    selectedCategory: MutableState<MediaCategory>,
    selectedMediaIndex: MutableState<Int>,
    context: Context,
    imageLoader: ImageLoader,
    viewModel: SeerrViewModel,
    isInTopBar: Boolean,
    installedApps: List<TvAppInfo>? = null,
    appsRowSelectedIndex: Int = 0,
    isOnAppsRow: Boolean = false,
    isReorderMode: Boolean = false,
    holdToReorderProgress: Float = 0f,
    allActiveRows: List<ActiveRow> = emptyList(),
    customSliderData: Map<Int, ApiResult<List<Media>>> = emptyMap(),
    selectedCustomSliderId: MutableState<Int?> = mutableStateOf(null),
    selectedCustomSliderItemIndex: MutableState<Int> = mutableIntStateOf(0),
    discoverSliders: List<ca.devmesh.seerrtv.viewmodel.DiscoverSlider> = emptyList()
) {
    if (BuildConfig.DEBUG) {
        Log.d("ScrollableCategoriesSection", "🎬 ScrollableCategoriesSection called with ${categories.size} categories: ${categories.map { it.name }}")
        Log.d("ScrollableCategoriesSection", "🎬 Selected category: ${selectedCategory.value.name}")
        Log.d("ScrollableCategoriesSection", "🎯 isInTopBar=$isInTopBar")
    }
    // Use a stable list state that doesn't get recreated on every recomposition
    val listState = rememberLazyListState()

    // Keep track of categories that have previously loaded data
    // This helps distinguish between initial loading and pagination loading
    // Use a stable, remembered value to avoid recreating this set on recompositions
    val categoriesWithData = remember { mutableStateOf(setOf<MediaCategory>()) }

    // Update the set of categories that have data - only when categoryData changes
    LaunchedEffect(categoryData) {
        val updatedSet = categoriesWithData.value.toMutableSet()
        categoryData.forEach { (category, result) ->
            if (result is ApiResult.Success && result.data.isNotEmpty()) {
                updatedSet.add(category)
            }
        }
        categoriesWithData.value = updatedSet
    }


    // Keep per-category selected indices in sync with dynamic category rows.
    // This avoids highlight desync when row order/content changes during first load.
    val selectedMediaIndices = remember {
        mutableStateMapOf<MediaCategory, MutableState<Int>>()
    }
    LaunchedEffect(categories) {
        val categorySet = categories.toSet()
        categories.forEach { category ->
            if (selectedMediaIndices[category] == null) {
                selectedMediaIndices[category] = mutableIntStateOf(0)
            }
        }
        val removed = selectedMediaIndices.keys.filter { it !in categorySet }
        removed.forEach { selectedMediaIndices.remove(it) }
    }

    // Copy the selected index into the current row's state during composition, so the row
    // composed below already shows it in this frame (a LaunchedEffect did this one frame late).
    // Like the effect it replaces, it copies only when the category, index or row list changes,
    // so the carousel's own writes to that state (e.g. clearing it to -1) are not overwritten.
    val lastCopiedSelection = remember { arrayOfNulls<Any>(3) }
    run {
        val category = selectedCategory.value
        val index = selectedMediaIndex.value
        if (lastCopiedSelection[0] !== categories || lastCopiedSelection[1] != category || lastCopiedSelection[2] != index) {
            lastCopiedSelection[0] = categories
            lastCopiedSelection[1] = category
            lastCopiedSelection[2] = index
            selectedMediaIndices.indexStateFor(category).value = index
        }
    }
    
    // Clear all media selections when entering top bar
    LaunchedEffect(isInTopBar) {
        if (isInTopBar) {
            selectedMediaIndices.values.forEach { it.value = -1 }
        }
    }

    // Use a stable modifier for the Box 
    val boxModifier = remember { Modifier.padding(start = 8.dp) }

    Box(modifier = boxModifier) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                top = if (installedApps != null) 4.dp else 0.dp,
                // Room for the last row, however short, to scroll up under the header too
                bottom = 240.dp
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (installedApps != null) {
                item(key = "apps_row") {
                    RowFade(isActive = isOnAppsRow && !isInTopBar, modifier = Modifier.padding(start = 8.dp)) {
                        InstalledAppsRow(
                            apps = installedApps,
                            selectedIndex = appsRowSelectedIndex,
                            isRowFocused = isOnAppsRow,
                            isReorderMode = isReorderMode,
                            holdToReorderProgress = holdToReorderProgress
                        )
                    }
                }
            }
            // Render the full ordered list of rows (standard built-in + custom slider rows)
            val rowList: List<ActiveRow> = allActiveRows.ifEmpty { categories.map { ActiveRow.Standard(it) } }
            if (BuildConfig.DEBUG) {
                Log.d("ScrollableCategoriesSection", "🎬 LazyColumn rendering ${rowList.size} rows (${rowList.count { it is ActiveRow.Custom }} custom)")
            }
            itemsIndexed(rowList, key = { _, row ->
                when (row) {
                    is ActiveRow.Standard -> "std_${row.category.name}"
                    is ActiveRow.Custom -> "custom_${row.sliderId}"
                }
            }, contentType = { _, row -> if (row is ActiveRow.Custom) 1 else 0 }) { index, row ->
                when (row) {
                    is ActiveRow.Standard -> {
                        val category = row.category
                        val isSelected = category == selectedCategory.value && selectedCustomSliderId.value == null && !isInTopBar && !isOnAppsRow

                        val isCategoryCardType = isCategoryCardCategory(category)
                        val apiResult = if (isCategoryCardType) {
                            categoryCardData[category] ?: ApiResult.Loading
                        } else {
                            categoryData[category] ?: ApiResult.Loading
                        }

                        val shouldShowPlaceholder =
                            apiResult is ApiResult.Loading &&
                                    !categoriesWithData.value.contains(category) &&
                                    index < 3

                        RowFade(isActive = isSelected) {
                            if (shouldShowPlaceholder) {
                                CategoryPlaceholder(category = category, context = context)
                            } else {
                                // State is retained in the remembered selectedMediaIndices map via getOrPut,
                                // so it survives recomposition despite not being wrapped in remember directly.
                                @Suppress("UnrememberedMutableState")
                                val mediaIndexState = selectedMediaIndices.getOrPut(category) { mutableIntStateOf(0) }
                                CarouselSection(
                                    category = category,
                                    isSelected = isSelected,
                                    apiResult = apiResult,
                                    selectedMediaIndex = mediaIndexState,
                                    context = context,
                                    viewModel = viewModel,
                                    imageLoader = imageLoader,
                                    isInTopBar = isInTopBar,
                                )
                            }
                        }
                    }
                    is ActiveRow.Custom -> {
                        val sliderId = row.sliderId
                        val slider = discoverSliders.firstOrNull { it.id == sliderId }
                        val isSelected = sliderId == selectedCustomSliderId.value && !isInTopBar && !isOnAppsRow
                        val sliderResult = customSliderData[sliderId] ?: ApiResult.Loading
                        val title = slider?.title ?: SharedPreferencesUtil.getCustomSliderTitle(context, "custom_$sliderId") ?: "custom_$sliderId"

                        // Show placeholder on first load
                        val shouldShowPlaceholder = sliderResult is ApiResult.Loading && index < 3
                        RowFade(isActive = isSelected) {
                            if (shouldShowPlaceholder) {
                                Box(modifier = Modifier.height(200.dp)) {
                                    MediaRowPlaceholder()
                                }
                            } else {
                                CustomSliderSection(
                                    title = title,
                                    isSelected = isSelected,
                                    apiResult = sliderResult,
                                    selectedItemIndex = if (isSelected) selectedCustomSliderItemIndex.value else 0,
                                    context = context,
                                    imageLoader = imageLoader,
                                    isInTopBar = isInTopBar,
                                )
                            }
                        }
                        // Trigger loading when this slider appears and has no data yet. Not
                        // forced: loadDiscoverSliders usually has a load in flight already, and a
                        // forced call bypassed the in-flight guard and fetched the slider twice.
                        LaunchedEffect(sliderId) {
                            if (customSliderData[sliderId] == null) {
                                viewModel.loadCustomSlider(sliderId, forceRefresh = false)
                            }
                        }
                    }
                }
            }
        }
    }

    // Scroll the focused row to the top, right under the header
    val hasAppsRow = installedApps != null
    val rowList: List<ActiveRow> = allActiveRows.ifEmpty { categories.map { ActiveRow.Standard(it) } }
    LaunchedEffect(selectedCategory.value, selectedCustomSliderId.value, isOnAppsRow, hasAppsRow) {
        val rowIndex = when {
            hasAppsRow && isOnAppsRow -> 0
            selectedCustomSliderId.value != null -> {
                val idx = rowList.indexOfFirst { it is ActiveRow.Custom && it.sliderId == selectedCustomSliderId.value }
                if (idx == -1) return@LaunchedEffect
                idx + if (hasAppsRow) 1 else 0
            }
            else -> {
                val idx = rowList.indexOfFirst { it is ActiveRow.Standard && it.category == selectedCategory.value }
                if (idx == -1) return@LaunchedEffect
                idx + if (hasAppsRow) 1 else 0
            }
        }
        listState.animateScrollToItem(index = rowIndex)
    }
}

/**
 * Renders a horizontal media row for a custom server-defined discover slider.
 * Uses a simple [LazyRow] so it doesn't depend on [MediaCategory] or [SeerrViewModel].
 */
@Composable
fun CustomSliderSection(
    title: String,
    isSelected: Boolean,
    apiResult: ApiResult<List<Media>>,
    selectedItemIndex: Int,
    context: Context,
    imageLoader: ImageLoader,
    isInTopBar: Boolean = false,
) {
    val lazyRowState = rememberLazyListState()

    // Scroll to keep the selected item visible
    LaunchedEffect(selectedItemIndex) {
        if (selectedItemIndex >= 0) {
            lazyRowState.animateScrollToItem(selectedItemIndex)
        }
    }

    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            // The list already insets rows by 8dp
            modifier = Modifier.padding(start = HOME_TEXT_START - 8.dp, bottom = 15.dp)
        )

        Box(modifier = Modifier.height(210.dp)) {
            when (apiResult) {
                is ApiResult.Loading -> MediaRowPlaceholder(showProgressIndicator = true)
                is ApiResult.Error -> ErrorMediaRow()
                is ApiResult.Success -> {
                    val items = apiResult.data
                    val itemKeys = remember(items) { uniqueLazyKeys(items) { "${it.mediaType}_${it.id}" } }
                    if (items.isEmpty()) {
                        EmptyMediaRow()
                    } else {
                        LazyRow(
                            state = lazyRowState,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(items, key = { idx, _ -> itemKeys[idx] }) { idx, item ->
                                val isItemSelected = isSelected && !isInTopBar && idx == selectedItemIndex
                                ca.devmesh.seerrtv.ui.components.MediaCard(
                                    mediaContent = item,
                                    isSelected = isItemSelected,
                                    imageLoader = imageLoader,
                                    context = context,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CategoryCardComponent(
    card: CategoryCard,
    isSelected: Boolean,
    imageLoader: ImageLoader,
    context: Context,
    category: MediaCategory
) {
    val cardHeight = 100.dp
    val cardWidth = 200.dp
    // State, not a delegated value: read inside graphicsLayer so the focus animation only
    // redraws the layer each frame instead of recomposing the whole card.
    val scale = animateFloatAsState(if (isSelected) 1.15f else 1f, label = "")

    Box(
        modifier =
            Modifier
                .width(cardWidth)
                .height(cardHeight)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Color(0xFF1A1E24)
                )
                .border(
                    width =
                        if (isSelected) 2.dp
                        else 0.5.dp,
                    color =
                        if (isSelected) Color.White
                        else
                            Color(
                                0xFFACAEB2
                            ),
                    shape = RoundedCornerShape(8.dp)
                )
    ) {
        when (category) {
            MediaCategory.MOVIE_GENRES, MediaCategory.SERIES_GENRES -> {
                if (card.imagePath != null) {
                    AsyncImage(
                        model =
                            ImageRequest.Builder(context)
                                .data(
                                    "https://image.tmdb.org/t/p/w500${card.imagePath}"
                                )
                                .crossfade(true)
                                .build(),
                        contentDescription = card.name,
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors =
                                        listOf(
                                            Color.Transparent,
                                            Color(0x99000000),
                                            Color(0xDD000000)
                                        )
                                )
                            )
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = card.name,
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            MediaCategory.STUDIOS, MediaCategory.NETWORKS -> {
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                brush =
                                    Brush.linearGradient(
                                        colors =
                                            listOf(
                                                Color(
                                                    0xFF1F2327
                                                ),
                                                Color(
                                                    0xFF171B21
                                                )
                                            ),
                                        start = Offset(0f, 0f),
                                        end =
                                            Offset(
                                                cardWidth.value *
                                                        1.5f,
                                                0f
                                            )
                                    ),
                                shape = RoundedCornerShape(8.dp)
                            ),
                    contentAlignment = Alignment.Center
                ) {
                    if (card.imagePath != null) {
                        val imageUrl =
                            "https://image.tmdb.org/t/p/w780_filter(duotone,ffffff,bababa)${card.imagePath}"

                        AsyncImage(
                            model =
                                ImageRequest.Builder(context)
                                    .data(imageUrl)
                                    .crossfade(true)
                                    .build(),
                            contentDescription = card.name,
                            imageLoader = imageLoader,
                            contentScale = ContentScale.Fit,
                            colorFilter = null,
                            modifier =
                                Modifier
                                    .fillMaxWidth(0.90f)
                                    .fillMaxHeight(0.90f)
                                    .padding(8.dp)
                        )
                    } else {
                        Text(
                            text = card.name,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF2A2E3B)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = card.name,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        }
    }
}
