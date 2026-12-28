package ca.devmesh.seerrtv

import android.app.Application
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.OnBackPressedCallback
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.intl.Locale
import androidx.compose.ui.Alignment
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.navigation.compose.composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import ca.devmesh.seerrtv.data.SeerrApiService
import ca.devmesh.seerrtv.data.SeerrApiService.ApiValidationResult
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.data.ServerCertificateTrust
import ca.devmesh.seerrtv.navigation.LocalNavController
import ca.devmesh.seerrtv.navigation.baseRoute
import ca.devmesh.seerrtv.navigation.rememberNavigationManager
import ca.devmesh.seerrtv.navigation.rememberNavigationCoordinator
import ca.devmesh.seerrtv.theme.SeerrTVTheme
import ca.devmesh.seerrtv.ui.ConfigScreen
import ca.devmesh.seerrtv.ui.MainScreen
import ca.devmesh.seerrtv.ui.MediaDetails
import ca.devmesh.seerrtv.ui.MediaDiscoveryScreen
import ca.devmesh.seerrtv.ui.MediaBrowseScreen
import ca.devmesh.seerrtv.ui.PersonScreen
import ca.devmesh.seerrtv.ui.SplashScreen
import ca.devmesh.seerrtv.ui.UserProfileSelectionScreen
import ca.devmesh.seerrtv.ui.UserProfilesManagementScreen
import ca.devmesh.seerrtv.ui.components.AuthenticationErrorHandler
import ca.devmesh.seerrtv.ui.components.UntrustedCertificateDialog
import ca.devmesh.seerrtv.ui.components.MainTopBar
import ca.devmesh.seerrtv.ui.focus.rememberAppFocusManager
import ca.devmesh.seerrtv.ui.focus.AppFocusState
import ca.devmesh.seerrtv.ui.focus.TopBarFocus
import ca.devmesh.seerrtv.ui.focus.DpadController
import ca.devmesh.seerrtv.ui.focus.rememberDpadController
import ca.devmesh.seerrtv.ui.SettingsScreen
import ca.devmesh.seerrtv.ui.focus.AppFocusManager
import ca.devmesh.seerrtv.ui.components.TopBarController
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.util.UpdateInfo
import ca.devmesh.seerrtv.util.checkForUpdateIfAvailable
import ca.devmesh.seerrtv.model.MediaType
import ca.devmesh.seerrtv.viewmodel.DiscoveryType
import ca.devmesh.seerrtv.viewmodel.MediaCategory
import ca.devmesh.seerrtv.viewmodel.MediaDiscoveryViewModel
import ca.devmesh.seerrtv.viewmodel.PersonViewModel
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel
import ca.devmesh.seerrtv.util.LocaleContextWrapper
import ca.devmesh.seerrtv.data.SeerrImageAuthInterceptor
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import java.net.URLDecoder
import javax.inject.Inject
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.MainScope
import okhttp3.OkHttpClient
import kotlin.time.Duration.Companion.milliseconds
import ca.devmesh.seerrtv.data.checkAndRefreshTokenIfNeeded
import ca.devmesh.seerrtv.data.detectMediaServerType
import ca.devmesh.seerrtv.data.getCachedRadarrData
import ca.devmesh.seerrtv.data.getCachedSonarrData
import ca.devmesh.seerrtv.data.loadRadarrConfiguration
import ca.devmesh.seerrtv.data.loadSonarrConfiguration
import ca.devmesh.seerrtv.data.testAuthentication
import ca.devmesh.seerrtv.data.testBaseConnection
import ca.devmesh.seerrtv.viewmodel.loadAllCategories

// Define loading step data class
data class LoadingStep(val message: String, val type: LoadingStepType)
enum class LoadingStepType { INFO, WARNING, SUCCESS, ERROR }

@HiltAndroidApp
class SeerrTV : Application() {

    private val imageLoaderLock = Any()
    private var imageLoaderInstance: ImageLoader? = null

    companion object {
        @Volatile
        private var appInstance: SeerrTV? = null

        /** Lazily created on first use to reduce startup ANR risk (dex load + OkHttp init). */
        val imageLoader: ImageLoader
            get() = requireNotNull(appInstance) { "SeerrTV not initialized" }.obtainImageLoader()
    }

    private fun obtainImageLoader(): ImageLoader = synchronized(imageLoaderLock) {
        imageLoaderInstance ?: createImageLoader().also { imageLoaderInstance = it }
    }

    private fun createImageLoader(): ImageLoader {
        val okHttpClient = ServerCertificateTrust.apply(OkHttpClient.Builder(), this)
            .addInterceptor(SeerrImageAuthInterceptor())
            .build()
        val optimizedOkHttpClient = okHttpClient.newBuilder()
            .dispatcher(
                okhttp3.Dispatcher(
                    ca.devmesh.seerrtv.data.resilientDispatchExecutor(
                        context = this,
                        threadName = "SeerrTV Image Dispatcher",
                        diagnosticsCategory = getString(R.string.diagnostics_categoryImageLoad),
                        diagnosticsContext = "An image request failed on a network thread. " +
                            "The image was skipped; the app kept running."
                    )
                ).apply {
                    maxRequests = 8
                    maxRequestsPerHost = 4
                }
            )
            .build()
        return ImageLoader.Builder(this)
            .components {
                add(OkHttpNetworkFetcherFactory(optimizedOkHttpClient))
            }
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        appInstance = this
    }
}

/** Longest the splash waits after "Ready" for the home rows (see MainActivity.awaitHomeRows). */
private const val HOME_ROWS_WAIT_MS = 3_000L

// Define top bar focus state data class
data class TopBarFocusState(
    val isInTopBar: Boolean,
    val isSearchFocused: Boolean,
    val isMoviesFocused: Boolean,
    val isSeriesFocused: Boolean,
    val isSettingsFocused: Boolean,
    val isAvatarFocused: Boolean,
    val showRefreshHint: Boolean,
    val isRefreshRowVisible: Boolean
)

private sealed class SeerrTvDeepLink {
    abstract fun navRoute(): String

    data class Details(
        val mediaId: String,
        val mediaType: String,
        val showRequestModal: Boolean
    ) : SeerrTvDeepLink() {
        override fun navRoute(): String =
            "details/$mediaId/$mediaType?showRequestModal=$showRequestModal"
    }

    data class Search(val query: String) : SeerrTvDeepLink() {
        override fun navRoute(): String = "search?query=${Uri.encode(query)}"
    }
}

private fun parseSeerrTvDeepLink(intent: Intent?): SeerrTvDeepLink? {
    val uri = intent?.data ?: return null
    if (uri.scheme != "seerrtv") return null

    return when (uri.host) {
        "details" -> {
            val mediaType = uri.pathSegments.getOrNull(0)
            val mediaId = uri.pathSegments.getOrNull(1)
            val validMediaType = mediaType?.takeIf { it == "movie" || it == "tv" }
            val validMediaId = mediaId?.takeIf { it.toIntOrNull() != null }
            if (validMediaType != null && validMediaId != null) {
                SeerrTvDeepLink.Details(
                    mediaId = validMediaId,
                    mediaType = validMediaType,
                    showRequestModal = uri.getQueryParameter("showRequestModal") == "true"
                )
            } else {
                null
            }
        }

        "search" -> uri.getQueryParameter("query")?.trim()?.takeIf { it.isNotEmpty() }
            ?.let(SeerrTvDeepLink::Search)

        else -> null
    }
}

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private var pendingDeepLink by mutableStateOf<SeerrTvDeepLink?>(null)

    /**
     * Back stack entry id of the screen opened by an external deep link, or null when the current
     * screen was not reached that way. Identifying the exact entry — rather than tracking "a deep
     * link happened at some point" — is what keeps the external-back behaviour scoped to the one
     * screen the caller asked for. The app is single-activity, so every screen is a destination
     * within this one back stack and ordinary in-app navigation produces entries that will never
     * match this id.
     */
    private var externalDeepLinkEntryId by mutableStateOf<String?>(null)

    override fun attachBaseContext(newBase: Context) {
        // Enforce the selected app language (resolving migration if needed)
        super.attachBaseContext(LocaleContextWrapper.wrap(newBase))
    }

    @Inject
    lateinit var apiService: SeerrApiService
    private var isConfigured by mutableStateOf(false)
    private var showSplash by mutableStateOf(true)
    private var apiValidationError by mutableStateOf<String?>(null)
    private var loadingSteps by mutableStateOf<List<LoadingStep>>(emptyList())
    private var showConnectionErrorDialog by mutableStateOf(false)
    /** Set when the server's certificate failed the checks; the error dialog then offers to trust it. */
    private var untrustedCertificate by mutableStateOf<ServerCertificateTrust.Untrusted?>(null)
    /** Set when the server starts showing an untrusted certificate while the app is already open. */
    private var certificateRejectedWhileOpen by mutableStateOf<ServerCertificateTrust.Untrusted?>(null)
    /** The certificate the user chose not to trust; not asked about again until another screen opens. */
    private var declinedCertificate: ServerCertificateTrust.Untrusted? = null
    /** Set when the server couldn't be reached at all, so the dialog says so instead of blaming credentials. */
    private var connectionFailed by mutableStateOf(false)
    private var isAuthError by mutableStateOf(false)
    private var isAuthenticationComplete by mutableStateOf(false)
    private var showUpdateDialog by mutableStateOf(false)
    private var updateInfoForDialog by mutableStateOf<UpdateInfo?>(null)
    /** For direct flavor: true only after the startup update check has completed. Prevents config validation from running (and calling onContinue) before we know if we should show the update dialog. */
    private var updateCheckComplete by mutableStateOf(false)
    private val activityScope = MainScope()
    private val sharedViewModel: SeerrViewModel by viewModels()
    private val sharedDiscoveryViewModel: MediaDiscoveryViewModel by viewModels()
    private val sharedPersonViewModel: PersonViewModel by viewModels()

    // Lifecycle observer for token refresh
    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_RESUME -> {
                Log.d("MainActivity", "App resumed, checking token refresh...")
                activityScope.launch {
                    try {
                        // Avoid triggering token refresh while splash/update check is active
                        if (isConfigured && !showSplash) {
                            when (val result = apiService.checkAndRefreshTokenIfNeeded()) {
                                is ApiResult.Success<*> -> {
                                    Log.d(
                                        "MainActivity",
                                        "Token check/refresh completed successfully"
                                    )
                                }

                                is ApiResult.Error -> {
                                    Log.w(
                                        "MainActivity",
                                        "Token refresh failed: ${result.exception.message}"
                                    )
                                    // Check if it's an authentication error (401/403)
                                    if (result.exception.message?.contains("403") == true ||
                                        result.exception.message?.contains("401") == true ||
                                        result.exception.message?.contains("Unable to authenticate") == true
                                    ) {
                                        Log.e(
                                            "MainActivity",
                                            "Authentication error during token refresh, showing auth modal"
                                        )
                                        handleAuthenticationError()
                                    }
                                    // Don't show error to user unless it's a critical failure
                                    // The automatic retry logic in executeApiCall will handle most cases
                                }

                                is ApiResult.Loading -> {
                                    Log.d("MainActivity", "Token refresh in progress...")
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("MainActivity", "Error during token refresh on resume", e)
                    }
                }
            }

            else -> { /* Handle other lifecycle events if needed */
            }
        }
    }

    private fun updateConfigurationState() {
        isConfigured = SharedPreferencesUtil.hasApiConfig(this)
        Log.d("MainActivity", "Configuration state updated: isConfigured=$isConfigured")

        // Double-check that the configuration is valid and complete
        val config = SharedPreferencesUtil.getConfig(this)
        if (config != null) {
            if (!config.isSubmitted || config.hostname.isEmpty() || config.authType.isEmpty()) {
                Log.d("MainActivity", "Found incomplete configuration, clearing it")
                SharedPreferencesUtil.clearConfig(this)
                isConfigured = false
            }
        }
    }

    private fun handleAuthenticationError() {
        isAuthError = true
        showConnectionErrorDialog = true
    }

    private var lastStepShownAtMs = 0L
    private var lastStepMinVisibleMs = 0L

    /** Waits out whatever is left of the last splash step's minimum visible time. */
    private suspend fun awaitLastStepReadable() {
        val remaining = lastStepMinVisibleMs - (SystemClock.elapsedRealtime() - lastStepShownAtMs)
        if (remaining > 0) delay(remaining.milliseconds)
    }

    /**
     * Keeps the splash up until the home rows have something to show, so home does not open on
     * empty placeholders. The rows started loading right after sign-in (see homeFollowsSplash),
     * so this is usually already true or close. Gives up after [HOME_ROWS_WAIT_MS].
     */
    private suspend fun awaitHomeRows() {
        withTimeoutOrNull(HOME_ROWS_WAIT_MS.milliseconds) {
            sharedViewModel.categoryData.first { rows ->
                rows[MediaCategory.RECENTLY_ADDED] is ApiResult.Success ||
                    rows.values.count { it is ApiResult.Success } >= 3
            }
        }
    }

    private suspend fun addLoadingStep(
        message: String,
        type: LoadingStepType = LoadingStepType.INFO
    ) {
        // Keep the previous step on screen long enough to read before showing this one. The time
        // its work already took counts towards that, so a slow step adds no extra wait. (Steps
        // used to sleep 300 / 800 ms after every step on top of the work, about 4.8 s per launch;
        // with no pacing at all they flashed past unreadably.)
        // The validation effect can restart once during startup and repeat its first step.
        if (loadingSteps.lastOrNull() == LoadingStep(message, type)) return
        awaitLastStepReadable()
        loadingSteps = loadingSteps + LoadingStep(message, type)
        Log.d("MainActivity", "Loading step: $message (${type.name})")
        lastStepShownAtMs = SystemClock.elapsedRealtime()
        lastStepMinVisibleMs = when (type) {
            LoadingStepType.INFO -> 300L
            LoadingStepType.SUCCESS -> 600L
            else -> 0L
        }

        // Problems hold the splash right away so they are read before anything else happens.
        val holdMs = when (type) {
            LoadingStepType.ERROR -> 5000L
            LoadingStepType.WARNING -> 2000L
            LoadingStepType.SUCCESS, LoadingStepType.INFO -> 0L
        }
        if (holdMs > 0) delay(holdMs.milliseconds)
    }

    /**
     * True when a successful sign-in leads straight to home: no profile picker will be shown
     * (mirrors the post-auth decision below, without consuming the skip-once flag).
     */
    private fun homeFollowsSplash(): Boolean {
        if (SharedPreferencesUtil.shouldSkipProfileSelectionOnce(this)) return true
        val profiles = SharedPreferencesUtil.getProfiles(this)
        val activeNeedsPin = SharedPreferencesUtil.getActiveProfile(this)?.pinHash?.isNotBlank() == true
        return !(profiles.size > 1 || (profiles.size == 1 && activeNeedsPin))
    }

    private suspend fun validateConfiguration() {
        Log.d("MainActivity", "🔍 Starting validateConfiguration()")
        // Don't reset loading steps here - preserve any existing messages like "Checking for Updates..."

        addLoadingStep(getString(R.string.splashScreen_loadingConfiguration))
        val config = SharedPreferencesUtil.getConfig(this)
        if (config != null) {
            Log.d("MainActivity", "📋 Config found, updating API service")
            try {
                // updateConfig rebuilds the HTTP client synchronously, so it is ready on return.
                apiService.updateConfig(config)
                addLoadingStep(getString(R.string.splashScreen_checkingConnection))

                Log.d("MainActivity", "🔗 Testing base connection...")
                // Test base connection first
                when (val connectionResult = apiService.testBaseConnection()) {
                    is ApiValidationResult.Success -> {
                        Log.d(
                            "MainActivity",
                            "✅ Base connection successful, testing authentication..."
                        )
                        addLoadingStep(getString(R.string.splashScreen_authenticating))

                        // Now test authentication
                        when (val authResult = apiService.testAuthentication()) {
                            is ApiValidationResult.Success -> {
                                Log.d(
                                    "MainActivity",
                                    "✅ Authentication test completed successfully"
                                )
                                apiValidationError = null
                                isAuthError = false
                                // Sonarr and Radarr load together; the steps below wait for each.
                                val sonarrLoad = lifecycleScope.async { apiService.loadSonarrConfiguration() }
                                val radarrLoad = lifecycleScope.async { apiService.loadRadarrConfiguration() }
                                // When the splash will go straight to home, start the home rows
                                // as soon as Sonarr and Radarr have loaded, while the splash is
                                // still showing its steps, rather than after it closes (MainScreen
                                // then finds the load running). Not before: started together, the
                                // rows' dozen-plus requests held every connection and Sonarr's
                                // per-server calls waited behind them, stretching the splash.
                                val rowsStartedEarly = homeFollowsSplash()
                                if (rowsStartedEarly) {
                                    lifecycleScope.launch {
                                        runCatching { sonarrLoad.await() }
                                        runCatching { radarrLoad.await() }
                                        sharedViewModel.loadAllCategories()
                                    }
                                }
                                // Load server configurations with detailed feedback
                                addLoadingStep(getString(R.string.splashScreen_loadingSonarrConfig))
                                sonarrLoad.await()

                                // Get Sonarr server counts and add to loading steps
                                val sonarrData = apiService.getCachedSonarrData()
                                when {
                                    sonarrData?.error != null -> {
                                        val errMsg =
                                            "Sonarr configuration error: ${sonarrData.error.message ?: "Unknown error"}"
                                        addLoadingStep(errMsg, LoadingStepType.ERROR)
                                    }

                                    sonarrData?.allServers?.isNotEmpty() == true -> {
                                        val hdCount =
                                            sonarrData.allServers.count { !it.server.is4k }
                                        val fourKCount =
                                            sonarrData.allServers.count { it.server.is4k }
                                        val totalServers = sonarrData.allServers.size
                                        if (fourKCount > 0) {
                                            addLoadingStep(
                                                getString(
                                                    R.string.splashScreen_sonarrConfigComplete,
                                                    totalServers,
                                                    hdCount,
                                                    fourKCount
                                                ),
                                                LoadingStepType.SUCCESS
                                            )
                                        } else {
                                            addLoadingStep(
                                                resources.getQuantityString(
                                                    R.plurals.splashScreen_sonarrConfigComplete_basic,
                                                    totalServers,
                                                    totalServers
                                                ),
                                                LoadingStepType.SUCCESS
                                            )
                                        }
                                    }

                                    else -> {
                                        // Successful call but no servers returned
                                        addLoadingStep(
                                            getString(R.string.splashScreen_noSonarrServersInfo),
                                            LoadingStepType.INFO
                                        )
                                    }
                                }

                                addLoadingStep(getString(R.string.splashScreen_loadingRadarrConfig))
                                radarrLoad.await()

                                // Get Radarr server counts and add to loading steps
                                val radarrData = apiService.getCachedRadarrData()
                                when {
                                    radarrData?.error != null -> {
                                        val errMsg =
                                            "Radarr configuration error: ${radarrData.error.message ?: "Unknown error"}"
                                        addLoadingStep(errMsg, LoadingStepType.ERROR)
                                    }

                                    radarrData?.allServers?.isNotEmpty() == true -> {
                                        val hdCount =
                                            radarrData.allServers.count { !it.server.is4k }
                                        val fourKCount =
                                            radarrData.allServers.count { it.server.is4k }
                                        val totalServers = radarrData.allServers.size
                                        if (fourKCount > 0) {
                                            addLoadingStep(
                                                getString(
                                                    R.string.splashScreen_radarrConfigComplete,
                                                    totalServers,
                                                    hdCount,
                                                    fourKCount
                                                ),
                                                LoadingStepType.SUCCESS
                                            )
                                        } else {
                                            addLoadingStep(
                                                resources.getQuantityString(
                                                    R.plurals.splashScreen_radarrConfigComplete_basic,
                                                    totalServers,
                                                    totalServers
                                                ),
                                                LoadingStepType.SUCCESS
                                            )
                                        }
                                    }

                                    else -> {
                                        // Successful call but no servers returned
                                        addLoadingStep(
                                            getString(R.string.splashScreen_noRadarrServersInfo),
                                            LoadingStepType.INFO
                                        )
                                    }
                                }

                                // Detect media server type and display appropriate message
                                val mediaServerType = apiService.detectMediaServerType()
                                val mediaServerMessage = when (mediaServerType) {
                                    ca.devmesh.seerrtv.model.MediaServerType.PLEX ->
                                        getString(R.string.splashScreen_mediaServerDetected_plex)

                                    ca.devmesh.seerrtv.model.MediaServerType.JELLYFIN ->
                                        getString(R.string.splashScreen_mediaServerDetected_jellyfin)

                                    ca.devmesh.seerrtv.model.MediaServerType.EMBY ->
                                        getString(R.string.splashScreen_mediaServerDetected_emby)

                                    ca.devmesh.seerrtv.model.MediaServerType.NOT_CONFIGURED ->
                                        getString(R.string.splashScreen_mediaServerNotConfigured)
                                }
                                val mediaServerMessageType = when (mediaServerType) {
                                    ca.devmesh.seerrtv.model.MediaServerType.PLEX,
                                    ca.devmesh.seerrtv.model.MediaServerType.JELLYFIN,
                                    ca.devmesh.seerrtv.model.MediaServerType.EMBY ->
                                        LoadingStepType.SUCCESS

                                    ca.devmesh.seerrtv.model.MediaServerType.NOT_CONFIGURED ->
                                        LoadingStepType.WARNING
                                }
                                addLoadingStep(mediaServerMessage, mediaServerMessageType)

                                // Check if we have any servers configured at all
                                val hasAnyServers =
                                    (sonarrData?.allServers?.isNotEmpty() == true) ||
                                            (radarrData?.allServers?.isNotEmpty() == true)

                                if (!hasAnyServers) {
                                    addLoadingStep(
                                        getString(R.string.splashScreen_noServersInfo),
                                        LoadingStepType.WARNING
                                    )
                                }

                                addLoadingStep(
                                    getString(R.string.splashScreen_ready),
                                    LoadingStepType.SUCCESS
                                )
                                awaitLastStepReadable()
                                if (rowsStartedEarly) awaitHomeRows()
                                // Mark authentication as complete
                                isAuthenticationComplete = true
                                // Authentication complete - for direct flavor, let SplashScreen control navigation
                                // For play flavor, we can safely hide splash and navigate
                                if (!BuildConfig.IS_DIRECT_FLAVOR) {
                                    showSplash = false
                                }
                            }

                            is ApiValidationResult.Error -> {
                                Log.e(
                                    "MainActivity",
                                    "❌ Authentication test failed: ${authResult.message}"
                                )
                                if (authResult.message.contains("403") || authResult.message.contains(
                                        "Access denied"
                                    )
                                ) {
                                    apiValidationError =
                                        getString(R.string.splashScreen_errorAuthFailed)
                                    handleAuthenticationError()
                                } else {
                                    apiValidationError = authResult.message
                                    handleAuthenticationError()
                                }
                            }

                            is ApiValidationResult.CloudflareRequired -> {
                                apiValidationError =
                                    getString(R.string.splashScreen_errorCloudflareRequired)
                                handleAuthenticationError()
                            }
                        }
                    }

                    is ApiValidationResult.Error -> {
                        Log.e(
                            "MainActivity",
                            "❌ Base connection failed: ${connectionResult.message}"
                        )
                        apiValidationError = connectionResult.message
                        untrustedCertificate = connectionResult.untrustedCertificate
                        connectionFailed = untrustedCertificate == null
                        handleAuthenticationError()
                    }

                    is ApiValidationResult.CloudflareRequired -> {
                        apiValidationError =
                            getString(R.string.splashScreen_errorCloudflareRequired)
                        handleAuthenticationError()
                    }
                }
            } catch (e: CancellationException) {
                throw e // Propagate cancellation
            } catch (e: Exception) {
                Log.e("MainActivity", "Error during configuration validation", e)
                val errorMessage = e.message ?: ""
                if (errorMessage.contains("403") || errorMessage.contains("Access denied")) {
                    apiValidationError = getString(R.string.splashScreen_errorAuthFailed)
                    handleAuthenticationError()
                } else {
                    apiValidationError = getString(R.string.splashScreen_errorConnectionFailed)
                    handleAuthenticationError()
                }
            }
        }
    }

    private val selectedCategory = mutableStateOf(MediaCategory.RECENTLY_ADDED)
    private val previousCategory = mutableStateOf(MediaCategory.RECENTLY_ADDED)
    private val selectedIndex = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingDeepLink = parseSeerrTvDeepLink(intent)

        // Register lifecycle observer for token refresh
        lifecycle.addObserver(lifecycleObserver)

        // Add system-level back button handler to consume predictive/system back so the Activity doesn't auto-finish
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Consume system back; actual behavior handled in Compose/DPAD
                Log.d(
                    "MainActivity",
                    "System back button pressed - consumed; delegating to Compose/DPAD"
                )
            }
        })

        // Profile system: migrate legacy config (if needed) and ensure `active_profile_id` is valid.
        SharedPreferencesUtil.ensureProfilesInitialized(this)
        updateConfigurationState()
        Log.d("MainActivity", "Current Locale: ${Locale.current}")

        // Determine if we need to prompt for profile selection at startup.
        val startupProfiles = SharedPreferencesUtil.getProfiles(this)
        val startupActiveProfile = SharedPreferencesUtil.getActiveProfile(this)
        val shouldSelectProfileAtStartup =
            startupProfiles.size > 1 ||
                (startupProfiles.size == 1 && startupActiveProfile?.pinHash?.isNotBlank() == true)
        val shouldSkipSelectionOnce = SharedPreferencesUtil.shouldSkipProfileSelectionOnce(this)
        SharedPreferencesUtil.setProfileSelectionCompleted(
            this,
            completed = !shouldSelectProfileAtStartup || shouldSkipSelectionOnce
        )

        // State to trigger navigation after validation
        var shouldNavigateAfterValidation by mutableStateOf<String?>(null)
        var didHandlePostAuthNavigation by mutableStateOf(false)
        // Add a reference to the onContinue callback
        var splashOnContinue: (() -> Unit)? = null

        setContent {
            val navController = rememberNavController()
            val appFocusManager = rememberAppFocusManager()
            val dpadController = rememberDpadController()
            val coroutineScope = rememberCoroutineScope()

            // Create NavigationCoordinator as single source of truth
            val navigationCoordinator = rememberNavigationCoordinator(
                navController = navController,
                appFocusManager = appFocusManager,
                dpadController = dpadController,
                scope = coroutineScope
            )

            // Used for: (1) pausing splash validation while profile selector is active,
            // (2) resuming it when we return back to splash.
            var currentRouteForValidation by remember {
                mutableStateOf(
                    baseRoute(navController.currentDestination?.route)
                )
            }
            var hasNavigatedToProfileSelect by remember { mutableStateOf(false) }
            DisposableEffect(navController) {
                var previousBaseRoute: String? = null
                val listener =
                    NavController.OnDestinationChangedListener { _, destination, _ ->
                        val base = baseRoute(destination.route)
                        currentRouteForValidation = base
                        declinedCertificate = null
                        if (previousBaseRoute == "config" && base != "config" &&
                            SharedPreferencesUtil.isPendingNewProfileCreation(this@MainActivity)
                        ) {
                            SharedPreferencesUtil.clearPendingNewProfileCreation(this@MainActivity)
                        }
                        previousBaseRoute = base
                    }
                navController.addOnDestinationChangedListener(listener)
                onDispose { navController.removeOnDestinationChangedListener(listener) }
            }

            // Top bar UI state lifted to MainActivity so MainTopBar can render hints/refresh row
            var topBarShowRefreshHint by remember { mutableStateOf(false) }
            var topBarIsRefreshRowVisible by remember { mutableStateOf(false) }

            CompositionLocalProvider(LocalNavController provides navController) {
                SeerrTVTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        // Update check - runs once on app startup
                        LaunchedEffect(Unit) {
                            // For direct flavor, check for updates first (before any configuration logic)
                            if (BuildConfig.IS_DIRECT_FLAVOR && showSplash) {
                                loadingSteps = emptyList() // Reset loading steps
                                addLoadingStep(getString(R.string.splashScreen_checkingForUpdates))

                                // Actually check for updates
                                val updateInfo = checkForUpdateIfAvailable(
                                    this@MainActivity,
                                    "https://api.github.com/repos/devmesh-git/seerrtv/releases/latest"
                                )
                                updateCheckComplete = true // Signal that config logic can run (so it doesn't race and call onContinue before we show the dialog)
                                if (updateInfo != null) {
                                    updateInfoForDialog = updateInfo
                                    showUpdateDialog = true
                                    return@LaunchedEffect // Stay on splash to show update dialog
                                }
                            } else {
                                updateCheckComplete = true // Not direct or no splash: no update check, allow config logic
                            }
                        }

                        // After update check completes, if we need a profile, move off splash
                        // (without running auth/validation yet).
                        LaunchedEffect(
                            showSplash,
                            updateCheckComplete,
                            currentRouteForValidation
                        ) {
                            if (!showSplash) return@LaunchedEffect
                            if (!shouldSelectProfileAtStartup) return@LaunchedEffect
                            if (!updateCheckComplete) return@LaunchedEffect
                            if (hasNavigatedToProfileSelect) return@LaunchedEffect

                            // Direct flavor might be showing update dialog.
                            if (BuildConfig.IS_DIRECT_FLAVOR && showUpdateDialog) return@LaunchedEffect

                            if (!SharedPreferencesUtil.isProfileSelectionCompleted(this@MainActivity) &&
                                currentRouteForValidation == "splash"
                            ) {
                                hasNavigatedToProfileSelect = true
                                navController.navigate("profile_select") {
                                    popUpTo("splash") { inclusive = true }
                                }
                            }
                        }

                        // If a profile switch requests it, reset splash state so it re-authenticates
                        // using the *new* active profile configuration.
                        LaunchedEffect(currentRouteForValidation) {
                            if (currentRouteForValidation != "splash") return@LaunchedEffect

                            if (SharedPreferencesUtil.consumeForceSplashResetOnNext(this@MainActivity)) {
                                showSplash = true
                                apiValidationError = null
                                loadingSteps = emptyList()
                                isAuthenticationComplete = false
                                isAuthError = false
                                showConnectionErrorDialog = false
                                showUpdateDialog = false
                                updateInfoForDialog = null
                                updateCheckComplete = true
                            }
                        }

                        // Configuration validation - runs when showSplash (and for direct flavor, only after update check completes)
                        LaunchedEffect(showSplash, updateCheckComplete, currentRouteForValidation) {
                            val mayRunConfig = showSplash && (!BuildConfig.IS_DIRECT_FLAVOR || updateCheckComplete)
                            if (!mayRunConfig) return@LaunchedEffect
                            if (currentRouteForValidation != "splash") return@LaunchedEffect

                            // When we require profile selection at startup, don't authenticate/validate
                            // until the user has actually unlocked/activated a profile.
                            if (shouldSelectProfileAtStartup &&
                                !SharedPreferencesUtil.isProfileSelectionCompleted(this@MainActivity)
                            ) {
                                return@LaunchedEffect
                            }

                            if (isConfigured && showSplash) {
                                // New auth cycle starting; allow post-auth navigation again.
                                didHandlePostAuthNavigation = false
                                isAuthenticationComplete = false
                                validateConfiguration()
                                // For play flavor, call onContinue after validation
                                // For direct flavor, let SplashScreen call onContinue after update dialog is handled
                                if (!BuildConfig.IS_DIRECT_FLAVOR) {
                                    splashOnContinue?.invoke()
                                }
                            } else if (!isConfigured && showSplash) {
                                // If not configured, show loading steps then move to config
                                loadingSteps = emptyList() // Reset loading steps
                                addLoadingStep(getString(R.string.splashScreen_loadingConfiguration))

                                // For play flavor, navigate immediately
                                if (!BuildConfig.IS_DIRECT_FLAVOR) {
                                    showSplash = false
                                    splashOnContinue?.invoke()
                                }
                                // For direct flavor, let SplashScreen control navigation after update check
                                // Don't set showSplash = false here as it would interfere with update dialog
                            }
                        }

                        // Which top-bar element has focus, or null when focus is elsewhere. Read
                        // through derivedStateOf: every D-pad move inside a screen replaces
                        // currentFocus, and reading it directly here recomposed this root scope,
                        // and with it the whole app tree, on every press.
                        val topBarFocus by remember(appFocusManager) {
                            derivedStateOf { (appFocusManager.currentFocus as? AppFocusState.TopBar)?.focus }
                        }
                        val currentRouteLocal =
                            baseRoute(navController.currentDestination?.route)
                        val topBarFocusState = TopBarFocusState(
                            isInTopBar = topBarFocus != null,
                            isSearchFocused = topBarFocus == TopBarFocus.Search,
                            isMoviesFocused = topBarFocus == TopBarFocus.Movies,
                            isSeriesFocused = topBarFocus == TopBarFocus.Series,
                            isSettingsFocused = topBarFocus == TopBarFocus.Settings,
                            isAvatarFocused = topBarFocus == TopBarFocus.Avatar,
                            showRefreshHint = if (currentRouteLocal == "main") topBarShowRefreshHint else false,
                            isRefreshRowVisible = if (currentRouteLocal == "main") topBarIsRefreshRowVisible else false
                        )

                        SeerrTVApp(
                            navController = navController,
                            context = this@MainActivity,
                            topBarFocusState = topBarFocusState,
                            dpadController = dpadController,
                            appFocusManager = appFocusManager,
                            onOpenSettingsMenu = {
                                navController.navigate("settings") {
                                    popUpTo("main") { inclusive = false }
                                }
                            }
                        ) {
                            // Add authentication error handler for splash screen validation errors
                            AuthenticationErrorHandler(
                                isVisible = showConnectionErrorDialog && isAuthError,
                                title = untrustedCertificate?.let { stringResource(R.string.certificate_untrustedTitle) }
                                    ?: if (connectionFailed) stringResource(R.string.configScreen_connectionFailed) else null,
                                message = untrustedCertificate?.let {
                                    stringResource(R.string.certificate_untrustedMessage, it.host)
                                } ?: if (connectionFailed) stringResource(R.string.splashScreen_connectionFailedMessage) else null,
                                details = untrustedCertificate?.let { ServerCertificateTrust.describe(this@MainActivity, it) }
                                    ?: apiValidationError.takeIf { connectionFailed },
                                retryLabel = untrustedCertificate?.let { stringResource(R.string.certificate_trustAndContinue) },
                                onRetry = {
                                    showConnectionErrorDialog = false
                                    isAuthError = false
                                    untrustedCertificate?.let { ServerCertificateTrust.trust(this@MainActivity, it) }
                                    untrustedCertificate = null
                                    connectionFailed = false
                                    apiValidationError = null
                                    // Retry authentication by re-running validation
                                    activityScope.launch {
                                        validateConfiguration()
                                    }
                                },
                                onReconfigure = {
                                    showConnectionErrorDialog = false
                                    isAuthError = false
                                    untrustedCertificate = null
                                    connectionFailed = false
                                    // Clear config and navigate to config screen
                                    SharedPreferencesUtil.clearPendingNewProfileCreation(this@MainActivity)
                                    SharedPreferencesUtil.clearConfig(this@MainActivity)
                                    updateConfigurationState()
                                    navController.navigate("config") {
                                        popUpTo("splash") { inclusive = true }
                                    }
                                }
                            )

                            // Splash and setup ask about certificates themselves; this covers the rest.
                            LaunchedEffect(Unit) {
                                ServerCertificateTrust.rejections.collect { rejected ->
                                    if (!showSplash &&
                                        currentRouteForValidation !in listOf("splash", "config") &&
                                        rejected.host.equals(apiService.serverHost, ignoreCase = true) &&
                                        rejected != declinedCertificate &&
                                        // A request that failed just before the user pressed Trust.
                                        !ServerCertificateTrust.isTrusted(rejected.host, rejected.certificate)
                                    ) {
                                        certificateRejectedWhileOpen = rejected
                                    }
                                }
                            }
                            certificateRejectedWhileOpen?.let { rejected ->
                                val decline = {
                                    declinedCertificate = rejected
                                    certificateRejectedWhileOpen = null
                                }
                                // Its own window, so focus returns to the screen below when it closes.
                                Dialog(
                                    onDismissRequest = decline,
                                    properties = DialogProperties(usePlatformDefaultWidth = false)
                                ) {
                                    UntrustedCertificateDialog(
                                        untrusted = rejected,
                                        onTrust = {
                                            ServerCertificateTrust.trust(this@MainActivity, it)
                                            certificateRejectedWhileOpen = null
                                            // Sign in again through splash, as a profile switch does,
                                            // so everything that failed to load is loaded again.
                                            sharedViewModel.setNeedsRefresh(true)
                                            SharedPreferencesUtil.setSkipProfileSelectionOnce(this@MainActivity, true)
                                            SharedPreferencesUtil.setForceSplashResetOnNext(this@MainActivity, true)
                                            navController.navigate("splash") {
                                                popUpTo(0) { inclusive = true }
                                            }
                                        },
                                        onCancel = decline
                                    )
                                }
                            }

                            NavHost(
                                navController = navController,
                                startDestination = "splash",
                                modifier = Modifier.fillMaxSize()
                            ) {
                                composable("splash") {
                                    SplashScreen(
                                        errorMessage = null,
                                        isAuthenticationComplete = isAuthenticationComplete,
                                        isConfigured = isConfigured,
                                        loadingSteps = loadingSteps,
                                        // The dialog explains these failures (raw error in its details); no red text under it.
                                        apiValidationError = apiValidationError.takeIf { untrustedCertificate == null && !connectionFailed },
                                        showUpdateDialog = showUpdateDialog,
                                        updateInfoForDialog = updateInfoForDialog,
                                        onUpdateDialogClose = {
                                            showUpdateDialog = false
                                        },
                                        updateCheckComplete = updateCheckComplete,
                                        onContinue = {
                                            // For direct flavor, this callback controls navigation after update dialog is handled
                                            // For play flavor, automatic navigation is handled by the LaunchedEffect below
                                            if (BuildConfig.IS_DIRECT_FLAVOR) {
                                                showSplash = false
                                            }
                                        }.also { splashOnContinue = it }
                                    )
                                }
                                composable(
                                    route = "profile_select",
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) {
                                    UserProfileSelectionScreen(
                                        navController = navController,
                                        context = this@MainActivity,
                                        apiService = apiService,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController
                                    )
                                }
                                composable(
                                    route = "user_profiles",
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) {
                                    UserProfilesManagementScreen(
                                        navController = navController,
                                        context = this@MainActivity,
                                        apiService = apiService,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController
                                    )
                                }
                                composable(
                                    route = "config",
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) {
                                    ConfigScreen(
                                        navController = navController,
                                        context = this@MainActivity,
                                        onConfigComplete = {
                                            updateConfigurationState()
                                            // Clear navigation state and restart the app
                                            navController.navigate("splash") {
                                                popUpTo(0) { inclusive = true }
                                            }
                                            // Small delay to ensure navigation completes, then recreate
                                            CoroutineScope(Dispatchers.Main).launch {
                                                delay(100.milliseconds)
                                                recreate()
                                            }
                                        }
                                    )
                                }
                                composable(
                                    route = "main",
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) {
                                    // Use NavigationCoordinator's state for currentBackStackEntry
                                    val currentBackStackEntry by navigationCoordinator.currentBackStackEntry.collectAsState()
                                    MainScreen(
                                        context = this@MainActivity,
                                        selectedCategory = selectedCategory,
                                        previousCategory = previousCategory,
                                        selectedMediaIndex = selectedIndex,
                                        viewModel = sharedViewModel,
                                        imageLoader = SeerrTV.imageLoader,
                                        navController = navController,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController,
                                        currentBackStackEntry = currentBackStackEntry,
                                        onFocusStateChange = { _, _, _, showRefreshHint, isRefreshRowVisible ->
                                            topBarShowRefreshHint = showRefreshHint
                                            topBarIsRefreshRowVisible = isRefreshRowVisible
                                        }
                                    )
                                }
                                composable(
                                    route = "details/{mediaId}/{mediaType}?showRequestModal={showRequestModal}",
                                    arguments = listOf(
                                        navArgument("mediaId") { type = NavType.StringType },
                                        navArgument("mediaType") { type = NavType.StringType },
                                        navArgument("showRequestModal") {
                                            type = NavType.BoolType
                                            defaultValue = false
                                        }
                                    ),
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) { backStackEntry ->
                                    Log.d("MainActivity", "Media details route triggered")
                                    val mediaId =
                                        backStackEntry.arguments?.getString("mediaId") ?: ""
                                    val mediaType =
                                        backStackEntry.arguments?.getString("mediaType") ?: ""
                                    val showRequestModal =
                                        backStackEntry.arguments?.getBoolean("showRequestModal") == true

                                    if (showRequestModal) {
                                        Log.d(
                                            "MainActivity",
                                            "Media details should show request modal automatically"
                                        )
                                    }

                                    val scope = rememberCoroutineScope()
                                    val navigationManager =
                                        rememberNavigationManager(scope, navController)

                                    // Give every title its own positional identity. Without this,
                                    // a details screen opened from Similar Movies lands in the
                                    // same composition slot the previous one just vacated and
                                    // restores its rememberSaveable state — including the
                                    // "returning from navigation" flag the outgoing screen set on
                                    // its way out, which left the new screen with no highlight.
                                    key(mediaId, mediaType) {
                                        MediaDetails(
                                            context = this@MainActivity,
                                            imageLoader = SeerrTV.imageLoader,
                                            mediaId = mediaId,
                                            mediaType = mediaType,
                                            navController = navController,
                                            viewModel = sharedViewModel,
                                            dpadController = dpadController,
                                            appFocusManager = appFocusManager,
                                            navigationManager = navigationManager,
                                            initialShowRequestModal = showRequestModal,
                                            onExternalBack = externalBackHandler(navController)
                                        )
                                    }
                                }
                                composable(
                                    route = "settings",
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) {
                                    SettingsScreen(
                                        navController = navController,
                                        onOpenConfigScreen = {
                                            SharedPreferencesUtil.clearPendingNewProfileCreation(this@MainActivity)
                                            SharedPreferencesUtil.setSkipProfileSelectionOnce(
                                                this@MainActivity,
                                                true
                                            )
                                            navController.navigate("config")
                                        },
                                        onOpenUserProfilesScreen = { navController.navigate("user_profiles") },
                                        apiService = apiService,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController,
                                        viewModel = sharedDiscoveryViewModel
                                    )
                                }
                                composable(
                                    route = "search?query={query}",
                                    arguments = listOf(
                                        navArgument("query") {
                                            type = NavType.StringType
                                            defaultValue = ""
                                        }
                                    ),
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) { backStackEntry ->
                                    val query = backStackEntry.arguments?.getString("query").orEmpty()
                                    Log.d(
                                        "MainActivity",
                                        "Composing MediaDiscoveryScreen for Search"
                                    )
                                    val scope = rememberCoroutineScope()
                                    val navigationManager =
                                        rememberNavigationManager(scope, navController)

                                    MediaDiscoveryScreen(
                                        viewModel = sharedDiscoveryViewModel,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController,
                                        imageLoader = SeerrTV.imageLoader,
                                        context = this@MainActivity,
                                        discoveryType = DiscoveryType.SEARCH,
                                        initialKeyword = query,
                                        keywordText = "",
                                        timestamp = 0L,
                                        navigationManager = navigationManager,
                                        onExternalBack = externalBackHandler(navController),
                                    )
                                }
                                composable(
                                    route = "mediaDiscovery/{type}/{keywordId}/{keywordText}/{timestamp}",
                                    arguments = listOf(
                                        navArgument("type") { type = NavType.StringType },
                                        navArgument("keywordId") { type = NavType.StringType },
                                        navArgument("keywordText") { type = NavType.StringType },
                                        navArgument("timestamp") { type = NavType.LongType }
                                    )
                                ) { backStackEntry ->
                                    val type = backStackEntry.arguments?.getString("type") ?: ""
                                    val keywordId =
                                        backStackEntry.arguments?.getString("keywordId") ?: ""
                                    val keywordText = URLDecoder.decode(
                                        backStackEntry.arguments?.getString("keywordText") ?: "",
                                        "UTF-8"
                                    )
                                    val timestamp =
                                        backStackEntry.arguments?.getLong("timestamp") ?: 0L

                                    val discoveryType = when (type) {
                                        "MOVIE_KEYWORDS" -> DiscoveryType.MOVIE_KEYWORDS
                                        "TV_KEYWORDS" -> DiscoveryType.TV_KEYWORDS
                                        else -> DiscoveryType.SEARCH
                                    }

                                    MediaDiscoveryScreen(
                                        viewModel = sharedDiscoveryViewModel,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController,
                                        discoveryType = discoveryType,
                                        initialKeyword = keywordId,
                                        keywordText = keywordText,
                                        imageLoader = SeerrTV.imageLoader,
                                        context = this@MainActivity,
                                        timestamp = timestamp
                                    )
                                }
                                composable(
                                    route = "mediaDiscovery/{mediaType}/{categoryId}/{discoveryType}/{categoryName}/{timestamp}?image={image}",
                                    arguments = listOf(
                                        navArgument("mediaType") { type = NavType.StringType },
                                        navArgument("categoryId") { type = NavType.StringType },
                                        navArgument("discoveryType") { type = NavType.StringType },
                                        navArgument("categoryName") { type = NavType.StringType },
                                        navArgument("timestamp") { type = NavType.LongType },
                                        navArgument("image") {
                                            type = NavType.StringType
                                            nullable = true
                                            defaultValue = null
                                        }
                                    ),
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popExitTransition = { fadeOut(animationSpec = tween(300)) }
                                ) { backStackEntry ->
                                    backStackEntry.arguments?.getString("mediaType") ?: ""
                                    val categoryId =
                                        backStackEntry.arguments?.getString("categoryId") ?: ""
                                    val discoveryTypeStr =
                                        backStackEntry.arguments?.getString("discoveryType") ?: ""
                                    val categoryName = URLDecoder.decode(
                                        backStackEntry.arguments?.getString("categoryName") ?: "",
                                        "UTF-8"
                                    )
                                    val timestamp =
                                        backStackEntry.arguments?.getLong("timestamp") ?: 0L
                                    val image = backStackEntry.arguments?.getString("image")?.let {
                                        URLDecoder.decode(it, "UTF-8")
                                    }

                                    val discoveryType = try {
                                        DiscoveryType.valueOf(discoveryTypeStr)
                                    } catch (e: Exception) {
                                        Log.e(
                                            "MainActivity",
                                            "Invalid discovery type: $discoveryTypeStr",
                                            e
                                        )
                                        DiscoveryType.SEARCH  // Default
                                    }

                                    MediaDiscoveryScreen(
                                        viewModel = sharedDiscoveryViewModel,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController,
                                        discoveryType = discoveryType,
                                        initialKeyword = categoryId,
                                        keywordText = categoryName,
                                        imageLoader = SeerrTV.imageLoader,
                                        context = this@MainActivity,
                                        timestamp = timestamp,
                                        image = image
                                    )
                                }
                                composable(
                                    route = "person/{personId}",
                                    arguments = listOf(
                                        navArgument("personId") { type = NavType.StringType }
                                    ),
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) { backStackEntry ->
                                    val personId =
                                        backStackEntry.arguments?.getString("personId") ?: ""
                                    Log.d(
                                        "MainActivity",
                                        "Composing PersonScreen for ID: $personId"
                                    )

                                    PersonScreen(
                                        personId = personId,
                                        imageLoader = SeerrTV.imageLoader,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController,
                                        viewModel = sharedPersonViewModel
                                    )
                                }

                                // Browse Movies route
                                composable(
                                    route = "browse/movies",
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) {
                                    MediaBrowseScreen(
                                        mediaType = MediaType.MOVIE,
                                        viewModel = sharedDiscoveryViewModel,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController,
                                        imageLoader = SeerrTV.imageLoader,
                                        context = this@MainActivity
                                    )
                                }

                                // Browse Series route
                                composable(
                                    route = "browse/series",
                                    exitTransition = { fadeOut(animationSpec = tween(300)) },
                                    popEnterTransition = { fadeIn(animationSpec = tween(300)) }
                                ) {
                                    MediaBrowseScreen(
                                        mediaType = MediaType.TV,
                                        viewModel = sharedDiscoveryViewModel,
                                        appFocusManager = appFocusManager,
                                        dpadController = dpadController,
                                        imageLoader = SeerrTV.imageLoader,
                                        context = this@MainActivity
                                    )
                                }
                            }
                        }

                        // Handle navigation after validation
                        LaunchedEffect(shouldNavigateAfterValidation) {
                            shouldNavigateAfterValidation?.let { dest ->
                                if (dest == "config") {
                                    SharedPreferencesUtil.clearPendingNewProfileCreation(this@MainActivity)
                                }
                                navController.navigate(dest) {
                                    popUpTo("splash") { inclusive = true }
                                }
                                shouldNavigateAfterValidation = null
                            }
                        }

                        // An external deep link waits until SeerrTV has authenticated and reached
                        // a usable screen before it navigates. This also handles a new deep link
                        // delivered to an already-running activity.
                        LaunchedEffect(
                            pendingDeepLink,
                            showSplash,
                            isAuthenticationComplete,
                            currentRouteForValidation
                        ) {
                            val deepLink = pendingDeepLink ?: return@LaunchedEffect
                            // Readiness is judged by the current route alone. showSplash and
                            // isAuthenticationComplete describe the cold startup sequence and are
                            // only driven to their settled values while that sequence runs; in a
                            // process that is already past startup they read as "still starting"
                            // and never change again, so gating on them drops warm deep links
                            // entirely. The route is accurate in both cases — it only leaves
                            // "splash" once authentication has actually succeeded.
                            if (currentRouteForValidation in setOf("splash", "config", "profile_select")) {
                                return@LaunchedEffect
                            }

                            pendingDeepLink = null
                            navController.navigate(deepLink.navRoute()) {
                                launchSingleTop = true
                                popUpTo("main") { inclusive = false }
                            }
                            // Remember which entry the caller actually opened. navigate() updates
                            // the back stack synchronously, so this is the destination above.
                            externalDeepLinkEntryId = navController.currentBackStackEntry?.id
                        }

                        // Trigger navigation when splash completes
                        LaunchedEffect(
                            showSplash,
                            isConfigured,
                            apiValidationError,
                            isAuthenticationComplete
                        ) {
                            if (!showSplash) {
                                // Prevent the post-auth decision from running multiple times
                                // (which can consume `skipProfileSelectionOnce` twice).
                                if (didHandlePostAuthNavigation) return@LaunchedEffect
                                when {
                                    // First run: No configuration exists
                                    !isConfigured -> {
                                        Log.d("MainActivity", "🆕 First run - navigating to config")
                                        shouldNavigateAfterValidation = "config"
                                        didHandlePostAuthNavigation = true
                                    }
                                    // Configured but authentication failed
                                    apiValidationError != null -> {
                                        Log.d(
                                            "MainActivity",
                                            "❌ Authentication failed - staying on splash"
                                        )
                                        // Don't navigate, let user handle the error
                                    }
                                    // Configured and authentication succeeded
                                    isAuthenticationComplete -> {
                                        val profiles = SharedPreferencesUtil.getProfiles(this@MainActivity)
                                        val activeProfile = SharedPreferencesUtil.getActiveProfile(this@MainActivity)
                                        val skipSelectionOnce =
                                            SharedPreferencesUtil.consumeSkipProfileSelectionOnce(this@MainActivity)

                                        // If user just switched profiles successfully, skip the selector.
                                        if (skipSelectionOnce) {
                                            Log.d(
                                                "MainActivity",
                                                "✅ Authentication succeeded - skip profile selection once, navigating to main"
                                            )
                                            shouldNavigateAfterValidation = "main"
                                            didHandlePostAuthNavigation = true
                                        } else {
                                            val activeNeedsPin =
                                                activeProfile?.pinHash?.isNotBlank() == true
                                            val shouldShowSelector =
                                                profiles.size > 1 || (profiles.size == 1 && activeNeedsPin)

                                            if (shouldShowSelector) {
                                                Log.d(
                                                    "MainActivity",
                                                    "✅ Authentication succeeded - navigating to profile selector"
                                                )
                                                shouldNavigateAfterValidation = "profile_select"
                                                didHandlePostAuthNavigation = true
                                            } else {
                                                Log.d(
                                                    "MainActivity",
                                                    "✅ Authentication succeeded - navigating to main"
                                                )
                                                shouldNavigateAfterValidation = "main"
                                                didHandlePostAuthNavigation = true
                                            }
                                        }
                                    }
                                    // Still authenticating
                                    else -> {
                                        Log.d("MainActivity", "⏳ Still authenticating...")
                                        // Don't navigate yet, wait for authentication to complete
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val deepLink = parseSeerrTvDeepLink(intent)
        pendingDeepLink = deepLink
        if (deepLink == null) {
            // Relaunched from the launcher rather than by a caller; any screen still marked as
            // externally opened no longer is.
            externalDeepLinkEntryId = null
        }
    }

    /**
     * Back behaviour for a screen opened by an external caller: return to that caller and leave
     * SeerrTV warm in the background, rather than popping to the main screen of an app the user
     * never opened directly.
     *
     * Scoped to the exact back stack entry the deep link created and consumed on first use, so it
     * can only ever fire for that one screen. Anything else — a title opened from the main rows,
     * a second visit to the same title later in the session — falls through to normal navigation.
     *
     * Never applies in a launcher build. There SeerrTV is the device's home screen and sits at the
     * bottom of the task stack, so there is no caller to go back to: moveTaskToBack() surfaces
     * whatever stale task happens to be behind it (observed landing on YouTube) and strands the
     * user with no home screen to return to. The main screen is the home screen in that build, so
     * ordinary back navigation already lands exactly where the user wants.
     */
    private fun externalBackHandler(navController: NavController): (() -> Boolean)? {
        if (BuildConfig.IS_LAUNCHER_BUILD) return null
        val entryId = externalDeepLinkEntryId ?: return null
        return {
            if (navController.currentBackStackEntry?.id == entryId) {
                externalDeepLinkEntryId = null
                // Keep SeerrTV warm while returning to the calling app.
                moveTaskToBack(true)
                true
            } else {
                false
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        lifecycle.removeObserver(lifecycleObserver)
        activityScope.cancel()
    }
}

@Composable
fun SeerrTVApp(
    navController: NavController,
    context: Context,
    topBarFocusState: TopBarFocusState,
    dpadController: DpadController,
    appFocusManager: AppFocusManager,
    onOpenSettingsMenu: () -> Unit,
    content: @Composable () -> Unit
) {

    // Track current route to determine if top bar should be visible
    var currentRoute by remember { mutableStateOf<String?>(null) }

    // Track current route for top bar visibility (NavigationCoordinator handles focus state management)
    DisposableEffect(navController) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            val newRoute = baseRoute(destination.route)
            currentRoute = newRoute
            if (BuildConfig.DEBUG) {
                val curr = navController.currentBackStackEntry?.destination?.route
                val prev = navController.previousBackStackEntry?.destination?.route
                Log.d("SeerrTVApp", "📍 Route: $newRoute | current=$curr, previous=$prev")
            }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
        }
    }

    // Determine if top bar should be visible (not on splash, config, or settings screens)
    val shouldShowTopBar =
        currentRoute in listOf("main", "search", "mediaDiscovery", "details", "person")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF111827)) // Default SeerrTV background color
    ) {
        // Main content - no padding, let it fill the entire screen
        Box(
            modifier = Modifier
                .fillMaxSize()
                .focusable(interactionSource = remember { MutableInteractionSource() })
                .onKeyEvent { keyEvent ->
                    // Skip DpadController for screens that use native Compose focus (config, splash, settings)
                    if (currentRoute in listOf("config", "splash", "settings")) {
                        return@onKeyEvent false // Let native Compose focus handle it
                    }

                    // Handle key events through the centralized DpadController
                    if (BuildConfig.DEBUG) {
                        Log.d(
                            "MainActivity",
                            "🎯 MainActivity key event: ${keyEvent.key} (${keyEvent.type})"
                        )
                    }
                    val result = dpadController.onKeyEvent(keyEvent)
                    if (BuildConfig.DEBUG) {
                        Log.d("MainActivity", "🎯 MainActivity key event result: $result")
                    }

                    // TopBar now handles its own key events through TopBarController
                    result
                }
        ) {
            content()
        }

        // TopBar Controller - handles its own DPAD navigation and business logic
        if (shouldShowTopBar) {
            TopBarController(
                navController = navController,
                appFocusManager = appFocusManager,
                dpadController = dpadController,
                onOpenSettingsMenu = onOpenSettingsMenu,
                onRefresh = {
                    // Only refresh on MainScreen; invoke MainScreen's onRefresh even if TopBar is focused
                    if (currentRoute == "main") {
                        dpadController.getScreenConfig("main")?.onRefresh?.invoke()
                    }
                }
            )
        }

        // Persistent top bar - render AFTER content to ensure it's on top
        if (shouldShowTopBar) {
            MainTopBar(
                context = context,
                isSearchFocused = topBarFocusState.isSearchFocused,
                isMoviesFocused = topBarFocusState.isMoviesFocused,
                isSeriesFocused = topBarFocusState.isSeriesFocused,
                isSettingsFocused = topBarFocusState.isSettingsFocused,
                isAvatarFocused = topBarFocusState.isAvatarFocused,
                showRefreshHint = topBarFocusState.showRefreshHint,
                isInTopBar = topBarFocusState.isInTopBar,
                isRefreshRowVisible = topBarFocusState.isRefreshRowVisible,
                showSearchIcon = navController.currentDestination?.route?.startsWith("search") != true,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }

    }
}
