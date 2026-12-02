package com.nuvio.app.core.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Netflix-style loading arc: a red ~270 degree sweep that fades at its tail and spins. */
@Composable
fun NetflixSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    color: Color = Color(0xFFE50914),
    strokeWidth: Dp = 4.dp,
) {
    val rotation by rememberInfiniteTransition(label = "netflix_spinner").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing)),
        label = "netflix_spinner_rotation",
    )
    Canvas(modifier = modifier.size(size)) {
        val stroke = strokeWidth.toPx()
        val brush = Brush.sweepGradient(
            0f to color.copy(alpha = 0f),
            0.75f to color,
            0.76f to color.copy(alpha = 0f),
            1f to color.copy(alpha = 0f),
        )
        rotate(rotation) {
            drawArc(
                brush = brush,
                startAngle = 0f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
    }
}
