package ca.devmesh.seerrtv.data

import android.util.Log
import ca.devmesh.seerrtv.model.Radarr
import ca.devmesh.seerrtv.model.RadarrResult
import ca.devmesh.seerrtv.model.RadarrServerInfo
import ca.devmesh.seerrtv.model.RadarrsResponse
import ca.devmesh.seerrtv.model.Sonarr
import ca.devmesh.seerrtv.model.SonarrLookupResult
import ca.devmesh.seerrtv.model.SonarrResult
import ca.devmesh.seerrtv.model.SonarrServerInfo
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitAll

// Radarr/Sonarr service configuration for SeerrApiService: server lists, the cached default
// servers, and their persisted startup copies.

/** Rebuilds the Radarr cache persisted by [loadRadarrConfiguration]; null when none saved or unreadable. */
internal fun SeerrApiService.restoreSavedRadarrData(): RadarrServerInfo? {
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
internal fun SeerrApiService.restoreSavedSonarrData(): SonarrServerInfo? {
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
private fun SeerrApiService.persistRadarrCache(servers: List<Radarr>, defaultServer: Radarr?) {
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
private fun SeerrApiService.persistSonarrCache(servers: List<Sonarr>, defaultServer: Sonarr?) {
    runCatching {
        SharedPreferencesUtil.saveSonarrCacheJson(
            context,
            startupCacheJson.encodeToString(
                ca.devmesh.seerrtv.model.PersistedSonarrCache(servers, defaultServer?.server?.id)
            )
        )
    }
}

suspend fun SeerrApiService.getRadarrs(): ApiResult<List<RadarrResult>> {
    return executeApiCall<RadarrsResponse>("service/radarr")
}

suspend fun SeerrApiService.getRadarr(id: Int): ApiResult<Radarr> {
    return executeApiCall("service/radarr/$id")
}

suspend fun SeerrApiService.getSonarrs(): ApiResult<List<SonarrResult>> {
    return executeApiCall("service/sonarr")
}

suspend fun SeerrApiService.getSonarr(id: Int): ApiResult<Sonarr> {
    return executeApiCall("service/sonarr/$id")
}

suspend fun SeerrApiService.loadRadarrConfiguration() = withContext(Dispatchers.IO) {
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

suspend fun SeerrApiService.loadSonarrConfiguration() = withContext(Dispatchers.IO) {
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

fun SeerrApiService.getCachedRadarrData(): RadarrServerInfo? {
    return cachedRadarrData
}

fun SeerrApiService.getCachedSonarrData(): SonarrServerInfo? {
    return cachedSonarrData
}

/**
 * Lookup TV series in Sonarr by TMDB ID
 * Used when mediaDetails doesn't have a tvdbId and we need to find the correct match
 */
suspend fun SeerrApiService.lookupSonarrSeries(tmdbId: Int): ApiResult<List<SonarrLookupResult>> {
    return executeApiCall("service/sonarr/lookup/$tmdbId")
}
