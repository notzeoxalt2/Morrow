package com.nuvio.app

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val TvSidebarCollapsedWidth: Dp = 84.dp
private val TvSidebarExpandedWidth: Dp = 280.dp

internal data class TvSidebarItem(
    val label: String,
    val icon: ImageVector,
    val selected: Boolean,
    val onClick: () -> Unit,
)

internal fun tvSidebarIconFor(label: String): ImageVector = when (label.lowercase()) {
    "search" -> Icons.Filled.Search
    "home" -> Icons.Filled.Home
    "tv shows", "shows" -> Icons.Filled.Tv
    "movies" -> Icons.Filled.Movie
    "anime" -> Icons.Filled.AutoAwesome
    "settings", "profile" -> Icons.Filled.Settings
    else -> Icons.Filled.Add
}

/**
 * Netflix TV-style navigation: a slim icon rail on the left that expands with labels
 * (and darkens the screen edge) while it holds D-pad focus.
 */
@Composable
internal fun TvNetflixSidebar(
    items: List<TvSidebarItem>,
    profileContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focusedCount by remember { mutableIntStateOf(0) }
    val expanded = focusedCount > 0
    val width by animateDpAsState(
        targetValue = if (expanded) TvSidebarExpandedWidth else TvSidebarCollapsedWidth,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "tv_sidebar_width",
    )
    val labelAlpha by animateFloatAsState(if (expanded) 1f else 0f, tween(160), label = "tv_sidebar_labels")

    Box(
        modifier = modifier
            .fillMaxHeight()
            .width(width)
            .background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = if (expanded) 0.96f else 0.82f),
                    0.7f to Color.Black.copy(alpha = if (expanded) 0.85f else 0.4f),
                    1f to Color.Transparent,
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .focusGroup()
                .padding(top = 36.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.padding(start = 20.dp, bottom = 28.dp)) { profileContent() }
            items.forEach { item ->
                TvSidebarRow(
                    item = item,
                    labelAlpha = labelAlpha,
                    onFocusChanged = { focused -> focusedCount = (focusedCount + if (focused) 1 else -1).coerceAtLeast(0) },
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun TvSidebarRow(
    item: TvSidebarItem,
    labelAlpha: Float,
    onFocusChanged: (Boolean) -> Unit,
) {
    var focused by remember { mutableIntStateOf(0) }
    val isFocused = focused == 1
    val tint = when {
        isFocused -> Color.Black
        item.selected -> Color.White
        else -> Color(0xFF9A9A9A)
    }
    Row(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (isFocused) Color.White else Color.Transparent)
            .onFocusChanged { state ->
                val now = if (state.isFocused) 1 else 0
                if (now != focused) {
                    focused = now
                    onFocusChanged(state.isFocused)
                }
            }
            .clickable(onClick = item.onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Red marker for the current section (hidden while the row is focused).
        Box(
            Modifier
                .width(3.dp)
                .height(22.dp)
                .background(
                    if (item.selected && !isFocused) Color(0xFFE50914) else Color.Transparent,
                    RoundedCornerShape(2.dp),
                ),
        )
        Spacer(Modifier.width(10.dp))
        Icon(item.icon, contentDescription = item.label, tint = tint, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(20.dp))
        Text(
            text = item.label,
            color = tint,
            fontSize = 19.sp,
            fontWeight = if (item.selected || isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.graphicsLayer { alpha = labelAlpha },
        )
    }
}
