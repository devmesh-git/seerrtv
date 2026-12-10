package ca.devmesh.seerrtv.ui

import android.util.Log
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.data.SeerrApiService.ServerType
import ca.devmesh.seerrtv.model.AuthType
import ca.devmesh.seerrtv.viewmodel.ConfigViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import io.ktor.client.plugins.*

// Config wizard: choosing the sign-in method, and the API key, local user and Jellyfin/Emby steps.

@Composable
fun AuthMethodStep(
    onMethodSelected: (AuthType) -> Unit,
    viewModel: ConfigViewModel
) {
    var apiKeyButtonFocused by remember { mutableStateOf(false) }
    var localUserButtonFocused by remember { mutableStateOf(false) }
    var jellyfinButtonFocused by remember { mutableStateOf(false) }
    var embyButtonFocused by remember { mutableStateOf(false) }
    var plexButtonFocused by remember { mutableStateOf(false) }
    val userCredFocusRequester = remember { FocusRequester() }
    var serverType by remember { mutableStateOf(ServerType.UNKNOWN) }
    var hasRequestedInitialFocus by remember { mutableStateOf(false) }

    // Track composition readiness using derivedStateOf
    val isCompositionReady by remember {
        derivedStateOf {
            // We consider the composition ready when:
            // 1. Server type is known (not UNKNOWN)
            // 2. We haven't requested focus yet
            // 3. The focus requester is attached to the composition
            serverType != ServerType.UNKNOWN && !hasRequestedInitialFocus
        }
    }

    // Update server type when the composable is first created
    LaunchedEffect(Unit) {
        serverType = viewModel.apiService.getServerType()
    }

    // Request focus when composition is ready
    LaunchedEffect(isCompositionReady) {
        if (isCompositionReady) {
            try {
                Log.d("AuthMethodStep", "Requesting focus local user button")
                userCredFocusRequester.requestFocus()
                hasRequestedInitialFocus = true
            } catch (e: Exception) {
                Log.e("AuthMethodStep", "Failed to request focus: ${e.message}")
            }
        }
    }

    ConfigStepLayout(
        title = stringResource(R.string.configScreen_authMethod),
        helpText = stringResource(R.string.configScreen_authMethodHelp),
        centerHelpText = true
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                
                // Local User button (first)
                CustomButton(
                    onClick = { onMethodSelected(AuthType.LocalUser) },
                    isFocused = localUserButtonFocused,
                    modifier = Modifier
                        .focusRequester(userCredFocusRequester)
                        .onFocusChanged { localUserButtonFocused = it.isFocused }
                ) {
                    Text(
                        text = stringResource(R.string.configScreen_authTypeLocalUser),
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Plex button (available for both Overseerr and Jellyseerr)
                CustomButton(
                    onClick = { onMethodSelected(AuthType.Plex) },
                    isFocused = plexButtonFocused,
                    modifier = Modifier.onFocusChanged { plexButtonFocused = it.isFocused }
                ) {
                    Text(
                        text = stringResource(R.string.configScreen_authTypePlex),
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Media server buttons (only show for Jellyseerr and Seerr)
                if (serverType == ServerType.JELLYSEERR || serverType == ServerType.SEERR) {
                    CustomButton(
                        onClick = { onMethodSelected(AuthType.Jellyfin) },
                        isFocused = jellyfinButtonFocused,
                        modifier = Modifier.onFocusChanged { jellyfinButtonFocused = it.isFocused }
                    ) {
                        Text(
                            text = stringResource(R.string.configScreen_authTypeJellyfin),
                            color = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    CustomButton(
                        onClick = { onMethodSelected(AuthType.Emby) },
                        isFocused = embyButtonFocused,
                        modifier = Modifier.onFocusChanged { embyButtonFocused = it.isFocused }
                    ) {
                        Text(
                            text = stringResource(R.string.configScreen_authTypeEmby),
                            color = Color.White
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                // API Key button (last)
                CustomButton(
                    onClick = { onMethodSelected(AuthType.ApiKey) },
                    isFocused = apiKeyButtonFocused,
                    modifier = Modifier.onFocusChanged { apiKeyButtonFocused = it.isFocused }
                ) {
                    Text(
                        text = stringResource(R.string.common_apiKey),
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ApiKeyConfigStep(
    apiKey: String,
    onApiKeyChange: (String) -> Unit,
    errorMessage: String? = null,
    successMessage: String? = null,
    onNext: () -> Unit
) {
    val apiKeyFocusRequester = remember { FocusRequester() }
    val nextButtonFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var hasInteracted by remember { mutableStateOf(false) }

    ConfigStepLayout(
        title = stringResource(R.string.common_apiKey),
        helpText = stringResource(R.string.configScreen_apiKeyHelp),
        errorMessage = errorMessage,
        successMessage = successMessage,
        onNext = onNext,
        nextButtonText = stringResource(R.string.configScreen_testAndSave),
        nextButtonFocusRequester = nextButtonFocusRequester
    ) {
        CommonTextField(
            value = apiKey,
            onValueChange = onApiKeyChange,
            label = stringResource(R.string.common_apiKey),
            isPassword = true,
            modifier = Modifier.focusRequester(apiKeyFocusRequester),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (apiKey.isNotEmpty()) {
                        onNext()
                    }
                }
            )
        )
    }

    // Only request initial focus if we haven't interacted with the form yet
    LaunchedEffect(hasInteracted) {
        if (!hasInteracted && errorMessage == null && successMessage == null) {
            Log.d("ApiKeyConfigStep", "Requesting focus api key")
            apiKeyFocusRequester.requestFocus()
            hasInteracted = true
        }
    }

    // Request focus back to next button when error occurs
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            Log.d("ApiKeyConfigStep", "Error occurred, focusing next button")
            delay(100.milliseconds) // Small delay to ensure error message is shown
            nextButtonFocusRequester.requestFocus()
        }
    }
}

@Composable
fun LocalUserStep(
    username: String,
    password: String,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    errorMessage: String? = null,
    successMessage: String? = null,
    onNext: () -> Unit
) {
    val emailFocusRequester = remember { FocusRequester() }
    val passwordFocusRequester = remember { FocusRequester() }
    val nextButtonFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var hasInteracted by remember { mutableStateOf(false) }

    ConfigStepLayout(
        title = stringResource(R.string.configScreen_localUser),
        helpText = stringResource(R.string.configScreen_localUserHelp),
        errorMessage = errorMessage,
        successMessage = successMessage,
        onNext = onNext,
        nextButtonText = stringResource(R.string.configScreen_testAndSave),
        nextButtonFocusRequester = nextButtonFocusRequester
    ) {
        CommonTextField(
            value = username,
            onValueChange = { onUsernameChange(cleanInput(it, "username")) },
            label = stringResource(R.string.common_email),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(emailFocusRequester),
            keyboardActions = KeyboardActions(
                onDone = {
                    passwordFocusRequester.requestFocus()
                }
            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        CommonTextField(
            value = password,
            onValueChange = { onPasswordChange(cleanInput(it, "password")) },
            label = stringResource(R.string.configScreen_password),
            isPassword = true,
            modifier = Modifier
                .padding(bottom = 24.dp)
                .focusRequester(passwordFocusRequester),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (username.isNotEmpty() && password.isNotEmpty()) {
                        onNext()
                    }
                }
            )
        )
    }

    // Only request initial focus if we haven't interacted with the form yet
    LaunchedEffect(hasInteracted) {
        if (!hasInteracted && errorMessage == null && successMessage == null) {
            Log.d("LocalUserStep", "Requesting focus email")
            emailFocusRequester.requestFocus()
            hasInteracted = true
        }
    }

    // Request focus back to next button when error occurs
    LaunchedEffect(errorMessage) {
        if (errorMessage != null) {
            Log.d("LocalUserStep", "Error occurred, focusing next button")
            delay(100.milliseconds) // Small delay to ensure error message is shown
            nextButtonFocusRequester.requestFocus()
        }
    }
}

@Composable
fun JellyfinConfigStep(
    jellyfinHostname: String,
    jellyfinPort: Int,
    jellyfinUseSsl: Boolean,
    username: String,
    password: String,
    onHostnameChange: (String) -> Unit,
    onPortChange: (Int) -> Unit,
    onUseSslChange: (Boolean) -> Unit,
    onUsernameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    errorMessage: String? = null,
    successMessage: String? = null,
    onNext: () -> Unit,
    authType: AuthType = AuthType.Jellyfin
) {
    val scrollState = rememberScrollState()
    val sslFocusRequester = remember { FocusRequester() }
    val hostnameFocusRequester = remember { FocusRequester() }
    val portFocusRequester = remember { FocusRequester() }
    val usernameFocusRequester = remember { FocusRequester() }
    val passwordFocusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var hasInteracted by remember { mutableStateOf(false) }
    var sslSwitchFocused by remember { mutableStateOf(false) }
    var portText by remember(jellyfinPort) { mutableStateOf(jellyfinPort.toString()) }
    var isValidPort by remember { mutableStateOf(true) }

    ConfigStepLayout(
        title = if (authType == AuthType.Emby) 
            stringResource(R.string.configScreen_embyConfig)
        else 
            stringResource(R.string.configScreen_jellyfinConfig),
        helpText = if (authType == AuthType.Emby) 
            stringResource(R.string.configScreen_embyHelp)
        else 
            stringResource(R.string.configScreen_jellyfinHelp),
        errorMessage = errorMessage,
        successMessage = successMessage,
        onNext = onNext,
        nextButtonText = stringResource(R.string.configScreen_testAndSave),
        nextButtonEnabled = (authType == AuthType.Emby || isValidPort) && portText.isNotEmpty(),
        modifier = Modifier.verticalScroll(scrollState)
    ) {
        // Only show these fields for Jellyfin
        if (authType == AuthType.Jellyfin) {
            // SSL Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
            ) {
                Text(
                    text = stringResource(R.string.configScreen_jellyfinUseSsl),
                    color = Color.White,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .focusRequester(sslFocusRequester)
                        .onFocusChanged { sslSwitchFocused = it.isFocused }
                        .border(
                            width = if (sslSwitchFocused) 2.dp else 0.dp,
                            color = if (sslSwitchFocused) Color.White else Color.Transparent,
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(2.dp)
                        .size(width = 52.dp, height = 32.dp)
                ) {
                    Switch(
                        checked = jellyfinUseSsl,
                        onCheckedChange = onUseSslChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFFBB86FC),
                            checkedTrackColor = Color(0xFF6200EE),
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color.Gray
                        ),
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Hostname and Port in a row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CommonTextField(
                    value = jellyfinHostname,
                    onValueChange = { onHostnameChange(cleanInput(it, "jellyfinHostname")) },
                    label = stringResource(R.string.configScreen_jellyfinHostname),
                    modifier = Modifier
                        .weight(0.7f)
                        .focusRequester(hostnameFocusRequester),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            portFocusRequester.requestFocus()
                        }
                    )
                )

                CommonTextField(
                    value = portText,
                    onValueChange = { newValue ->
                        val cleaned = cleanInput(newValue, "port")
                        portText = cleaned
                        if (cleaned.isEmpty()) {
                            isValidPort = false
                        } else {
                            cleaned.toIntOrNull()?.let { port ->
                                if (port in 1..65535) {
                                    isValidPort = true
                                    onPortChange(port)
                                } else {
                                    isValidPort = false
                                }
                            } ?: run {
                                isValidPort = false
                            }
                        }
                    },
                    label = stringResource(R.string.configScreen_jellyfinPort),
                    isError = !isValidPort,
                    modifier = Modifier
                        .weight(0.3f)
                        .focusRequester(portFocusRequester),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            usernameFocusRequester.requestFocus()
                        }
                    )
                )
            }
        }

        // Username field
        CommonTextField(
            value = username,
            onValueChange = { onUsernameChange(cleanInput(it, "username")) },
            label = stringResource(R.string.configScreen_username),
            modifier = Modifier
                .padding(bottom = 16.dp)
                .focusRequester(usernameFocusRequester),
            keyboardActions = KeyboardActions(
                onDone = {
                    passwordFocusRequester.requestFocus()
                }
            )
        )

        // Password field
        CommonTextField(
            value = password,
            onValueChange = { onPasswordChange(cleanInput(it, "password")) },
            label = stringResource(R.string.configScreen_password),
            isPassword = true,
            modifier = Modifier
                .padding(bottom = 24.dp)
                .focusRequester(passwordFocusRequester),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    if (username.isNotEmpty() && password.isNotEmpty() &&
                        (authType != AuthType.Jellyfin || (jellyfinHostname.isNotEmpty() && isValidPort))) {
                        onNext()
                    }
                }
            )
        )
    }

    // Set up initial focus
    LaunchedEffect(hasInteracted) {
        if (!hasInteracted && errorMessage == null && successMessage == null) {
            if (authType == AuthType.Jellyfin) {
                Log.d("JellyfinConfigStep", "Requesting focus ssl")
                sslFocusRequester.requestFocus()
            } else {
                usernameFocusRequester.requestFocus()
            }
            hasInteracted = true
        }
    }
}
