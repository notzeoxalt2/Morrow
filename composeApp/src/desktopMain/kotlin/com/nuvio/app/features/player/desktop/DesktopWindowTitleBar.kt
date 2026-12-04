package com.nuvio.app.features.player.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.LocalDesktopWindowControlsInset
import java.awt.Window
import kotlin.math.abs

/**
 * Windows: the system caption strip is removed (native WM_NCCALCSIZE/WM_NCHITTEST hooks in
 * player_bridge.cpp) and the app draws its own minimize / maximize / close at the top right.
 * Empty areas of the top bar drag the window (Aero Snap included) and a double-click there
 * maximizes. If the native hook can't be installed the normal caption simply stays.
 */
internal object DesktopWindowTitleBar {
    const val FLAG_HOVER_MAX = 1
    const val FLAG_PRESSED_MAX = 2
    const val FLAG_MAXIMIZED = 4
    const val FLAG_ACTIVE = 8

    /** Latest state from the native window procedure (written on the AWT toolkit thread). */
    val flags = mutableIntStateOf(0)
    var installed by mutableStateOf(false)
        private set
    private var hwnd = 0L

    fun install(window: Window): Boolean {
        if (DesktopHostOs.current != DesktopHostOs.WINDOWS || !window.isDisplayable) return false
        if (System.getenv("MORROW_SYSTEM_TITLE_BAR") == "1") return false
        if (installed) return true
        val pointer = runCatching { AwtNativeViewResolver.resolveNativeViewPointer(window) }.getOrNull() ?: return false
        if (pointer == 0L) return false
        val ok = runCatching {
            NativePlayerBridge.installCustomTitleBar(pointer) { newFlags -> flags.intValue = newFlags }
        }.getOrDefault(false)
        if (ok) {
            hwnd = pointer
            installed = true
        }
        return ok
    }

    fun setMaxButtonBounds(left: Int, top: Int, right: Int, bottom: Int) {
        if (!installed) return
        runCatching { NativePlayerBridge.setCustomTitleBarMaxButton(hwnd, left, top, right, bottom) }
    }

    fun beginDrag() {
        if (installed) runCatching { NativePlayerBridge.beginCustomTitleBarDrag(hwnd) }
    }

    fun minimize() = command(0)
    fun toggleMaximize() = command(1)
    fun close() = command(2)

    private fun command(value: Int) {
        if (installed) runCatching { NativePlayerBridge.windowSystemCommand(hwnd, value) }
    }
}

internal fun interface WindowChromeStateListener {
    fun onWindowChromeState(flags: Int)
}

private val CaptionButtonWidth = 46.dp
private val CaptionButtonHeight = 32.dp
private val CaptionButtonsTop = 15.dp      // centred on the nav bar row (10dp padding + 42dp row)
private val CaptionButtonsEnd = 8.dp
private val DragStripHeight = 64.dp
private val CloseHoverRed = Color(0xFFC42B1C)
private val ClosePressedRed = Color(0xFFB22A1B)

/**
 * Wraps the whole app. Draws the caption buttons over everything at the top right and turns
 * presses on empty parts of the top strip into native window drags.
 */
@Composable
internal fun DesktopWindowTitleBarHost(window: ComposeWindow, content: @Composable () -> Unit) {
    LaunchedEffect(window) { DesktopWindowTitleBar.install(window) }
    val flags = DesktopWindowTitleBar.flags.intValue
    val active = DesktopWindowTitleBar.installed && (flags and DesktopWindowTitleBar.FLAG_ACTIVE) != 0
    val density = LocalDensity.current
    val reservedWidth = if (active) CaptionButtonWidth * 3 + CaptionButtonsEnd else 0.dp

    Box(
        Modifier
            .fillMaxSize()
            .then(if (active) Modifier.windowDragStrip(with(density) { DragStripHeight.toPx() }) else Modifier),
    ) {
        CompositionLocalProvider(LocalDesktopWindowControlsInset provides reservedWidth) {
            content()
        }
        if (active) {
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = CaptionButtonsTop, end = CaptionButtonsEnd),
            ) {
                CaptionButton(CaptionGlyph.Minimize, "Minimize", onClick = DesktopWindowTitleBar::minimize)
                CaptionButton(
                    glyph = if ((flags and DesktopWindowTitleBar.FLAG_MAXIMIZED) != 0) CaptionGlyph.Restore else CaptionGlyph.Maximize,
                    description = if ((flags and DesktopWindowTitleBar.FLAG_MAXIMIZED) != 0) "Restore" else "Maximize",
                    // Windows hit-tests this one as HTMAXBUTTON (snap layouts), so hover/press
                    // come from the native side; a click that still reaches Compose also works.
                    nativeHover = (flags and DesktopWindowTitleBar.FLAG_HOVER_MAX) != 0,
                    nativePressed = (flags and DesktopWindowTitleBar.FLAG_PRESSED_MAX) != 0,
                    reportBounds = true,
                    onClick = DesktopWindowTitleBar::toggleMaximize,
                )
                CaptionButton(CaptionGlyph.Close, "Close", isClose = true, onClick = DesktopWindowTitleBar::close)
            }
        }
    }
}

/**
 * Press on the top strip that no child consumed (clickables consume their press) -> native drag.
 * A press that a child did take but that then moves like a drag (e.g. on a clickable hero
 * banner) also moves the window. Two quick presses in place -> maximize/restore.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.windowDragStrip(stripHeightPx: Float): Modifier = pointerInput(stripHeightPx) {
    var lastPressAt = 0L
    var lastPressPosition = Offset.Zero
    val slop = viewConfiguration.touchSlop
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Final)
            if (event.type != PointerEventType.Press || event.button != PointerButton.Primary) continue
            val change = event.changes.firstOrNull() ?: continue
            if (change.position.y > stripHeightPx) continue
            val now = change.uptimeMillis
            val position = change.position
            if (!change.isConsumed) {
                val isDoubleClick = now - lastPressAt <= 500 &&
                    abs(position.x - lastPressPosition.x) <= slop &&
                    abs(position.y - lastPressPosition.y) <= slop
                if (isDoubleClick) {
                    lastPressAt = 0L
                    DesktopWindowTitleBar.toggleMaximize()
                } else {
                    lastPressAt = now
                    lastPressPosition = position
                    DesktopWindowTitleBar.beginDrag()
                }
                continue
            }
            // Consumed press: drag the window only once the pointer really moves.
            while (true) {
                val moveEvent = awaitPointerEvent(PointerEventPass.Final)
                val moved = moveEvent.changes.firstOrNull() ?: break
                if (!moved.pressed) break
                if (moved.isConsumed) break
                if (abs(moved.position.x - position.x) > slop * 2 || abs(moved.position.y - position.y) > slop * 2) {
                    DesktopWindowTitleBar.beginDrag()
                    break
                }
            }
        }
    }
}

private enum class CaptionGlyph { Minimize, Maximize, Restore, Close }

@Composable
private fun CaptionButton(
    glyph: CaptionGlyph,
    description: String,
    isClose: Boolean = false,
    nativeHover: Boolean = false,
    nativePressed: Boolean = false,
    reportBounds: Boolean = false,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val isHovered = hovered || nativeHover
    val isPressed = pressed || nativePressed
    val background by animateColorAsState(
        targetValue = when {
            isClose && isPressed -> ClosePressedRed
            isClose && isHovered -> CloseHoverRed
            isPressed -> Color.White.copy(alpha = 0.10f)
            isHovered -> Color.White.copy(alpha = 0.16f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 120),
        label = "caption_button_background",
    )
    val glyphColor = if (isClose && isHovered) Color.White else Color.White.copy(alpha = if (isHovered) 1f else 0.86f)
    Box(
        modifier = Modifier
            .size(CaptionButtonWidth, CaptionButtonHeight)
            .clip(RoundedCornerShape(4.dp))
            .background(background)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = description }
            .then(
                if (reportBounds) {
                    Modifier.onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInWindow()
                        DesktopWindowTitleBar.setMaxButtonBounds(
                            bounds.left.toInt(),
                            bounds.top.toInt(),
                            bounds.right.toInt(),
                            bounds.bottom.toInt(),
                        )
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(10.dp)) { drawCaptionGlyph(glyph, glyphColor) }
    }
}

// Windows 11-like glyphs: 10dp box, 1dp hairlines.
private fun DrawScope.drawCaptionGlyph(glyph: CaptionGlyph, color: Color) {
    val stroke = 1.dp.toPx()
    val w = size.width
    val h = size.height
    val half = stroke / 2f
    when (glyph) {
        CaptionGlyph.Minimize -> drawLine(color, Offset(0f, h / 2f), Offset(w, h / 2f), stroke)
        CaptionGlyph.Maximize -> drawRoundRect(
            color = color,
            topLeft = Offset(half, half),
            size = Size(w - stroke, h - stroke),
            cornerRadius = CornerRadius(1.5.dp.toPx()),
            style = Stroke(stroke),
        )
        CaptionGlyph.Restore -> {
            val inset = 2.dp.toPx()
            drawRoundRect(
                color = color,
                topLeft = Offset(half, inset + half),
                size = Size(w - inset - stroke, h - inset - stroke),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
                style = Stroke(stroke),
            )
            // Back window: only its top and right edges show.
            drawLine(color, Offset(inset + half, half), Offset(w - half, half), stroke)
            drawLine(color, Offset(w - half, half), Offset(w - half, h - inset - half), stroke)
        }
        CaptionGlyph.Close -> {
            drawLine(color, Offset(0f, 0f), Offset(w, h), stroke)
            drawLine(color, Offset(w, 0f), Offset(0f, h), stroke)
        }
    }
}
