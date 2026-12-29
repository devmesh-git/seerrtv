package ca.devmesh.seerrtv.ui.components

import android.content.Context
import android.util.Log
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.toPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import ca.devmesh.seerrtv.model.Collection
import ca.devmesh.seerrtv.model.Media
import ca.devmesh.seerrtv.model.MediaInfo
import ca.devmesh.seerrtv.model.Movie
import ca.devmesh.seerrtv.model.Person
import ca.devmesh.seerrtv.model.SearchResult
import ca.devmesh.seerrtv.model.TV
import ca.devmesh.seerrtv.model.activeDownloadProgress
import ca.devmesh.seerrtv.R
import coil3.compose.AsyncImage
import coil3.ImageLoader
import coil3.request.ImageRequest

/** Six posters fit between the home screen's side margins. */
internal val POSTER_WIDTH = 125.dp
internal val POSTER_HEIGHT = 173.dp
/** Space every card keeps around its poster, for the focus ring. */
internal val POSTER_INSET = 5.dp
/** A row of cards, with room below for the enlarged focused one. */
internal val POSTER_ROW_HEIGHT = 198.dp

/**
 * Universal media card component that can display any media type:
 * - Movies and TV shows (standard poster layout)
 * - People (circular profile images)
 * - Collections (collection poster layout)
 *
 * @param mediaContent The content to display, can be Media, SearchResult, or specific types
 * @param context Android context for image loading
 * @param imageLoader Coil3 image loader
 * @param isSelected Whether this card is currently selected/focused
 * @param cardHeight Height of the card
 * @param cardWidth Width of the card
 * @param showLabel Whether to show a text label below the card (for discovery screens)
 * @param modifier Optional modifier for the component
 */
@Composable
fun MediaCard(
    modifier: Modifier = Modifier,
    mediaContent: Any,
    context: Context,
    imageLoader: ImageLoader,
    isSelected: Boolean,
    cardHeight: Dp = POSTER_HEIGHT,
    cardWidth: Dp = POSTER_WIDTH,
    showLabel: Boolean = false,
    // Off where the screen already shows the full download bar beside the poster.
    showDownloadProgress: Boolean = true,
    // Off where the screen already names the type and status beside the poster.
    showBadges: Boolean = true
) {
    // State, not a delegated value: read inside graphicsLayer so the focus animation only
    // redraws the layer each frame instead of recomposing the whole card.
    val scale = animateFloatAsState(if (isSelected) 1.15f else 1.0f, label = "")
    
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
    ) {
        when (mediaContent) {
            // Handle Person type specifically
            is Person -> {
                PersonCard(
                    person = mediaContent,
                    context = context,
                    imageLoader = imageLoader,
                    isSelected = isSelected,
                    cardHeight = cardHeight,
                    cardWidth = cardWidth
                )
                
                if (showLabel) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = mediaContent.name,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            lineHeight = 12.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(cardWidth)
                    )
                }
            }
            
            // Handle SearchResult types (Movie, TV, Collection)
            is SearchResult -> {
                when (mediaContent) {
                    is Movie -> {
                        StandardMediaCard(
                            posterPath = mediaContent.posterPath,
                            title = mediaContent.title,
                            mediaType = "movie",
                            mediaInfo = mediaContent.mediaInfo,
                            context = context,
                            imageLoader = imageLoader,
                            isSelected = isSelected,
                            cardHeight = cardHeight,
                            cardWidth = cardWidth,
                            showDownloadProgress = showDownloadProgress,
                            showBadges = showBadges
                        )
                        
                        if (showLabel) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = mediaContent.title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 12.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(cardWidth)
                            )
                        }
                    }
                    
                    is TV -> {
                        StandardMediaCard(
                            posterPath = mediaContent.posterPath,
                            title = mediaContent.name,
                            mediaType = "tv",
                            mediaInfo = mediaContent.mediaInfo,
                            context = context,
                            imageLoader = imageLoader,
                            isSelected = isSelected,
                            cardHeight = cardHeight,
                            cardWidth = cardWidth,
                            showDownloadProgress = showDownloadProgress,
                            showBadges = showBadges
                        )
                        
                        if (showLabel) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = mediaContent.name,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 12.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(cardWidth)
                            )
                        }
                    }
                    
                    is Collection -> {
                        StandardMediaCard(
                            posterPath = mediaContent.posterPath,
                            title = mediaContent.name,
                            mediaType = "collection",
                            mediaInfo = mediaContent.mediaInfo,
                            context = context,
                            imageLoader = imageLoader,
                            isSelected = isSelected,
                            cardHeight = cardHeight,
                            cardWidth = cardWidth,
                            showDownloadProgress = showDownloadProgress,
                            showBadges = showBadges
                        )
                        
                        if (showLabel) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = mediaContent.name,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    lineHeight = 12.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(cardWidth)
                            )
                        }
                    }
                }
            }
            
            // Handle Media model (backward compatibility)
            is Media -> {
                StandardMediaCard(
                    posterPath = mediaContent.posterPath,
                    title = if (mediaContent.mediaType == "movie") mediaContent.title else mediaContent.name,
                    mediaType = mediaContent.mediaType,
                    mediaInfo = mediaContent.mediaInfo,
                    context = context,
                    imageLoader = imageLoader,
                    isSelected = isSelected,
                    cardHeight = cardHeight,
                    cardWidth = cardWidth,
                    showDownloadProgress = showDownloadProgress,
                    showBadges = showBadges
                )
                
                if (showLabel) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (mediaContent.mediaType == "movie") mediaContent.title.orEmpty() else mediaContent.name.orEmpty(),
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            lineHeight = 12.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(cardWidth)
                    )
                }
            }
            
            // Fallback for unknown types
            else -> {
                EmptyCard(
                    isSelected = isSelected,
                    cardHeight = cardHeight,
                    cardWidth = cardWidth
                )
            }
        }
    }
}

/**
 * Card specifically designed for Person display
 */
@Composable
private fun PersonCard(
    person: Person,
    context: Context,
    imageLoader: ImageLoader,
    isSelected: Boolean,
    cardHeight: Dp,
    cardWidth: Dp
) {
    Box(
        modifier = Modifier
            .padding(POSTER_INSET)
            .height(cardHeight)
            .width(cardWidth)
            .focusRing(isSelected, cornerRadius = 15.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(15.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        CardBackgroundBrush
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Image fills the entire card with rounded corners
                if (!person.profilePath.isNullOrBlank()) {
                    val personRequest = remember(person.profilePath) {
                        ImageRequest.Builder(context)
                            .data("https://image.tmdb.org/t/p/w300_and_h450_face${person.profilePath}")
                            .build()
                    }
                    AsyncImage(
                        model = personRequest,
                        contentDescription = stringResource(R.string.mediaDiscovery_personImage),
                        imageLoader = imageLoader,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    // Fallback for when no image is available
                    Box(
                        modifier = Modifier
                            .fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        // Calculate the avatar size as 70% of the smaller card dimension
                        val avatarSize = cardWidth.coerceAtMost(cardHeight) * 0.7f
                        // Ensure the avatar is always perfectly circular
                        Box(
                            modifier = Modifier
                                .size(avatarSize)
                                .clip(CircleShape)
                                .background(Color.Transparent), // Prevents any parent background bleed
                            contentAlignment = Alignment.Center
                        ) {
                            LetterAvatar(
                                name = person.name,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                
                // Add a subtle gradient overlay at the bottom for better visibility of badges
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            BadgeScrimBrush
                        )
                )
            }
        }
        
        // Add PERSON badge
        Box(
            modifier = Modifier
                .padding(8.dp)
                .background(Color(0xFF4A6572).copy(alpha = 0.8f), RoundedCornerShape(10.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp)
                .align(Alignment.TopStart)
        ) {
            Text(
                text = stringResource(R.string.common_personLabel),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

/**
 * Standard card for movies, TV shows, and collections
 */
@Composable
private fun StandardMediaCard(
    posterPath: String?,
    title: String?,
    mediaType: String,
    mediaInfo: MediaInfo?,
    context: Context,
    imageLoader: ImageLoader,
    isSelected: Boolean,
    cardHeight: Dp,
    cardWidth: Dp,
    showDownloadProgress: Boolean = true,
    showBadges: Boolean = true
) {
    var hasError by remember { mutableStateOf(false) }
    val hasImagePath = !posterPath.isNullOrBlank()
    
    Box(
        modifier = Modifier
            .padding(POSTER_INSET)
            .height(cardHeight)
            .width(cardWidth)
            .focusRing(isSelected, cornerRadius = 15.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(15.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        CardBackgroundBrush
                    )
            ) {
                if (hasImagePath) {
                    val posterRequest = remember(posterPath) {
                        ImageRequest.Builder(context)
                            .data("https://image.tmdb.org/t/p/w300_and_h450_face$posterPath")
                            .memoryCacheKey("poster_$posterPath")
                            .diskCacheKey("poster_$posterPath")
                            .build()
                    }
                    AsyncImage(
                        model = posterRequest,
                        contentDescription = stringResource(R.string.common_mediaPoster),
                        imageLoader = imageLoader,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        onError = { state ->
                            Log.e("MediaCard", "Error loading image for ${title ?: "Unknown"}: ${state.result}")
                            hasError = true
                        },
                        onLoading = { state ->
                            hasError = false
                        },
                        onSuccess = { state ->
                            hasError = false
                        }
                    )
                }
                
                // Only show text if there was no image path to begin with or if image failed to load
                if (!hasImagePath || hasError) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = title ?: stringResource(R.string.mediaDiscovery_noImage),
                            color = Color.White,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(8.dp),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        
        if (showBadges) {
            TypeBadge(
                mediaType = mediaType,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )
        }

        // Download progress: the same data the details screen shows, surfaced on the poster so
        // people find it without opening each title. 4K-only downloads get the 4K colour.
        val downloadProgress = if (showDownloadProgress) mediaInfo?.activeDownloadProgress() else null
        if (mediaInfo != null && downloadProgress != null) {
            DownloadProgressPill(
                progress = downloadProgress,
                is4kOnly = mediaInfo.downloadStatus.isEmpty(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
            )
        }

        if (showBadges && mediaInfo != null) {
            StatusIcon(
                mediaInfo = mediaInfo,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(21.dp)
            )
        }
    }
}

// Colours and pill shape follow Seerr's web cards; collections share the movie blue there too.
@Composable
private fun TypeBadge(mediaType: String, modifier: Modifier = Modifier) {
    val (fill, outline) = when (mediaType) {
        "movie", "collection" -> Color(0xE62563EB) to Color(0xFF3B82F6)
        "tv" -> Color(0xE69333EA) to Color(0xFFA855F7)
        else -> Color(0xE64B5563) to Color(0xFF9CA3AF)
    }
    val label = when (mediaType) {
        "movie" -> stringResource(R.string.common_movieLabel)
        "tv" -> stringResource(R.string.common_seriesLabel)
        "collection" -> stringResource(R.string.common_collectionLabel)
        else -> mediaType.uppercase()
    }
    Text(
        text = label,
        color = Color.White,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.5.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = modifier
            .background(fill, CircleShape)
            .border(1.dp, outline, CircleShape)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    )
}

@Composable
private fun DownloadProgressPill(progress: Float, is4kOnly: Boolean, modifier: Modifier = Modifier) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            // Solid, not translucent: it has to read over any poster from across the room.
            .background(Color(0xFF111827), RoundedCornerShape(8.dp))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .height(7.dp)
                .background(Color(0xFF4B5563), RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(
                        if (is4kOnly) Color(0xFF60A5FA) else Color(0xFF6964EE),
                        RoundedCornerShape(4.dp)
                    )
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "${(progress * 100).toInt()}%",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

/**
 * Fallback empty card when no valid content is provided
 */
@Composable
private fun EmptyCard(
    isSelected: Boolean,
    cardHeight: Dp,
    cardWidth: Dp
) {
    Box(
        modifier = Modifier
            .padding(POSTER_INSET)
            .height(cardHeight)
            .width(cardWidth)
            .focusRing(isSelected, cornerRadius = 15.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(15.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        CardBackgroundBrush
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.mediaDiscovery_noImage),
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}

@Composable
fun LetterAvatar(
    name: String?,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 36.sp
) {
    // Defensive: handle null, non-string, or malformed input
    val safeName = when (name) {
        null -> "?"
        else -> name
    }
    val initials = try {
        if (safeName.isBlank()) {
            "?"
        } else {
            val parts = safeName.trim().split(" ").filter { it.isNotBlank() }
            when {
                parts.size >= 2 && parts[0].isNotEmpty() && parts.last().isNotEmpty() ->
                    "${parts[0].first()}${parts.last().first()}".uppercase()
                parts.size == 1 && parts[0].length >= 2 ->
                    parts[0].take(2).uppercase()
                parts.size == 1 && parts[0].isNotEmpty() ->
                    parts[0].first().uppercase()
                else ->
                    "?"
            }
        }
    } catch (e: Exception) {
        Log.e("LetterAvatar", "Invalid name input: $name", e)
        "?"
    }

    // Use a more centered and balanced gradient for the background
    val background = LetterAvatarBrush

    // Render a circular avatar with shadow and border
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(CircleShape)
            .background(background, CircleShape)
            .semantics { contentDescription = safeName },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            style = TextStyle(
                shadow = Shadow(
                    color = Color.Black.copy(alpha = 0.35f),
                    offset = Offset(2f, 2f),
                    blurRadius = 6f
                )
            )
        )
    }
}

/**
 * The one status a title shows for its regular and 4K versions together, or 0 for none.
 * Priority: Blocklisted (6) > Available (5) > Partially Available (4) > Pending (2) > Requested (3) > Deleted (7).
 * Deleted is last: a title whose 4K copy was deleted is still available in HD.
 */
internal fun MediaInfo.effectiveStatus(): Int =
    listOf(6, 5, 4, 2, 3, 7).firstOrNull { status == it || status4k == it } ?: 0

private class StatusLook(
    val glyph: Path?,
    val fill: Color,
    val light: Color,
    val labelRes: Int,
    /** The glyph where there is no disc behind it. */
    val bareGlyph: Path? = glyph
)

private fun statusLook(status: Int): StatusLook? = when (status) {
    2 -> StatusLook(BellGlyph, Color(0xFFB77905), Color(0xFFFACC15), R.string.requestStatus_pending)
    3 -> StatusLook(ClockGlyph, Color(0xFF6366F1), Color(0xFFA5B4FC), R.string.common_requested, RoundClockGlyph)
    4 -> StatusLook(DashGlyph, Color(0xFF16A34A), Color(0xFF4ADE80), R.string.requestStatus_partiallyAvailable)
    5 -> StatusLook(CheckGlyph, Color(0xFF16A34A), Color(0xFF4ADE80), R.string.requestStatus_available)
    // No glyph: drawn with the eye-slash icon
    6 -> StatusLook(null, Color(0xFFEF4444), Color(0xFFFCA5A5), R.string.requestStatus_blacklisted)
    7 -> StatusLook(TrashGlyph, Color(0xFFDC2626), Color(0xFFFCA5A5), R.string.requestStatus_deleted)
    else -> null
}

@Composable
private fun StatusIcon(mediaInfo: MediaInfo, modifier: Modifier = Modifier) {
    val look = statusLook(mediaInfo.effectiveStatus()) ?: return
    if (look.glyph == null) CustomBlockedIcon(modifier)
    else StatusDisc(look.glyph, look.fill, look.light, look.labelRes, modifier)
}

/** The poster's status icon and its name, for the home header. Shows nothing for a title without a status. */
@Composable
internal fun StatusLabel(mediaInfo: MediaInfo, fontSize: TextUnit, lineHeight: TextUnit) {
    val look = statusLook(mediaInfo.effectiveStatus()) ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (look.bareGlyph == null) {
            Icon(AppIcons.VisibilityOff, contentDescription = null, tint = look.light, modifier = Modifier.size(14.dp))
        } else {
            Canvas(Modifier.size(14.dp)) { drawGlyph(look.bareGlyph, look.light, size.minDimension) }
        }
        Text(
            text = stringResource(look.labelRes),
            fontSize = fontSize,
            lineHeight = lineHeight,
            color = look.light,
            maxLines = 1,
            modifier = Modifier.padding(start = 4.dp)
        )
    }
}

// Glyphs on a 24x24 grid, drawn as strokes.
private fun glyph(pathData: String) = PathParser().parsePathString(pathData).toPath()
private val CheckGlyph = glyph("M5 12.5l4.5 4.5L19 7.5")
private val DashGlyph = glyph("M5 12h14")
private val BellGlyph = glyph("M6 17V11a6 6 0 0 1 12 0v6l1.5 1.5h-15z M10.5 21.5h3")
private val ClockGlyph = glyph("M12 5v7.5l4.5 3")
private val RoundClockGlyph = glyph("M2.5 12a9.5 9.5 0 1 0 19 0a9.5 9.5 0 1 0-19 0 M12 7v5.5l3.5 2")
private val TrashGlyph = glyph("M4.5 7h15 M9 7V4h6v3 M7 7l1 13h8l1-13")

@Composable
private fun StatusDisc(glyph: Path, fill: Color, outline: Color, labelRes: Int, modifier: Modifier) {
    val label = stringResource(labelRes)
    Canvas(modifier = modifier.semantics { contentDescription = label }) {
        val ring = 1.5.dp.toPx()
        drawCircle(fill)
        drawCircle(outline, radius = (size.minDimension - ring) / 2, style = Stroke(ring))
        drawGlyph(glyph, Color.White, size.minDimension * 0.62f)
    }
}

private fun DrawScope.drawGlyph(glyph: Path, color: Color, glyphSize: Float) {
    val unit = glyphSize / 24f
    translate((size.width - glyphSize) / 2, (size.height - glyphSize) / 2) {
        scale(unit, unit, pivot = Offset.Zero) {
            drawPath(glyph, color, style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun CustomCheckmarkIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val outerCircleColor = Color(0xFF4ADE80)
        val innerCircleColor = Color(0xFF22A555)
        val innerFillColor = Color(0xFFDCFCE7)
        val checkMarkColor = Color(0xFF22A657)
        val outerRadius = size.minDimension / 2
        val innerRadius = outerRadius * 0.85f
        val center = Offset(size.width / 2, size.height / 2)
        // Draw outer circle
        drawCircle(outerCircleColor, radius = outerRadius, center = center)
        // Draw inner circle
        drawCircle(innerCircleColor, radius = innerRadius, center = center)
        // Draw innermost fill
        drawCircle(innerFillColor, radius = innerRadius * 0.75f, center = center)
        // Draw checkMark
        val checkPath = Path().apply {
            moveTo(center.x - innerRadius * 0.4f, center.y)
            lineTo(center.x - innerRadius * 0.1f, center.y + innerRadius * 0.3f)
            lineTo(center.x + innerRadius * 0.4f, center.y - innerRadius * 0.3f)
        }
        drawPath(checkPath, checkMarkColor, style = Stroke(width = innerRadius * 0.15f))
    }
}

@Composable
internal fun CustomBlockedIcon(modifier: Modifier = Modifier) {
    // Mirrors Seerr's blocklisted badge (src/components/Common/StatusBadgeMini): a red-500 disc
    // with a white ring and a white eye-slash glyph. Only users allowed to see blocklisted titles
    // ever reach this badge — for everyone else the card is filtered out upstream by
    // [ca.devmesh.seerrtv.data.MediaVisibility].
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFFEF4444))
            .border(1.dp, Color.White, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppIcons.VisibilityOff,
            contentDescription = stringResource(R.string.requestStatus_blacklisted),
            tint = Color.White,
            modifier = Modifier.fillMaxSize(0.68f)
        )
    }
}

// Shared, immutable brushes: built once instead of per card on every recomposition.
private val CardBackgroundBrush = Brush.verticalGradient(
    colors = listOf(Color(0xFF1F2937), Color(0xFF111827))
)

private val BadgeScrimBrush = Brush.verticalGradient(
    colors = listOf(
        Color(0x00000000),
        Color(0x99000000)
    ),
    startY = 0f,
    endY = 300f
)

private val LetterAvatarBrush = Brush.linearGradient(
    colors = listOf(
        Color(0xFF4A6572), // blue-gray
        Color(0xFF3370FF), // vibrant blue
        Color(0xFF9D29BC)  // purple accent
    ),
    start = Offset(0.2f, 0.2f),
    end = Offset(200f, 200f)
)
