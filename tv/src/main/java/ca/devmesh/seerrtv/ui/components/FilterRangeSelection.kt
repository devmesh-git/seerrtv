package ca.devmesh.seerrtv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.ui.KeyUtils
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*

// Min/max range filter screens (runtime, user score, vote count) and their slider rows.

/**
 * Range selection component for filters (Runtime, Score, etc.)
 */
@Composable
internal fun FilterRangeSelection(
    minValue: Float,
    maxValue: Float,
    currentMin: Float?,
    currentMax: Float?,
    step: Float = 1f,
    valueFormatter: (Float) -> String = { it.toInt().toString() },
    onRangeChanged: (Float?, Float?) -> Unit,
    onClear: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    var selectedMin by remember { mutableFloatStateOf(currentMin ?: minValue) }
    var selectedMax by remember { mutableFloatStateOf(currentMax ?: maxValue) }
    var activeSlider by remember { mutableIntStateOf(0) } // 0 = Min, 1 = Max, 2 = Apply, 3 = Clear
    val focusRequester = remember { FocusRequester() }
    
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { keyEvent ->
                when {
                    keyEvent.key == Key.Back && keyEvent.type == KeyEventType.KeyDown -> {
                        if (onBack != null) {
                            onBack()
                            true
                        } else false
                    }
                    keyEvent.key == Key.DirectionUp && keyEvent.type == KeyEventType.KeyDown -> {
                        if (activeSlider > 0) {
                            activeSlider--
                        }
                        true
                    }
                    keyEvent.key == Key.DirectionDown && keyEvent.type == KeyEventType.KeyDown -> {
                        if (activeSlider < 3) {
                            activeSlider++
                        }
                        true
                    }
                    keyEvent.key == Key.DirectionLeft && keyEvent.type == KeyEventType.KeyDown -> {
                        when (activeSlider) {
                            0 -> selectedMin = (selectedMin - step).coerceAtLeast(minValue)
                            1 -> selectedMax = (selectedMax - step).coerceAtLeast(selectedMin)
                        }
                        true
                    }
                    keyEvent.key == Key.DirectionRight && keyEvent.type == KeyEventType.KeyDown -> {
                        when (activeSlider) {
                            0 -> selectedMin = (selectedMin + step).coerceAtMost(selectedMax)
                            1 -> selectedMax = (selectedMax + step).coerceAtMost(maxValue)
                        }
                        true
                    }
                    KeyUtils.isEnterKey(keyEvent.nativeKeyEvent.keyCode) && keyEvent.type == KeyEventType.KeyDown -> {
                        when (activeSlider) {
                            2 -> onRangeChanged(selectedMin, selectedMax)
                            3 -> {
                                selectedMin = minValue
                                selectedMax = maxValue
                                onClear()
                            }
                        }
                        true
                    }
                    else -> false
                }
            }
            .padding(12.dp)
    ) {
        // Instructions
        Text(
            text = "Use ◀ ▶ to adjust • Use ▲ ▼ to navigate",
            color = Color.Gray,
            style = MaterialTheme.typography.bodySmall
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        // Min Value Slider
        FilterSliderItem(
            label = "Min: ${valueFormatter(selectedMin)}",
            value = selectedMin,
            min = minValue,
            max = maxValue,
            isFocused = activeSlider == 0
        )
        
        Spacer(modifier = Modifier.height(12.dp))
        
        // Max Value Slider
        FilterSliderItem(
            label = "Max: ${valueFormatter(selectedMax)}",
            value = selectedMax,
            min = minValue,
            max = maxValue,
            isFocused = activeSlider == 1
        )
        
        Spacer(modifier = Modifier.height(20.dp))
        
        // Buttons
        ActionButton(
            text = stringResource(R.string.filter_applyRange),
            isFocused = activeSlider == 2,
            backgroundColor = if (activeSlider == 2) Color(0xFF6200EE) else Color.Gray
        )
        
        Spacer(modifier = Modifier.height(12.dp))
        
        ActionButton(
            text = stringResource(R.string.filter_clearFilter),
            isFocused = activeSlider == 3,
            backgroundColor = if (activeSlider == 3) Color.Red else Color.Gray
        )
    }
}

@Composable
private fun FilterSliderItem(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    isFocused: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isFocused) Color(0xFF2C3E50) else Color(0xFF1A1A1A),
                shape = RoundedCornerShape(8.dp)
            )
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) Color(0xFF6200EE) else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .padding(12.dp)
    ) {
        // Label
        Text(
            text = label,
            color = if (isFocused) Color.White else Color.Gray,
            style = MaterialTheme.typography.bodyMedium
        )
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Value display with arrows
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left arrow indicator
            Text(
                text = if (isFocused) "◀" else " ",
                color = if (isFocused && value > min) Color(0xFF6200EE) else Color.Gray,
                style = MaterialTheme.typography.headlineSmall
            )
            
            // Current value
            Text(
                text = value.toInt().toString(),
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
            
            // Right arrow indicator
            Text(
                text = if (isFocused) "▶" else " ",
                color = if (isFocused && value < max) Color(0xFF6200EE) else Color.Gray,
                style = MaterialTheme.typography.headlineSmall
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Enhanced progress bar with thumb
        var trackWidth by remember { mutableStateOf(0.dp) }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .onGloballyPositioned { coordinates ->
                    trackWidth = coordinates.size.width.dp
                }
        ) {
            val thumbSize = 16.dp
            val thumbPosition = ((value - min) / (max - min))
            // Calculate offset accounting for thumb size to keep it within bounds
            val thumbOffset = if (trackWidth > 0.dp) {
                trackWidth * thumbPosition - thumbSize * thumbPosition
            } else {
                0.dp
            }
            
            // Background track
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .background(Color(0xFF404040), RoundedCornerShape(4.dp))
            )
            
            // Progress track
            Box(
                modifier = Modifier
                    .fillMaxWidth((value - min) / (max - min))
                    .height(8.dp)
                    .background(
                        if (isFocused) Color(0xFF6200EE) else Color.Gray,
                        RoundedCornerShape(4.dp)
                    )
            )
            
            // Thumb indicator
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(thumbSize)
                    .background(
                        if (isFocused) Color(0xFF6200EE) else Color.White,
                        CircleShape
                    )
                    .border(
                        width = 2.dp,
                        color = Color.White,
                        shape = CircleShape
                    )
            )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        // Range display
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = min.toInt().toString(),
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = max.toInt().toString(),
                color = Color.Gray,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
