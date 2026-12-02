package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.tvFocusOutline
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.nuvio
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_audio
import nuvio.composeapp.generated.resources.compose_player_fetch_subtitles
import nuvio.composeapp.generated.resources.compose_player_no_audio_tracks_available
import nuvio.composeapp.generated.resources.compose_player_none
import nuvio.composeapp.generated.resources.compose_player_style
import nuvio.composeapp.generated.resources.compose_player_subtitles
import nuvio.composeapp.generated.resources.action_done
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun QuickTracksModal(
    visible: Boolean,
    audioTracks: List<AudioTrack>,
    selectedAudioIndex: Int,
    subtitleTracks: List<SubtitleTrack>,
    selectedSubtitleIndex: Int,
    addonSubtitles: List<AddonSubtitle>,
    selectedAddonSubtitleId: String?,
    isLoadingAddonSubtitles: Boolean,
    onAudioSelected: (Int) -> Unit,
    onSubtitleSelected: (Int) -> Unit,
    onAddonSubtitleSelected: (AddonSubtitle) -> Unit,
    onFetchAddonSubtitles: () -> Unit,
    onOpenSubtitleSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Netflix-style "Audio & Subtitles": full-screen dim, two plain columns, white
    // check on the active choice, X to close. Choices apply immediately.
    PlayerOverlayScaffold(
        visible = visible,
        onDismiss = onDismiss,
        overlayTint = Color.Black.copy(alpha = 0.82f),
    ) {
        val consumeClicks = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        // Netflix: pick, then Apply (or Cancel). Choices are held until Apply.
        var pendingAudio by remember(visible, selectedAudioIndex) { mutableStateOf(selectedAudioIndex) }
        var pendingSubtitle by remember(visible, selectedSubtitleIndex, selectedAddonSubtitleId) {
            mutableStateOf(if (selectedAddonSubtitleId == null) selectedSubtitleIndex else Int.MIN_VALUE)
        }
        var pendingAddon by remember(visible, selectedAddonSubtitleId) {
            mutableStateOf(addonSubtitles.firstOrNull { it.matchesSelection(selectedAddonSubtitleId) })
        }
        val apply = {
            if (pendingAudio != selectedAudioIndex) onAudioSelected(pendingAudio)
            val addon = pendingAddon
            if (addon != null) {
                if (!addon.matchesSelection(selectedAddonSubtitleId)) onAddonSubtitleSelected(addon)
            } else if (pendingSubtitle != Int.MIN_VALUE &&
                (pendingSubtitle != selectedSubtitleIndex || selectedAddonSubtitleId != null)
            ) {
                onSubtitleSelected(pendingSubtitle)
            }
            onDismiss()
        }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .clickable(interactionSource = consumeClicks, indication = null, onClick = {}),
        ) {
            val compact = maxWidth < 560.dp
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        start = if (compact) 20.dp else 56.dp,
                        end = if (compact) 20.dp else 56.dp,
                        top = 28.dp,
                        bottom = 12.dp,
                    ),
                horizontalArrangement = Arrangement.spacedBy(if (compact) 20.dp else 56.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    NetflixTrackHeader(stringResource(Res.string.compose_player_audio))
                    AudioTrackList(audioTracks, pendingAudio) { pendingAudio = it }
                }
                Column(Modifier.weight(1f)) {
                    NetflixTrackHeader(stringResource(Res.string.compose_player_subtitles))
                    SubtitleTrackList(
                        subtitleTracks = subtitleTracks,
                        selectedSubtitleIndex = if (pendingAddon == null) pendingSubtitle else Int.MIN_VALUE,
                        addonSubtitles = addonSubtitles,
                        pendingAddon = pendingAddon,
                        isLoadingAddonSubtitles = isLoadingAddonSubtitles,
                        onSubtitleSelected = { pendingSubtitle = it; pendingAddon = null },
                        onAddonSubtitleSelected = { pendingAddon = it },
                        onFetchAddonSubtitles = onFetchAddonSubtitles,
                        onOpenSubtitleSettings = onOpenSubtitleSettings,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 24.dp, bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                NetflixModalButton("Cancel", primary = false, onClick = onDismiss)
                NetflixModalButton("Apply", primary = true, onClick = apply)
            }
        }
    }
}

@Composable
private fun NetflixModalButton(label: String, primary: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .background(if (primary) Color.White else Color(0xFF3A3A3A))
            .tvFocusOutline(24.dp, strokeWidth = 2.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (primary) Color.Black else Color.White,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        )
    }
}

@Composable
private fun NetflixTrackHeader(text: String) {
    Text(
        text = text,
        color = Color.White,
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
        modifier = Modifier.padding(start = 34.dp, bottom = 10.dp),
    )
}

@Composable
private fun AudioTrackList(
    audioTracks: List<AudioTrack>,
    selectedAudioIndex: Int,
    onAudioSelected: (Int) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        items(audioTracks, key = { "${it.index}:${it.id}" }) { track ->
            QuickTrackChoice(
                label = audioTrackDisplayName(track),
                selected = track.index == selectedAudioIndex,
                onClick = { onAudioSelected(track.index) },
            )
        }
        if (audioTracks.isEmpty()) {
            item {
                Text(
                    text = stringResource(Res.string.compose_player_no_audio_tracks_available),
                    color = Color.White.copy(alpha = 0.66f),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun SubtitleTrackList(
    subtitleTracks: List<SubtitleTrack>,
    selectedSubtitleIndex: Int,
    addonSubtitles: List<AddonSubtitle>,
    pendingAddon: AddonSubtitle?,
    isLoadingAddonSubtitles: Boolean,
    onSubtitleSelected: (Int) -> Unit,
    onAddonSubtitleSelected: (AddonSubtitle) -> Unit,
    onFetchAddonSubtitles: () -> Unit,
    onOpenSubtitleSettings: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            QuickTrackChoice(
                label = stringResource(Res.string.compose_player_none),
                selected = pendingAddon == null && selectedSubtitleIndex == -1,
                onClick = { onSubtitleSelected(-1) },
            )
        }
        items(subtitleTracks, key = { "builtin:${it.index}:${it.id}" }) { track ->
            QuickTrackChoice(
                label = localizedTrackDisplayName(track.label, track.language, track.index),
                selected = pendingAddon == null && track.index == selectedSubtitleIndex,
                onClick = { onSubtitleSelected(track.index) },
            )
        }
        items(addonSubtitles.withQuickTrackKeys(), key = { it.first }) { (_, subtitle) ->
            QuickTrackChoice(
                label = subtitle.display.ifBlank { languageLabelForCode(subtitle.language) },
                selected = pendingAddon === subtitle || pendingAddon == subtitle,
                onClick = { onAddonSubtitleSelected(subtitle) },
            )
        }
        if (isLoadingAddonSubtitles) {
            item {
                Text(
                    text = stringResource(Res.string.compose_player_fetch_subtitles) + "…",
                    color = Color.White.copy(alpha = 0.66f),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        } else if (addonSubtitles.isEmpty()) {
            item {
                NetflixTextAction(stringResource(Res.string.compose_player_fetch_subtitles), onFetchAddonSubtitles)
            }
        }
        item {
            NetflixTextAction(stringResource(Res.string.compose_player_style), onOpenSubtitleSettings)
        }
    }
}

@Composable
private fun NetflixTextAction(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = Color.White.copy(alpha = 0.7f),
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .tvFocusOutline(4.dp, strokeWidth = 2.dp)
            .clickable(onClick = onClick)
            .padding(start = 34.dp, top = 14.dp, bottom = 10.dp, end = 10.dp),
    )
}

@Composable
private fun QuickTrackChoice(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .tvFocusOutline(4.dp, strokeWidth = 2.dp)
            .clickable(onClick = onClick)
            .heightIn(min = 46.dp)
            .padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(34.dp), contentAlignment = Alignment.Center) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFFB3B3B3),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun List<AddonSubtitle>.withQuickTrackKeys(): List<Pair<String, AddonSubtitle>> =
    mapIndexed { index, subtitle -> "${subtitle.selectionKey}:$index" to subtitle }
