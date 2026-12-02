package com.nuvio.app.features.player.skip

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.tvFocusOutline
import com.nuvio.app.isTv
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_skip
import nuvio.composeapp.generated.resources.player_skip_intro
import nuvio.composeapp.generated.resources.player_skip_outro
import nuvio.composeapp.generated.resources.player_skip_recap
import org.jetbrains.compose.resources.stringResource

@Composable
fun SkipIntroButton(
    interval: SkipInterval?,
    dismissed: Boolean,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastType by remember { mutableStateOf(interval?.type) }
    if (interval != null) lastType = interval.type
    // Once tapped, keep the prompt dismissed until the active segment changes.
    val shouldShow = interval != null && !dismissed

    AnimatedVisibility(
        visible = shouldShow,
        enter = fadeIn(tween(300)) + scaleIn(tween(300), initialScale = 0.8f),
        exit = fadeOut(tween(200)) + scaleOut(tween(200), targetScale = 0.8f),
        modifier = modifier,
    ) {
        // Small Netflix / PC-style pill at the side; TV keeps the big focusable button.
        val shape = RoundedCornerShape(if (isTv) 20.dp else 6.dp)
        Column(
            modifier = Modifier
                .width(IntrinsicSize.Max)
                .heightIn(min = if (isTv) 76.dp else 40.dp)
                .clip(shape)
                .background(Color(0xFF1E1E1E).copy(alpha = if (isTv) 0.85f else 0.72f))
                .then(if (isTv) Modifier else Modifier.border(1.5.dp, Color.White.copy(alpha = 0.85f), shape))
                .then(if (isTv) Modifier.tvFocusOutline(20.dp, strokeWidth = 3.dp) else Modifier)
                .clickable(role = Role.Button) { onSkip() },
        ) {
            Row(
                modifier = Modifier.padding(
                    horizontal = if (isTv) 34.dp else 16.dp,
                    vertical = if (isTv) 22.dp else 9.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (isTv) 36.dp else 20.dp),
                )
                Text(
                    text = skipLabel(lastType),
                    color = Color.White,
                    fontSize = if (isTv) 23.sp else 14.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    modifier = Modifier.padding(start = if (isTv) 8.dp else 6.dp),
                )
            }
        }
    }
}

@Composable
private fun skipLabel(type: String?): String =
    when (type?.lowercase()) {
        "intro", "op", "mixed-op" -> stringResource(Res.string.player_skip_intro)
        "outro", "ed", "mixed-ed", "credits", "ending" -> stringResource(Res.string.player_skip_outro)
        "recap" -> stringResource(Res.string.player_skip_recap)
        else -> stringResource(Res.string.player_skip)
    }
