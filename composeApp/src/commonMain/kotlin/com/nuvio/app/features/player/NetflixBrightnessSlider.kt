package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** Netflix phone player: sun icon above a thin vertical brightness bar on the left edge. */
@Composable
internal fun NetflixBrightnessSlider(
    controller: PlayerGestureController,
    modifier: Modifier = Modifier,
) {
    var level by remember(controller) { mutableFloatStateOf((controller.currentBrightness() ?: 0.5f).coerceIn(0f, 1f)) }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.LightMode,
            contentDescription = "Brightness",
            tint = Color.White,
            modifier = Modifier.size(26.dp),
        )
        // Wide invisible touch area around a 4 dp bar.
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(130.dp)
                .pointerInput(controller) {
                    detectVerticalDragGestures { change, dragAmount ->
                        change.consume()
                        val next = (level - dragAmount / size.height).coerceIn(0f, 1f)
                        level = controller.setBrightness(next) ?: next
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.35f)),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(level.coerceIn(0.02f, 1f))
                        .background(Color.White),
                )
            }
        }
    }
}
