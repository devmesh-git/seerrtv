package ca.devmesh.seerrtv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.model.MediaType
import ca.devmesh.seerrtv.util.uiTruncateForDisplay

private val SecondaryText = Color(0xFFD1D5DB)

@Composable
internal fun detailsTitle(media: MediaDetails): String =
    media.name ?: media.title ?: stringResource(R.string.mediaDetails_unknownTitle)

/** Status pills, title with year and the "TV-14 | 3 Seasons | Drama" line, above the buttons. */
@Composable
fun MediaDetailsTitle(
    media: MediaDetails,
    statusInfo: MediaStatusInfo?,
    showFourKStatus: Boolean,
    titleModifier: Modifier = Modifier
) {
    statusInfo?.let { info ->
        if (info.hasRegularRequest || (showFourKStatus && info.hasFourKRequest) || info.isAvailable || info.isPartiallyAvailable) {
            RequestStatus.DualMediaStatus(
                modifier = Modifier.padding(bottom = 6.dp),
                regularRequest = info.regularRequest,
                fourKRequest = if (showFourKStatus) info.fourKRequest else null,
                regularStatus = media.mediaInfo?.status,
                fourKStatus = if (showFourKStatus) media.mediaInfo?.status4k else null,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                outlined = true
            )
        }
    }

    val year = when (media.mediaType) {
        MediaType.MOVIE -> media.releaseDate
        MediaType.TV -> media.firstAirDate
        else -> null
    }?.take(4)?.takeIf { it.length == 4 }
    val title = detailsTitle(media)
    Text(
        text = buildAnnotatedString {
            append(title)
            if (year != null) {
                withStyle(SpanStyle(SecondaryText, fontSize = 20.sp, fontWeight = FontWeight.Normal)) {
                    append(" ($year)")
                }
            }
        },
        color = Color.White,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = titleModifier
    )

    val attributes = listOfNotNull(
        certification(media),
        when (media.mediaType) {
            MediaType.TV -> media.numberOfSeasons?.takeIf { it > 0 }
                ?.let { pluralStringResource(R.plurals.mediaDetails_seasonCount, it, it) }
            MediaType.MOVIE -> media.runtime?.takeIf { it > 0 }
                ?.let { "$it ${stringResource(R.string.mediaDetails_minutes)}" }
            null -> stringResource(R.string.mediaDetails_unknownType)
        },
        media.genres.joinToString(", ") { it.name }.ifEmpty { null }
    ).joinToString("  |  ")
    if (attributes.isNotEmpty()) {
        Text(
            text = attributes,
            color = SecondaryText,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** The title beside the top bar icons, for when the full one has scrolled away. */
@Composable
fun PinnedDetailsTitle(media: MediaDetails, visible: Boolean) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut()) {
        Text(
            text = detailsTitle(media),
            color = Color.White,
            fontSize = 20.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            // Centred on the icons, which are 48dp high and 8dp from the top
            modifier = Modifier
                .padding(start = DETAILS_START, top = 20.dp)
                .widthIn(max = 500.dp)
        )
    }
}

/** Tagline and overview, below the poster. */
@Composable
fun OverviewSection(media: MediaDetails) {
    Column {
        media.tagline?.takeIf { it.isNotBlank() }?.let { tagline ->
            Text(
                text = tagline,
                color = Color(0xFF9CA3AF),
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontStyle = FontStyle.Italic,
                modifier = Modifier.padding(bottom = 7.dp)
            )
        }
        if (media.overview.isNotBlank()) {
            Text(
                text = stringResource(R.string.mediaDetails_overview),
                color = Color.White,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                // Capped: extremely long overviews can ANR during emoji/text layout on TV
                text = media.overview.uiTruncateForDisplay(4000),
                color = Color(0xFFE5E7EB),
                fontSize = 14.sp,
                lineHeight = 21.sp,
                modifier = Modifier.padding(top = 3.dp)
            )
        }
    }
}

/** US age rating, as on the web app; null when there is none. */
internal fun certification(media: MediaDetails): String? = when (media.mediaType) {
    MediaType.TV -> media.contentRatings?.results?.find { it.iso_3166_1 == "US" }?.rating
    else -> media.releases?.results?.find { it.iso_3166_1 == "US" }
        ?.releaseDates?.firstOrNull { it.certification.isNotBlank() }?.certification
}?.ifBlank { null }
