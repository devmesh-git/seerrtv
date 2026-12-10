package ca.devmesh.seerrtv.ui.components

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.BrowseModels
import ca.devmesh.seerrtv.ui.KeyUtils
import java.util.Locale
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*

// Release-date filter screen and its date picker.

/**
 * Date picker state
 */
private data class DatePickerState(
    val showDatePicker: Boolean = false,
    val title: String = "",
    val currentDate: String? = null,
    val callback: ((String) -> Unit)? = null
)

/**
 * Release Date Filter Content
 */
@Composable
internal fun ReleaseDateFilterContent(
    filters: BrowseModels.MediaFilters,
    onFiltersChange: (BrowseModels.MediaFilters) -> Unit,
    onBack: () -> Unit = {}
) {
    var selectedIndex by remember { mutableIntStateOf(0) }
    var datePickerState by remember { mutableStateOf(DatePickerState()) }
    val focusRequester = remember { FocusRequester() }
    
    // Get strings in composable context
    val fromLabel = stringResource(R.string.filter_from)
    val toLabel = stringResource(R.string.filter_to)
    val releaseDateLabel = stringResource(R.string.filter_releaseDate)
    
    val dateOptions = listOf(
        fromLabel,
        toLabel,
        stringResource(R.string.filter_clearAll)
    )
    
    LaunchedEffect(datePickerState.showDatePicker) {
        if (!datePickerState.showDatePicker) {
            focusRequester.requestFocus()
        }
    }
    
    // Show date picker if needed
    if (datePickerState.showDatePicker) {
        DatePicker(
            title = datePickerState.title,
            currentDate = datePickerState.currentDate,
            onDateSelected = { dateStr ->
                datePickerState.callback?.invoke(dateStr)
                datePickerState = datePickerState.copy(showDatePicker = false)
            },
            onDismiss = {
                datePickerState = datePickerState.copy(showDatePicker = false)
            }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { keyEvent ->
                    handleVerticalNavigation(
                        keyEvent = keyEvent,
                        selectedIndex = selectedIndex,
                        maxIndex = dateOptions.size - 1,
                        onIndexChange = { selectedIndex = it },
                        onBack = onBack,
                        onEnter = { index ->
                            // Handle date selection
                            when (index) {
                                0 -> {
                                    // Open date picker for Release Date From
                                    datePickerState = DatePickerState(
                                        showDatePicker = true,
                                        title = "$releaseDateLabel - $fromLabel",
                                        currentDate = filters.releaseFrom,
                                        callback = { dateStr ->
                                            onFiltersChange(filters.copy(releaseFrom = dateStr))
                                        }
                                    )
                                    if (BuildConfig.DEBUG) {
                                        Log.d("ReleaseDateFilter", "Opening date picker for Release Date From")
                                    }
                                }
                                1 -> {
                                    // Open date picker for Release Date To
                                    datePickerState = DatePickerState(
                                        showDatePicker = true,
                                        title = "$releaseDateLabel - $toLabel",
                                        currentDate = filters.releaseTo,
                                        callback = { dateStr ->
                                            onFiltersChange(filters.copy(releaseTo = dateStr))
                                        }
                                    )
                                    if (BuildConfig.DEBUG) {
                                        Log.d("ReleaseDateFilter", "Opening date picker for Release Date To")
                                    }
                                }
                                2 -> {
                                    // Clear all dates
                                    val newFilters = filters.copy(releaseFrom = null, releaseTo = null)
                                    onFiltersChange(newFilters)
                                    if (BuildConfig.DEBUG) {
                                        Log.d("ReleaseDateFilter", "Cleared all dates")
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            dateOptions.forEachIndexed { index, option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .background(
                            if (selectedIndex == index) Color.White.copy(alpha = 0.2f) else Color.Transparent
                        )
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = option,
                        color = if (selectedIndex == index) Color.White else Color.Gray,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    
                    Spacer(modifier = Modifier.width(16.dp))
                    
                    // Show current date value
                    val currentValue = when (index) {
                        0 -> filters.releaseFrom ?: stringResource(R.string.filter_notSet)
                        1 -> filters.releaseTo ?: stringResource(R.string.filter_notSet)
                        2 -> stringResource(R.string.filter_clearAllDates)
                        else -> stringResource(R.string.filter_notSet)
                    }
                    
                    Text(
                        text = currentValue,
                        color = if (selectedIndex == index) Color.White else Color.Gray,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }
}

/**
 * Date Picker Component for D-pad navigation
 */
@Composable
private fun DatePicker(
    title: String,
    currentDate: String?,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedYear by remember { mutableIntStateOf(2024) }
    var selectedMonth by remember { mutableIntStateOf(1) }
    var selectedDay by remember { mutableIntStateOf(1) }
    var selectedField by remember { mutableIntStateOf(0) } // 0=Year, 1=Month, 2=Day
    val focusRequester = remember { FocusRequester() }
    
    // Parse current date if available
    LaunchedEffect(currentDate) {
        currentDate?.let { dateStr ->
            try {
                val parts = dateStr.split("-")
                if (parts.size == 3) {
                    selectedYear = parts[0].toInt()
                    selectedMonth = parts[1].toInt()
                    selectedDay = parts[2].toInt()
                }
            } catch (_: Exception) {
                // Use defaults if parsing fails
            }
        }
    }
    
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
                when {
                    keyEvent.key == Key.DirectionLeft && keyEvent.type == KeyEventType.KeyDown -> {
                        if (selectedField > 0) {
                            selectedField--
                        }
                        true
                    }
                    keyEvent.key == Key.DirectionRight && keyEvent.type == KeyEventType.KeyDown -> {
                        if (selectedField < 2) {
                            selectedField++
                        }
                        true
                    }
                    keyEvent.key == Key.DirectionUp && keyEvent.type == KeyEventType.KeyDown -> {
                        when (selectedField) {
                            0 -> selectedYear = (selectedYear + 1).coerceAtMost(2030)
                            1 -> selectedMonth = ((selectedMonth % 12) + 1)
                            2 -> selectedDay = ((selectedDay % 31) + 1)
                        }
                        true
                    }
                    keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown -> {
                        when (selectedField) {
                            0 -> selectedYear = (selectedYear - 1).coerceAtLeast(1900)
                            1 -> selectedMonth = if (selectedMonth == 1) 12 else selectedMonth - 1
                            2 -> selectedDay = if (selectedDay == 1) 31 else selectedDay - 1
                        }
                        true
                    }
                    KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
                        // Confirm date selection
                        val dateStr = String.format(Locale.US, "%04d-%02d-%02d", selectedYear, selectedMonth, selectedDay)
                        onDateSelected(dateStr)
                        onDismiss()
                        true
                    }
                    keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown -> {
                        onDismiss()
                        true
                    }
                    else -> false
                }
            }
    ) {
        Text(
            text = title,
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Date display
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center
        ) {
            // Year
            Text(
                text = selectedYear.toString(),
                color = if (selectedField == 0) Color.White else Color.Gray,
                style = MaterialTheme.typography.headlineMedium
            )
            
            Text(
                text = " - ",
                color = Color.Gray,
                style = MaterialTheme.typography.headlineMedium
            )
            
            // Month
            Text(
                text = String.format(Locale.US, "%02d", selectedMonth),
                color = if (selectedField == 1) Color.White else Color.Gray,
                style = MaterialTheme.typography.headlineMedium
            )
            
            Text(
                text = " - ",
                color = Color.Gray,
                style = MaterialTheme.typography.headlineMedium
            )
            
            // Day
            Text(
                text = String.format(Locale.US, "%02d", selectedDay),
                color = if (selectedField == 2) Color.White else Color.Gray,
                style = MaterialTheme.typography.headlineMedium
            )
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Instructions
        Text(
            text = "Use D-pad to navigate and adjust values. Press Enter to confirm, Back to cancel.",
            color = Color.Gray,
            style = MaterialTheme.typography.bodySmall
        )
    }
}
