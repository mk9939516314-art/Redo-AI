package ai.antigem.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import java.util.Calendar

/**
 * Redo AI's warm terracotta starburst emblem, inspired by Claude's editorial mark.
 * Drawn as crisp vector geometry at any size with zero raster artifacts.
 */
@Composable
fun RedoAiStarburst(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFD97757)
) {
    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val outer = minOf(size.width, size.height) * 0.46f
        val inner = outer * 0.14f
        val halfBase = outer * 0.055f
        val halfTip = outer * 0.09f
        val rayCount = 12
        val ray = Path().apply {
            moveTo(cx - halfBase, cy - inner)
            lineTo(cx - halfTip, cy - outer * 0.86f)
            quadraticTo(cx, cy - outer, cx + halfTip, cy - outer * 0.86f)
            lineTo(cx + halfBase, cy - inner)
            close()
        }
        for (i in 0 until rayCount) {
            val scale = if (i % 2 == 0) 1f else 0.82f
            rotate(degrees = i * (360f / rayCount), pivot = Offset(cx, cy)) {
                if (scale == 1f) {
                    drawPath(ray, color = color)
                } else {
                    val shorterRay = Path().apply {
                        moveTo(cx - halfBase * 0.9f, cy - inner)
                        lineTo(cx - halfTip * 0.85f, cy - outer * 0.86f * scale)
                        quadraticTo(cx, cy - outer * scale, cx + halfTip * 0.85f, cy - outer * 0.86f * scale)
                        lineTo(cx + halfBase * 0.9f, cy - inner)
                        close()
                    }
                    drawPath(shorterRay, color = color)
                }
            }
        }
        drawCircle(color = color, radius = inner * 1.15f, center = Offset(cx, cy))
    }
}

/** Claude-style warm time-of-day greeting for empty chat screens. */
@Composable
fun rememberRedoGreeting(): String = remember {
    when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "How can I help you tonight?"
    }
}
