package ca.devmesh.seerrtv.ui

import androidx.core.net.toUri
import ca.devmesh.seerrtv.model.MediaInfo
import ca.devmesh.seerrtv.util.PlexDeepLink

// Deep-link targets for opening a title in the Plex, Jellyfin or Emby app from the details screen.

internal fun getPlexPlayUrl(mediaInfo: MediaInfo): String? {
    // Simplified approach - try iOSPlexUrl first (Overseerr style)
    val iOSPlexUrl = mediaInfo.iOSPlexUrl
    if (!iOSPlexUrl.isNullOrBlank()) {
        val uri = iOSPlexUrl.toUri()
        val serverId = uri.getQueryParameter("server")
        val metadataKey = uri.getQueryParameter("metadataKey")
        val metadataId = metadataKey?.split("/")?.lastOrNull()

        if (serverId != null && metadataId != null) {
            PlexDeepLink.build(serverId, metadataId, mediaInfo.mediaType)?.let { return it }
        }
    }

    // Fallback to mediaUrl parsing (Jellyseerr style)
    val mediaUrl = mediaInfo.mediaUrl
    if (!mediaUrl.isNullOrBlank()) {
        val uri = mediaUrl.toUri()
        val serverId = uri.getQueryParameter("server")
        val metadataKey = uri.getQueryParameter("metadataKey")
        val metadataId = metadataKey?.split("/")?.lastOrNull()

        if (serverId != null && metadataId != null) {
            PlexDeepLink.build(serverId, metadataId, mediaInfo.mediaType)?.let { return it }
        }
    }

    return null
}

internal fun getJellyfinPlayUrl(mediaInfo: MediaInfo): String? {
    // First try externalServiceId (Overseerr provides this)
    val externalServiceId = mediaInfo.externalServiceId
    if (externalServiceId != null) {
        return externalServiceId.toString()
    }

    // Fallback to mediaUrl parsing (Jellyseerr style)
    val mediaUrl = mediaInfo.mediaUrl ?: return null
    val uri = mediaUrl.toUri()
    val fragment = uri.fragment
    if (fragment.isNullOrBlank()) {
        return null
    }
    // Fragment is like: details?id=...&context=...&serverId=...
    val params = fragment.substringAfter('?').split('&').associate {
        val (k, v) = it.split('=', limit = 2).let { arr ->
            arr[0] to arr.getOrElse(1) { "" }
        }
        k to v
    }
    val itemId = params["id"]
    return itemId
}

internal fun getEmbyPlayUrl(mediaInfo: MediaInfo): String? {
    // Prefer mediaUrl parsing first (more reliable for both movies and series)
    // For series, externalServiceId might point to a different entity than the playable item
    val mediaUrl = mediaInfo.mediaUrl
    if (!mediaUrl.isNullOrBlank()) {
        val uri = mediaUrl.toUri()
        val fragment = uri.fragment
        if (!fragment.isNullOrBlank()) {
            // Fragment is like: !/item?id=...&context=...&serverId=...
            // or: details?id=...&context=...&serverId=...
            val params = fragment.substringAfter('?').split('&').associate {
                val (k, v) = it.split('=', limit = 2).let { arr ->
                    arr[0] to arr.getOrElse(1) { "" }
                }
                k to v
            }
            val itemId = params["id"]
            if (!itemId.isNullOrBlank()) {
                return itemId
            }
        }
    }

    // Fallback to externalServiceId (Overseerr provides this)
    val externalServiceId = mediaInfo.externalServiceId
    if (externalServiceId != null) {
        return externalServiceId.toString()
    }

    return null
}
