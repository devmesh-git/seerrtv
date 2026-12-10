package ca.devmesh.seerrtv.ui

import android.content.Context
import android.util.Log
import androidx.compose.foundation.focusable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.data.SeerrApiService.ApiValidationResult
import ca.devmesh.seerrtv.data.SeerrApiService.SeerrConfig
import ca.devmesh.seerrtv.model.AuthType
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.viewmodel.ConfigViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import io.ktor.client.plugins.*

// Config wizard: Plex sign-in step (PIN flow and token polling).

@Composable
fun PlexConfigStep(
    context: Context,
    protocol: String,
    hostname: String,
    enableCloudflare: Boolean,
    cloudflareClientId: String,
    cloudflareClientSecret: String,
    errorMessage: String? = null,
    successMessage: String? = null,
    onError: (String) -> Unit,
    onSuccess: () -> Unit,
    onCancel: () -> Unit,
    viewModel: ConfigViewModel
) {
    var cancelButtonFocused by remember { mutableStateOf(false) }
    var isPolling by remember { mutableStateOf(false) }
    var localPlexPin by remember { mutableStateOf("") }
    var showWaitingForAuth by remember { mutableStateOf(false) }
    var isActive by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val cancelButtonFocusRequester = remember { FocusRequester() }

    // Reset state when entering the screen
    LaunchedEffect(Unit) {
        Log.d("ConfigScreen", "Starting Plex config setup")
        // Reset all state variables
        isActive = true
        isPolling = false
        localPlexPin = ""
        showWaitingForAuth = false
        errorMessage?.let { onError("") } // Clear any previous error
        
        try {
            isPolling = true
            val plexClientId = SharedPreferencesUtil.getOrGeneratePlexClientId(context)
            
            Log.d("ConfigScreen", "Requesting Plex PIN...")
            try {
                val setupResponse = viewModel.requestPlexPin(plexClientId)
                if (!isActive) {
                    Log.d("ConfigScreen", "Setup cancelled, stopping PIN setup")
                    return@LaunchedEffect
                }
                localPlexPin = setupResponse.code
                val plexPinId = setupResponse.id
                Log.d("ConfigScreen", "Received Plex PIN: $localPlexPin")

                if (!isActive) {
                    Log.d("ConfigScreen", "Setup cancelled, stopping before polling")
                    return@LaunchedEffect
                }

                startPollingForToken(
                    plexPinId = plexPinId,
                    plexClientId = plexClientId,
                    viewModel = viewModel,
                    isActive = { isActive },
                    onSuccess = { token ->
                        if (!isActive) return@startPollingForToken
                        scope.launch {
                            Log.d("ConfigScreen", "Got Plex token, authenticating with server")
                            authenticateWithServer(
                                token = token,
                                protocol = protocol,
                                hostname = hostname,
                                enableCloudflare = enableCloudflare,
                                cloudflareClientId = cloudflareClientId,
                                cloudflareClientSecret = cloudflareClientSecret,
                                plexClientId = plexClientId,
                                viewModel = viewModel,
                                onSuccess = {
                                    if (!isActive) return@authenticateWithServer
                                    Log.d("ConfigScreen", "Server authentication successful")
                                    isPolling = false
                                    showWaitingForAuth = false
                                    scope.launch {
                                        onSuccess()
                                    }
                                },
                                onError = { message ->
                                    if (!isActive) return@authenticateWithServer
                                    Log.e("ConfigScreen", "Server authentication failed: $message")
                                    isPolling = false
                                    showWaitingForAuth = false
                                    onError(message)
                                }
                            )
                        }
                    },
                    onError = { message ->
                        if (!isActive) return@startPollingForToken
                        Log.e("ConfigScreen", "Plex token polling failed: $message")
                        isPolling = false
                        showWaitingForAuth = false
                        onError(message)
                    }
                )
            } catch (e: Exception) {
                if (!isActive) return@LaunchedEffect
                Log.e("ConfigScreen", "Failed to get Plex PIN", e)
                isPolling = false
                showWaitingForAuth = false
                onError("Failed to get Plex PIN: ${e.message}")
            }
        } catch (e: Exception) {
            if (!isActive) return@LaunchedEffect
            Log.e("ConfigScreen", "Error starting Plex auth", e)
            isPolling = false
            showWaitingForAuth = false
            onError("Error starting Plex auth: ${e.message}")
        }
    }

    // Update showWaitingForAuth based on PIN and polling state
    LaunchedEffect(localPlexPin, isPolling, isActive) {
        showWaitingForAuth = localPlexPin.isNotEmpty() && isPolling && isActive
        Log.d("ConfigScreen", "Updated waiting state: showWaitingForAuth=$showWaitingForAuth (pin=${localPlexPin.isNotEmpty()}, polling=$isPolling, active=$isActive)")
    }

    // Clean up polling when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            Log.d("ConfigScreen", "Cleaning up Plex config step")
            isActive = false
            isPolling = false
            showWaitingForAuth = false
            localPlexPin = ""
            errorMessage?.let { onError("") } // Clear any error messages
        }
    }

    ConfigStepLayout(
        title = stringResource(R.string.configScreen_plexTitle),
        helpText = stringResource(R.string.configScreen_plexHelp),
        errorMessage = errorMessage,
        successMessage = successMessage
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Instructions are always shown
            Text(
                text = stringResource(R.string.configScreen_plexInstructions),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            // Show either "Getting PIN" state or PIN with instructions
            if (localPlexPin.isEmpty()) {
                // Still waiting for PIN
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = stringResource(R.string.configScreen_plexGettingPin),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )
                }
            } else {
                // PIN received - show PIN and link
                Text(
                    text = stringResource(R.string.configScreen_plexPinCode),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                
                Text(
                    text = localPlexPin,
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color(0xFFBB86FC),
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                )
                
                Text(
                    text = stringResource(R.string.configScreen_plexVisitLink),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )
                
                Text(
                    text = "https://plex.tv/link",
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    ),
                    color = Color(0xFF3370FF)
                )
                Spacer(modifier = Modifier.height(8.dp))
                
                // Only show waiting message if we're still polling and haven't received success/error
                if (showWaitingForAuth && errorMessage == null && successMessage == null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = stringResource(R.string.configScreen_waitingAuth),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(8.dp))
            
            // Always show cancel button
            CustomButton(
                onClick = {
                    Log.d("ConfigScreen", "Cancel button clicked")
                    isActive = false
                    isPolling = false
                    showWaitingForAuth = false
                    localPlexPin = ""
                    errorMessage?.let { onError("") }
                    onCancel()
                },
                isFocused = cancelButtonFocused,
                modifier = Modifier
                    .focusRequester(cancelButtonFocusRequester)
                    .onFocusChanged { cancelButtonFocused = it.isFocused }
                    .focusable()
            ) {
                Text(
                    text = stringResource(R.string.common_cancel),
                    color = Color.White
                )
            }
        }
    }

    // Set initial focus to cancel button
    LaunchedEffect(Unit) {
        delay(100.milliseconds) // Small delay to ensure button is ready
        cancelButtonFocusRequester.requestFocus()
    }
}

private suspend fun startPollingForToken(
    plexPinId: String,
    plexClientId: String,
    viewModel: ConfigViewModel,
    isActive: () -> Boolean,
    onSuccess: (String) -> Unit,
    onError: (String) -> Unit
) {
    val startTime = System.currentTimeMillis()
    val timeoutMillis = 5 * 60 * 1000 // 5 minutes timeout
    var attempts = 0
    var isPolling = true
    
    while (isPolling && System.currentTimeMillis() - startTime < timeoutMillis && isActive()) {
        attempts++
        try {
            Log.d("ConfigScreen", "Checking Plex auth status (attempt $attempts)...")
            val plexAuthResponse = viewModel.checkPlexPinAuth(plexPinId, plexClientId)
            val token = plexAuthResponse.authToken

            // Check to see if we have a valid token
            // The token must be non-null and non-empty.. it has to be at more than 1 character
            Log.d("ConfigScreen", "Valid auth token received on attempt $attempts")
            isPolling = false
            onSuccess(token)
        } catch (e: Exception) {
            Log.w("ConfigScreen", "Error during polling (attempt $attempts): ${e.message}")
            if (e.message?.contains("Waiting for user authentication") == true) {
                Log.d("ConfigScreen", "Still waiting for user authentication...")
                delay(5000.milliseconds) // Wait 5 seconds before retrying
            } else {
                isPolling = false
                onError("Failed to check auth status: ${e.message}")
            }
        }
    }
    
    // If we're still polling when we exit the loop, we hit the timeout
    if (isPolling && isActive()) {
        onError("Plex authentication timed out after $attempts attempts. Please try again.")
    }
}

private suspend fun authenticateWithServer(
    token: String,
    protocol: String,
    hostname: String,
    enableCloudflare: Boolean,
    cloudflareClientId: String,
    cloudflareClientSecret: String,
    plexClientId: String,
    viewModel: ConfigViewModel,
    onSuccess: () -> Unit,
    onError: (String) -> Unit
) {
    try {
        // Create config with Plex auth
        val config = SeerrConfig(
            protocol = protocol,
            hostname = hostname,
            cloudflareEnabled = enableCloudflare,
            cfClientId = cloudflareClientId,
            cfClientSecret = cloudflareClientSecret,
            authType = AuthType.Plex.type,
            apiKey = "",
            username = "",
            password = "",
            plexClientId = plexClientId,
            plexAuthToken = token,
            isSubmitted = true,
            createdAt = ""
        )

        // Validate and save config with Plex auth token
        Log.d("ConfigScreen", "Authenticating with server using Plex token...")
        when (val validationResult = viewModel.validateAndSaveConfig(config, useBrowserValidation = false)) {
            is ApiValidationResult.Success -> {
                onSuccess()
            }
            is ApiValidationResult.Error -> {
                onError(validationResult.message)
            }
            is ApiValidationResult.CloudflareRequired -> {
                onError("Cloudflare authentication required")
            }
        }
    } catch (e: Exception) {
        Log.e("ConfigScreen", "Error authenticating with server", e)
        onError("Error authenticating with server: ${e.message}")
    }
}
