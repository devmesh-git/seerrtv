package ca.devmesh.seerrtv.ui

import ca.devmesh.seerrtv.ui.components.POSTER_HEIGHT
import ca.devmesh.seerrtv.ui.components.POSTER_WIDTH
import ca.devmesh.seerrtv.ui.components.POSTER_INSET
import ca.devmesh.seerrtv.ui.components.POSTER_ROW_HEIGHT
import ca.devmesh.seerrtv.ui.components.SCREEN_MARGIN
import android.content.Context
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.devmesh.seerrtv.R
import ca.devmesh.seerrtv.viewmodel.MediaCategory
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*

// Placeholders shown while home-screen rows load.

@Composable
fun CategoryPlaceholder(category: MediaCategory, context: Context) {
    Column {
        // Cache the category title string since it won't change
        val title = remember(category) { context.getString(category.titleResId) }

        // Explicitly show the category title in the placeholder
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(start = SCREEN_MARGIN, end = SCREEN_MARGIN, bottom = 15.dp)
        )

        Box(modifier = Modifier.height(POSTER_ROW_HEIGHT)) { MediaRowPlaceholder() }
    }
}

@Composable
fun MediaRowPlaceholder(
    showProgressIndicator: Boolean = false
) {
    if (showProgressIndicator) {
        // Cache the gradient and the entire placeholder UI to prevent 
        // recompositions from recreating the same UI elements
        val loadingPlaceholder = remember {
            @Composable {
                val gradientBrush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF1F2937),
                        Color(0xFF111827)
                    )
                )

                // Animation for the loading card
                val infiniteTransition = rememberInfiniteTransition(label = "loading_pulse")
                val alpha by infiniteTransition.animateFloat(
                    initialValue = 0.6f,
                    targetValue = 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(600),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "loading_alpha"
                )

                Box(
                    modifier = Modifier
                        .padding(start = SCREEN_MARGIN, top = POSTER_INSET)
                        .width(160.dp)
                        .height(POSTER_HEIGHT)
                        .background(
                            brush = gradientBrush,
                            shape = RoundedCornerShape(15.dp)
                        )
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = alpha * 0.3f),
                            shape = RoundedCornerShape(15.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(48.dp),
                            color = Color.White,
                            strokeWidth = 4.dp
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.common_loadingMore),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.mainScreen_loading_pleaseWait),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        loadingPlaceholder()
    } else {
        // Create the placeholder items once since they don't change
        val placeholderItems = remember {
            @Composable {
                LazyRow(
                    contentPadding = PaddingValues(start = SCREEN_MARGIN, end = SCREEN_MARGIN, top = POSTER_INSET),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.height(POSTER_ROW_HEIGHT)
                ) {
                    items(8) { MediaCardPlaceholder(modifier = Modifier.width(POSTER_WIDTH)) }
                }
            }
        }
        placeholderItems()
    }
}

@Composable
fun MediaCardPlaceholder(modifier: Modifier = Modifier) {
    // Create the gradient brush once
    val gradientBrush = remember {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF1F2937), Color(0xFF111827))
        )
    }

    Box(
        modifier = modifier
            .height(POSTER_HEIGHT)
            .background(
                brush = gradientBrush,
                shape = RoundedCornerShape(15.dp)
            )
    )
}
