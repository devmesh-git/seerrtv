package ca.devmesh.seerrtv.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.util.AvatarUrlResolver
import ca.devmesh.seerrtv.model.AuthType
import ca.devmesh.seerrtv.model.BrowseModels
import ca.devmesh.seerrtv.model.CombinedCredits
import ca.devmesh.seerrtv.model.MediaType
import ca.devmesh.seerrtv.model.SonarrLookupResult
import ca.devmesh.seerrtv.model.Discover
import ca.devmesh.seerrtv.model.Media
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.model.MediaInfo
import ca.devmesh.seerrtv.model.MediaRequestBody
import ca.devmesh.seerrtv.model.MediaServerType
import ca.devmesh.seerrtv.model.Movie
import ca.devmesh.seerrtv.model.PaginatedMediaResponse
import ca.devmesh.seerrtv.model.Person
import ca.devmesh.seerrtv.model.PersonDetails
import ca.devmesh.seerrtv.model.Radarr
import ca.devmesh.seerrtv.model.RadarrResult
import ca.devmesh.seerrtv.model.RadarrServerInfo
import ca.devmesh.seerrtv.model.RadarrsResponse
import ca.devmesh.seerrtv.model.RatingsCombinedResponse
import ca.devmesh.seerrtv.model.RatingsFlatResponse
import ca.devmesh.seerrtv.model.RatingsResponse
import ca.devmesh.seerrtv.model.Request
import ca.devmesh.seerrtv.model.RequestResponse
import ca.devmesh.seerrtv.model.RottenTomatoesRating
import ca.devmesh.seerrtv.model.SearchResponse
import ca.devmesh.seerrtv.model.SearchResult
import ca.devmesh.seerrtv.model.SimilarMediaItem
import ca.devmesh.seerrtv.model.SimilarMediaResponse
import ca.devmesh.seerrtv.model.Sonarr
import ca.devmesh.seerrtv.model.SonarrResult
import ca.devmesh.seerrtv.model.SonarrServerInfo
import ca.devmesh.seerrtv.model.TV
import ca.devmesh.seerrtv.model.Region
import ca.devmesh.seerrtv.model.Keyword
import ca.devmesh.seerrtv.model.ContentRating
import ca.devmesh.seerrtv.model.Provider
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
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.subclass
import kotlinx.serialization.Serializable
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.time.Duration.Companion.milliseconds

sealed class ApiResult<out T> {
    data class Success<out T>(
        val data: T,
        val paginationInfo: PaginationInfo? = null
    ) : ApiResult<T>()
    data class Error(
        val exception: Exception, 
        val statusCode: Int? = null
    ) : ApiResult<Nothing>()
    // An object, not a class: a new instance per use never compared equal, so every
    // recomposition that built one restarted effects keyed on it (e.g. CarouselSection's
    // LaunchedEffect(apiResult), which triggers load-more).
    data object Loading : ApiResult<Nothing>()
}

data class PaginationInfo(
    val currentPage: Int,
    val totalPages: Int,
    val totalResults: Int,
    val hasMorePages: Boolean = currentPage < totalPages,
    val isPaginated: Boolean = true
)

internal data class MutablePaginationInfo(
    var currentPage: Int = 1,
    var totalPages: Int = 1,
    var totalResults: Int = 0,
    var hasMorePages: Boolean = currentPage < totalPages,
    var isPaginated: Boolean = true
) {
    internal fun toImmutable() = PaginationInfo(
        currentPage = currentPage,
        totalPages = totalPages,
        totalResults = totalResults,
        hasMorePages = hasMorePages,
        isPaginated = isPaginated
    )
}

/**
 * Codec for the persisted startup caches (user info aside — that's plain prefs fields).
 * Top-level rather than a class property so the constructor's `init` seeding can run before the
 * class's own `json` property (declared further down) is initialized.
 */
private val startupCacheJson = Json {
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
    private var config: SeerrConfig,
    private val context: Context
) {
    private data class AuthToken(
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

    private var currentAuthToken: AuthToken? = null
    /** CSRF cookies when using API key + Seerr CSRF protection (no connect.sid). */
    private var apiKeyCsrfCookieValue: String? = null
    private var apiKeyXsrfToken: String? = null
    // Snapshot state (not a plain var) so composables that read the current user's permissions
    // during composition — e.g. the details screen's Request-button gate — recompose when the
    // resume-time auth refresh updates them.
    private var currentUserInfoState: UserInfo? by mutableStateOf(null)
    private var cachedRadarrData: RadarrServerInfo? = null
    private var cachedSonarrData: SonarrServerInfo? = null

    private var apiUrl = buildApiUrl(config)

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
    
    private companion object {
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
    }

    private data class ParsedSeerrCookies(
        val connectSid: String?,
        val csrfCookieValue: String?,
        val xsrfToken: String?
    )

    private fun parseSeerrCookiesFromSetCookieLines(setCookies: List<String>?): ParsedSeerrCookies {
        if (setCookies.isNullOrEmpty()) return ParsedSeerrCookies(null, null, null)
        var newSid: String? = null
        var newCsrf: String? = null
        var newXsrf: String? = null
        for (line in setCookies) {
            val (name, rawValue) = parseSetCookieNameValue(line) ?: continue
            when (name) {
                COOKIE_CONNECT_SID -> newSid = rawValue
                COOKIE_CSRF -> newCsrf = rawValue
                COOKIE_XSRF -> newXsrf = decodeCookieValue(rawValue)
            }
        }
        return ParsedSeerrCookies(newSid, newCsrf, newXsrf)
    }

    private fun HttpMethod.isUnsafe(): Boolean = when (this) {
        HttpMethod.Post, HttpMethod.Put, HttpMethod.Patch, HttpMethod.Delete -> true
        else -> false
    }

    /** First name=value pair from a Set-Cookie header line (before attributes). */
    private fun parseSetCookieNameValue(setCookieLine: String): Pair<String, String>? {
        val part = setCookieLine.trim().substringBefore(';').trim()
        if (part.isEmpty() || !part.contains('=')) return null
        val name = part.substringBefore('=', missingDelimiterValue = "").trim()
        val rawValue = part.substringAfter('=', missingDelimiterValue = "").trim()
        if (name.isEmpty()) return null
        return name to rawValue
    }

    private fun decodeCookieValue(raw: String): String = try {
        URLDecoder.decode(raw, StandardCharsets.UTF_8.name())
    } catch (_: Exception) {
        raw
    }

    /**
     * Merge Seerr Set-Cookie headers into session or API-key CSRF state.
     * Only used for responses from the main Seerr API (not raw third-party URLs).
     */
    private fun mergeCookiesFromSeerrResponse(response: HttpResponse) {
        val parsed = parseSeerrCookiesFromSetCookieLines(response.headers.getAll(HttpHeaders.SetCookie))
        if (parsed.connectSid == null && parsed.csrfCookieValue == null && parsed.xsrfToken == null) return

        if (isSessionBasedAuth(config.getAuthType())) {
            val existing = currentAuthToken ?: return
            currentAuthToken = existing.copy(
                connectSid = parsed.connectSid ?: existing.connectSid,
                csrfCookieValue = parsed.csrfCookieValue ?: existing.csrfCookieValue,
                xsrfToken = parsed.xsrfToken ?: existing.xsrfToken
            )
        } else if (config.getAuthType() == AuthType.ApiKey) {
            if (parsed.csrfCookieValue != null) apiKeyCsrfCookieValue = parsed.csrfCookieValue
            if (parsed.xsrfToken != null) apiKeyXsrfToken = parsed.xsrfToken
        }
    }

    private fun buildSessionCookieHeader(token: AuthToken): String {
        val parts = mutableListOf<String>()
        parts.add("$COOKIE_CONNECT_SID=${token.connectSid}")
        token.csrfCookieValue?.let { v -> parts.add("$COOKIE_CSRF=$v") }
        return parts.joinToString("; ")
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
            AuthType.LocalUser -> {
                if (!endpoint.startsWith("auth/local") && currentAuthToken != null) {
                    val t = currentAuthToken!!
                    header("Cookie", buildSessionCookieHeader(t))
                    if (method.isUnsafe() && !t.xsrfToken.isNullOrBlank()) {
                        header("X-XSRF-TOKEN", t.xsrfToken)
                    }
                }
            }
            AuthType.Jellyfin, AuthType.Emby -> {
                if (!endpoint.startsWith("auth/jellyfin") && currentAuthToken != null) {
                    val t = currentAuthToken!!
                    header("Cookie", buildSessionCookieHeader(t))
                    if (method.isUnsafe() && !t.xsrfToken.isNullOrBlank()) {
                        header("X-XSRF-TOKEN", t.xsrfToken)
                    }
                }
            }
            AuthType.Plex -> {
                if (!endpoint.startsWith("auth/plex") && currentAuthToken != null) {
                    val t = currentAuthToken!!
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

    // --- Content visibility (Seerr blocklist / "hide available") --------------------------------
    // Seerr returns blocklisted and already-available titles to every API caller and hides them in
    // its web client instead, so SeerrTV has to apply the same rules itself. See
    // [MediaVisibility] for the exact rules this mirrors.

    /** Server-side "Hide Available Items" / "Hide Blocklisted Items", from /settings/public. */
    private var serverHideAvailable: Boolean = SharedPreferencesUtil.getServerHideAvailable(context)
    private var serverHideBlocklisted: Boolean = SharedPreferencesUtil.getServerHideBlocklisted(context)

    /** Current user's visibility rules; recomputed per call so a permissions refresh takes effect. */
    internal fun currentVisibility(): MediaVisibility {
        val permissions = currentUserInfoState?.permissions
            ?: SharedPreferencesUtil.getSavedUserId(context)
                ?.let { SharedPreferencesUtil.getSavedUserPermissions(context, it) }
            ?: Permission.NONE.value
        return MediaVisibility(
            userPermissions = permissions,
            hideAvailable = serverHideAvailable,
            hideBlocklisted = serverHideBlocklisted
        )
    }

    // /settings/public is read at startup for the media-server type and for the content
    // visibility flags, from three places within a few seconds. One response is shared for a
    // short while; it is dropped whenever the server configuration changes.
    private var publicSettingsCache: Pair<Long, PublicSettingsResponse>? = null
    private val publicSettingsLock = Mutex()

    private suspend fun getPublicSettings(): ApiResult<PublicSettingsResponse> {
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
                SharedPreferencesUtil.saveServerContentVisibility(
                    context,
                    hideAvailable = serverHideAvailable,
                    hideBlocklisted = serverHideBlocklisted
                )
                Log.d(
                    "SeerrApiService",
                    "Content visibility settings: hideAvailable=$serverHideAvailable, hideBlocklisted=$serverHideBlocklisted"
                )
            }
            else -> Log.d("SeerrApiService", "Could not read /settings/public; keeping cached content visibility")
        }
    }

    private fun MediaInfo?.isHiddenBy(visibility: MediaVisibility, policy: VisibilityPolicy, mediaType: String?): Boolean =
        visibility.isHidden(this?.status, this?.status4k, mediaType ?: this?.mediaType, policy)

    /** Drops titles the current user must not see. Mirrors Seerr's ListView/MediaSlider/useDiscover. */
    private fun List<Media>.applyVisibility(policy: VisibilityPolicy = VisibilityPolicy.DISCOVER): List<Media> {
        val visibility = currentVisibility()
        if (policy == VisibilityPolicy.NONE || visibility.hidesNothing()) return this
        return filterNot { media ->
            visibility.isHidden(
                status = media.mediaInfo?.status ?: media.status,
                status4k = media.mediaInfo?.status4k ?: media.status4k,
                mediaType = media.mediaType,
                policy = policy
            )
        }
    }

    @JvmName("applyVisibilityToSearchResults")
    private fun List<SearchResult>.applyVisibility(policy: VisibilityPolicy = VisibilityPolicy.SEARCH): List<SearchResult> {
        val visibility = currentVisibility()
        if (policy == VisibilityPolicy.NONE || visibility.hidesNothing()) return this
        return filterNot { it.mediaInfo.isHiddenBy(visibility, policy, it.mediaType) }
    }

    @JvmName("applyVisibilityToSimilarMedia")
    private fun List<SimilarMediaItem>.applyVisibility(policy: VisibilityPolicy = VisibilityPolicy.DISCOVER): List<SimilarMediaItem> {
        val visibility = currentVisibility()
        if (policy == VisibilityPolicy.NONE || visibility.hidesNothing()) return this
        return filterNot { it.mediaInfo.isHiddenBy(visibility, policy, it.mediaType) }
    }

    private fun Discover.withVisibleResults(policy: VisibilityPolicy = VisibilityPolicy.DISCOVER): Discover =
        copy(results = results.applyVisibility(policy))

    private fun SimilarMediaResponse.withVisibleResults(policy: VisibilityPolicy = VisibilityPolicy.DISCOVER): SimilarMediaResponse =
        copy(results = results.applyVisibility(policy))

    /**
     * Returns a copy of the config with hostname and protocol sanitized for API use.
     * Use this before validation and before updateConfig/save so we clean bad input
     * (pasted URLs, spaces, wrong protocol) instead of only failing.
     */
    fun sanitizeConfigForApi(config: SeerrConfig): SeerrConfig {
        return config.copy(
            protocol = SharedPreferencesUtil.sanitizeProtocolForApi(config.protocol),
            hostname = SharedPreferencesUtil.sanitizeHostnameForApi(config.hostname, stripPort = false)
        )
    }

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

    /**
     * Validate a SeerrConfig's base URL before attempting to save or use it.
     * Validation is done on a sanitized copy (whitespace collapsed, protocol/path stripped)
     * so we accept fixable input; if still invalid after sanitization, returns an error message.
     *
     * @return null if valid, or a user-friendly error message if invalid.
     */
    fun validateBaseUrl(config: SeerrConfig): String? {
        val sanitized = sanitizeConfigForApi(config)
        val hostname = sanitized.hostname
        if (hostname.isBlank()) {
            return "Server hostname cannot be empty."
        }

        val url = "${sanitized.protocol}://$hostname/api/v1"
        val parsed = url.toHttpUrlOrNull()
        if (parsed == null) {
            Log.e("SeerrApiService", "Invalid API base URL during validation: $url")
        }

        return if (parsed == null) {
            "Server address is invalid. Please use a valid URL like https://example.com."
        } else {
            null
        }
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
        val url = request.url.toString()
        if (url.isBlank()) return null
        val origin = getSeerrOrigin()
        if (origin.isBlank() || !origin.contains("://")) return null
        if (!url.startsWith(origin, ignoreCase = true)) return null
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

    /** Rebuilds the Radarr cache persisted by [loadRadarrConfiguration]; null when none saved or unreadable. */
    private fun restoreSavedRadarrData(): RadarrServerInfo? {
        val raw = SharedPreferencesUtil.getRadarrCacheJson(context) ?: return null
        val persisted = runCatching {
            startupCacheJson.decodeFromString<ca.devmesh.seerrtv.model.PersistedRadarrCache>(raw)
        }.getOrNull() ?: return null
        if (persisted.allServers.isEmpty()) return null
        return RadarrServerInfo(
            allServers = persisted.allServers,
            defaultServer = persisted.allServers.find { it.server.id == persisted.defaultServerId }
                ?: persisted.allServers.firstOrNull()
        )
    }

    /** Rebuilds the Sonarr cache persisted by [loadSonarrConfiguration]; null when none saved or unreadable. */
    private fun restoreSavedSonarrData(): SonarrServerInfo? {
        val raw = SharedPreferencesUtil.getSonarrCacheJson(context) ?: return null
        val persisted = runCatching {
            startupCacheJson.decodeFromString<ca.devmesh.seerrtv.model.PersistedSonarrCache>(raw)
        }.getOrNull() ?: return null
        if (persisted.allServers.isEmpty()) return null
        return SonarrServerInfo(
            allServers = persisted.allServers,
            defaultServer = persisted.allServers.find { it.server.id == persisted.defaultServerId }
                ?: persisted.allServers.firstOrNull()
        )
    }

    /** Persists the freshly loaded Radarr configuration for [restoreSavedRadarrData]. Never throws. */
    private fun persistRadarrCache(servers: List<Radarr>, defaultServer: Radarr?) {
        runCatching {
            SharedPreferencesUtil.saveRadarrCacheJson(
                context,
                startupCacheJson.encodeToString(
                    ca.devmesh.seerrtv.model.PersistedRadarrCache(servers, defaultServer?.server?.id)
                )
            )
        }
    }

    /** Persists the freshly loaded Sonarr configuration for [restoreSavedSonarrData]. Never throws. */
    private fun persistSonarrCache(servers: List<Sonarr>, defaultServer: Sonarr?) {
        runCatching {
            SharedPreferencesUtil.saveSonarrCacheJson(
                context,
                startupCacheJson.encodeToString(
                    ca.devmesh.seerrtv.model.PersistedSonarrCache(servers, defaultServer?.server?.id)
                )
            )
        }
    }

    /** Rebuilds [UserInfo] from the values [persistAuthenticatedUser] saved; null when none saved. */
    private fun restoreSavedUserInfo(): UserInfo? {
        val id = SharedPreferencesUtil.getSavedUserId(context) ?: return null
        val permissions = SharedPreferencesUtil.getSavedUserPermissions(context, id) ?: return null
        return UserInfo(
            id = id,
            displayName = SharedPreferencesUtil.getUserDisplayName(context).orEmpty(),
            permissions = permissions,
            remoteAvatarUrl = SharedPreferencesUtil.getRemoteAvatarUrl(context)
        )
    }

    private fun persistAuthenticatedUser(user: ca.devmesh.seerrtv.model.User) {
        val remoteAvatarUrl = resolveAvatarImageUrl(user.avatar)
        // Never degrade known permissions to 0 when a refreshed auth/me payload has no readable
        // permissions value (missing field, or a value SafeIntSerializer could not decode).
        // Treating that as 0 silently hid the Request button after every app resume — e.g. after
        // returning from the external YouTube trailer player, which triggers the ON_RESUME token
        // check that re-persists the user.
        val lastKnownPermissions = currentUserInfoState?.takeIf { it.id == user.id }?.permissions
            ?: SharedPreferencesUtil.getSavedUserPermissions(context, user.id)
        val resolvedPermissions = resolveRefreshedPermissions(user.permissions, lastKnownPermissions)
        if (user.permissions == null && lastKnownPermissions != null) {
            DiagnosticsLog.record(
                context = context,
                category = context.getString(R.string.diagnostics_categorySignIn),
                summary = "auth/me had no readable permissions value; kept last known value",
                detail = "The server's auth/me response did not contain a readable integer " +
                    "permissions value. The app kept the last known value " +
                    "($lastKnownPermissions) instead of treating the user as having no " +
                    "permissions, which would hide the Request button."
            )
        }
        currentUserInfoState = UserInfo(
            id = user.id,
            displayName = user.displayName,
            permissions = resolvedPermissions,
            avatar = user.avatar,
            remoteAvatarUrl = remoteAvatarUrl
        )
        SharedPreferencesUtil.saveUserInfo(
            context,
            user.id,
            user.displayName,
            resolvedPermissions,
            remoteAvatarUrl
        )
        // Published last: consumers keyed on this refetch per-user-filtered data, so it must only
        // change once the session is fully authenticated as this user.
        _authenticatedUserId.value = user.id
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

    private var serverType: ServerType = ServerType.UNKNOWN

    /**
     * Bumped every time [updateConfig] switches to a different Seerr connection — another server,
     * another profile, or new credentials.
     *
     * Consumers that cache per-user results (discover rows, sliders, category cards) compare this
     * against the generation their cache was filled under, so a profile switch cannot serve one
     * account's results to another. That matters because results are filtered per user before they
     * are cached: blocklisted titles are dropped for a user who may not see them, and a switch to
     * an account that may see them would otherwise keep showing the filtered list until the 5
     * minute cache expired or the user manually refreshed.
     */
    private val _authenticatedUserId = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)

    /**
     * The Seerr user id the current session is authenticated as, or null while unauthenticated.
     *
     * Consumers that cache per-user results (discover rows, sliders, category cards) key their
     * caches on this, because results are filtered per user *before* being cached: blocklisted
     * titles are dropped for accounts that may not see them. It is published only once `auth/me`
     * has answered, so a consumer reacting to it can safely refetch — reacting to the config
     * change instead would refetch against a session that has not logged in yet.
     */
    val authenticatedUserId: kotlinx.coroutines.flow.StateFlow<Int?> = _authenticatedUserId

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

    @Serializable
    private data class WatchlistRequestBody(
        val tmdbId: Int,
        val mediaType: String,
        val title: String? = null
    )

    private val json = seerrApiJson

    private val clientLock = Any()
    private var httpClient: HttpClient? = null

    /** Lazily created on first request to reduce Application/startup class-loading cost. */
    private val client: HttpClient
        get() = synchronized(clientLock) {
            httpClient ?: createHttpClient().also { httpClient = it }
        }

    // Cache for discover/genreslider responses (home-screen genre carousel; scoped by discovery language)
    private var cachedMovieGenreSlider: List<GenreResponse>? = null
    private var cachedTVGenreSlider: List<GenreResponse>? = null
    private var cachedMovieGenreSliderLanguage: String? = null
    private var cachedTVGenreSliderLanguage: String? = null
    
    // Predefined lists of studio and network IDs from requirements
    private val studioIds = listOf(2, 127928, 34, 174, 33, 4, 3, 521, 420, 9993, 41077)
    private val networkIds = listOf(213, 2739, 1024, 2552, 453, 49, 4353, 2, 19, 359, 174, 67, 318, 71, 6, 16, 4330, 4, 56, 80, 13, 3353)
    
    // Cache for studios and networks data
    private val cachedStudios = java.util.concurrent.ConcurrentHashMap<Int, StudioResponse>()
    private val cachedNetworks = java.util.concurrent.ConcurrentHashMap<Int, NetworkResponse>()

    private var mediaServerType: MediaServerType = MediaServerType.NOT_CONFIGURED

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
        val safe = message.replace("\"", "\\\"")
        val body = """{"message":"$safe"}"""
        return executeApiCall("issue/$issueId/comment", HttpMethod.Post, body)
    }

    private suspend inline fun <reified T> executeApiCall(
        endpoint: String,
        method: HttpMethod = HttpMethod.Get,
        body: String? = null,
        raw: Boolean = false,
        testResponse: String? = null,
        headers: Map<String, String>? = null,
        retryCount: Int = 0
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        if (testResponse != null) {
            try {
                // Parse the test response directly
                return@withContext when (T::class) {
                    Boolean::class -> ApiResult.Success(true as T)
                    Unit::class -> ApiResult.Success(Unit as T)
                    else -> ApiResult.Success(json.decodeFromString<T>(testResponse))
                }
            } catch (e: Exception) {
                Log.e("SeerrApiService", "Error parsing test response", e)
                return@withContext ApiResult.Error(e)
            }
        }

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
            if (isSessionBasedAuth(config.getAuthType()) && currentAuthToken != null) {
                val now = Instant.now()
                if (now.isAfter(currentAuthToken!!.expiresAt.minus(1, ChronoUnit.HOURS))) {
                    Log.d("SeerrApiService", "Auth token is about to expire, refreshing...")
                    when (val loginResult = refreshSessionOnce(generationSeen = sessionGeneration)) {
                        is ApiResult.Success -> {
                            Log.d("SeerrApiService", "Token refreshed successfully")
                        }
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
            }

            // A 401 below re-signs in only if no other request has signed in since this one was
            // sent (see refreshSessionOnce).
            val generationAtRequest = sessionGeneration
            val requestUrl = if (raw) endpoint else "$apiUrl/$endpoint"
            val response: HttpResponse = client.request {
                url {
                    if (raw) {
                        takeFrom(endpoint)
                    } else {
                        takeFrom("$apiUrl/$endpoint")
                    }
                }
                this.method = method
                
                // Add custom headers if provided
                headers?.forEach { (key, value) ->
                    header(key, value)
                }

                applySeerrAuthHeaders(endpoint, raw, method)
                
                if (method == HttpMethod.Post && body != null) {
                    header("Content-Type", "application/json")
                }
                body?.let { 
                    setBody(it)
                }
            }

            if (!raw) {
                mergeCookiesFromSeerrResponse(response)
            }
            
            // Log request and response in a single line
            Log.d("SeerrApiService", "${method.value} $requestUrl - Status: ${response.status.value}")
            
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
                raw -> {
                    // For raw calls, return the HttpResponse as is
                    ApiResult.Success(response as T)
                }
                response.status.isSuccess() -> {
                    when (T::class) {
                        Boolean::class -> ApiResult.Success(true as T)
                        Unit::class -> ApiResult.Success(Unit as T)
                        // HttpResponse is an interface with no serializer, so it must never reach
                        // decodeFromString below — that throws SerializationException at runtime and
                        // gets swallowed into ApiResult.Error (this broke every genre endpoint in
                        // 0.28.06). Return the response itself, matching the raw = true branch above
                        // and the pre-0.28.06 `response.body()` behavior.
                        HttpResponse::class -> ApiResult.Success(response as T)
                        else -> {
                            // Read the body as text first so that, on a parse failure, we can log
                            // the raw JSON for diagnosis (backend-shape drift between Overseerr/Seerr
                            // variants). Gated to debug builds to avoid leaking tokens/PII in release logs.
                            val bodyText = response.bodyAsText()
                            try {
                                ApiResult.Success(json.decodeFromString<T>(bodyText))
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
                }
                else -> {
                    val errorBody = try {
                        response.bodyAsText()
                    } catch (_: Exception) {
                        "Unable to read error response body"
                    }
                    Log.e("SeerrApiService", "Request failed with status ${response.status.value}")
                    Log.e("SeerrApiService", "Error response body: $errorBody")

                    // Check if this is an authentication error and we should retry
                    if (isAuthenticationError(response.status.value, errorBody) &&
                        isSessionBasedAuth(config.getAuthType()) && 
                        retryCount == 0) {
                        
                        Log.d("SeerrApiService", "Authentication error detected, attempting token refresh and retry...")
                        
                        // Sign in again (shared with any other request that hit the same expiry)
                        when (val loginResult = refreshSessionOnce(generationSeen = generationAtRequest)) {
                            is ApiResult.Success -> {
                                Log.d("SeerrApiService", "Token refreshed successfully, retrying request...")
                                // Retry the request with the new token using the non-inline function
                                // Note: retryCount is 0 here, so we set it to 1 to prevent infinite retries
                                return@withContext executeApiCallWithRetry(
                                    endpoint = endpoint,
                                    method = method,
                                    body = body,
                                    raw = false,
                                    testResponse = testResponse,
                                    headers = headers,
                                    retryCount = 1
                                )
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

    /**
     * Non-inline version of executeApiCall for retry logic to avoid recursive inline function calls
     */
    private suspend inline fun <reified T> executeApiCallWithRetry(
        endpoint: String,
        method: HttpMethod = HttpMethod.Get,
        body: String? = null,
        raw: Boolean = false,
        testResponse: String? = null,
        headers: Map<String, String>? = null,
        retryCount: Int = 0
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        if (testResponse != null) {
            try {
                // Parse the test response directly
                return@withContext when (T::class) {
                    Boolean::class -> ApiResult.Success(true as T)
                    Unit::class -> ApiResult.Success(Unit as T)
                    else -> ApiResult.Success(json.decodeFromString<T>(testResponse))
                }
            } catch (e: Exception) {
                Log.e("SeerrApiService", "Error parsing test response", e)
                return@withContext ApiResult.Error(e)
            }
        }

        // Mirrors the guard in executeApiCall — see the note there.
        if (!raw && SharedPreferencesUtil.sanitizeHostnameForApi(config.hostname).isBlank()) {
            return@withContext ApiResult.Error(Exception("No Seerr server is configured."))
        }

        try {
            val requestUrl = if (raw) endpoint else "$apiUrl/$endpoint"
            val response: HttpResponse = client.request {
                url {
                    if (raw) {
                        takeFrom(endpoint)
                    } else {
                        takeFrom("$apiUrl/$endpoint")
                    }
                }
                this.method = method
                
                // Add custom headers if provided
                headers?.forEach { (key, value) ->
                    header(key, value)
                }

                applySeerrAuthHeaders(endpoint, raw, method)
                
                if (method == HttpMethod.Post && body != null) {
                    header("Content-Type", "application/json")
                }
                body?.let { 
                    setBody(it)
                }
            }

            if (!raw) {
                mergeCookiesFromSeerrResponse(response)
            }
            
            // Log request and response in a single line
            Log.d("SeerrApiService", "${method.value} $requestUrl - Status: ${response.status.value} (retry $retryCount)")
            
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
                raw -> {
                    // For raw calls, return the HttpResponse as is
                    ApiResult.Success(response as T)
                }
                response.status.isSuccess() -> {
                    when (T::class) {
                        Boolean::class -> ApiResult.Success(true as T)
                        Unit::class -> ApiResult.Success(Unit as T)
                        // Must mirror executeApiCall exactly — see the note there. This copy runs
                        // after a token refresh, so omitting it would break the same endpoints only
                        // for session-auth users whose token expired mid-session.
                        HttpResponse::class -> ApiResult.Success(response as T)
                        else -> {
                            // Read the body as text first so that, on a parse failure, we can log
                            // the raw JSON for diagnosis (backend-shape drift between Overseerr/Seerr
                            // variants). Gated to debug builds to avoid leaking tokens/PII in release logs.
                            val bodyText = response.bodyAsText()
                            try {
                                ApiResult.Success(json.decodeFromString<T>(bodyText))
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
                }
                else -> {
                    val errorBody = try {
                        response.bodyAsText()
                    } catch (_: Exception) {
                        "Unable to read error response body"
                    }
                    Log.e("SeerrApiService", "Request failed with status ${response.status.value} (retry $retryCount)")
                    Log.e("SeerrApiService", "Error response body: $errorBody")
                    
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

    /**
     * Check if the authentication type uses session-based authentication (cookies)
     */
    private fun isSessionBasedAuth(authType: AuthType): Boolean {
        return authType in listOf(AuthType.LocalUser, AuthType.Jellyfin, AuthType.Emby, AuthType.Plex)
    }

    /**
     * Check if the response indicates an authentication error
     */
    private fun isAuthenticationError(statusCode: Int, errorBody: String): Boolean {
        if (statusCode == 403 && errorBody.contains("invalid csrf token", ignoreCase = true)) {
            return false
        }
        return statusCode == 401 ||
            statusCode == 403 ||
            errorBody.contains("unauthorized", ignoreCase = true) ||
            errorBody.contains("forbidden", ignoreCase = true) ||
            errorBody.contains("authentication", ignoreCase = true) ||
            errorBody.contains("login", ignoreCase = true)
    }

    private val sessionRefreshLock = Mutex()

    // Bumped after every successful sign-in in refreshSessionOnce. The token object itself can't
    // tell callers apart: mergeCookiesFromSeerrResponse replaces it whenever a response (even the
    // 401) sets a session or CSRF cookie.
    @Volatile
    private var sessionGeneration = 0

    /**
     * Signs in again for a request whose session expired or was rejected. Home rows load in
     * parallel, so a dozen requests can meet the same expired session at once; before this each
     * of them ran its own login. [generationSeen] is [sessionGeneration] when the caller's request
     * was sent: if a sign-in has completed since, that session is reused instead of signing in again.
     */
    private suspend fun refreshSessionOnce(generationSeen: Int): ApiResult<Unit> =
        sessionRefreshLock.withLock {
            if (currentAuthToken != null && sessionGeneration != generationSeen) return@withLock ApiResult.Success(Unit)
            currentAuthToken = null
            login().also { if (it is ApiResult.Success) sessionGeneration++ }
        }

    private suspend fun login(): ApiResult<Unit> {
        Log.d("SeerrApiService", "🔄 Starting login process...")
        
        try {
            when (config.getAuthType()) {
                AuthType.LocalUser -> {
                    Log.d("SeerrApiService", "🔐 Attempting local user login for user: ${config.username}")
                    Log.d("SeerrApiService", "🔗 Auth endpoint: $apiUrl/auth/local")
                    
                    val authRequest = AuthRequest(config.username, config.password)
                    Log.d("SeerrApiService", "📤 Sending auth request...")
                    val authResponse = client.request {
                        url {
                            takeFrom("$apiUrl/auth/local")
                        }
                        method = HttpMethod.Post
                        headers.append("Content-Type", "application/json; charset=utf-8")
                        setBody(json.encodeToString(authRequest))
                    }
                    Log.d("SeerrApiService", "📥 Auth response received, status: ${authResponse.status}")
                    return handleAuthResponse(authResponse)
                }
                AuthType.Jellyfin -> {
                    Log.d("SeerrApiService", "Attempting Jellyfin login for user: ${config.username}")
                    Log.d("SeerrApiService", "Auth endpoint: $apiUrl/auth/jellyfin")
                    
                    val jellyfinRequest = JellyfinAuthRequest(
                        username = config.username,
                        password = config.password,
                        hostname = config.jellyfinHostname,
                        port = config.jellyfinPort,
                        useSsl = config.jellyfinUseSsl,
                        urlBase = config.jellyfinUrlBase,
                        email = config.jellyfinEmail
                    )
                    
                    val authResponse = client.request {
                        url {
                            takeFrom("$apiUrl/auth/jellyfin")
                        }
                        method = HttpMethod.Post
                        headers.append("Content-Type", "application/json; charset=utf-8")
                        setBody(json.encodeToString(jellyfinRequest))
                    }

                    // Check if we got the "Jellyfin hostname already configured" error
                    if (!authResponse.status.isSuccess()) {
                        val errorBody = try {
                            authResponse.bodyAsText()
                        } catch (_: Exception) {
                            ""
                        }
                        
                        if (errorBody.contains("Jellyfin hostname already configured", ignoreCase = true)) {
                            Log.d("SeerrApiService", "⚠️ Jellyfin hostname already configured, retrying with simple login...")
                            
                            val loginRequest = JellyfinLoginRequest(
                                username = config.username,
                                password = config.password
                            )
                            
                            val retryResponse = client.request {
                                url {
                                    takeFrom("$apiUrl/auth/jellyfin")
                                }
                                method = HttpMethod.Post
                                headers.append("Content-Type", "application/json; charset=utf-8")
                                setBody(json.encodeToString(loginRequest))
                            }
                            
                            return handleAuthResponse(retryResponse)
                        }
                        
                        // If it's a different error, handle it normally
                        // We need to reconstruct the response handling since we consumed the body
                        Log.e("SeerrApiService", "Authentication failed with status ${authResponse.status.value}")
                        Log.e("SeerrApiService", "Error details: $errorBody")
                        return ApiResult.Error(Exception(errorBody), authResponse.status.value)
                    }

                    return handleAuthResponse(authResponse)
                }
                AuthType.Emby -> {
                    Log.d("SeerrApiService", "Attempting Emby login for user: ${config.username}")
                    Log.d("SeerrApiService", "Auth endpoint: $apiUrl/auth/jellyfin")
                    
                    val embyRequest = EmbyAuthRequest(
                        username = config.username,
                        password = config.password
                    )
                    
                    val authResponse = client.request {
                        url {
                            takeFrom("$apiUrl/auth/jellyfin")
                        }
                        method = HttpMethod.Post
                        headers.append("Content-Type", "application/json; charset=utf-8")
                        setBody(json.encodeToString(embyRequest))
                    }
                    return handleAuthResponse(authResponse)
                }
                AuthType.Plex -> {
                    Log.d("SeerrApiService", "Attempting Plex login with auth token")
                    Log.d("SeerrApiService", "Auth endpoint: $apiUrl/auth/plex")
                    
                    // Log token status (without exposing the actual token)
                    if (config.plexAuthToken.isBlank()) {
                        Log.e("SeerrApiService", "⚠️ Plex auth token is empty or blank!")
                        return ApiResult.Error(Exception("Plex auth token is not configured"))
                    }
                    Log.d("SeerrApiService", "Plex auth token present (length: ${config.plexAuthToken.length})")
                    
                    val authResponse = client.request {
                        url {
                            takeFrom("$apiUrl/auth/plex")
                        }
                        method = HttpMethod.Post
                        headers.append("Content-Type", "application/json")
                        setBody("""{"authToken": "${config.plexAuthToken}"}""")
                    }
                    return handleAuthResponse(authResponse)
                }
                AuthType.ApiKey -> {
                    // API key auth doesn't need login
                    return ApiResult.Success(Unit)
                }
            }
        } catch (e: Exception) {
            Log.e("SeerrApiService", "Login error", e)
            return ApiResult.Error(e)
        }
    }

    private suspend fun handleAuthResponse(authResponse: HttpResponse): ApiResult<Unit> {
        Log.d("SeerrApiService", "Auth request sent. Response status: ${authResponse.status.value}")
        
        if (!authResponse.status.isSuccess()) {
            // Log the error response for debugging but ensure no sensitive data is included
            val errorBody = try {
                authResponse.bodyAsText()
                    .replace(Regex("\"email\":\"[^\"]*\""), "\"email\":\"[REDACTED]\"")
                    .replace(Regex("\"password\":\"[^\"]*\""), "\"password\":\"[REDACTED]\"")
            } catch (_: Exception) {
                "Unable to read error response body"
            }
            Log.e("SeerrApiService", "Authentication failed with status ${authResponse.status.value}")
            Log.e("SeerrApiService", "Error details: $errorBody")
            return ApiResult.Error(Exception(errorBody), authResponse.status.value)
        }

        try {
            val setCookieHeaders = authResponse.headers.getAll(HttpHeaders.SetCookie)
            Log.d("SeerrApiService", "🍪 Set-Cookie headers found: ${setCookieHeaders?.size ?: 0}")
            if (setCookieHeaders.isNullOrEmpty()) {
                Log.e("SeerrApiService", "❌ No Set-Cookie headers found in response")
                return ApiResult.Error(Exception("No session cookie received"))
            }

            val parsed = parseSeerrCookiesFromSetCookieLines(setCookieHeaders)
            val sid = parsed.connectSid ?: run {
                Log.e("SeerrApiService", "❌ No connect.sid cookie found in headers: $setCookieHeaders")
                return ApiResult.Error(Exception("No session cookie received"))
            }

            Log.d("SeerrApiService", "✅ Found connect.sid cookie")
            Log.d("SeerrApiService", "🔑 Cookie value: ${sid.take(10)}...")

            apiKeyCsrfCookieValue = null
            apiKeyXsrfToken = null

            val expiryTime = Instant.now().plus(30, ChronoUnit.DAYS)
            currentAuthToken = AuthToken(
                connectSid = sid,
                csrfCookieValue = parsed.csrfCookieValue,
                xsrfToken = parsed.xsrfToken,
                expiresAt = expiryTime
            )

            Log.d("SeerrApiService", "💾 Session token stored successfully")
            // Return success - user info will be fetched by testAuthentication
            return ApiResult.Success(Unit)
        } catch (e: Exception) {
            Log.e("SeerrApiService", "❌ Failed to process auth response", e)
            return ApiResult.Error(e)
        }
    }

    private suspend inline fun <reified T> handleApiException(
        e: Exception,
        fullUrl: String,
        method: HttpMethod
    ): ApiResult<T> {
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
     * Returns the "Your Watchlist" media for the current user.
     *
     * This uses Overseerr/Seerr's /discover/watchlist endpoint. The watchlist API returns
     * minimal data (tmdbId, title, mediaType) without posterPath/backdropPath. We enrich
     * items missing poster data by fetching full details from the movie/tv endpoints.
     */
    suspend fun getWatchlist(reset: Boolean = false): ApiResult<List<Media>> {
        val endpoint = "discover/watchlist"
        if (reset) resetPaginationState(endpoint)
        return when (val result = fetchSinglePage(endpoint)) {
            is ApiResult.Success -> ApiResult.Success(
                data = enrichWatchlistWithPosters(result.data.results),
                paginationInfo = result.paginationInfo
            )
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    /**
     * Fetches poster/backdrop for watchlist items that lack them.
     * The Seerr discover/watchlist API returns only tmdbId, title, mediaType.
     */
    private suspend fun enrichWatchlistWithPosters(results: List<Media>): List<Media> = coroutineScope {
        results.map { media ->
            async {
                val base = media.tmdbId?.let { tid ->
                    if (tid > 0 && media.id != tid) media.copy(id = tid) else media
                } ?: media
                if (base.posterPath.isNullOrBlank()) {
                    // Same sentinel as main-screen rows: tmdbId may be 0 while id is the real TMDB id.
                    val tmdbKey =
                        (base.tmdbId?.takeIf { it > 0 } ?: base.id.takeIf { it > 0 } ?: base.tmdbId ?: base.id).toString()
                    when (base.mediaType.lowercase()) {
                        "movie" -> when (val details = getMovieDetails(tmdbKey)) {
                            is ApiResult.Success -> base.copy(
                                posterPath = details.data.posterPath,
                                backdropPath = details.data.backdropPath
                            )
                            else -> base
                        }
                        "tv" -> when (val details = getTVDetails(tmdbKey)) {
                            is ApiResult.Success -> base.copy(
                                posterPath = details.data.posterPath,
                                backdropPath = details.data.backdropPath
                            )
                            else -> base
                        }
                        else -> base
                    }
                } else base
            }
        }.awaitAll()
    }

    /**
     * Reads the next page of a paginated discover endpoint, applying [filter] and the current
     * user's content visibility rules.
     *
     * Filtering thins pages, so this tops up across a few pages until it has enough visible items
     * (or runs out) rather than handing back a near-empty row. A page that filters down to nothing
     * still advances the page counter — otherwise the same page would be re-requested forever.
     */
    private suspend fun fetchSinglePage(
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

    suspend fun getRadarrs(): ApiResult<List<RadarrResult>> {
        return executeApiCall<RadarrsResponse>("service/radarr")
    }

    suspend fun getRadarr(id: Int): ApiResult<Radarr> {
        return executeApiCall("service/radarr/$id")
    }

    suspend fun getSonarrs(): ApiResult<List<SonarrResult>> {
        return executeApiCall("service/sonarr")
    }

    suspend fun getSonarr(id: Int): ApiResult<Sonarr> {
        return executeApiCall("service/sonarr/$id")
    }

    suspend fun discoverMoviesByKeyword(keywordId: String, loadMore: Boolean = false): ApiResult<Discover> {
        if (!loadMore) {
            resetPaginationState("movie_keywords")
        }
        val state = getOrCreatePaginationState("movie_keywords")
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        // Build the endpoint string with parameters
        val endpoint = "discover/movies"
        val pageEndpoint = "$endpoint?keywords=$keywordId&page=${state.currentPage}"
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Fetching movies for keyword $keywordId, page ${state.currentPage}")
        }
        return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
            is ApiResult.Success -> {
                // Update pagination info
                state.totalPages = result.data.totalPages
                state.totalResults = result.data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                
                // Only increment the page counter after a successful API call with results
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Successfully loaded keyword page ${state.currentPage}, incrementing to next page")
                    }
                    state.currentPage++
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Not incrementing keyword page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                    }
                }
                
                ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    suspend fun discoverTVByKeyword(keywordId: String, loadMore: Boolean = false): ApiResult<Discover> {
        if (!loadMore) {
            resetPaginationState("tv_keywords")
        }
        val state = getOrCreatePaginationState("tv_keywords")
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        // Build the endpoint string with parameters
        val endpoint = "discover/tv"
        val pageEndpoint = "$endpoint?keywords=$keywordId&page=${state.currentPage}"
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
            is ApiResult.Success -> {
                // Update pagination info
                state.totalPages = result.data.totalPages
                state.totalResults = result.data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                
                // Only increment the page counter after a successful API call with results
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Successfully loaded keyword page ${state.currentPage}, incrementing to next page")
                    }
                    state.currentPage++
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Not incrementing keyword page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                    }
                }
                
                ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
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

    suspend fun requestMedia(requestBody: MediaRequestBody): ApiResult<Boolean> {
        val jsonPayload = json.encodeToString(requestBody)
        Log.d("SeerrApiService", "Request Media Payload: $jsonPayload")
        return executeApiCall("request", HttpMethod.Post, jsonPayload)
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

    private fun <T, R> ApiResult<T>.mapData(transform: (T) -> R): ApiResult<R> {
        return when (this) {
            is ApiResult.Success -> ApiResult.Success(
                data = transform(data),
                paginationInfo = paginationInfo
            )
            is ApiResult.Error -> this
            is ApiResult.Loading -> this
        }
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

    private fun String.encodeForOverseerr(): String {
        return URLEncoder.encode(this, StandardCharsets.UTF_8.toString())
            .replace("+", "%20") // Replace + with %20 for spaces
            .replace("*", "%2A") // Replace * with %2A for asterisks
    }


    suspend fun testBaseConnection(): ApiValidationResult = withContext(Dispatchers.IO) {
        Log.d("SeerrApiService", "Testing base API endpoint: $apiUrl")
        try {
            val baseApiResponse = executeApiCall<HttpResponse>(apiUrl, HttpMethod.Get, raw = true)
            when (baseApiResponse) {
                is ApiResult.Success -> {
                    val response = baseApiResponse.data
                    // Check for Cloudflare first
                    if (response.status.value == 403 && response.headers["server"]?.contains("cloudflare", ignoreCase = true) == true) {
                        Log.d("SeerrApiService", "Cloudflare protection detected")
                        val config = SharedPreferencesUtil.getConfig(context)
                        if (config?.cloudflareEnabled == true && 
                            config.cfClientId.isNotBlank() && 
                            config.cfClientSecret.isNotBlank()) {
                            Log.d("SeerrApiService", "Retrying with Cloudflare credentials")
                            // Retry with Cloudflare headers
                            val cfResponse = client.request {
                                url {
                                    takeFrom(apiUrl)
                                }
                                method = HttpMethod.Get
                                header("CF-Access-Client-Id", config.cfClientId)
                                header("CF-Access-Client-Secret", config.cfClientSecret)
                            }
                            if (!cfResponse.status.isSuccess()) {
                                Log.e("SeerrApiService", "Cloudflare authentication failed: ${cfResponse.status.value}")
                                return@withContext ApiValidationResult.Error("Failed to connect with Cloudflare credentials", cfResponse.status.value)
                            }
                        } else {
                            Log.e("SeerrApiService", "Cloudflare protection detected but credentials not configured")
                            return@withContext ApiValidationResult.CloudflareRequired("Cloudflare protection detected but credentials not configured")
                        }
                    }

                    // Check Content-Type header
                    val contentType = response.headers["Content-Type"] ?: response.headers["content-type"]
                    if (contentType?.contains("application/json", ignoreCase = true) != true) {
                        Log.e("SeerrApiService", "Invalid content type received: $contentType")
                        return@withContext ApiValidationResult.Error("The provided address does not appear to be a valid Overseerr/Jellyseerr/Seerr server")
                    }
                    
                    try {
                        val apiResponse = json.decodeFromString<OverseerrApiResponse>(response.bodyAsText())
                        Log.d("SeerrApiService", "API response parsed successfully: ${apiResponse.api} v${apiResponse.version}")
                        if (apiResponse.api !in listOf("Overseerr API", "Jellyseerr API", "Seerr API")) {
                            Log.e("SeerrApiService", "Invalid API response: ${apiResponse.api}")
                            return@withContext ApiValidationResult.Error("Invalid API response", response.status.value)
                        }
                        
                        // Detect server type from API response
                        val detectedServerType = when (apiResponse.api) {
                            "Jellyseerr API" -> ServerType.JELLYSEERR
                            "Seerr API" -> ServerType.SEERR
                            else -> {
                                // For Overseerr or when we need additional verification
                                determineServerTypeFromEndpoints()
                            }
                        }
                        
                        // Set the server type
                        serverType = detectedServerType
                        
                        // Save it to SharedPreferences
                        SharedPreferencesUtil.setServerType(context, serverType.name)
                        
                        Log.d("SeerrApiService", "Server type detected and saved: $serverType")

                        // Return success if we have a valid server type
                        if (serverType != ServerType.UNKNOWN) {
                            return@withContext ApiValidationResult.Success(serverType)
                        } else {
                            Log.e("SeerrApiService", "Unknown server type detected")
                            return@withContext ApiValidationResult.Error("Unknown server type detected")
                        }
                    } catch (e: Exception) {
                        Log.e("SeerrApiService", "Failed to parse API response", e)
                        return@withContext ApiValidationResult.Error("Failed to parse API response: ${e.message}")
                    }
                }
                is ApiResult.Error -> {
                    if (baseApiResponse.statusCode == 404) {
                        Log.e("SeerrApiService", "API endpoint not found. Please check the hostname and ensure Overseerr/Jellyseerr/Seerr is running.")
                        return@withContext ApiValidationResult.Error("API endpoint not found. Please check the hostname and ensure Overseerr/Jellyseerr/Seerr is running.", 404)
                    }
                    Log.e("SeerrApiService", "Failed to connect to API: ${baseApiResponse.exception.message}")
                    // Java prints an address as "host/ip"; with only an IP that is "/10.0.0.5", so drop the bare slash.
                    val reason = baseApiResponse.exception.message?.replace(Regex("""(^|\s)/(?=[\d\[])"""), "$1")
                    return@withContext ApiValidationResult.Error(
                        "Failed to connect to API: $reason",
                        baseApiResponse.statusCode,
                        ServerCertificateTrust.untrustedCertificateFor(baseApiResponse.exception, apiUrl.toHttpUrlOrNull()?.host)
                    )
                }
                is ApiResult.Loading -> {
                    Log.e("SeerrApiService", "Unexpected loading state during base API check")
                    return@withContext ApiValidationResult.Error("Unexpected loading state")
                }
            }
        } catch (e: Exception) {
            Log.e("SeerrApiService", "Connection test failed with exception", e)
            return@withContext ApiValidationResult.Error(
                "Connection test failed: ${e.message}",
                untrustedCertificate = ServerCertificateTrust.untrustedCertificateFor(e, apiUrl.toHttpUrlOrNull()?.host)
            )
        }
    }

    /**
     * Helper method to determine the server type based on API endpoint availability
     * This is a more reliable method than just checking the API response
     */
    private suspend fun determineServerTypeFromEndpoints(): ServerType = withContext(Dispatchers.IO) {
        Log.d("SeerrApiService", "Determining server type from endpoints...")
        try {
            // Try to call the Jellyfin auth endpoint which only exists in Jellyseerr
            val testRequest = JellyfinTestRequest()
            val response = client.request {
                url {
                    takeFrom("$apiUrl/auth/jellyfin")
                }
                method = HttpMethod.Post
                headers.append("Content-Type", "application/json")
                setBody(json.encodeToString(testRequest))
            }
            
            // If we get here and the response is not 404, it's Jellyseerr
            Log.d("SeerrApiService", "Jellyfin endpoint response: ${response.status.value}")
            
            // We hit a redirection - this is an error
            if (response.status.value == 301) {
                Log.d("SeerrApiService", "Error: Redirection detected when checking server type")
                return@withContext ServerType.UNKNOWN
            }

            if (response.status.value != 404) {
                Log.d("SeerrApiService", "Detected Jellyseerr server (non-404 response from Jellyfin endpoint)")
                return@withContext ServerType.JELLYSEERR
            }
            
            Log.d("SeerrApiService", "Detected Overseerr server (404 response from Jellyfin endpoint)")
            return@withContext ServerType.OVERSEERR
        } catch (e: Exception) {
            Log.e("SeerrApiService", "Error determining server type from endpoints", e)
            return@withContext ServerType.UNKNOWN
        }
    }

    suspend fun testAuthentication(): ApiValidationResult = withContext(Dispatchers.IO) {
        Log.d("SeerrApiService", "Testing authentication with type: ${config.authType}")
        try {
            // Retry logic for transient 500 errors (server might need a moment after client refresh)
            var lastError: ApiResult.Error? = null
            val maxRetries = 2
            var attempt = 0
            
            while (attempt <= maxRetries) {
                if (attempt > 0) {
                    Log.d("SeerrApiService", "🔄 Retrying authentication (attempt ${attempt + 1}/${maxRetries + 1})...")
                    // Small delay before retry to allow server/client to stabilize
                    kotlinx.coroutines.delay(500.milliseconds)
                }
                
                // Attempt login to get initial token
                Log.d("SeerrApiService", "🔄 Starting login process...")
                when (val loginResult = login()) {
                    is ApiResult.Success -> {
                        Log.d("SeerrApiService", "✅ Login successful, testing token with /auth/me")
                        // Test if the token works by making a request to /auth/me
                        when (val tokenTestResponse = executeApiCall<ca.devmesh.seerrtv.model.User>("auth/me")) {
                            is ApiResult.Success -> {
                                Log.d("SeerrApiService", "✅ Authentication successful")
                                val user = tokenTestResponse.data
                                persistAuthenticatedUser(user)
                                Log.d("SeerrApiService", "ID: ${currentUserInfoState?.id}")
                                Log.d("SeerrApiService", "DisplayName: ${currentUserInfoState?.displayName}")
                                Log.d("SeerrApiService", "Permissions: ${currentUserInfoState?.permissions}")
                                Log.d("SeerrApiService", "Avatar: ${currentUserInfoState?.remoteAvatarUrl ?: "none"}")
                                
                                // Detect media server type after successful authentication
                                detectMediaServerType()
                                // Blocklist / "hide available" visibility is client-side in Seerr.
                                refreshContentVisibilitySettings()
                                
                                return@withContext ApiValidationResult.Success(serverType)
                            }
                            is ApiResult.Error -> {
                                Log.e("SeerrApiService", "❌ Token validation failed: ${tokenTestResponse.exception.message}")
                                // A deserialization failure means the backend returned a response
                                // shape we can't parse (e.g. an incompatible Overseerr/Seerr version).
                                // Surface a friendly message instead of the raw kotlinx error text.
                                val message = if (tokenTestResponse.exception is kotlinx.serialization.SerializationException) {
                                    context.getString(R.string.auth_error_unexpected_response)
                                } else {
                                    "Token validation failed: ${tokenTestResponse.exception.message}"
                                }
                                return@withContext ApiValidationResult.Error(message)
                            }
                            is ApiResult.Loading -> {
                                Log.e("SeerrApiService", "❌ Unexpected loading state during token validation")
                                return@withContext ApiValidationResult.Error("Unexpected loading state")
                            }
                        }
                    }
                    is ApiResult.Error -> {
                        lastError = loginResult
                        val statusCode = loginResult.statusCode
                        // Retry on 500 errors (server errors that might be transient)
                        if (statusCode == 500 && attempt < maxRetries) {
                            Log.w("SeerrApiService", "⚠️ Login failed with 500 error, will retry: ${loginResult.exception.message}")
                            attempt++
                            continue
                        } else {
                            Log.e("SeerrApiService", "❌ Login failed: ${loginResult.exception.message}")
                            return@withContext ApiValidationResult.Error("Authentication failed: ${loginResult.exception.message}", statusCode)
                        }
                    }
                    is ApiResult.Loading -> {
                        Log.e("SeerrApiService", "❌ Unexpected loading state during auth")
                        return@withContext ApiValidationResult.Error("Unexpected loading state")
                    }
                }
            }
            
            // If we exhausted retries, return the last error
            Log.e("SeerrApiService", "❌ Login failed after ${maxRetries + 1} attempts: ${lastError?.exception?.message}")
            return@withContext ApiValidationResult.Error(
                "Authentication failed after retries: ${lastError?.exception?.message}",
                lastError?.statusCode
            )
        } catch (e: Exception) {
            Log.e("SeerrApiService", "❌ Authentication test failed with exception", e)
            return@withContext ApiValidationResult.Error("Authentication test failed: ${e.message}")
        }
    }

    suspend fun validateApi(): ApiValidationResult = withContext(Dispatchers.IO) {
        Log.d("SeerrApiService", "Starting API validation")
        // Step 1: Test base connection
        when (val connectionResult = testBaseConnection()) {
            is ApiValidationResult.Success -> {
                // Step 2: Test authentication
                return@withContext testAuthentication()
            }
            else -> return@withContext connectionResult
        }
    }

    suspend fun testAuth(): ApiValidationResult = withContext(Dispatchers.IO) {
        Log.d("SeerrApiService", "Starting authentication test")
        return@withContext testAuthentication()
    }

    /**
     * Fetch the currently authenticated user from `/auth/me`.
     * This returns quota + request usage fields when the backend provides them.
     */
    suspend fun getAuthenticatedUser(): ApiResult<ca.devmesh.seerrtv.model.User> {
        return executeApiCall("auth/me")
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
            _authenticatedUserId.value = null
            currentAuthToken = null
            currentUserInfoState = null
            // Page cursors belong to the previous account's (already filtered) result set.
            paginationStates.clear()
            // Re-read on the next authentication; the persisted copies are cleared just below.
            serverHideAvailable = false
            serverHideBlocklisted = false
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

    suspend fun loadRadarrConfiguration() = withContext(Dispatchers.IO) {
        try {
            // Load Radarr data
            when (val radarrResults = getRadarrs()) {
                is ApiResult.Success -> {
                    val allRadarrs = radarrResults.data
                    Log.d("SeerrApiService", "Found ${allRadarrs.size} Radarr servers")
                    val defaultRadarr = allRadarrs.find { it.isDefault }
                    // Each server's details in parallel (they used to load one at a time);
                    // awaitAll keeps the server order.
                    val fullRadarrList = allRadarrs.map { radarr ->
                        async {
                            when (val radarrDetails = getRadarr(radarr.id)) {
                                is ApiResult.Success -> {
                                    radarrDetails.data
                                }
                                is ApiResult.Error -> {
                                    Log.e("SeerrApiService", "Failed to load Radarr details for server ${radarr.id}: ${radarrDetails.exception.message}")
                                    null
                                }
                                is ApiResult.Loading -> null
                            }
                        }
                    }.awaitAll().filterNotNull()
                    val defaultRadarrDetails = fullRadarrList.find { it.server.id == defaultRadarr?.id }
                    cachedRadarrData = RadarrServerInfo(
                        allServers = fullRadarrList,
                        defaultServer = defaultRadarrDetails ?: fullRadarrList.firstOrNull()
                    )
                    persistRadarrCache(fullRadarrList, defaultRadarrDetails ?: fullRadarrList.firstOrNull())
                }
                is ApiResult.Error -> {
                    Log.e("SeerrApiService", "Failed to load Radarr servers", radarrResults.exception)
                    cachedRadarrData = RadarrServerInfo(
                        allServers = emptyList(),
                        defaultServer = null,
                        error = radarrResults.exception
                    )
                }
                is ApiResult.Loading -> { /* Handle loading state if needed */ }
            }
        } catch (e: CancellationException) {
            // Cancelled, not failed: leave the cache (restored at startup or previously loaded)
            // as it was instead of replacing it with an empty error entry.
            throw e
        } catch (e: Exception) {
            Log.e("SeerrApiService", "Error loading Radarr configuration", e)
            cachedRadarrData = RadarrServerInfo(
                allServers = emptyList(),
                defaultServer = null,
                error = e
            )
            throw e
        }
    }

    suspend fun loadSonarrConfiguration() = withContext(Dispatchers.IO) {
        try {
            // Load Sonarr data
            when (val sonarrResults = getSonarrs()) {
                is ApiResult.Success -> {
                    val allSonarrs = sonarrResults.data
                    Log.d("SeerrApiService", "Found ${allSonarrs.size} Sonarr servers")
                    val defaultSonarr = allSonarrs.find { it.isDefault }
                    // Each server's details in parallel (they used to load one at a time);
                    // awaitAll keeps the server order.
                    val fullSonarrList = allSonarrs.map { sonarr ->
                        async {
                            when (val sonarrDetails = getSonarr(sonarr.id)) {
                                is ApiResult.Success -> {
                                    sonarrDetails.data
                                }
                                is ApiResult.Error -> {
                                    Log.e("SeerrApiService", "Failed to load Sonarr details for server ${sonarr.id}: ${sonarrDetails.exception.message}")
                                    null
                                }
                                is ApiResult.Loading -> null
                            }
                        }
                    }.awaitAll().filterNotNull()
                    val defaultSonarrDetails = fullSonarrList.find { it.server.id == defaultSonarr?.id }
                    cachedSonarrData = SonarrServerInfo(
                        allServers = fullSonarrList,
                        defaultServer = defaultSonarrDetails ?: fullSonarrList.firstOrNull()
                    )
                    persistSonarrCache(fullSonarrList, defaultSonarrDetails ?: fullSonarrList.firstOrNull())
                }
                is ApiResult.Error -> {
                    Log.e("SeerrApiService", "Failed to load Sonarr servers", sonarrResults.exception)
                    cachedSonarrData = SonarrServerInfo(
                        allServers = emptyList(),
                        defaultServer = null,
                        error = sonarrResults.exception
                    )
                }
                is ApiResult.Loading -> { /* Handle loading state if needed */ }
            }
        } catch (e: CancellationException) {
            // Cancelled, not failed: leave the cache (restored at startup or previously loaded)
            // as it was instead of replacing it with an empty error entry.
            throw e
        } catch (e: Exception) {
            Log.e("SeerrApiService", "Error loading Sonarr configuration", e)
            cachedSonarrData = SonarrServerInfo(
                allServers = emptyList(),
                defaultServer = null,
                error = e
            )
            throw e
        }
    }

    fun getCachedRadarrData(): RadarrServerInfo? {
        return cachedRadarrData
    }
    
    fun getCachedSonarrData(): SonarrServerInfo? {
        return cachedSonarrData
    }

    suspend fun getRequests(
        reset: Boolean = false,
        sort: String = "modified"
    ): ApiResult<RequestResponse> {
        val endpoint = "request"
        if (reset) resetPaginationState(endpoint)
        
        val state = getOrCreatePaginationState(endpoint)
        val skip = (state.currentPage - 1) * DEFAULT_PAGE_SIZE
        
        return when (val result = executeApiCall<RequestResponse>("$endpoint?filter=all&take=$DEFAULT_PAGE_SIZE&sort=$sort&skip=$skip")) {
            is ApiResult.Success -> {
                state.totalResults = result.data.pageInfo.results
                state.totalPages = result.data.pageInfo.pages
                
                // Calculate total items retrieved so far
                val itemsRetrievedSoFar = (state.currentPage - 1) * DEFAULT_PAGE_SIZE + result.data.results.size
                
                // More accurate check for hasMorePages: compare items retrieved so far with total results
                state.hasMorePages = itemsRetrievedSoFar < state.totalResults
                
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Request pagination: page ${state.currentPage}/${state.totalPages}, " +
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

    /**
     * One page of approved requests whose media isn't fully available yet — everything that can
     * be downloading. Separate from [getRequests] so polling never moves the Requests row's
     * pagination. Seerr fills each media's downloadStatus from its once-a-minute download sync.
     */
    suspend fun getProcessingRequests(take: Int = 100): ApiResult<RequestResponse> =
        executeApiCall("request?filter=processing&take=$take&skip=0&sort=modified")

    /**
     * The newest request and the total count, for spotting requests made or deleted elsewhere
     * (the web app, another device) without reloading the Requests row on every check.
     */
    suspend fun getNewestRequest(): ApiResult<RequestResponse> =
        executeApiCall("request?filter=all&take=1&skip=0&sort=added")

    suspend fun addToWatchlist(
        tmdbId: Int,
        mediaType: String,
        title: String? = null
    ): ApiResult<Boolean> {
        val body = json.encodeToString(
            WatchlistRequestBody(
                tmdbId = tmdbId,
                mediaType = mediaType.lowercase(),
                title = title
            )
        )
        return executeApiCall("watchlist", HttpMethod.Post, body)
    }

    suspend fun removeFromWatchlist(tmdbId: Int, mediaType: String): ApiResult<Unit> {
        val withQuery = "watchlist/$tmdbId?mediaType=${mediaType.lowercase()}"
        return when (val result = executeApiCall<Unit>(withQuery, HttpMethod.Delete)) {
            is ApiResult.Error -> {
                val msg = result.exception.message.orEmpty()
                val openApiRejectedQuery =
                    result.statusCode == 400 &&
                        msg.contains("Unknown query parameter", ignoreCase = true)
                if (openApiRejectedQuery) {
                    executeApiCall("watchlist/$tmdbId", HttpMethod.Delete)
                } else {
                    result
                }
            }
            else -> result
        }
    }

    suspend fun getWatchlistMembershipItems(): ApiResult<List<Media>> {
        val membershipItems = mutableListOf<Media>()
        var page = 1
        var totalPages = 1

        while (page <= totalPages) {
            when (val result = executeApiCall<Discover>("discover/watchlist?page=$page")) {
                is ApiResult.Success -> {
                    membershipItems.addAll(result.data.results)
                    totalPages = result.data.totalPages.coerceAtLeast(1)
                    page++
                }
                is ApiResult.Error -> return result
                is ApiResult.Loading -> return result
            }
        }

        return ApiResult.Success(membershipItems)
    }

    suspend fun deleteRequest(requestId: Int): ApiResult<Unit> {
        return executeApiCall("request/$requestId", HttpMethod.Delete)
    }

    /**
     * Update the status of a request.
     * Permission Requirements:
     * - MANAGE_REQUESTS (16) permission required
     * - ADMIN (2) permission also grants this ability
     *
     * @param requestId The ID of the request to update
     * @param status The new status: 2 (APPROVED) or 3 (DECLINED)
     */
    suspend fun updateRequestStatus(requestId: Int, status: Int): ApiResult<Request> {
        require(status in listOf(2, 3)) {
            "Status must be either 2 (APPROVED) or 3 (DECLINED)"
        }
        // Convert the integer status to the appropriate string value for the API
        val statusString = when (status) {
            2 -> "approve"
            3 -> "decline"
            else -> throw IllegalArgumentException("Invalid status value")
        }
        return executeApiCall("request/$requestId/$statusString", HttpMethod.Post)
    }

    suspend fun deleteMediaFile(mediaId: String): ApiResult<Unit> {
        return executeApiCall("media/$mediaId/file", HttpMethod.Delete)
    }

    suspend fun deleteMedia(mediaId: String): ApiResult<Unit> {
        return executeApiCall("media/$mediaId", HttpMethod.Delete)
    }

    suspend fun requestPlexPin(clientId: String): ApiResult<PlexPinResponse> {
        val headers = mapOf(
            "X-Plex-Client-Identifier" to clientId,
            "X-Plex-Product" to "SeerrTV",
            "X-Plex-Version" to BuildConfig.VERSION_NAME,
            "X-Plex-Device" to "Android TV",
            "X-Plex-Platform" to "Android",
            "X-Plex-Platform-Version" to "15"
        )

        val requestBody = null

        Log.d("SeerrApiService", "Requesting Plex PIN with:")
        Log.d("SeerrApiService", "Headers: $headers")
        Log.d("SeerrApiService", "Body: $requestBody")
        
        return when (val response = executeApiCall<HttpResponse>(
            endpoint = "https://plex.tv/api/v2/pins",
            method = HttpMethod.Post,
            raw = true,
            body = requestBody,
            headers = headers
        )) {
            is ApiResult.Success -> {
                try {
                    val contentType = response.data.headers["Content-Type"] ?: response.data.headers["content-type"]
                    val responseText = response.data.bodyAsText()
                    Log.d("SeerrApiService", "Received Plex PIN response: $responseText")
                    Log.d("SeerrApiService", "Content-Type: $contentType")

                    // Parse JSON response
                    val jsonResponse = json.decodeFromString<Map<String, JsonElement>>(responseText)
                    
                    val pinResponse = PlexPinResponse(
                        id = jsonResponse["id"]?.jsonPrimitive?.content ?: "",
                        code = jsonResponse["code"]?.jsonPrimitive?.content ?: "",
                        expiresAt = jsonResponse["expiresAt"]?.jsonPrimitive?.content ?: "",
                        clientIdentifier = jsonResponse["clientIdentifier"]?.jsonPrimitive?.content ?: ""
                    )

                    if (pinResponse.id.isNotBlank() && 
                        pinResponse.code.isNotBlank() && 
                        pinResponse.expiresAt.isNotBlank() && 
                        pinResponse.clientIdentifier.isNotBlank()) {
                        Log.d("SeerrApiService", "Successfully parsed Plex PIN response: $pinResponse")
                        ApiResult.Success(pinResponse)
                    } else {
                        val error = "Failed to parse Plex PIN response. Missing required fields." +
                                "\nID: ${pinResponse.id}" +
                                "\nCode: ${pinResponse.code}" +
                                "\nExpires At: ${pinResponse.expiresAt}" +
                                "\nClient Identifier: ${pinResponse.clientIdentifier}"
                        Log.e("SeerrApiService", error)
                        ApiResult.Error(Exception(error))
                    }
                } catch (e: Exception) {
                    Log.e("SeerrApiService", "Error parsing Plex PIN response", e)
                    Log.e("SeerrApiService", "Raw response: ${response.data.bodyAsText()}")
                    ApiResult.Error(e)
                }
            }
            is ApiResult.Error -> {
                Log.e("SeerrApiService", "Error getting Plex PIN", response.exception)
                response
            }
            is ApiResult.Loading -> response
        }
    }

    suspend fun checkPlexPinAuth(pinId: String, clientId: String): ApiResult<PlexAuthResponse> {
        val headers = mapOf(
            "X-Plex-Client-Identifier" to clientId,
            "X-Plex-Product" to "SeerrTV",
            "X-Plex-Version" to BuildConfig.VERSION_NAME,
            "X-Plex-Device" to "Android TV",
            "X-Plex-Platform" to "Android",
            "X-Plex-Platform-Version" to "15"
        )
        
        Log.d("SeerrApiService", "Checking Plex PIN auth status for PIN $pinId with:")
        Log.d("SeerrApiService", "Headers: $headers")
        
        return when (val response = executeApiCall<HttpResponse>(
            endpoint = "https://plex.tv/api/v2/pins/$pinId",
            method = HttpMethod.Get,
            raw = true,
            headers = headers
        )) {
            is ApiResult.Success -> {
                try {
                    val responseText = response.data.bodyAsText()
                    Log.d("SeerrApiService", "Received Plex auth check response: $responseText")

                    // Parse JSON response
                    val jsonResponse = json.decodeFromString<Map<String, JsonElement>>(responseText)
                    
                    // Get required fields
                    val id = jsonResponse["id"]?.jsonPrimitive?.content
                    val code = jsonResponse["code"]?.jsonPrimitive?.content
                    val clientId = jsonResponse["clientIdentifier"]?.jsonPrimitive?.content
                    val authToken = jsonResponse["authToken"]?.jsonPrimitive?.content

                    // Check if we have a valid auth token
                    if (authToken.isNullOrBlank() || authToken == "null" || authToken.length < 2) {
                        return ApiResult.Error(Exception("Waiting for user authentication"))
                    }

                    // Validate required fields
                    if (id.isNullOrBlank() || code.isNullOrBlank() || clientId.isNullOrBlank()) {
                        val error = "Failed to parse Plex auth response. Missing required fields." +
                                "\nID: $id" +
                                "\nCode: $code" +
                                "\nClient Identifier: $clientId"
                        Log.e("SeerrApiService", error)
                        return ApiResult.Error(Exception(error))
                    }

                    // Create response with validated fields
                    return ApiResult.Success(PlexAuthResponse(
                        id = id,
                        code = code,
                        authToken = authToken,
                        clientIdentifier = clientId
                    ))
                } catch (e: Exception) {
                    Log.e("SeerrApiService", "Error parsing Plex auth response", e)
                    Log.e("SeerrApiService", "Raw response: ${response.data.bodyAsText()}")
                    ApiResult.Error(e)
                }
            }
            is ApiResult.Error -> {
                Log.e("SeerrApiService", "Error checking Plex PIN auth", response.exception)
                response
            }
            is ApiResult.Loading -> response
        }
    }

    /**
     * Paginated movie genres from `discover/genreslider/movie` (backdrop images for the home-screen carousel).
     * For the full TMDB genre list used in browse filters, use [getMovieGenresForFilters].
     *
     * @param reset Whether to reset pagination state
     * @param loadMore Whether to load more items (next page)
     */
    suspend fun getMovieGenreSlider(context: Context, loadMore: Boolean = false, reset: Boolean = false): ApiResult<List<GenreResponse>> {
        val endpoint = "discover/genreslider/movie"
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        
        if (reset) {
            resetPaginationState(endpoint)
            // Clear cache if resetting
            cachedMovieGenreSlider = null
            cachedMovieGenreSliderLanguage = null
        }
        
        if (!loadMore) {
            getOrCreatePaginationState(endpoint).currentPage = 1
        } else {
            // CRITICAL FIX: Increment the page counter BEFORE fetching more data
            // This ensures we don't get the same page twice
            getOrCreatePaginationState(endpoint).currentPage++
            
            if (BuildConfig.DEBUG) {
                Log.d("SeerrApiService", "🔢 Movie genres: Incrementing page to ${getOrCreatePaginationState(endpoint).currentPage} before fetching")
            }
        }
        
        val pageState = getOrCreatePaginationState(endpoint)
        val pageSize = 8
        
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Fetching movie genres, page ${pageState.currentPage}")
        }
        
        // If cache is empty or language changed, fetch all genres again
        if (cachedMovieGenreSlider == null || cachedMovieGenreSliderLanguage != locale) {
            val apiEndpoint = "discover/genreslider/movie"
            val localizedEndpoint = appendDisplayLocale(apiEndpoint, locale)
            
            // Decode straight to the target type — executeApiCall already handles parse failures
            // and logs the raw body on mismatch.
            when (val result = executeApiCall<List<GenreResponse>>(localizedEndpoint)) {
                is ApiResult.Success -> {
                    cachedMovieGenreSlider = result.data
                    cachedMovieGenreSliderLanguage = locale
                    Log.d("SeerrApiService", "Cached ${cachedMovieGenreSlider?.size} movie genre slider items")
                }

                is ApiResult.Error -> {
                    Log.e("SeerrApiService", "Error fetching movie genres: ${result.exception.message}")
                    return ApiResult.Error(result.exception, result.statusCode)
                }

                is ApiResult.Loading -> {
                    return ApiResult.Loading
                }
            }
        }
        
        // Calculate pagination based on our cached data
        val allGenres = cachedMovieGenreSlider ?: emptyList()
        val startIndex = (pageState.currentPage - 1) * pageSize
        
        if (startIndex >= allGenres.size) {
            return ApiResult.Success(emptyList(), PaginationInfo(
                currentPage = pageState.currentPage,
                totalPages = (allGenres.size + pageSize - 1) / pageSize, // Ceiling division
                totalResults = allGenres.size,
                hasMorePages = false
            ))
        }
        
        val endIndex = min(startIndex + pageSize, allGenres.size)
        val pagedGenres = allGenres.subList(startIndex, endIndex)
        
        val hasMorePages = endIndex < allGenres.size

        // Log the current page info
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "🔢 Returning movie genres: page=${pageState.currentPage}, " +
                "showing items ${startIndex+1}-${endIndex} of ${allGenres.size}, " +
                "hasMore=$hasMorePages")
        }
        
        return ApiResult.Success(pagedGenres, PaginationInfo(
            currentPage = pageState.currentPage,
            totalPages = (allGenres.size + pageSize - 1) / pageSize, // Ceiling division
            totalResults = allGenres.size,
            hasMorePages = hasMorePages
        ))
    }

    /**
     * Paginated TV genres from `discover/genreslider/tv` (backdrop images for the home-screen carousel).
     * For the full TMDB genre list used in browse filters, use [getTVGenresForFilters].
     *
     * @param reset Whether to reset pagination state
     * @param loadMore Whether to load more items (next page)
     */
    suspend fun getTVGenreSlider(context: Context, loadMore: Boolean = false, reset: Boolean = false): ApiResult<List<GenreResponse>> {
        val endpoint = "discover/genreslider/tv"
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        
        if (reset) {
            resetPaginationState(endpoint)
            // Clear cache if resetting
            cachedTVGenreSlider = null
            cachedTVGenreSliderLanguage = null
        }
        
        if (!loadMore) {
            getOrCreatePaginationState(endpoint).currentPage = 1
        } else {
            // CRITICAL FIX: Increment the page counter BEFORE fetching more data
            // This ensures we don't get the same page twice
            getOrCreatePaginationState(endpoint).currentPage++
            
            if (BuildConfig.DEBUG) {
                Log.d("SeerrApiService", "🔢 TV genres: Incrementing page to ${getOrCreatePaginationState(endpoint).currentPage} before fetching")
            }
        }
        
        val pageState = getOrCreatePaginationState(endpoint)
        val pageSize = 8
        
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Fetching TV genres, page ${pageState.currentPage}")
        }
        
        // If cache is empty or language changed, fetch all genres again
        if (cachedTVGenreSlider == null || cachedTVGenreSliderLanguage != locale) {
            val apiEndpoint = "discover/genreslider/tv"
            val localizedEndpoint = appendDisplayLocale(apiEndpoint, locale)
            
            // Decode straight to the target type — executeApiCall already handles parse failures
            // and logs the raw body on mismatch.
            when (val result = executeApiCall<List<GenreResponse>>(localizedEndpoint)) {
                is ApiResult.Success -> {
                    cachedTVGenreSlider = result.data
                    cachedTVGenreSliderLanguage = locale
                    Log.d("SeerrApiService", "Cached ${cachedTVGenreSlider?.size} TV genre slider items")
                }

                is ApiResult.Error -> {
                    Log.e("SeerrApiService", "Error fetching TV genres: ${result.exception.message}")
                    return ApiResult.Error(result.exception, result.statusCode)
                }

                is ApiResult.Loading -> {
                    return ApiResult.Loading
                }
            }
        }
        
        // Calculate pagination based on our cached data
        val allGenres = cachedTVGenreSlider ?: emptyList()
        val startIndex = (pageState.currentPage - 1) * pageSize
        
        if (startIndex >= allGenres.size) {
            return ApiResult.Success(emptyList(), PaginationInfo(
                currentPage = pageState.currentPage,
                totalPages = (allGenres.size + pageSize - 1) / pageSize, // Ceiling division
                totalResults = allGenres.size,
                hasMorePages = false
            ))
        }
        
        val endIndex = min(startIndex + pageSize, allGenres.size)
        val pagedGenres = allGenres.subList(startIndex, endIndex)
        
        val hasMorePages = endIndex < allGenres.size

        // Log the current page info
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "🔢 Returning TV genres: page=${pageState.currentPage}, " +
                "showing items ${startIndex+1}-${endIndex} of ${allGenres.size}, " +
                "hasMore=$hasMorePages")
        }
        
        return ApiResult.Success(pagedGenres, PaginationInfo(
            currentPage = pageState.currentPage,
            totalPages = (allGenres.size + pageSize - 1) / pageSize, // Ceiling division
            totalResults = allGenres.size,
            hasMorePages = hasMorePages
        ))
    }

    /**
     * Full movie genre list from `genres/movie` for the browse filters drawer (matches the Seerr web app).
     * For the home-screen genre carousel with backdrop art, use [getMovieGenreSlider].
     */
    suspend fun getMovieGenresForFilters(context: Context): ApiResult<List<GenreResponse>> {
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val apiEndpoint = "genres/movie"
        val localizedEndpoint = appendDisplayLocale(apiEndpoint, locale)

        return executeApiCall<List<GenreResponse>>(localizedEndpoint).also { result ->
            when (result) {
                is ApiResult.Success ->
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Loaded ${result.data.size} movie genres from genres/movie")
                    }
                is ApiResult.Error ->
                    Log.e("SeerrApiService", "Error fetching movie genres for filters: ${result.exception.message}")
                is ApiResult.Loading -> Unit
            }
        }
    }

    /**
     * Full TV genre list from `genres/tv` for the browse filters drawer (matches the Seerr web app).
     * For the home-screen genre carousel with backdrop art, use [getTVGenreSlider].
     */
    suspend fun getTVGenresForFilters(context: Context): ApiResult<List<GenreResponse>> {
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val apiEndpoint = "genres/tv"
        val localizedEndpoint = appendDisplayLocale(apiEndpoint, locale)

        return executeApiCall<List<GenreResponse>>(localizedEndpoint).also { result ->
            when (result) {
                is ApiResult.Success ->
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Loaded ${result.data.size} TV genres from genres/tv")
                    }
                is ApiResult.Error ->
                    Log.e("SeerrApiService", "Error fetching TV genres for filters: ${result.exception.message}")
                is ApiResult.Loading -> Unit
            }
        }
    }

    /**
     * Fetches studios with logo images.
     * Fetches individual studio details and creates a paginated response.
     * 
     * @param reset Whether to reset the pagination state.
     * @param loadMore Whether to load the next page of studios.
     * @return A paginated list of studios with logo images.
     */
    suspend fun getStudios(reset: Boolean = false, loadMore: Boolean = false): ApiResult<List<StudioResponse>> {
        val endpoint = "studios"
        
        if (reset) {
            resetPaginationState(endpoint)
        }
        
        if (!loadMore) {
            getOrCreatePaginationState(endpoint).currentPage = 1
        }
        
        val pageState = getOrCreatePaginationState(endpoint)
        val pageSize = 6 // Display 6 items per page as per requirements
        
        // Calculate which IDs to fetch for this page
        val startIndex = (pageState.currentPage - 1) * pageSize
        if (startIndex >= studioIds.size) {
            return ApiResult.Success(emptyList(), PaginationInfo(
                currentPage = pageState.currentPage,
                totalPages = (studioIds.size + pageSize - 1) / pageSize, // Ceiling division
                totalResults = studioIds.size,
                hasMorePages = false
            ))
        }
        
        val endIndex = min(startIndex + pageSize, studioIds.size)
        val pageIds = studioIds.subList(startIndex, endIndex)
        
        // Fetch the page's studio details (using cache when available), in parallel; they used
        // to load one after another. awaitAll keeps the page order; failures are skipped.
        val pageStudios = coroutineScope {
            pageIds.map { id ->
                async {
                    cachedStudios[id] ?: when (val result = getStudioDetails(id)) {
                        is ApiResult.Success -> result.data.also { cachedStudios[id] = it }
                        is ApiResult.Error -> {
                            Log.e("SeerrApiService", "Failed to fetch studio with ID $id: ${result.exception.message}")
                            null
                        }
                        is ApiResult.Loading -> null
                    }
                }
            }.awaitAll().filterNotNull()
        }
        
        // Update pagination state
        val totalPages = (studioIds.size + pageSize - 1) / pageSize // Ceiling division
        pageState.totalPages = totalPages
        pageState.totalResults = studioIds.size
        pageState.hasMorePages = pageState.currentPage < totalPages
        
        if (pageState.hasMorePages) {
            pageState.currentPage++
        }
        
        return ApiResult.Success(
            data = pageStudios,
            paginationInfo = pageState.toImmutable()
        )
    }

    /**
     * Fetches details for a specific studio.
     * @param studioId The ID of the studio to fetch.
     * @return Details for the requested studio.
     */
    suspend fun getStudioDetails(studioId: Int): ApiResult<StudioResponse> {
        val endpoint = "studio/$studioId"
        return executeApiCall(endpoint)
    }

    /**
     * Fetches networks with logo images.
     * Fetches individual network details and creates a paginated response.
     * 
     * @param reset Whether to reset the pagination state.
     * @param loadMore Whether to load the next page of networks.
     * @return A paginated list of networks with logo images.
     */
    suspend fun getNetworks(reset: Boolean = false, loadMore: Boolean = false): ApiResult<List<NetworkResponse>> {
        val endpoint = "networks"
        
        if (reset) {
            resetPaginationState(endpoint)
        }
        
        if (!loadMore) {
            getOrCreatePaginationState(endpoint).currentPage = 1
        }
        
        val pageState = getOrCreatePaginationState(endpoint)
        val pageSize = 6 // Display 6 items per page as per requirements
        
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Fetching networks, page ${pageState.currentPage}")
        }
        
        // Calculate which IDs to fetch for this page
        val startIndex = (pageState.currentPage - 1) * pageSize
        if (startIndex >= networkIds.size) {
            return ApiResult.Success(emptyList(), PaginationInfo(
                currentPage = pageState.currentPage,
                totalPages = (networkIds.size + pageSize - 1) / pageSize, // Ceiling division
                totalResults = networkIds.size,
                hasMorePages = false
            ))
        }
        
        val endIndex = min(startIndex + pageSize, networkIds.size)
        val pageIds = networkIds.subList(startIndex, endIndex)
        
        // Fetch the page's network details (using cache when available), in parallel; they used
        // to load one after another. awaitAll keeps the page order; failures are skipped.
        val pageNetworks = coroutineScope {
            pageIds.map { id ->
                async {
                    cachedNetworks[id] ?: when (val result = getNetworkDetails(id)) {
                        is ApiResult.Success -> result.data.also { cachedNetworks[id] = it }
                        is ApiResult.Error -> {
                            Log.e("SeerrApiService", "Failed to fetch network with ID $id: ${result.exception.message}")
                            null
                        }
                        is ApiResult.Loading -> null
                    }
                }
            }.awaitAll().filterNotNull()
        }
        
        // Update pagination state
        val totalPages = (networkIds.size + pageSize - 1) / pageSize // Ceiling division
        pageState.totalPages = totalPages
        pageState.totalResults = networkIds.size
        pageState.hasMorePages = pageState.currentPage < totalPages
        
        // Only increment the page counter after a successful API call with results
        if (pageState.hasMorePages && pageNetworks.isNotEmpty()) {
            if (BuildConfig.DEBUG) {
                Log.d("SeerrApiService", "Successfully loaded network page ${pageState.currentPage}, incrementing to next page")
            }
            pageState.currentPage++
        } else {
            if (BuildConfig.DEBUG) {
                Log.d("SeerrApiService", "Not incrementing network page: hasMore=${pageState.hasMorePages}, results=${pageNetworks.size}")
            }
        }
        
        return ApiResult.Success(
            data = pageNetworks,
            paginationInfo = pageState.toImmutable()
        )
    }

    /**
     * Fetches details for a specific network.
     * @param networkId The ID of the network to fetch.
     * @return Details for the requested network.
     */
    suspend fun getNetworkDetails(networkId: Int): ApiResult<NetworkResponse> {
        val endpoint = "network/$networkId"
        return executeApiCall(endpoint)
    }

    /**
     * Discovers movies by genre.
     * @param genreId The ID of the genre to search for.
     * @param loadMore Whether to load the next page of results.
     * @return A list of movies matching the specified genre.
     */
    suspend fun discoverMoviesByGenre(genreId: String, loadMore: Boolean = false): ApiResult<Discover> {
        if (!loadMore) {
            resetPaginationState("movie_genre")
        }
        val state = getOrCreatePaginationState("movie_genre")
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        // Build the endpoint string with parameters
        val endpoint = "discover/movies"
        val pageEndpoint = "$endpoint?genre=$genreId&page=${state.currentPage}"
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "🔄 Fetching movies for genre $genreId, page ${state.currentPage}")
        }
        return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
            is ApiResult.Success -> {
                // Update pagination info
                state.totalPages = result.data.totalPages
                state.totalResults = result.data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                
                // Only increment the page counter after a successful API call with results
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "✅ Successfully loaded page ${state.currentPage}, incrementing to next page")
                    }
                    state.currentPage++  // Increment by 1
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "⚠️ Not incrementing page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                    }
                }
                
                ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    /**
     * Discovers TV series by genre.
     * @param genreId The ID of the genre to search for.
     * @param loadMore Whether to load the next page of results.
     * @return A list of TV series matching the specified genre.
     */
    suspend fun discoverTVByGenre(genreId: String, loadMore: Boolean = false): ApiResult<Discover> {
        if (!loadMore) {
            resetPaginationState("tv_genre")
        }
        val state = getOrCreatePaginationState("tv_genre")
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        // Build the endpoint string with parameters
        val endpoint = "discover/tv"
        val pageEndpoint = "$endpoint?genre=$genreId&page=${state.currentPage}"
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Fetching TV shows for genre $genreId, page ${state.currentPage}")
        }
        return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
            is ApiResult.Success -> {
                // Update pagination info
                state.totalPages = result.data.totalPages
                state.totalResults = result.data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                
                // Only increment the page counter after a successful API call with results
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Successfully loaded TV genre page ${state.currentPage}, incrementing to next page")
                    }
                    state.currentPage++
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Not incrementing TV genre page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                    }
                }
                
                ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    /**
     * Discovers movies by studio.
     * @param studioId The ID of the studio to search for.
     * @param loadMore Whether to load the next page of results.
     * @return A list of movies from the specified studio.
     */
    suspend fun discoverMoviesByStudio(studioId: String, loadMore: Boolean = false): ApiResult<Discover> {
        if (!loadMore) {
            resetPaginationState("studio")
        }
        val state = getOrCreatePaginationState("studio")
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        // Build the endpoint string with parameters
        val endpoint = "discover/movies/studio/$studioId"
        val pageEndpoint = "$endpoint?page=${state.currentPage}"
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Fetching movies for studio $studioId, page ${state.currentPage}")
        }
        return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
            is ApiResult.Success -> {
                // Update pagination info
                state.totalPages = result.data.totalPages
                state.totalResults = result.data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                
                // Only increment the page counter after a successful API call with results
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Successfully loaded studio page ${state.currentPage}, incrementing to next page")
                    }
                    state.currentPage++
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Not incrementing studio page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                    }
                }
                
                ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    /**
     * Discovers TV series by network.
     * @param networkId The ID of the network to search for.
     * @param loadMore Whether to load the next page of results.
     * @return A list of TV series from the specified network.
     */
    suspend fun discoverTVByNetwork(networkId: String, loadMore: Boolean = false): ApiResult<Discover> {
        if (!loadMore) {
            resetPaginationState("network")
        }
        val state = getOrCreatePaginationState("network")
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        // Build the endpoint string with parameters
        val endpoint = "discover/tv/network/$networkId"
        val pageEndpoint = "$endpoint?page=${state.currentPage}"
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Fetching TV shows for network $networkId, page ${state.currentPage}")
        }
        return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
            is ApiResult.Success -> {
                // Update pagination info
                state.totalPages = result.data.totalPages
                state.totalResults = result.data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                
                // Only increment the page counter after a successful API call with results
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Successfully loaded network page ${state.currentPage}, incrementing to next page")
                    }
                    state.currentPage++
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d("SeerrApiService", "Not incrementing network page: hasMore=${state.hasMorePages}, results=${result.data.results.size}")
                    }
                }
                
                ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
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
        val hideBlacklisted: Boolean? = null
    )

    @Serializable
    private data class OverseerrPlexSettingsResponse(
        val name: String? = null,
        val ip: String? = null,
        val port: Int? = null,
        val useSsl: Boolean? = null,
        val libraries: List<JsonElement>? = null,
        val machineId: String? = null
    )

    suspend fun detectMediaServerType(): MediaServerType = withContext(Dispatchers.IO) {
        Log.d("SeerrApiService", "Detecting media server type for server type: $serverType")
        
        when (serverType) {
            ServerType.JELLYSEERR -> {
                Log.d("SeerrApiService", "Jellyseerr detected, checking /settings/public...")
                when (val result = getPublicSettings()) {
                    is ApiResult.Success -> {
                        val type = when (result.data.mediaServerType) {
                            1 -> {
                                Log.d("SeerrApiService", "Media server type 1 detected → PLEX")
                                MediaServerType.PLEX
                            }
                            2 -> {
                                Log.d("SeerrApiService", "Media server type 2 detected → JELLYFIN")
                                MediaServerType.JELLYFIN
                            }
                            3 -> {
                                Log.d("SeerrApiService", "Media server type 3 detected → EMBY")
                                MediaServerType.EMBY
                            }
                            else -> {
                                Log.d("SeerrApiService", "Unknown media server type: ${result.data.mediaServerType} → NOT_CONFIGURED")
                                MediaServerType.NOT_CONFIGURED
                            }
                        }
                        mediaServerType = type
                        SharedPreferencesUtil.saveMediaServerType(context, type)
                        Log.d("SeerrApiService", "Final detected media server type: $type")
                        type
                    }
                    is ApiResult.Error -> {
                        Log.e("SeerrApiService", "Failed to get /settings/public: ${result.exception.message}")
                        mediaServerType = MediaServerType.NOT_CONFIGURED
                        SharedPreferencesUtil.saveMediaServerType(context, MediaServerType.NOT_CONFIGURED)
                        MediaServerType.NOT_CONFIGURED
                    }
                    is ApiResult.Loading -> {
                        mediaServerType = MediaServerType.NOT_CONFIGURED
                        SharedPreferencesUtil.saveMediaServerType(context, MediaServerType.NOT_CONFIGURED)
                        MediaServerType.NOT_CONFIGURED
                    }
                }
            }
            ServerType.SEERR -> {
                Log.d("SeerrApiService", "Seerr detected, checking /settings/public...")
                when (val result = getPublicSettings()) {
                    is ApiResult.Success -> {
                        val type = when (result.data.mediaServerType) {
                            1 -> {
                                Log.d("SeerrApiService", "Media server type 1 detected → PLEX")
                                MediaServerType.PLEX
                            }
                            2 -> {
                                Log.d("SeerrApiService", "Media server type 2 detected → JELLYFIN")
                                MediaServerType.JELLYFIN
                            }
                            3 -> {
                                Log.d("SeerrApiService", "Media server type 3 detected → EMBY")
                                MediaServerType.EMBY
                            }
                            else -> {
                                Log.d("SeerrApiService", "Unknown media server type: ${result.data.mediaServerType} → NOT_CONFIGURED")
                                MediaServerType.NOT_CONFIGURED
                            }
                        }
                        mediaServerType = type
                        SharedPreferencesUtil.saveMediaServerType(context, type)
                        Log.d("SeerrApiService", "Final detected media server type: $type")
                        type
                    }
                    is ApiResult.Error -> {
                        Log.e("SeerrApiService", "Failed to get /settings/public: ${result.exception.message}")
                        mediaServerType = MediaServerType.NOT_CONFIGURED
                        SharedPreferencesUtil.saveMediaServerType(context, MediaServerType.NOT_CONFIGURED)
                        MediaServerType.NOT_CONFIGURED
                    }
                    is ApiResult.Loading -> {
                        mediaServerType = MediaServerType.NOT_CONFIGURED
                        SharedPreferencesUtil.saveMediaServerType(context, MediaServerType.NOT_CONFIGURED)
                        MediaServerType.NOT_CONFIGURED
                    }
                }
            }
            ServerType.OVERSEERR -> {
                Log.d("SeerrApiService", "Overseerr detected, checking /settings/plex...")
                when (val result = executeApiCall<OverseerrPlexSettingsResponse>("settings/plex")) {
                    is ApiResult.Success -> {
                        // Check if Plex is configured by looking for required fields
                        val isPlexConfigured = !result.data.name.isNullOrBlank() && 
                                             !result.data.ip.isNullOrBlank() && 
                                             result.data.port != null && 
                                             !result.data.machineId.isNullOrBlank()
                        
                        val type = if (isPlexConfigured) {
                            MediaServerType.PLEX
                        } else {
                            MediaServerType.NOT_CONFIGURED
                        }
                        
                        mediaServerType = type
                        SharedPreferencesUtil.saveMediaServerType(context, type)
                        Log.d("SeerrApiService", "Detected media server type: $type (Plex configured: $isPlexConfigured)")
                        type
                    }
                    is ApiResult.Error -> {
                        Log.d("SeerrApiService", "Non-200 response from /settings/plex (${result.statusCode}): ${result.exception.message} - treating as Plex not configured")
                        mediaServerType = MediaServerType.NOT_CONFIGURED
                        SharedPreferencesUtil.saveMediaServerType(context, MediaServerType.NOT_CONFIGURED)
                        MediaServerType.NOT_CONFIGURED
                    }
                    is ApiResult.Loading -> {
                        mediaServerType = MediaServerType.NOT_CONFIGURED
                        SharedPreferencesUtil.saveMediaServerType(context, MediaServerType.NOT_CONFIGURED)
                        MediaServerType.NOT_CONFIGURED
                    }
                }
            }
            else -> {
                Log.w("SeerrApiService", "Unknown server type: $serverType, defaulting to NOT_CONFIGURED")
                mediaServerType = MediaServerType.NOT_CONFIGURED
                SharedPreferencesUtil.saveMediaServerType(context, MediaServerType.NOT_CONFIGURED)
                MediaServerType.NOT_CONFIGURED
            }
        }
    }

    /**
     * Proactively check and refresh the authentication token if needed.
     * This is useful when the app resumes after being idle for a long time.
     * @return ApiResult indicating whether the token is valid or was refreshed
     */
    suspend fun checkAndRefreshTokenIfNeeded(): ApiResult<Unit> = withContext(Dispatchers.IO) {
        if (!isSessionBasedAuth(config.getAuthType())) {
            // API key auth doesn't need token refresh
            return@withContext ApiResult.Success(Unit)
        }

        try {
            // If we don't have a token, try to login
            if (currentAuthToken == null) {
                Log.d("SeerrApiService", "No auth token found, attempting login...")
                return@withContext loginAndRefreshUser()
            }

            // Check if token is expired or about to expire
            val now = Instant.now()
            if (now.isAfter(currentAuthToken!!.expiresAt)) {
                Log.d("SeerrApiService", "Auth token has expired, refreshing...")
                currentAuthToken = null
                return@withContext loginAndRefreshUser()
            } else if (now.isAfter(currentAuthToken!!.expiresAt.minus(1, ChronoUnit.HOURS))) {
                Log.d("SeerrApiService", "Auth token is about to expire, refreshing...")
                currentAuthToken = null
                return@withContext loginAndRefreshUser()
            }

            // Test the current token to make sure it's still valid
            Log.d("SeerrApiService", "Testing current auth token...")
            when (val testResult = executeApiCall<ca.devmesh.seerrtv.model.User>("auth/me")) {
                is ApiResult.Success -> {
                    Log.d("SeerrApiService", "Current auth token is valid")
                    persistAuthenticatedUser(testResult.data)
                    ApiResult.Success(Unit)
                }
                is ApiResult.Error -> {
                    Log.d("SeerrApiService", "Current auth token is invalid, refreshing...")
                    currentAuthToken = null
                    loginAndRefreshUser()
                }
                is ApiResult.Loading -> {
                    Log.e("SeerrApiService", "Unexpected loading state during token validation")
                    ApiResult.Error(Exception("Unexpected loading state"))
                }
            }
        } catch (e: Exception) {
            Log.e("SeerrApiService", "Error checking/refreshing token", e)
            ApiResult.Error(e)
        }
    }

    /**
     * [login] intentionally stores only the session cookie — user info is normally fetched by the
     * splash-time [testAuthentication]. When a login happens from the resume-time token check
     * instead (e.g. after the process was killed while the user watched a trailer in the external
     * YouTube app, and Android restored the UI straight to the details screen), that splash path
     * never runs — so fetch auth/me here or the in-memory user would keep the seeded/stale value
     * until the next full launch.
     */
    private suspend fun loginAndRefreshUser(): ApiResult<Unit> {
        val result = login()
        if (result is ApiResult.Success) {
            when (val user = executeApiCall<ca.devmesh.seerrtv.model.User>("auth/me")) {
                is ApiResult.Success -> {
                    persistAuthenticatedUser(user.data)
                    refreshContentVisibilitySettings()
                }
                else -> { /* keep the seeded/last-known user info */ }
            }
        }
        return result
    }

    /**
     * Lookup TV series in Sonarr by TMDB ID
     * Used when mediaDetails doesn't have a tvdbId and we need to find the correct match
     */
    suspend fun lookupSonarrSeries(tmdbId: Int): ApiResult<List<SonarrLookupResult>> {
        return executeApiCall("service/sonarr/lookup/$tmdbId")
    }

    /**
     * Browse media with filters and sorting
     * Maps MediaFilters and SortOption to Jellyseerr/TMDB discover endpoint parameters
     */
    suspend fun browseMedia(
        mediaType: MediaType,
        filters: BrowseModels.MediaFilters,
        sort: BrowseModels.SortOption,
        loadMore: Boolean = false
    ): ApiResult<Discover> {
        if (!loadMore) {
            val cacheKey = "browse_${mediaType.name.lowercase()}_${filters.hashCode()}_${sort.hashCode()}"
            resetPaginationState(cacheKey)
        }

        val state = getOrCreatePaginationState("browse_${mediaType.name.lowercase()}_${filters.hashCode()}_${sort.hashCode()}")

        // Build the base endpoint
        val baseEndpoint = when (mediaType) {
            MediaType.MOVIE -> "discover/movies"
            MediaType.TV -> "discover/tv"
        }
        
        // Build query parameters
        val params = mutableListOf<String>()
        
        // Add page parameter
        params.add("page=${state.currentPage}")

        // NOTE: no `language=<discovery locale>` here, deliberately.
        //
        // `discover/movies` and `discover/tv` are the two discover routes where the server treats
        // `language` as the ORIGINAL-LANGUAGE FILTER, not the display locale:
        //     language: req.locale ?? query.language,   // display — account setting wins
        //     originalLanguage: query.language,         // -> TMDB with_original_language
        // Display locale on these two routes comes from the user's Seerr account setting and cannot
        // be overridden per-request. Sending the discovery locale here silently filtered results to
        // titles whose ORIGINAL language matched (e.g. a German user saw only German-original
        // titles) and collided with the filter below.
        //
        // Every other discover route uses the opposite precedence
        // (`req.query.language ?? req.locale`), so `language=<locale>` remains correct there —
        // do not "fix" those call sites to match this one.

        // NOTE: no `query=` here either. The server's OpenAPI validation rejects `query` as an
        // unknown parameter on `discover/movies|tv`, failing the whole request — this is what
        // emptied the Movies/Series browse grids after a main-menu search left a stale query in
        // the shared view model. Text search is the `search` endpoint's job (the browse screens'
        // search box already routes typed queries through debouncedSearch -> search).

        // Add date filters
        filters.releaseFrom?.let { params.add("${if (mediaType == MediaType.MOVIE) "primaryReleaseDateGte" else "firstAirDateGte"}=$it") }
        filters.releaseTo?.let { params.add("${if (mediaType == MediaType.MOVIE) "primaryReleaseDateLte" else "firstAirDateLte"}=$it") }
        
        // Add genre filters (using comma for multiple genres, URL encoded)
    if (filters.genres.isNotEmpty()) {
        val genreValue = filters.genres.joinToString(",")
        params.add("genre=${genreValue.encodeForOverseerr()}")
    }
    
    // Add keyword filters (using comma for multiple keywords, URL encoded)
    // Note: Jellyseerr uses 'keywords' not 'with_keywords' (TMDB uses with_keywords)
    if (filters.keywords.isNotEmpty()) {
        val keywordValue = filters.keywords.joinToString(",")
        params.add("keywords=${keywordValue.encodeForOverseerr()}")
    }
    if (filters.excludeKeywords.isNotEmpty()) {
        val excludeValue = filters.excludeKeywords.joinToString(",")
        params.add("excludeKeywords=${excludeValue.encodeForOverseerr()}")
    }
    
    // Add original language filter — bare ISO 639-1 code, e.g. `language=ja`.
    // The server passes this straight through as TMDB's with_original_language.
    // (The previous `server|` prefix was not a Seerr convention: `server` is a sentinel in the
    // Seerr web UI's language dropdown meaning "use account default", which a frontend bug lets
    // leak into the query string. The API has no such token and forwards it to TMDB verbatim,
    // which matches nothing.)
    filters.originalLanguage?.let {
        params.add("language=${it.encodeForOverseerr()}")
    }
    
    // Add content rating filters (certification)
    if (filters.contentRatings.isNotEmpty()) {
        // Always specify certification country, defaulting to US if not set
        val regionParam = filters.region ?: "US"
        params.add("certificationCountry=$regionParam")
        val certificationValue = filters.contentRatings.joinToString("|")
        params.add("certification=${certificationValue.encodeForOverseerr()}")
        params.add("certificationMode=exact")
    }
    
    // Add runtime filters
    filters.runtimeMin?.let { params.add("withRuntimeGte=$it") }
    filters.runtimeMax?.let { params.add("withRuntimeLte=$it") }
    
    // Add user score filters
    filters.userScoreMin?.let { params.add("voteAverageGte=$it") }
    filters.userScoreMax?.let { params.add("voteAverageLte=$it") }
    
    // Add vote count filters
    filters.voteCountMin?.let { params.add("voteCountGte=$it") }
    filters.voteCountMax?.let { params.add("voteCountLte=$it") }
    
    // Add studio/network filters
    if (mediaType == MediaType.MOVIE && filters.studio != null) {
        // Jellyseerr uses 'studio' parameter (singular) - only one studio allowed
        params.add("studio=${filters.studio}")
    } else if (mediaType == MediaType.TV && filters.networks.isNotEmpty()) {
        params.add("with_networks=${filters.networks.joinToString("|")}")
    }
    
    // Add watch provider filters
    if (filters.watchProviders.isNotEmpty()) {
        val providerValue = filters.watchProviders.joinToString("|")
        params.add("watchProviders=${providerValue.encodeForOverseerr()}")
        // Use watchRegion if set, otherwise default to US
        val regionValue = filters.watchRegion ?: "US"
        params.add("watchRegion=$regionValue")
    }
    
    // Add sort parameter
    // Note: Jellyseerr uses 'sortBy' (camelCase), TMDB uses 'sort_by' (snake_case)
    params.add("sortBy=${sort.apiParameter}")
        
        // Build final endpoint
        val endpoint = if (params.isNotEmpty()) {
            "$baseEndpoint?${params.joinToString("&")}"
        } else {
            baseEndpoint
        }
        
        if (BuildConfig.DEBUG) {
            Log.d("SeerrApiService", "Browse query: $endpoint")
        }
        
        return when (val result = executeApiCall<Discover>(endpoint)) {
            is ApiResult.Success -> {
                val data = result.data
                
                // Update pagination state
                state.totalPages = data.totalPages
                state.totalResults = data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                
                // Only increment the page counter after a successful API call with results
                if (state.hasMorePages && data.results.isNotEmpty()) {
                    state.currentPage++
                }
                
                if (BuildConfig.DEBUG) {
                    Log.d("SeerrApiService", "Browse results: page ${state.currentPage}/${state.totalPages}, " +
                        "results=${data.results.size}, hasMore=${state.hasMorePages}")
                }
                
                ApiResult.Success(data.withVisibleResults(), state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    /**
     * Get available regions for watch providers.
     */
    suspend fun getRegions(): ApiResult<List<Region>> {
        return executeApiCall<List<Region>>("watchproviders/regions").mapData { regions ->
            regions.sortedBy { it.english_name }
        }
    }

    /**
     * Get available watch providers for a specific media type and region.
     */
    suspend fun getWatchProviders(mediaType: MediaType, region: String): ApiResult<List<Provider>> {
        val endpoint = when (mediaType) {
            MediaType.MOVIE -> "watchproviders/movies?watchRegion=$region"
            MediaType.TV -> "watchproviders/tv?watchRegion=$region"
        }
        return executeApiCall<List<Provider>>(endpoint)
    }

    /**
     * Languages supported by TMDB, fetched from the Seerr API (`GET /api/v1/languages`),
     * sorted by English name. Mirrors [getRegions]; the caller treats a failure as an empty list.
     */
    suspend fun getLanguages(): ApiResult<List<ca.devmesh.seerrtv.model.FilterLanguage>> {
        return executeApiCall<List<ca.devmesh.seerrtv.model.FilterLanguage>>("languages").mapData { languages ->
            languages.sortedBy { it.english_name }
        }
    }

    /**
     * Get content ratings.
     * Returns a static list of standard certifications.
     */
    fun getContentRatings(): List<ContentRating> {
        return listOf(
            ContentRating("G", "General Audiences", 1),
            ContentRating("PG", "Parental Guidance Suggested", 2),
            ContentRating("PG-13", "Parents Strongly Cautioned", 3),
            ContentRating("R", "Restricted", 4),
            ContentRating("NC-17", "Adults Only", 5),
            ContentRating("TV-Y", "All Children", 1),
            ContentRating("TV-Y7", "Directed to Older Children", 2),
            ContentRating("TV-G", "General Audience", 3),
            ContentRating("TV-PG", "Parental Guidance Suggested", 4),
            ContentRating("TV-14", "Parents Strongly Cautioned", 5),
            ContentRating("TV-MA", "Mature Audience Only", 6)
        )
    }

    /**
     * Search for keywords.
     * Uses the specific keyword search endpoint if available, or falls back to general search.
     * Note: Jellyseerr/Overseerr usually proxies TMDB, so we try to hit a keyword search endpoint.
     * If that fails, we might need to adjust.
     */
    suspend fun searchKeywords(query: String): ApiResult<List<Keyword>> {
        if (query.isBlank()) return ApiResult.Success(emptyList())
        
        // Try the standard TMDB-like endpoint which Overseerr often exposes
        // If this 404s, we might need to check if there's another way.
        // Based on research, Overseerr proxies TMDB search.
        val encodedQuery = query.encodeForOverseerr()
        return executeApiCall<PaginatedResponse<Keyword>>("search/keyword?query=$encodedQuery").mapData { it.results }
    }

    /** Single keyword by TMDB id — used to label selected keyword filters that aren't in the current search results. */
    suspend fun getKeyword(keywordId: Int): ApiResult<Keyword> =
        executeApiCall<Keyword>("keyword/$keywordId")

    /**
     * Search for studios/companies.
     * Uses the company search endpoint to find studios by name.
     */
    suspend fun searchStudios(query: String): ApiResult<List<CompanySearchResult>> {
        if (query.isBlank()) return ApiResult.Success(emptyList())
        
        val encodedQuery = query.encodeForOverseerr()
        return executeApiCall<PaginatedResponse<CompanySearchResult>>("search/company?query=$encodedQuery").mapData { it.results }
    }

    @Serializable
    data class PaginatedResponse<T>(
        val page: Int,
        val results: List<T>,
        @SerialName("total_pages") val totalPages: Int,
        @SerialName("total_results") val totalResults: Int
    )

    /**
     * Raw JSON model for a single slider entry from GET /api/v1/settings/discover.
     * Maps 1:1 to the server's DiscoverSlider entity.
     */
    @Serializable
    data class DiscoverSliderDto(
        val id: Int,
        val type: Int,
        val order: Int,
        val isBuiltIn: Boolean,
        val enabled: Boolean,
        val title: String? = null,
        val data: String? = null
    )

    /**
     * Fetches the full list of discover sliders configured on the server,
     * including both built-in sliders and any custom sliders the user has added
     * via the Seerr web UI.
     *
     * Endpoint: GET /api/v1/settings/discover
     */
    suspend fun getDiscoverSliders(): ApiResult<List<ca.devmesh.seerrtv.viewmodel.DiscoverSlider>> {
        return when (val result = executeApiCall<List<DiscoverSliderDto>>("settings/discover")) {
            is ApiResult.Success -> ApiResult.Success(
                result.data.mapNotNull { dto ->
                    val type = ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.fromValue(dto.type)
                        ?: return@mapNotNull null
                    ca.devmesh.seerrtv.viewmodel.DiscoverSlider(
                        id = dto.id,
                        type = type,
                        order = dto.order,
                        isBuiltIn = dto.isBuiltIn,
                        enabled = dto.enabled,
                        title = dto.title,
                        data = dto.data
                    )
                }
            )
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

    /**
     * Fetches media items for a custom discover slider row on the home screen.
     * Each slider gets its own pagination state keyed by "custom_slider_{id}" so
     * multiple custom sliders of the same type don't share page counters.
     *
     * @param slider The custom slider to fetch content for
     * @param reset When true, resets pagination to page 1
     * @param loadMore When true, fetches the next page
     */
    suspend fun getCustomSliderMedia(
        slider: ca.devmesh.seerrtv.viewmodel.DiscoverSlider,
        reset: Boolean = false,
        loadMore: Boolean = false
    ): ApiResult<Discover> {
        val paginationKey = "custom_slider_${slider.id}"
        if (reset || !loadMore) resetPaginationState(paginationKey)
        val state = getOrCreatePaginationState(paginationKey)
        val locale = SharedPreferencesUtil.getDiscoveryLanguage(context)
        val dataId = slider.data ?: return ApiResult.Error(Exception("Custom slider has no data ID"))

        val baseEndpoint = when (slider.type) {
            ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_MOVIE_KEYWORD ->
                "discover/movies?keywords=$dataId"
            ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_TV_KEYWORD ->
                "discover/tv?keywords=$dataId"
            ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_MOVIE_GENRE ->
                "discover/movies?genre=$dataId"
            ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_TV_GENRE ->
                "discover/tv?genre=$dataId"
            ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_STUDIO ->
                "discover/movies/studio/$dataId"
            ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_NETWORK ->
                "discover/tv/network/$dataId"
            ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_MOVIE_STREAMING_SERVICES ->
                streamingServicesEndpoint("discover/movies", dataId)
            ca.devmesh.seerrtv.viewmodel.DiscoverSliderType.TMDB_TV_STREAMING_SERVICES ->
                streamingServicesEndpoint("discover/tv", dataId)
            else -> return ApiResult.Error(Exception("Unsupported custom slider type: ${slider.type}"))
        }

        val pageEndpoint = if (baseEndpoint.contains("?")) {
            "$baseEndpoint&page=${state.currentPage}"
        } else {
            "$baseEndpoint?page=${state.currentPage}"
        }
        val localizedEndpoint = appendDisplayLocale(pageEndpoint, locale)

        return when (val result = executeApiCall<Discover>(localizedEndpoint)) {
            is ApiResult.Success -> {
                state.totalPages = result.data.totalPages
                state.totalResults = result.data.totalResults
                state.hasMorePages = state.currentPage < state.totalPages
                if (state.hasMorePages && result.data.results.isNotEmpty()) {
                    state.currentPage++
                }
                ApiResult.Success(result.data.withVisibleResults(), state.toImmutable())
            }
            is ApiResult.Error -> result
            is ApiResult.Loading -> result
        }
    }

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