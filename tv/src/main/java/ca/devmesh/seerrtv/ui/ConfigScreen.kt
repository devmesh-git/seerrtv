package ca.devmesh.seerrtv.ui

import android.content.Context
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import ca.devmesh.seerrtv.data.SeerrApiService
import ca.devmesh.seerrtv.data.ServerCertificateTrust
import ca.devmesh.seerrtv.ui.components.UntrustedCertificateDialog
import ca.devmesh.seerrtv.data.SeerrApiService.ApiValidationResult
import ca.devmesh.seerrtv.data.SeerrApiService.SeerrConfig
import ca.devmesh.seerrtv.data.SeerrApiService.ServerType
import ca.devmesh.seerrtv.model.AuthType
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.ui.components.VersionNumber
import ca.devmesh.seerrtv.util.LanguageCatalog
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.viewmodel.ConfigViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.key.*
import io.ktor.client.plugins.*

enum class ConfigWizardStep {
    SERVER_CONNECTION,  // Protocol and hostname
    CLOUDFLARE_CONFIG, // Only shown if Cloudflare is detected
    AUTH_METHOD,       // Choose authentication method
    API_KEY_CONFIG,     // If API key is chosen
    LOCAL_USER_CONFIG,  // If LocalUser is chosen
    JELLYFIN_CONFIG,   // If Jellyfin or Emby is chosen
    PLEX              // If Plex is chosen
}

@Composable
fun ConfigScreen(
    navController: NavController,
    context: Context,
    onConfigComplete: () -> Unit,
    viewModel: ConfigViewModel = hiltViewModel()
) {
    val isPendingNewProfileCreation = SharedPreferencesUtil.isPendingNewProfileCreation(context)
    var configMethod by remember { mutableStateOf<ConfigMethod?>(null) }
    var showLanguageSelection by remember {
        mutableStateOf(
            isPendingNewProfileCreation || SharedPreferencesUtil.getAppLanguage(context) == null
        )
    }
    var showConfigSelection by remember {
        mutableStateOf(SharedPreferencesUtil.getAppLanguage(context) != null)
    }
    var currentWizardStep by remember { mutableStateOf(ConfigWizardStep.SERVER_CONNECTION) }
    var showLoginSuccessModal by remember { mutableStateOf(false) }
    var configCompleted by remember { mutableStateOf(false) }

    // Backup current config when entering the config screen (only once per entry)
    LaunchedEffect(Unit) {
        viewModel.backupCurrentConfig()
    }

    // Consolidated BackHandler for all navigation scenarios
    BackHandler(enabled = true) {
        when {
            // If login success modal is showing, don't allow back
            showLoginSuccessModal -> {
                // Do nothing
            }
            // If we're showing language selection, exit config
            showLanguageSelection -> {
                CoroutineScope(Dispatchers.Main).launch {
                    val restored = viewModel.restoreBackupConfig()
                    // If configuration wasn't completed and no backup was restored, clear it completely
                    if (!configCompleted && !restored) {
                        Log.d("ConfigScreen", "Configuration not completed, clearing partial config (no backup to restore)")
                        SharedPreferencesUtil.clearConfig(context)
                    }
                }
                navController.popBackStack()
            }
            // If we're in manual config wizard, handle wizard step navigation
            configMethod == ConfigMethod.MANUAL -> {
                when (currentWizardStep) {
                    ConfigWizardStep.SERVER_CONNECTION -> {
                        // At first step of wizard, go back to selection
                        CoroutineScope(Dispatchers.Main).launch {
                            viewModel.restoreBackupConfig()
                        }
                        showConfigSelection = true
                        configMethod = null
                    }
                    ConfigWizardStep.CLOUDFLARE_CONFIG -> {
                        currentWizardStep = ConfigWizardStep.SERVER_CONNECTION
                    }
                    ConfigWizardStep.AUTH_METHOD -> {
                        // Always go back to server connection from auth method
                        currentWizardStep = ConfigWizardStep.SERVER_CONNECTION
                    }
                    ConfigWizardStep.API_KEY_CONFIG, ConfigWizardStep.LOCAL_USER_CONFIG,
                    ConfigWizardStep.JELLYFIN_CONFIG, ConfigWizardStep.PLEX -> {
                        currentWizardStep = ConfigWizardStep.AUTH_METHOD
                    }
                }
            }
            // If we're in browser config, go back to selection
            configMethod == ConfigMethod.BROWSER -> {
                showConfigSelection = true
                configMethod = null
            }
            // If we're at config selection screen, go back to language selection
            showConfigSelection -> {
                showLanguageSelection = true
                showConfigSelection = false
            }
        }
    }

    // Update configCompleted state when login success is shown
    LaunchedEffect(showLoginSuccessModal) {
        if (showLoginSuccessModal) {
            configCompleted = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111827))
    ) {
        // Content area
        Box(modifier = Modifier.fillMaxSize()) {
            when {
                showLanguageSelection -> {
                    LanguageSelectionStep(
                        context = context,
                        pendingNewProfileCreation = isPendingNewProfileCreation,
                        languageOptions = LanguageCatalog.languages,
                        onNext = {
                            showLanguageSelection = false
                            showConfigSelection = true
                        }
                    )
                }
                showConfigSelection -> {
                    ConfigSelectionScreen(
                        onMethodSelected = { method ->
                            configMethod = method
                            showConfigSelection = false
                            if (method == ConfigMethod.MANUAL) {
                                currentWizardStep = ConfigWizardStep.SERVER_CONNECTION
                            }
                        }
                    )
                }
                configMethod == ConfigMethod.BROWSER -> {
                    BrowserConfigScreen(
                        context = context,
                        onConfigComplete = {
                            showLoginSuccessModal = true
                        },
                        viewModel = viewModel,
                        onBackToSelection = {
                            showConfigSelection = true
                            configMethod = null
                        },
                    )
                }
                configMethod == ConfigMethod.MANUAL -> {
                    WizardConfigScreen(
                        context = context,
                        viewModel = viewModel,
                        currentStep = currentWizardStep,
                        onStepChange = { step -> currentWizardStep = step },
                        onShowLoginSuccessModal = { showLoginSuccessModal = true }
                    )
                }
            }
        }

        // Bottom elements
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
        ) {
            VersionNumber(modifier = Modifier.align(Alignment.BottomStart))
        }
    }

    // Show login success modal if needed
    if (showLoginSuccessModal) {
        Log.d("ConfigScreen", "Attempt to show login success modal")
        var userInfo by remember { mutableStateOf<SeerrApiService.UserInfo?>(null) }

        LaunchedEffect(Unit) {
            try {
                // Single attempt to get user info since we just logged in successfully
                delay(300.milliseconds)
                userInfo = viewModel.apiService.getCurrentUserInfo()
                Log.d("ConfigScreen", "User info retrieved: ${userInfo != null}")
            } catch (e: Exception) {
                Log.e("ConfigScreen", "Error getting user info", e)
                showLoginSuccessModal = false
            }
        }

        if (userInfo != null) {
            Log.d("ConfigScreen", "We have a user info object, Showing login success modal")
            LoginSuccessModal(
                context = context,
                userInfo = userInfo!!,
                onDismiss = {
                    showLoginSuccessModal = false
                    onConfigComplete()
                    // Navigation is now handled by MainActivity
                }
            )
        }
    }
}

@Composable
fun WizardConfigScreen(
    context: Context,
    viewModel: ConfigViewModel,
    currentStep: ConfigWizardStep,
    onStepChange: (ConfigWizardStep) -> Unit,
    onShowLoginSuccessModal: () -> Unit
) {
    var protocol by remember { mutableStateOf("http") }
    var hostname by remember { mutableStateOf("") }
    var enableCloudflare by remember { mutableStateOf(false) }
    var cloudflareClientId by remember { mutableStateOf("") }
    var cloudflareClientSecret by remember { mutableStateOf("") }
    var authType by remember { mutableStateOf<AuthType?>(null) }
    var apiKey by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    // The server's certificate the user is being asked about; Next then trusts it and retries.
    var untrustedCertificate by remember { mutableStateOf<ServerCertificateTrust.Untrusted?>(null) }

    // Initialize Jellyfin-specific state with default values
    var jellyfinHostname by remember { mutableStateOf("") }
    var jellyfinPort by remember { mutableIntStateOf(8096) }
    var jellyfinUseSsl by remember { mutableStateOf(false) }
    var jellyfinUsername by remember { mutableStateOf("") }
    var jellyfinPassword by remember { mutableStateOf("") }

    // Get string resources at composition time
    val successString = stringResource(R.string.configScreen_configSuccess)
    val authFailedString = stringResource(R.string.splashScreen_errorAuthFailed)
    val overseerrDetectedString = stringResource(R.string.configScreen_overseerrDetected)
    val jellyseerrDetectedString = stringResource(R.string.configScreen_jellyseerrDetected)
    val seerrDetectedString = stringResource(R.string.configScreen_seerrDetected)

    // Reset Jellyfin state when switching to Jellyfin config step
    LaunchedEffect(currentStep) {
        if (currentStep == ConfigWizardStep.JELLYFIN_CONFIG) {
            jellyfinHostname = ""
            jellyfinPort = 8096
            jellyfinUseSsl = false
            jellyfinUsername = ""
            jellyfinPassword = ""
            errorMessage = null
            successMessage = null
        }
    }

    // Tests the server address; "Trust and continue" in the certificate prompt runs it again.
    val testServer: () -> Unit = {
        errorMessage = null
        successMessage = null
        // Create temporary config for testing
        val tempConfig = SeerrConfig(
            protocol = protocol,
            hostname = hostname,
            cloudflareEnabled = false,
            cfClientId = "",
            cfClientSecret = "",
            authType = AuthType.ApiKey.type,
            apiKey = "",
            username = "",
            password = "",
            isSubmitted = false,
            createdAt = ""
        )
        
        CoroutineScope(Dispatchers.Main).launch {
            val result = viewModel.testBaseConnection(tempConfig)
            val certificate = (result as? ApiValidationResult.Error)?.untrustedCertificate
            if (certificate != null) {
                untrustedCertificate = certificate
                return@launch
            }
            handleApiValidationResult(
                result = result,
                onSuccess = { serverType ->
                    successMessage = when (serverType) {
                        ServerType.OVERSEERR -> overseerrDetectedString
                        ServerType.JELLYSEERR -> jellyseerrDetectedString
                        ServerType.SEERR -> seerrDetectedString
                        else -> successString
                    }
                    CoroutineScope(Dispatchers.Main).launch {
                        delay(2000.milliseconds)
                        successMessage = null
                        errorMessage = null
                        onStepChange(ConfigWizardStep.AUTH_METHOD)
                    }
                },
                onError = { message ->
                    errorMessage = message
                },
                onCloudflareRequired = {
                    enableCloudflare = true
                    successMessage = successString
                    CoroutineScope(Dispatchers.Main).launch {
                        delay(2000.milliseconds)
                        successMessage = null
                        errorMessage = null
                        onStepChange(ConfigWizardStep.CLOUDFLARE_CONFIG)
                    }
                },
                authFailedString = authFailedString
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111827))
    ) {
        // Content area
        Box(modifier = Modifier.fillMaxSize()) {
            when (currentStep) {
                ConfigWizardStep.SERVER_CONNECTION -> {
                    ServerConnectionStep(
                        protocol = protocol,
                        hostname = hostname,
                        errorMessage = errorMessage,
                        successMessage = successMessage,
                        nextButtonText = stringResource(R.string.configScreen_next),
                        onProtocolChange = { protocol = it },
                        onHostnameChange = { hostname = it },
                        onNext = testServer
                    )
                }
                ConfigWizardStep.CLOUDFLARE_CONFIG -> {
                    CloudflareConfigStep(
                        clientId = cloudflareClientId,
                        clientSecret = cloudflareClientSecret,
                        onClientIdChange = { cloudflareClientId = it },
                        onClientSecretChange = { cloudflareClientSecret = it },
                        errorMessage = errorMessage,
                        successMessage = successMessage,
                        onNext = {
                            errorMessage = null
                            successMessage = null
                            // Test connection with Cloudflare credentials
                            val tempConfig = SeerrConfig(
                                protocol = protocol,
                                hostname = hostname,
                                cloudflareEnabled = true,
                                cfClientId = cloudflareClientId,
                                cfClientSecret = cloudflareClientSecret,
                                authType = AuthType.ApiKey.type,  // Use a valid default auth type
                                apiKey = "",
                                username = "",
                                password = "",
                                isSubmitted = false,
                                createdAt = ""
                            )
                            
                            CoroutineScope(Dispatchers.Main).launch {
                                val result = viewModel.testBaseConnection(tempConfig)
                                handleApiValidationResult(
                                    result = result,
                                    onSuccess = { serverType ->
                                        successMessage = when (serverType) {
                                            ServerType.OVERSEERR -> overseerrDetectedString
                                            ServerType.JELLYSEERR -> jellyseerrDetectedString
                                            ServerType.SEERR -> seerrDetectedString
                                            else -> successString
                                        }
                                        CoroutineScope(Dispatchers.Main).launch {
                                            delay(2000.milliseconds)
                                            successMessage = null
                                            errorMessage = null
                                            onStepChange(ConfigWizardStep.AUTH_METHOD)
                                        }
                                    },
                                    onError = { message ->
                                        errorMessage = message
                                    },
                                    onCloudflareRequired = {
                                        errorMessage = "Cloudflare authentication required"
                                    },
                                    authFailedString = authFailedString
                                )
                            }
                        }
                    )
                }
                ConfigWizardStep.AUTH_METHOD -> {
                    errorMessage = null
                    AuthMethodStep(
                        onMethodSelected = { method ->
                            authType = method
                            onStepChange(when (method) {
                                AuthType.ApiKey -> ConfigWizardStep.API_KEY_CONFIG
                                AuthType.LocalUser -> ConfigWizardStep.LOCAL_USER_CONFIG
                                AuthType.Jellyfin -> ConfigWizardStep.JELLYFIN_CONFIG
                                AuthType.Emby -> ConfigWizardStep.JELLYFIN_CONFIG
                                AuthType.Plex -> ConfigWizardStep.PLEX
                            })
                        },
                        viewModel = viewModel
                    )
                }
                ConfigWizardStep.API_KEY_CONFIG -> {
                    ApiKeyConfigStep(
                        apiKey = apiKey,
                        onApiKeyChange = { apiKey = it },
                        errorMessage = errorMessage,
                        successMessage = successMessage,
                        onNext = {
                            errorMessage = null
                            val config = SeerrConfig(
                                protocol = protocol,
                                hostname = hostname,
                                cloudflareEnabled = enableCloudflare,
                                cfClientId = cloudflareClientId,
                                cfClientSecret = cloudflareClientSecret,
                                authType = AuthType.ApiKey.type,
                                apiKey = apiKey,
                                username = "",
                                password = "",
                                isSubmitted = true,
                                createdAt = ""
                            )
                            
                            CoroutineScope(Dispatchers.Main).launch {
                                val result = viewModel.validateAndSaveConfig(config, useBrowserValidation = false)
                                handleApiValidationResult(
                                    result = result,
                                    onSuccess = { _ ->
                                        successMessage = successString
                                        CoroutineScope(Dispatchers.Main).launch {
                                            delay(2000.milliseconds)
                                            onShowLoginSuccessModal()
                                        }
                                    },
                                    onError = { message ->
                                        errorMessage = message
                                    },
                                    onCloudflareRequired = {
                                        errorMessage = "Cloudflare authentication required"
                                    },
                                    authFailedString = authFailedString
                                )
                            }
                        }
                    )
                }
                ConfigWizardStep.LOCAL_USER_CONFIG -> {
                    LocalUserStep(
                        username = username,
                        password = password,
                        onUsernameChange = { username = it },
                        onPasswordChange = { password = it },
                        errorMessage = errorMessage,
                        successMessage = successMessage,
                        onNext = {
                            errorMessage = null
                            val config = SeerrConfig(
                                protocol = protocol,
                                hostname = hostname,
                                cloudflareEnabled = enableCloudflare,
                                cfClientId = cloudflareClientId,
                                cfClientSecret = cloudflareClientSecret,
                                authType = AuthType.LocalUser.type,
                                apiKey = "",
                                username = username,
                                password = password,
                                isSubmitted = true,
                                createdAt = ""
                            )
                            
                            CoroutineScope(Dispatchers.Main).launch {
                                when (val result = viewModel.validateAndSaveConfig(config, useBrowserValidation = false)) {
                                    is ApiValidationResult.Success -> {
                                        Log.d("ConfigScreen", "Configuration validation successful")
                                        // Show success message immediately
                                        successMessage = successString
                                        Log.d("ConfigScreen", "Set success message, waiting 2 seconds before showing modal")
                                        // Then wait 2 seconds before showing modal
                                        delay(2000.milliseconds)
                                        onShowLoginSuccessModal()
                                    }
                                    is ApiValidationResult.Error -> {
                                        // Check if the error message indicates a 403 error
                                        errorMessage = if (result.message.contains("403") || result.message.contains("permission")) {
                                            authFailedString
                                        } else {
                                            result.message
                                        }
                                    }
                                    is ApiValidationResult.CloudflareRequired -> {
                                        errorMessage = "Cloudflare authentication required"
                                    }
                                }
                            }
                        }
                    )
                }
                ConfigWizardStep.JELLYFIN_CONFIG -> {
                    JellyfinConfigStep(
                        jellyfinHostname = jellyfinHostname,
                        jellyfinPort = jellyfinPort,
                        jellyfinUseSsl = jellyfinUseSsl,
                        username = jellyfinUsername,
                        password = jellyfinPassword,
                        onHostnameChange = { jellyfinHostname = it },
                        onPortChange = { jellyfinPort = it },
                        onUseSslChange = { jellyfinUseSsl = it },
                        onUsernameChange = { jellyfinUsername = it },
                        onPasswordChange = { jellyfinPassword = it },
                        errorMessage = errorMessage,
                        successMessage = successMessage,
                        onNext = {
                            errorMessage = null
                            val config = SeerrConfig(
                                protocol = protocol,
                                hostname = hostname,
                                cloudflareEnabled = enableCloudflare,
                                cfClientId = cloudflareClientId,
                                cfClientSecret = cloudflareClientSecret,
                                authType = authType!!.type,
                                apiKey = "",
                                username = jellyfinUsername,
                                password = jellyfinPassword,
                                // Only include Jellyfin-specific fields for Jellyfin auth
                                jellyfinHostname = if (authType == AuthType.Jellyfin) jellyfinHostname else "",
                                jellyfinPort = if (authType == AuthType.Jellyfin) jellyfinPort else 8096,
                                jellyfinUseSsl = if (authType == AuthType.Jellyfin) jellyfinUseSsl else false,
                                jellyfinUrlBase = if (authType == AuthType.Jellyfin) "/" else "",
                                jellyfinEmail = if (authType == AuthType.Jellyfin) "" else "",
                                isSubmitted = true,
                                createdAt = ""
                            )
                            
                            CoroutineScope(Dispatchers.Main).launch {
                                val result = viewModel.validateAndSaveConfig(config, useBrowserValidation = false)
                                handleApiValidationResult(
                                    result = result,
                                    onSuccess = { _ ->
                                        successMessage = successString
                                        CoroutineScope(Dispatchers.Main).launch {
                                            delay(2000.milliseconds)
                                            onShowLoginSuccessModal()
                                        }
                                    },
                                    onError = { message ->
                                        errorMessage = if (message.contains("403") || message.contains("permission")) {
                                            authFailedString
                                        } else {
                                            message
                                        }
                                    },
                                    onCloudflareRequired = {
                                        errorMessage = "Cloudflare authentication required"
                                    },
                                    authFailedString = authFailedString
                                )
                            }
                        },
                        authType = authType!!
                    )
                }
                ConfigWizardStep.PLEX -> {
                    PlexConfigStep(
                        context = context,
                        protocol = protocol,
                        hostname = hostname,
                        enableCloudflare = enableCloudflare,
                        cloudflareClientId = cloudflareClientId,
                        cloudflareClientSecret = cloudflareClientSecret,
                        errorMessage = errorMessage,
                        successMessage = successMessage,
                        onError = { message -> errorMessage = message },
                        onSuccess = {
                            successMessage = successString
                            CoroutineScope(Dispatchers.Main).launch {
                                onShowLoginSuccessModal()
                            }
                        },
                        onCancel = {
                            errorMessage = null
                            onStepChange(ConfigWizardStep.AUTH_METHOD)
                        },
                        viewModel = viewModel
                    )
                }
            }
        }

        // Bottom elements
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp)
        ) {
            VersionNumber(modifier = Modifier.align(Alignment.BottomStart))
        }

        UntrustedCertificateDialog(
            untrusted = untrustedCertificate,
            onTrust = {
                ServerCertificateTrust.trust(context, it)
                untrustedCertificate = null
                testServer()
            },
            onCancel = {
                untrustedCertificate = null
                errorMessage = context.getString(R.string.certificate_notTrusted)
            }
        )
    }
}

enum class ConfigMethod {
    BROWSER,
    MANUAL
}

private fun handleApiValidationResult(
    result: ApiValidationResult,
    onSuccess: (ServerType?) -> Unit,
    onError: (String) -> Unit,
    onCloudflareRequired: () -> Unit,
    authFailedString: String
) {
    when (result) {
        is ApiValidationResult.Success -> {
            onSuccess(result.serverType)
        }
        is ApiValidationResult.Error -> {
            val errorMessage = if (result.message.contains("403") || 
                                 result.message.contains("permission") ||
                                 result.message.contains("unauthorized", ignoreCase = true)) {
                authFailedString
            } else {
                result.message
            }
            onError(errorMessage)
        }
        is ApiValidationResult.CloudflareRequired -> {
            onCloudflareRequired()
        }
    }
}