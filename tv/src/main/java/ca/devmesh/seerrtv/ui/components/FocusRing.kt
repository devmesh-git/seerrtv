package ca.devmesh.seerrtv.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val FocusRingStroke = 2.5.dp
private val FocusRingGapColor = Color(0xFF0B0F19)

/**
 * White ring just outside the element, separated from it by a dark gap so it stays visible on
 * light posters and buttons. Draws 5dp beyond the bounds: leave that much room around it.
 */
fun Modifier.focusRing(isFocused: Boolean, cornerRadius: Dp): Modifier =
    if (!isFocused) this else drawWithContent {
        drawContent()
        drawRing(FocusRingGapColor, outset = FocusRingStroke / 2, cornerRadius)
        drawRing(Color.White, outset = FocusRingStroke * 1.5f, cornerRadius)
    }

private fun DrawScope.drawRing(color: Color, outset: Dp, cornerRadius: Dp) {
    val o = outset.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(-o, -o),
        size = Size(size.width + 2 * o, size.height + 2 * o),
        cornerRadius = CornerRadius(cornerRadius.toPx() + o),
        style = Stroke(FocusRingStroke.toPx())
    )
}
