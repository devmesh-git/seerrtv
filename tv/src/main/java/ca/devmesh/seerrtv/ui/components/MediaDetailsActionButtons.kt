package ca.devmesh.seerrtv.ui.components

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.MediaServerType
import ca.devmesh.seerrtv.ui.state.FocusArea
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import kotlin.math.abs

private val ButtonHeight = 40.dp
private val ButtonCorner = 6.dp
private val WatchlistYellow = Color(0xFFFACC15)

enum class DetailsButtonStyle(val background: Color, val border: Color) {
    DEFAULT(Color(0xFF1F2937).copy(alpha = 0.85f), Color(0xFF6B7280)),
    REQUEST(Color(0xFF4F46E5).copy(alpha = 0.9f), Color(0xFF6366F1)),
    WARNING(Color(0xFFCA8A04).copy(alpha = 0.9f), Color(0xFFEAB308)),
    DANGER(Color(0xFFDC2626).copy(alpha = 0.9f), Color(0xFFEF4444))
}

/** One button of the details screen. Without [showLabel] it is an icon that shows [label] as a tooltip on focus. */
data class DetailsButton(
    val area: Int,
    val label: String,
    val icon: ImageVector,
    val showLabel: Boolean = false,
    val tier: String? = null,
    val style: DetailsButtonStyle = DetailsButtonStyle.DEFAULT,
    val iconTint: Color = Color.White
)

/** The buttons to show, in the order they are drawn and walked with Left/Right. */
fun detailsButtons(
    context: Context,
    states: Map<String, ActionButtonState>,
    has4kCapability: Boolean,
    showWatchlistButton: Boolean,
    isInWatchlist: Boolean,
    showIssueButton: Boolean,
    canOpenIssues: Boolean
): List<DetailsButton> = buildList {
    val hasPlay = states["play"]?.isVisible == true
    if (hasPlay) {
        val label = when (SharedPreferencesUtil.getMediaServerType(context)) {
            MediaServerType.PLEX -> R.string.mediaDetails_playOnPlex
            MediaServerType.JELLYFIN -> R.string.mediaDetails_playOnJellyfin
            MediaServerType.EMBY -> R.string.mediaDetails_playOnEmby
            MediaServerType.NOT_CONFIGURED -> R.string.mediaDetails_noMediaPlayerFound
        }
        add(DetailsButton(FocusArea.PLAY, context.getString(label), Icons.Default.PlayArrow, showLabel = true))
    }

    states["request"]?.takeIf { it.isVisible }?.let { request ->
        fun requestButton(area: Int, state: TierState?, tier: String?) = DetailsButton(
            area = area,
            label = context.getString(
                if (state == TierState.REQUEST_MORE) R.string.mediaDetails_requestMore else R.string.requestModal_submit
            ),
            icon = AppIcons.Download,
            showLabel = true,
            tier = tier,
            style = DetailsButtonStyle.REQUEST
        )
        if (request.isSplit) {
            add(requestButton(FocusArea.REQUEST_HD, request.leftTier, "HD"))
            add(requestButton(FocusArea.REQUEST_4K, request.rightTier, "4K"))
        } else {
            val regular = request.leftTier ?: request.singleTier
            val isFourK = isSingleRequestFourK(regular, request.rightTier)
            add(
                requestButton(
                    FocusArea.REQUEST_SINGLE,
                    if (isFourK) request.rightTier else regular,
                    if (!has4kCapability) null else if (isFourK) "4K" else "HD"
                )
            )
        }
    }

    if (states["trailer"]?.isVisible == true) {
        add(
            DetailsButton(
                FocusArea.TRAILER,
                context.getString(R.string.mediaDetails_watchTrailer),
                AppIcons.Movie,
                showLabel = !hasPlay
            )
        )
    }
    if (showWatchlistButton) {
        add(
            DetailsButton(
                FocusArea.WATCHLIST_ACTION,
                context.getString(
                    if (isInWatchlist) R.string.action_remove_from_watchlist else R.string.action_add_to_watchlist
                ),
                if (isInWatchlist) AppIcons.Remove else Icons.Default.Star,
                iconTint = if (isInWatchlist) Color.White else WatchlistYellow
            )
        )
    }
    if (showIssueButton) {
        add(
            DetailsButton(
                FocusArea.ISSUE,
                context.getString(
                    if (canOpenIssues) R.string.issue_button_view_issues else R.string.issue_button_report_issues
                ),
                Icons.Default.Warning,
                style = if (canOpenIssues) DetailsButtonStyle.DANGER else DetailsButtonStyle.WARNING
            )
        )
    }
    states["manage"]?.takeIf { it.isVisible }?.let { manage ->
        val label = context.getString(R.string.mediaDetails_manageRequest)
        if (manage.isSplit) {
            add(DetailsButton(FocusArea.MANAGE_HD, label, Icons.Default.Settings, tier = "HD"))
            add(DetailsButton(FocusArea.MANAGE_4K, label, Icons.Default.Settings, tier = "4K"))
        } else {
            add(DetailsButton(FocusArea.MANAGE_SINGLE, label, Icons.Default.Settings))
        }
    }
}

/**
 * The button on the line above or below [current] that is closest to it horizontally, or null when
 * [current] is already on the last line in that direction. [centers] are the drawn positions.
 */
internal fun buttonOnNextLine(
    current: Int,
    buttons: List<Int>,
    centers: Map<Int, Offset>,
    down: Boolean
): Int? {
    val from = centers[current] ?: return null
    val beyond = buttons.filter { area ->
        val y = centers[area]?.y ?: return@filter false
        if (down) y > from.y + 1 else y < from.y - 1
    }
    val lineY = beyond.map { centers.getValue(it).y }.let { if (down) it.minOrNull() else it.maxOrNull() }
        ?: return null
    return beyond.filter { abs(centers.getValue(it).y - lineY) < 1 }
        .minByOrNull { abs(centers.getValue(it).x - from.x) }
}

/** The buttons under the title. They wrap onto a second line when they do not fit on one. */
@Composable
fun MediaDetailsActionButtons(
    buttons: List<DetailsButton>,
    currentFocusArea: Int,
    onButtonPlaced: (Int, Offset) -> Unit,
    modifier: Modifier = Modifier
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        buttons.forEach { button ->
            val isFocused = button.area == currentFocusArea
            Box(
                // The tooltip hangs below its button, over whatever is on the next line
                modifier = Modifier
                    .zIndex(if (isFocused) 1f else 0f)
                    .onGloballyPositioned { onButtonPlaced(button.area, it.boundsInParent().center) }
            ) {
                DetailsButtonContent(button, isFocused)
                if (!button.showLabel) {
                    FocusLabel(text = button.label, visible = isFocused, topOffset = ButtonHeight + 9.dp)
                }
            }
        }
    }
}

@Composable
private fun DetailsButtonContent(button: DetailsButton, isFocused: Boolean) {
    val shape = RoundedCornerShape(ButtonCorner)
    val hasText = button.showLabel || button.tier != null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .focusRing(isFocused, ButtonCorner)
            .height(ButtonHeight)
            .widthIn(min = ButtonHeight)
            .background(button.style.background, shape)
            .border(1.dp, button.style.border, shape)
            .padding(horizontal = if (hasText) 12.dp else 0.dp)
    ) {
        Icon(
            imageVector = button.icon,
            contentDescription = if (button.showLabel) null else button.label,
            tint = button.iconTint,
            modifier = Modifier.size(18.dp)
        )
        if (button.showLabel) {
            Text(
                text = button.label,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        button.tier?.let { tier ->
            Text(
                text = tier,
                color = Color.White,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(
                        if (tier == "4K") Color(0xFF3B82F6) else Color(0xFF10B981),
                        RoundedCornerShape(4.dp)
                    )
                    .padding(horizontal = 4.dp)
            )
        }
    }
}
