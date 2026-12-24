package ai.antigem.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import java.util.Calendar

/**
 * Redo AI's original geometric brand emblem:
 * A precision architectural "R" monogram embraced by an open circular return arc
 * ("Redo" = iterate, refine, elevate). Drawn cleanly as vector geometry at any size.
 */
@Composable
fun RedoAiStarburst(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFFF7A45)
) {
    val arcStart = Color(0xFFFFB38A)
    val arcEnd = Color(0xFFFF6B3D)
    val ivory = Color(0xFFFAF8F5)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = minOf(w, h)
        val ox = (w - s) / 2f
        val oy = (h - s) / 2f
        fun px(v: Float) = ox + s * (v / 108f)
        fun py(v: Float) = oy + s * (v / 108f)
        fun ps(v: Float) = (s * (v / 108f)).coerceAtLeast(1.2f)

        // Outer open orbital return arc
        val arcR = ps(26f)
        val cx = px(54f)
        val cy = py(54f)
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(arcStart, arcEnd),
                start = Offset(px(28f), py(28f)),
                end = Offset(px(80f), py(76f))
            ),
            startAngle = 148f,
            sweepAngle = 258f,
            useCenter = false,
            topLeft = Offset(cx - arcR, cy - arcR),
            size = Size(arcR * 2f, arcR * 2f),
            style = Stroke(width = ps(4.8f), cap = StrokeCap.Round)
        )

        // Crisp return chevron tip
        val chevron = Path().apply {
            moveTo(px(27.5f), py(32.5f))
            lineTo(px(33.5f), py(37.5f))
            lineTo(px(39f), py(31f))
        }
        drawPath(
            chevron,
            color = arcStart,
            style = Stroke(width = ps(4.4f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Architectural "R" stem & bowl
        val rStroke = ps(7.2f)
        val rPath = Path().apply {
            moveTo(px(43f), py(72f))
            lineTo(px(43f), py(36f))
            lineTo(px(57f), py(36f))
            cubicTo(px(65.5f), py(36f), px(69f), py(40.5f), px(69f), py(46.5f))
            cubicTo(px(69f), py(52.5f), px(65.5f), py(56.5f), px(57f), py(56.5f))
            lineTo(px(43f), py(56.5f))
        }
        drawPath(
            rPath,
            color = ivory,
            style = Stroke(width = rStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Forward dynamic diagonal leg
        drawLine(
            brush = Brush.linearGradient(
                colors = listOf(ivory, color),
                start = Offset(px(54.5f), py(56.5f)),
                end = Offset(px(67.5f), py(72f))
            ),
            start = Offset(px(54.5f), py(56.5f)),
            end = Offset(px(67.5f), py(72f)),
            strokeWidth = rStroke,
            cap = StrokeCap.Round
        )

        // Inner pivot dot
        drawCircle(
            color = color,
            radius = ps(3.6f),
            center = Offset(px(54f), py(46.5f))
        )
    }
}

/** Warm editorial time-of-day greeting for empty chat screens. */
@Composable
fun rememberRedoGreeting(): String = remember {
    when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..21 -> "Good evening"
        else -> "How can I help you tonight?"
    }
}
