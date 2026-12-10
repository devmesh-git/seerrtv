package ca.devmesh.seerrtv.ui

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.compose.foundation.Image
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.data.SeerrApiService.ApiValidationResult
import ca.devmesh.seerrtv.data.SeerrApiService.SeerrConfig
import ca.devmesh.seerrtv.data.SeerrApiService.SetupIdResponse
import ca.devmesh.seerrtv.data.ServerCertificateTrust
import ca.devmesh.seerrtv.ui.components.AppLogo
import ca.devmesh.seerrtv.ui.components.UntrustedCertificateDialog
import ca.devmesh.seerrtv.viewmodel.ConfigViewModel
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import io.ktor.client.plugins.*
import ca.devmesh.seerrtv.BuildConfig

// Choosing between browser-based and on-TV setup, and the browser-based setup screen.

@Composable
fun ConfigSelectionScreen(
    onMethodSelected: (ConfigMethod) -> Unit
) {
    var browserButtonFocused by remember { mutableStateOf(false) }
    var manualButtonFocused by remember { mutableStateOf(false) }
    val browserFocusRequester = remember { FocusRequester() }
    var isReadyForInteraction by remember { mutableStateOf(false) }
    var focusRequestAttempted by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        ConfigStepLayout(
            title = stringResource(R.string.configScreen_selectConfigurationMethod),
            modifier = Modifier.padding(32.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(16.dp))
                AppLogo(
                    imageHeight = 150,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                Spacer(modifier = Modifier.height(32.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CustomButton(
                        onClick = { 
                            if (isReadyForInteraction) {
                                onMethodSelected(ConfigMethod.BROWSER)
                            }
                        },
                        isFocused = browserButtonFocused,
                        modifier = Modifier
                            .focusRequester(browserFocusRequester)
                            .onFocusChanged { 
                                browserButtonFocused = it.isFocused
                                // Once we receive focus, enable interactions
                                if (it.isFocused && !isReadyForInteraction) {
                                    isReadyForInteraction = true
                                    Log.d("ConfigSelectionScreen", "Focus received, ready for interaction")
                                }
                            }
                    ) {
                        Text(
                            text = stringResource(R.string.configScreen_browserBasedConfiguration),
                            color = Color.White
                        )
                    }

                    CustomButton(
                        onClick = { 
                            if (isReadyForInteraction) {
                                onMethodSelected(ConfigMethod.MANUAL)
                            }
                        },
                        isFocused = manualButtonFocused,
                        modifier = Modifier.onFocusChanged { manualButtonFocused = it.isFocused }
                    ) {
                        Text(
                            text = stringResource(R.string.configScreen_manualConfiguration),
                            color = Color.White
                        )
                    }
                }
            }
        }
    }

    // Request focus once the composable is fully composed and ready
    LaunchedEffect(Unit) {
        if (!focusRequestAttempted) {
            // Wait for the next frame to ensure composition and layout are complete
            withFrameMillis { }
            try {
                Log.d("ConfigSelectionScreen", "Composition and layout complete, requesting focus")
                browserFocusRequester.requestFocus()
                focusRequestAttempted = true
            } catch (e: IllegalStateException) {
                Log.w("ConfigSelectionScreen", "Focus request failed: ${e.message}")
                // If focus request fails, try again after a short delay
                delay(50.milliseconds)
                try {
                    browserFocusRequester.requestFocus()
                    focusRequestAttempted = true
                } catch (e2: Exception) {
                    Log.e("ConfigSelectionScreen", "Focus request retry failed: ${e2.message}")
                }
            }
        }
    }
}

@Composable
fun BrowserConfigScreen(
    context: Context,
    onConfigComplete: () -> Unit,
    viewModel: ConfigViewModel,
    onBackToSelection: () -> Unit,
) {
    var qrCodeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var formUrl by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isPolling by remember { mutableStateOf(false) }
    var showLoginSuccessModal by remember { mutableStateOf(false) }
    var hasCompletedConfig by remember { mutableStateOf(false) }
    // A submitted config whose server certificate the user is being asked to trust.
    var untrustedCertificate by remember { mutableStateOf<ServerCertificateTrust.Untrusted?>(null) }
    var configAwaitingTrust by remember { mutableStateOf<SeerrConfig?>(null) }
    val scope = rememberCoroutineScope()
    
    // Get string resources at composition time
    val successString = stringResource(R.string.configScreen_configSuccess)

    // Function to start polling
    fun startPolling(setupId: String) {
        isPolling = true
        errorMessage = null
        scope.launch {
            while (isPolling) {
                delay(5000.milliseconds) // Poll every 5 seconds
                when (val configResult = viewModel.apiService.getBrowserConfig(setupId)) {
                    is ApiResult.Success<SeerrConfig> -> {
                        val config = configResult.data
                        if (config.isSubmitted) {
                            // create a new config object and override the auth_type of "username" to "localUser"
                            val newConfig = config.copy(authType = if (config.authType == "username") "localUser" else config.authType)
                            when (val validationResult = viewModel.validateAndSaveConfig(newConfig, useBrowserValidation = true)) {
                                is ApiValidationResult.Success -> {
                                    Log.d("BrowserConfigScreen", "Configuration saved successfully")
                                    successMessage = successString
                                    isPolling = false
                                    hasCompletedConfig = true
                                    break
                                }
                                is ApiValidationResult.Error -> {
                                    Log.e("BrowserConfigScreen", "Validation failed: ${validationResult.message}")
                                    val certificate = validationResult.untrustedCertificate
                                    if (certificate != null) {
                                        untrustedCertificate = certificate
                                        configAwaitingTrust = newConfig
                                    } else {
                                        errorMessage = validationResult.message
                                    }
                                    isPolling = false
                                    break
                                }
                                is ApiValidationResult.CloudflareRequired -> {
                                    Log.e("BrowserConfigScreen", "Cloudflare authentication required: ${validationResult.message}")
                                    errorMessage = validationResult.message
                                    isPolling = false
                                    break
                                }
                            }
                        }
                    }
                    is ApiResult.Error -> {
                        if (configResult.exception !is ClientRequestException) {
                            errorMessage = context.getString(R.string.configScreen_connectionFailed)
                            isPolling = false
                            break
                        }
                    }
                    is ApiResult.Loading -> { /* Continue polling */ }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            when (val result = viewModel.apiService.getSetupId()) {
                is ApiResult.Success<SetupIdResponse> -> {
                    formUrl = "${BuildConfig.BROWSER_CONFIG_BASE_URL}/${result.data.id}"
                    qrCodeBitmap = generateQRCode(formUrl, 500, 500)
                    isLoading = false
                    startPolling(result.data.id)
                }
                is ApiResult.Error -> {
                    Log.e("BrowserConfigScreen", "Setup ID Error: ${result.exception.message}")
                    errorMessage = when {
                        result.exception.message?.contains("timeout", ignoreCase = true) == true -> 
                            context.getString(R.string.configScreen_connectionTimeout)
                        result.exception is ClientRequestException -> 
                            context.getString(R.string.configScreen_serverError) + " ${result.exception.response.status}"
                        result.exception is ServerResponseException -> 
                            context.getString(R.string.configScreen_serverError) + " ${result.exception.response.status}"
                        else -> context.getString(R.string.configScreen_configServiceUnavailable)
                    }
                    isLoading = false
                }
                is ApiResult.Loading -> { /* Keep loading state */ }
            }
        } catch (e: Exception) {
            Log.e("BrowserConfigScreen", "Setup Error: ${e.message}")
            errorMessage = e.message ?: context.getString(R.string.configScreen_unknownError)
            isLoading = false
        }
    }

    // Show login success modal if config is complete and we haven't shown it yet
    LaunchedEffect(hasCompletedConfig) {
        if (hasCompletedConfig) {
            viewModel.apiService.getCurrentUserInfo()?.let { userInfo ->
                showLoginSuccessModal = true
            }
        }
    }

    // Clean up polling when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            isPolling = false
        }
    }

    ConfigStepLayout(
        title = stringResource(R.string.configScreen_browserBasedConfiguration),
        errorMessage = errorMessage,
        successMessage = successMessage,
        onNext = if (errorMessage != null) ({ onBackToSelection() }) else null,
        nextButtonText = if (errorMessage != null) stringResource(R.string.common_cancel) else null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.configScreen_connecting),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    CircularProgressIndicator(color = Color.White)
                }
            } else if (qrCodeBitmap != null && formUrl.isNotEmpty() && errorMessage == null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    Text(
                        text = stringResource(R.string.configScreen_configInstructions),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    
                    Image(
                        bitmap = qrCodeBitmap!!.asImageBitmap(),
                        contentDescription = stringResource(R.string.configScreen_qrCode),
                        modifier = Modifier.size(200.dp)
                    )
                    
                    Text(
                        text = stringResource(R.string.configScreen_orVisit),
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    
                    Text(
                        text = formUrl,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                        ),
                        color = Color(0xFF3370FF),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (isPolling && !showLoginSuccessModal) {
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
            }
        }
    }

    UntrustedCertificateDialog(
        untrusted = untrustedCertificate,
        onTrust = { certificate ->
            ServerCertificateTrust.trust(context, certificate)
            val pendingConfig = configAwaitingTrust
            untrustedCertificate = null
            configAwaitingTrust = null
            if (pendingConfig != null) scope.launch {
                when (val result = viewModel.validateAndSaveConfig(pendingConfig, useBrowserValidation = true)) {
                    is ApiValidationResult.Success -> {
                        successMessage = successString
                        hasCompletedConfig = true
                    }
                    is ApiValidationResult.Error -> errorMessage = result.message
                    is ApiValidationResult.CloudflareRequired -> errorMessage = result.message
                }
            }
        },
        onCancel = {
            untrustedCertificate = null
            configAwaitingTrust = null
            errorMessage = context.getString(R.string.certificate_notTrusted)
        }
    )

    // Show login success modal if needed
    if (showLoginSuccessModal && hasCompletedConfig) {
        viewModel.apiService.getCurrentUserInfo()?.let { userInfo ->
            LoginSuccessModal(
                context = context,
                userInfo = userInfo,
                onDismiss = {
                    showLoginSuccessModal = false
                    hasCompletedConfig = false
                    onConfigComplete()
                    // Navigation is now handled by MainActivity
                }
            )
        }
    }
}
