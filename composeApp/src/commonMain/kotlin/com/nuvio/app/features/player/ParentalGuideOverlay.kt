package com.nuvio.app.features.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.core.ui.accentBrush
import kotlinx.coroutines.delay

private val ParentalGuideRowHeight = 18.dp
private val ParentalGuideRowGap = 2.dp

@Composable
internal fun ParentalGuideOverlay(
    warnings: List<ParentalWarning>,
    isVisible: Boolean,
    onAnimationComplete: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 32.dp, top = 24.dp),
) {
    if (warnings.isEmpty()) return

    val count = warnings.size
    val totalLineHeight = (ParentalGuideRowHeight.value * count) +
        (ParentalGuideRowGap.value * (count - 1))
    val guideAccentBrush = MaterialTheme.themePalette.accentBrush()

    val containerAlpha = remember { Animatable(0f) }
    val lineHeightFraction = remember { Animatable(0f) }
    val itemAlphas = remember(count) { List(count) { Animatable(0f) } }
    var animating by remember { mutableStateOf(false) }

    LaunchedEffect(isVisible) {
        if (isVisible && !animating) {
            animating = true

            containerAlpha.animateTo(1f, tween(300))
            lineHeightFraction.animateTo(1f, tween(400, easing = FastOutSlowInEasing))

            for (i in 0 until count) {
                delay(80)
                itemAlphas[i].animateTo(1f, tween(200))
            }

            delay(5000)

            for (i in (count - 1) downTo 0) {
                delay(60)
                itemAlphas[i].animateTo(0f, tween(150))
            }

            delay(100)
            lineHeightFraction.animateTo(0f, tween(300, easing = FastOutSlowInEasing))

            delay(200)
            containerAlpha.animateTo(0f, tween(200))

            animating = false
            onAnimationComplete()
        } else if (!isVisible && animating) {
            for (i in (count - 1) downTo 0) {
                itemAlphas[i].snapTo(0f)
            }
            lineHeightFraction.snapTo(0f)
            containerAlpha.snapTo(0f)
            animating = false
            onAnimationComplete()
        }
    }

    if (containerAlpha.value <= 0f) return

    // Netflix style: a red bar, "RATED 18+" in bold, and the main reasons in lower case below.
    val topSeverity = warnings.first().severity.lowercase()
    val age = when {
        "severe" in topSeverity -> "18+"
        "moderate" in topSeverity -> "16+"
        else -> "13+"
    }
    val reasons = warnings
        .filter { it.severity.lowercase().let { s -> "severe" in s || "moderate" in s } }
        .ifEmpty { warnings.take(1) }
        .joinToString(", ") { it.label.lowercase() }
    Row(
        modifier = modifier
            .alpha(containerAlpha.value)
            .padding(contentPadding)
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight(lineHeightFraction.value.coerceIn(0.01f, 1f))
                .background(Color(0xFFE50914)),
        )
        Column(
            modifier = Modifier
                .padding(start = 10.dp)
                .alpha(itemAlphas.firstOrNull()?.value ?: 1f),
        ) {
            Text(
                text = "RATED $age",
                fontSize = 15.sp,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = reasons,
                fontSize = 13.sp,
                color = Color.White,
                fontWeight = FontWeight.Normal,
            )
        }
    }
}
