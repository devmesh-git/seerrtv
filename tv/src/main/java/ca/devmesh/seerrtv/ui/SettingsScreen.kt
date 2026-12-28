package ca.devmesh.seerrtv.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import ca.devmesh.seerrtv.data.ServerCertificateTrust
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.model.AuthType
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.ui.components.AppLogo
import ca.devmesh.seerrtv.util.LanguageCatalog
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.window.Dialog
import ca.devmesh.seerrtv.util.checkForUpdateIfAvailable
import ca.devmesh.seerrtv.util.UpdateInfo
import android.widget.Toast
import androidx.activity.compose.BackHandler
import android.util.Log
import ca.devmesh.seerrtv.data.SeerrApiService
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.model.AvatarColor
import ca.devmesh.seerrtv.ui.components.ProfileAvatar
import ca.devmesh.seerrtv.model.User
import ca.devmesh.seerrtv.model.UserProfile
import ca.devmesh.seerrtv.model.Region
import androidx.navigation.NavController
import ca.devmesh.seerrtv.ui.focus.AppFocusManager
import ca.devmesh.seerrtv.ui.focus.AppFocusState
import ca.devmesh.seerrtv.ui.focus.DpadController
import ca.devmesh.seerrtv.ui.focus.createSettingsScreenDpadConfig
import kotlin.time.Duration.Companion.milliseconds
import ca.devmesh.seerrtv.data.getAuthenticatedUser
import ca.devmesh.seerrtv.data.getRegions
import ca.devmesh.seerrtv.ui.components.SCREEN_MARGIN
import ca.devmesh.seerrtv.ui.components.SCREEN_TOP_MARGIN

private const val SETTINGS_LEFT_PANEL_WIDTH_DP = 352
private const val UPDATE_JSON_URL = "https://api.github.com/repos/devmesh-git/seerrtv/releases/latest"

enum class SettingsMenuItem {
    CONFIG_API, USER_PROFILES, APP_LANGUAGE, DISCOVERY_LANGUAGE,
    DEFAULT_STREAMING_REGION,
    FOLDER_SELECTION, CLOCK_FORMAT, TRAILER_PLAYER,
    CHECK_FOR_UPDATE, CERTIFICATES, DIAGNOSTICS, ABOUT
}

/**
 * Full-screen Settings screen with two-panel layout: left = menu list, right = detail/submenu content.
 */
@Composable
fun SettingsScreen(
    navController: NavController,
    onOpenConfigScreen: () -> Unit,
    onOpenUserProfilesScreen: () -> Unit,
    apiService: SeerrApiService,
    appFocusManager: AppFocusManager,
    dpadController: DpadController,
    updateJsonUrl: String = UPDATE_JSON_URL,
    viewModel: ca.devmesh.seerrtv.viewmodel.MediaDiscoveryViewModel? = null
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    val noUpdateText = stringResource(R.string.settingsMenu_noUpdateAvailable)
    val controller = remember {
        SettingsScreenController(
            onDismiss = { navController.popBackStack() },
            onOpenConfigScreen = onOpenConfigScreen,
            onOpenUserProfilesScreen = onOpenUserProfilesScreen,
            hostname = SharedPreferencesUtil.getApiUrl(context) ?: "",
            context = context
        )
    }

    val menuItems = buildMenuItems(controller)

    var updateInfoForDialog by remember { mutableStateOf<UpdateInfo?>(null) }
    var showToast by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(showToast) {
        if (showToast) {
            Toast.makeText(
                context,
                noUpdateText,
                Toast.LENGTH_LONG
            ).show()
            delay(5000.milliseconds)
        }
    }

    // Back for pop is handled by DpadController (consumes KeyUp, avoids double-back).
    // Only handle submenu back here since that's screen-internal state.
    BackHandler {
        if (controller.isSubMenuOpen) {
            controller.handleBackFromSystem()
        }
    }

    val dpadConfig = remember(dpadController, appFocusManager, navController) {
        createSettingsScreenDpadConfig(
            route = "settings",
            focusManager = appFocusManager,
            onBack = {
                appFocusManager.clearSavedStates()
                navController.popBackStack()
            }
        )
    }
    LaunchedEffect(dpadConfig) {
        dpadController.registerScreen(dpadConfig)
    }

    LaunchedEffect(Unit) {
        appFocusManager.setFocus(AppFocusState.SettingsScreen)
        delay(100.milliseconds)
        focusRequester.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1F2937))
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { event ->
                if (BuildConfig.IS_DIRECT_FLAVOR &&
                    controller.selectedItem == SettingsMenuItem.CHECK_FOR_UPDATE &&
                    (event.key == Key.DirectionRight || KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode)) &&
                    event.type == KeyEventType.KeyDown
                ) {
                    coroutineScope.launch {
                        val updateInfo = checkForUpdateIfAvailable(context, updateJsonUrl)
                        if (updateInfo == null) {
                            showToast = true
                        } else {
                            updateInfoForDialog = updateInfo
                        }
                    }
                    true
                } else {
                    controller.handleKeyEvent(event)
                }
            }
    ) {
        // Left panel: menu list (use same color as version bar)
        Column(
            modifier = Modifier
                .width(SETTINGS_LEFT_PANEL_WIDTH_DP.dp)
                .fillMaxHeight()
                .background(Color(0xFF111827))
        ) {
            Text(
                text = stringResource(R.string.settingsMenu_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                modifier = Modifier.padding(start = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = 24.dp)
            )
            val listState = rememberLazyListState()
            LaunchedEffect(controller.selectedIndex) {
                val listIndex = controller.selectedIndex
                if (listIndex >= 0) {
                    listState.animateScrollToItem(listIndex)
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                itemsIndexed(menuItems) { index, item ->
                    val isSelected = index == controller.selectedIndex
                    val menuItem = controller.menuItemOrder.getOrNull(index)
                    val isSubMenuItem = menuItem in setOf(
                        SettingsMenuItem.CONFIG_API, SettingsMenuItem.APP_LANGUAGE,
                        SettingsMenuItem.DISCOVERY_LANGUAGE, SettingsMenuItem.DEFAULT_STREAMING_REGION,
                        SettingsMenuItem.TRAILER_PLAYER, SettingsMenuItem.CERTIFICATES, SettingsMenuItem.DIAGNOSTICS,
                        SettingsMenuItem.ABOUT
                    )
                    val isDimmed = isSelected && (isSubMenuItem && controller.isSubMenuOpen)
                    MenuItem(item, isSelected = isSelected, isDimmed = isDimmed)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111827))
                    .padding(start = SCREEN_MARGIN, end = 16.dp, top = 16.dp, bottom = SCREEN_TOP_MARGIN),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.common_versionPrefix) + BuildConfig.VERSION_NAME,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp
                )
            }
        }

        // Right panel: detail / submenu content (keep original background color)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .background(Color(0xFF1F2937))
        ) {
            val subMenuItems = setOf(
                SettingsMenuItem.CONFIG_API, SettingsMenuItem.APP_LANGUAGE,
                SettingsMenuItem.DISCOVERY_LANGUAGE, SettingsMenuItem.DEFAULT_STREAMING_REGION,
                SettingsMenuItem.TRAILER_PLAYER, SettingsMenuItem.CERTIFICATES, SettingsMenuItem.DIAGNOSTICS,
                SettingsMenuItem.ABOUT
            )
            val isRightPanelFocused = controller.selectedItem in subMenuItems && controller.isSubMenuOpen
            when {
                controller.isSubMenuOpen -> SubMenu(controller, viewModel)
                controller.selectedItem == SettingsMenuItem.CONFIG_API -> ConfigSummaryView(controller)
                controller.selectedItem == SettingsMenuItem.USER_PROFILES -> UserProfilesSummaryView(
                    apiService = apiService,
                    context = context
                )
                controller.selectedItem == SettingsMenuItem.APP_LANGUAGE -> ToggleDetailView(
                    title = stringResource(R.string.settingsMenu_appLanguage),
                    value = stringResource(controller.getAppLanguageLabelRes(controller.appLanguage)),
                    description = stringResource(R.string.settingsMenu_appLanguageDescription)
                )
                controller.selectedItem == SettingsMenuItem.DISCOVERY_LANGUAGE -> ToggleDetailView(
                    title = stringResource(R.string.settingsMenu_discoveryMenu),
                    value = stringResource(controller.getDiscoveryLanguageLabelRes(controller.discoveryLanguage)),
                    description = stringResource(R.string.settingsMenu_discoveryLanguageDescription)
                )
                controller.selectedItem == SettingsMenuItem.DEFAULT_STREAMING_REGION -> ToggleDetailView(
                    title = stringResource(R.string.settingsMenu_defaultStreamingRegion),
                    value = controller.getDefaultStreamingRegionDisplayName(),
                    description = stringResource(R.string.settingsMenu_defaultRegionDescription)
                )
                controller.selectedItem == SettingsMenuItem.FOLDER_SELECTION -> ToggleDetailView(
                    title = stringResource(R.string.settingsMenu_folderSelection),
                    value = if (controller.folderSelectionEnabled) stringResource(R.string.settingsMenu_enabled) else stringResource(R.string.settingsMenu_disabled),
                    description = stringResource(R.string.settingsMenu_folderSelectionDescription)
                )
                controller.selectedItem == SettingsMenuItem.CLOCK_FORMAT -> ToggleDetailView(
                    title = stringResource(R.string.settingsMenu_clockFormat),
                    value = if (controller.use24HourClock) stringResource(R.string.settingsMenu_24Hour) else stringResource(R.string.settingsMenu_12Hour),
                    description = stringResource(R.string.settingsMenu_clockFormatDescription)
                )
                controller.selectedItem == SettingsMenuItem.TRAILER_PLAYER -> ToggleDetailView(
                    title = stringResource(R.string.settingsMenu_trailerPlayer),
                    value = if (controller.useTrailerWebView) stringResource(R.string.settingsMenu_trailerPlayer_inApp) else stringResource(R.string.settingsMenu_trailerPlayer_youtubeApp),
                    description = stringResource(R.string.settingsMenu_trailerPlayerDescription)
                )
                controller.selectedItem == SettingsMenuItem.CHECK_FOR_UPDATE -> CheckForUpdateDetailView()
                controller.selectedItem == SettingsMenuItem.CERTIFICATES -> CertificatesSubMenu(controller)
                controller.selectedItem == SettingsMenuItem.DIAGNOSTICS -> DiagnosticsSubMenu(controller)
                controller.selectedItem == SettingsMenuItem.ABOUT -> AboutSubMenu()
                else -> SettingsRightPanelPlaceholder()
            }
            // Left accent strip rendered last so it draws on top of submenu content
            if (isRightPanelFocused) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(Color(0xFF60A5FA))
                        .align(Alignment.TopStart)
                )
            }
        }
    }

    if (BuildConfig.IS_DIRECT_FLAVOR && updateInfoForDialog != null) {
        val closeUpdateDialog: () -> Unit = {
            updateInfoForDialog = null
        }
        Dialog(onDismissRequest = closeUpdateDialog) {
            UpdateAvailableDialog(
                context = context,
                updateInfo = updateInfoForDialog!!,
                updateJsonUrl = updateJsonUrl,
                onClose = closeUpdateDialog
            )
        }
    }
}

@Composable
private fun ToggleDetailView(title: String, value: String, description: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            color = Color(0xFFBB86FC),
            modifier = Modifier.padding(bottom = 16.dp)
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.settingsMenu_toggleHint),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun ConfigSummaryView(controller: SettingsScreenController) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_configMenu),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        ConfigInfoItem(
            label = stringResource(R.string.settingsMenu_hostname),
            value = controller.hostname
        )

        Spacer(modifier = Modifier.height(12.dp))

        ConfigInfoItem(
            label = stringResource(R.string.settingsMenu_serverType),
            value = controller.serverType
        )

        Spacer(modifier = Modifier.height(12.dp))

        ConfigInfoItem(
            label = stringResource(R.string.settingsMenu_mediaServerType),
            value = when (controller.mediaServerType) {
                "PLEX" -> stringResource(R.string.settingsMenu_mediaServerTypePlex)
                "JELLYFIN" -> stringResource(R.string.settingsMenu_mediaServerTypeJellyfin)
                "EMBY" -> stringResource(R.string.settingsMenu_mediaServerTypeEmby)
                else -> stringResource(R.string.settingsMenu_mediaServerTypeNotConfigured)
            }
        )
    }
}

@Composable
private fun CheckForUpdateDetailView() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_checkForUpdateTitle),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        Text(
            text = stringResource(R.string.settingsMenu_checkForUpdateDescription),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.9f)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.settingsMenu_checkForUpdateHint),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun SettingsRightPanelPlaceholder() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_rightPanelPlaceholder),
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = 0.6f)
        )
    }
}

@Composable
private fun UserProfilesSummaryView(
    apiService: SeerrApiService,
    context: Context
) {
    val loadProfileInfoErrorText = stringResource(R.string.userProfiles_loadProfileInfoError)
    val activeProfile: UserProfile? = SharedPreferencesUtil.getActiveProfile(context)

    var isLoading by remember { mutableStateOf(false) }
    var authUser by remember { mutableStateOf<User?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(activeProfile?.id) {
        if (activeProfile == null) {
            authUser = null
            errorText = null
            return@LaunchedEffect
        }

        isLoading = true
        authUser = null
        errorText = null

        try {
            when (val result = apiService.getAuthenticatedUser()) {
                is ApiResult.Success -> authUser = result.data
                is ApiResult.Error -> errorText = result.exception.message ?: loadProfileInfoErrorText
                is ApiResult.Loading -> errorText = null
            }
        } catch (e: Exception) {
            errorText = e.message ?: loadProfileInfoErrorText
        } finally {
            isLoading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.userProfiles_settingsSummary_title),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        if (activeProfile == null) {
            Text(
                text = stringResource(R.string.userProfiles_settingsSummary_noActiveProfile),
                color = Color.White.copy(alpha = 0.9f)
            )
            return@Column
        }

        Text(
            text = stringResource(R.string.userProfiles_settingsSummary_currentProfile),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 16.dp)
        ) {
            val avatarColor = AvatarColor.fromKey(activeProfile.avatarColor).toColor()
            // Screens with live authUser re-resolve here; screens without it (TopBar, ProfileSelection)
            // fall back directly to the pre-stored profile.remoteAvatarUrl.
            val remoteAvatarUrl = apiService.resolveAvatarImageUrl(authUser?.avatar)
                ?: activeProfile.remoteAvatarUrl
                ?: SharedPreferencesUtil.getRemoteAvatarUrl(context)
            ProfileAvatar(
                modifier = Modifier.size(56.dp),
                initials = activeProfile.avatarInitials,
                backgroundColor = avatarColor,
                remoteAvatarUrl = remoteAvatarUrl,
                fontSize = 20.sp
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column {
                Text(
                    text = activeProfile.name,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium
                )
                if (activeProfile.pinHash.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.userProfiles_pinProtected),
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        if (isLoading) {
            Text(
                text = stringResource(R.string.userProfiles_loadingProfileInfo),
                color = Color.White.copy(alpha = 0.7f)
            )
        } else if (!errorText.isNullOrBlank()) {
            Text(
                text = errorText ?: "",
                color = Color.White.copy(alpha = 0.9f)
            )
        } else {
            val requestCount = authUser?.requestCount ?: 0
            Text(
                text = stringResource(R.string.userProfiles_totalRequests, requestCount),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(
                    R.string.userProfiles_movieRequests,
                    formatQuota(limit = authUser?.movieQuotaLimit, days = authUser?.movieQuotaDays)
                ),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = stringResource(
                    R.string.userProfiles_seriesRequests,
                    formatQuota(limit = authUser?.tvQuotaLimit, days = authUser?.tvQuotaDays)
                ),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.userProfiles_settingsSummary_manageHint),
            color = Color.White.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun formatQuota(limit: Int?, days: Int?): String {
    val l = limit ?: return stringResource(R.string.userProfiles_quotaUnlimited)
    val d = days ?: return stringResource(R.string.userProfiles_quotaUnlimited)
    if (l <= 0 || d <= 0) return stringResource(R.string.userProfiles_quotaUnlimited)
    return stringResource(R.string.userProfiles_quotaPerDays, l, d)
}

@Composable
private fun buildMenuItems(controller: SettingsScreenController): List<MenuItem> {
    return controller.menuItemOrder.map { item ->
        when (item) {
            SettingsMenuItem.CONFIG_API -> MenuItem(stringResource(R.string.settingsMenu_configMenu), "")
            SettingsMenuItem.USER_PROFILES -> MenuItem(stringResource(R.string.settingsMenu_userProfiles), "")
            SettingsMenuItem.APP_LANGUAGE -> MenuItem(
                stringResource(R.string.settingsMenu_appLanguage),
                stringResource(controller.getAppLanguageLabelRes(controller.appLanguage))
            )
            SettingsMenuItem.DISCOVERY_LANGUAGE -> MenuItem(
                stringResource(R.string.settingsMenu_discoveryMenu),
                stringResource(controller.getDiscoveryLanguageLabelRes(controller.discoveryLanguage))
            )
            SettingsMenuItem.DEFAULT_STREAMING_REGION -> MenuItem(
                stringResource(R.string.settingsMenu_defaultStreamingRegion),
                controller.getDefaultStreamingRegionDisplayName()
            )
            SettingsMenuItem.FOLDER_SELECTION -> MenuItem(
                stringResource(R.string.settingsMenu_folderSelection),
                if (controller.folderSelectionEnabled) stringResource(R.string.settingsMenu_enabled) else stringResource(R.string.settingsMenu_disabled)
            )
            SettingsMenuItem.CLOCK_FORMAT -> MenuItem(
                stringResource(R.string.settingsMenu_clockFormat),
                if (controller.use24HourClock) stringResource(R.string.settingsMenu_24Hour) else stringResource(R.string.settingsMenu_12Hour)
            )
            SettingsMenuItem.TRAILER_PLAYER -> MenuItem(
                stringResource(R.string.settingsMenu_trailerPlayer),
                if (controller.useTrailerWebView) stringResource(R.string.settingsMenu_trailerPlayer_inApp) else stringResource(R.string.settingsMenu_trailerPlayer_youtubeApp)
            )
            SettingsMenuItem.CHECK_FOR_UPDATE -> MenuItem(stringResource(R.string.settingsMenu_checkForUpdateTitle), "")
            SettingsMenuItem.CERTIFICATES -> MenuItem(
                stringResource(R.string.settingsMenu_certificates),
                controller.trustedCertificates.size.let { count ->
                    if (count == 0) stringResource(R.string.certificates_none)
                    else stringResource(R.string.certificates_count, count)
                }
            )
            SettingsMenuItem.DIAGNOSTICS -> MenuItem(
                stringResource(R.string.settingsMenu_diagnostics),
                controller.diagnosticsEntries.size.let { count ->
                    if (count == 0) stringResource(R.string.diagnostics_none)
                    else stringResource(R.string.diagnostics_count, count)
                }
            )
            SettingsMenuItem.ABOUT -> MenuItem(stringResource(R.string.settingsMenu_aboutMenu), "")
        }
    }
}

@Composable
fun SubMenu(controller: SettingsScreenController, viewModel: ca.devmesh.seerrtv.viewmodel.MediaDiscoveryViewModel? = null) {
    when (controller.currentSubMenu?.title) {
        stringResource(R.string.settingsMenu_configMenu) -> ConfigApiSubMenu(controller)
        stringResource(R.string.settingsMenu_appLanguage) -> AppLanguageSubMenu(controller)
        stringResource(R.string.settingsMenu_discoveryMenu) -> DiscoveryLanguageSubMenu(controller)
        stringResource(R.string.settingsMenu_defaultStreamingRegion) -> DefaultStreamingRegionSubMenu(controller, viewModel)
        stringResource(R.string.settingsMenu_trailerPlayer) -> TrailerPlayerSubMenu(controller)
        stringResource(R.string.settingsMenu_certificates) -> CertificatesSubMenu(controller)
        stringResource(R.string.settingsMenu_diagnostics) -> DiagnosticsSubMenu(controller)
        stringResource(R.string.settingsMenu_aboutMenu) -> AboutSubMenu()
        else -> {}
    }
}

@Composable
fun ConfigApiSubMenu(controller: SettingsScreenController) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .background(Color(0xFF1F2937))
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_configMenu),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        ConfigInfoItem(
            label = stringResource(R.string.settingsMenu_hostname),
            value = controller.hostname
        )

        Spacer(modifier = Modifier.height(16.dp))

        ConfigInfoItem(
            label = stringResource(R.string.settingsMenu_serverType),
            value = controller.serverType
        )

        Spacer(modifier = Modifier.height(16.dp))

        ConfigInfoItem(
            label = stringResource(R.string.settingsMenu_authType),
            value = when (controller.authType) {
                AuthType.ApiKey.type -> stringResource(R.string.common_apiKey)
                AuthType.LocalUser.type -> stringResource(R.string.configScreen_authTypeLocalUser)
                AuthType.Jellyfin.type -> stringResource(R.string.configScreen_authTypeJellyfin)
                AuthType.Emby.type -> stringResource(R.string.configScreen_authTypeEmby)
                AuthType.Plex.type -> stringResource(R.string.configScreen_authTypePlex)
                else -> controller.authType
            }
        )

        Spacer(modifier = Modifier.height(16.dp))

        ConfigInfoItem(
            label = stringResource(R.string.settingsMenu_mediaServerType),
            value = when (controller.mediaServerType) {
                "PLEX" -> stringResource(R.string.settingsMenu_mediaServerTypePlex)
                "JELLYFIN" -> stringResource(R.string.settingsMenu_mediaServerTypeJellyfin)
                "EMBY" -> stringResource(R.string.settingsMenu_mediaServerTypeEmby)
                else -> stringResource(R.string.settingsMenu_mediaServerTypeNotConfigured)
            }
        )

        if ((controller.authType == AuthType.LocalUser.type || 
            controller.authType == AuthType.Jellyfin.type || 
            controller.authType == AuthType.Emby.type || 
            controller.authType == AuthType.Plex.type) && 
            controller.displayName.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            ConfigInfoItem(
                label = stringResource(R.string.settingsMenu_username),
                value = controller.displayName
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .background(if (controller.subMenuSelectedIndex == 0) Color(0xFF374151) else Color.Transparent)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.settingsMenu_edit),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White
            )
        }
    }
}

@Composable
fun ConfigInfoItem(label: String, value: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = Color(0xFFBB86FC)
    )
    Text(
        text = value,
        style = MaterialTheme.typography.bodyLarge,
        color = Color.White,
        modifier = Modifier.padding(top = 4.dp)
    )
}

@Composable
fun AboutSubMenu() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1F2937))
    ) {
        Column(
            modifier = Modifier
                // Center the content within the right panel, but keep it left-aligned
                .align(Alignment.CenterStart)
                .padding(start = 72.dp, end = 48.dp)
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.Start
        ) {
            AppLogo(
                imageHeight = 150,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.settingsMenu_thankYou),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            Text(
                text = stringResource(R.string.settingsMenu_aboutIntro),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.settingsMenu_aboutOriginalAuthorLabel),
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFBB86FC),
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 16.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.devmesh_logo),
                    contentDescription = stringResource(R.string.common_devmeshLogo),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settingsMenu_aboutOriginalAuthorUrl),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Color.White
                )
            }

            Text(
                text = stringResource(R.string.settingsMenu_aboutCommunityLabel),
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFBB86FC),
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Text(
                text = stringResource(R.string.settingsMenu_aboutCommunityUrl),
                style = MaterialTheme.typography.bodyLarge,
                color = Color(0xFF60A5FA)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.settingsMenu_aboutDescription),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
fun MenuItem(item: MenuItem, isSelected: Boolean, isDimmed: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(
                when {
                    isDimmed -> Color(0xFF1E2836)  // Subtle passive selection: focus is on right panel
                    isSelected -> Color(0xFF374151) // Active selection: left panel has focus
                    else -> Color.Transparent
                }
            )
            .padding(start = SCREEN_MARGIN, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // The value is measured first (capped in width), the title gets the rest, so a long
        // title (e.g. Russian) neither runs into the value nor pushes a short one off screen.
        Text(
            text = item.title,
            modifier = Modifier.weight(1f, fill = false),
            style = MaterialTheme.typography.bodyLarge,
            color = if (isDimmed) Color.White.copy(alpha = 0.5f) else Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (item.value.isNotEmpty()) {
            Text(
                text = item.value,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .widthIn(max = 160.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = if (item.title == stringResource(R.string.settingsMenu_debugMode)) {
                    if (item.value == stringResource(R.string.settingsMenu_enabled)) Color(0xFF4CAF50) else Color.LightGray
                } else {
                    Color.LightGray
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Scrolls the list just enough to bring [index] fully into view. Unlike a plain
 * range check, this also handles an item that is only *partially* visible (clipped
 * at the top or bottom edge) — the case that left the last language squished and
 * un-scrollable. Shared by every settings picker so they scroll identically.
 */
suspend fun LazyListState.ensureItemFullyVisible(index: Int) {
    val layoutInfo = this.layoutInfo
    val itemInfo = layoutInfo.visibleItemsInfo.find { it.index == index }
    if (itemInfo == null) {
        // Not rendered at all — jump to it.
        animateScrollToItem(index)
        return
    }
    val itemStart = itemInfo.offset
    val itemEnd = itemInfo.offset + itemInfo.size
    when {
        itemStart < layoutInfo.viewportStartOffset ->
            animateScrollBy((itemStart - layoutInfo.viewportStartOffset).toFloat())
        itemEnd > layoutInfo.viewportEndOffset ->
            animateScrollBy((itemEnd - layoutInfo.viewportEndOffset).toFloat())
    }
}

@Composable
fun AppLanguageSubMenu(controller: SettingsScreenController) {
    val listState = rememberLazyListState()

    // Keep the focused item fully visible as the user navigates
    LaunchedEffect(controller.subMenuSelectedIndex) {
        val index = controller.subMenuSelectedIndex
        if (index >= 0 && index < controller.appLanguageOptions.size) {
            delay(50.milliseconds)
            listState.ensureItemFullyVisible(index)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .background(Color(0xFF1F2937))
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_appLanguage),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        // Re-use discovery language options as they are sufficient standard codes
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            itemsIndexed(controller.appLanguageOptions) { index, (code, res) ->
                val isFocused = index == controller.subMenuSelectedIndex
                val isSelected = controller.appLanguage == code
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(
                            when {
                                isFocused -> Color(0xFF374151) // focused
                                isSelected -> Color(0xFF23293A) // selected but not focused
                                else -> Color.Transparent
                            }
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.RadioButton(
                        selected = isSelected,
                        onClick = {
                            controller.selectAppLanguage(index)
                        },
                        colors = androidx.compose.material3.RadioButtonDefaults.colors(
                            selectedColor = Color(0xFFBB86FC),
                            unselectedColor = Color.White
                        )
                    )
                    Text(
                        text = stringResource(res),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}

@Composable
fun DiscoveryLanguageSubMenu(controller: SettingsScreenController) {
    val listState = rememberLazyListState()

    // Keep the focused item fully visible as the user navigates
    LaunchedEffect(controller.subMenuSelectedIndex) {
        val index = controller.subMenuSelectedIndex
        if (index >= 0 && index < controller.discoveryLanguageOptions.size) {
            delay(50.milliseconds)
            listState.ensureItemFullyVisible(index)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .background(Color(0xFF1F2937))
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_discoveryMenu),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            itemsIndexed(controller.discoveryLanguageOptions) { index, (code, res) ->
                val isFocused = index == controller.subMenuSelectedIndex
                val isSelected = controller.discoveryLanguage == code
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(
                            when {
                                isFocused -> Color(0xFF374151) // focused
                                isSelected -> Color(0xFF23293A) // selected but not focused
                                else -> Color.Transparent
                            }
                        )
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.RadioButton(
                        selected = isSelected,
                        onClick = {
                            controller.selectDiscoveryLanguage(index)
                        },
                        colors = androidx.compose.material3.RadioButtonDefaults.colors(
                            selectedColor = Color(0xFFBB86FC),
                            unselectedColor = Color.White
                        )
                    )
                    Text(
                        text = stringResource(res),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
        }
    }
}

@Composable
fun TrailerPlayerSubMenu(controller: SettingsScreenController) {
    val options = listOf(
        stringResource(R.string.settingsMenu_trailerPlayer_inApp),
        stringResource(R.string.settingsMenu_trailerPlayer_youtubeApp)
    )
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .background(Color(0xFF1F2937))
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_trailerPlayer),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        options.forEachIndexed { index, label ->
            val isFocused = index == controller.subMenuSelectedIndex
            val isSelected = (index == 0) == controller.useTrailerWebView
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(
                        when {
                            isFocused -> Color(0xFF374151)
                            isSelected -> Color(0xFF23293A)
                            else -> Color.Transparent
                        }
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.RadioButton(
                    selected = isSelected,
                    onClick = {},
                    colors = androidx.compose.material3.RadioButtonDefaults.colors(
                        selectedColor = Color(0xFFBB86FC),
                        unselectedColor = Color.White
                    )
                )
                Text(
                    text = label,
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }
    }
}

@Composable
fun DefaultStreamingRegionSubMenu(
    controller: SettingsScreenController,
    viewModel: ca.devmesh.seerrtv.viewmodel.MediaDiscoveryViewModel? = null
) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    
    // Use viewModel if available, otherwise fall back to loading directly
    val regionsFromViewModel by viewModel?.availableRegions?.collectAsState() ?: remember { mutableStateOf(emptyList()) }
    var regions by remember { mutableStateOf<List<Region>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var isInitialized by remember { mutableStateOf(false) }
    
    // If viewModel is available, use its regions and ensure they're loaded
    LaunchedEffect(viewModel, regionsFromViewModel) {
        if (viewModel != null) {
            if (regionsFromViewModel.isEmpty()) {
                // Load regions if not already loaded
                viewModel.loadFilterOptions()
            } else {
                regions = regionsFromViewModel
                isLoading = false
                // Update controller with regions count and list
                controller.defaultStreamingRegionCount = regions.size
                controller.defaultStreamingRegions = regions
                // Initialize selected index to current region
                if (!isInitialized) {
                    val currentIndex = regions.indexOfFirst { it.iso_3166_1 == controller.defaultStreamingRegion }
                    if (currentIndex >= 0) {
                        controller.subMenuSelectedIndex = currentIndex
                        // Scroll to show the selected item
                        listState.animateScrollToItem(currentIndex)
                    }
                    isInitialized = true
                }
            }
        } else {
            // Fallback: load regions directly if no viewModel
            isLoading = true
            val config = SharedPreferencesUtil.getConfig(context)
            if (config != null) {
                val apiService = SeerrApiService(config, context)
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main).launch {
                    when (val result = apiService.getRegions()) {
                        is ApiResult.Success -> {
                            regions = result.data
                            isLoading = false
                            // Update controller with regions count and list
                            controller.defaultStreamingRegionCount = regions.size
                            controller.defaultStreamingRegions = regions
                            // Initialize selected index to current region
                            if (!isInitialized) {
                                val currentIndex = regions.indexOfFirst { it.iso_3166_1 == controller.defaultStreamingRegion }
                                if (currentIndex >= 0) {
                                    controller.subMenuSelectedIndex = currentIndex
                                    // Scroll to show the selected item
                                    listState.animateScrollToItem(currentIndex)
                                }
                                isInitialized = true
                            }
                        }
                        is ApiResult.Error -> {
                            Log.e("DefaultStreamingRegionSubMenu", "Failed to load regions", result.exception)
                            isLoading = false
                        }
                        else -> {
                            isLoading = false
                        }
                    }
                }
            } else {
                isLoading = false
            }
        }
    }
    
    // Update regions when viewModel regions change
    LaunchedEffect(regionsFromViewModel) {
        if (viewModel != null && regionsFromViewModel.isNotEmpty()) {
            regions = regionsFromViewModel
            isLoading = false
            // Update controller with regions count and list
            controller.defaultStreamingRegionCount = regions.size
            controller.defaultStreamingRegions = regions
            // Initialize selected index to current region
            if (!isInitialized) {
                val currentIndex = regions.indexOfFirst { it.iso_3166_1 == controller.defaultStreamingRegion }
                if (currentIndex >= 0) {
                    controller.subMenuSelectedIndex = currentIndex
                    // Scroll to show the selected item
                    listState.animateScrollToItem(currentIndex)
                }
                isInitialized = true
            }
        }
    }
    
    // Update controller when regions change (for both viewModel and direct loading paths)
    LaunchedEffect(regions) {
        if (regions.isNotEmpty() && !isLoading) {
            controller.defaultStreamingRegionCount = regions.size
            controller.defaultStreamingRegions = regions
        }
    }
    
    // Auto-scroll when selected index changes - keep the focused item fully visible
    LaunchedEffect(controller.subMenuSelectedIndex) {
        if (controller.subMenuSelectedIndex >= 0 && controller.subMenuSelectedIndex < regions.size && !isLoading) {
            // Small delay to ensure UI has updated
            delay(50.milliseconds)
            listState.ensureItemFullyVisible(controller.subMenuSelectedIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .background(Color(0xFF1F2937))
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_defaultStreamingRegion),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        if (isLoading) {
            Text(
                text = stringResource(R.string.settingsMenu_loadingRegions),
                color = Color.White,
                style = MaterialTheme.typography.bodyLarge
            )
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(regions) { index, region ->
                    val isFocused = index == controller.subMenuSelectedIndex
                    val isSelected = controller.defaultStreamingRegion == region.iso_3166_1
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .background(
                                when {
                                    isFocused -> Color(0xFF374151) // focused
                                    isSelected -> Color(0xFF23293A) // selected but not focused
                                    else -> Color.Transparent
                                }
                            )
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.RadioButton(
                            selected = isSelected,
                            onClick = {},
                            colors = androidx.compose.material3.RadioButtonDefaults.colors(
                                selectedColor = Color(0xFFBB86FC),
                                unselectedColor = Color.White
                            )
                        )
                        Text(
                            text = region.english_name,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }
        }
    }
}

class SettingsScreenController(
    private val onDismiss: () -> Unit,
    private val onOpenConfigScreen: () -> Unit,
    private val onOpenUserProfilesScreen: () -> Unit,
    val hostname: String,
    private val context: Context
) {
    val menuItemOrder: List<SettingsMenuItem> = buildList {
        add(SettingsMenuItem.CONFIG_API)
        add(SettingsMenuItem.USER_PROFILES)
        add(SettingsMenuItem.APP_LANGUAGE)
        add(SettingsMenuItem.DISCOVERY_LANGUAGE)
        add(SettingsMenuItem.DEFAULT_STREAMING_REGION)
        add(SettingsMenuItem.FOLDER_SELECTION)
        add(SettingsMenuItem.CLOCK_FORMAT)
        add(SettingsMenuItem.TRAILER_PLAYER)
        if (BuildConfig.IS_DIRECT_FLAVOR) add(SettingsMenuItem.CHECK_FOR_UPDATE)
        add(SettingsMenuItem.CERTIFICATES)
        add(SettingsMenuItem.DIAGNOSTICS)
        add(SettingsMenuItem.ABOUT)
    }

    val selectedItem: SettingsMenuItem get() = menuItemOrder[selectedIndex]

    var selectedIndex by mutableIntStateOf(0)
    var isSubMenuOpen by mutableStateOf(false)
    var subMenuSelectedIndex by mutableIntStateOf(0)
    var currentSubMenu: SubMenu? by mutableStateOf(null)
    var folderSelectionEnabled by mutableStateOf(SharedPreferencesUtil.isFolderSelectionEnabled(context))
    var diagnosticsEntries by mutableStateOf(ca.devmesh.seerrtv.util.DiagnosticsLog.entries(context))
    var diagnosticsConfirmingClear by mutableStateOf(false)
    var trustedCertificates by mutableStateOf(ServerCertificateTrust.trustedCertificates(context))
    /** The certificate whose removal is being confirmed, or null while listing. */
    var certificatePendingRemoval: ServerCertificateTrust.TrustedCertificate? by mutableStateOf(null)
    /** Index into [diagnosticsEntries] when a single record is open, or null while listing. */
    var diagnosticsOpenIndex: Int? by mutableStateOf(null)
    /** Scroll target for the open record, driven by Up/Down. */
    var diagnosticsDetailScroll by mutableIntStateOf(0)
    /** Set when handleKeyEvent consumes a Back KeyDown, so the BackHandler echo can be ignored. */
    private var backAlreadyHandledForThisPress = false
    var use24HourClock by mutableStateOf(SharedPreferencesUtil.use24HourClock(context))
    var useTrailerWebView by mutableStateOf(SharedPreferencesUtil.useTrailerWebView(context))
    val authType = SharedPreferencesUtil.getConfig(context)?.authType ?: "unknown"
    val displayName = SharedPreferencesUtil.getUserDisplayName(context) ?: ""
    val mediaServerType = SharedPreferencesUtil.getMediaServerType(context).name
    
    // Format the server type for display
    val serverType = formatServerType(SharedPreferencesUtil.getServerType(context))

    // App Language state
    var appLanguage by mutableStateOf(SharedPreferencesUtil.getAppLanguage(context) ?: "en")

    // Discovery Language state
    var discoveryLanguage by mutableStateOf(SharedPreferencesUtil.getDiscoveryLanguage(context))
    
    // Default Streaming Region state
    var defaultStreamingRegion by mutableStateOf(SharedPreferencesUtil.getDefaultStreamingRegion(context))
    var defaultStreamingRegionCount by mutableIntStateOf(0)
    var defaultStreamingRegions by mutableStateOf<List<Region>>(emptyList())

    private fun formatServerType(serverType: String): String {
        return when (serverType.uppercase()) {
            "OVERSEERR" -> "Overseerr"
            "JELLYSEERR" -> "Jellyseerr"
            "SEERR" -> "Seerr"
            "UNKNOWN" -> "Unknown"
            else -> serverType // Fallback to the original value
        }
    }

    // Language options (code to display-name string res). Single source of truth: LanguageCatalog.
    val discoveryLanguageOptions = LanguageCatalog.languages
    val appLanguageOptions = LanguageCatalog.languages

    fun getAppLanguageLabelRes(code: String): Int = LanguageCatalog.nameRes(code)

    fun getDiscoveryLanguageLabelRes(code: String): Int = LanguageCatalog.nameRes(code)

    /**
     * Entry point for the screen's BackHandler.
     *
     * One physical press arrives twice: [handleKeyEvent] consumes the KeyDown, then the
     * un-consumed KeyUp reaches the activity and fires the BackHandler. That was harmless while
     * handleBack only flipped one flag, but it silently skips a level now that an open diagnostic
     * record is closed first. Swallow exactly the echo of a press we already handled.
     */
    fun handleBackFromSystem() {
        if (backAlreadyHandledForThisPress) {
            backAlreadyHandledForThisPress = false
            return
        }
        handleBack()
    }

    fun handleBack() {
        if (BuildConfig.DEBUG) {
            Log.d("SettingsScreenController", "handleBack called - isSubMenuOpen: $isSubMenuOpen")
        }
        if (closeDiagnosticsDetail()) {
            return
        }
        if (certificatePendingRemoval != null) {
            showCertificateList(certificatePendingRemoval)
            return
        }
        if (isSubMenuOpen) {
            isSubMenuOpen = false
            currentSubMenu = null
            diagnosticsConfirmingClear = false
            certificatePendingRemoval = null
        } else {
            onDismiss()
        }
    }

    fun handleKeyEvent(event: KeyEvent): Boolean {
        // An open diagnostic record owns Up/Down (scrolling) and Left (close) while it is showing.
        // Back is left to the shared branch below, which routes through handleBack() and closes
        // the record before the submenu.
        if (isSubMenuOpen && diagnosticsOpenIndex != null) {
            if (handleDiagnosticsDetailKey(event)) return true
            if (event.key == Key.DirectionLeft && event.type == KeyEventType.KeyDown) {
                closeDiagnosticsDetail()
                return true
            }
            if (KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode) && event.type == KeyEventType.KeyDown) {
                return true
            }
        }
        return when {
            event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown -> {
                if (isSubMenuOpen) {
                    // Handle Default Streaming Region specially since it uses dynamic data
                    subMenuSelectedIndex = if (currentSubMenu?.title == context.getString(R.string.settingsMenu_defaultStreamingRegion)) {
                        (subMenuSelectedIndex - 1).coerceAtLeast(0)
                    } else {
                        (subMenuSelectedIndex - 1).coerceAtLeast(0)
                    }
                } else {
                    selectedIndex = (selectedIndex - 1).coerceAtLeast(0)
                }
                true
            }

            event.key == Key.DirectionDown && event.type == KeyEventType.KeyDown -> {
                if (isSubMenuOpen) {
                    // Handle Default Streaming Region specially since it uses dynamic data
                    if (currentSubMenu?.title == context.getString(R.string.settingsMenu_defaultStreamingRegion)) {
                        val maxIndex = (defaultStreamingRegionCount - 1).coerceAtLeast(0)
                        subMenuSelectedIndex = (subMenuSelectedIndex + 1).coerceAtMost(maxIndex)
                    } else {
                        subMenuSelectedIndex = (subMenuSelectedIndex + 1).coerceAtMost(
                            (currentSubMenu?.items?.size ?: 1) - 1
                        )
                    }
                } else {
                    selectedIndex = (selectedIndex + 1).coerceAtMost(menuItemOrder.size - 1)
                }
                true
            }

            event.key == Key.DirectionRight && event.type == KeyEventType.KeyDown -> {
                handleRightOrEnterKey()
            }

            KeyUtils.isEnterKey(event.nativeKeyEvent.keyCode) && event.type == KeyEventType.KeyDown -> {
                when {
                    isSubMenuOpen && currentSubMenu?.title == context.getString(R.string.settingsMenu_configMenu) && subMenuSelectedIndex == 0 -> {
                        // First close the submenu and settings menu
                        isSubMenuOpen = false
                        currentSubMenu = null
                        onDismiss()
                        // Navigate immediately - ConfigScreen will handle its own focus management
                        onOpenConfigScreen()
                        true
                    }
                    isSubMenuOpen && currentSubMenu?.title == context.getString(R.string.settingsMenu_appLanguage) -> {
                        // Update app language
                        val selected = appLanguageOptions[subMenuSelectedIndex].first
                        updateAppLanguage(selected)
                        isSubMenuOpen = false
                        currentSubMenu = null
                        true
                    }
                    isSubMenuOpen && currentSubMenu?.title == context.getString(R.string.settingsMenu_discoveryMenu) -> {
                        // Update discovery language
                        val selected = discoveryLanguageOptions[subMenuSelectedIndex].first
                        updateDiscoveryLanguage(selected)
                        isSubMenuOpen = false
                        currentSubMenu = null
                        true
                    }
                    isSubMenuOpen && currentSubMenu?.title == context.getString(R.string.settingsMenu_defaultStreamingRegion) -> {
                        // Handle Default Streaming Region selection
                        if (subMenuSelectedIndex >= 0 && subMenuSelectedIndex < defaultStreamingRegions.size) {
                            val selectedRegion = defaultStreamingRegions[subMenuSelectedIndex]
                            selectDefaultStreamingRegion(selectedRegion.iso_3166_1)
                        }
                        true
                    }
                    !isSubMenuOpen && selectedItem == SettingsMenuItem.FOLDER_SELECTION -> {
                        toggleFolderSelection()
                        true
                    }
                    !isSubMenuOpen && selectedItem == SettingsMenuItem.CLOCK_FORMAT -> {
                        toggleClockFormat()
                        true
                    }
                    isSubMenuOpen && currentSubMenu?.title == context.getString(R.string.settingsMenu_diagnostics) -> {
                        handleDiagnosticsEnter()
                        true
                    }
                    isSubMenuOpen && currentSubMenu?.title == context.getString(R.string.settingsMenu_certificates) -> {
                        handleCertificatesEnter()
                        true
                    }
                    isSubMenuOpen && currentSubMenu?.title == context.getString(R.string.settingsMenu_trailerPlayer) -> {
                        setTrailerWebView(subMenuSelectedIndex == 0)
                        isSubMenuOpen = false
                        currentSubMenu = null
                        true
                    }
                    else -> handleRightOrEnterKey()
                }
            }

            event.key == Key.DirectionLeft && event.type == KeyEventType.KeyDown -> {
                // Left only closes submenu; exit Settings only via Back
                if (isSubMenuOpen) {
                    handleBack()
                }
                true
            }

            event.key == Key.Back && event.type == KeyEventType.KeyDown -> {
                backAlreadyHandledForThisPress = true
                handleBack()
                true
            }

            else -> false
        }
    }

    private fun handleRightOrEnterKey(): Boolean {
        if (!isSubMenuOpen) {
            if (selectedItem == SettingsMenuItem.USER_PROFILES) {
                onOpenUserProfilesScreen()
                return true
            }
            isSubMenuOpen = true
            currentSubMenu = when (selectedItem) {
                SettingsMenuItem.CONFIG_API -> SubMenu(
                    context.getString(R.string.settingsMenu_configMenu),
                    listOf(MenuItem(context.getString(R.string.settingsMenu_edit), ""))
                )
                SettingsMenuItem.APP_LANGUAGE -> SubMenu(
                    context.getString(R.string.settingsMenu_appLanguage),
                    appLanguageOptions.map { (code, res) -> MenuItem(context.getString(res), code) }
                )
                SettingsMenuItem.DISCOVERY_LANGUAGE -> SubMenu(
                    context.getString(R.string.settingsMenu_discoveryMenu),
                    discoveryLanguageOptions.map { (code, res) -> MenuItem(context.getString(res), code) }
                )
                SettingsMenuItem.DEFAULT_STREAMING_REGION -> SubMenu(
                    context.getString(R.string.settingsMenu_defaultStreamingRegion),
                    emptyList()
                )
                SettingsMenuItem.TRAILER_PLAYER -> SubMenu(
                    context.getString(R.string.settingsMenu_trailerPlayer),
                    listOf(
                        MenuItem(context.getString(R.string.settingsMenu_trailerPlayer_inApp), "inApp"),
                        MenuItem(context.getString(R.string.settingsMenu_trailerPlayer_youtubeApp), "youtubeApp")
                    )
                )
                SettingsMenuItem.CERTIFICATES -> {
                    trustedCertificates = ServerCertificateTrust.trustedCertificates(context)
                    certificatePendingRemoval = null
                    // An empty list has nothing to select, so the panel stays a description.
                    if (trustedCertificates.isEmpty()) null else certificateListSubMenu()
                }
                SettingsMenuItem.DIAGNOSTICS -> {
                    refreshDiagnostics()
                    diagnosticsConfirmingClear = false
                    SubMenu(
                        context.getString(R.string.settingsMenu_diagnostics),
                        diagnosticsSubMenuItems()
                    )
                }
                SettingsMenuItem.ABOUT -> SubMenu(
                    context.getString(R.string.settingsMenu_aboutMenu),
                    emptyList()
                )
                // FOLDER_SELECTION, CLOCK_FORMAT are toggles;
                // CHECK_FOR_UPDATE handled by the outer onKeyEvent in SettingsScreen
                else -> null
            }
            subMenuSelectedIndex = when (selectedItem) {
                SettingsMenuItem.APP_LANGUAGE -> appLanguageOptions.indexOfFirst { it.first == appLanguage }.coerceAtLeast(0)
                SettingsMenuItem.DISCOVERY_LANGUAGE -> discoveryLanguageOptions.indexOfFirst { it.first == discoveryLanguage }.coerceAtLeast(0)
                SettingsMenuItem.TRAILER_PLAYER -> if (useTrailerWebView) 0 else 1
                else -> 0
            }
            if (currentSubMenu == null) {
                isSubMenuOpen = false
                return false
            }
            return true
        }
        return false
    }

    private fun certificateListSubMenu() = SubMenu(
        context.getString(R.string.settingsMenu_certificates),
        trustedCertificates.map { MenuItem(it.host, it.fingerprint) }
    )

    /** Back to the certificate list, with the cursor on [focus] when it is still there. */
    private fun showCertificateList(focus: ServerCertificateTrust.TrustedCertificate?) {
        certificatePendingRemoval = null
        trustedCertificates = ServerCertificateTrust.trustedCertificates(context)
        if (trustedCertificates.isEmpty()) {
            isSubMenuOpen = false
            currentSubMenu = null
            return
        }
        currentSubMenu = certificateListSubMenu()
        subMenuSelectedIndex = trustedCertificates
            .indexOfFirst { it.host == focus?.host && it.fingerprint == focus.fingerprint }
            .coerceAtLeast(0)
    }

    /** Enter on Trusted certificates: ask about the selected one, then keep or remove it. */
    private fun handleCertificatesEnter() {
        val pending = certificatePendingRemoval
        if (pending == null) {
            val selected = trustedCertificates.getOrNull(subMenuSelectedIndex) ?: return
            certificatePendingRemoval = selected
            currentSubMenu = SubMenu(
                context.getString(R.string.settingsMenu_certificates),
                listOf(
                    MenuItem(context.getString(R.string.certificates_keep), "keep"),
                    MenuItem(context.getString(R.string.certificates_remove), "remove")
                )
            )
            // Land on Keep so an extra Enter cannot remove it by accident.
            subMenuSelectedIndex = 0
            return
        }
        if (currentSubMenu?.items?.getOrNull(subMenuSelectedIndex)?.value == "remove") {
            ServerCertificateTrust.remove(context, pending)
            showCertificateList(null)
        } else {
            showCertificateList(pending)
        }
    }

    fun refreshDiagnostics() {
        diagnosticsEntries = ca.devmesh.seerrtv.util.DiagnosticsLog.entries(context)
    }

    /**
     * Rows for the Diagnostics panel: one per recorded problem, then the Clear action.
     * The confirmation replaces the Clear row so it cannot be triggered by a stray second Enter.
     */
    fun diagnosticsSubMenuItems(): List<MenuItem> = buildList {
        diagnosticsEntries.forEachIndexed { index, entry ->
            add(MenuItem(entry.summary, "entry:$index"))
        }
        if (diagnosticsEntries.isNotEmpty()) {
            if (diagnosticsConfirmingClear) {
                add(MenuItem(context.getString(R.string.diagnostics_clearCancel), "cancel"))
                add(MenuItem(context.getString(R.string.diagnostics_clearConfirm), "confirm"))
            } else {
                add(MenuItem(context.getString(R.string.diagnostics_clear), "clear"))
            }
        }
    }

    private fun rebuildDiagnosticsSubMenu() {
        currentSubMenu = SubMenu(
            context.getString(R.string.settingsMenu_diagnostics),
            diagnosticsSubMenuItems()
        )
    }

    /** Enter on the Diagnostics panel: open a record, arm the clear, or act on the confirmation. */
    private fun handleDiagnosticsEnter() {
        if (diagnosticsOpenIndex != null) return
        when (val action = currentSubMenu?.items?.getOrNull(subMenuSelectedIndex)?.value) {
            null -> return
            "clear" -> {
                diagnosticsConfirmingClear = true
                rebuildDiagnosticsSubMenu()
                // Land on Cancel so an extra Enter cannot wipe the log by accident.
                subMenuSelectedIndex = diagnosticsEntries.size
            }
            "cancel" -> {
                diagnosticsConfirmingClear = false
                rebuildDiagnosticsSubMenu()
                subMenuSelectedIndex = diagnosticsEntries.size
            }
            "confirm" -> {
                ca.devmesh.seerrtv.util.DiagnosticsLog.clear(context)
                diagnosticsConfirmingClear = false
                refreshDiagnostics()
                rebuildDiagnosticsSubMenu()
                subMenuSelectedIndex = 0
            }
            else -> if (action.startsWith("entry:")) {
                diagnosticsOpenIndex = action.removePrefix("entry:").toIntOrNull()
                diagnosticsDetailScroll = 0
            }
        }
    }

    /** True if the key was consumed by an open diagnostic record. */
    private fun handleDiagnosticsDetailKey(event: KeyEvent): Boolean {
        if (diagnosticsOpenIndex == null) return false
        return when {
            event.key == Key.DirectionUp && event.type == KeyEventType.KeyDown -> {
                diagnosticsDetailScroll = (diagnosticsDetailScroll - 160).coerceAtLeast(0)
                true
            }
            event.key == Key.DirectionDown && event.type == KeyEventType.KeyDown -> {
                diagnosticsDetailScroll += 160
                true
            }
            else -> false
        }
    }

    /** Closes an open record. Returns true if there was one to close. */
    fun closeDiagnosticsDetail(): Boolean {
        if (diagnosticsOpenIndex == null) return false
        diagnosticsOpenIndex = null
        diagnosticsDetailScroll = 0
        return true
    }

    fun toggleFolderSelection() {
        folderSelectionEnabled = !folderSelectionEnabled
        SharedPreferencesUtil.setFolderSelectionEnabled(context, folderSelectionEnabled)
    }

    fun toggleClockFormat() {
        use24HourClock = !use24HourClock
        SharedPreferencesUtil.setUse24HourClock(context, use24HourClock)
    }

    fun setTrailerWebView(value: Boolean) {
        useTrailerWebView = value
        SharedPreferencesUtil.setUseTrailerWebView(context, value)
    }

    private fun updateDiscoveryLanguage(newValue: String) {
        discoveryLanguage = newValue
        SharedPreferencesUtil.setDiscoveryLanguage(context, newValue)
    }


    fun selectDiscoveryLanguage(index: Int) {
        val selected = discoveryLanguageOptions[index].first
        discoveryLanguage = selected
        SharedPreferencesUtil.setDiscoveryLanguage(context, selected)
        isSubMenuOpen = false
        currentSubMenu = null
    }
    
    fun getDefaultStreamingRegionDisplayName(): String {
        // For now, return the region code. In a real implementation, you might want to look up the display name
        // from a list of regions, but since we don't have that cached, we'll just return the code
        return defaultStreamingRegion
    }
    
    fun selectDefaultStreamingRegion(regionCode: String) {
        defaultStreamingRegion = regionCode
        SharedPreferencesUtil.setDefaultStreamingRegion(context, regionCode)
        isSubMenuOpen = false
        currentSubMenu = null
    }

    private fun updateAppLanguage(newValue: String) {
        appLanguage = newValue
        SharedPreferencesUtil.setAppLanguage(context, newValue)
        // Restart the activity to apply the language change
        (context as? android.app.Activity)?.recreate()
    }

    fun selectAppLanguage(index: Int) {
        val selected = appLanguageOptions[index].first
        updateAppLanguage(selected)
        isSubMenuOpen = false
        currentSubMenu = null
    }
}

/**
 * Settings > Trusted certificates: server certificates the user chose to trust (a home server
 * with a self-signed certificate). OK on one asks whether to remove it; a removed certificate is
 * asked about again the next time the server presents it.
 */
@Composable
fun CertificatesSubMenu(controller: SettingsScreenController) {
    val certificates = controller.trustedCertificates
    val pending = controller.certificatePendingRemoval
    val rowsFocusable = controller.isSubMenuOpen
    val listState = rememberLazyListState()

    LaunchedEffect(controller.subMenuSelectedIndex, rowsFocusable, pending) {
        if (rowsFocusable && pending == null && controller.subMenuSelectedIndex in certificates.indices) {
            listState.animateScrollToItem(controller.subMenuSelectedIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .background(Color(0xFF1F2937))
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_certificates),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            text = stringResource(
                when {
                    certificates.isEmpty() -> R.string.certificates_emptyHint
                    pending != null -> R.string.certificates_removeHint
                    else -> R.string.certificates_description
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 16.dp)
        )

        if (pending != null) {
            Text(
                text = stringResource(R.string.certificates_removePrompt, pending.host),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            CertificateSummary(pending, showFingerprint = true)
            Spacer(modifier = Modifier.height(16.dp))
            controller.currentSubMenu?.items.orEmpty().forEachIndexed { index, row ->
                val isFocused = index == controller.subMenuSelectedIndex
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (row.value == "remove") Color(0xFFF87171) else Color.White,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isFocused) Color(0xFF374151) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            return@Column
        }

        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            itemsIndexed(certificates) { index, certificate ->
                val isFocused = rowsFocusable && index == controller.subMenuSelectedIndex
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isFocused) Color(0xFF374151) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = certificate.host,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color(0xFFBB86FC)
                    )
                    CertificateSummary(certificate, showFingerprint = false)
                }
            }
        }
    }
}

@Composable
private fun CertificateSummary(certificate: ServerCertificateTrust.TrustedCertificate, showFingerprint: Boolean) {
    val textColor = Color.White.copy(alpha = 0.85f)
    Text(
        text = stringResource(R.string.certificates_issuedTo, certificate.issuedTo),
        style = MaterialTheme.typography.bodySmall,
        color = textColor
    )
    Text(
        text = stringResource(
            R.string.certificates_dates,
            ServerCertificateTrust.formatDate(certificate.addedAt),
            ServerCertificateTrust.formatDate(certificate.lastUsedAt)
        ),
        style = MaterialTheme.typography.bodySmall,
        color = textColor
    )
    val expired = certificate.expiresAt in 1 until System.currentTimeMillis()
    Text(
        text = stringResource(
            if (expired) R.string.certificates_expired else R.string.certificates_expires,
            ServerCertificateTrust.formatDate(certificate.expiresAt)
        ),
        style = MaterialTheme.typography.bodySmall,
        color = if (expired) Color(0xFFF59E0B) else textColor
    )
    if (showFingerprint) {
        Text(
            text = "SHA-256: " + certificate.fingerprint,
            style = MaterialTheme.typography.bodySmall,
            color = textColor
        )
    }
}

/**
 * Settings > Diagnostics: problems the app recorded instead of crashing.
 *
 * Shows a scrollable list of records; pressing OK opens one full-screen so the user can screenshot
 * it for support. A Clear action at the end of the list wipes the log behind a confirmation.
 */
@Composable
fun DiagnosticsSubMenu(controller: SettingsScreenController) {
    val openIndex = controller.diagnosticsOpenIndex
    val entry = openIndex?.let { controller.diagnosticsEntries.getOrNull(it) }
    if (entry != null) {
        DiagnosticsDetailView(controller, entry)
    } else {
        DiagnosticsListView(controller)
    }
}

@Composable
private fun DiagnosticsListView(controller: SettingsScreenController) {
    val entries = controller.diagnosticsEntries
    val rows = controller.diagnosticsSubMenuItems()
    val rowsFocusable = controller.isSubMenuOpen
    val formatter = remember {
        java.text.SimpleDateFormat("MMM d, HH:mm", java.util.Locale.getDefault())
    }
    val listState = rememberLazyListState()

    LaunchedEffect(controller.subMenuSelectedIndex, rowsFocusable) {
        if (rowsFocusable && controller.subMenuSelectedIndex in rows.indices) {
            listState.animateScrollToItem(controller.subMenuSelectedIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .background(Color(0xFF1F2937))
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.settingsMenu_diagnostics),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Text(
            text = stringResource(
                if (entries.isEmpty()) R.string.settingsMenu_diagnosticsDescription
                else R.string.diagnostics_openHint
            ),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 16.dp)
        )

        if (entries.isEmpty()) {
            Text(
                text = stringResource(R.string.diagnostics_emptyHint),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f)
            )
            return@Column
        }

        if (controller.diagnosticsConfirmingClear) {
            Text(
                text = stringResource(R.string.diagnostics_clearConfirmPrompt),
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFF59E0B),
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }

        LazyColumn(state = listState, modifier = Modifier.weight(1f)) {
            itemsIndexed(rows) { index, row ->
                val isFocused = rowsFocusable && index == controller.subMenuSelectedIndex
                val recorded = entries.getOrNull(index)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (isFocused) Color(0xFF374151) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (recorded != null) {
                        Column {
                            Text(
                                text = buildString {
                                    append(formatter.format(java.util.Date(recorded.timestamp)))
                                    append("  ·  ")
                                    append(recorded.category)
                                    if (recorded.repeatCount > 1) {
                                        append("  ·  ×")
                                        append(recorded.repeatCount)
                                    }
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFBB86FC)
                            )
                            Text(
                                text = recorded.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = row.title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (row.value == "confirm") Color(0xFFF87171) else Color.White
                        )
                    }
                }
            }
        }
    }
}

/**
 * A single record, laid out to be readable in a photo of the TV screen — the intended way for a
 * user to get this to us on Discord.
 */
@Composable
private fun DiagnosticsDetailView(
    controller: SettingsScreenController,
    entry: ca.devmesh.seerrtv.util.DiagnosticEntry
) {
    val scrollState = rememberScrollState()
    val formatter = remember {
        java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
    }

    LaunchedEffect(controller.diagnosticsDetailScroll) {
        scrollState.animateScrollToCompat(
            controller.diagnosticsDetailScroll.coerceAtMost(scrollState.maxValue)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth()
            .background(Color(0xFF1F2937))
            .padding(start = 24.dp, end = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN, bottom = SCREEN_TOP_MARGIN)
    ) {
        Text(
            text = stringResource(R.string.diagnostics_detailTitle),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White
        )
        Text(
            text = stringResource(R.string.diagnostics_backHint),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Column(modifier = Modifier.verticalScroll(scrollState)) {
            Text(
                text = entry.category,
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFBB86FC)
            )
            Text(
                text = formatter.format(java.util.Date(entry.timestamp)),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f)
            )
            Text(
                text = stringResource(R.string.diagnostics_appVersion, entry.appVersion),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.7f)
            )
            if (entry.repeatCount > 1) {
                Text(
                    text = stringResource(R.string.diagnostics_repeated, entry.repeatCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFF59E0B)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = entry.summary,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = entry.detail,
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

data class MenuItem(val title: String, val value: String)
data class SubMenu(val title: String, val items: List<MenuItem>)