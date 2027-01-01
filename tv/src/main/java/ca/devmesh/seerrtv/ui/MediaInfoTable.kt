package ca.devmesh.seerrtv.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.model.MediaDetails
import ca.devmesh.seerrtv.model.MediaType
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.ui.components.focusRing
import ca.devmesh.seerrtv.util.CommonUtil
import ca.devmesh.seerrtv.util.SharedPreferencesUtil
import ca.devmesh.seerrtv.viewmodel.DiscoveryType
import kotlin.math.round
import java.util.Locale

private const val RELEASE_TYPE_THEATRICAL = 3
private const val RELEASE_TYPE_DIGITAL = 4
private const val RELEASE_TYPE_PHYSICAL = 5



/**
 * Returns (theatricalDate, digitalDate, physicalDate) for the given region from releases.
 * Each date is trimmed to yyyy-MM-dd for CommonUtil.formatDateShort. Returns nulls when no data.
 */
private fun getMovieReleaseDatesByType(mediaDetails: MediaDetails, region: String): Triple<String?, String?, String?> {
    val results = mediaDetails.releases?.results ?: return Triple(null, null, null)
    val country = results.find { it.iso_3166_1 == region } ?: results.firstOrNull() ?: return Triple(null, null, null)
    val dates = country.releaseDates ?: return Triple(null, null, null)
    fun dateForType(type: Int): String? =
        dates.firstOrNull { it.type == type && !it.releaseDate.isNullOrBlank() }?.releaseDate?.take(10)
    return Triple(
        dateForType(RELEASE_TYPE_THEATRICAL),
        dateForType(RELEASE_TYPE_DIGITAL),
        dateForType(RELEASE_TYPE_PHYSICAL)
    )
}

private val FactsBorder = Color(0xFF374151)

/** One row of the facts box: a label and its value, one line per entry. */
private class Fact(val label: Int, val values: List<String>, val opensPages: Boolean = false) {
    constructor(label: Int, value: String) : this(label, listOf(value))
}

/** An entry of the facts box that opens the page listing everything from that studio or network. */
class StudioLink(val type: DiscoveryType, val id: Int, val name: String, val logoPath: String?)

/** The studios of a movie or the networks of a series, in the order the facts box lists them. */
fun MediaDetails.studioLinks(): List<StudioLink> = when (mediaType) {
    MediaType.MOVIE -> productionCompanies.map { StudioLink(DiscoveryType.STUDIO, it.id, it.name, it.logoPath) }
    MediaType.TV -> networks.orEmpty().map { StudioLink(DiscoveryType.NETWORK, it.id, it.name, it.logoPath) }
    null -> emptyList()
}

@Composable
fun MediaInfoTable(
    mediaDetails: MediaDetails,
    selectedStudioIndex: Int?,
    onStudioPlaced: (Int, LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
    context: Context = LocalContext.current
) {
    val appLang = SharedPreferencesUtil.getAppLanguage(context)
    val locale = if (!appLang.isNullOrBlank()) Locale.forLanguageTag(appLang) else CommonUtil.primarySystemLocale(context)
    val facts = when (mediaDetails.mediaType) {
        MediaType.TV -> tvFacts(mediaDetails, locale)
        MediaType.MOVIE -> movieFacts(
            mediaDetails = mediaDetails,
            releaseDateRegion = CommonUtil.getRegionForLanguage(SharedPreferencesUtil.getDiscoveryLanguage(context)),
            locale = locale
        )
        null -> emptyList()
    }
    val shape = RoundedCornerShape(8.dp)
    Column(
        modifier = modifier
            .background(Color(0xFF111827).copy(alpha = 0.92f), shape)
            .border(1.dp, FactsBorder, shape)
    ) {
        RatingsRow(mediaDetails)
        facts.forEachIndexed { index, fact ->
            if (index > 0) HorizontalDivider(color = FactsBorder, thickness = 1.dp)
            if (fact.opensPages && fact.values.isNotEmpty()) {
                StudiosRow(fact, selectedStudioIndex, onStudioPlaced)
            } else {
                FactRow(fact)
            }
        }
    }
}

private fun tvFacts(mediaDetails: MediaDetails, locale: Locale): List<Fact> = buildList {
    mediaDetails.originalTitle?.let { add(Fact(R.string.mediaInfoTable_originalTitle, it)) }
    add(Fact(R.string.mediaInfoTable_status, mediaDetails.status))
    mediaDetails.numberOfSeasons?.let { add(Fact(R.string.mediaInfoTable_numberOfSeasons, it.toString())) }
    mediaDetails.numberOfEpisodes?.let { add(Fact(R.string.mediaInfoTable_numberOfEpisodes, it.toString())) }
    add(Fact(R.string.mediaInfoTable_firstAirDate, CommonUtil.formatDateShort(mediaDetails.firstAirDate, locale)))
    if (mediaDetails.inProduction == false) {
        add(Fact(R.string.mediaInfoTable_lastAirDate, CommonUtil.formatDateShort(mediaDetails.lastAirDate, locale)))
    }
    add(Fact(R.string.mediaInfoTable_productionCountry, mediaDetails.productionCountries.firstOrNull()?.name ?: ""))
    if (mediaDetails.networks != null) {
        add(Fact(R.string.mediaInfoTable_network, mediaDetails.studioLinks().map { it.name }, opensPages = true))
    }
}

private fun movieFacts(
    mediaDetails: MediaDetails,
    releaseDateRegion: String,
    locale: Locale
): List<Fact> = buildList {
    add(Fact(R.string.mediaInfoTable_status, mediaDetails.status))
    val (theatricalDate, digitalDate, physicalDate) = getMovieReleaseDatesByType(mediaDetails, releaseDateRegion)
    if (theatricalDate != null || digitalDate != null || physicalDate != null) {
        (theatricalDate ?: mediaDetails.releaseDate?.take(10))
            ?.let { add(Fact(R.string.mediaInfoTable_releaseDateTheatrical, CommonUtil.formatDateShort(it, locale))) }
        digitalDate?.let { add(Fact(R.string.mediaInfoTable_releaseDateDigital, CommonUtil.formatDateShort(it, locale))) }
        physicalDate?.let { add(Fact(R.string.mediaInfoTable_releaseDatePhysical, CommonUtil.formatDateShort(it, locale))) }
    } else {
        add(Fact(R.string.mediaInfoTable_releaseDate, CommonUtil.formatDateShort(mediaDetails.releaseDate, locale)))
    }
    mediaDetails.revenue?.takeIf { it > 0 }
        ?.let { add(Fact(R.string.mediaInfoTable_revenue, CommonUtil.formatDollars(it))) }
    mediaDetails.budget?.takeIf { it > 0 }
        ?.let { add(Fact(R.string.mediaInfoTable_budget, CommonUtil.formatDollars(it))) }
    add(Fact(R.string.mediaInfoTable_productionCountry, mediaDetails.productionCountries.firstOrNull()?.name ?: ""))
    add(Fact(R.string.mediaInfoTable_studios, mediaDetails.studioLinks().map { it.name }, opensPages = true))
    mediaDetails.watchProviders.find { it.iso_3166_1 == "US" }?.flatrate
        ?.takeIf { it.isNotEmpty() }
        ?.let { providers -> add(Fact(R.string.mediaInfoTable_currentlyStreamingOn, providers.map { it.name })) }
}

@Composable
private fun FactRow(fact: Fact) {
    val more = stringResource(R.string.mediaInfoTable_more)
    val value = when {
        fact.values.isEmpty() -> stringResource(R.string.mediaInfoTable_notApplicable)
        fact.values.size <= 4 -> fact.values.joinToString("\n")
        else -> fact.values.take(3).joinToString("\n") + "\n(${fact.values.size - 3} $more)"
    }
    LabelledRow(fact.label) {
        FactValue(value, Modifier.weight(1f))
    }
}

/** Every entry on its own line, so the remote can reach each one. */
@Composable
private fun StudiosRow(fact: Fact, selectedIndex: Int?, onPlaced: (Int, LayoutCoordinates) -> Unit) {
    LabelledRow(fact.label) {
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            fact.values.forEachIndexed { index, name ->
                FactValue(
                    name,
                    Modifier
                        .onGloballyPositioned { onPlaced(index, it) }
                        .focusRing(index == selectedIndex, 4.dp)
                )
            }
        }
    }
}

@Composable
private fun LabelledRow(label: Int, value: @Composable RowScope.() -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Text(
            text = stringResource(label),
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        value()
    }
}

@Composable
private fun FactValue(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        color = Color(0xFFD1D5DB),
        textAlign = TextAlign.End,
        modifier = modifier
    )
}

@Composable
private fun RatingsRow(mediaDetails: MediaDetails) {
    val rt = mediaDetails.ratings?.rt
    val critics = rt?.criticsScore?.takeIf { it > 0 }
    val audience = rt?.audienceScore?.takeIf { it > 0 }
    val imdb = mediaDetails.ratings?.imdb?.criticsScore?.takeIf { it > 0 }
    val tmdb = mediaDetails.voteAverage.takeIf { it > 0 }
    if (critics == null && audience == null && imdb == null && tmdb == null) return

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        critics?.let {
            RatingItem(
                if (rt.criticsRating == "Rotten") R.drawable.rotten_tomatoes_green_icon else R.drawable.rotten_tomatoes_red_icon,
                "$it%",
                stringResource(R.string.mediaInfoTable_rottenTomatoesRating)
            )
        }
        audience?.let {
            RatingItem(
                R.drawable.rotten_tomatoes_popcorn_icon,
                "$it%",
                stringResource(R.string.mediaInfoTable_rottenTomatoesRating)
            )
        }
        imdb?.let { RatingItem(R.drawable.imdb_icon, "$it", "IMDb") }
        tmdb?.let {
            RatingItem(
                R.drawable.tmdb_icon,
                "${round(it * 10).toInt()}%",
                stringResource(R.string.mediaInfoTable_tmdbRating)
            )
        }
    }
    HorizontalDivider(color = FactsBorder, thickness = 1.dp)
}

@Composable
private fun RatingItem(
    iconResId: Int,
    rating: String,
    contentDescription: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(id = iconResId),
            contentDescription = contentDescription,
            tint = Color.Unspecified,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = rating,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
