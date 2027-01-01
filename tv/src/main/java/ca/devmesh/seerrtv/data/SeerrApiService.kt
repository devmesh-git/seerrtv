package ca.devmesh.seerrtv.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.mutableStateOf
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.util.AvatarUrlResolver
import ca.devmesh.seerrtv.model.AuthType
import ca.devmesh.seerrtv.model.CombinedCredits
import ca.devmesh.seerrtv.model.Discover
import ca.devmesh.seerrtv.model.Media
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.model.MediaInfo
import ca.devmesh.seerrtv.model.MediaServerType
import ca.devmesh.seerrtv.model.Movie
import ca.devmesh.seerrtv.model.PaginatedMediaResponse
import ca.devmesh.seerrtv.model.Person
import ca.devmesh.seerrtv.model.PersonDetails
import ca.devmesh.seerrtv.model.RadarrServerInfo
import ca.devmesh.seerrtv.model.RatingsCombinedResponse
import ca.devmesh.seerrtv.model.RatingsFlatResponse
import ca.devmesh.seerrtv.model.RatingsResponse
import ca.devmesh.seerrtv.model.RottenTomatoesRating
import ca.devmesh.seerrtv.model.SearchResponse
import ca.devmesh.seerrtv.model.SearchResult
import ca.devmesh.seerrtv.model.SimilarMediaItem
import ca.devmesh.seerrtv.model.SimilarMediaResponse
import ca.devmesh.seerrtv.model.SonarrServerInfo
import ca.devmesh.seerrtv.model.TV
import ca.devmesh.seerrtv.util.DiagnosticsLog
import ca.devmesh.seerrtv.util.Permission
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.reflect.KType
import kotlin.reflect.typeOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.subclass
import kotlinx.serialization.Serializable
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.serializer
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Codec for the persisted startup caches (user info aside — that's plain prefs fields).
 * Top-level rather than a class property so the constructor's `init` seeding can run before the
 * class's own `json` property (declared further down) is initialized.
 */
internal val startupCacheJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/**
 * The codec every Seerr API response is decoded through, and every request body encoded through.
 *
 * Top-level and `internal` rather than a private class property so the contract tests can decode
 * fixtures using the *same* configuration the app uses. A test that re-declares these flags is
 * testing a copy: flip `coerceInputValues` here and the mirrored version keeps passing while the
 * app changes behaviour.
 */
internal val seerrApiJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    serializersModule = SerializersModule {
        polymorphic(SearchResult::class) {
            subclass(Movie::class)
            subclass(TV::class)
            subclass(Person::class)
        }
    }
}

class SeerrApiService @Inject constructor(
    internal var config: SeerrConfig,
    internal val context: Context
) {
    internal data class AuthToken(
        val connectSid: String,
        val csrfCookieValue: String? = null,
        val xsrfToken: String? = null,
        val expiresAt: Instant
    )

    data class UserInfo(
        val id: Int,
        val displayName: String,
        val permissions: Int,
        val avatar: String? = null,
        val remoteAvatarUrl: String? = null
    )

    internal var currentAuthToken: AuthToken? = null
    /** CSRF cookies when using API key + Seerr CSRF protection (no connect.sid). */
    internal var apiKeyCsrfCookieValue: String? = null
    internal var apiKeyXsrfToken: String? = null
    // Snapshot state (not a plain var) so composables that read the current user's permissions
    // during composition — e.g. the details screen's Request-button gate — recompose when the
    // resume-time auth refresh updates them.
    internal var currentUserInfoState: UserInfo? by mutableStateOf(null)
    internal var cachedRadarrData: RadarrServerInfo? = null
    internal var cachedSonarrData: SonarrServerInfo? = null

    internal var apiUrl = buildApiUrl(config)

    /** The host of the configured server, or null when none is set up. */
    val serverHost: String? get() = apiUrl.toHttpUrlOrNull()?.host

    init {
        // Seed in-memory startup state from the last persisted copies. Launching an external
        // app (e.g. the YouTube trailer player) can get this process killed on memory-constrained
        // TVs; Android then restores the UI straight back to the details screen without running
        // the splash-time loads (testAuthentication, loadRadarr/SonarrConfiguration) that
        // normally populate these — leaving permissions null (silently hiding the Request
        // button) and the 4K capability / request-modal options empty. Later successful loads
        // overwrite these seeds (and the permissions-driven UI reacts, since
        // currentUserInfoState is snapshot state).
        currentUserInfoState = restoreSavedUserInfo()
        cachedRadarrData = restoreSavedRadarrData()
        cachedSonarrData = restoreSavedSonarrData()
    }

    private val paginationStates = mutableMapOf<String, MutablePaginationInfo>()
    
    internal companion object {
        const val DEFAULT_PAGE_SIZE = 20
        /** Visible items a paged load aims for before it stops topping up (see [fetchSinglePage]). */
        const val MIN_VISIBLE_RESULTS_PER_LOAD = 12
        /** Upper bound on server round-trips for a single paged load. */
        const val MAX_PAGES_PER_LOAD = 5
        val DUPLICATE_SLASHES = Regex("([^:])//+")
        /** How long one /settings/public response is shared (see [getPublicSettings]). */
        const val PUBLIC_SETTINGS_TTL_MS = 30_000L
        const val COOKIE_CONNECT_SID = "connect.sid"
        const val COOKIE_CSRF = "_csrf"
        const val COOKIE_XSRF = "XSRF-TOKEN"
        val SIGN_IN_ENDPOINTS = listOf("auth/local", "auth/jellyfin", "auth/plex")
    }

    private fun HttpRequestBuilder.applySeerrAuthHeaders(endpoint: String, raw: Boolean, method: HttpMethod) {
        if (raw) return

        when (config.getAuthType()) {
            AuthType.ApiKey -> {
                if (config.apiKey.isNotBlank()) {
                    header("X-Api-Key", config.apiKey)
                }
                val cookieParts = mutableListOf<String>()
                apiKeyCsrfCookieValue?.let { cookieParts.add("$COOKIE_CSRF=$it") }
                if (cookieParts.isNotEmpty()) {
                    header("Cookie", cookieParts.joinToString("; "))
                }
                if (method.isUnsafe() && !apiKeyXsrfToken.isNullOrBlank()) {
                    header("X-XSRF-TOKEN", apiKeyXsrfToken!!)
                }
            }
            // Session auth: the sign-in endpoints go without the old cookie.
            AuthType.LocalUser, AuthType.Jellyfin, AuthType.Emby, AuthType.Plex -> {
                val t = currentAuthToken
                if (SIGN_IN_ENDPOINTS.none { endpoint.startsWith(it) } && t != null) {
                    header("Cookie", buildSessionCookieHeader(t))
                    if (method.isUnsafe() && !t.xsrfToken.isNullOrBlank()) {
                        header("X-XSRF-TOKEN", t.xsrfToken)
                    }
                }
            }
        }
    }

    internal fun getOrCreatePaginationState(endpoint: String): MutablePaginationInfo {
        return paginationStates.getOrPut(endpoint) { MutablePaginationInfo() }
    }

    fun resetPaginationState(endpoint: String) {
        paginationStates[endpoint] = MutablePaginationInfo()
    }

    // --- Content visibility (Seerr blocklist / "hide available" / "hide requested") -------------
    // Seerr returns blocklisted and already-available titles to every API caller and hides them in
    // its web client instead, so SeerrTV has to apply the same rules itself. See
    // [MediaVisibility] for the exact rules this mirrors.

    /** Server-side "Hide Available" / "Hide Blocklisted" / "Hide Requested", from /settings/public. */
    private var serverHideAvailable: Boolean = SharedPreferencesUtil.getServerHideAvailable(context)
    private var serverHideBlocklisted: Boolean = SharedPreferencesUtil.getServerHideBlocklisted(context)
    private var serverHideRequested: Boolean = SharedPreferencesUtil.getServerHideRequested(context)

    /** Current user's visibility rules; recomputed per call so a permissions refresh takes effect. */
    internal fun currentVisibility(): MediaVisibility {
        val permissions = currentUserInfoState?.permissions
            ?: SharedPreferencesUtil.getSavedUserId(context)
                ?.let { SharedPreferencesUtil.getSavedUserPermissions(context, it) }
            ?: Permission.NONE.value
        return MediaVisibility(
            userPermissions = permissions,
            hideAvailable = serverHideAvailable,
            hideBlocklisted = serverHideBlocklisted,
            hideRequested = serverHideRequested
        )
    }

    // /settings/public is read at startup for the media-server type and for the content
    // visibility flags, from three places within a few seconds. One response is shared for a
    // short while; it is dropped whenever the server configuration changes.
    private var publicSettingsCache: Pair<Long, PublicSettingsResponse>? = null
    private val publicSettingsLock = Mutex()

    internal suspend fun getPublicSettings(): ApiResult<PublicSettingsResponse> {
        publicSettingsLock.lock()
        try {
            publicSettingsCache
                ?.takeIf { System.currentTimeMillis() - it.first < PUBLIC_SETTINGS_TTL_MS }
                ?.let { return ApiResult.Success(it.second) }
            val result = executeApiCall<PublicSettingsResponse>("settings/public")
            if (result is ApiResult.Success) publicSettingsCache = System.currentTimeMillis() to result.data
            return result
        } finally {
            publicSettingsLock.unlock()
        }
    }

    /**
     * Refreshes the cached public settings. Called after a successful authentication; failures are
     * non-fatal and simply keep the last known (or default: hide nothing) values.
     */
    suspend fun refreshContentVisibilitySettings() {
        when (val result = getPublicSettings()) {
            is ApiResult.Success -> {
                val data = result.data
                serverHideAvailable = data.hideAvailable ?: false
                serverHideBlocklisted = data.hideBlocklisted ?: data.hideBlacklisted ?: false
                serverHideRequested = data.hideRequested ?: false
                SharedPreferencesUtil.saveServerContentVisibility(
                    context,
                    hideAvailable = serverHideAvailable,
                    hideBlocklisted = serverHideBlocklisted,
                    hideRequested = serverHideRequested
                )
                Log.d(
                    "SeerrApiService",
                    "Content visibility settings: hideAvailable=$serverHideAvailable, " +
                        "hideBlocklisted=$serverHideBlocklisted, hideRequested=$serverHideRequested"
                )
            }
            else -> Log.d("SeerrApiService", "Could not read /settings/public; keeping cached content visibility")
        }
    }

    private fun MediaInfo?.isHiddenBy(visibility: MediaVisibility, policy: VisibilityPolicy, mediaType: String?): Boolean =
        visibility.isHidden(
            this?.status, this?.status4k, mediaType ?: this?.mediaType, this?.hasActiveRequest == true, policy
        )

    /** Drops titles the current user must not see. Mirrors Seerr's ListView/MediaSlider/useDiscover. */
    internal fun List<Media>.applyVisibility(policy: VisibilityPolicy = VisibilityPolicy.DISCOVER): List<Media> {
        val visibility = currentVisibility()
        if (policy == VisibilityPolicy.NONE || visibility.hidesNothing()) return this
        return filterNot { media ->
            visibility.isHidden(
                status = media.mediaInfo?.status ?: media.status,
                status4k = media.mediaInfo?.status4k ?: media.status4k,
                mediaType = media.mediaType,
                hasActiveRequest = media.mediaInfo?.hasActiveRequest == true,
                policy = policy
            )
        }
    }

    @JvmName("applyVisibilityToSearchResults")
    internal fun List<SearchResult>.applyVisibility(policy: VisibilityPolicy = VisibilityPolicy.SEARCH): List<SearchResult> {
        val visibility = currentVisibility()
        if (policy == VisibilityPolicy.NONE || visibility.hidesNothing()) return this
        return filterNot { it.mediaInfo.isHiddenBy(visibility, policy, it.mediaType) }
    }

    @JvmName("applyVisibilityToSimilarMedia")
    internal fun List<SimilarMediaItem>.applyVisibility(policy: VisibilityPolicy = VisibilityPolicy.DISCOVER): List<SimilarMediaItem> {
        val visibility = currentVisibility()
        if (policy == VisibilityPolicy.NONE || visibility.hidesNothing()) return this
        return filterNot { it.mediaInfo.isHiddenBy(visibility, policy, it.mediaType) }
    }

    internal fun Discover.withVisibleResults(policy: VisibilityPolicy = VisibilityPolicy.DISCOVER): Discover =
        copy(results = results.applyVisibility(policy))

    internal fun SimilarMediaResponse.withVisibleResults(policy: VisibilityPolicy = VisibilityPolicy.DISCOVER): SimilarMediaResponse =
        copy(results = results.applyVisibility(policy))

    /**
     * Builds the `/api/v1` base URL from a config.
     *
     * Deliberately does NOT reject a blank hostname: this runs from a field initializer, and on a
     * fresh install Hilt constructs the service with `hostname = ""` (see AppModule) — throwing
     * here would crash first launch. Note the blank case produces `http:///api/v1`, which OkHttp
     * "repairs" into a request against a host literally named `api` rather than failing, so the
     * "no server configured" case is caught at request time in [executeApiCall] instead.
     */
    private fun buildApiUrl(config: SeerrConfig): String {
        // Use sanitized host/protocol so even stored or legacy configs get cleaned
        val protocol = SharedPreferencesUtil.sanitizeProtocolForApi(config.protocol)
        val hostname = SharedPreferencesUtil.sanitizeHostnameForApi(config.hostname, stripPort = false)
        val url = "$protocol://$hostname/api/v1"
            .replace(Regex("([^:])//+"), "$1/")

        require(url.isNotBlank()) { "API URL must not be blank" }

        val parsed = url.toHttpUrlOrNull()
        if (parsed == null) {
            Log.e("SeerrApiService", "Invalid API base URL: $url")
        }
        require(parsed != null) { "Invalid server URL. Please check the hostname and protocol." }

        return url
    }

    fun getCurrentUserInfo(): UserInfo? = currentUserInfoState

    /** Site origin for Seerr (no `/api/v1` suffix); used for `/avatarproxy/...` paths. */
    // The image interceptor asks for the origin on every image request, TMDB ones included, so
    // it is computed once per config (updateConfig replaces the config object).
    @Volatile
    private var seerrOriginCache: Pair<SeerrConfig, String>? = null

    fun getSeerrOrigin(): String {
        val current = config
        seerrOriginCache?.let { (cachedConfig, origin) -> if (cachedConfig === current) return origin }
        val protocol = SharedPreferencesUtil.sanitizeProtocolForApi(current.protocol)
        val hostname = SharedPreferencesUtil.sanitizeHostnameForApi(current.hostname, stripPort = false)
        val origin = "$protocol://$hostname".replace(DUPLICATE_SLASHES, "$1/")
        seerrOriginCache = current to origin
        return origin
    }

    fun resolveAvatarImageUrl(avatar: String?): String? {
        val origin = getSeerrOrigin()
        if (origin.isBlank()) return null
        return AvatarUrlResolver.resolve(avatar, origin)
    }

    /** Returns an authenticated copy of [request] if it targets the Seerr origin, or null otherwise. */
    internal fun authenticateImageRequestIfNeeded(request: okhttp3.Request): okhttp3.Request? {
        val origin = getSeerrOrigin()
        if (!isSeerrHost(request.url, origin)) return null
        return buildAuthenticatedImageRequest(request, origin)
    }

    private fun buildAuthenticatedImageRequest(request: okhttp3.Request, origin: String): okhttp3.Request {
        val builder = request.newBuilder()
        builder.header("User-Agent", "SeerrTV v${BuildConfig.VERSION_NAME}")
        if (config.cloudflareEnabled && config.cfClientId.isNotBlank() && config.cfClientSecret.isNotBlank()) {
            builder.header("CF-Access-Client-Id", config.cfClientId)
            builder.header("CF-Access-Client-Secret", config.cfClientSecret)
        }
        when (config.getAuthType()) {
            AuthType.ApiKey -> {
                if (config.apiKey.isNotBlank()) {
                    builder.header("X-Api-Key", config.apiKey)
                }
                val cookieParts = mutableListOf<String>()
                apiKeyCsrfCookieValue?.let { cookieParts.add("$COOKIE_CSRF=$it") }
                if (cookieParts.isNotEmpty()) {
                    builder.header("Cookie", cookieParts.joinToString("; "))
                }
            }
            AuthType.LocalUser, AuthType.Jellyfin, AuthType.Emby, AuthType.Plex -> {
                currentAuthToken?.let { token ->
                    builder.header("Cookie", buildSessionCookieHeader(token))
                }
            }
        }
        return builder.build()
    }

    fun getAuthType(): AuthType = config.getAuthType()

    @Serializable
    data class SetupIdResponse(val id: String)

    @Serializable
    data class GenreResponse(
        val id: Int,
        val name: String,
        val backdrops: List<String> = emptyList()
    )

    /**
     * Simplified company/studio model for search results.
     * The /search/company endpoint returns minimal fields.
     */
    @Serializable
    data class CompanySearchResult(
        val id: Int,
        val name: String,
        @SerialName("logo_path") val logoPath: String? = null,
        @SerialName("origin_country") val originCountry: String? = null
    )

    @Serializable
    data class StudioResponse(
        val id: Int,
        val name: String,
        val originCountry: String,
        val description: String,
        val headquarters: String,
        val homepage: String,
        val logoPath: String
    )

    @Serializable
    data class NetworkResponse(
        val id: Int,
        val name: String,
        val originCountry: String,
        val headquarters: String,
        val homepage: String,
        val logoPath: String
    )

    @Serializable
    data class SeerrConfig(
        val protocol: String,
        val hostname: String,
        @SerialName("cloudflare_enabled") val cloudflareEnabled: Boolean = false,
        @SerialName("cf_client_id") val cfClientId: String = "",
        @SerialName("cf_client_secret") val cfClientSecret: String = "",
        @SerialName("auth_type") val authType: String,
        @SerialName("api_key") val apiKey: String = "",
        val username: String = "",
        val password: String = "",
        @SerialName("jellyfin_hostname") val jellyfinHostname: String = "",
        @SerialName("jellyfin_port") val jellyfinPort: Int = 8096,
        @SerialName("jellyfin_use_ssl") val jellyfinUseSsl: Boolean = false,
        @SerialName("jellyfin_url_base") val jellyfinUrlBase: String = "/",
        @SerialName("jellyfin_email") val jellyfinEmail: String = "",
        @SerialName("plex_client_id") val plexClientId: String = "",
        @SerialName("plex_auth_token") val plexAuthToken: String = "",
        @SerialName("is_submitted") val isSubmitted: Boolean,
        @SerialName("created_at") val createdAt: String
    ) {
        fun getAuthType(): AuthType = AuthType.entries.find { it.type == authType }
            ?: AuthType.ApiKey // Fallback to ApiKey if invalid authType is found to prevent crashes
    }

    @Serializable
    data class OverseerrApiResponse(
        val api: String,
        val version: String
    )

    @Serializable
    data class AuthRequest(
        val email: String,
        val password: String
    )

    sealed class ApiValidationResult {
        data class Success(val serverType: ServerType) : ApiValidationResult()
        /** [untrustedCertificate] is set when the server's certificate failed the checks and the user may trust it. */
        data class Error(
            val message: String,
            val code: Int? = null,
            val untrustedCertificate: ServerCertificateTrust.Untrusted? = null
        ) : ApiValidationResult()
        data class CloudflareRequired(val message: String) : ApiValidationResult()
    }

    enum class ServerType {
        OVERSEERR,
        JELLYSEERR,
        SEERR,
        UNKNOWN
    }

    internal var serverType: ServerType = ServerType.UNKNOWN

    /** Who is signed in, and where. User ids repeat between servers: the first admin is always 1. */
    data class AuthenticatedUser(val apiUrl: String, val userId: Int)

    internal val _authenticatedUser = kotlinx.coroutines.flow.MutableStateFlow<AuthenticatedUser?>(null)

    /**
     * The server and user the current session is authenticated as, or null while unauthenticated.
     *
     * Consumers that cache per-user results (discover rows, sliders, category cards) key their
     * caches on this, because results are filtered per user *before* being cached: blocklisted
     * titles are dropped for accounts that may not see them. It is published only once `auth/me`
     * has answered, so a consumer reacting to it can safely refetch — reacting to the config
     * change instead would refetch against a session that has not logged in yet.
     */
    val authenticatedUser: kotlinx.coroutines.flow.StateFlow<AuthenticatedUser?> = _authenticatedUser

    @Serializable
    data class JellyfinTestRequest(
        val username: String = "test",
        val password: String = "test",
        val hostname: String = "test"
    )

    @Serializable
    data class JellyfinAuthRequest(
        val username: String,
        val password: String,
        val hostname: String,
        val port: Int,
        val useSsl: Boolean,
        @SerialName("urlBase")
        val urlBase: String,
        @SerialName("email")
        val email: String
    )

    @Serializable
    data class JellyfinLoginRequest(
        val username: String,
        val password: String
    )

    @Serializable
    data class EmbyAuthRequest(
        val username: String,
        val password: String
    )

    @Serializable
    data class PlexPinResponse(
        val id: String,
        val code: String,
        val expiresAt: String,
        val clientIdentifier: String
    )

    @Serializable
    data class PlexAuthResponse(
        val id: String,
        val code: String,
        val authToken: String = "",
        val clientIdentifier: String
    )

    internal val json = seerrApiJson

    private val clientLock = Any()
    private var httpClient: HttpClient? = null

    /** Lazily created on first request to reduce Application/startup class-loading cost. */
    internal val client: HttpClient
        get() = synchronized(clientLock) {
            httpClient ?: createHttpClient().also { httpClient = it }
        }

    // Cache for discover/genreslider responses (home-screen genre carousel; scoped by discovery language)
    internal var cachedMovieGenreSlider: List<GenreResponse>? = null
    internal var cachedTVGenreSlider: List<GenreResponse>? = null
    internal var cachedMovieGenreSliderLanguage: String? = null
    internal var cachedTVGenreSliderLanguage: String? = null
    
    // Predefined lists of studio and network IDs from requirements
    internal val studioIds = listOf(2, 127928, 34, 174, 33, 4, 3, 521, 420, 9993, 41077)
    internal val networkIds = listOf(213, 2739, 1024, 2552, 453, 49, 4353, 2, 19, 359, 174, 67, 318, 71, 6, 16, 4330, 4, 56, 80, 13, 3353)
    
    // Cache for studios and networks data
    internal val cachedStudios = java.util.concurrent.ConcurrentHashMap<Int, StudioResponse>()
    internal val cachedNetworks = java.util.concurrent.ConcurrentHashMap<Int, NetworkResponse>()

    internal var mediaServerType: MediaServerType = MediaServerType.NOT_CONFIGURED

    init {
        Log.d("SeerrApiService", "Initializing API Service:")
        Log.d("SeerrApiService", "API URL: $apiUrl")
        Log.d("SeerrApiService", "Config Details:")
        Log.d("SeerrApiService", "- Protocol: ${config.protocol}")
        Log.d("SeerrApiService", "- Hostname: ${config.hostname}")
        Log.d("SeerrApiService", "- Auth Type: ${config.authType}")
        Log.d("SeerrApiService", "- Cloudflare Enabled: ${config.cloudflareEnabled}")
        if (config.cloudflareEnabled) {
            Log.d("SeerrApiService", "- CF Client ID: ${if (config.cfClientId.isNotBlank()) "Present" else "Not Present"}")
            Log.d("SeerrApiService", "- CF Client Secret: ${if (config.cfClientSecret.isNotBlank()) "Present" else "Not Present"}")
        }
        if (config.authType == AuthType.ApiKey.type) {
            Log.d("SeerrApiService", "- API Key: ${if (config.apiKey.isNotBlank()) "Present" else "Not Present"}")
        } else if (config.authType == AuthType.LocalUser.type) {
            Log.d("SeerrApiService", "- Username: ${if (config.username.isNotBlank()) "Present" else "Not Present"}")
        }
    }

    private fun createHttpClient(): HttpClient {
        val okHttpClient = ServerCertificateTrust.apply(OkHttpClient.Builder(), context)
            .dns(Dns.SYSTEM)
            // Connecting takes well under a second when the server is up; 10 s is still generous
            // for a tunnel, and a server that is down no longer holds each splash step for 30 s.
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .writeTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            // Fix connection pool issues that cause "Max send count exceeded" errors
            .connectionPool(ConnectionPool(maxIdleConnections = 5, keepAliveDuration = 5, java.util.concurrent.TimeUnit.MINUTES))
            .retryOnConnectionFailure(false) // Disable automatic retries to prevent accumulation
            .addInterceptor { chain -> chain.proceed(stripCredentialsOffSeerrHost(chain.request(), getSeerrOrigin())) }
            // Ktor's OkHttp engine enqueues its calls, so a non-IOException escaping the call
            // (e.g. HttpUrl.Builder.host rejecting a host at connection time) is rethrown by
            // AsyncCall.run onto a dispatcher thread and kills the process. See
            // [resilientDispatchExecutor]. Up to 8 requests per host (OkHttp's default is 5): the
            // home rows load during the splash, and with 5 the splash's own Sonarr/Radarr calls
            // queued behind them. Card details stay capped at 4 of those (CARD_DETAILS_CONCURRENCY).
            .dispatcher(
                okhttp3.Dispatcher(
                    resilientDispatchExecutor(
                        context = context,
                        threadName = "SeerrTV API Dispatcher",
                        diagnosticsCategory = context.getString(R.string.diagnostics_categoryServerRequest),
                        diagnosticsContext = "A server request failed on a network thread. " +
                            "The request was abandoned; the app kept running."
                    )
                ).apply { maxRequestsPerHost = 8 }
            )
            .build()
        return HttpClient(OkHttp) {
            engine {
                preconfigured = okHttpClient
            }
            install(ContentNegotiation) {
                json(json)
            }
            install(io.ktor.client.plugins.HttpTimeout) {
                connectTimeoutMillis = 10000
                requestTimeoutMillis = 30000
                socketTimeoutMillis = 30000
            }
            // Follow redirects for write methods (POST/PUT/DELETE) too, not just GET/HEAD.
            // Cloudflare-fronted servers (e.g. "Always Use HTTPS") answer http:// requests
            // with a 301 to https://; without this, GET calls upgrade silently but a POST
            // (e.g. submitting a request) surfaces the raw 301 as an error. Ktor's
            // HttpRedirect re-sends the original method AND body to the Location, so the
            // POST payload is preserved (unlike OkHttp's default 301->GET downgrade).
            install(io.ktor.client.plugins.HttpRedirect) {
                checkHttpMethod = false
            }
            defaultRequest {
                header("User-Agent", "SeerrTV v${BuildConfig.VERSION_NAME}")
                
                // Add Cloudflare headers if enabled
                if (config.cloudflareEnabled && config.cfClientId.isNotBlank() && config.cfClientSecret.isNotBlank()) {
                    header("CF-Access-Client-Id", config.cfClientId)
                    header("CF-Access-Client-Secret", config.cfClientSecret)
                }
            }
        }
    }

    private fun refreshClient() {
        synchronized(clientLock) {
            try {
                httpClient?.close()
            } catch (e: Exception) {
                Log.w("SeerrApiService", "Error closing old client (may already be closed): ${e.message}")
            }
            httpClient = createHttpClient()
            Log.d("SeerrApiService", "HTTP client refreshed")
        }
    }

    // Issue endpoints
    suspend fun createIssue(request: ca.devmesh.seerrtv.model.CreateIssueRequest): ApiResult<ca.devmesh.seerrtv.model.Issue> {
        val body = json.encodeToString(request)
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "CreateIssue payload: $body")
        }
        return executeApiCall("issue", HttpMethod.Post, body)
    }

    suspend fun addIssueComment(issueId: Int, message: String): ApiResult<ca.devmesh.seerrtv.model.Issue> {
        val body = json.encodeToString(mapOf("message" to message))
        return executeApiCall("issue/$issueId/comment", HttpMethod.Post, body)
    }

    internal suspend inline fun <reified T> executeApiCall(
        endpoint: String,
        method: HttpMethod = HttpMethod.Get,
        body: String? = null,
        raw: Boolean = false,
        headers: Map<String, String>? = null
    ): ApiResult<T> {
        @Suppress("UNCHECKED_CAST")
        return executeApiCall(endpoint, method, body, raw, headers, typeOf<T>(), retryCount = 0) as ApiResult<T>
    }

    /**
     * Sends one request and decodes the response as [type]. Not inline (unlike the reified
     * wrapper above), so it can call itself to retry once after signing in again.
     */
    internal suspend fun executeApiCall(
        endpoint: String,
        method: HttpMethod,
        body: String?,
        raw: Boolean,
        headers: Map<String, String>?,
        type: KType,
        retryCount: Int
    ): ApiResult<Any?> = withContext(Dispatchers.IO) {
        // No server configured yet (fresh install, or a profile saved with an empty hostname).
        // Fail fast rather than issuing the request: buildApiUrl stays lenient by necessity (see
        // the note there), and its `http:///api/v1` output is silently repaired by OkHttp into a
        // request against a host literally named "api". `raw` calls are exempt — they use absolute
        // URLs (Plex auth, browser-based setup) and must work before a server is configured.
        if (!raw && SharedPreferencesUtil.sanitizeHostnameForApi(config.hostname).isBlank()) {
            return@withContext ApiResult.Error(Exception("No Seerr server is configured."))
        }

        try {
            // Check if we need to refresh the token for all session-based auth types
            val token = currentAuthToken
            if (isSessionBasedAuth(config.getAuthType()) && token != null &&
                Instant.now().isAfter(token.expiresAt.minus(1, ChronoUnit.HOURS))
            ) {
                Log.d("SeerrApiService", "Auth token is about to expire, refreshing...")
                when (val loginResult = sessionRefresher.refresh(generationSeen = sessionRefresher.generation)) {
                    is ApiResult.Success -> Log.d("SeerrApiService", "Token refreshed successfully")
                    is ApiResult.Error -> {
                        Log.e("SeerrApiService", "Failed to refresh token: ${loginResult.exception.message}")
                        DiagnosticsLog.record(
                            context = context,
                            category = context.getString(R.string.diagnostics_categorySignIn),
                            summary = "Session expired and could not sign in again",
                            detail = "The saved session expired and the app's attempt to sign in " +
                                "again was rejected. This is what being signed out unexpectedly " +
                                "looks like.\n\nAuth type: ${config.getAuthType()}\n" +
                                "Error: ${loginResult.exception.message}"
                        )
                        return@withContext loginResult
                    }
                    is ApiResult.Loading -> {
                        Log.e("SeerrApiService", "Unexpected loading state during token refresh")
                        return@withContext ApiResult.Error(Exception("Unexpected loading state"))
                    }
                }
            }

            // A 401 below re-signs in only if no other request has signed in since this one was
            // sent (see SessionRefresher).
            val generationAtRequest = sessionRefresher.generation
            val requestUrl = if (raw) endpoint else "$apiUrl/$endpoint"
            val response: HttpResponse = client.request {
                url { takeFrom(requestUrl) }
                this.method = method
                headers?.forEach { (key, value) -> header(key, value) }
                applySeerrAuthHeaders(endpoint, raw, method)
                if (method == HttpMethod.Post && body != null) {
                    header("Content-Type", "application/json")
                }
                body?.let { setBody(it) }
            }

            if (!raw) {
                mergeCookiesFromSeerrResponse(response)
            }

            val retryNote = if (retryCount > 0) " (retry $retryCount)" else ""
            Log.d("SeerrApiService", "${method.value} $requestUrl - Status: ${response.status.value}$retryNote")

            // Handle 404 errors before attempting to parse the response
            if (response.status.value == 404) {
                val errorBody = try {
                    response.bodyAsText()
                } catch (_: Exception) {
                    "Unable to read error response body"
                }
                Log.e("SeerrApiService", "Resource not found: $requestUrl")
                Log.e("SeerrApiService", "404 Response body: $errorBody")
                return@withContext ApiResult.Error(Exception("Resource not found: $errorBody"), 404)
            }

            when {
                // For raw calls, return the HttpResponse as is
                raw -> ApiResult.Success(response)
                response.status.isSuccess() -> when (type.classifier) {
                    Boolean::class -> ApiResult.Success(true)
                    Unit::class -> ApiResult.Success(Unit)
                    // HttpResponse is an interface with no serializer, so it must never reach
                    // decodeFromString below — that throws SerializationException at runtime and
                    // gets swallowed into ApiResult.Error (this broke every genre endpoint in
                    // 0.28.06). Return the response itself, matching the raw branch above.
                    HttpResponse::class -> ApiResult.Success(response)
                    else -> {
                        // Read the body as text first so that, on a parse failure, we can log
                        // the raw JSON for diagnosis (backend-shape drift between Overseerr/Seerr
                        // variants). Gated to debug builds to avoid leaking tokens/PII in release logs.
                        val bodyText = response.bodyAsText()
                        try {
                            ApiResult.Success(json.decodeFromString(json.serializersModule.serializer(type), bodyText))
                        } catch (e: kotlinx.serialization.SerializationException) {
                            if (BuildConfig.DEBUG) {
                                Log.e("SeerrApiService", "JSON parse failure for $requestUrl. Raw body: $bodyText", e)
                            }
                            DiagnosticsLog.record(
                                context = context,
                                category = context.getString(R.string.diagnostics_categoryServerResponse),
                                summary = "Could not read the server's response for ${redactForDiagnostics(requestUrl)}",
                                detail = "The server replied successfully but in a shape the app did not expect. " +
                                    "This usually means an Overseerr/Jellyseerr version difference.\n\n" +
                                    "Request: $method ${redactForDiagnostics(requestUrl)}\n" +
                                    "Error: ${e.message}"
                            )
                            ApiResult.Error(e)
                        }
                    }
                }
                else -> {
                    val errorBody = try {
                        response.bodyAsText()
                    } catch (_: Exception) {
                        "Unable to read error response body"
                    }
                    Log.e("SeerrApiService", "Request failed with status ${response.status.value}$retryNote")
                    Log.e("SeerrApiService", "Error response body: $errorBody")

                    // Session expired or rejected: sign in again (shared with any other request
                    // that hit the same expiry) and retry this request once.
                    if (isAuthenticationError(response.status.value, errorBody) &&
                        isSessionBasedAuth(config.getAuthType()) &&
                        retryCount == 0
                    ) {
                        Log.d("SeerrApiService", "Authentication error detected, attempting token refresh and retry...")
                        when (val loginResult = sessionRefresher.refresh(generationSeen = generationAtRequest)) {
                            is ApiResult.Success -> {
                                Log.d("SeerrApiService", "Token refreshed successfully, retrying request...")
                                return@withContext executeApiCall(endpoint, method, body, raw = false, headers, type, retryCount = 1)
                            }
                            is ApiResult.Error -> {
                                Log.e("SeerrApiService", "Failed to refresh token during retry: ${loginResult.exception.message}")
                                DiagnosticsLog.record(
                                    context = context,
                                    category = context.getString(R.string.diagnostics_categorySignIn),
                                    summary = "Server rejected the session and re-sign-in failed",
                                    detail = "The server rejected the request as unauthenticated, and " +
                                        "signing in again also failed.\n\nAuth type: ${config.getAuthType()}\n" +
                                        "Error: ${loginResult.exception.message}"
                                )
                                return@withContext loginResult
                            }
                            is ApiResult.Loading -> {
                                Log.e("SeerrApiService", "Unexpected loading state during token refresh retry")
                                return@withContext ApiResult.Error(Exception("Unexpected loading state"))
                            }
                        }
                    }

                    // Recorded here rather than in handleApiException: an error *status* is a normal
                    // response, so it never throws and never reaches that handler. This is the most
                    // common real-world failure (server down, wrong API key, endpoint missing on an
                    // older Overseerr/Jellyseerr) and previously left no trace outside logcat.
                    DiagnosticsLog.record(
                        context = context,
                        category = context.getString(R.string.diagnostics_categoryServerRequest),
                        summary = "${response.status.value} ${response.status.description} from ${redactForDiagnostics(requestUrl)}",
                        detail = "The server rejected the request.\n\n" +
                            "Request: $method ${redactForDiagnostics(requestUrl)}\n" +
                            "Status: ${response.status}\n" +
                            "Response: ${errorBody.take(600)}"
                    )
                    ApiResult.Error(Exception("HTTP Error: ${response.status} - $errorBody"), response.status.value)
                }
            }
        } catch (e: Exception) {
            handleApiException(e, if (raw) endpoint else "$apiUrl/$endpoint", method)
        }
    }

    private val sessionRefresher = SessionRefresher(
        hasSession = { currentAuthToken != null },
        signIn = { currentAuthToken = null; login() }
    )

    private suspend fun handleApiException(
        e: Exception,
        fullUrl: String,
        method: HttpMethod
    ): ApiResult.Error {
        // A cancelled caller (screen left, row scrolled away) is not a failed request: rethrow so
        // the coroutine finishes cancelling, rather than recording "Job was cancelled" in
        // Diagnostics and handing back an ApiResult.Error the caller may render or cache. Checked
        // against our own job, not `e is CancellationException`: Ktor also throws one when
        // refreshHttpClient closes the client mid-request, and that one is a real failure.
        currentCoroutineContext().ensureActive()
        Log.e("SeerrApiService", "API Error for $method $fullUrl", e)
        DiagnosticsLog.recordThrowable(
            context = context,
            category = context.getString(R.string.diagnostics_categoryServerRequest),
            context_ = "$method ${redactForDiagnostics(fullUrl)}",
            throwable = e
        )
        return when (e) {
            is ConnectTimeoutException, is java.net.SocketTimeoutException -> {
                val timeoutMs = 30000 // Match the configured timeout value
                val timeoutMessage = "Connection timeout after ${timeoutMs}ms: ${e.message}. Please check your network connection and server availability."
                Log.e("SeerrApiService", timeoutMessage)
                ApiResult.Error(Exception(timeoutMessage, e))
            }
            is kotlinx.serialization.SerializationException -> {
                Log.e("SeerrApiService", "JSON parsing error: ${e.message}")
                ApiResult.Error(e)
            }
            is ResponseException -> {
                Log.e("SeerrApiService", "HTTP error: ${e.response.status}")
                ApiResult.Error(e, e.response.status.value)
            }
            else -> ApiResult.Error(e)
        }
    }

    suspend fun getTrending(reset: Boolean = false): ApiResult<List<Media>> {
        val endpoint = "discover/trending"
        if (reset) resetPaginationState(endpoint)
        return fetchSinglePage(
            endpoint = endpoint,
            filter = { media -> media.mediaType == "movie" || media.mediaType == "tv" }
        ).mapData { it.results }
    }

    suspend fun discoverMovies(reset: Boolean = false): ApiResult<List<Media>> {
        val endpoint = "discover/movies"
        if (reset) resetPaginationState(endpoint)
        return fetchSinglePage(endpoint).mapData { it.results }
    }

    // Upcoming rows paginate under their full query, so that is the key to reset. Resetting
    // "discover/movies" / "discover/tv" left Upcoming on its next page and rewound Popular.
    fun upcomingMoviesEndpoint(): String = "discover/movies?primaryReleaseDateGte=${isoToday()}"
    fun upcomingSeriesEndpoint(): String = "discover/tv?firstAirDateGte=${isoToday()}"
    private fun isoToday(): String =
        java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ISO_LOCAL_DATE)

    suspend fun getUpcomingMovies(reset: Boolean = false): ApiResult<List<Media>> {
        val endpoint = upcomingMoviesEndpoint()
        if (reset) resetPaginationState(endpoint)
        return fetchSinglePage(endpoint).mapData { it.results }
    }

    suspend fun getPopularSeries(reset: Boolean = false): ApiResult<List<Media>> {
        val endpoint = "discover/tv"
        if (reset) resetPaginationState(endpoint)
        return fetchSinglePage(endpoint).mapData { it.results }
    }

    suspend fun getUpcomingSeries(reset: Boolean = false): ApiResult<List<Media>> {
        val endpoint = upcomingSeriesEndpoint()
        if (reset) resetPaginationState(endpoint)
        return fetchSinglePage(endpoint).mapData { it.results }
    }

    /**
     * Reads the next page of a paginated discover endpoint, applying [filter] and the current
     * user's content visibility rules.
     *
     * Filtering thins pages, so this tops up across a few pages until it has enough visible items
     * (or runs out) rather than handing back a near-empty row. A page that filters down to nothing
     * still advances the page counter — otherwise the same page would be re-requested forever.
     */
    internal suspend fun fetchSinglePage(
        endpoint: String,
        filter: ((Media) -> Boolean)? = null
    ): ApiResult<Discover> {
        val state = getOrCreatePaginationState(endpoint)
        val collected = mutableListOf<Media>()
        var failure: ApiResult<Discover>? = null
        var pagesRead = 0

        while (pagesRead < MAX_PAGES_PER_LOAD) {
            when (val result = fetchMediaListPage(endpoint, state.currentPage)) {
                is ApiResult.Success -> {
                    val data = result.data
                    pagesRead++

                    collected += data.results
                        .let { results -> if (filter != null) results.filter(filter) else results }
                        .applyVisibility()

                    // Update pagination state
                    state.totalPages = data.totalPages
                    state.totalResults = data.totalResults
                    state.hasMorePages = state.currentPage < state.totalPages

                    if (state.hasMorePages) {
                        state.currentPage++
                    }

                    if (collected.size >= MIN_VISIBLE_RESULTS_PER_LOAD || !state.hasMorePages) break
                }
                is ApiResult.Error -> {
                    failure = result
                    break
                }
                is ApiResult.Loading -> {
                    failure = result
                    break
                }
            }
        }

        failure?.let { if (collected.isEmpty()) return it }

        return ApiResult.Success(
            data = Discover(
                page = state.currentPage - 1,
                totalPages = state.totalPages,
                totalResults = state.totalResults,
                results = collected
            ),
            paginationInfo = state.toImmutable()
        )
    }

    suspend fun getMovieDetails(id: String): ApiResult<MediaDetails> {
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val pageEndpoint = "movie/$id"
        // append locale if not english
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        return executeApiCall(localizedEndpoint)
    }

    suspend fun getTVDetails(id: String): ApiResult<MediaDetails> {
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val pageEndpoint = "tv/$id"
        // append locale if not english
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        return executeApiCall(localizedEndpoint)
    }

    suspend fun getSimilarMovies(movieId: Int, page: Int = 1): ApiResult<SimilarMediaResponse> {
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val pageEndpoint = "movie/$movieId/similar?page=$page"
        // append locale if not english
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        return executeApiCall<SimilarMediaResponse>(localizedEndpoint).mapData { it.withVisibleResults() }
    }

    suspend fun getSimilarTVShows(tvId: Int, page: Int = 1): ApiResult<SimilarMediaResponse> {
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val pageEndpoint = "tv/$tvId/similar?page=$page"
        // append locale if not english
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        return executeApiCall<SimilarMediaResponse>(localizedEndpoint).mapData { it.withVisibleResults() }
    }

    suspend fun getRecentlyAdded(reset: Boolean = false): ApiResult<PaginatedMediaResponse> {
        val endpoint = "media"
        if (reset) resetPaginationState(endpoint)
        
        val state = getOrCreatePaginationState(endpoint)
        val skip = (state.currentPage - 1) * DEFAULT_PAGE_SIZE
        
        return when (val result = executeApiCall<PaginatedMediaResponse>("$endpoint?filter=allavailable&take=$DEFAULT_PAGE_SIZE&skip=$skip&sort=mediaAdded")) {
            is ApiResult.Success -> {
                state.totalResults = result.data.pageInfo.results
                state.totalPages = result.data.pageInfo.pages
                
                // Calculate total items retrieved so far
                val itemsRetrievedSoFar = (state.currentPage - 1) * DEFAULT_PAGE_SIZE + result.data.results.size
                
                // More accurate check for hasMorePages: compare items retrieved so far with total results
                state.hasMorePages = itemsRetrievedSoFar < state.totalResults
                
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "RecentlyAdded pagination: page ${state.currentPage}/${state.totalPages}, " +
                        "items so far: $itemsRetrievedSoFar/${state.totalResults}, " +
                        "hasMorePages: ${state.hasMorePages}")
                }
                
                // Only increment the page counter after a successful API call with results
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    state.currentPage++
                }

                ApiResult.Success(result.data, state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    suspend fun search(query: String, loadMore: Boolean = false): ApiResult<SearchResponse> {
        if (!loadMore) {
            resetPaginationState("search")
        }
        val state = getOrCreatePaginationState("search")
        
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val endpoint = "search?query=${query.encodeForOverseerr()}"
        val localizedEndpoint = appendDisplayLocale(endpoint, locale)
        
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Searching for '$query', page ${state.currentPage}")
        }
        
        return when (val result = executeApiCall<SearchResponse>("$localizedEndpoint&page=${state.currentPage}")) {
            is ApiResult.Success -> {
                // Update pagination state
                state.totalPages = result.data.totalPages
                state.totalResults = result.data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                
                // Only increment the page counter after a successful API call
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Successfully loaded search page ${state.currentPage}, incrementing to next page")
                    }
                    state.currentPage++
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Not incrementing search page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                    }
                }

                ApiResult.Success(
                    result.data.copy(results = result.data.results.applyVisibility(VisibilityPolicy.SEARCH)),
                    state.toImmutable()
                )
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }
    
    suspend fun getPersonDetails(personId: String): ApiResult<PersonDetails> {
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val pageEndpoint = "person/$personId"
        // append locale if not english
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        return executeApiCall(localizedEndpoint)
    }

    suspend fun getPersonCombinedCredits(personId: String): ApiResult<CombinedCredits> {
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val pageEndpoint = "person/$personId/combined_credits"
        // append locale if not english
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        return executeApiCall(localizedEndpoint)
    }

    suspend fun getRatingsData(mediaId: String, mediaType: String): ApiResult<RatingsResponse> {
        val ratingsEndpoint = when (mediaType.lowercase()) {
            "movie" -> "ratingscombined"
            "tv" -> "ratings" // TV series use the /ratings endpoint
            else -> "ratings"
        }
        val endpoint = "$mediaType/$mediaId/$ratingsEndpoint"
        Log.d("SeerrApiService", "Fetching ratings from endpoint: $endpoint")
        
        val result = when (ratingsEndpoint) {
            "ratingscombined" -> {
                when (val combinedResult = executeApiCall<RatingsCombinedResponse>(endpoint)) {
                    is ApiResult.Success -> ApiResult.Success(
                        RatingsResponse(
                            rt = combinedResult.data.rt,
                            imdb = combinedResult.data.imdb
                        )
                    )
                    is ApiResult.Error -> ApiResult.Error(combinedResult.exception, combinedResult.statusCode)
                    is ApiResult.Loading -> ApiResult.Loading
                }
            }
            "ratings" -> {
                when (val flatResult = executeApiCall<RatingsFlatResponse>(endpoint)) {
                    is ApiResult.Success -> ApiResult.Success(
                        RatingsResponse(
                            rt = if (flatResult.data.criticsScore != null || flatResult.data.audienceScore != null) {
                                RottenTomatoesRating(
                                    title = flatResult.data.title,
                                    url = flatResult.data.url,
                                    criticsRating = flatResult.data.criticsRating,
                                    criticsScore = flatResult.data.criticsScore,
                                    audienceRating = flatResult.data.audienceRating,
                                    audienceScore = flatResult.data.audienceScore,
                                    year = flatResult.data.year
                                )
                            } else null,
                            imdb = null
                        )
                    )
                    is ApiResult.Error -> ApiResult.Error(flatResult.exception, flatResult.statusCode)
                    is ApiResult.Loading -> ApiResult.Loading
                }
            }
            else -> ApiResult.Error(Exception("Unknown endpoint: $ratingsEndpoint"))
        }
        
        if (BuildConfig.DEBUG) Log.d("SeerrApiService", "Ratings API response: $result")
        return result
    }

    suspend fun getSetupId(): ApiResult<SetupIdResponse> {
        return executeApiCall<HttpResponse>("${BuildConfig.BROWSER_CONFIG_BASE_URL}/api/setupid", HttpMethod.Get, raw = true).let { result ->
            when (result) {
                is ApiResult.Success -> {
                    val response = result.data
                    if (response.status.isSuccess()) {
                        try {
                            val responseBody: String = response.bodyAsText()
                            val setupIdResponse = Json.decodeFromString<SetupIdResponse>(responseBody)
                            ApiResult.Success(setupIdResponse)
                        } catch (e: Exception) {
                            Log.e("SeerrApiService", "Error parsing setup ID response", e)
                            ApiResult.Error(e)
                        }
                    } else {
                        ApiResult.Error(Exception("Failed to get setup ID"), response.status.value)
                    }
                }
                is ApiResult.Error -> result
                is ApiResult.Loading -> result
            }
        }
    }

    suspend fun getBrowserConfig(setupId: String): ApiResult<SeerrConfig> {
        return executeApiCall<HttpResponse>("${BuildConfig.BROWSER_CONFIG_BASE_URL}/api/config/$setupId", HttpMethod.Get, raw = true).let { result ->
            when (result) {
                is ApiResult.Success -> {
                    val response = result.data
                    if (response.status.isSuccess()) {
                        try {
                            val responseBody: String = response.bodyAsText()
                            val config = Json.decodeFromString<SeerrConfig>(responseBody)
                            ApiResult.Success(config)
                        } catch (e: Exception) {
                            ApiResult.Error(Exception("Failed to parse config response: ${e.message}"))
                        }
                    } else {
                        ApiResult.Error(Exception("Failed to get config. Status: ${response.status}"))
                    }
                }
                is ApiResult.Error -> result
                is ApiResult.Loading -> result
            }
        }
    }

    private suspend fun fetchMediaListPage(endpoint: String, page: Int): ApiResult<Discover> {
        val pageEndpoint = "$endpoint${if ('?' in endpoint) '&' else '?'}page=$page"
        // Watchlist endpoint rejects the "language" query parameter.
        if (endpoint.startsWith("discover/watchlist")) {
            return executeApiCall(pageEndpoint)
        }
        // append locale if not english
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        return executeApiCall(localizedEndpoint)
    }

    /**
     * Strips anything user-identifying from a URL before it goes into the diagnostics log.
     *
     * Diagnostics records are meant to be screenshotted and posted publicly for support, so the
     * user's own server address must not appear, and neither may any credential that travels in
     * the query string. Only the API path and shape are kept — which is all that is useful for
     * diagnosing a request anyway.
     */
    private fun redactForDiagnostics(url: String): String {
        val withoutOrigin = Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*://[^/]*").replace(url, "<server>")
        return Regex("([?&](?:apiKey|api_key|token|authToken|password|secret)=)[^&]*", RegexOption.IGNORE_CASE)
            .replace(withoutOrigin, "$1<redacted>")
    }

    /**
     * True when [previous] and [next] refer to the same Seerr instance and credentials
     * (in-memory session + CSRF cookies remain valid). False on profile switch, host change, or auth change.
     */
    private fun isSameSeerrConnection(previous: SeerrConfig, next: SeerrConfig): Boolean {
        if (buildApiUrl(previous) != buildApiUrl(next)) return false
        if (previous.getAuthType() != next.getAuthType()) return false
        if (previous.cloudflareEnabled != next.cloudflareEnabled) return false
        if (previous.cfClientId != next.cfClientId) return false
        if (previous.cfClientSecret != next.cfClientSecret) return false
        return when (previous.getAuthType()) {
            AuthType.ApiKey -> previous.apiKey == next.apiKey
            AuthType.LocalUser ->
                previous.username == next.username && previous.password == next.password
            AuthType.Jellyfin, AuthType.Emby ->
                previous.username == next.username &&
                    previous.password == next.password &&
                    previous.jellyfinHostname == next.jellyfinHostname &&
                    previous.jellyfinPort == next.jellyfinPort &&
                    previous.jellyfinUseSsl == next.jellyfinUseSsl &&
                    previous.jellyfinUrlBase == next.jellyfinUrlBase &&
                    previous.jellyfinEmail == next.jellyfinEmail
            AuthType.Plex ->
                previous.plexAuthToken == next.plexAuthToken &&
                    previous.plexClientId == next.plexClientId
        }
    }

    fun updateConfig(newConfig: SeerrConfig) {
        publicSettingsCache = null
        Log.d("SeerrApiService", "Updating API Service configuration:")
        Log.d("SeerrApiService", "- Protocol: ${newConfig.protocol}")
        Log.d("SeerrApiService", "- Hostname: ${newConfig.hostname}")
        Log.d("SeerrApiService", "- Auth Type: ${newConfig.authType}")
        Log.d("SeerrApiService", "- Cloudflare Enabled: ${newConfig.cloudflareEnabled}")
        Log.d("SeerrApiService", "Updating config from ${config.getAuthType()} to ${newConfig.getAuthType()}")

        val previousConfig = config
        val sameConnection = isSameSeerrConnection(previousConfig, newConfig)

        // Update the config first
        config = newConfig
        apiUrl = buildApiUrl(config)
        
        // Refresh the HTTP client with new config
        refreshClient()

        // Clear caches since we're effectively creating a new connection
        cachedRadarrData = null
        cachedSonarrData = null
        apiKeyCsrfCookieValue = null
        apiKeyXsrfToken = null

        if (!sameConnection) {
            _authenticatedUser.value = null
            currentAuthToken = null
            currentUserInfoState = null
            // Page cursors belong to the previous account's (already filtered) result set.
            paginationStates.clear()
            // Re-read on the next authentication; the persisted copies are cleared just below.
            serverHideAvailable = false
            serverHideBlocklisted = false
            serverHideRequested = false
            // Also drop the persisted copies so a process restart can never seed the in-memory
            // user or service caches from a different server (see restoreSavedUserInfo /
            // restoreSavedRadarrData / restoreSavedSonarrData).
            SharedPreferencesUtil.clearUserInfo(context)
            SharedPreferencesUtil.clearServiceCaches(context)
            Log.d("SeerrApiService", "Cleared session and user info (server, profile, or credentials changed)")
        }
    }

    fun getConfig(): SeerrConfig {
        return config
    }

    fun getServerType(): ServerType {
        return serverType
    }

    @Serializable
    // internal, not private: the contract tests decode a captured fixture through this type,
    // because hideAvailable/hideBlocklisted gate what the UI is allowed to show and are applied
    // client-side — a silent decode regression here would surface titles that should be hidden.
    internal data class PublicSettingsResponse(
        @SerialName("mediaServerType") val mediaServerType: Int? = null,
        val hideAvailable: Boolean? = null,
        val hideBlocklisted: Boolean? = null,
        // Jellyseerr 2.x spelling, kept for the legacy backends (Seerr migrated the key).
        val hideBlacklisted: Boolean? = null,
        val hideRequested: Boolean? = null
    )

    @Serializable
    data class PaginatedResponse<T>(
        val page: Int,
        val results: List<T>,
        @SerialName("total_pages") val totalPages: Int,
        @SerialName("total_results") val totalResults: Int
    )

}

/**
 * Builds a streaming-services slider URL. The slider's data is `region,providerIds`
 * (e.g. `ES,63` or `US,8|9`); Seerr's web UI splits it into `watchRegion` and `watchProviders`.
 * Sending it whole as `watchProviders` is rejected with a 400 by Seerr 3.5.2 (issue #24).
 */
internal fun streamingServicesEndpoint(path: String, data: String): String {
    val region = data.substringBefore(',')
    val providers = URLEncoder.encode(data.substringAfter(',', ""), StandardCharsets.UTF_8.toString())
    return "$path?watchRegion=$region&watchProviders=$providers"
}

/**
 * Appends the user's discovery/display locale to a Seerr endpoint as `language=<locale>`,
 * picking `?` or `&` automatically. Returns [endpoint] unchanged for English (the server
 * default) or on the two routes where `language` does not mean "display locale".
 *
 * The per-route rule this helper exists to enforce: on `discover/movies` and `discover/tv`
 * the server binds `language` to the ORIGINAL-LANGUAGE filter, not the display locale —
 *     language: req.locale ?? query.language,   // display: account setting wins
 *     originalLanguage: query.language,          // -> TMDB with_original_language
 * so display locale on those two routes is the user's account setting and cannot be set
 * per-request. Sending the locale there silently filters results by original language (e.g.
 * a German user's Popular Movies / Upcoming / genre / keyword rows show only German-original
 * titles). Every other discover and detail route uses `req.query.language ?? req.locale`, so
 * the locale is correctly honoured as the display language and this helper appends it.
 *
 * The original-language *filter*, when the user actually asks for it, is applied explicitly
 * in [SeerrApiService.browseMedia]. Do not add `language=<locale>` to a discover/movies|tv URL
 * to reintroduce display-locale behaviour — it will not work and will filter instead.
 *
 * `locale` is expected pre-normalised to a lowercase code (see
 * [ca.devmesh.seerrtv.util.SharedPreferencesUtil.getDiscoveryLanguage]); `"en"` is treated as
 * the no-op server default.
 */
internal fun appendDisplayLocale(endpoint: String, locale: String): String {
    if (locale == "en") return endpoint
    val path = endpoint.substringBefore('?')
    if (path == "discover/movies" || path == "discover/tv") return endpoint
    val separator = if ('?' in endpoint) '&' else '?'
    return "$endpoint${separator}language=$locale"
}

/**
 * Resolves the permissions value to persist after an `auth/me` refresh.
 *
 * `fresh` is null when the payload had no readable integer permissions value ([SafeIntSerializer]
 * swallows anything it cannot decode). That null must NOT become 0: the resume-time token check
 * ([SeerrApiService.checkAndRefreshTokenIfNeeded]) re-persists the user on every app resume, and
 * a null-to-0 degrade there silently stripped the REQUEST permission — the details screen's
 * Request button vanished after returning from the external YouTube trailer player.
 *
 * An explicit `fresh` value always wins, including a genuine 0 — only an unreadable/absent value
 * falls back to the last known permissions.
 */
internal fun resolveRefreshedPermissions(fresh: Int?, lastKnown: Int?): Int =
    fresh ?: lastKnown ?: 0
/**
 * Whether [url] points at the Seerr server at [origin]. Compares the parsed host: a prefix match
 * is not enough, as origin `http://10.0.0.1` would also match `http://10.0.0.12/...`. Scheme and
 * port may differ, so an http -> https redirect on the same host keeps its credentials.
 */
internal fun isSeerrHost(url: okhttp3.HttpUrl, origin: String): Boolean =
    url.host == origin.toHttpUrlOrNull()?.host

/** Headers that carry Seerr or Cloudflare Access credentials. */
internal val SEERR_CREDENTIAL_HEADERS = listOf(
    "X-Api-Key", "Cookie", "X-XSRF-TOKEN", "CF-Access-Client-Id", "CF-Access-Client-Secret"
)

/**
 * Drops Seerr credentials from any request not aimed at the Seerr host. Ktor follows redirects
 * itself, one OkHttp call per hop, and only removes `Authorization` when the host changes; without
 * this a proxy redirecting to a sign-in portal would receive the API key and session cookie.
 */
internal fun stripCredentialsOffSeerrHost(request: okhttp3.Request, origin: String): okhttp3.Request {
    if (isSeerrHost(request.url, origin)) return request
    if (SEERR_CREDENTIAL_HEADERS.none { request.header(it) != null }) return request
    return request.newBuilder().apply { SEERR_CREDENTIAL_HEADERS.forEach { removeHeader(it) } }.build()
}
