package ca.devmesh.seerrtv.ui

import ca.devmesh.seerrtv.ui.components.SCREEN_TOP_MARGIN
import ca.devmesh.seerrtv.ui.components.SCREEN_MARGIN
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.rememberCoroutineScope
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.ui.components.detailsButtons
import ca.devmesh.seerrtv.ui.components.buttonOnNextLine
import ca.devmesh.seerrtv.ui.components.MediaDetailsTitle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.model.Media
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.model.MediaServerType
import ca.devmesh.seerrtv.model.MediaType
import ca.devmesh.seerrtv.navigation.NavigationManager
import ca.devmesh.seerrtv.navigation.rememberNavigationManager
import ca.devmesh.seerrtv.ui.focus.AppFocusManager
import ca.devmesh.seerrtv.ui.focus.AppFocusState
import ca.devmesh.seerrtv.ui.focus.TopBarFocus
import ca.devmesh.seerrtv.ui.focus.DetailsFocusState
import ca.devmesh.seerrtv.ui.focus.createMediaDetailsDpadConfig
import ca.devmesh.seerrtv.ui.focus.rememberStableDpadConfig
import ca.devmesh.seerrtv.ui.focus.rememberAppFocusManager
import ca.devmesh.seerrtv.ui.state.FocusArea
import ca.devmesh.seerrtv.ui.state.MediaDetailsStateManager
import ca.devmesh.seerrtv.ui.state.ReturnState
import ca.devmesh.seerrtv.ui.state.ReturnStateSaver
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.ui.components.AuthenticationErrorHandler
import ca.devmesh.seerrtv.ui.components.MediaCard
import ca.devmesh.seerrtv.ui.components.MediaDetailsActionButtons
import ca.devmesh.seerrtv.ui.components.MediaDetailsContentLayout
import ca.devmesh.seerrtv.ui.components.PinnedDetailsTitle
import ca.devmesh.seerrtv.ui.components.MediaDetailsCarousels
import ca.devmesh.seerrtv.ui.components.findTrailerUrl
import ca.devmesh.seerrtv.ui.components.getActionButtonStates
import ca.devmesh.seerrtv.ui.components.isSingleRequestFourK
import ca.devmesh.seerrtv.ui.components.getTrailerYouTubeVideoId
import ca.devmesh.seerrtv.ui.components.TVMessage
import ca.devmesh.seerrtv.ui.components.processMediaStatus
import ca.devmesh.seerrtv.ui.focus.DpadController
import ca.devmesh.seerrtv.util.CommonUtil
import ca.devmesh.seerrtv.util.Permission
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.viewmodel.RequestViewModel
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel
import ca.devmesh.seerrtv.model.Request
import ca.devmesh.seerrtv.model.SimilarMediaItem
import coil3.compose.AsyncImage
import coil3.ImageLoader
import coil3.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import ca.devmesh.seerrtv.viewmodel.addToWatchlist
import ca.devmesh.seerrtv.viewmodel.clearNoRatingsTracking
import ca.devmesh.seerrtv.viewmodel.clearSimilarMediaPages
import ca.devmesh.seerrtv.viewmodel.deleteRequest
import ca.devmesh.seerrtv.viewmodel.forceRefreshMediaDetails
import ca.devmesh.seerrtv.viewmodel.getMediaDetails
import ca.devmesh.seerrtv.viewmodel.getRequestForMedia
import ca.devmesh.seerrtv.viewmodel.getRequestsForMedia
import ca.devmesh.seerrtv.viewmodel.getSimilarMedia
import ca.devmesh.seerrtv.viewmodel.isInWatchlist
import ca.devmesh.seerrtv.viewmodel.removeFromWatchlist
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*

/**
 * A stable state holder for the RequestActionModal to prevent recreation during recomposition
 */
data class RequestActionState(
    val requestId: Int,
    val request: Request,
    var isVisible: Boolean = true
)

@Composable
fun MediaDetails(
    context: Context,
    imageLoader: ImageLoader,
    mediaId: String,
    mediaType: String,
    navController: NavController,
    viewModel: SeerrViewModel,
    dpadController: DpadController,
    appFocusManager: AppFocusManager = rememberAppFocusManager(),
    navigationManager: NavigationManager = rememberNavigationManager(
        scope = rememberCoroutineScope(),
        navController = navController
    ),
    initialShowRequestModal: Boolean = false,
    onExternalBack: (() -> Boolean)? = null
) {
    val coroutineScope = rememberCoroutineScope()
    val refreshManager = remember { RefreshManager() }
    val focusManager = remember { FocusManager() }
    var showMessage by remember { mutableStateOf<String?>(null) }

    // Determine if we're returning from PersonScreen ONCE at entry to avoid re-creating flows on focus changes
    val isReturningFromPersonScreenAtEntry = remember(mediaId, mediaType) {
        val focus = appFocusManager.currentFocus
        focus is AppFocusState.DetailsScreen && focus.focus != DetailsFocusState.Overview
    }

    // Clear no-ratings tracking when opening media details to try fetching ratings again
    LaunchedEffect(mediaId, mediaType) {
        viewModel.clearNoRatingsTracking(mediaId, mediaType)
    }
    // Use collectAsStateWithLifecycle to collect the flow efficiently.
    // Force refresh when entering from MainScreen to ensure fresh data.
    // Note: MediaDownloadStatus will handle polling, so we only fetch once initially
    // Remember the flow instance so recomposition/focus changes don't recreate and refetch
    val mediaDetailsFlow = remember(mediaId, mediaType, isReturningFromPersonScreenAtEntry) {
        viewModel.getMediaDetails(
            mediaId = mediaId,
            mediaType = mediaType,
            forceRefresh = !isReturningFromPersonScreenAtEntry
        )
    }
    val mediaDetailsState by mediaDetailsFlow.collectAsStateWithLifecycle()

    // Collect StateFlow values only when needed to avoid unnecessary recompositions
    // Only collect these when we actually need them (e.g., when showing server configuration)
    // Use lazy collection to reduce initial load overhead
    val radarrData by viewModel.radarrData.collectAsStateWithLifecycle()
    val sonarrData by viewModel.sonarrData.collectAsStateWithLifecycle()

    // Unified modal handling
    val modalManager = remember { ModalManager() }

    // First-entry control per media key: ensures we only auto-scroll/top and set default highlight once
    val detailsKey = remember(mediaId, mediaType) { "$mediaId:$mediaType" }
    // These are saved under a key derived from composition position, which is identical for every
    // title — so opening a title from Similar Movies used to restore the *previous* title's values
    // into the new screen, including the isPending=true the outgoing screen had just set. The
    // incoming screen then believed it was restoring a position, skipped seeding its focus, and
    // came up with nothing highlighted. The call site wraps this composable in key(mediaId,
    // mediaType) to give each title its own positional identity; keep it that way.
    var isFirstEntry by rememberSaveable(detailsKey) { mutableStateOf(true) }

    // State management for return from PersonScreen - persists across back stack pops
    var returnState by rememberSaveable(detailsKey + "_return", stateSaver = ReturnStateSaver) {
        mutableStateOf(
            ReturnState(
                isPending = false,
                focusArea = FocusArea.OVERVIEW,
                activeCarouselIndex = 0,
                scrollOffset = 0
            )
        )
    }
    
    // Clear returnState if we're not returning from PersonScreen navigation
    // This prevents old state from being restored when navigating from MainScreen
    LaunchedEffect(Unit) {
        val focus = appFocusManager.currentFocus
        val isReturningFromPersonScreen = focus is AppFocusState.DetailsScreen && 
            focus.focus != DetailsFocusState.Overview
        
        if (!isReturningFromPersonScreen && returnState.isPending) {
            // We're not returning from PersonScreen, but returnState has old data - clear it
            returnState = returnState.copy(
                isPending = false,
                focusArea = FocusArea.OVERVIEW,
                activeCarouselIndex = 0,
                scrollOffset = 0
            )
            // Debug logging removed to reduce instruction count
        }
    }

    // Use the passed AppFocusManager instance for MediaDetails.
    // FocusArea <-> DetailsFocusState translation lives in ui/focus/DetailsFocusMapping.kt, and
    // assigning stateManager.currentFocusArea already writes through to AppFocusManager, so this
    // screen no longer converts between the two vocabularies by hand.

    // Consolidated error handling utility
    class ErrorHandler {
        fun handleActivityNotFoundError(
            packageName: String,
            appType: String,
            e: ActivityNotFoundException
        ) {
            Log.d("ErrorHandler", "$appType app not found with package: $packageName")
            Log.d("ErrorHandler", "Exception: ${e.message}")
        }

        fun handleUnexpectedError(operation: String, packageName: String? = null, e: Exception) {
            val context = if (packageName != null) " for package: $packageName" else ""
            Log.e("ErrorHandler", "Unexpected error $operation$context: ${e.message}", e)
        }

        fun handlePlaybackError(appType: String, e: Exception) {
            Log.e("ErrorHandler", "Error starting $appType playback: ${e.message}", e)
            showMessage = when (appType.lowercase()) {
                "plex" -> context.getString(R.string.mediaDetails_plexNotFound)
                "jellyfin" -> context.getString(R.string.mediaDetails_jellyfinNotFound)
                "emby" -> context.getString(R.string.mediaDetails_embyNotFound)
                else -> context.getString(R.string.mediaDetails_noMediaPlayerFound)
            }
        }
    }

    // Initialize the error handler
    val errorHandler = remember(context) { ErrorHandler() }

    // Initialize centralized state manager
    val stateManager = remember(appFocusManager) { MediaDetailsStateManager(appFocusManager) }

    // Update state manager with current media details
    stateManager.mediaDetailsState = mediaDetailsState
    // statusInfo is now managed by stateManager

    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }

    // Define button visibility variables before any effects that use them
    val currentMediaType = stateManager.currentMediaType

    // Determine 4K capability from available servers AND user permissions
    val has4kCapability = when (currentMediaType) {
        MediaType.MOVIE -> {
            val radarrServers = radarrData?.allServers
            val has4kServers = radarrServers?.any { it.server.is4k } ?: false
            val userPermissions = viewModel.getCurrentUserPermissions() ?: 0
            val has4kPermission = CommonUtil.hasAnyPermission(
                userPermissions,
                Permission.REQUEST_4K,
                Permission.REQUEST_4K_MOVIE
            )
            val has4k = has4kServers && has4kPermission
            Log.d(
                "MediaDetails",
                "Movie 4K capability: $has4k (servers: $has4kServers, permission: $has4kPermission, servers: ${radarrServers?.size ?: 0})"
            )
            has4k
        }

        MediaType.TV -> {
            val sonarrServers = sonarrData?.allServers
            val has4kServers = sonarrServers?.any { it.server.is4k } ?: false
            val userPermissions = viewModel.getCurrentUserPermissions() ?: 0
            val has4kPermission = CommonUtil.hasAnyPermission(
                userPermissions,
                Permission.REQUEST_4K,
                Permission.REQUEST_4K_TV
            )
            val has4k = has4kServers && has4kPermission
            Log.d(
                "MediaDetails",
                "TV 4K capability: $has4k (servers: $has4kServers, permission: $has4kPermission, servers: ${sonarrServers?.size ?: 0})"
            )
            has4k
        }

        else -> false
    }

    // Check issue permissions
    val userPermissions = viewModel.getCurrentUserPermissions()
    val canViewIssues = CommonUtil.canViewIssues(userPermissions)
    val canCreateIssues = CommonUtil.canCreateIssues(userPermissions)
    val hasAnyIssuePermission = canViewIssues || canCreateIssues

    // Add logging for availability
    LaunchedEffect(
        stateManager.isAvailable,
        stateManager.isPartiallyAvailable,
        stateManager.isMediaPlayable
    ) {
        // Availability debug info removed to reduce instruction count
    }

    // Show request modal immediately if initialShowRequestModal is true
    LaunchedEffect(initialShowRequestModal, mediaDetailsState) {
        if (initialShowRequestModal && mediaDetailsState is ApiResult.Success && !stateManager.showedRequestModal) {
            delay(500.milliseconds)
            modalManager.openRequest(stateManager.currentFocusArea, stateManager.is4kRequest, null)
            stateManager.showedRequestModal = true
        }
    }

    // Media details state management
    LaunchedEffect(mediaDetailsState) {
        when (val details = mediaDetailsState) {
            is ApiResult.Success<MediaDetails> -> {
                val media = details.data
                // Get dual-tier status information
                val newStatusInfo = processMediaStatus(media, viewModel)
                stateManager.statusInfo = newStatusInfo
                stateManager.isPartiallyAvailable = newStatusInfo.isPartiallyAvailable
                stateManager.isAvailable = newStatusInfo.isAvailable
                stateManager.hasCast = newStatusInfo.hasCast
                stateManager.hasCrew = newStatusInfo.hasCrew
                stateManager.hasTags = newStatusInfo.hasTags
                stateManager.hasTrailer = newStatusInfo.hasTrailer
            }

            else -> {
                // Reset states when not in success state
                stateManager.isPartiallyAvailable = false
                stateManager.isAvailable = false
                stateManager.hasCast = false
                stateManager.hasCrew = false
                stateManager.hasTags = false
                stateManager.hasTrailer = false
                stateManager.hasSimilarMedia = false
                stateManager.similarMediaItems = emptyList()
            }
        }
    }

    // Fetch similar media once per title. Keyed on the title, not the whole details object:
    // polling replaces that object every cycle, which used to clear and refetch this row.
    val similarFor = (mediaDetailsState as? ApiResult.Success<MediaDetails>)?.data
        ?.let { it.id to (it.mediaType?.name?.lowercase() ?: "") }
    LaunchedEffect(similarFor) {
        if (similarFor != null) {
            // Clear previous similar media pages and fetch first page
            viewModel.clearSimilarMediaPages()
            viewModel.getSimilarMedia(similarFor.first, similarFor.second, 1)
        } else {
            stateManager.similarMediaItems = emptyList()
            stateManager.hasSimilarMedia = false
        }
    }

    // Observe similar media state
    val similarMediaState by viewModel.similarMediaState.collectAsStateWithLifecycle()
    LaunchedEffect(similarMediaState) {
        when (val state = similarMediaState) {
            is ApiResult.Success<List<SimilarMediaItem>> -> {
                stateManager.similarMediaItems = state.data
                stateManager.hasSimilarMedia =
                    state.data.isNotEmpty() // Only show if we have results
            }

            is ApiResult.Error -> {
                // Only hide on error, not on loading
                stateManager.similarMediaItems = emptyList()
                stateManager.hasSimilarMedia = false
            }

            is ApiResult.Loading, null -> {
                // Keep existing state during loading to prevent flicker
                // Don't change hasSimilarMedia or similarMediaItems
            }
        }
    }

    var isPlaying by remember { mutableStateOf(false) }

    fun triggerMediaPlayer() {
        // No debounce here; handled in handleMediaPlayerTrigger
        stateManager.mediaPlayerTrigger++
    }

    fun triggerWatchTrailer() {
        val currentTime = System.currentTimeMillis()
        if (currentTime - stateManager.lastTrailerTriggerTime > 1000) { // 1000ms debounce
            stateManager.watchTrailerTrigger++
            stateManager.lastTrailerTriggerTime = currentTime
        }
    }

    // Removed force refresh-on-entry to preserve restored state and avoid unnecessary refetches

    // Helper functions for media playback
    fun tryPlexPlayback(media: MediaDetails): Boolean {
        val mediaInfo = media.mediaInfo ?: return false
        val plexPlayUrl = getPlexPlayUrl(mediaInfo) ?: return false

        // Try both Android and Android TV Plex packages
        val packages = listOf("com.plexapp.android", "com.plexapp.androidtv")

        for (packageName in packages) {
            try {
                val playbackIntent = Intent().apply {
                    action = Intent.ACTION_VIEW
                    data = plexPlayUrl.toUri()
                    putExtra("android.intent.extra.START_PLAYBACK", true)
                    setPackage(packageName)
                }

                context.startActivity(playbackIntent)
                return true
            } catch (e: ActivityNotFoundException) {
                errorHandler.handleActivityNotFoundError(packageName, "Plex", e)
                // Continue to next package
            } catch (e: Exception) {
                errorHandler.handleUnexpectedError("trying Plex playback", packageName, e)
                // Continue to next package
            }
        }

        showMessage = context.getString(R.string.mediaDetails_plexNotFound)
        errorHandler.handlePlaybackError("Plex", Exception("Plex app not found with any package"))
        return false
    }

    fun tryJellyfinPlayback(media: MediaDetails): Boolean {
        val mediaInfo = media.mediaInfo ?: return false
        val itemId = getJellyfinPlayUrl(mediaInfo)
        if (itemId.isNullOrBlank()) return false

        try {
            val playbackIntent = Intent().apply {
                action = Intent.ACTION_VIEW
                data = itemId.toUri()
                putExtra("source", 30)
                addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                setClassName(
                    "org.jellyfin.androidtv",
                    "org.jellyfin.androidtv.ui.startup.StartupActivity"
                )
            }
            context.startActivity(playbackIntent)
            return true
        } catch (e: ActivityNotFoundException) {
            errorHandler.handleActivityNotFoundError("", "Jellyfin", e)
            showMessage = context.getString(R.string.mediaDetails_jellyfinNotFound)
        } catch (e: Exception) {
            errorHandler.handleUnexpectedError("starting Jellyfin playback", null, e)
            showMessage = context.getString(R.string.mediaDetails_jellyfinNotFound)
        }
        return false
    }

    fun tryEmbyPlayback(media: MediaDetails): Boolean {
        val mediaInfo = media.mediaInfo ?: return false
        val itemId = getEmbyPlayUrl(mediaInfo)
        if (itemId.isNullOrBlank()) {
            Log.w("MediaDetails", "⚠️ Emby: No itemId found in mediaInfo")
            return false
        }

        Log.d("MediaDetails", "🎬 Emby playback - itemId: $itemId")
        Log.d("MediaDetails", "🎬 Emby playback - mediaUrl: ${mediaInfo.mediaUrl}")
        Log.d("MediaDetails", "🎬 Emby playback - externalServiceId: ${mediaInfo.externalServiceId}")

        // Extract serverId from mediaUrl to maintain authentication context
        val serverId = try {
            mediaInfo.mediaUrl?.let { url ->
                val uri = url.toUri()
                // Try to get serverId from fragment first (web URL style)
                val fragment = uri.fragment
                if (!fragment.isNullOrBlank() && fragment.contains("serverId=")) {
                    fragment.substringAfter("serverId=").substringBefore("&")
                } else {
                    // Try query parameters
                    uri.getQueryParameter("serverId")
                }
            }
        } catch (e: Exception) {
            Log.w("MediaDetails", "⚠️ Could not extract serverId: ${e.message}")
            null
        }
        
        Log.d("MediaDetails", "🎬 Emby playback - extracted serverId: $serverId")

        // Launch Emby TV app explicitly with StartupActivity
        // Note: Emby may prompt for password due to how StartupActivity initializes sessions.
        // WORKAROUND: Configure Emby's auto-login settings:
        //   1. Open Emby TV app
        //   2. Go to Settings -> User Settings
        //   3. Enable "Remember me" and "Auto-login"
        //   4. Disable "Require PIN" or use a simple PIN
        // Try Emby TV with deep link format (preferred method)
        try {
            Log.d("MediaDetails", "🎬 Launching Emby TV with deep link - itemId: $itemId, serverId: $serverId")
            
            // Construct the Emby deep link URI: emby://item/{ITEM_ID}
            val embyDeepLink = if (!serverId.isNullOrBlank()) {
                "emby://item/$serverId/$itemId"
            } else {
                "emby://item/$itemId"
            }
            
            Log.d("MediaDetails", "🎬 Emby TV deep link: $embyDeepLink")
            
            val playbackIntent = Intent().apply {
                action = Intent.ACTION_VIEW
                data = embyDeepLink.toUri()
                addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                setPackage("tv.emby.embyatv")
            }
            context.startActivity(playbackIntent)
            Log.d("MediaDetails", "✅ Emby TV app launched successfully via deep link")
            return true
        } catch (e: ActivityNotFoundException) {
            Log.w("MediaDetails", "⚠️ Emby TV deep link failed: ${e.message}")
            // Continue to next method
        } catch (e: Exception) {
            Log.e("MediaDetails", "❌ Error launching Emby TV via deep link: ${e.message}", e)
            // Continue to next method
        }
        
        // Try Emby TV with StartupActivity and intent extras (fallback)
        try {
            Log.d("MediaDetails", "🎬 Launching Emby TV with StartupActivity - itemId: $itemId, serverId: $serverId")
            
            val playbackIntent = Intent().apply {
                action = Intent.ACTION_VIEW
                // Pass itemId as an intent extra
                putExtra("itemId", itemId)
                putExtra("ItemId", itemId)
                if (!serverId.isNullOrBlank()) {
                    putExtra("serverId", serverId)
                    putExtra("ServerId", serverId)
                }
                addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                setClassName("tv.emby.embyatv", "tv.emby.embyatv.startup.StartupActivity")
            }
            context.startActivity(playbackIntent)
            Log.d("MediaDetails", "✅ Emby TV app launched successfully via StartupActivity")
            Log.i("MediaDetails", "ℹ️ If password prompt appears, enable 'Auto-login' in Emby Settings -> User Settings")
            return true
        } catch (e: ActivityNotFoundException) {
            Log.w("MediaDetails", "⚠️ Emby TV app not found: ${e.message}")
            errorHandler.handleActivityNotFoundError("tv.emby.embyatv", "Emby", e)
            // Continue to regular Android app
        } catch (e: Exception) {
            Log.e("MediaDetails", "❌ Error launching Emby TV: ${e.message}", e)
            errorHandler.handleUnexpectedError("starting Emby playback", "tv.emby.embyatv", e)
            // Continue to next package
        }

        // Try regular Emby Android app as fallback using deep link
        try {
            Log.d("MediaDetails", "🎬 Launching Emby Android app via deep link")
            
            // Construct the Emby deep link URI: emby://items/{SERVER_ID}/{ITEM_ID}
            val embyUri = if (!serverId.isNullOrBlank()) {
                "emby://items/$serverId/$itemId"
            } else {
                "emby://items/$itemId"  // Fallback without server ID
            }
            
            Log.d("MediaDetails", "🎬 Emby deep link URI: $embyUri")
            
            val playbackIntent = Intent().apply {
                action = Intent.ACTION_VIEW
                data = embyUri.toUri()
                setPackage("com.mb.android")
            }
            
            context.startActivity(playbackIntent)
            Log.d("MediaDetails", "✅ Emby Android app launched successfully via deep link")
            Log.i("MediaDetails", "ℹ️ If password prompt appears, enable 'Auto-login' in Emby Settings")
            return true
        } catch (e: ActivityNotFoundException) {
            Log.w("MediaDetails", "⚠️ Emby Android app not found: ${e.message}")
            errorHandler.handleActivityNotFoundError("com.mb.android", "Emby", e)
            showMessage = context.getString(R.string.mediaDetails_embyNotFound)
        } catch (e: Exception) {
            Log.e("MediaDetails", "❌ Error launching Emby Android: ${e.message}", e)
            errorHandler.handleUnexpectedError("starting Emby playback", "com.mb.android", e)
            showMessage = context.getString(R.string.mediaDetails_embyNotFound)
        }
    
    Log.w("MediaDetails", "⚠️ Both Emby TV and Android apps failed or not found")
    return false
    }

    fun handleMediaPlayerTrigger() {
        if (isPlaying) {
            return
        }
        isPlaying = true
        when (val state = mediaDetailsState) {
            is ApiResult.Success<MediaDetails> -> {
                val media = state.data
                val configuredServerType = SharedPreferencesUtil.getMediaServerType(context)
                // Jellyfin and Emby are frequently misconfigured as each other. Prefer the type
                // learned from a previous successful playback fallback so the known-failing
                // attempt is skipped. The fallback chain below still self-corrects (and re-saves)
                // if the learned type ever goes stale.
                val mediaServerType = when (configuredServerType) {
                    MediaServerType.JELLYFIN, MediaServerType.EMBY ->
                        SharedPreferencesUtil.getDetectedMediaServerType(context) ?: configuredServerType
                    else -> configuredServerType
                }
                Log.d("MediaDetails", "🎬 Attempting playback with media server type: $mediaServerType (configured: $configuredServerType)")
                var playbackSuccessful: Boolean
                when (mediaServerType) {
                    MediaServerType.PLEX -> {
                        playbackSuccessful = tryPlexPlayback(media)
                    }

                    MediaServerType.JELLYFIN -> {
                        // Confirmed Jellyfin, but try Emby as fallback in case detection was wrong
                        Log.d("MediaDetails", "Trying Jellyfin playback (confirmed type)...")
                        playbackSuccessful = tryJellyfinPlayback(media)
                        if (!playbackSuccessful) {
                            Log.d("MediaDetails", "Jellyfin failed, trying Emby as fallback...")
                            playbackSuccessful = tryEmbyPlayback(media)
                            if (playbackSuccessful) {
                                // Detected Emby, update saved type
                                Log.d("MediaDetails", "✓ Emby playback succeeded - updating detected type to EMBY")
                                SharedPreferencesUtil.saveDetectedMediaServerType(context, MediaServerType.EMBY)
                            }
                        }
                    }

                    MediaServerType.EMBY -> {
                        // Confirmed Emby, but try Jellyfin as fallback in case detection was wrong
                        Log.d("MediaDetails", "Trying Emby playback (confirmed type)...")
                        playbackSuccessful = tryEmbyPlayback(media)
                        if (!playbackSuccessful) {
                            Log.d("MediaDetails", "Emby failed, trying Jellyfin as fallback...")
                            playbackSuccessful = tryJellyfinPlayback(media)
                            if (playbackSuccessful) {
                                // Detected Jellyfin, update saved type
                                Log.d("MediaDetails", "✓ Jellyfin playback succeeded - updating detected type to JELLYFIN")
                                SharedPreferencesUtil.saveDetectedMediaServerType(context, MediaServerType.JELLYFIN)
                            }
                        }
                    }

                    MediaServerType.NOT_CONFIGURED -> {
                        // Try all three in order
                        Log.d("MediaDetails", "Not configured - trying all media players...")
                        playbackSuccessful = tryPlexPlayback(media)
                        if (!playbackSuccessful) {
                            playbackSuccessful = tryJellyfinPlayback(media)
                        }
                        if (!playbackSuccessful) {
                            playbackSuccessful = tryEmbyPlayback(media)
                        }
                    }
                }
                if (!playbackSuccessful) {
                    errorHandler.handlePlaybackError("media", Exception("No media player found"))
                    showMessage = when (mediaServerType) {
                        MediaServerType.PLEX -> {
                            context.getString(R.string.mediaDetails_plexNotFound)
                        }

                        MediaServerType.JELLYFIN, MediaServerType.EMBY -> {
                            // Generic message for Jellyfin/Emby since we try both
                            context.getString(R.string.mediaDetails_noMediaPlayerFound)
                        }

                        else -> {
                            context.getString(R.string.mediaDetails_noMediaPlayerFound)
                        }
                    }
                }
            }

            else -> {}
        }
    }

    fun handleWatchTrailerTrigger() {
        when (val state = mediaDetailsState) {
            is ApiResult.Success<MediaDetails> -> {
                val videoId = getTrailerYouTubeVideoId(state.data.relatedVideos)
                val trailerUrl = findTrailerUrl(state.data.relatedVideos)
                if (videoId == null && trailerUrl == null) return
                if (SharedPreferencesUtil.useTrailerWebView(context)) {
                    if (videoId != null) {
                        stateManager.trailerOverlayVideoId = videoId
                    } else {
                        try {
                            val intent = Intent(Intent.ACTION_VIEW, trailerUrl!!.toUri())
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            showMessage = context.getString(R.string.mediaDetails_youTubeNotFound)
                        }
                    }
                } else {
                    try {
                        // Use full URL so YouTube app opens and plays the video (vnd.youtube:id can open app without playing)
                        val uri = when {
                            !trailerUrl.isNullOrBlank() -> trailerUrl.toUri()
                            videoId != null -> "https://www.youtube.com/watch?v=$videoId".toUri()
                            else -> return
                        }
                        val intent = Intent(Intent.ACTION_VIEW, uri)
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        showMessage = context.getString(R.string.mediaDetails_youTubeNotFound)
                    }
                }
            }
            else -> {}
        }
    }

    LaunchedEffect(showMessage) {
        if (showMessage != null) {
            delay(500.milliseconds) // Add a 500ms delay before allowing the message to be dismissed
        }
    }

    LaunchedEffect(Unit) {
        // Increment trigger when screen is composed/recomposed
        stateManager.compositionTrigger++
    }

    DisposableEffect(Unit) {
        onDispose {
            stateManager.isDisposed = true
        }
    }

    LaunchedEffect(stateManager.mediaPlayerTrigger) {
        if (stateManager.mediaPlayerTrigger > 0) {
            handleMediaPlayerTrigger()
        }
    }

    LaunchedEffect(stateManager.watchTrailerTrigger) {
        if (stateManager.watchTrailerTrigger > 0) {
            handleWatchTrailerTrigger()
        }
    }

    // Add LaunchedEffect in the main composable to reset isPlaying
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            delay(1500.milliseconds)
            isPlaying = false
        }
    }

    // Track if we just restored state to prevent auto-effects from interfering
    var hasJustRestored by remember { mutableStateOf(false) }

    // Returning to the app (e.g. from the external YouTube trailer player) can leave the details
    // screen with nothing highlighted: currentFocusArea is not saveable, so it resets to OVERVIEW —
    // which draws no highlight — and the two focus sync effects race, so the initial-focus pick can
    // be clobbered back to Overview before it is ever drawn. Reset to the screen's default action
    // button on every return so a button always shows the focus ring.
    var pendingFocusReset by remember { mutableStateOf(false) }

    // Seeder bookkeeping (used by the focus seeder further down, which lives inside the loaded-
    // details branch). Hoisted to the whole screen: kept inside that branch they would be
    // discarded every time the details state dips back through Loading, and the seeder would think
    // it had never run and re-seed the focus at the worst possible moment — while a back
    // navigation is handing it to another screen.
    //
    // Tracked by media id rather than a boolean because opening a title from Similar Movies does
    // not give us a new screen: this composable stays put and the shared view model swaps the
    // details underneath it, carrying the previous title's focus (SimilarMedia) into a screen
    // where it means nothing. Comparing against the media actually on display catches that, where
    // a per-instance flag could not.
    var seededForMediaId by remember { mutableStateOf<Int?>(null) }
    var previousFocus by remember { mutableStateOf<AppFocusState?>(null) }
    // Only a resume that follows a pause is a return to the app. Adding an observer to an
    // already-resumed lifecycle immediately replays ON_RESUME to it, so without this every details
    // screen created during ordinary navigation would look like a return from an external app and
    // re-home the focus — overriding, for example, the position restored on the way back from
    // keyword discovery.
    var sawPause by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> sawPause = true
                Lifecycle.Event.ON_RESUME -> if (sawPause) {
                    sawPause = false
                    pendingFocusReset = true
                }

                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
    
    // Clear returnState when navigating away from MediaDetails to prevent unwanted restoration
    DisposableEffect(Unit) {
        onDispose {
            // Clear the returnState when this screen is disposed (navigating away)
            // This prevents the old state from being restored when returning from MainScreen
            returnState = returnState.copy(
                isPending = false,
                focusArea = FocusArea.OVERVIEW,
                activeCarouselIndex = 0,
                scrollOffset = 0
            )
            // Debug logging removed to reduce instruction count
        }
    }
    
    // Detect a return from an in-app navigation that kept AppFocusManager pointed at the area we
    // left from (PersonScreen, keyword discovery). The focus itself needs no restoring now that
    // currentFocusArea projects AppFocusManager — but the carousel indices and scroll offset
    // restored below do, and the focus seeder must not treat this as an undecided screen.
    // returnState.isPending is what makes this a *return* rather than stale focus: it is saved
    // against this title's key just before navigating away, so a pop back to the same title
    // restores it as true. Opening a different title from Similar Movies also leaves
    // AppFocusManager on DetailsScreen(SimilarMedia), but that new title's returnState is fresh —
    // without this check the incoming screen mistook the previous title's position for its own and
    // came up with nothing highlighted.
    // Deliberately keyed off returnState.isPending alone, not off AppFocusManager. At this point in
    // a back-stack pop the manager still reads the DetailsScreen(Overview) that PersonScreen left
    // behind — the real position arrives moments later via restoreFocusState — so inspecting the
    // focus here reports "no position to restore" for the one case that has one.
    val initialFocusRestored = remember {
        if (returnState.isPending) {
            hasJustRestored = true
            isFirstEntry = false
            true
        } else {
            false
        }
    }
    
    // Restore scroll position and carousel indices when returning from navigation
    LaunchedEffect(initialFocusRestored) {
        if (initialFocusRestored) {
            // Put the highlight back where this screen left it. returnState is the only record of
            // that: AppFocusManager is app-wide and now holds whatever the screen we are returning
            // *from* chose — coming back from a title opened via Similar Movies, that is its
            // Request button, which sits off-screen above the restored scroll position and so
            // reads as no highlight at all.
            if (returnState.focusArea != FocusArea.NONE) {
                stateManager.currentFocusArea = returnState.focusArea
            }

            // Restore the active carousel index based on the focus area
            when (returnState.focusArea) {
                FocusArea.CAST -> stateManager.selectedCastIndex = returnState.activeCarouselIndex
                FocusArea.CREW -> stateManager.selectedCrewIndex = returnState.activeCarouselIndex
                FocusArea.TAGS -> stateManager.selectedTagIndex = returnState.activeCarouselIndex
                FocusArea.STUDIOS -> stateManager.selectedStudioIndex = returnState.activeCarouselIndex
                FocusArea.SIMILAR_MEDIA -> stateManager.selectedSimilarMediaIndex = returnState.activeCarouselIndex
            }
            
            // Debug logging removed to reduce instruction count
            
            // Wait for carousel LaunchedEffects to trigger their auto-scroll
            delay(100.milliseconds)
            
            // Then restore the vertical scroll position
            if (returnState.scrollOffset > 0) {
                val targetScroll = returnState.scrollOffset.coerceIn(0, scrollState.maxValue)
                scrollState.scrollTo(targetScroll)
                // Debug logging removed to reduce instruction count
            }
            
            // Clear the pending state and reset all saved values since we've restored everything
            returnState = returnState.copy(
                isPending = false,
                focusArea = FocusArea.OVERVIEW,
                activeCarouselIndex = 0,
                scrollOffset = 0
            )
            // Debug logging removed to reduce instruction count
        }
    }
    
    // The two effects that used to mirror stateManager.currentFocusArea and
    // appFocusManager.currentFocus into each other are gone: currentFocusArea is now a projection
    // of AppFocusManager (see MediaDetailsStateManager), so there is one owner, nothing to keep in
    // step, and no echo for guard flags to suppress. Clearing the highlight when the top bar or
    // another screen takes the focus is likewise automatic — the projection reads NONE.

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        // Global back suppression: consume Back while modals are open or trailer overlay is visible or within debounce window after modal Back
        val nowTs = System.currentTimeMillis()
        val shouldSuppressBack = (nowTs - stateManager.lastIssueBackKeyTime < 600) ||
                modalManager.showIssueReport || modalManager.showIssueDetails ||
                stateManager.trailerOverlayVideoId != null
        BackHandler(enabled = shouldSuppressBack) {
            when {
                stateManager.trailerOverlayVideoId != null -> {
                    stateManager.trailerOverlayVideoId = null
                }
                modalManager.showIssueReport -> {
                    modalManager.closeIssueReport()
                    stateManager.lastIssueModalCloseTime = System.currentTimeMillis()
                }
                modalManager.showIssueDetails -> {
                    modalManager.closeIssueDetails()
                    stateManager.lastIssueModalCloseTime = System.currentTimeMillis()
                }
                else -> {
                    // no-op: just consume
                }
            }
        }
        when (val details = mediaDetailsState) {
            is ApiResult.Success<MediaDetails> -> {
                val media = details.data
                val watchlistMembership by viewModel.watchlistMembership.collectAsState()
                val canRequestMedia =
                    remember(media.mediaType, viewModel.getCurrentUserPermissions()) {
                        CommonUtil.canRequest(
                            userPermissions = viewModel.getCurrentUserPermissions(),
                            mediaType = media.mediaType,
                            is4k = false
                        )
                    }
                val detailsMediaType = remember(media.mediaType, media.type) {
                    when (media.mediaType) {
                        MediaType.MOVIE -> "movie"
                        MediaType.TV -> "tv"
                        null -> if (media.type.equals("series", ignoreCase = true)) "tv" else "movie"
                    }
                }
                val mediaServerType = SharedPreferencesUtil.getMediaServerType(context)
                val showWatchlistButton = mediaServerType == MediaServerType.JELLYFIN ||
                        mediaServerType == MediaServerType.EMBY
                val isInWatchlist = remember(watchlistMembership, media.id, detailsMediaType) {
                    viewModel.isInWatchlist(media.id, detailsMediaType)
                }

                // Dynamic focus order for new action buttons
                val actionButtonStates = getActionButtonStates(
                    media = media,
                    viewModel = viewModel,
                    canRequest = canRequestMedia,
                    has4kCapability = has4kCapability,
                    hasTrailer = stateManager.hasTrailer
                )

                val mediaIssues = media.mediaInfo?.issues
                val buttons = detailsButtons(
                    context = context,
                    states = actionButtonStates,
                    has4kCapability = has4kCapability,
                    showWatchlistButton = showWatchlistButton,
                    isInWatchlist = isInWatchlist,
                    showIssueButton = hasAnyIssuePermission &&
                            stateManager.statusInfo?.let { it.isAvailable || it.isPartiallyAvailable } == true,
                    canOpenIssues = canViewIssues && !mediaIssues.isNullOrEmpty()
                )
                val buttonFocusOrder = buttons.map { it.area }

                // Where things are drawn, for Up/Down between button lines and for auto-scroll.
                // Plain maps: they are only read from key handlers and effects.
                val buttonCenters = remember { mutableMapOf<Int, Offset>() }
                val sections = remember { mutableMapOf<Int, LayoutCoordinates>() }
                val scrollContent = remember { arrayOfNulls<LayoutCoordinates>(1) }
                val studioRows = remember { mutableMapOf<Int, LayoutCoordinates>() }
                val studios = remember(media) { media.studioLinks() }
                /** Top and bottom of something on the screen, measured from the top of the page. */
                fun LayoutCoordinates?.span(): IntRange? {
                    val content = scrollContent[0]?.takeIf { it.isAttached } ?: return null
                    if (this?.isAttached != true) return null
                    val top = content.localPositionOf(this, Offset.Zero).y.roundToInt()
                    return top..top + size.height
                }

                val density = LocalDensity.current
                fun tagSpan(index: Int): IntRange? {
                    val tags = sections[FocusArea.TAGS].span() ?: return null
                    val top = tags.first +
                            (stateManager.tagPositions.firstOrNull { it.first == index }?.second?.toInt() ?: 0)
                    return top..top + with(density) { 32.dp.roundToPx() }
                }

                /** Scroll position that shows [area], at its selected [index], with the least movement. */
                fun scrollFor(area: Int, index: Int = 0): Int {
                    val span = when (area) {
                        FocusArea.OVERVIEW, in FocusArea.ACTION_BUTTONS -> return 0
                        FocusArea.SIMILAR_MEDIA -> return scrollState.maxValue
                        // Nothing focusable follows, so show the end of the page
                        FocusArea.CREW if !stateManager.hasSimilarMedia -> return scrollState.maxValue
                        FocusArea.TAGS -> tagSpan(index)
                        FocusArea.STUDIOS -> studioRows[index].span()
                        else -> sections[area].span()
                    } ?: return scrollState.value
                    return revealScroll(
                        current = scrollState.value,
                        viewport = scrollState.viewportSize,
                        top = span.first,
                        bottom = span.last,
                        margin = with(density) { 24.dp.roundToPx() },
                        max = scrollState.maxValue
                    )
                }

                /**
                 * Moves the highlight to [area], unless it is more than a screen away. Then it only
                 * scrolls towards it, so that a long overview, tag list or facts box in between is
                 * shown and not jumped over; the next press carries on from there.
                 */
                fun moveTo(area: Int, index: Int = 0) {
                    val distance = scrollFor(area, index) - scrollState.value
                    val screen = scrollState.viewportSize
                    if (abs(distance) > screen - with(density) { 48.dp.roundToPx() }) {
                        coroutineScope.launch {
                            scrollState.animateScrollToCompat(scrollState.value + distance.sign * screen / 2)
                        }
                        return
                    }
                    when (area) {
                        FocusArea.TAGS -> stateManager.selectedTagIndex = index
                        FocusArea.STUDIOS -> stateManager.selectedStudioIndex = index
                        FocusArea.CAST -> stateManager.selectedCastIndex = index
                        FocusArea.CREW -> stateManager.selectedCrewIndex = index
                        FocusArea.SIMILAR_MEDIA -> stateManager.selectedSimilarMediaIndex = index
                    }
                    stateManager.currentFocusArea = area
                }

                // The button Up returns to from the content below
                var lastFocusedButton by rememberSaveable { mutableIntStateOf(FocusArea.NONE) }

                fun focusFirstCarousel() {
                    when {
                        stateManager.hasCast -> moveTo(FocusArea.CAST)
                        stateManager.hasCrew -> moveTo(FocusArea.CREW)
                        stateManager.hasSimilarMedia -> moveTo(FocusArea.SIMILAR_MEDIA)
                    }
                }

                /** Moves to the topmost focusable section below the buttons, if there is one. */
                fun focusFirstSection() {
                    when {
                        stateManager.hasTags -> moveTo(FocusArea.TAGS)
                        studios.isNotEmpty() -> moveTo(FocusArea.STUDIOS)
                        else -> focusFirstCarousel()
                    }
                }

                fun focusButtonsFromBelow() {
                    moveTo(
                        lastFocusedButton.takeIf { it in buttonFocusOrder }
                            ?: buttonFocusOrder.lastOrNull() ?: FocusArea.OVERVIEW
                    )
                }

                /** Up from the topmost carousel: the last line of tags, the last studio, or the buttons. */
                fun focusAboveCarousels() {
                    when {
                        stateManager.hasTags ->
                            moveTo(FocusArea.TAGS, stateManager.leftmostTags.lastOrNull() ?: 0)
                        studios.isNotEmpty() -> moveTo(FocusArea.STUDIOS, studios.lastIndex)
                        else -> focusButtonsFromBelow()
                    }
                }

                /** Right from the end of a line of tags: the studio beside it, or the closest one. */
                fun focusStudioBesideTag() {
                    val tagTop = tagSpan(stateManager.selectedTagIndex)?.first ?: 0
                    moveTo(
                        FocusArea.STUDIOS,
                        studios.indices.minBy { abs((studioRows[it].span()?.first ?: 0) - tagTop) }
                    )
                }

                /** Left from a studio: the end of the line of tags beside it, or the closest one. */
                fun focusTagBesideStudio() {
                    val studioTop = studioRows[stateManager.selectedStudioIndex].span()?.first ?: 0
                    val tags = stateManager.leftmostTags
                    val line = tags.indices.minByOrNull { abs((tagSpan(tags[it])?.first ?: 0) - studioTop) } ?: return
                    moveTo(FocusArea.TAGS, (tags.getOrNull(line + 1) ?: media.keywords.orEmpty().size) - 1)
                }

                // Note: returnState.isPending restoration is now handled by initialFocusRestored mechanism above
                // Small guard window to prevent init effects from overriding restored state
                LaunchedEffect(hasJustRestored) {
                    if (hasJustRestored) {
                        // Allow time for the UI to fully settle and scroll position to be applied
                        // Extended delay to ensure auto-scroll guard stays active during scroll restoration
                        delay(500.milliseconds)
                        hasJustRestored = false

                        // Bring the restored highlight back into view. Replaying the saved pixel
                        // offset is not enough on its own: it is clamped to scrollState.maxValue,
                        // which depends on layout that is often incomplete when the offset is
                        // applied, so the page lands short of where it was left — with the
                        // highlighted row below the fold and no cursor anywhere on screen. The
                        // auto-scroll below already knows where each area belongs, so re-run it
                        // now that the screen has settled.
                        stateManager.compositionTrigger++
                    }
                }

                LaunchedEffect(buttonFocusOrder) {
                    focusManager.setButtonOrder(buttonFocusOrder)
                }

                // The screen's single focus seeder, replacing the three effects that each handled
                // one arrival path. It seeds in exactly three situations:
                //
                //  - this screen instance has never had a highlight and the focus still belongs to
                //    whatever came before it: the first navigation in, or a process restored
                //    straight onto the details route (the rebuilt AppFocusManager reads MainScreen)
                //  - the highlighted action button no longer exists: buttonFocusOrder changes as
                //    capabilities load, so REQUEST_SINGLE becomes the split REQUEST_HD/REQUEST_4K
                //    pair and the old area draws no highlight at all
                //  - pendingFocusReset: returning to the app always re-homes to the default
                //
                // What it must NOT do is treat every FocusArea.NONE as undecided. NONE only says
                // the details screen does not hold the focus — which is also true while the top bar
                // has it, and while a screen we are navigating to takes over. Seeding then would
                // snatch the focus straight back.
                LaunchedEffect(
                    appFocusManager.currentFocus,
                    buttonFocusOrder,
                    pendingFocusReset,
                    media.id,
                    stateManager.hasCast,
                    stateManager.hasCrew,
                    stateManager.hasSimilarMedia
                ) {
                    val focus = appFocusManager.currentFocus
                    // TopBarController hands control back with a bare DetailsScreen(Overview): it
                    // means "the details screen has it again", not "the user picked the overview
                    // text", so it has to be read together with where the focus came from.
                    val handedBackFromTopBar = previousFocus is AppFocusState.TopBar
                    previousFocus = focus

                    // A position restored from the back stack is this media's highlight, so the
                    // screen counts as seeded and must not be re-homed.
                    //
                    // Note this is the *only* way an inherited focus counts as ours. Marking the
                    // screen seeded merely because AppFocusManager happens to read DetailsScreen is
                    // wrong: opening a title from Similar Movies arrives with the previous title's
                    // DetailsScreen(SimilarMedia) still set, and accepting that left the new screen
                    // highlighting a carousel it never chose — which then dragged the auto-scroll
                    // down to that carousel instead of opening at the top.
                    if (initialFocusRestored) seededForMediaId = media.id

                    if (returnState.isPending || hasJustRestored) return@LaunchedEffect

                    // Only the destination actually on top may claim the focus. A details screen
                    // being left behind still composes (and a recreated one may run this effect for
                    // the first time) while the screen taking over is already current — seeding
                    // then would drag the focus back out of it.
                    if (navController.currentDestination?.route?.startsWith("details") != true) {
                        return@LaunchedEffect
                    }

                    // Never pull focus out from under an open overlay or modal
                    if (stateManager.trailerOverlayVideoId != null ||
                        modalManager.showRequestModal ||
                        modalManager.showRequestActionModal ||
                        modalManager.showIssueReport ||
                        modalManager.showIssueDetails
                    ) return@LaunchedEffect

                    // The top bar owns the focus concurrently with this screen, by design.
                    if (focus is AppFocusState.TopBar) return@LaunchedEffect

                    val area = stateManager.currentFocusArea
                    val focusedButtonIsGone =
                        area in FocusArea.ACTION_BUTTONS && area !in buttonFocusOrder
                    // No highlight has been established for the media currently on display.
                    // Whatever AppFocusManager reads belongs to whatever came before it — the
                    // screen we navigated from, the previous title when Similar Movies swapped the
                    // details underneath us, or a process that died behind an external app.
                    val neverSeeded = seededForMediaId != media.id
                    val returnedFromTopBar = handedBackFromTopBar && area == FocusArea.OVERVIEW
                    if (!pendingFocusReset && !focusedButtonIsGone && !neverSeeded &&
                        !returnedFromTopBar
                    ) {
                        return@LaunchedEffect
                    }

                    // Top-most action button -> top-most carousel. Nothing focusable yet means the
                    // capability-driven buttons are still resolving; the keys above re-run this
                    // once they land, so leave the screen unhighlighted rather than settling on
                    // the overview and never re-homing.
                    when {
                        buttonFocusOrder.isNotEmpty() ->
                            stateManager.currentFocusArea = buttonFocusOrder.first()

                        stateManager.hasCast -> {
                            stateManager.selectedCastIndex = 0
                            stateManager.currentFocusArea = FocusArea.CAST
                        }

                        stateManager.hasCrew -> {
                            stateManager.selectedCrewIndex = 0
                            stateManager.currentFocusArea = FocusArea.CREW
                        }

                        stateManager.hasSimilarMedia -> {
                            stateManager.selectedSimilarMediaIndex = 0
                            stateManager.currentFocusArea = FocusArea.SIMILAR_MEDIA
                        }

                        else -> return@LaunchedEffect
                    }
                    seededForMediaId = media.id
                    pendingFocusReset = false
                }

                // Handle ISSUE button activation and modal routing (unified manager)
                val internalMediaId = media.mediaInfo?.id ?: -1
                if (modalManager.showIssueReport) {
                    if (internalMediaId == -1) {
                        Log.w(
                            "MediaDetails",
                            "⚠️ media.mediaInfo.id is null; issue report submit may fail because Seerr internal media ID is unavailable"
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(1000f)
                    ) {
                        IssueReportModal(
                            isVisible = modalManager.showIssueReport,
                            mediaId = internalMediaId,
                            isSeries = (media.mediaType?.name?.equals(
                                "tv",
                                ignoreCase = true
                            ) == true),
                            onBackKeyDown = {
                                stateManager.lastIssueBackKeyTime = System.currentTimeMillis()
                            },
                            onClose = {
                                modalManager.closeIssueReport()
                                stateManager.lastIssueModalCloseTime = System.currentTimeMillis()
                                // Restore focus via saved area
                                stateManager.currentFocusArea =
                                    modalManager.lastFocusedArea.takeIf { it != -1 }
                                        ?: FocusArea.OVERVIEW
                            },
                            onSuccess = {
                                refreshManager.handleIssueSuccess(
                                    context = context,
                                    viewModel = viewModel,
                                    mediaId = mediaId,
                                    mediaType = mediaType,
                                    setMessage = { showMessage = it }
                                )
                            }
                        )
                    }
                }

                // IssueDetails is managed by modalManager
                if (modalManager.showIssueDetails) {
                    // Use existing data - no need to force refresh as MediaDownloadStatus handles polling
                    // The issues data is already available from the current mediaDetailsState
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(1000f)
                    ) {
                        IssueDetailsModal(
                            isVisible = modalManager.showIssueDetails,
                            issues = media.mediaInfo?.issues,
                            onBackKeyDown = {
                                stateManager.lastIssueBackKeyTime = System.currentTimeMillis()
                            },
                            onClose = {
                                modalManager.closeIssueDetails()
                                stateManager.lastIssueModalCloseTime = System.currentTimeMillis()
                                stateManager.currentFocusArea =
                                    modalManager.lastFocusedArea.takeIf { it != -1 }
                                        ?: FocusArea.OVERVIEW
                            },
                            onCreateNewIssue = {
                                modalManager.closeIssueDetails()
                                modalManager.openIssueReport(stateManager.currentFocusArea)
                            },
                            onRefresh = {
                                // One-shot refresh after a successful comment add to update issue thread
                                viewModel.forceRefreshMediaDetails(mediaId, mediaType)
                            },
                            canCreateIssues = canCreateIssues
                        )
                    }
                }

                // Register MediaDetails with centralized DpadController using original business logic
                val dpadConfig = rememberStableDpadConfig(createMediaDetailsDpadConfig(
                    route = "details",
                    focusManager = appFocusManager,
                    onUp = {
                        // Original business logic for Up navigation
                        if (BuildConfig.DEBUG) {
                            Log.d(
                                "MediaDetails",
                                "🔄 onUp called, stateManager.currentFocusArea: $stateManager.currentFocusArea"
                            )
                        }
                        when (stateManager.currentFocusArea) {
                            FocusArea.OVERVIEW -> {
                                // Navigate to TopBar when at the top of details
                                appFocusManager.setFocus(AppFocusState.TopBar(TopBarFocus.Search))
                            }

                            in FocusArea.ACTION_BUTTONS -> {
                                val above = buttonOnNextLine(
                                    stateManager.currentFocusArea, buttonFocusOrder, buttonCenters, down = false
                                )
                                if (above != null) {
                                    stateManager.currentFocusArea = above
                                } else {
                                    appFocusManager.setFocus(AppFocusState.TopBar(TopBarFocus.Search))
                                }
                            }

                            FocusArea.TAGS -> {
                                if (stateManager.hasTags) {
                                    val currentRowIndex =
                                        stateManager.leftmostTags.indexOfLast { it <= stateManager.selectedTagIndex }
                                    if (currentRowIndex > 0) {
                                        val previousRowStart =
                                            stateManager.leftmostTags[currentRowIndex - 1]
                                        val offset =
                                            stateManager.selectedTagIndex - stateManager.leftmostTags[currentRowIndex]
                                        stateManager.selectedTagIndex =
                                            (previousRowStart + offset).coerceAtMost(stateManager.leftmostTags[currentRowIndex] - 1)
                                    } else {
                                        focusButtonsFromBelow()
                                    }
                                } else {
                                    focusButtonsFromBelow()
                                }
                            }

                            FocusArea.STUDIOS -> {
                                if (stateManager.selectedStudioIndex > 0) {
                                    stateManager.selectedStudioIndex--
                                } else {
                                    focusButtonsFromBelow()
                                }
                            }

                            FocusArea.CAST -> {
                                focusAboveCarousels()
                            }

                            FocusArea.CREW -> {
                                if (stateManager.hasCast) {
                                    stateManager.currentFocusArea = FocusArea.CAST
                                    stateManager.selectedCastIndex = 0
                                } else {
                                    focusAboveCarousels()
                                }
                            }

                            FocusArea.FOURK_REGULAR_OPTION -> {
                                // Navigate up to close the modal and return to request button
                                Log.d(
                                    "MediaDetails",
                                    "🔄 FOURK_REGULAR_OPTION Up navigation - closing modal, returning to request button"
                                )
                                stateManager.currentFocusArea = buttonFocusOrder.find {
                                    it == FocusArea.REQUEST_HD || it == FocusArea.REQUEST_SINGLE
                                } ?: FocusArea.OVERVIEW
                            }

                            FocusArea.FOURK_4K_OPTION -> {
                                // Navigate up to close the modal and return to request button
                                Log.d(
                                    "MediaDetails",
                                    "🔄 FOURK_4K_OPTION Up navigation - closing modal, returning to request button"
                                )
                                stateManager.currentFocusArea = buttonFocusOrder.find {
                                    it == FocusArea.REQUEST_4K || it == FocusArea.REQUEST_SINGLE
                                } ?: FocusArea.OVERVIEW
                            }

                            FocusArea.SIMILAR_MEDIA -> {
                                if (stateManager.hasCrew) {
                                    stateManager.currentFocusArea = FocusArea.CREW
                                    stateManager.selectedCrewIndex = 0
                                } else if (stateManager.hasCast) {
                                    stateManager.currentFocusArea = FocusArea.CAST
                                    stateManager.selectedCastIndex = 0
                                } else {
                                    focusAboveCarousels()
                                }
                            }

                            else -> {}
                        }
                    },
                    onDown = {
                        // Check if user is navigating from TopBar back to MediaDetails
                        val currentFocus = appFocusManager.currentFocus
                        // Debug logging removed to reduce instruction count
                        if (currentFocus is AppFocusState.TopBar) {
                            // User is coming from TopBar, navigate to first available action button or Overview
                            // (the assignment writes straight through to AppFocusManager)
                            stateManager.currentFocusArea =
                                if (buttonFocusOrder.isNotEmpty()) buttonFocusOrder.first() else FocusArea.OVERVIEW
                            return@createMediaDetailsDpadConfig
                        }

                        // Original business logic for Down navigation
                        when (stateManager.currentFocusArea) {
                            FocusArea.OVERVIEW -> focusFirstSection()

                            in FocusArea.ACTION_BUTTONS -> {
                                val below = buttonOnNextLine(
                                    stateManager.currentFocusArea, buttonFocusOrder, buttonCenters, down = true
                                )
                                if (below != null) {
                                    stateManager.currentFocusArea = below
                                } else {
                                    lastFocusedButton = stateManager.currentFocusArea
                                    focusFirstSection()
                                }
                            }

                            FocusArea.TAGS -> {
                                val currentRowIndex =
                                    stateManager.leftmostTags.indexOfLast { it <= stateManager.selectedTagIndex }
                                if (currentRowIndex < stateManager.leftmostTags.size - 1) {
                                    val nextRowStart =
                                        stateManager.leftmostTags[currentRowIndex + 1]
                                    val offset =
                                        stateManager.selectedTagIndex - stateManager.leftmostTags[currentRowIndex]
                                    stateManager.selectedTagIndex =
                                        (nextRowStart + offset).coerceAtMost(
                                            (media.keywords?.size ?: 0) - 1
                                        )
                                } else {
                                    focusFirstCarousel()
                                }
                            }

                            FocusArea.STUDIOS -> {
                                if (stateManager.selectedStudioIndex < studios.lastIndex) {
                                    stateManager.selectedStudioIndex++
                                } else {
                                    focusFirstCarousel()
                                }
                            }

                            FocusArea.CAST -> {
                                // Down from CAST goes to CREW (if present), otherwise SIMILAR
                                if (stateManager.hasCrew) {
                                    stateManager.currentFocusArea = FocusArea.CREW
                                    stateManager.selectedCrewIndex = 0
                                } else if (stateManager.hasSimilarMedia) {
                                    stateManager.currentFocusArea = FocusArea.SIMILAR_MEDIA
                                    stateManager.selectedSimilarMediaIndex = 0
                                }
                            }

                            FocusArea.CREW -> {
                                // Down from CREW goes to SIMILAR if present
                                if (stateManager.hasSimilarMedia) {
                                    stateManager.currentFocusArea = FocusArea.SIMILAR_MEDIA
                                    stateManager.selectedSimilarMediaIndex = 0
                                }
                            }

                            else -> {}
                        }
                    },
                    onLeft = {
                        // Original business logic for Left navigation
                        when (stateManager.currentFocusArea) {
                            FocusArea.TAGS -> {
                                if (stateManager.selectedTagIndex > 0) {
                                    stateManager.selectedTagIndex--
                                }
                            }

                            FocusArea.STUDIOS -> if (stateManager.hasTags) focusTagBesideStudio()

                            FocusArea.CAST -> {
                                if (stateManager.selectedCastIndex > 0) {
                                    stateManager.selectedCastIndex--
                                }
                            }

                            FocusArea.CREW -> {
                                if (stateManager.selectedCrewIndex > 0) {
                                    stateManager.selectedCrewIndex--
                                }
                            }

                            FocusArea.SIMILAR_MEDIA -> {
                                if (stateManager.selectedSimilarMediaIndex > 0) {
                                    stateManager.selectedSimilarMediaIndex--
                                }
                            }

                            in FocusArea.ACTION_BUTTONS -> {
                                buttonFocusOrder.getOrNull(
                                    buttonFocusOrder.indexOf(stateManager.currentFocusArea) - 1
                                )?.let { stateManager.currentFocusArea = it }
                            }

                            else -> {}
                        }
                    },
                    onRight = {
                        // Original business logic for Right navigation
                        when (stateManager.currentFocusArea) {
                            in FocusArea.ACTION_BUTTONS -> {
                                buttonFocusOrder.getOrNull(
                                    buttonFocusOrder.indexOf(stateManager.currentFocusArea) + 1
                                )?.let { stateManager.currentFocusArea = it }
                            }

                            FocusArea.TAGS -> {
                                val next = stateManager.selectedTagIndex + 1
                                val isLineEnd = next in stateManager.leftmostTags ||
                                        next >= (media.keywords?.size ?: 0)
                                when {
                                    isLineEnd && studios.isNotEmpty() -> focusStudioBesideTag()
                                    next < (media.keywords?.size ?: 0) -> stateManager.selectedTagIndex = next
                                }
                            }

                            FocusArea.CAST -> {
                                if (stateManager.selectedCastIndex < (media.credits.cast.size) - 1) {
                                    stateManager.selectedCastIndex++
                                }
                            }

                            FocusArea.CREW -> {
                                if (stateManager.selectedCrewIndex < (media.credits.crew.size) - 1) {
                                    stateManager.selectedCrewIndex++
                                }
                            }

                            FocusArea.SIMILAR_MEDIA -> {
                                if (stateManager.selectedSimilarMediaIndex < stateManager.similarMediaItems.size - 1) {
                                    stateManager.selectedSimilarMediaIndex++
                                }
                            }

                            else -> {}
                        }
                    },
                    onEnter = {
                        // Original business logic for Enter key with debouncing
                        val now = System.currentTimeMillis()
                        val sinceNav = now - stateManager.lastScreenNavigationTime
                        if (sinceNav < 300) {
                            Log.d(
                                "MediaDetails",
                                "⏸️ Enter ignored globally (since navigation ${sinceNav}ms < 300ms), focus=$stateManager.currentFocusArea"
                            )
                            return@createMediaDetailsDpadConfig
                        }

                        Log.d(
                            "MediaDetails",
                            "🎯 Enter key pressed - stateManager.currentFocusArea: $stateManager.currentFocusArea"
                        )

                        when (stateManager.currentFocusArea) {
                            FocusArea.PLAY -> {
                                // Check if enough time has passed since screen navigation to prevent Enter key from previous screen
                                val currentTime = System.currentTimeMillis()
                                val timeSinceNavigation =
                                    currentTime - stateManager.lastScreenNavigationTime

                                if (timeSinceNavigation > 300) {
                                    Log.d(
                                        "MediaDetails",
                                        "✅ Enter key accepted for PLAY_BUTTON (navigation: ${timeSinceNavigation}ms)"
                                    )
                                    triggerMediaPlayer()
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ Enter key ignored for PLAY_BUTTON (navigation: ${timeSinceNavigation}ms < 300ms)"
                                    )
                                }
                            }

                            FocusArea.CAST -> {
                                // Check if enough time has passed since screen navigation to prevent Enter key from previous screen
                                val currentTime = System.currentTimeMillis()
                                val timeSinceNavigation =
                                    currentTime - stateManager.lastScreenNavigationTime

                                if (timeSinceNavigation > 300) {
                                    Log.d(
                                        "MediaDetails",
                                        "✅ Enter key accepted for CAST (navigation: ${timeSinceNavigation}ms)"
                                    )
                                    // Save return state before navigating to cast person
                                    // Debug logging removed to reduce instruction count
                                    returnState = returnState.copy(
                                        isPending = true,
                                        focusArea = FocusArea.CAST,
                                        activeCarouselIndex = stateManager.selectedCastIndex,
                                        scrollOffset = scrollState.value
                                    )
                                    navigationManager.navigateToPerson(media.credits.cast[stateManager.selectedCastIndex].id.toString())
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ Enter key ignored for CAST (navigation: ${timeSinceNavigation}ms < 300ms)"
                                    )
                                }
                            }

                            FocusArea.CREW -> {
                                // Check if enough time has passed since screen navigation to prevent Enter key from previous screen
                                val currentTime = System.currentTimeMillis()
                                val timeSinceNavigation =
                                    currentTime - stateManager.lastScreenNavigationTime

                                if (timeSinceNavigation > 300) {
                                    Log.d(
                                        "MediaDetails",
                                        "✅ Enter key accepted for CREW (navigation: ${timeSinceNavigation}ms)"
                                    )
                                    // Ensure AppFocusManager is synced with Crew focus before navigation
                                    appFocusManager.setFocus(AppFocusState.DetailsScreen(DetailsFocusState.Crew))
                                    // Debug logging removed to reduce instruction count
                                    
                                    // Save return state before navigating to crew person
                                    // Note: scrollOffset was already saved by auto-scroll logic, don't override it
                                    // Debug logging removed to reduce instruction count
                                    returnState = returnState.copy(
                                        isPending = true,
                                        focusArea = FocusArea.CREW,
                                        activeCarouselIndex = stateManager.selectedCrewIndex
                                        // scrollOffset already saved by auto-scroll logic
                                    )
                                    navigationManager.navigateToPerson(media.credits.crew[stateManager.selectedCrewIndex].id.toString())
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ Enter key ignored for CREW (navigation: ${timeSinceNavigation}ms < 300ms)"
                                    )
                                }
                            }

                            FocusArea.STUDIOS -> {
                                studios.getOrNull(stateManager.selectedStudioIndex)?.let { studio ->
                                    returnState = returnState.copy(
                                        isPending = true,
                                        focusArea = FocusArea.STUDIOS,
                                        activeCarouselIndex = stateManager.selectedStudioIndex,
                                        scrollOffset = scrollState.value
                                    )
                                    navigationManager.navigateToMediaDiscovery(
                                        studio.type, studio.id.toString(), studio.name, studio.logoPath ?: ""
                                    )
                                }
                            }

                            FocusArea.REQUEST_HD -> {
                                // Ensure the request tier is correctly set before opening the modal
                                stateManager.is4kRequest = false
                                modalManager.openRequest(stateManager.currentFocusArea, false, null)
                            }

                            FocusArea.REQUEST_4K -> {
                                // Ensure the request tier is correctly set before opening the modal
                                stateManager.is4kRequest = true
                                modalManager.openRequest(stateManager.currentFocusArea, true, null)
                            }

                            FocusArea.REQUEST_SINGLE -> {
                                // The single button is the 4K one when only 4K can be requested
                                // (e.g. HD already available); it used to always open an HD request.
                                val request = actionButtonStates["request"]
                                val is4k = isSingleRequestFourK(
                                    request?.leftTier ?: request?.singleTier,
                                    request?.rightTier
                                )
                                stateManager.is4kRequest = is4k
                                modalManager.openRequest(stateManager.currentFocusArea, is4k, null)
                            }

                            FocusArea.MANAGE_HD -> {
                                modalManager.openRequestAction(
                                    stateManager.currentFocusArea,
                                    false,
                                    null
                                )
                            }

                            FocusArea.MANAGE_4K -> {
                                modalManager.openRequestAction(
                                    stateManager.currentFocusArea,
                                    true,
                                    null
                                )
                            }

                            FocusArea.MANAGE_SINGLE -> {
                                // Handle single manage button - determine tier based on which request exists
                                val (regularRequest, fourKRequest) = viewModel.getRequestsForMedia(
                                    mediaId.toInt()
                                )
                                stateManager.is4kRequest =
                                    fourKRequest != null && regularRequest == null
                                Log.d(
                                    "MediaDetailsButtons",
                                    "enter: MANAGE_SINGLE resolved stateManager.is4kRequest=${stateManager.is4kRequest} (hd=${regularRequest != null}, 4k=${fourKRequest != null})"
                                )
                                modalManager.openRequestAction(
                                    stateManager.currentFocusArea,
                                    stateManager.is4kRequest,
                                    null
                                )
                            }

                            FocusArea.WATCHLIST_ACTION -> {
                                coroutineScope.launch {
                                    val watchlistResult = if (isInWatchlist) {
                                        viewModel.removeFromWatchlist(media.id, detailsMediaType)
                                    } else {
                                        viewModel.addToWatchlist(
                                            tmdbId = media.id,
                                            mediaType = detailsMediaType,
                                            title = media.title ?: media.name
                                        )
                                    }
                                    when (watchlistResult) {
                                        is ApiResult.Success -> {
                                            showMessage = if (isInWatchlist) {
                                                context.getString(R.string.watchlist_removed_success)
                                            } else {
                                                context.getString(R.string.watchlist_added_success)
                                            }
                                        }
                                        is ApiResult.Error -> {
                                            showMessage = context.getString(R.string.watchlist_update_failed)
                                        }
                                        is ApiResult.Loading -> {}
                                    }
                                }
                            }

                            FocusArea.TRAILER -> {
                                // Check if enough time has passed since screen navigation to prevent Enter key from previous screen
                                val currentTime = System.currentTimeMillis()
                                val timeSinceNavigation =
                                    currentTime - stateManager.lastScreenNavigationTime

                                if (timeSinceNavigation > 300) {
                                    Log.d(
                                        "MediaDetails",
                                        "✅ Enter key accepted for TRAILER (navigation: ${timeSinceNavigation}ms)"
                                    )
                                    triggerWatchTrailer()
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ Enter key ignored for TRAILER (navigation: ${timeSinceNavigation}ms < 300ms)"
                                    )
                                }
                            }

                            FocusArea.ISSUE -> {
                                // Check if enough time has passed since screen navigation to prevent Enter key from previous screen
                                val currentTime = System.currentTimeMillis()
                                val timeSinceNavigation =
                                    currentTime - stateManager.lastScreenNavigationTime

                                if (timeSinceNavigation > 300) {
                                    Log.d(
                                        "MediaDetails",
                                        "✅ Enter key accepted for ISSUE (navigation: ${timeSinceNavigation}ms)"
                                    )
                                    val issues = media.mediaInfo?.issues
                                    when {
                                        // If user can view and issues exist, show details
                                        canViewIssues && !issues.isNullOrEmpty() -> {
                                            modalManager.openIssueDetails(stateManager.currentFocusArea)
                                        }
                                        // If user can create, open report modal
                                        canCreateIssues -> {
                                            modalManager.openIssueReport(stateManager.currentFocusArea)
                                        }
                                        // This shouldn't happen if button visibility is correct, but handle gracefully
                                        else -> {
                                            Log.w("MediaDetails", "ISSUE button pressed but user lacks permissions")
                                        }
                                    }
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ Enter key ignored for ISSUE (navigation: ${timeSinceNavigation}ms < 300ms)"
                                    )
                                }
                            }

                            FocusArea.TAGS -> {
                                // Check if enough time has passed since screen navigation to prevent Enter key from previous screen
                                val currentTime = System.currentTimeMillis()
                                val timeSinceNavigation =
                                    currentTime - stateManager.lastScreenNavigationTime

                                if (timeSinceNavigation > 300) {
                                    val keyword =
                                        media.keywords?.getOrNull(stateManager.selectedTagIndex)
                                    if (keyword != null) {
                                        Log.d(
                                            "MediaDetails",
                                            "✅ Enter key accepted for TAGS (navigation: ${timeSinceNavigation}ms)"
                                        )
                                        val encodedKeywordText =
                                            java.net.URLEncoder.encode(keyword.name, "UTF-8")
                                        val type = when (media.mediaType) {
                                            MediaType.MOVIE -> "MOVIE_KEYWORDS"
                                            MediaType.TV -> "TV_KEYWORDS"
                                            else -> "SEARCH"
                                        }
                                        navigationManager.navigateToKeywordDiscovery(
                                            type = type,
                                            keywordId = keyword.id.toString(),
                                            keywordText = encodedKeywordText
                                        )
                                    }
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ Enter key ignored for TAGS (navigation: ${timeSinceNavigation}ms < 300ms)"
                                    )
                                }
                            }

                            FocusArea.FOURK_4K_OPTION -> {
                                // Add debouncing to prevent Enter key from being processed immediately after modal opens
                                val currentTime = System.currentTimeMillis()
                                val timeSinceModalOpen =
                                    currentTime - stateManager.last4kModalOpenTime

                                if (timeSinceModalOpen > 300) { // 300ms debouncing for 4K modal (increased for OS key clearing)
                                    Log.d(
                                        "MediaDetails",
                                        "🎯 FOURK_4K_OPTION selected - closing modal, setting stateManager.is4kRequest=true and triggering request (debounced: ${timeSinceModalOpen}ms)"
                                    )
                                    stateManager.is4kRequest = true
                                    // Open request modal directly for 4K
                                    modalManager.openRequest(
                                        stateManager.currentFocusArea,
                                        true,
                                        null
                                    )
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ FOURK_4K_OPTION Enter key ignored - too soon after modal open (${timeSinceModalOpen}ms)"
                                    )
                                }
                            }

                            FocusArea.FOURK_REGULAR_OPTION -> {
                                // Add debouncing to prevent Enter key from being processed immediately after modal opens
                                val currentTime = System.currentTimeMillis()
                                val timeSinceModalOpen =
                                    currentTime - stateManager.last4kModalOpenTime

                                if (timeSinceModalOpen > 300) { // 300ms debouncing for 4K modal (increased for OS key clearing)
                                    Log.d(
                                        "MediaDetails",
                                        "🎯 FOURK_REGULAR_OPTION selected - closing modal, setting stateManager.is4kRequest=false and triggering request (debounced: ${timeSinceModalOpen}ms)"
                                    )
                                    stateManager.is4kRequest = false
                                    // Open request modal directly for regular tier
                                    modalManager.openRequest(
                                        stateManager.currentFocusArea,
                                        false,
                                        null
                                    )
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ FOURK_REGULAR_OPTION Enter key ignored - too soon after modal open (${timeSinceModalOpen}ms)"
                                    )
                                }
                            }

                            FocusArea.SIMILAR_MEDIA -> {
                                // Check if enough time has passed since screen navigation to prevent Enter key from previous screen
                                val currentTime = System.currentTimeMillis()
                                val timeSinceNavigation =
                                    currentTime - stateManager.lastScreenNavigationTime

                                if (timeSinceNavigation > 300) {
                                    Log.d(
                                        "MediaDetails",
                                        "✅ Enter key accepted for SIMILAR_MEDIA (navigation: ${timeSinceNavigation}ms)"
                                    )
                                    val selectedMedia =
                                        stateManager.similarMediaItems.getOrNull(stateManager.selectedSimilarMediaIndex)
                                    if (selectedMedia != null) {
                                        // Ensure AppFocusManager is synced with SimilarMedia focus before navigation
                                        appFocusManager.setFocus(AppFocusState.DetailsScreen(DetailsFocusState.SimilarMedia))
                                        // Debug logging removed to reduce instruction count
                                        
                                        // Save return state before navigating to similar media details
                                        // Note: scrollOffset was already saved by auto-scroll logic, don't override it
                                        // Debug logging removed to reduce instruction count
                                        returnState = returnState.copy(
                                            isPending = true,
                                            focusArea = FocusArea.SIMILAR_MEDIA,
                                            activeCarouselIndex = stateManager.selectedSimilarMediaIndex
                                            // scrollOffset already saved by auto-scroll logic
                                        )
                                        // Stack the new title on top of this one so Back returns
                                        // here — and to the position saved in returnState above —
                                        // rather than unwinding to the main menu.
                                        navigationManager.navigateToDetails(
                                            selectedMedia.id.toString(),
                                            selectedMedia.mediaType,
                                            singleTop = false
                                        )
                                    }
                                } else {
                                    Log.d(
                                        "MediaDetails",
                                        "⏸️ Enter key ignored for SIMILAR_MEDIA (navigation: ${timeSinceNavigation}ms < 300ms)"
                                    )
                                }
                            }

                            else -> {}
                        }
                    },
                    onBack = {
                        // Debounce global Back handling immediately after an issue modal closes
                        val now = System.currentTimeMillis()
                        if (now - stateManager.lastIssueModalCloseTime < 600) {
                            return@createMediaDetailsDpadConfig
                        }
                        // Also ignore back if a modal just received Back key down to prevent race during close
                        if (now - stateManager.lastIssueBackKeyTime < 600) {
                            return@createMediaDetailsDpadConfig
                        }
                        // Don't handle BACK for issue modals - let them handle it themselves
                        // Only handle BACK for the main MediaDetails screen
                        if (!modalManager.showIssueReport && !modalManager.showIssueDetails) {
                            // Clear AppFocusManager state when navigating back to MainScreen
                            // This prevents unwanted state restoration when returning to MediaDetails from MainScreen
                            appFocusManager.clearSavedStates()
                            // Debug logging removed to reduce instruction count
                            if (onExternalBack?.invoke() != true) {
                                navController.popBackStack()
                            }
                        }
                        // Note: Issue modals handle their own BACK button events via BackHandler
                    }
                ))

                LaunchedEffect(dpadConfig) {
                    dpadController.registerScreen(dpadConfig)
                }

                // First entry only: start at the top of the page. Choosing what to highlight — and
                // correcting it when capability-driven buttons resolve, which this used to do on a
                // fixed 150ms delay — belongs to the seeder above, which is driven by the button
                // order actually changing rather than by a timer.
                LaunchedEffect(isFirstEntry) {
                    if (!isFirstEntry) return@LaunchedEffect
                    if (returnState.isPending) return@LaunchedEffect
                    if (hasJustRestored || initialFocusRestored) return@LaunchedEffect

                    scrollState.scrollTo(0)
                    isFirstEntry = false
                }

                LaunchedEffect(stateManager.mediaPlayerTrigger) {
                    if (stateManager.mediaPlayerTrigger > 0) {
                        handleMediaPlayerTrigger()
                    }
                }

                var titleScrolledAway by remember { mutableStateOf(false) }

                // Backdrop
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF121827)) // Fallback background color
                ) {
                    // Backdrop image
                    if (!media.backdropPath.isNullOrBlank()) {
                        AsyncImage(
                            // Same size and cache keys as the home backdrop (MainScreen's
                            // MediaBackdrop), so opening a title from home reuses that image.
                            model = ImageRequest.Builder(context)
                                .data("https://image.tmdb.org/t/p/w1280${media.backdropPath}")
                                .memoryCacheKey("backdrop_${media.backdropPath}")
                                .diskCacheKey("backdrop_${media.backdropPath}")
                                .build(),
                            contentDescription = null,
                            imageLoader = imageLoader,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Gradient overlay
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color(0xFF121827).copy(alpha = 0.65f),
                                    0.36f to Color(0xFF121827).copy(alpha = 0.8f),
                                    0.7f to Color(0xFF121827).copy(alpha = 0.95f),
                                    1f to Color(0xFF121827)
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = SCREEN_TOP_MARGIN + 42.dp) // Push content below the top bar
                            .verticalScroll(scrollState)
                            .focusRequester(focusRequester)
                            .focusable()
                            .onGloballyPositioned {
                                scrollContent[0] = it
                                stateManager.isCompositionReady = true
                            }
                    ) {
                        // Load server configuration when the screen loads to enable 4K capability detection
                        LaunchedEffect(media.mediaType) {
                            if (returnState.isPending) return@LaunchedEffect
                            if (hasJustRestored) return@LaunchedEffect
                            media.mediaType?.let { mediaType ->
                                // Record the time when this screen loads to prevent Enter key events from previous screen
                                stateManager.lastScreenNavigationTime = System.currentTimeMillis()
                                Log.d(
                                    "MediaDetails",
                                    "🔄 Loading server configuration for media type: $mediaType"
                                )
                                viewModel.getDataForMediaType(mediaType.toString())

                                // Wait a bit for the data to load and then log the result
                                delay(100.milliseconds)
                                when (mediaType) {
                                    MediaType.MOVIE -> {
                                        val radarrServers = radarrData?.allServers
                                        Log.d(
                                            "MediaDetails",
                                            "📡 RADARR servers loaded: ${radarrServers?.size ?: 0} servers, 4K capable: ${radarrServers?.any { it.server.is4k } ?: false}")
                                    }

                                    MediaType.TV -> {
                                        val sonarrServers = sonarrData?.allServers
                                        Log.d(
                                            "MediaDetails",
                                            "📡 SONARR servers loaded: ${sonarrServers?.size ?: 0} servers, 4K capable: ${sonarrServers?.any { it.server.is4k } ?: false}")
                                    }
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = SCREEN_MARGIN, top = 8.dp, end = SCREEN_MARGIN)
                        ) {
                            // Poster, title and buttons. Drawn above the overview, which the
                            // tooltip of a focused button overlaps.
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Top)
                                        .size(150.dp, 225.dp)
                                ) {
                                    val mediaForCard = remember(media) {
                                        Media(
                                            id = media.id,
                                            mediaType = media.mediaType?.name?.lowercase()
                                                ?: "",
                                            title = media.title ?: "",
                                            name = media.name ?: "",
                                            posterPath = media.posterPath ?: "",
                                            backdropPath = media.backdropPath ?: "",
                                            overview = media.overview,
                                            mediaInfo = media.mediaInfo?.copy() // Create a copy to avoid reference issues
                                        )
                                    }
                                    MediaCard(
                                        mediaContent = mediaForCard,
                                        context = context,
                                        imageLoader = imageLoader,
                                        isSelected = false,
                                        cardWidth = 150.dp,
                                        cardHeight = 225.dp,
                                        showDownloadProgress = false,
                                        showBadges = false,
                                        // The card has 5dp of padding around the poster
                                        modifier = Modifier.requiredSize(160.dp, 235.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(22.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    MediaDetailsTitle(
                                        media = media,
                                        statusInfo = stateManager.statusInfo,
                                        showFourKStatus = has4kCapability,
                                        titleModifier = Modifier.onGloballyPositioned {
                                            // The bounds are clipped to the scroll area
                                            titleScrolledAway = it.boundsInRoot().isEmpty
                                        }
                                    )
                                    MediaDetailsActionButtons(
                                        buttons = buttons,
                                        currentFocusArea = stateManager.currentFocusArea,
                                        onButtonPlaced = { area, center -> buttonCenters[area] = center },
                                        modifier = Modifier.padding(top = 15.dp, bottom = 5.dp)
                                    )
                                }
                            }
                            MediaDetailsContentLayout(
                                media = media,
                                viewModel = viewModel,
                                currentFocusArea = stateManager.currentFocusArea,
                                hasTags = stateManager.hasTags,
                                onLeftmostTagsUpdated = { stateManager.leftmostTags = it },
                                onTagPositionsUpdated = { stateManager.tagPositions = it },
                                onSectionPlaced = { area, coordinates -> sections[area] = coordinates },
                                selectedTagIndex = stateManager.selectedTagIndex,
                                selectedStudioIndex = stateManager.selectedStudioIndex,
                                onStudioPlaced = { index, coordinates -> studioRows[index] = coordinates },
                                modifier = Modifier.padding(top = 23.dp)
                            )
                        }

                        // Cast, Crew, and Similar Media Carousels
                        MediaDetailsCarousels(
                            media = media,
                            viewModel = viewModel,
                            imageLoader = imageLoader,
                            currentFocusArea = stateManager.currentFocusArea,
                            hasCast = stateManager.hasCast,
                            hasCrew = stateManager.hasCrew,
                            hasSimilarMedia = stateManager.hasSimilarMedia,
                            similarMediaItems = stateManager.similarMediaItems,
                            selectedCastIndex = stateManager.selectedCastIndex,
                            selectedCrewIndex = stateManager.selectedCrewIndex,
                            selectedSimilarMediaIndex = stateManager.selectedSimilarMediaIndex,
                            onCastCountUpdate = { stateManager.castCount = it },
                            onCrewCountUpdate = { stateManager.crewCount = it },
                            navigationManager = navigationManager,
                            coroutineScope = coroutineScope,
                            context = context,
                            onSectionPlaced = { area, coordinates -> sections[area] = coordinates }
                        )
                    }

                    PinnedDetailsTitle(media = media, visible = titleScrolledAway)
                }
                // Scroll the screen to keep the highlighted area visible
                LaunchedEffect(
                    stateManager.currentFocusArea,
                    stateManager.selectedTagIndex,
                    stateManager.selectedStudioIndex,
                    stateManager.compositionTrigger,
                    stateManager.isCompositionReady
                ) {
                    if (!stateManager.isCompositionReady) return@LaunchedEffect
                    // Skip auto-scroll during state restoration to preserve manually restored scroll position
                    if (returnState.isPending || hasJustRestored) return@LaunchedEffect
                    val area = stateManager.currentFocusArea
                    if (area == FocusArea.NONE) return@LaunchedEffect
                    val target = scrollFor(
                        area,
                        when (area) {
                            FocusArea.TAGS -> stateManager.selectedTagIndex
                            FocusArea.STUDIOS -> stateManager.selectedStudioIndex
                            else -> 0
                        }
                    )
                    scrollState.animateScrollToCompat(target)
                    // Crew and similar titles return to this position from the page they open
                    if (!returnState.isPending && (area == FocusArea.CREW || area == FocusArea.SIMILAR_MEDIA)) {
                        returnState = returnState.copy(scrollOffset = target)
                    }
                }

                if (modalManager.showRequestModal && mediaDetailsState is ApiResult.Success) {
                    // Get the RequestViewModel
                    val requestViewModel: RequestViewModel = hiltViewModel()

                    // Set up the connection to the main ViewModel
                    requestViewModel.setSeerrViewModel(viewModel)
                    Log.d(
                        "MediaDetails",
                        "🔗 Connected RequestViewModel to SeerrViewModel for direct refresh"
                    )

                    // Get the current 4K request state
                    val currentIs4kRequest = stateManager.is4kRequest

                    // Check if modal is needed using the new auto-request system
                    val shouldShowModal = requestViewModel.shouldShowModal(
                        mediaDetails = (mediaDetailsState as ApiResult.Success<MediaDetails>).data,
                        is4kRequest = currentIs4kRequest,
                        isFolderSelectionEnabled = SharedPreferencesUtil.isFolderSelectionEnabled(
                            context
                        )
                    )

                    if (shouldShowModal) {
                        // Show modal when user input is needed
                    RequestModal(
                        context = context,
                        mediaDetails = (mediaDetailsState as ApiResult.Success<MediaDetails>).data,
                        mainViewModel = viewModel,
                        onCancel = {
                            modalManager.closeRequest()
                            // Restore focus to request button when modal closes
                            stateManager.currentFocusArea =
                                modalManager.lastFocusedArea.takeIf { it != -1 }
                                    ?: buttonFocusOrder.find {
                                        it == FocusArea.REQUEST_HD || it == FocusArea.REQUEST_SINGLE ||
                                                it == FocusArea.MANAGE_HD || it == FocusArea.MANAGE_SINGLE
                                    } ?: FocusArea.OVERVIEW
                        },
                        onRequest = {
                            modalManager.closeRequest()
                            // Restore focus to request button when modal closes
                            stateManager.currentFocusArea =
                                modalManager.lastFocusedArea.takeIf { it != -1 }
                                    ?: buttonFocusOrder.find {
                                        it == FocusArea.REQUEST_HD || it == FocusArea.REQUEST_SINGLE ||
                                                it == FocusArea.MANAGE_HD || it == FocusArea.MANAGE_SINGLE
                                    } ?: FocusArea.OVERVIEW
                            refreshManager.handleRequestSuccess(
                                context = context,
                                viewModel = viewModel,
                                mediaId = mediaId,
                                mediaType = mediaType,
                                mediaDetailsState = mediaDetailsState,
                                setMessage = { showMessage = it }
                            )
                        },
                        viewModel = requestViewModel,
                        navigationManager = navigationManager,
                        is4kRequest = currentIs4kRequest,
                        imageLoader = imageLoader
                    )
                    } else {
                        // Auto-submit the request directly when no choices are needed
                        LaunchedEffect(Unit) {
                            // Debug logging removed to reduce instruction count
                            requestViewModel.submitRequestDirectly(
                                mediaDetails = (mediaDetailsState as ApiResult.Success<MediaDetails>).data,
                                is4kRequest = currentIs4kRequest,
                                onSuccess = {
                                    modalManager.closeRequest()
                                    // Restore focus to request button when modal closes
                                    stateManager.currentFocusArea =
                                        modalManager.lastFocusedArea.takeIf { it != -1 }
                                            ?: buttonFocusOrder.find {
                                                it == FocusArea.REQUEST_HD || it == FocusArea.REQUEST_SINGLE ||
                                                        it == FocusArea.MANAGE_HD || it == FocusArea.MANAGE_SINGLE
                                            } ?: FocusArea.OVERVIEW

                                    refreshManager.handleAutoRequestSuccess(
                                        context = context,
                                        viewModel = viewModel,
                                        mediaId = mediaId,
                                        mediaType = mediaType,
                                        mediaDetailsState = mediaDetailsState,
                                        setMessage = { showMessage = it }
                                    )
                                },
                                onError = { error ->
                                    Log.e("MediaDetails", "Auto-request failed: $error")
                                    showMessage = context.getString(R.string.mediaDetails_errorSubmittingRequest, error)
                                    // Restore focus to request button when auto-request fails
                                    stateManager.currentFocusArea =
                                        modalManager.lastFocusedArea.takeIf { it != -1 }
                                            ?: buttonFocusOrder.find {
                                                it == FocusArea.REQUEST_HD || it == FocusArea.REQUEST_SINGLE ||
                                                        it == FocusArea.MANAGE_HD || it == FocusArea.MANAGE_SINGLE
                                            } ?: FocusArea.OVERVIEW
                                }
                            )
                        }
                    }
                }

                // Handle the RequestActionModal with a stable approach
                val mediaDetailsData = (mediaDetailsState as? ApiResult.Success<MediaDetails>)?.data

                // Use mutableStateOf to properly handle state updates
                var requestActionState by remember(
                    mediaDetailsData?.id,
                    modalManager.showRequestActionModal,
                    stateManager.is4kRequest
                ) {
                    mutableStateOf(
                        if (modalManager.showRequestActionModal && mediaDetailsData != null) {
                            // Determine which request to show based on the current context
                            // If user just made a 4K request, show the 4K request; otherwise show any available request
                            val request = if (stateManager.is4kRequest) {
                                // User is in 4K context, try to get 4K request first
                                viewModel.getRequestForMedia(mediaDetailsData.id, true)
                                    ?: viewModel.getRequestForMedia(mediaDetailsData.id, false)
                            } else {
                                // User is in regular context, try to get regular request first
                                viewModel.getRequestForMedia(mediaDetailsData.id, false)
                                    ?: viewModel.getRequestForMedia(mediaDetailsData.id, true)
                            }

                            if (request != null) {
                                RequestActionState(
                                    isVisible = true,
                                    request = request,
                                    requestId = request.id
                                )
                            } else null
                        } else null
                    )
                }

                // Handle modal dismissal in a way that prevents recompositions from reopening it
                LaunchedEffect(requestActionState?.isVisible) {
                    if (requestActionState?.isVisible == false) {
                        modalManager.closeRequestAction()
                        // Restore focus back to where the user was before opening the modal
                        stateManager.currentFocusArea = modalManager.lastFocusedArea
                        // Focus restoration is handled by setting currentFocusArea above
                    }
                }

                // Render the RequestActionModal only when we have a valid state
                if (requestActionState?.isVisible == true) {
                    Log.d(
                        "MediaDetails",
                        "Rendering RequestActionModal for request ${requestActionState?.request?.id}"
                    )

                    // Memoize the initialMediaDetails to prevent recompositions
                    val stableInitialMediaDetails = remember(mediaDetailsData) {
                        mediaDetailsState as? ApiResult.Success<MediaDetails>
                    }

                    RequestActionModal(
                        isVisible = requestActionState?.isVisible == true,
                        request = requestActionState!!.request,
                        imageLoader = imageLoader,
                        onDismiss = {
                            // Debug logging removed to reduce instruction count
                            requestActionState = requestActionState?.copy(isVisible = false)
                            modalManager.closeRequestAction()
                        },
                        onDelete = {
                            Log.d(
                                "MediaDetails",
                                "Request delete action received for ${requestActionState?.request?.id}"
                            )

                            // Don't immediately close the modal - let RequestActionModal handle its own dismissal
                            // The modal will call onDismiss after the deletion is complete

                            // Execute the deletion
                            coroutineScope.launch {
                                val requestId = requestActionState?.request?.id ?: 0
                                // Debug logging removed to reduce instruction count

                                // Delete the request
                                viewModel.deleteRequest(requestId)

                                // Give the backend time to process the deletion
                                delay(1000.milliseconds)

                                // Refresh data after deletion
                                refreshManager.handleRequestDeleteSuccess(
                                    viewModel = viewModel,
                                    mediaId = mediaId,
                                    mediaType = mediaType
                                )

                                // Now dismiss the modal after the deletion and refresh are complete
                                delay(500.milliseconds) // Small delay to ensure UI updates are processed
                                requestActionState = requestActionState?.copy(isVisible = false)
                                modalManager.closeRequestAction()

                                Log.d(
                                    "MediaDetails",
                                    "Request deletion completed, UI refreshed, and modal dismissed"
                                )
                            }
                        },
                        onMediaClick = { mediaId, mediaType ->
                            // Debug logging removed to reduce instruction count
                            requestActionState = requestActionState?.copy(isVisible = false)
                            modalManager.closeRequestAction()

                            // Add a small delay before navigation to avoid UI conflicts
                            coroutineScope.launch {
                                delay(100.milliseconds)
                                navController.navigate("details/$mediaId/$mediaType") {
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        showDetailsButton = false,
                        canDeleteRequest = remember(requestActionState?.request) {
                            val request = requestActionState?.request
                            if (request != null) {
                                val currentUserPermissions =
                                    viewModel.getCurrentUserPermissions() ?: 0
                                CommonUtil.canDeleteRequest(
                                    userPermissions = currentUserPermissions,
                                    isRequestor = viewModel.getCurrentUserId() == request.requestedBy.id,
                                    isRequestPending = request.status == 1
                                )
                            } else {
                                false
                            }
                        },
                        viewModel = viewModel,
                        initialMediaDetails = stableInitialMediaDetails
                    )
                }

            }

            is ApiResult.Error -> {
                // Check if it's an authentication error (403)
                if (details.exception.message?.contains("403") == true ||
                    details.exception.message?.contains("permission") == true
                ) {
                    AuthenticationErrorHandler(
                        isVisible = true,
                        onRetry = {
                            // Hide any existing error state
                            viewModel.hideAuthenticationError()
                            // Force a refresh of the media details
                            viewModel.forceRefreshMediaDetails(mediaId, mediaType)
                            // Set needs refresh flag
                            viewModel.setNeedsRefresh(true)
                        },
                        onReconfigure = {
                            if (!stateManager.isNavigating) {
                                stateManager.isNavigating = true
                                // Clear config and navigate
                                SharedPreferencesUtil.clearPendingNewProfileCreation(context)
                                SharedPreferencesUtil.clearConfig(context)
                                navController.navigate("config") {
                                    popUpTo(navController.graph.startDestinationId) {
                                        inclusive = true
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                    )
                } else {
                    // For other errors, show the error message
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = details.exception.localizedMessage ?: context.getString(R.string.mediaDetails_unknownError),
                            color = Color.Red,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            is ApiResult.Loading -> {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }

        // Display the message if showMessage is not null
        showMessage?.let { message ->
            TVMessage(
                message = message,
                onDismiss = {
                    showMessage = null
                }
            )
        }

        // Trailer overlay: fullscreen Dialog so it covers the top bar; in-app WebView when user enabled "In-app player" in Settings
        stateManager.trailerOverlayVideoId?.let { videoId ->
            Dialog(
                onDismissRequest = { stateManager.trailerOverlayVideoId = null },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnBackPress = true
                )
            ) {
                TrailerOverlay(
                    videoId = videoId,
                    onClose = { stateManager.trailerOverlayVideoId = null }
                )
            }
        }
    }
}
