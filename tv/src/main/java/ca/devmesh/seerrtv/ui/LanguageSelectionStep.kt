package ca.devmesh.seerrtv.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import io.ktor.client.plugins.*

// Config wizard: app language step.

class LanguageSelectionController(
    initialLanguage: String,
    private val languageOptions: List<Pair<String, Int>>,
    private val onLanguageSelected: (String) -> Unit,
    private val persistLanguage: (String) -> Unit,
    private val onNext: () -> Unit
) {
    val currentLanguage = initialLanguage
    
    // Navigation state: 0..size-1 = list item focused
    var selectedIndex by mutableIntStateOf(
        languageOptions.indexOfFirst { it.first == currentLanguage }.coerceAtLeast(0)
    )
        private set
    
    var selectedLanguage by mutableStateOf(currentLanguage)
        private set
    
    private fun selectLanguageByIndex(index: Int) {
        selectedIndex = index
        val (code, _) = languageOptions[index]
        if (code != currentLanguage) {
            selectedLanguage = code
            persistLanguage(code)
            onLanguageSelected(code)
        } else {
            selectedLanguage = code
        }
    }
    
    fun handleKeyEvent(event: KeyEvent): Boolean {
        return when {
            event.key == Key.DirectionDown && event.type == KeyEventType.KeyDown -> {
                if (selectedIndex < languageOptions.size - 1) {
                    selectedIndex++
                    true
                } else {
                    true
                }
            }
            
            event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown -> {
                if (selectedIndex > 0) {
                    selectedIndex--
                    true
                } else {
                    false
                }
            }
            
            (event.key == Key.Enter || event.key == Key.DirectionCenter) && event.type == KeyEventType.KeyDown -> {
                if (selectedIndex >= 0 && selectedIndex < languageOptions.size) {
                    selectLanguageByIndex(selectedIndex)
                    onNext()
                    true
                } else {
                    false
                }
            }
            
            else -> false
        }
    }
}

@Composable
fun LanguageSelectionStep(
    context: Context,
    pendingNewProfileCreation: Boolean = false,
    languageOptions: List<Pair<String, Int>>,
    onNext: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    
    val controller = remember {
        val initialLanguage = if (pendingNewProfileCreation) {
            SharedPreferencesUtil.getPendingNewProfileAppLanguage(context)
                ?: SharedPreferencesUtil.getAppLanguage(context)
                ?: "en"
        } else {
            SharedPreferencesUtil.getAppLanguage(context) ?: "en"
        }
        LanguageSelectionController(
            initialLanguage = initialLanguage,
            languageOptions = languageOptions,
            onLanguageSelected = {
                if (!pendingNewProfileCreation) {
                    (context as? android.app.Activity)?.recreate()
                }
            },
            persistLanguage = { selected ->
                if (pendingNewProfileCreation) {
                    SharedPreferencesUtil.setPendingNewProfileAppLanguage(context, selected)
                } else {
                    SharedPreferencesUtil.setAppLanguage(context, selected)
                }
            },
            onNext = onNext
        )
    }
    
    // Initial setup: scroll to selected item and request focus
    LaunchedEffect(Unit) {
        if (controller.selectedIndex >= 0 && controller.selectedIndex < languageOptions.size) {
            listState.animateScrollToItem(controller.selectedIndex)
            focusRequester.requestFocus()
        }
    }
    
    // Auto-scroll when selected index changes - keep the focused item fully visible
    // (shares the same helper as the Settings language/region pickers for consistent UX)
    LaunchedEffect(controller.selectedIndex) {
        if (controller.selectedIndex >= 0 && controller.selectedIndex < languageOptions.size) {
            listState.ensureItemFullyVisible(controller.selectedIndex)
        }
    }
    
    // Navigation manager Box - holds focus all the time
    Box(
        modifier = Modifier
            .fillMaxSize()
            .focusRequester(focusRequester)
            .focusable()
            .onFocusChanged { focusState ->
                // Re-request focus if lost to ensure controller always has focus
                if (!focusState.isFocused) {
                    scope.launch {
                        focusRequester.requestFocus()
                    }
                }
            }
            .onKeyEvent { event ->
                controller.handleKeyEvent(event)
            }
    ) {
        ConfigStepLayout(
            title = stringResource(R.string.settingsMenu_appLanguage),
            helpText = "Select your preferred language",
            onNext = null,
            nextButtonText = null
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .border(1.dp, Color(0xFF374151), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
            items(
                count = languageOptions.size,
                key = { it }
            ) { index ->
                val (code, resId) = languageOptions[index]
                val isSelected = code == controller.selectedLanguage
                val isFocused = controller.selectedIndex == index

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .border(
                            width = if (isFocused) 2.dp else 0.dp,
                            color = if (isFocused) Color.White else Color.Transparent,
                            shape = RoundedCornerShape(4.dp)
                        )
                        .background(
                            if (isFocused) Color(0xFF2C3E50) else Color.Transparent,
                            RoundedCornerShape(4.dp)
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                     RadioButton(
                        selected = isSelected,
                        onClick = { /* Handled by navigation controller */ },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = Color(0xFFBB86FC),
                            unselectedColor = Color.White
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(resId),
                        color = if (isFocused) Color(0xFFBB86FC) else Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
        }
        }
    }
}
