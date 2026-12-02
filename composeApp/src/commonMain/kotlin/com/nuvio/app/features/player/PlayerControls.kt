package com.nuvio.app.features.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContent
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.MoreVert
import com.nuvio.app.core.ui.NuvioLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.AppIconResource
import com.nuvio.app.core.ui.NuvioBackButton
import com.nuvio.app.core.ui.themePalette
import com.nuvio.app.core.ui.accentBrush
import com.nuvio.app.core.ui.appIconPainter
import com.nuvio.app.core.ui.gradientMask
import com.nuvio.app.core.ui.nuvioTypeScale
import com.nuvio.app.isDesktop
import com.nuvio.app.isIos
import com.nuvio.app.isTv
import nuvio.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.painterResource
import com.nuvio.app.core.ui.tvFocusOutline

@Composable
internal fun PlayerControlsShell(
    title: String,
    streamTitle: String,
    providerName: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    episodeClassificationLabel: String = "",
    episodeClassificationIsFiller: Boolean = false,
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    resizeMode: PlayerResizeMode,
    isLocked: Boolean,
    showPlaybackControls: Boolean = true,
    onLockToggle: () -> Unit,
    onBack: () -> Unit,
    onTogglePlayback: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onResizeModeClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    videoQuality: VideoQuality = VideoQuality.Max,
    onQualityClick: (() -> Unit)? = null,
    onVideoSettingsClick: (() -> Unit)? = null,
    onSourcesClick: (() -> Unit)? = null,
    onEpisodesClick: (() -> Unit)? = null,
    onNextEpisodeClick: (() -> Unit)? = null,
    onOpenInExternalPlayer: (() -> Unit)? = null,
    onSubmitIntroClick: (() -> Unit)? = null,
    parentalWarnings: List<ParentalWarning> = emptyList(),
    showParentalGuide: Boolean = false,
    onParentalGuideAnimationComplete: () -> Unit = {},
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    horizontalSafePadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    if (isTv) {
        // TV app: Netflix TV player chrome (title bottom-left, scrub bar, round buttons).
        NetflixTvPlayerControls(
            title = title,
            seasonNumber = seasonNumber,
            episodeNumber = episodeNumber,
            episodeTitle = episodeTitle,
            playbackSnapshot = playbackSnapshot,
            displayedPositionMs = displayedPositionMs,
            visible = showPlaybackControls,
            onBack = onBack,
            onTogglePlayback = onTogglePlayback,
            onSeekBack = onSeekBack,
            onSeekForward = onSeekForward,
            onResizeModeClick = onResizeModeClick,
            onSpeedClick = onSpeedClick,
            onSubtitleClick = onSubtitleClick,
            onQualityClick = onQualityClick,
            onSourcesClick = onSourcesClick,
            onEpisodesClick = onEpisodesClick,
            onNextEpisodeClick = onNextEpisodeClick,
            modifier = modifier,
        )
        if (showParentalGuide) {
            ParentalGuideOverlay(
                warnings = parentalWarnings,
                isVisible = true,
                onAnimationComplete = onParentalGuideAnimationComplete,
                contentPadding = PaddingValues(horizontal = 64.dp, vertical = 72.dp),
            )
        }
        return
    }
    Box(modifier = modifier.fillMaxSize()) {
        if (!isDesktop && showPlaybackControls) {
            // Netflix dims the whole picture while controls are up.
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f)))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.7f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.7f),
                        ),
                    ),
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalSafePadding),
        ) {
            if (isDesktop) {
                DesktopPlayerTopBar(
                    isVisible = showPlaybackControls || showParentalGuide,
                    isLocked = isLocked,
                    metrics = metrics,
                    onBack = onBack,
                    onLockToggle = onLockToggle,
                    onVideoSettingsClick = null,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                        .padding(
                            start = metrics.horizontalPadding,
                            end = metrics.horizontalPadding,
                            top = metrics.verticalPadding / 4,
                        ),
                )
            } else {
                PlayerHeader(
                    title = title,
                    streamTitle = streamTitle,
                    providerName = providerName,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeClassificationLabel = episodeClassificationLabel,
                    episodeClassificationIsFiller = episodeClassificationIsFiller,
                    metrics = metrics,
                    isLocked = isLocked,
                    showActions = showPlaybackControls,
                    onSubmitIntroClick = onSubmitIntroClick,
                    parentalWarnings = parentalWarnings,
                    showParentalGuide = showParentalGuide,
                    onParentalGuideAnimationComplete = onParentalGuideAnimationComplete,
                    onLockToggle = onLockToggle,
                    onVideoSettingsClick = onVideoSettingsClick,
                    onOpenInExternalPlayer = onOpenInExternalPlayer,
                    onResizeModeClick = onResizeModeClick,
                    onQualityClick = onQualityClick,
                    onBack = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeContent.only(WindowInsetsSides.Top))
                        .padding(
                            start = metrics.horizontalPadding,
                            end = metrics.horizontalPadding,
                            top = metrics.verticalPadding / 4,
                        ),
                )
            }

            if (isDesktop && showParentalGuide) {
                ParentalGuideOverlay(
                    warnings = parentalWarnings,
                    isVisible = true,
                    onAnimationComplete = onParentalGuideAnimationComplete,
                    contentPadding = PaddingValues(horizontal = metrics.horizontalPadding, vertical = 72.dp),
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }

            if (showPlaybackControls) {
                CenterControls(
                    snapshot = playbackSnapshot,
                    metrics = metrics,
                    onSeekBack = onSeekBack,
                    onSeekForward = onSeekForward,
                    onTogglePlayback = onTogglePlayback,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = metrics.centerLift),
                )
            }

            if (showPlaybackControls) {
                if (isDesktop) {
                    DesktopPlayerFooter(
                        title = title,
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        episodeTitle = episodeTitle,
                        episodeClassificationLabel = episodeClassificationLabel,
                        episodeClassificationIsFiller = episodeClassificationIsFiller,
                        playbackSnapshot = playbackSnapshot,
                        displayedPositionMs = displayedPositionMs,
                        metrics = metrics,
                        resizeMode = resizeMode,
                        onScrubChange = onScrubChange,
                        onScrubFinished = onScrubFinished,
                        onTogglePlayback = onTogglePlayback,
                        onSeekBack = onSeekBack,
                        onSeekForward = onSeekForward,
                        onResizeModeClick = onResizeModeClick,
                        onSpeedClick = onSpeedClick,
                        onSubtitleClick = onSubtitleClick,
                        videoQuality = videoQuality,
                        onQualityClick = onQualityClick,
                        onSourcesClick = onSourcesClick,
                        onEpisodesClick = onEpisodesClick,
                        onNextEpisodeClick = onNextEpisodeClick,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalPadding)
                            .padding(bottom = metrics.sliderBottomOffset),
                    )
                } else {
                    ProgressControls(
                        title = title,
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        episodeTitle = episodeTitle,
                        playbackSnapshot = playbackSnapshot,
                        displayedPositionMs = displayedPositionMs,
                        metrics = metrics,
                        resizeMode = resizeMode,
                        onScrubChange = onScrubChange,
                        onScrubFinished = onScrubFinished,
                        onResizeModeClick = onResizeModeClick,
                        onSpeedClick = onSpeedClick,
                        onSubtitleClick = onSubtitleClick,
                        videoQuality = videoQuality,
                        onQualityClick = onQualityClick,
                        onSourcesClick = onSourcesClick,
                        onEpisodesClick = onEpisodesClick,
                        onNextEpisodeClick = onNextEpisodeClick,
                        // Netflix phones keep Lock at the top right, not in the bottom row.
                        onLockToggle = null,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = metrics.horizontalPadding)
                            .padding(bottom = metrics.sliderBottomOffset),
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopPlayerTopBar(
    isVisible: Boolean,
    isLocked: Boolean,
    metrics: PlayerLayoutMetrics,
    onBack: () -> Unit,
    onLockToggle: () -> Unit,
    onVideoSettingsClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    androidx.compose.animation.AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(180)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NuvioBackButton(
                onClick = onBack,
                containerColor = Color.Black.copy(alpha = 0.24f),
                contentColor = Color.White,
                buttonSize = 44.dp,
                iconSize = metrics.headerIconSize,
                contentDescription = stringResource(Res.string.compose_player_close),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isLocked) {
                    PlayerHeaderIconButton(
                        icon = Icons.Rounded.LockOpen,
                        contentDescription = stringResource(Res.string.compose_player_unlock_controls),
                        buttonSize = 44.dp,
                        iconSize = metrics.headerIconSize,
                        onClick = onLockToggle,
                    )
                }
                if (onVideoSettingsClick != null) {
                    PlayerHeaderIconButton(
                        icon = Icons.Rounded.Build,
                        contentDescription = stringResource(Res.string.player_action_video_settings),
                        buttonSize = 44.dp,
                        iconSize = metrics.headerIconSize,
                        onClick = onVideoSettingsClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopPlayerFooter(
    title: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    episodeClassificationLabel: String,
    episodeClassificationIsFiller: Boolean,
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    resizeMode: PlayerResizeMode,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    onTogglePlayback: () -> Unit,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onResizeModeClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    videoQuality: VideoQuality,
    onQualityClick: (() -> Unit)?,
    onSourcesClick: (() -> Unit)?,
    onEpisodesClick: (() -> Unit)?,
    onNextEpisodeClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PlayerSeekBar(
                durationMs = playbackSnapshot.durationMs,
                displayedPositionMs = displayedPositionMs,
                metrics = metrics,
                onScrubChange = onScrubChange,
                onScrubFinished = onScrubFinished,
                showTimeLabels = false,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${formatPlaybackTime(displayedPositionMs)} / ${formatPlaybackTime(playbackSnapshot.durationMs)}",
                style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                    fontSize = metrics.timeSize,
                    lineHeight = metrics.timeSize * 1.2f,
                    fontWeight = FontWeight.Medium,
                ),
                color = Color.White.copy(alpha = 0.96f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = 12.dp, end = 2.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DesktopPlayerIconButton(
                    painter = appIconPainter(if (playbackSnapshot.isPlaying) AppIconResource.PlayerPause else AppIconResource.PlayerPlay),
                    label = if (playbackSnapshot.isPlaying) stringResource(Res.string.compose_action_pause)
                    else stringResource(Res.string.detail_btn_play),
                    isBusy = playbackSnapshot.isLoading,
                    onClick = onTogglePlayback,
                )
                DesktopPlayerIconButton(
                    icon = Icons.Rounded.Replay10,
                    label = stringResource(Res.string.compose_player_seek_back_10),
                    onClick = onSeekBack,
                )
                DesktopPlayerIconButton(
                    icon = Icons.Rounded.Forward10,
                    label = stringResource(Res.string.compose_player_seek_forward_10),
                    onClick = onSeekForward,
                )
            }

            Column(
                modifier = Modifier.weight(1.45f).padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.nuvioTypeScale.titleSm.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (seasonNumber != null && episodeNumber != null && !episodeTitle.isNullOrBlank()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(
                                Res.string.compose_player_episode_title_format,
                                seasonNumber,
                                episodeNumber,
                                episodeTitle,
                            ),
                            style = MaterialTheme.nuvioTypeScale.labelSm,
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (episodeClassificationLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(5.dp),
                                color = if (episodeClassificationIsFiller) Color(0xFFFFD54F)
                                else Color.White.copy(alpha = 0.16f),
                            ) {
                                Text(
                                    text = episodeClassificationLabel,
                                    style = MaterialTheme.nuvioTypeScale.labelSm.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (episodeClassificationIsFiller) Color(0xFF241B00) else Color.White,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DesktopPlayerIconButton(
                    painter = appIconPainter(AppIconResource.PlayerAspectRatio),
                    label = stringResource(resizeMode.labelRes),
                    onClick = onResizeModeClick,
                )
                DesktopPlayerSpeedButton(
                    label = formatPlaybackSpeedLabel(playbackSnapshot.playbackSpeed),
                    onClick = onSpeedClick,
                )
                DesktopPlayerIconButton(
                    painter = appIconPainter(AppIconResource.PlayerSubtitles),
                    label = "${stringResource(Res.string.compose_player_audio)} & ${stringResource(Res.string.compose_player_subtitles)}",
                    onClick = onSubtitleClick,
                )
                if (onQualityClick != null) {
                    DesktopPlayerIconButton(
                        icon = Icons.Rounded.Tune,
                        label = "${stringResource(Res.string.player_action_video_settings)} · ${videoQuality.label}",
                        onClick = onQualityClick,
                    )
                }
                if (onSourcesClick != null) {
                    DesktopPlayerIconButton(
                        painter = appIconPainter(AppIconResource.PlayerSource),
                        label = stringResource(Res.string.compose_player_sources),
                        onClick = onSourcesClick,
                    )
                }
                if (onEpisodesClick != null) {
                    DesktopPlayerIconButton(
                        painter = appIconPainter(AppIconResource.PlayerEpisodes),
                        label = stringResource(Res.string.compose_player_episodes),
                        onClick = onEpisodesClick,
                    )
                }
                if (onNextEpisodeClick != null) {
                    DesktopPlayerIconButton(
                        icon = Icons.Filled.SkipNext,
                        label = stringResource(Res.string.player_next_episode),
                        onClick = onNextEpisodeClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopPlayerIconButton(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    painter: Painter? = null,
    isBusy: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (isHovered) Color.White.copy(alpha = 0.15f) else Color.Transparent)
            .hoverable(interactionSource)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isBusy -> NuvioLoadingIndicator(color = Color.White, modifier = Modifier.size(22.dp))
            painter != null -> Icon(
                painter = painter,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
            icon != null -> Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun DesktopPlayerSpeedButton(label: String, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (isHovered) Color.White.copy(alpha = 0.15f) else Color.Transparent)
            .hoverable(interactionSource)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.nuvioTypeScale.labelSm.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
        )
    }
}

@Composable
private fun PlayerHeader(
    title: String,
    streamTitle: String,
    providerName: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    episodeClassificationLabel: String,
    episodeClassificationIsFiller: Boolean,
    metrics: PlayerLayoutMetrics,
    isLocked: Boolean,
    showActions: Boolean,
    onSubmitIntroClick: (() -> Unit)?,
    parentalWarnings: List<ParentalWarning>,
    showParentalGuide: Boolean,
    onParentalGuideAnimationComplete: () -> Unit,
    onLockToggle: () -> Unit,
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onResizeModeClick: (() -> Unit)? = null,
    onQualityClick: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typeScale = MaterialTheme.nuvioTypeScale
    // Phones use the Netflix mobile top bar: back, centered title, small icons.
    val netflixPhoneLayout = !isTv && !isDesktop
    // Netflix phones: the title always shows with the controls; the age rating only shows
    // while the controls are hidden, so the two never overlap.
    val showMetadata = showActions && (netflixPhoneLayout || !showParentalGuide)
    val metadataAlpha by animateFloatAsState(
        targetValue = if (showMetadata) 1f else 0f,
        animationSpec = tween(durationMillis = if (showMetadata) 260 else 160),
        label = "playerHeaderMetadataAlpha",
    )
    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
        ) {
            // Netflix layout: back arrow on the far left, then the title.
            if (showActions) {
                NuvioBackButton(
                    onClick = onBack,
                    containerColor = Color.Transparent,
                    contentColor = Color.White,
                    buttonSize = metrics.headerIconSize + 16.dp,
                    iconSize = metrics.headerIconSize + 4.dp,
                    contentDescription = stringResource(Res.string.compose_player_close),
                )
                Spacer(modifier = Modifier.width(12.dp))
            }
            Box(
                modifier = Modifier.weight(1f).padding(top = 6.dp),
                contentAlignment = Alignment.TopStart,
            ) {
                if (netflixPhoneLayout) {
                    val episodeCode = if (seasonNumber != null && episodeNumber != null) {
                        "S$seasonNumber:E$episodeNumber"
                    } else {
                        null
                    }
                    val line = buildString {
                        append(title)
                        if (episodeCode != null) {
                            append(": ").append(episodeCode)
                            if (!episodeTitle.isNullOrBlank()) append(" \u201C").append(episodeTitle).append("\u201D")
                        }
                    }
                    Text(
                        text = line,
                        style = typeScale.titleMd.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .graphicsLayer { alpha = metadataAlpha },
                    )
                } else Column(
                    modifier = Modifier.graphicsLayer { alpha = metadataAlpha },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = typeScale.titleLg.copy(
                            fontSize = metrics.titleSize,
                            lineHeight = metrics.titleSize * 1.16f,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (seasonNumber != null && episodeNumber != null && !episodeTitle.isNullOrBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(
                                    Res.string.compose_player_episode_title_format,
                                    seasonNumber,
                                    episodeNumber,
                                    episodeTitle,
                                ),
                                style = typeScale.bodyMd.copy(
                                    fontSize = metrics.episodeInfoSize,
                                    lineHeight = metrics.episodeInfoSize * 1.3f,
                                ),
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (episodeClassificationLabel.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (episodeClassificationIsFiller) Color(0xFFFFD54F)
                                    else Color.White.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = episodeClassificationLabel,
                                        style = typeScale.labelSm.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (episodeClassificationIsFiller) Color(0xFF241B00) else Color.White,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                ParentalGuideOverlay(
                    warnings = parentalWarnings,
                    isVisible = showParentalGuide,
                    onAnimationComplete = onParentalGuideAnimationComplete,
                    contentPadding = PaddingValues(0.dp),
                    // Top-left corner like Netflix; the phone title box centres its content.
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .graphicsLayer { alpha = if (netflixPhoneLayout && showActions) 0f else 1f },
                )
            }

            if (showActions && netflixPhoneLayout) {
                // Netflix keeps the top bar clean: everything extra lives behind one menu.
                NetflixPhoneMoreMenu(
                    buttonSize = metrics.headerIconSize + 16.dp,
                    iconSize = metrics.headerIconSize,
                    onQualityClick = onQualityClick,
                    onResizeModeClick = onResizeModeClick,
                    onVideoSettingsClick = onVideoSettingsClick,
                    onOpenInExternalPlayer = onOpenInExternalPlayer,
                    onSubmitIntroClick = onSubmitIntroClick,
                )
                Spacer(modifier = Modifier.width(6.dp))
                PlayerHeaderIconButton(
                    icon = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = stringResource(Res.string.compose_player_lock_controls),
                    buttonSize = metrics.headerIconSize + 16.dp,
                    iconSize = metrics.headerIconSize + 2.dp,
                    onClick = onLockToggle,
                )
            } else if (showActions) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onSubmitIntroClick != null) {
                        PlayerHeaderIconButton(
                            icon = Icons.Rounded.Flag,
                            contentDescription = stringResource(Res.string.submit_intro_action),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onSubmitIntroClick,
                        )
                    }
                    if (onOpenInExternalPlayer != null) {
                        PlayerHeaderIconButton(
                            icon = Icons.Filled.SwapHoriz,
                            contentDescription = stringResource(Res.string.streams_open_external_player),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onOpenInExternalPlayer,
                        )
                    }
                    if (netflixPhoneLayout) {
                        // Lock lives in the bottom row (Netflix); fit + quality are small top icons.
                        if (onQualityClick != null) {
                            PlayerHeaderIconButton(
                                icon = Icons.Rounded.Tune,
                                contentDescription = stringResource(Res.string.player_action_video_settings),
                                buttonSize = metrics.headerIconSize + 16.dp,
                                iconSize = metrics.headerIconSize,
                                onClick = onQualityClick,
                            )
                        }
                        if (onResizeModeClick != null) {
                            PlayerHeaderPainterButton(
                                painter = appIconPainter(AppIconResource.PlayerAspectRatio),
                                contentDescription = "Fit",
                                buttonSize = metrics.headerIconSize + 16.dp,
                                iconSize = metrics.headerIconSize,
                                onClick = onResizeModeClick,
                            )
                        }
                    } else {
                        PlayerHeaderIconButton(
                            icon = if (isLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = if (isLocked) {
                                stringResource(Res.string.compose_player_unlock_controls)
                            } else {
                                stringResource(Res.string.compose_player_lock_controls)
                            },
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onLockToggle,
                        )
                    }
                    if (onVideoSettingsClick != null) {
                        PlayerHeaderIconButton(
                            icon = Icons.Rounded.Build,
                            contentDescription = stringResource(Res.string.player_action_video_settings),
                            buttonSize = metrics.headerIconSize + 16.dp,
                            iconSize = metrics.headerIconSize,
                            onClick = onVideoSettingsClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NetflixPhoneMoreMenu(
    buttonSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    onQualityClick: (() -> Unit)?,
    onResizeModeClick: (() -> Unit)?,
    onVideoSettingsClick: (() -> Unit)?,
    onOpenInExternalPlayer: (() -> Unit)?,
    onSubmitIntroClick: (() -> Unit)?,
) {
    val items = listOfNotNull(
        onQualityClick?.let { "Video quality" to it },
        onResizeModeClick?.let { "Fit / Fill screen" to it },
        onVideoSettingsClick?.let { "Player settings" to it },
        onOpenInExternalPlayer?.let { "Open in another player" to it },
        onSubmitIntroClick?.let { "Submit intro time" to it },
    )
    if (items.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    Box {
        PlayerHeaderIconButton(
            icon = androidx.compose.material.icons.Icons.Rounded.MoreVert,
            contentDescription = "More",
            buttonSize = buttonSize,
            iconSize = iconSize,
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color(0xFF262626),
        ) {
            items.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(label, color = Color.White) },
                    onClick = {
                        expanded = false
                        action()
                    },
                )
            }
        }
    }
}

@Composable
private fun PlayerHeaderPainterButton(
    painter: Painter,
    contentDescription: String,
    buttonSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .tvFocusOutline(buttonSize / 2, strokeWidth = 2.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painter = painter, contentDescription = contentDescription, tint = Color.White, modifier = Modifier.size(iconSize))
    }
}

@Composable
internal fun PlayerHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    buttonSize: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .tvFocusOutline(buttonSize / 2, strokeWidth = 2.dp)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
private fun CenterControls(
    snapshot: PlayerPlaybackSnapshot,
    metrics: PlayerLayoutMetrics,
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    onTogglePlayback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(metrics.centerGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SideControlButton(
            icon = Icons.Rounded.Replay10,
            contentDescription = stringResource(Res.string.compose_player_seek_back_10),
            metrics = metrics,
            onClick = onSeekBack,
        )
        PlayPauseControlButton(
            isPlaying = snapshot.isPlaying,
            isBuffering = snapshot.isLoading,
            metrics = metrics,
            onClick = onTogglePlayback,
        )
        SideControlButton(
            icon = Icons.Rounded.Forward10,
            contentDescription = stringResource(Res.string.compose_player_seek_forward_10),
            metrics = metrics,
            onClick = onSeekForward,
        )
    }
}

@Composable
private fun SideControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    metrics: PlayerLayoutMetrics,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .tvFocusOutline(metrics.playIconSize / 2, strokeWidth = 2.dp)
            .clickable(onClick = onClick)
            .padding(metrics.sideButtonPadding),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            // Netflix phones use big +/-10 buttons.
            modifier = Modifier.size(if (!isTv && !isDesktop) metrics.playIconSize * 1.2f else metrics.playIconSize),
        )
    }
}

@Composable
internal fun PlayPauseControlButton(
    isPlaying: Boolean,
    isBuffering: Boolean,
    metrics: PlayerLayoutMetrics,
    onClick: () -> Unit,
) {
    val playPausePainter = if (isTv) {
        painterResource(if (isPlaying) Res.drawable.morrow_tv_pause else Res.drawable.morrow_tv_play)
    } else {
        appIconPainter(if (isPlaying) AppIconResource.PlayerPause else AppIconResource.PlayerPlay)
    }

    // Netflix phones: the play/pause glyph is clearly larger than the +/-10 buttons.
    val iconSize = if (!isTv && !isDesktop) metrics.playIconSize * 1.55f else metrics.playIconSize
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .tvFocusOutline(metrics.playIconSize / 2, strokeWidth = 2.dp)
            .clickable(onClick = onClick)
            .padding(metrics.playButtonPadding),
        contentAlignment = Alignment.Center,
    ) {
        if (isBuffering) {
            com.nuvio.app.core.ui.NetflixSpinner(size = iconSize)
        } else {
            Icon(
                painter = playPausePainter,
                contentDescription = if (isPlaying) {
                    stringResource(Res.string.compose_action_pause)
                } else {
                    stringResource(Res.string.detail_btn_play)
                },
                tint = Color.White,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
private fun ProgressControls(
    title: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    resizeMode: PlayerResizeMode,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    onResizeModeClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onSubtitleClick: () -> Unit,
    videoQuality: VideoQuality = VideoQuality.Max,
    onQualityClick: (() -> Unit)? = null,
    onVideoSettingsClick: (() -> Unit)? = null,
    onSourcesClick: (() -> Unit)? = null,
    onEpisodesClick: (() -> Unit)? = null,
    onNextEpisodeClick: (() -> Unit)? = null,
    onLockToggle: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val subtitlesPainter = appIconPainter(AppIconResource.PlayerSubtitles)
    val sourcePainter = appIconPainter(AppIconResource.PlayerSource)
    val episodesPainter = appIconPainter(AppIconResource.PlayerEpisodes)

    Column(modifier = modifier) {
        if (isTv) {
            PlayerSeekBar(
                durationMs = playbackSnapshot.durationMs,
                displayedPositionMs = displayedPositionMs,
                metrics = metrics,
                onScrubChange = onScrubChange,
                onScrubFinished = onScrubFinished,
            )
        } else {
            PlayerTimeline(
                title = title,
                seasonNumber = seasonNumber,
                episodeNumber = episodeNumber,
                episodeTitle = episodeTitle,
                snapshot = playbackSnapshot,
                displayedPositionMs = displayedPositionMs,
                metrics = metrics,
                onScrubChange = onScrubChange,
                onScrubFinished = onScrubFinished,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Surface(
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth(),
            ) {
                // Netflix mobile/TV: a plain row of icon + label buttons spread
                // across the width under the timeline (no pill container).
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isTv) {
                        PlayerActionPillButton(
                            label = stringResource(resizeMode.labelRes),
                            painter = appIconPainter(AppIconResource.PlayerAspectRatio),
                            onClick = onResizeModeClick,
                        )
                        PlayerActionPillButton(
                            label = formatPlaybackSpeedLabel(playbackSnapshot.playbackSpeed),
                            icon = Icons.Filled.Speed,
                            onClick = onSpeedClick,
                        )
                        if (onQualityClick != null) {
                            PlayerActionPillButton(
                                label = videoQuality.label,
                                icon = Icons.Rounded.Tune,
                                onClick = onQualityClick,
                            )
                        }
                    } else if (isIos && onVideoSettingsClick != null) {
                        PlayerPlaybackSettingsMenu(
                            resizeLabel = stringResource(resizeMode.labelRes),
                            speedLabel = formatPlaybackSpeedLabel(playbackSnapshot.playbackSpeed),
                            qualityLabel = videoQuality.label,
                            onResizeModeClick = onResizeModeClick,
                            onSpeedClick = onSpeedClick,
                            onQualityClick = onQualityClick,
                            onVideoSettingsClick = onVideoSettingsClick,
                        )
                    } else {
                        // Netflix mobile bottom row: Speed (1x), Lock, Episodes, Audio & Subtitles, Next Ep.
                        PlayerActionPillButton(
                            label = "Speed (${formatPlaybackSpeedLabel(playbackSnapshot.playbackSpeed)})",
                            icon = Icons.Filled.Speed,
                            onClick = onSpeedClick,
                        )
                        if (onLockToggle != null) {
                            PlayerActionPillButton(
                                label = "Lock",
                                icon = Icons.Rounded.Lock,
                                onClick = onLockToggle,
                            )
                        }
                    }
                    if (onEpisodesClick != null) {
                        PlayerActionPillButton(
                            label = stringResource(Res.string.compose_player_episodes),
                            painter = episodesPainter,
                            onClick = onEpisodesClick,
                        )
                    }
                    PlayerActionPillButton(
                        label = "${stringResource(Res.string.compose_player_audio)} & ${stringResource(Res.string.compose_player_subtitles)}",
                        painter = subtitlesPainter,
                        onClick = onSubtitleClick,
                    )
                    if (onSourcesClick != null) {
                        PlayerActionPillButton(
                            label = stringResource(Res.string.compose_player_sources),
                            painter = sourcePainter,
                            onClick = onSourcesClick,
                        )
                    }
                    if (onNextEpisodeClick != null) {
                        PlayerActionPillButton(
                            label = if (isTv || isDesktop) stringResource(Res.string.player_next_episode) else "Next Ep.",
                            painter = painterResource(Res.drawable.morrow_tv_skip_next),
                            onClick = onNextEpisodeClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerPlaybackSettingsMenu(
    resizeLabel: String,
    speedLabel: String,
    qualityLabel: String,
    onResizeModeClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onQualityClick: (() -> Unit)?,
    onVideoSettingsClick: (() -> Unit)?,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        PlayerActionPillButton(
            label = stringResource(Res.string.compose_nav_settings),
            icon = Icons.Rounded.Build,
            onClick = { expanded = true },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(resizeLabel) },
                onClick = { expanded = false; onResizeModeClick() },
            )
            DropdownMenuItem(
                text = { Text("${stringResource(Res.string.compose_player_playback_speed)} · $speedLabel") },
                onClick = { expanded = false; onSpeedClick() },
            )
            if (onQualityClick != null) {
                DropdownMenuItem(
                    text = { Text("${stringResource(Res.string.player_action_video_settings)} · $qualityLabel") },
                    onClick = { expanded = false; onQualityClick() },
                )
            }
            if (isIos && onVideoSettingsClick != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.player_video_settings_title)) },
                    onClick = { expanded = false; onVideoSettingsClick() },
                )
            }
        }
    }
}

@Composable
internal fun PlayerSeekBar(
    durationMs: Long,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    showTimeLabels: Boolean = true,
    modifier: Modifier = Modifier,
) {
    var isScrubbing by remember(durationMs) { mutableStateOf(false) }
    var scrubPositionMs by remember(durationMs) { mutableStateOf(displayedPositionMs) }
    LaunchedEffect(displayedPositionMs, durationMs, isScrubbing) {
        if (!isScrubbing) scrubPositionMs = displayedPositionMs
    }
    val seekDurationMs = durationMs.coerceAtLeast(1L)
    val sliderPositionMs = if (isScrubbing) scrubPositionMs else displayedPositionMs
    val seekDescription = stringResource(Res.string.player_seek_position)
    // Netflix layout: slider and "time left" on one row, red knob.
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Slider(
            modifier = Modifier
                .weight(1f)
                .height(metrics.sliderTouchHeight)
                .semantics { contentDescription = seekDescription },
            value = sliderPositionMs.coerceIn(0L, seekDurationMs).toFloat(),
            onValueChange = { value ->
                val positionMs = value.toLong().coerceIn(0L, seekDurationMs)
                isScrubbing = true
                scrubPositionMs = positionMs
                onScrubChange(positionMs)
            },
            onValueChangeFinished = {
                val finalPositionMs = scrubPositionMs.coerceIn(0L, seekDurationMs)
                onScrubFinished(finalPositionMs)
                scrubPositionMs = finalPositionMs
                isScrubbing = false
            },
            enabled = durationMs > 0L,
            valueRange = 0f..seekDurationMs.toFloat(),
            track = { sliderState -> PlayerProgressTrack(sliderState) },
            thumb = {
                Box(
                    modifier = Modifier
                        .size(if (isScrubbing) 22.dp else 16.dp)
                        .background(Color(0xFFE50914), CircleShape),
                )
            },
        )
        if (showTimeLabels) {
            Text(
                text = formatPlaybackTime((durationMs - sliderPositionMs).coerceAtLeast(0L)),
                style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                    fontSize = metrics.timeSize,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.padding(start = 14.dp, end = 4.dp),
            )
        }
    }
}

@Composable
private fun PlayerProgressTrack(sliderState: SliderState) {
    val palette = MaterialTheme.themePalette
    val inactiveTrackColors = SliderDefaults.colors(
        activeTrackColor = Color.Transparent,
        disabledActiveTrackColor = Color.Transparent,
    )
    val activeTrackColors = SliderDefaults.colors(
        activeTrackColor = Color.White,
        inactiveTrackColor = Color.Transparent,
        disabledActiveTrackColor = Color.White,
        disabledInactiveTrackColor = Color.Transparent,
    )

    Box {
        SliderDefaults.Track(
            sliderState = sliderState,
            colors = SliderDefaults.colors(
                activeTrackColor = Color(0xFFE50914),
                inactiveTrackColor = Color(0xFF808080).copy(alpha = 0.75f),
                disabledActiveTrackColor = Color(0xFFE50914),
                disabledInactiveTrackColor = Color(0xFF808080).copy(alpha = 0.75f),
            ),
            modifier = Modifier.height(4.dp),
            thumbTrackGapSize = 0.dp,
            drawStopIndicator = null,
        )
    }
}

@Composable
internal fun LockedPlayerOverlay(
    playbackSnapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    horizontalSafePadding: androidx.compose.ui.unit.Dp,
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val durationMs = playbackSnapshot.durationMs.coerceAtLeast(1L)
    val sliderColors = SliderDefaults.colors(
        thumbColor = Color.White,
        activeTrackColor = Color.White,
        inactiveTrackColor = Color.White.copy(alpha = 0.28f),
        disabledThumbColor = Color.White,
        disabledActiveTrackColor = Color.White,
        disabledInactiveTrackColor = Color.White.copy(alpha = 0.28f),
    )

    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
                ),
        )

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .clickable(onClick = onUnlock),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = stringResource(Res.string.compose_player_unlock_controls),
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            // Netflix: "Screen Locked" headline with a quieter "tap to unlock" hint.
            Text(
                text = "Screen Locked",
                style = MaterialTheme.nuvioTypeScale.titleMd.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.compose_player_tap_to_unlock),
                style = MaterialTheme.nuvioTypeScale.bodyMd,
                color = Color.White.copy(alpha = 0.7f),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = horizontalSafePadding + metrics.horizontalPadding)
                .padding(bottom = metrics.sliderBottomOffset),
        ) {
            Slider(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(metrics.sliderTouchHeight)
                    .graphicsLayer(scaleY = metrics.sliderScaleY),
                value = displayedPositionMs.coerceIn(0L, durationMs).toFloat(),
                onValueChange = {},
                onValueChangeFinished = {},
                valueRange = 0f..durationMs.toFloat(),
                enabled = false,
                colors = sliderColors,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TimePill(text = formatPlaybackTime(displayedPositionMs), fontSize = metrics.timeSize)
                TimePill(text = formatPlaybackTime(durationMs), fontSize = metrics.timeSize)
            }
        }
    }
}

@Composable
private fun TimePill(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
) {
    if (isDesktop) {
        Text(
            text = text,
            style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                fontSize = fontSize,
                lineHeight = fontSize * 1.25f,
                fontWeight = FontWeight.Medium,
            ),
            color = Color.White.copy(alpha = 0.92f),
        )
        return
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.5f))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                fontSize = fontSize,
                lineHeight = fontSize * 1.25f,
                fontWeight = FontWeight.Medium,
            ),
            color = Color.White,
        )
    }
}

@Composable
private fun PlayerActionPillButton(
    label: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    painter: Painter? = null,
) {
    val iconSize = when {
        isTv -> 28.dp
        isDesktop -> 22.dp
        else -> 20.dp
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .tvFocusOutline(22.dp, strokeWidth = 2.dp)
            .clickable(onClick = onClick)
            .then(if (isTv) Modifier.heightIn(min = 56.dp) else Modifier)
            .padding(
                horizontal = if (isDesktop) 10.dp else 12.dp,
                vertical = if (isTv) 14.dp else if (isDesktop) 10.dp else 12.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(if (isTv || isDesktop) 8.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            painter != null -> Icon(
                painter = painter,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(iconSize),
            )

            icon != null -> Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(iconSize),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.nuvioTypeScale.labelSm.copy(
                // Netflix phone labels are small and medium weight, not bold.
                fontSize = if (isDesktop) 14.sp else if (isTv) 18.sp else 13.sp,
                fontWeight = if (isTv || isDesktop) FontWeight.Bold else FontWeight.Medium,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
    }
}
