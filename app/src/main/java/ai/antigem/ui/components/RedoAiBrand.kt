package ai.antigem.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import java.util.Calendar

/**
 * Redo AI's bespoke fusion emblem combining three iconic AI design languages:
 * - Warm radiant terracotta petals (Claude-inspired warmth)
 * - Continuous interlocking ribbon arcs (ChatGPT-inspired geometric knot)
 * - Luminous 4-point sparkle core (Gemini-inspired clarity)
 */
@Composable
fun RedoAiStarburst(
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFD97757)
) {
    val petalLight = Color(0xFFF0A27A)
    val petalDeep = Color(0xFFC6613F)
    val cream = Color(0xFFFAF9F5)
    val champagne = Color(0xFFF3CEB3)
    val darkCore = Color(0xFF1B1614)

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val r = minOf(size.width, size.height) * 0.46f

        // Layer 1: 6 warm radiant outer petals
        val petal = Path().apply {
            moveTo(cx, cy - r)
            cubicTo(cx + r * 0.16f, cy - r, cx + r * 0.24f, cy - r * 0.78f, cx + r * 0.18f, cy - r * 0.56f)
            lineTo(cx + r * 0.08f, cy - r * 0.24f)
            quadraticTo(cx, cy - r * 0.16f, cx - r * 0.08f, cy - r * 0.24f)
            lineTo(cx - r * 0.18f, cy - r * 0.56f)
            cubicTo(cx - r * 0.24f, cy - r * 0.78f, cx - r * 0.16f, cy - r, cx, cy - r)
            close()
        }
        val petalBrush = Brush.verticalGradient(
            colors = listOf(petalLight, color, petalDeep),
            startY = cy - r,
            endY = cy - r * 0.2f
        )
        for (i in 0 until 6) {
            rotate(degrees = i * 60f, pivot = Offset(cx, cy)) {
                drawPath(petal, brush = petalBrush)
            }
        }

        // Layer 2: 3 interlocking geometric ribbon arcs (continuous knot symmetry)
        val arcPath = Path().apply {
            moveTo(cx, cy - r * 0.68f)
            cubicTo(
                cx + r * 0.34f, cy - r * 0.68f,
                cx + r * 0.54f, cy - r * 0.44f,
                cx + r * 0.44f, cy - r * 0.16f
            )
            cubicTo(
                cx + r * 0.36f, cy + r * 0.12f,
                cx + r * 0.12f, cy + r * 0.16f,
                cx, cy + r * 0.16f
            )
        }
        val strokeW = (r * 0.085f).coerceAtLeast(1.4f)
        for (i in 0 until 3) {
            rotate(degrees = 30f + i * 120f, pivot = Offset(cx, cy)) {
                drawPath(
                    arcPath,
                    color = if (i == 1) champagne else cream,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }

        // Subtle dark contrast disc behind the central star
        drawCircle(color = darkCore, radius = r * 0.40f, center = Offset(cx, cy))

        // Layer 3: Sharp luminous 4-point sparkle core
        val starR = r * 0.38f
        val innerR = r * 0.095f
        val star = Path().apply {
            moveTo(cx, cy - starR)
            cubicTo(cx + innerR * 0.5f, cy - innerR, cx + innerR, cy - innerR * 0.5f, cx + starR, cy)
            cubicTo(cx + innerR, cy + innerR * 0.5f, cx + innerR * 0.5f, cy + innerR, cx, cy + starR)
            cubicTo(cx - innerR * 0.5f, cy + innerR, cx - innerR, cy + innerR * 0.5f, cx - starR, cy)
            cubicTo(cx - innerR, cy - innerR * 0.5f, cx - innerR * 0.5f, cy - innerR, cx, cy - starR)
            close()
        }
        drawPath(
            star,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFFBF6), petalLight),
                start = Offset(cx - starR, cy - starR),
                end = Offset(cx + starR, cy + starR)
            )
        )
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
