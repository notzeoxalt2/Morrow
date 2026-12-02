package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.tvFocusOutline
import kotlin.math.abs

internal val NetflixPlaybackSpeeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/**
 * Netflix-style playback speed picker: a horizontal line with one stop per speed,
 * the active stop drawn as a larger red dot, labels underneath, X to close.
 */
@Composable
internal fun NetflixSpeedPanel(
    visible: Boolean,
    currentSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    PlayerOverlayScaffold(
        visible = visible,
        onDismiss = onDismiss,
        overlayTint = Color.Black.copy(alpha = 0.82f),
    ) {
        val consumeClicks = remember { MutableInteractionSource() }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = consumeClicks, indication = null, onClick = {}),
        ) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Playback Speed",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
                )
                Spacer(Modifier.height(36.dp))
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    // Equal-width stops; the rail runs from the first dot to the last.
                    val halfStop = maxWidth / (NetflixPlaybackSpeeds.size * 2)
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 11.dp, start = halfStop, end = halfStop)
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(Color.White.copy(alpha = 0.45f)),
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        NetflixPlaybackSpeeds.forEach { speed ->
                            val selected = abs(speed - currentSpeed) < 0.01f
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.small)
                                    .tvFocusOutline(8.dp, strokeWidth = 2.dp)
                                    .clickable { onSpeedSelected(speed) }
                                    .padding(horizontal = 6.dp, vertical = 0.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                                    Box(
                                        Modifier
                                            .size(if (selected) 24.dp else 12.dp)
                                            .background(
                                                if (selected) Color(0xFFE50914) else Color.White,
                                                CircleShape,
                                            ),
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    text = speedLabel(speed),
                                    color = if (selected) Color.White else Color(0xFFB3B3B3),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 15.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 14.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .tvFocusOutline(22.dp, strokeWidth = 2.dp)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(30.dp))
            }
        }
    }
}

private fun speedLabel(speed: Float): String = when (speed) {
    1f -> "1x (Normal)"
    else -> {
        val text = speed.toString().trimEnd('0').trimEnd('.')
        "${text}x"
    }
}
