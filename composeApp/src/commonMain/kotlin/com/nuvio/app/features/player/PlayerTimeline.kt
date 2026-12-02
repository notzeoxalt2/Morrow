package com.nuvio.app.features.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.nuvioTypeScale
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.compose_player_episode_code_full
import org.jetbrains.compose.resources.stringResource

/** Compact mobile title and episode block, placed directly above the seek bar. */
@Composable
internal fun PlayerTimelineDetails(
    title: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.nuvioTypeScale.titleMd.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (seasonNumber != null && episodeNumber != null) {
            val episodeCode = stringResource(
                Res.string.compose_player_episode_code_full,
                seasonNumber,
                episodeNumber,
            )
            val metadata = episodeTitle
                ?.takeIf(String::isNotBlank)
                ?.let { "$episodeCode • $it" }
                ?: episodeCode
            Text(
                text = metadata,
                style = MaterialTheme.nuvioTypeScale.bodyMd.copy(fontSize = 13.sp),
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Mobile timeline wrapper; keeps seek handling shared with the desktop and TV controls. */
@Composable
internal fun PlayerTimeline(
    title: String,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    snapshot: PlayerPlaybackSnapshot,
    displayedPositionMs: Long,
    metrics: PlayerLayoutMetrics,
    onScrubChange: (Long) -> Unit,
    onScrubFinished: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The title lives in the top bar (Netflix layout), so only the timeline here.
    Column(modifier = modifier.fillMaxWidth()) {
        PlayerSeekBar(
            durationMs = snapshot.durationMs,
            displayedPositionMs = displayedPositionMs,
            metrics = metrics,
            onScrubChange = onScrubChange,
            onScrubFinished = onScrubFinished,
            showTimeLabels = true,
        )
    }
}
