package ca.devmesh.seerrtv.ui

import android.content.Context
import android.util.Log
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import io.ktor.client.plugins.*

// Config wizard: server address and Cloudflare Access steps.

@Composable
private fun RadioOption(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(
                    color = if (isFocused) Color(0xFF2C3E50) else Color.Transparent,
                    shape = CircleShape
                )
                .padding(4.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(
                    selectedColor = Color(0xFFBB86FC),
                    unselectedColor = Color.White
                ),
                modifier = Modifier.onFocusChanged { isFocused = it.isFocused }
            )
        }
        Text(label, color = Color.White)
    }
}

@Composable
fun ServerConnectionStep(
    protocol: String,
    hostname: String,
    errorMessage: String?,
    successMessage: String?,
    nextButtonText: String,
    onProtocolChange: (String) -> Unit,
    onHostnameChange: (String) -> Unit,
    onNext: () -> Unit
) {
    val httpFocusRequester = remember { FocusRequester() }
    val hostnameFocusRequester = remember { FocusRequester() }
    val nextButtonFocusRequester = remember { FocusRequester() }
    val titleFocusRequester = remember { FocusRequester() }
    val view = LocalView.current
    var hasInteracted by remember { mutableStateOf(false) }
    var shouldTriggerNextButton by remember { mutableStateOf(false) }
    var shouldDismissKeyboard by remember { mutableStateOf(false) }
    var isActive by remember { mutableStateOf(true) }
    
    // Disable focus requests when component is unmounting
    DisposableEffect(Unit) {
        onDispose {
            isActive = false
        }
    }

    ConfigStepLayout(
        title = stringResource(R.string.configScreen_serverConnection),
        helpText = stringResource(R.string.configScreen_hostnameHelp),
        errorMessage = errorMessage,
        successMessage = successMessage,
        onNext = { 
            isActive = false
            onNext() 
        },
        nextButtonText = nextButtonText,
        nextButtonFocusRequester = nextButtonFocusRequester,
        isTitleFocusable = true,
        titleFocusRequester = titleFocusRequester
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            Text(stringResource(R.string.configScreen_protocol) + ":", color = Color.White)
            
            RadioOption(
                selected = protocol == "http",
                onClick = { onProtocolChange("http") },
                label = stringResource(R.string.configScreen_protocolHttp),
                modifier = Modifier.focusRequester(httpFocusRequester)
            )
            
            RadioOption(
                selected = protocol == "https",
                onClick = { onProtocolChange("https") },
                label = stringResource(R.string.configScreen_protocolHttps)
            )
        }

        CommonTextField(
            value = hostname,
            onValueChange = { onHostnameChange(cleanInput(it, "hostname")) },
            label = stringResource(R.string.configScreen_hostname),
            modifier = Modifier.focusRequester(hostnameFocusRequester),
            keyboardActions = KeyboardActions(
                onDone = {
                    if (hostname.isNotEmpty() && isActive) {
                        Log.d("ServerConnectionStep", "Keyboard done pressed, dismissing keyboard first")
                        shouldDismissKeyboard = true
                    }
                }
            )
        )
    }

    // Initial focus - only set when we're in the initial state
    LaunchedEffect(Unit) {
        delay(100.milliseconds) // Small delay to ensure composition is complete
        if (isActive && !hasInteracted && errorMessage == null && successMessage == null) {
            try {
                Log.d("ServerConnectionStep", "Requesting initial focus on protocol")
                httpFocusRequester.requestFocus()
                hasInteracted = true
            } catch (e: Exception) {
                Log.e("ServerConnectionStep", "Error requesting focus: ${e.message}")
            }
        }
    }

    // Handle keyboard dismissal first
    LaunchedEffect(shouldDismissKeyboard) {
        if (isActive && shouldDismissKeyboard) {
            try {
                Log.d("ServerConnectionStep", "Dismissing keyboard")
                shouldDismissKeyboard = false
                
                // Request focus to title to dismiss keyboard
                titleFocusRequester.requestFocus()
                
                // Hide keyboard explicitly
                val imm = view.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.hideSoftInputFromWindow(view.windowToken, 0)
                
                // Then trigger the next action
                shouldTriggerNextButton = true
            } catch (e: Exception) {
                Log.e("ServerConnectionStep", "Error dismissing keyboard: ${e.message}")
                shouldDismissKeyboard = false
                // Still try to proceed with the action
                shouldTriggerNextButton = true
            }
        }
    }

    // Handle next action after keyboard is dismissed
    LaunchedEffect(shouldTriggerNextButton) {
        if (isActive && shouldTriggerNextButton) {
            try {
                Log.d("ServerConnectionStep", "Triggering next action after hostname")
                shouldTriggerNextButton = false
                onNext()
            } catch (e: Exception) {
                Log.e("ServerConnectionStep", "Error triggering next action: ${e.message}")
                shouldTriggerNextButton = false
            }
        }
    }
}

@Composable
fun CloudflareConfigStep(
    clientId: String,
    clientSecret: String,
    onClientIdChange: (String) -> Unit,
    onClientSecretChange: (String) -> Unit,
    errorMessage: String? = null,
    successMessage: String? = null,
    onNext: () -> Unit
) {
    val clientIdFocusRequester = remember { FocusRequester() }
    val clientSecretFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var hasInteracted by remember { mutableStateOf(false) }

    ConfigStepLayout(
        title = stringResource(R.string.configScreen_cloudflareConfig),
        helpText = stringResource(R.string.configScreen_cloudflareHelp),
        errorMessage = errorMessage,
        successMessage = successMessage,
        onNext = onNext,
        nextButtonText = stringResource(R.string.configScreen_next)
    ) {
        CommonTextField(
            value = clientId,
            onValueChange = onClientIdChange,
            label = stringResource(R.string.configScreen_cloudflareClientId),
            modifier = Modifier.focusRequester(clientIdFocusRequester),
            keyboardActions = KeyboardActions(
                onDone = {
                    clientSecretFocusRequester.requestFocus()
                }
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        CommonTextField(
            value = clientSecret,
            onValueChange = onClientSecretChange,
            label = stringResource(R.string.configScreen_cloudflareClientSecret),
            isPassword = true,
            modifier = Modifier.focusRequester(clientSecretFocusRequester),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (clientId.isNotEmpty() && clientSecret.isNotEmpty()) {
                        onNext()
                    }
                }
            )
        )
    }

    // Only request initial focus if we haven't interacted with the form yet
    LaunchedEffect(hasInteracted) {
        if (!hasInteracted && errorMessage == null && successMessage == null) {
            Log.d("CloudflareConfigStep", "Requesting focus client ID")
            clientIdFocusRequester.requestFocus()
            hasInteracted = true
        }
    }
}
