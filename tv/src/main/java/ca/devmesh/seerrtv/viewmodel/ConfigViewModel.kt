package ca.devmesh.seerrtv.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.data.SeerrApiService
import ca.devmesh.seerrtv.data.SeerrApiService.ApiValidationResult
import ca.devmesh.seerrtv.data.SeerrApiService.SeerrConfig
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import ca.devmesh.seerrtv.data.checkPlexPinAuth
import ca.devmesh.seerrtv.data.loadRadarrConfiguration
import ca.devmesh.seerrtv.data.loadSonarrConfiguration
import ca.devmesh.seerrtv.data.requestPlexPin
import ca.devmesh.seerrtv.data.sanitizeConfigForApi
import ca.devmesh.seerrtv.data.testAuth
import ca.devmesh.seerrtv.data.testBaseConnection
import ca.devmesh.seerrtv.data.validateApi
import ca.devmesh.seerrtv.data.validateBaseUrl

@HiltViewModel
class ConfigViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    val apiService: SeerrApiService
) : ViewModel() {
    private var backupConfig: SeerrConfig? = null

    fun backupCurrentConfig() {
        Log.d("ConfigViewModel", "Backing up current configuration")
        backupConfig = apiService.getConfig()
    }

    suspend fun restoreBackupConfig(): Boolean {
        Log.d("ConfigViewModel", "Restoring backup configuration")
        return backupConfig?.let { config ->
            // First restore the config in SharedPreferences
            SharedPreferencesUtil.saveConfig(context, config, true)
            // Then update the API service with the backup config
            apiService.updateConfig(config)
            // Re-validate to ensure auth state is restored
            when (val result = apiService.validateApi()) {
                is ApiValidationResult.Success -> {
                    Log.d("ConfigViewModel", "Backup configuration restored and validated successfully")
                }
                is ApiValidationResult.Error -> {
                    Log.e("ConfigViewModel", "Failed to validate restored config: ${result.message}")
                }
                is ApiValidationResult.CloudflareRequired -> {
                    Log.e("ConfigViewModel", "Cloudflare required after restore: ${result.message}")
                }
            }
            true
        } ?: false
    }

    fun clearBackupConfig() {
        Log.d("ConfigViewModel", "Clearing backup configuration")
        backupConfig = null
    }

    suspend fun testBaseConnection(config: SeerrConfig): ApiValidationResult {
        // Clean bad input (spaces, pasted full URLs, wrong protocol) then validate
        val sanitized = apiService.sanitizeConfigForApi(config)
        apiService.validateBaseUrl(sanitized)?.let { errorMessage ->
            Log.e("ConfigViewModel", "Base URL validation failed: $errorMessage")
            return ApiValidationResult.Error(errorMessage)
        }
        apiService.updateConfig(sanitized)
        val result = apiService.testBaseConnection()
        return result
    }

    suspend fun validateAndSaveConfig(config: SeerrConfig, useBrowserValidation: Boolean = false): ApiValidationResult {
        Log.d("ConfigViewModel", "Validating and saving new configuration")
        val sanitized = apiService.sanitizeConfigForApi(config)
        apiService.validateBaseUrl(sanitized)?.let { errorMessage ->
            Log.e("ConfigViewModel", "Base URL validation failed: $errorMessage")
            return ApiValidationResult.Error(errorMessage)
        }
        apiService.updateConfig(sanitized)
        return when (val result = if (useBrowserValidation) apiService.validateApi() else apiService.testAuth()) {
            is ApiValidationResult.Success -> {
                try {
                    // Persist the sanitized config so stored values are clean
                    if (SharedPreferencesUtil.isPendingNewProfileCreation(context)) {
                        SharedPreferencesUtil.appendNewProfileWithValidatedConfig(context, sanitized)
                    } else {
                        SharedPreferencesUtil.saveConfig(context, sanitized, true)
                    }
                    Log.d("ConfigViewModel", "Configuration saved and validated successfully")
                    // Load Radarr and Sonarr data for the new configuration
                    apiService.loadRadarrConfiguration()
                    apiService.loadSonarrConfiguration()
                    // Clear backup since we've successfully saved a new config
                    clearBackupConfig()
                    result
                } catch (e: Exception) {
                    Log.e("ConfigViewModel", "Failed to update configuration", e)
                    ApiValidationResult.Error("Failed to update configuration: ${e.message}")
                }
            }
            is ApiValidationResult.Error -> {
                Log.e("ConfigViewModel", "Configuration validation failed: ${result.message}")
                result
            }
            is ApiValidationResult.CloudflareRequired -> {
                Log.e("ConfigViewModel", "Cloudflare required: ${result.message}")
                result
            }
        }
    }

    suspend fun requestPlexPin(clientId: String): SeerrApiService.PlexPinResponse {
        when (val result = apiService.requestPlexPin(clientId)) {
            is ApiResult.Success -> return result.data
            is ApiResult.Error -> throw result.exception
            is ApiResult.Loading -> throw IllegalStateException("Unexpected loading state")
        }
    }

    suspend fun checkPlexPinAuth(pinId: String, clientId: String): SeerrApiService.PlexAuthResponse {
        when (val result = apiService.checkPlexPinAuth(pinId, clientId)) {
            is ApiResult.Success -> return result.data
            is ApiResult.Error -> throw result.exception
            is ApiResult.Loading -> throw IllegalStateException("Unexpected loading state")
        }
    }
} 