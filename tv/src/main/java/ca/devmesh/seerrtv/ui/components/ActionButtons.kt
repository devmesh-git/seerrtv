package ca.devmesh.seerrtv.ui.components

import android.util.Log
import androidx.core.net.toUri
import ca.devmesh.seerrtv.data.MediaVisibility
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel
import ca.devmesh.seerrtv.viewmodel.getRequestsForMedia

// Tier states for dual-tier request system
enum class TierState {
    REQUEST,    // Can request this tier
    REQUEST_MORE, // Can request more seasons for this tier
    MANAGE,     // Has request, can manage
    PLAY        // Available, can play
}

/**
 * Action button state data class to hold button visibility and state information
 */
/** A single Request button stands for 4K when only the 4K tier can be requested. Label and Enter both use this. */
fun isSingleRequestFourK(regularTier: TierState?, fourKTier: TierState?): Boolean {
    fun TierState?.requestable() = this == TierState.REQUEST || this == TierState.REQUEST_MORE
    return fourKTier.requestable() && !regularTier.requestable()
}

data class ActionButtonState(
    val isVisible: Boolean,
    val isSplit: Boolean,
    val leftTier: TierState? = null,
    val rightTier: TierState? = null,
    val singleTier: TierState? = null
)

// Helper function to check if Request More should be shown for a specific tier
private fun shouldShowRequestMore(
    media: MediaDetails,
    viewModel: SeerrViewModel,
    is4k: Boolean
): Boolean {
    // Only applicable for TV shows
    if (media.mediaType?.name?.lowercase() != "tv") {
        return false
    }
    
    val mediaInfo = media.mediaInfo
    val seasons = media.seasons ?: return false
    
    // Get existing requests from viewModel
    val (regularRequest, fourKRequest) = viewModel.getRequestsForMedia(media.id)
    val currentTierRequest = if (is4k) fourKRequest else regularRequest
    
    // Get the media status for this tier
    val status = if (is4k) mediaInfo?.status4k ?: 0 else mediaInfo?.status ?: 0
    val isPartiallyAvailable = status == 4
    
    // If there's an existing request for this tier, check for unrequested seasons
    if (currentTierRequest != null) {
        // Get seasons that are already requested for this tier
        val requestedSeasons = currentTierRequest.seasons.map { it.seasonNumber }.toSet()
        
        // Get all available seasons
        val availableSeasons = seasons.map { it.seasonNumber }.toSet()
        
        // Check if there are seasons that haven't been requested yet
        val unrequestedSeasons = availableSeasons - requestedSeasons
        
        return unrequestedSeasons.isNotEmpty() || isPartiallyAvailable
    }
    
    // If there's no existing request but the media is partially available,
    // we can still "request more" to get the missing seasons
    if (isPartiallyAvailable) {
        Log.d("MediaDetails", "shouldShowRequestMore: mediaId=${media.id}, is4k=$is4k, " +
              "no existing request but partially available, result=true")
        return true
    }
    
    Log.d("MediaDetails", "shouldShowRequestMore: mediaId=${media.id}, is4k=$is4k, " +
          "no existing request and not partially available, result=false")
    
    return false
}

/**
 * Helper function to determine action button states based on requirements matrix
 * Implements the exact logic from MediaDetails_ActionButtons_Requirements.md
 */
fun getActionButtonStates(
    media: MediaDetails,
    viewModel: SeerrViewModel,
    canRequest: Boolean,
    has4kCapability: Boolean,
    hasTrailer: Boolean
): Map<String, ActionButtonState> {
    val (regularRequest, fourKRequest) = viewModel.getRequestsForMedia(media.id)
    val mediaInfo = media.mediaInfo

    val regularStatus = mediaInfo?.status ?: 0
    val fourKStatus = mediaInfo?.status4k ?: 0

    val isRegularAvailable = regularStatus == 5
    val isFourKAvailable = fourKStatus == 5
    // Seerr refuses requests for blocklisted media and hides the Request button for it, so a
    // title reached by deep link (or from a row we deliberately don't filter) must not offer a
    // request the server will reject. See MediaVisibility for the matching list-level rules.
    val isRegularBlocklisted = regularStatus == MediaVisibility.STATUS_BLOCKLISTED
    val isFourKBlocklisted = fourKStatus == MediaVisibility.STATUS_BLOCKLISTED
    val isRegularPartiallyAvailable = regularStatus == 4
    val isFourKPartiallyAvailable = fourKStatus == 4
    val isRegularRequested = regularRequest != null
    val isFourKRequested = fourKRequest != null

    // Treat partially available as playable to surface the Play button for series with some episodes available
    val hasAnyPlayableContent = isRegularAvailable || isFourKAvailable ||
        isRegularPartiallyAvailable || isFourKPartiallyAvailable
    val hasAnyRequests = isRegularRequested || isFourKRequested
    val bothAvailable = isRegularAvailable && isFourKAvailable

    Log.d(
        "MediaDetailsButtons",
        "computeStates: mediaId=${media.id} canRequest=${canRequest} has4k=${has4kCapability} hasTrailer=${hasTrailer} " +
            "status{hd=${regularStatus} 4k=${fourKStatus}} requested{hd=${isRegularRequested} 4k=${isFourKRequested}} " +
            "blocklisted{hd=${isRegularBlocklisted} 4k=${isFourKBlocklisted}} " +
            "playable=${hasAnyPlayableContent} requests=${hasAnyRequests} bothAvailable=${bothAvailable}"
    )

    // Determine PLAY button visibility according to requirements matrix
    // PLAY: visible when any playable content exists (available or partially available) OR a playback identifier exists
    val hasPlayUrl = mediaInfo?.mediaUrl != null || mediaInfo?.plexUrl != null || mediaInfo?.iOSPlexUrl != null
    val hasPlexIdentifier = !mediaInfo?.ratingKey.isNullOrBlank() || !mediaInfo?.iOSPlexUrl.isNullOrBlank()
    val hasJellyfinIdentifier = mediaInfo?.externalServiceId != null ||
        (mediaInfo?.mediaUrl?.toUri()?.fragment?.contains("id=") == true)
    val hasAnyPlaybackHandle = hasPlayUrl || hasPlexIdentifier || hasJellyfinIdentifier
    val playVisible = hasAnyPlayableContent && hasAnyPlaybackHandle

    // Determine REQUEST button visibility according to requirements matrix
    // REQUEST: visible when user can request and corresponding tier is not fully available
    val needsRequestMore =
        (shouldShowRequestMore(media, viewModel, false) && !isRegularBlocklisted) ||
            (shouldShowRequestMore(media, viewModel, true) && !isFourKBlocklisted)
    val canRequestRegular = canRequest && !isRegularRequested && !isRegularAvailable && !isRegularBlocklisted
    val canRequestFourK =
        has4kCapability && canRequest && !isFourKRequested && !isFourKAvailable && !isFourKBlocklisted
    
    // REQUEST button should be visible if ANY tier can be requested
    val requestVisible = canRequestRegular || canRequestFourK || needsRequestMore

    // Determine REQUEST button split/single logic according to requirements matrix
    val requestLeftTier = when {
        shouldShowRequestMore(media, viewModel, false) && !isRegularBlocklisted -> TierState.REQUEST_MORE
        canRequestRegular -> TierState.REQUEST
        else -> null
    }
    val requestRightTier = when {
        shouldShowRequestMore(media, viewModel, true) && !isFourKBlocklisted -> TierState.REQUEST_MORE
        canRequestFourK -> TierState.REQUEST
        else -> null
    }
    val requestSingleTier = when {
        !has4kCapability && shouldShowRequestMore(media, viewModel, false) && !isRegularBlocklisted ->
            TierState.REQUEST_MORE
        !has4kCapability && canRequestRegular -> TierState.REQUEST
        else -> null
    }

    // REQUEST button should be split when both tiers are relevant
    val requestSplit = has4kCapability && (requestLeftTier != null) && (requestRightTier != null)

    // Determine MANAGE button visibility according to requirements matrix
    // MANAGE: visible when at least one request exists
    val manageVisible = hasAnyRequests

    // MANAGE button should be split when both tiers have requests
    val manageSplit = has4kCapability && isRegularRequested && isFourKRequested
    val manageLeftTier = if (isRegularRequested) TierState.MANAGE else null
    val manageRightTier = if (isFourKRequested) TierState.MANAGE else null
    val manageSingleTier = if ((isRegularRequested && !isFourKRequested) || (!isRegularRequested && isFourKRequested)) TierState.MANAGE else null

    val states = mapOf(
        "play" to ActionButtonState(
            isVisible = playVisible,
            isSplit = false,
            singleTier = TierState.PLAY
        ),
        "request" to ActionButtonState(
            isVisible = requestVisible,
            isSplit = requestSplit,
            leftTier = requestLeftTier,
            rightTier = requestRightTier,
            singleTier = requestSingleTier
        ),
        "manage" to ActionButtonState(
            isVisible = manageVisible,
            isSplit = manageSplit,
            leftTier = manageLeftTier,
            rightTier = manageRightTier,
            singleTier = manageSingleTier
        ),
        "trailer" to ActionButtonState(
            isVisible = hasTrailer,
            isSplit = false,
            singleTier = null // Trailer doesn't use TierState
        )
    )

    Log.d(
        "MediaDetailsButtons",
        "statesVisible: play=${states["play"]?.isVisible} request{visible=${states["request"]?.isVisible} split=${states["request"]?.isSplit} " +
            "left=${states["request"]?.leftTier != null} right=${states["request"]?.rightTier != null} single=${states["request"]?.singleTier != null}} " +
            "manage{visible=${states["manage"]?.isVisible} split=${states["manage"]?.isSplit} " +
            "left=${states["manage"]?.leftTier != null} right=${states["manage"]?.rightTier != null} single=${states["manage"]?.singleTier != null}} " +
            "trailer=${states["trailer"]?.isVisible}"
    )

    return states
}
