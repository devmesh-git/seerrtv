package ca.devmesh.seerrtv.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import ca.devmesh.seerrtv.data.ApiResult
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.ui.MediaInfoTable
import ca.devmesh.seerrtv.ui.state.FocusArea
import ca.devmesh.seerrtv.viewmodel.SeerrViewModel

/**
 * The part of the details screen below the poster and buttons: download progress, overview and
 * tags on the left, the facts box on the right.
 */
@Composable
fun MediaDetailsContentLayout(
    media: MediaDetails,
    viewModel: SeerrViewModel,
    currentFocusArea: Int,
    hasTags: Boolean,
    onLeftmostTagsUpdated: (List<Int>) -> Unit,
    onTagPositionsUpdated: (List<Pair<Int, Float>>) -> Unit,
    onSectionPlaced: (Int, LayoutCoordinates) -> Unit,
    selectedTagIndex: Int,
    selectedStudioIndex: Int,
    onStudioPlaced: (Int, LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            // Always composed: it polls for downloads and draws nothing when there are none
            MediaDownloadStatus(
                tmdbId = media.id.toString(),
                mediaType = media.mediaType?.name?.lowercase()
                    ?: "",
                initialMediaDetails = media,
                showAllDownloads = true,
                mediaDetailsState = ApiResult.Success(media),
                mainViewModel = viewModel
            )

            OverviewSection(media)

            if (hasTags) {
                FlexibleTagLayout(
                    keywords = media.keywords,
                    selectedIndex = selectedTagIndex,
                    isFocused = currentFocusArea == FocusArea.TAGS,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .onGloballyPositioned { onSectionPlaced(FocusArea.TAGS, it) },
                    onLeftmostTagsUpdated = onLeftmostTagsUpdated,
                    onTagPositionsUpdated = onTagPositionsUpdated
                )
            }
        }
        Spacer(modifier = Modifier.width(37.dp))
        MediaInfoTable(
            mediaDetails = media,
            selectedStudioIndex = selectedStudioIndex.takeIf { currentFocusArea == FocusArea.STUDIOS },
            onStudioPlaced = onStudioPlaced,
            modifier = Modifier.width(320.dp)
        )
    }
}
