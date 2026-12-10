package ca.devmesh.seerrtv.ui

import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.data.SeerrApiService
import ca.devmesh.seerrtv.model.AuthType
import ca.devmesh.seerrtv.util.CommonUtil
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import io.ktor.client.plugins.*

// Building blocks shared by the config screens: step layout, buttons, text fields, validation
// messages and the sign-in success modal.

@Composable
internal fun ConfigStepLayout(
    modifier: Modifier = Modifier,
    title: String,
    helpText: String? = null,
    centerHelpText: Boolean = false,
    errorMessage: String? = null,
    successMessage: String? = null,
    onNext: (() -> Unit)? = null,
    nextButtonText: String? = null,
    nextButtonEnabled: Boolean = true,
    nextButtonFocusRequester: FocusRequester? = null,
    nextButtonFocused: Boolean = false,
    nextButtonControlledExternally: Boolean = false,
    isTitleFocusable: Boolean = false,
    titleFocusRequester: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var internalNextButtonFocused by remember { mutableStateOf(false) }
    val nextButtonFocusedState = nextButtonFocused || internalNextButtonFocused
    val defaultButtonFocusRequester = remember { FocusRequester() }
    val buttonFocusRequester = nextButtonFocusRequester ?: defaultButtonFocusRequester
    val defaultTitleFocusRequester = remember { FocusRequester() }
    val actualTitleFocusRequester = titleFocusRequester ?: defaultTitleFocusRequester
    val focusManager = LocalFocusManager.current

    // Handle focus changes when success message or error message appears
    LaunchedEffect(successMessage, errorMessage) {
        if (successMessage != null || errorMessage != null) {
            // Clear focus to dismiss keyboard
            focusManager.clearFocus()
            
            // If there's an error and we have a next button, focus it
            if (errorMessage != null && onNext != null) {
                try {
                    Log.d("ConfigScreen:ConfigStepLayout", "Error message shown, focusing button")
                    delay(100.milliseconds) // Small delay to ensure UI is ready
                    buttonFocusRequester.requestFocus()
                } catch (e: Exception) {
                    Log.e("ConfigScreen:ConfigStepLayout", "Error focusing button: ${e.message}")
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = Color(0xFFBB86FC),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .run {
                        if (isTitleFocusable) {
                            this.focusRequester(actualTitleFocusRequester).focusable()
                        } else {
                            this
                        }
                    }
            )
            if (helpText != null) {
                Text(
                    text = helpText,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = if (centerHelpText) TextAlign.Center else TextAlign.Start,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp)
                )
            }
            content()
            Spacer(modifier = Modifier.height(16.dp))
            ValidationMessages(errorMessage, successMessage)
            if (onNext != null && nextButtonText != null && successMessage == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CustomButton(
                        onClick = {
                            if (!nextButtonControlledExternally) {
                                Log.d("ConfigScreen:ConfigStepLayout", "Next button clicked")
                                onNext()
                            }
                        },
                        enabled = nextButtonEnabled,
                        isFocused = nextButtonFocusedState,
                        modifier = Modifier
                            .then(
                                if (nextButtonControlledExternally) {
                                    Modifier // No focus management when externally controlled
                                } else {
                                    Modifier
                                        .focusRequester(buttonFocusRequester)
                                        .onFocusChanged { 
                                            if (!nextButtonFocused) {
                                                // Only update internal state if not externally controlled
                                                internalNextButtonFocused = it.isFocused
                                            }
                                            if (!it.isFocused) {
                                                // Don't clear focus when losing focus, let the button handle it
                                                return@onFocusChanged
                                            }
                                        }
                                        .focusable()
                                }
                            )
                    ) {
                        Text(
                            text = nextButtonText,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CustomButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isFocused: Boolean = false,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    // Use Box with explicit key handling for more reliable TV navigation
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(
                width = if (isFocused) 2.dp else 0.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(18.dp)
            )
            .background(
                color = if (isFocused) Color(0xFFBB86FC) else Color(0xFF6200EE),
                shape = RoundedCornerShape(16.dp)
            )
            .width(300.dp)
            .height(48.dp)
            // Handle key events directly for more reliable TV remote input
            .onKeyEvent { keyEvent ->
                if ((keyEvent.key == Key.Enter || keyEvent.key == Key.DirectionCenter) && 
                    keyEvent.type == KeyEventType.KeyDown && 
                    enabled && 
                    isFocused) {
                    Log.d("CustomButton", "Button activated via key ${keyEvent.key}")
                    onClick()
                    true
                } else {
                    false
                }
            }
            // Also add clickable for touch support
            .clickable(
                enabled = enabled && isFocused,
                interactionSource = remember { MutableInteractionSource() },
                indication = null // Material3 handles ripple automatically
            ) {
                Log.d("CustomButton", "Button clicked via clickable")
                onClick()
            }
            .focusable(enabled),
        contentAlignment = Alignment.Center
    ) {
        ProvideTextStyle(
            value = MaterialTheme.typography.bodyLarge.copy(
                textAlign = TextAlign.Center
            )
        ) {
            content()
        }
    }
}

// Common composables and utilities
@Composable
internal fun CommonTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isPassword: Boolean = false,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions: KeyboardActions? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    
    // Create default keyboard actions that clear focus on Done if none provided
    val actualKeyboardActions = keyboardActions ?: KeyboardActions(
        onDone = {
            focusManager.clearFocus()
        }
    )
    
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, color = Color.White) },
        visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = if (isError) Color.Red else Color(0xFFBB86FC),
            unfocusedBorderColor = if (isError) Color.Red.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.7f),
            focusedLabelColor = if (isError) Color.Red else Color(0xFFBB86FC),
            unfocusedLabelColor = if (isError) Color.Red.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.7f)
        ),
        keyboardOptions = keyboardOptions,
        keyboardActions = actualKeyboardActions,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (isFocused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
    )
}

@Composable
private fun ValidationMessages(
    errorMessage: String?,
    successMessage: String?,
    modifier: Modifier = Modifier
) {
    if (errorMessage != null || successMessage != null) {
        Box(
            modifier = modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = errorMessage ?: successMessage ?: "",
                color = if (errorMessage != null) Color(0xFFF44336) else Color(0xFF00C853),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 16.dp)
            )
        }
    }
}

@Composable
internal fun LoginSuccessModal(
    context: Context,
    userInfo: SeerrApiService.UserInfo,
    onDismiss: () -> Unit
) {
    var okButtonFocused by remember { mutableStateOf(true) }
    val permissions = remember(userInfo.permissions) {
        CommonUtil.getPermissionsList(userInfo.permissions)
    }
    val okButtonfocusRequester = remember { FocusRequester() }
    var isDismissing by remember { mutableStateOf(false) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(1f)
            .background(Color(0x88000000))
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .fillMaxHeight(0.8f),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF1F2937)
        ) {
            Column(
                modifier = Modifier
                    .padding(32.dp)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.configScreen_loginSuccess),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color(0xFFBB86FC),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    InfoRow(
                        label = stringResource(R.string.configScreen_displayName),
                        value = userInfo.displayName
                    )

                    InfoRow(
                        label = stringResource(R.string.settingsMenu_hostname),
                        value = SharedPreferencesUtil.getApiUrl(context) ?: ""
                    )

                    InfoRow(
                        label = stringResource(R.string.settingsMenu_serverType),
                        value = SharedPreferencesUtil.getServerType(context)
                    )

                    InfoRow(
                        label = stringResource(R.string.settingsMenu_authType),
                        value = when (SharedPreferencesUtil.getConfig(context)?.authType) {
                            AuthType.ApiKey.type -> stringResource(R.string.common_apiKey)
                            AuthType.LocalUser.type -> stringResource(R.string.configScreen_authTypeLocalUser)
                            AuthType.Jellyfin.type -> stringResource(R.string.configScreen_authTypeJellyfin)
                            AuthType.Emby.type -> stringResource(R.string.configScreen_authTypeEmby)
                            AuthType.Plex.type -> stringResource(R.string.configScreen_authTypePlex)
                            else -> ""
                        }
                    )

                    if (permissions.isNotEmpty()) {
                        InfoRow(
                            label = stringResource(R.string.configScreen_permissions),
                            value = permissions.joinToString(", ")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    CustomButton(
                        onClick = {
                            if (!isDismissing) {
                                Log.d("LoginSuccessModal", "Button clicked")
                                isDismissing = true
                                onDismiss()
                            }
                        },
                        isFocused = okButtonFocused && !isDismissing,
                        modifier = Modifier
                            .focusRequester(okButtonfocusRequester)
                            .onFocusChanged { state -> 
                                if (!isDismissing) {
                                    Log.d("LoginSuccessModal", "Focus changed: isFocused=${state.isFocused}")
                                    okButtonFocused = state.isFocused 
                                }
                            }
                    ) {
                        Text(
                            text = stringResource(R.string.mediaDetails_ok),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    // Request focus only once when the modal first appears
    LaunchedEffect(Unit) {
        if (!hasRequestedInitialFocus && !isDismissing) {
            Log.d("LoginSuccessModal", "Initial composition started")
            delay(100.milliseconds)
            Log.d("LoginSuccessModal", "Composition ready")
            Log.d("LoginSuccessModal", "Requesting focus")
            okButtonfocusRequester.requestFocus()
            hasRequestedInitialFocus = true
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Label column (left)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = Color(0xFFBB86FC),
            modifier = Modifier.weight(0.4f)
        )
        
        // Value column (right)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            modifier = Modifier.weight(0.6f)
        )
    }
}

internal fun cleanInput(input: String, type: String): String {
    return when (type) {
        "hostname" -> SharedPreferencesUtil.normalizeHostname(input, stripPort = false)
        "jellyfinHostname" -> SharedPreferencesUtil.normalizeHostname(input, stripPort = true)
        "port" -> input.filter { it.isDigit() }
        "username", "password" -> input.trim()
        else -> input.trim()
    }
}
