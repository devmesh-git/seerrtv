package ca.devmesh.seerrtv.data

import android.util.Log
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.data.SeerrApiService.PlexAuthResponse
import ca.devmesh.seerrtv.data.SeerrApiService.PlexPinResponse
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpMethod
import kotlinx.serialization.json.JsonElement
import io.ktor.client.statement.bodyAsText
import kotlinx.serialization.json.jsonPrimitive

// Plex PIN sign-in flow (plex.tv), used by the config screen before a Plex login.
// Never log or surface what Plex sends back: it holds the account token, and the PIN id with the
// client id is enough to fetch it. Parse exceptions quote the reply, so those stay out too.

suspend fun SeerrApiService.requestPlexPin(clientId: String): ApiResult<PlexPinResponse> {
    val headers = mapOf(
        "X-Plex-Client-Identifier" to clientId,
        "X-Plex-Product" to "SeerrTV",
        "X-Plex-Version" to BuildConfig.VERSION_NAME,
        "X-Plex-Device" to "Android TV",
        "X-Plex-Platform" to "Android",
        "X-Plex-Platform-Version" to "15"
    )

    val requestBody = null

    Log.d("SeerrApiService", "Requesting Plex PIN")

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
                    Log.d("SeerrApiService", "Received Plex PIN")
                    ApiResult.Success(pinResponse)
                } else {
                    val error = "Failed to parse Plex PIN response. Missing required fields."
                    Log.e("SeerrApiService", error)
                    ApiResult.Error(Exception(error))
                }
            } catch (e: Exception) {
                val error = "Error parsing Plex PIN response: ${e.javaClass.simpleName}"
                Log.e("SeerrApiService", error)
                ApiResult.Error(Exception(error))
            }
        }
        is ApiResult.Error -> {
            Log.e("SeerrApiService", "Error getting Plex PIN", response.exception)
            response
        }
        is ApiResult.Loading -> response
    }
}

suspend fun SeerrApiService.checkPlexPinAuth(pinId: String, clientId: String): ApiResult<PlexAuthResponse> {
    val headers = mapOf(
        "X-Plex-Client-Identifier" to clientId,
        "X-Plex-Product" to "SeerrTV",
        "X-Plex-Version" to BuildConfig.VERSION_NAME,
        "X-Plex-Device" to "Android TV",
        "X-Plex-Platform" to "Android",
        "X-Plex-Platform-Version" to "15"
    )
    
    Log.d("SeerrApiService", "Checking Plex PIN auth status")

    return when (val response = executeApiCall<HttpResponse>(
        endpoint = "https://plex.tv/api/v2/pins/$pinId",
        method = HttpMethod.Get,
        raw = true,
        headers = headers
    )) {
        is ApiResult.Success -> {
            try {
                val responseText = response.data.bodyAsText()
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
                    val error = "Failed to parse Plex auth response. Missing required fields."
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
                val error = "Error parsing Plex auth response: ${e.javaClass.simpleName}"
                Log.e("SeerrApiService", error)
                ApiResult.Error(Exception(error))
            }
        }
        is ApiResult.Error -> {
            Log.e("SeerrApiService", "Error checking Plex PIN auth", response.exception)
            response
        }
        is ApiResult.Loading -> response
    }
}
