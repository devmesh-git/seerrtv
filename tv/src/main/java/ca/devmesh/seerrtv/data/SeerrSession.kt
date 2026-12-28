package ca.devmesh.seerrtv.data

import android.util.Log
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.data.SeerrApiService.AuthRequest
import ca.devmesh.seerrtv.data.SeerrApiService.AuthToken
import ca.devmesh.seerrtv.data.SeerrApiService.Companion.COOKIE_CONNECT_SID
import ca.devmesh.seerrtv.data.SeerrApiService.Companion.COOKIE_CSRF
import ca.devmesh.seerrtv.data.SeerrApiService.Companion.COOKIE_XSRF
import ca.devmesh.seerrtv.data.SeerrApiService.EmbyAuthRequest
import ca.devmesh.seerrtv.data.SeerrApiService.JellyfinAuthRequest
import ca.devmesh.seerrtv.data.SeerrApiService.JellyfinLoginRequest
import ca.devmesh.seerrtv.data.SeerrApiService.UserInfo
import ca.devmesh.seerrtv.model.AuthType
import ca.devmesh.seerrtv.util.DiagnosticsLog
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.takeFrom
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.ktor.client.request.request
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess

// Sign-in and session state for SeerrApiService: Seerr session/CSRF cookies, the per-auth-type
// login flows, resume-time token checks, and persisting the signed-in user. Token renewal on a
// failed request lives in SessionRefresher.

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

internal fun HttpMethod.isUnsafe(): Boolean = when (this) {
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
internal fun SeerrApiService.mergeCookiesFromSeerrResponse(response: HttpResponse) {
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

internal fun SeerrApiService.buildSessionCookieHeader(token: AuthToken): String {
    val parts = mutableListOf<String>()
    parts.add("$COOKIE_CONNECT_SID=${token.connectSid}")
    token.csrfCookieValue?.let { v -> parts.add("$COOKIE_CSRF=$v") }
    return parts.joinToString("; ")
}

/** Rebuilds [UserInfo] from the values [persistAuthenticatedUser] saved; null when none saved. */
internal fun SeerrApiService.restoreSavedUserInfo(): UserInfo? {
    val id = SharedPreferencesUtil.getSavedUserId(context) ?: return null
    val permissions = SharedPreferencesUtil.getSavedUserPermissions(context, id) ?: return null
    return UserInfo(
        id = id,
        displayName = SharedPreferencesUtil.getUserDisplayName(context).orEmpty(),
        permissions = permissions,
        remoteAvatarUrl = SharedPreferencesUtil.getRemoteAvatarUrl(context)
    )
}

internal fun SeerrApiService.persistAuthenticatedUser(user: ca.devmesh.seerrtv.model.User) {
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
    _authenticatedUser.value = SeerrApiService.AuthenticatedUser(apiUrl, user.id)
}

/**
 * Check if the authentication type uses session-based authentication (cookies)
 */
internal fun SeerrApiService.isSessionBasedAuth(authType: AuthType): Boolean {
    return authType in listOf(AuthType.LocalUser, AuthType.Jellyfin, AuthType.Emby, AuthType.Plex)
}

/**
 * Check if the response indicates an authentication error
 */
internal fun SeerrApiService.isAuthenticationError(statusCode: Int, errorBody: String): Boolean {
    if (statusCode == 403 && errorBody.contains("invalid csrf token", ignoreCase = true)) {
        return false
    }
    // Status only: matching words like "login" in the body re-sent failed requests (a POST twice).
    // Seerr answers an expired session with 403, so both codes count.
    return statusCode == 401 || statusCode == 403
}

/**
 * POSTs to a sign-in endpoint. With CSRF protection on, the server rejects a POST that carries no
 * token, and a new session has none yet: a GET hands one out, then the POST is sent again with it.
 */
internal suspend fun HttpClient.postSignIn(apiUrl: String, endpoint: String, body: String): HttpResponse {
    suspend fun post(csrf: ParsedSeerrCookies?) = request {
        url { takeFrom("$apiUrl/$endpoint") }
        method = HttpMethod.Post
        headers.append("Content-Type", "application/json; charset=utf-8")
        if (csrf != null) {
            header("Cookie", "$COOKIE_CSRF=${csrf.csrfCookieValue}")
            header("X-XSRF-TOKEN", csrf.xsrfToken)
        }
        setBody(body)
    }

    val response = post(csrf = null)
    if (response.status != HttpStatusCode.Forbidden ||
        !response.bodyAsText().contains("invalid csrf token", ignoreCase = true)
    ) return response

    val csrf = parseSeerrCookiesFromSetCookieLines(get(apiUrl).headers.getAll(HttpHeaders.SetCookie))
    if (csrf.csrfCookieValue == null || csrf.xsrfToken == null) return response
    return post(csrf)
}

/** The CSRF cookie [postSignIn] sent. The server only sets it once, so the response omits it. */
internal fun HttpResponse.sentCsrfCookie(): String? =
    request.headers["Cookie"]?.substringAfter("$COOKIE_CSRF=", "")?.ifEmpty { null }

internal suspend fun SeerrApiService.login(): ApiResult<Unit> {
    Log.d("SeerrApiService", "🔄 Starting login process...")
    
    try {
        when (config.getAuthType()) {
            AuthType.LocalUser -> {
                Log.d("SeerrApiService", "🔐 Attempting local user login (username ${if (config.username.isNotBlank()) "present" else "missing"})")
                Log.d("SeerrApiService", "🔗 Auth endpoint: $apiUrl/auth/local")
                
                val authRequest = AuthRequest(config.username, config.password)
                Log.d("SeerrApiService", "📤 Sending auth request...")
                val authResponse = client.postSignIn(apiUrl, "auth/local", json.encodeToString(authRequest))
                Log.d("SeerrApiService", "📥 Auth response received, status: ${authResponse.status}")
                return handleAuthResponse(authResponse)
            }
            AuthType.Jellyfin -> {
                Log.d("SeerrApiService", "Attempting Jellyfin login (username ${if (config.username.isNotBlank()) "present" else "missing"})")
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
                
                val authResponse = client.postSignIn(apiUrl, "auth/jellyfin", json.encodeToString(jellyfinRequest))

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
                        
                        val retryResponse = client.postSignIn(apiUrl, "auth/jellyfin", json.encodeToString(loginRequest))
                        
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
                Log.d("SeerrApiService", "Attempting Emby login (username ${if (config.username.isNotBlank()) "present" else "missing"})")
                Log.d("SeerrApiService", "Auth endpoint: $apiUrl/auth/jellyfin")
                
                val embyRequest = EmbyAuthRequest(
                    username = config.username,
                    password = config.password
                )
                
                val authResponse = client.postSignIn(apiUrl, "auth/jellyfin", json.encodeToString(embyRequest))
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
                
                val authResponse = client.postSignIn(apiUrl, "auth/plex", json.encodeToString(mapOf("authToken" to config.plexAuthToken)))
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

private suspend fun SeerrApiService.handleAuthResponse(authResponse: HttpResponse): ApiResult<Unit> {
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
            Log.e("SeerrApiService", "❌ No connect.sid cookie in ${setCookieHeaders.size} Set-Cookie header(s): ${setCookieHeaders.map { it.substringBefore('=') }}")
            return ApiResult.Error(Exception("No session cookie received"))
        }

        Log.d("SeerrApiService", "✅ Found connect.sid cookie")
        Log.d("SeerrApiService", "🔑 Cookie value: ${sid.take(10)}...")

        apiKeyCsrfCookieValue = null
        apiKeyXsrfToken = null

        val expiryTime = Instant.now().plus(30, ChronoUnit.DAYS)
        currentAuthToken = AuthToken(
            connectSid = sid,
            csrfCookieValue = parsed.csrfCookieValue ?: authResponse.sentCsrfCookie(),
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

/**
 * Proactively check and refresh the authentication token if needed.
 * This is useful when the app resumes after being idle for a long time.
 * @return ApiResult indicating whether the token is valid or was refreshed
 */
suspend fun SeerrApiService.checkAndRefreshTokenIfNeeded(): ApiResult<Unit> = withContext(Dispatchers.IO) {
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
private suspend fun SeerrApiService.loginAndRefreshUser(): ApiResult<Unit> {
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
