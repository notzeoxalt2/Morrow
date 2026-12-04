package com.nuvio.app.core.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.tvFocusOutline
import com.nuvio.app.features.settings.NavBarStyle
import dev.chrisbanes.haze.HazeState
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.app_logo_wordmark
import nuvio.composeapp.generated.resources.compose_nav_library
import nuvio.composeapp.generated.resources.compose_nav_search
import nuvio.composeapp.generated.resources.compose_nav_settings
import nuvio.composeapp.generated.resources.desktop_nav_my_list
import nuvio.composeapp.generated.resources.desktop_nav_tv_shows
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Width the desktop window's own minimize/maximize/close buttons take at the top right (Windows
 * custom title bar). The nav bar keeps its right-hand items clear of them. 0 elsewhere.
 */
internal val LocalDesktopWindowControlsInset = staticCompositionLocalOf { 0.dp }

@Composable
internal fun DesktopNavigationBar(
    items: List<FloatingNavigationItem>,
    modifier: Modifier = Modifier,
    scrollState: NuvioNavBarScrollState? = null,
    hazeState: HazeState? = null,
    contentPadding: PaddingValues = PaddingValues(top = 10.dp, bottom = 8.dp),
    navBarStyle: NavBarStyle = NavBarStyle.ADAPTIVE,
    isHeroEnabled: Boolean = false,
    profileSwitcherOpen: Boolean = false,
    windowWidth: Dp? = null,
    glowEnabled: Boolean = true,
    isTelevision: Boolean = false,
    onSettingsClick: (() -> Unit)? = null,
    onContentDownRequested: (() -> Unit)? = null,
) {
    if (items.isEmpty()) return
    val isScrolled = (scrollState?.totalScrollOffset ?: 0f) > 24f
    val isHomeSelected = items.firstOrNull()?.selected == true
    val fadeHeight = when {
        isTelevision -> 152.dp
        isHomeSelected && isHeroEnabled && !isScrolled -> 144.dp
        else -> 96.dp
    }
    val navAlpha by animateFloatAsState(
        targetValue = when {
            profileSwitcherOpen -> 0.98f
            isScrolled -> 0.94f
            else -> 0.64f
        },
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "desktop_nav_opacity",
    )
    val profileItem = items.last()
    val searchLabel = stringResource(Res.string.compose_nav_search)
    val searchItem = items.drop(1).dropLast(1).firstOrNull { it.label == searchLabel }
    val primaryItems = items.dropLast(1).filterNot { it === searchItem }
    Box(
        modifier = modifier.fillMaxWidth().height(fadeHeight),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier.fillMaxWidth().height(fadeHeight).background(
                Brush.verticalGradient(
                    listOf(
                        Color.Black.copy(alpha = navAlpha),
                        Color.Black.copy(alpha = navAlpha * 0.58f),
                        Color.Black.copy(alpha = navAlpha * 0.18f),
                        Color.Transparent,
                    ),
                ),
            ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isTelevision) {
                        Modifier
                            .padding(horizontal = 40.dp)
                            .padding(top = 24.dp)
                            .height(66.dp)
                            .background(Color(0xCC171315), RoundedCornerShape(22.dp))
                            .padding(horizontal = 18.dp)
                    } else {
                        val windowControlsInset = LocalDesktopWindowControlsInset.current
                        Modifier
                            .padding(contentPadding)
                            .padding(
                                start = 36.dp,
                                end = if (windowControlsInset > 0.dp) windowControlsInset + 16.dp else 36.dp,
                            )
                    },
                )
                .onPreviewKeyEvent { event ->
                    if (
                        isTelevision &&
                        !profileSwitcherOpen &&
                        event.type == KeyEventType.KeyDown &&
                        event.key == Key.DirectionDown &&
                        onContentDownRequested != null
                    ) {
                        onContentDownRequested()
                        true
                    } else {
                        false
                    }
                },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isTelevision) 12.dp else 24.dp),
        ) {
            if (isTelevision) {
                if (profileItem.content != null) {
                    Box(Modifier.width(56.dp).height(52.dp), contentAlignment = Alignment.CenterStart) {
                        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                            profileItem.content.invoke(profileItem.onClick)
                        }
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            modifier = Modifier.align(Alignment.CenterEnd).size(16.dp),
                            tint = Color.White.copy(alpha = 0.82f),
                        )
                    }
                }
                searchItem?.let { item -> DesktopNavigationIconButton(item, isTelevision) }
                onSettingsClick?.let { onClick ->
                    DesktopNavigationIconButton(
                        FloatingNavigationItem(
                            selected = profileItem.selected,
                            onClick = onClick,
                            icon = Icons.Rounded.Settings,
                            label = stringResource(Res.string.compose_nav_settings),
                        ),
                        isTelevision,
                    )
                }
                Spacer(Modifier.width(8.dp))
                primaryItems.forEach { item ->
                    val label = if (item.label == stringResource(Res.string.compose_nav_library)) {
                        stringResource(Res.string.desktop_nav_my_list)
                    } else if (item.label == stringResource(Res.string.desktop_nav_tv_shows)) {
                        "Shows"
                    } else {
                        item.label
                    }
                    DesktopNavigationLabel(
                        label = label,
                        selected = item.selected,
                        onClick = item.onClick,
                        isTelevision = true,
                    )
                }
                Spacer(Modifier.weight(1f))
                Image(
                    painter = painterResource(Res.drawable.app_logo_wordmark),
                    contentDescription = "Morrow",
                    modifier = Modifier
                        .width(106.dp)
                        .height(34.dp)
                        .tvFocusOutline(4.dp, strokeWidth = 3.dp)
                        .clickable(onClick = items.firstOrNull()?.onClick ?: {}),
                    contentScale = ContentScale.Fit,
                )
            } else {
                Image(
                    painter = painterResource(Res.drawable.app_logo_wordmark),
                    contentDescription = "Morrow",
                    modifier = Modifier
                        .width(136.dp)
                        .height(36.dp)
                        .clickable(onClick = items.firstOrNull()?.onClick ?: {}),
                    contentScale = ContentScale.Fit,
                )
                Spacer(Modifier.width(10.dp))
                primaryItems.forEach { item ->
                    val label = if (item.label == stringResource(Res.string.compose_nav_library)) {
                        stringResource(Res.string.desktop_nav_my_list)
                    } else {
                        item.label
                    }
                    DesktopNavigationLabel(
                        label = label,
                        selected = item.selected,
                        onClick = item.onClick,
                        isTelevision = false,
                    )
                }
                Spacer(Modifier.weight(1f))
                searchItem?.let { item -> DesktopNavigationIconButton(item, isTelevision) }
                onSettingsClick?.let { onClick ->
                    DesktopNavigationIconButton(
                        FloatingNavigationItem(
                            selected = profileItem.selected,
                            onClick = onClick,
                            icon = Icons.Rounded.Settings,
                            label = stringResource(Res.string.compose_nav_settings),
                        ),
                        isTelevision,
                    )
                }
                if (profileItem.content != null) {
                    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        profileItem.content.invoke(profileItem.onClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopNavigationIconButton(item: FloatingNavigationItem, isTelevision: Boolean) {
    val interactionSource = remember(item.label) { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(if (isTelevision) 52.dp else 40.dp)
            .background(
                color = if (hovered) Color.White.copy(alpha = 0.12f) else Color.Transparent,
                shape = androidx.compose.foundation.shape.CircleShape,
            )
            .hoverable(interactionSource)
            .then(if (isTelevision) Modifier.tvFocusOutline(26.dp, strokeWidth = 3.dp) else Modifier)
            .clickable(interactionSource = interactionSource, indication = null, onClick = item.onClick),
        contentAlignment = Alignment.Center,
    ) {
        when {
            item.drawable != null -> Image(
                painter = painterResource(item.drawable),
                contentDescription = item.label,
                modifier = Modifier.size(22.dp),
                contentScale = ContentScale.Fit,
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
                    Color.White.copy(alpha = if (item.selected) 1f else 0.74f),
                ),
            )
            item.icon != null -> Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                modifier = Modifier.size(22.dp),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun DesktopNavigationLabel(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    isTelevision: Boolean,
) {
    val interactionSource = remember(label) { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val color by animateColorAsState(
        targetValue = when {
            isTelevision && selected -> Color(0xFF171315)
            selected -> Color.White
            else -> Color.White.copy(alpha = if (hovered) 1f else 0.74f)
        },
        animationSpec = tween(160),
        label = "desktop_nav_label_color",
    )
    val scale by animateFloatAsState(
        targetValue = if (hovered) 1.045f else 1f,
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "desktop_nav_label_hover",
    )
    Text(
        text = label,
        modifier = Modifier
            .scale(scale)
            .then(
                if (isTelevision && selected) {
                    Modifier.background(Color.White, RoundedCornerShape(24.dp))
                } else {
                    Modifier
                },
            )
            .hoverable(interactionSource)
            .then(if (isTelevision) Modifier.tvFocusOutline(24.dp, strokeWidth = 3.dp) else Modifier)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .then(if (isTelevision) Modifier.padding(horizontal = 14.dp, vertical = 8.dp) else Modifier),
        color = color,
        style = (if (isTelevision) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium).copy(
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            letterSpacing = 0.1.sp,
        ),
    )
}

internal fun desktopNavigationLabelFraction(
    style: NavBarStyle,
    isHomeSelected: Boolean,
    isHeroEnabled: Boolean,
    isHovered: Boolean,
    profileSwitcherOpen: Boolean,
    isScrolledAwayFromTop: Boolean,
): Float = when (style) {
    NavBarStyle.EXPANDED -> 1f
    NavBarStyle.COMPACT -> 0f
    else -> when {
        isHovered || profileSwitcherOpen -> 1f
        isHomeSelected && isHeroEnabled -> 0f
        isHomeSelected && isScrolledAwayFromTop -> 0f
        else -> 1f
    }
}
