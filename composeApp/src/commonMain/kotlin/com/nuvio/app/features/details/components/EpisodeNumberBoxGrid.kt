package com.nuvio.app.features.details.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.nuvio.app.core.ui.tvFocusOutline
import com.nuvio.app.features.details.MetaVideo

private val BoxBase = Color(0xFF34363D)
private val BoxCurrent = Color(0xFFE50914)
private val BoxFiller = Color(0xFFF5C518)

/**
 * Numbered episode boxes for long shows (Naruto, One Piece...): one box per episode with
 * its absolute number; watched, current (red) and filler (yellow) states; name on hover.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EpisodeNumberBoxGrid(
    episodes: List<MetaVideo>,
    numberOf: (MetaVideo) -> Int?,
    isWatched: (MetaVideo) -> Boolean,
    isCurrent: (MetaVideo) -> Boolean,
    isFiller: (MetaVideo) -> Boolean,
    onClick: (MetaVideo) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val boxWidth = if (maxWidth < 600.dp) 56.dp else 64.dp
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            episodes.forEach { video ->
                EpisodeNumberBox(
                    video = video,
                    number = numberOf(video) ?: video.episode ?: 0,
                    width = boxWidth,
                    watched = isWatched(video),
                    current = isCurrent(video),
                    filler = isFiller(video),
                    onClick = { onClick(video) },
                )
            }
        }
    }
}

@Composable
private fun EpisodeNumberBox(
    video: MetaVideo,
    number: Int,
    width: androidx.compose.ui.unit.Dp,
    watched: Boolean,
    current: Boolean,
    filler: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val shape = RoundedCornerShape(8.dp)
    val textColor = when {
        current -> Color.White
        filler -> Color(0xFF1B1600)
        watched -> Color.White
        hovered -> Color.White
        else -> Color(0xFFA5A8B0)
    }
    Box(
        modifier = Modifier
            .width(width)
            .height(52.dp)
            .clip(shape)
            .then(
                when {
                    current -> Modifier.background(BoxCurrent)
                    filler && watched -> Modifier.background(Brush.linearGradient(listOf(Color(0xFFC79F12), Color(0xFF8F7310))))
                    filler -> Modifier.background(BoxFiller)
                    watched -> Modifier.background(Brush.linearGradient(listOf(Color(0xFF6E5A4B), Color(0xFF4F4440))))
                    hovered -> Modifier.background(Color(0xFF45484F))
                    else -> Modifier.background(BoxBase)
                },
            )
            .then(if (current && filler) Modifier.border(3.dp, BoxFiller, shape) else Modifier)
            .tvFocusOutline(8.dp, strokeWidth = 2.dp)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = number.takeIf { it > 0 }?.toString() ?: "•",
            color = textColor,
            fontSize = 17.sp,
            fontWeight = if (current || watched || filler) FontWeight.Bold else FontWeight.SemiBold,
        )
        if (hovered) {
            EpisodeHoverTip(video = video, filler = filler)
        }
    }
}

@Composable
private fun EpisodeHoverTip(video: MetaVideo, filler: Boolean) {
    val code = listOfNotNull(
        if (video.season != null && video.episode != null) "S${video.season}E${video.episode}" else null,
        if (filler) "FILLER" else null,
    ).joinToString(" · ")
    Popup(popupPositionProvider = AboveAnchorPositionProvider) {
        Column(
            modifier = Modifier
                .widthIn(max = 280.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xF5141414))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (code.isNotEmpty()) {
                Text(code, color = Color(0xFFB3B3B3), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Text(
                text = video.title.ifBlank { code },
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Centres the tooltip above the hovered box (below it when there is no room above). */
private object AboveAnchorPositionProvider : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val x = (anchorBounds.left + (anchorBounds.width - popupContentSize.width) / 2)
            .coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
        val above = anchorBounds.top - popupContentSize.height - 8
        val y = if (above >= 0) above else anchorBounds.bottom + 8
        return IntOffset(x, y)
    }
}
