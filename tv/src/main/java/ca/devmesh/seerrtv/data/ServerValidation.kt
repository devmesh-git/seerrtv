package ca.devmesh.seerrtv.data

import android.util.Log
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.data.SeerrApiService.ApiValidationResult
import ca.devmesh.seerrtv.data.SeerrApiService.JellyfinTestRequest
import ca.devmesh.seerrtv.data.SeerrApiService.OverseerrApiResponse
import ca.devmesh.seerrtv.data.SeerrApiService.SeerrConfig
import ca.devmesh.seerrtv.data.SeerrApiService.ServerType
import ca.devmesh.seerrtv.model.MediaServerType
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import io.ktor.http.takeFrom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import io.ktor.client.request.request
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.time.Duration.Companion.milliseconds

// Server address validation, connection/authentication tests, and server/media-server type
// detection for SeerrApiService (used by the config screen and splash).

/**
 * Returns a copy of the config with hostname and protocol sanitized for API use.
 * Use this before validation and before updateConfig/save so we clean bad input
 * (pasted URLs, spaces, wrong protocol) instead of only failing.
 */
fun SeerrApiService.sanitizeConfigForApi(config: SeerrConfig): SeerrConfig {
    return config.copy(
        protocol = SharedPreferencesUtil.sanitizeProtocolForApi(config.protocol),
        hostname = SharedPreferencesUtil.sanitizeHostnameForApi(config.hostname, stripPort = false)
    )
}

/**
 * Validate a SeerrConfig's base URL before attempting to save or use it.
 * Validation is done on a sanitized copy (whitespace collapsed, protocol/path stripped)
 * so we accept fixable input; if still invalid after sanitization, returns an error message.
 *
 * @return null if valid, or a user-friendly error message if invalid.
 */
fun SeerrApiService.validateBaseUrl(config: SeerrConfig): String? {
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

suspend fun SeerrApiService.testBaseConnection(): ApiValidationResult = withContext(Dispatchers.IO) {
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
private suspend fun SeerrApiService.determineServerTypeFromEndpoints(): ServerType = withContext(Dispatchers.IO) {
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

suspend fun SeerrApiService.testAuthentication(): ApiValidationResult = withContext(Dispatchers.IO) {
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
                            Log.d("SeerrApiService", "DisplayName: ${if (currentUserInfoState?.displayName.isNullOrBlank()) "missing" else "present"}")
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

suspend fun SeerrApiService.validateApi(): ApiValidationResult = withContext(Dispatchers.IO) {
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

suspend fun SeerrApiService.testAuth(): ApiValidationResult = withContext(Dispatchers.IO) {
    Log.d("SeerrApiService", "Starting authentication test")
    return@withContext testAuthentication()
}

/**
 * Fetch the currently authenticated user from `/auth/me`.
 * This returns quota + request usage fields when the backend provides them.
 */
suspend fun SeerrApiService.getAuthenticatedUser(): ApiResult<ca.devmesh.seerrtv.model.User> {
    return executeApiCall("auth/me")
}

@Serializable
private data class OverseerrPlexSettingsResponse(
    val name: String? = null,
    val ip: String? = null,
    val port: Int? = null,
    val useSsl: Boolean? = null,
    val libraries: List<JsonElement>? = null,
    val machineId: String? = null
)

suspend fun SeerrApiService.detectMediaServerType(): MediaServerType = withContext(Dispatchers.IO) {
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
