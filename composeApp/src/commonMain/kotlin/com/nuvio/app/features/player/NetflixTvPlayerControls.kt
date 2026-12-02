package com.nuvio.app.features.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val NetflixRed = Color(0xFFE50914)

/**
 * Netflix TV player chrome: title bottom-left, a focusable timeline (Left/Right
 * scrub 10 s), and a row of round buttons that show their label when focused.
 * No centre +/-10 buttons; the remote does that.
 */
@Composable
internal fun NetflixTvPlayerControls(
    title: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    visible: Boolean,
    onBack: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onResizeModeClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    onQualityClick: (() -> Unit)?,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    onNextEpisodeClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (!visible) return
    val timelineFocus = remember { FocusRequester() }
    val firstButtonFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(60)
        runCatching { timelineFocus.requestFocus() }
    }

    Box(modifier.fillMaxSize()) {
        // Netflix TV: strong bottom fade, light top fade.
        Box(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.6f)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.45f to Color.Black.copy(alpha = 0.55f),
                        1f to Color.Black.copy(alpha = 0.95f),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 72.dp)
                .padding(bottom = 40.dp),
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (seasonNumber != null && episodeNumber != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        append("S").append(seasonNumber).append(":E").append(episodeNumber)
                        if (!episodeTitle.isNullOrBlank()) append("  ").append(episodeTitle)
                    },
                    color = Color(0xFFBDBDBD),
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(22.dp))
            NetflixTvTimeline(
                durationMs = playbackSnapshot.durationMs,
                positionMs = displayedPositionMs,
                focusRequester = timelineFocus,
                downFocus = firstButtonFocus,
                onSeekBack = onSeekBack,
                onSeekForward = onSeekForward,
                onTogglePlayback = onTogglePlayback,
            )
            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                NetflixTvRoundButton(
                    icon = if (playbackSnapshot.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    label = if (playbackSnapshot.isPlaying) "Pause" else "Play",
                    onClick = onTogglePlayback,
                    modifier = Modifier.focusRequester(firstButtonFocus),
                )
                if (onEpisodesClick != null) {
                    NetflixTvRoundButton(Icons.Rounded.VideoLibrary, "Episodes", onEpisodesClick)
                }
                NetflixTvRoundButton(Icons.Rounded.Subtitles, "Audio & Subtitles", onSubtitleClick)
                NetflixTvRoundButton(Icons.Filled.Speed, "Playback Speed", onSpeedClick)
                if (onSourcesClick != null) {
                    NetflixTvRoundButton(Icons.Rounded.Cloud, "Sources", onSourcesClick)
                }
                if (onQualityClick != null) {
                    NetflixTvRoundButton(Icons.Rounded.Tune, "Quality", onQualityClick)
                }
                NetflixTvRoundButton(Icons.Rounded.AspectRatio, "Fit", onResizeModeClick)
                if (onNextEpisodeClick != null) {
                    NetflixTvRoundButton(Icons.Rounded.SkipNext, "Next Episode", onNextEpisodeClick)
                }
            }
        }
    }
}

@Composable
private fun NetflixTvTimeline(
    durationMs: Long,
    positionMs: Long,
    focusRequester: FocusRequester,
    downFocus: FocusRequester,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onTogglePlayback: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val thumbScale by animateFloatAsState(if (focused) 1f else 0.5f, tween(120), label = "tv_thumb")
    Row(verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(28.dp)
                .focusRequester(focusRequester)
                .focusProperties { down = downFocus }
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionLeft -> { onSeekBack(); true }
                        Key.DirectionRight -> { onSeekForward(); true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { onTogglePlayback(); true }
                        else -> false
                    }
                }
                .focusable(),
            contentAlignment = Alignment.CenterStart,
        ) {
            val barHeight = if (focused) 5.dp else 3.dp
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.3f)),
            )
            Box(
                Modifier
                    .fillMaxWidth(progress)
                    .height(barHeight)
                    .clip(RoundedCornerShape(3.dp))
                    .background(NetflixRed),
            )
            if (focused) {
                val thumb = 20.dp * thumbScale
                Box(
                    Modifier
                        .padding(start = (maxWidth - thumb) * progress)
                        .size(thumb)
                        .background(NetflixRed, CircleShape),
                )
            }
        }
        Spacer(Modifier.width(20.dp))
        Text(
            text = formatPlaybackTime((durationMs - positionMs).coerceAtLeast(0L)),
            color = Color.White,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun NetflixTvRoundButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    val content = if (focused) Color.Black else Color.White.copy(alpha = 0.9f)
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (focused) Color.White else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = label, tint = content, modifier = Modifier.size(26.dp))
        if (showLabel) {
            Spacer(Modifier.width(10.dp))
            Text(
                label,
                color = content,
                fontSize = 18.sp,
                fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}
