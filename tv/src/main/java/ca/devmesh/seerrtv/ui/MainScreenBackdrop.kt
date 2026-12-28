package ca.devmesh.seerrtv.ui

import ca.devmesh.seerrtv.ui.components.SCREEN_TOP_MARGIN
import ca.devmesh.seerrtv.ui.components.SCREEN_MARGIN
import android.content.Context
import android.util.Log
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.BuildConfig
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.model.Media
import ca.devmesh.seerrtv.ui.components.StatusLabel
import ca.devmesh.seerrtv.ui.components.effectiveStatus
import coil3.ImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*

// The home screen's top area: the selected title's backdrop and its details.

@Composable
fun MediaBackdrop(context: Context, media: Media?, imageLoader: ImageLoader) {
    // Get backdrop path only once and cache it
    val backdropPath = remember(media) { media?.backdropPath }

    // Determine if this is a special category item (genre, studio, network)
    val isSpecialCategory = remember(media) {
        media?.genreName != null || media?.studioName != null || media?.networkName != null
    }

    // Determine if this is a logo (studios/networks) or backdrop image (genres)
    val isLogo = remember(media) {
        media?.studioName != null || media?.networkName != null
    }

    // Use stable modifiers
    val fullSizeModifier = remember { Modifier.fillMaxSize() }

    // Remember the image request to avoid recreating it on each recomposition
    val imageRequest = remember(backdropPath, media) {
        if (!backdropPath.isNullOrEmpty()) {
            ImageRequest.Builder(context)
                // Use smaller backdrop size for better performance
                .data("https://image.tmdb.org/t/p/w1280$backdropPath") // Instead of 'original'
                .memoryCacheKey("backdrop_$backdropPath")
                .diskCacheKey("backdrop_$backdropPath")
                .crossfade(true)
                .build()
        } else if (isSpecialCategory && media?.logoPath != null) {
            // If it's a special category with a logo path, use that instead. logoPath is a bare
            // TMDB path ("/abc.png"), like every other imagePath — handing it to Coil unprefixed
            // produced a schemeless URI that matched no fetcher, so the logo never loaded.
            ImageRequest.Builder(context)
                .data("https://image.tmdb.org/t/p/w500${media.logoPath}")
                .memoryCacheKey("backdrop_${media.logoPath}")
                .diskCacheKey("backdrop_${media.logoPath}")
                .crossfade(true)
                .build()
        } else null
    }

    Box(modifier = fullSizeModifier) {
        if (imageRequest != null) {
            // Only try to load image if we have a valid request
            AsyncImage(
                model = imageRequest,
                imageLoader = imageLoader,
                contentDescription = stringResource(R.string.mainScreen_mediaBackdrop),
                modifier = fullSizeModifier,
                contentScale = if (isLogo) ContentScale.Fit else ContentScale.Crop,
                alignment = if (isLogo) Alignment.Center else Alignment.TopCenter
            )
        } else {
            // Plain background if no image available - use a stable modifier
            Box(
                modifier = remember {
                    Modifier
                        .fillMaxSize()
                        .background(Color(0xFF121827))
                }
            )
        }

        // The gradient overlay is drawn by the caller, once, over the crossfade (BackdropScrim).
    }
}

internal val BACKDROP_SETTLE_DELAY = 250.milliseconds

internal val BackdropScrim = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF121827).copy(alpha = 0.5f),
        Color(0xFF121827).copy(alpha = 0.7f),
        Color(0xFF121827).copy(alpha = 0.9f),
        Color(0xFF121827)
    ),
    startY = 0f,
    endY = Float.POSITIVE_INFINITY
)

private val HeaderSecondary = Color(0xFFD1D5DB)
private val HEADER_TEXT_WIDTH = 510.dp // ends before the top bar icons

/** Darkens the left side behind the header text; gone before the middle of the artwork. */
internal val HeaderScrim = Brush.horizontalGradient(
    0f to Color(0xFF121827).copy(alpha = 0.9f),
    0.4f to Color(0xFF121827).copy(alpha = 0.75f),
    0.68f to Color(0xFF121827).copy(alpha = 0f)
)

internal fun headerYear(media: Media): String? =
    (if (media.mediaType == "movie") media.releaseDate else media.firstAirDate)
        ?.take(4)?.takeIf { it.length == 4 }

/** "Drama, Mystery  |  TMDB 78%", leaving out whatever is unknown. */
internal fun headerFacts(media: Media, genreNames: Map<Int, String>): String = listOfNotNull(
    media.genreIds.orEmpty().mapNotNull(genreNames::get).joinToString(", ").ifEmpty { null },
    media.voteAverage?.takeIf { it > 0 }?.let { "TMDB ${(it * 10).roundToInt()}%" }
).joinToString("  |  ")

@Composable
fun MediaDetailsArea(media: Media?, genreNames: Map<Int, String>, forceUpdate: Int = 0) {
    // Cache media ID for key comparison to minimize recompositions
    val mediaId = media?.id

    // Determine if this is a special category item (genre, studio, network)
    val isSpecialCategory = remember(media) {
        media?.genreName != null || media?.studioName != null || media?.networkName != null
    }

    // Get the category name if it's a special category
    val categoryName = remember(media) {
        when {
            media?.genreName != null -> media.genreName
            media?.studioName != null -> media.studioName
            media?.networkName != null -> media.networkName
            else -> null
        }
    }

    // Using key() to force recomposition only when these values change
    key(mediaId, forceUpdate) {
        if (BuildConfig.DEBUG) {
            Log.d(
                "MediaDetailsArea",
                "🖼️ Composing details area: media=${media?.title ?: media?.name}, forceUpdate=$forceUpdate"
            )
        }

        // Pre-compute the display title once for this composition
        val displayTitle = remember(media) {
            when {
                media == null -> ""
                isSpecialCategory -> categoryName ?: ""
                media.mediaType == "movie" -> media.title ?: ""
                else -> media.name ?: ""
            }
        }

        val boxModifier = remember {
            Modifier
                .fillMaxWidth()
                .height(MEDIA_DETAILS_AREA_HEIGHT)
                // The title line is centred on the top bar icons
                .padding(start = SCREEN_MARGIN, top = SCREEN_TOP_MARGIN + 7.dp)
        }

        // Create a stable column modifier that doesn't use align
        val columnModifier = remember {
            Modifier.width(HEADER_TEXT_WIDTH)
        }

        Box(modifier = boxModifier) {
            Column(
                modifier = columnModifier
                    .then(Modifier.align(Alignment.TopStart))
            ) {
                if (isSpecialCategory) {
                    // And show the category name as the subtitle
                    Text(
                        text = categoryName ?: "",
                        fontSize = 28.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    val year = media?.let(::headerYear)
                    val facts = media?.let { headerFacts(it, genreNames) }.orEmpty()
                    val measurer = rememberTextMeasurer()
                    val baseStyle = LocalTextStyle.current.copy(color = Color.White, fontWeight = FontWeight.Bold)
                    val maxWidth = with(LocalDensity.current) { HEADER_TEXT_WIDTH.roundToPx() }
                    fun title(size: Int) = buildAnnotatedString {
                        append(displayTitle)
                        if (year != null) {
                            val yearSize = (size * 18 / 28).coerceAtLeast(14).sp
                            withStyle(
                                SpanStyle(HeaderSecondary, fontSize = yearSize, fontWeight = FontWeight.Normal)
                            ) { append(" ($year)") }
                        }
                    }
                    // The largest size that keeps the title on one line, or null if none does
                    val oneLineSize = remember(displayTitle, year, maxWidth, baseStyle, measurer) {
                        (28 downTo 20 step 2).firstOrNull {
                            measurer.measure(title(it), baseStyle.copy(fontSize = it.sp), softWrap = false)
                                .size.width <= maxWidth
                        }
                    }
                    val titleSize = oneLineSize ?: 24
                    Text(
                        text = title(titleSize),
                        style = baseStyle,
                        fontSize = titleSize.sp,
                        // The same for every one-line title, so the text below doesn't move
                        lineHeight = if (oneLineSize != null) 34.sp else 29.sp,
                        maxLines = if (oneLineSize != null) 1 else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val status = media?.mediaInfo?.takeIf { it.effectiveStatus() != 0 }
                    Row(modifier = Modifier.padding(top = 1.dp)) {
                        if (status != null) StatusLabel(status, fontSize = 14.sp, lineHeight = 20.sp)
                        if (facts.isNotEmpty()) {
                            Text(
                                text = if (status != null) "  |  $facts" else facts,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = HeaderSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Text(
                        text = media?.overview ?: "",
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = Color(0xFFF3F4F6),
                        // The header height is fixed, so a second title line costs an overview line
                        maxLines = if (oneLineSize != null) 3 else 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
