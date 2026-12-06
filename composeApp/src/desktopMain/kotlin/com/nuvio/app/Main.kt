package com.nuvio.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.SwingWindow
import androidx.compose.ui.configureSwingGlobalsForCompose
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.deeplink.handleAppUrl
import com.nuvio.app.core.diagnostics.SentryInitializer
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.p2p.P2pStreamingEngine
import com.nuvio.app.features.plugins.configureDesktopQuickJsLibrary
import com.nuvio.app.features.player.PlatformPlayerSurface
import com.nuvio.app.features.player.PlayerScreen
import com.nuvio.app.features.player.desktop.DesktopAppFullscreenController
import com.nuvio.app.features.player.desktop.DesktopHostOs
import com.nuvio.app.features.player.desktop.DesktopWindowGeometry
import com.nuvio.app.features.player.desktop.DesktopWindowModeStorage
import com.nuvio.app.features.player.desktop.NativePlayerBridge
import com.nuvio.app.features.player.desktop.applyNativeDesktopWindowChrome
import com.nuvio.app.features.player.desktop.DesktopWindowTitleBarHost
import com.nuvio.app.features.player.desktop.configureMacosWindowBeforePeer
import com.nuvio.app.features.player.desktop.installDesktopAppFullscreenShortcuts
import com.nuvio.app.features.player.desktop.preloadNativePlayerBridgeAsync
import com.nuvio.app.features.player.desktop.registerDesktopAppFullscreenToggle
import com.nuvio.app.features.player.desktop.trackMaximizedBoundsForCurrentScreen
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.settings.AppIconRepository
import com.nuvio.app.features.settings.applyDesktopRendererPreference
import com.nuvio.app.features.settings.transparentPreviewResource
import com.nuvio.app.DesktopUiMcpServer
import java.awt.Desktop
import javax.imageio.ImageIO
import java.awt.Color as AwtColor
import javax.swing.JComponent

private val NuvioDesktopNativeBackground = AwtColor(0x0D, 0x0D, 0x0D)
private const val MacosDarkAquaAppearance = "NSAppearanceNameDarkAqua"

@OptIn(ExperimentalComposeUiApi::class)
fun main(args: Array<String>) {
    installCrashLog()
    // Desktop has the cores and memory to query every provider in parallel.
    // Same as phones: 12 at a time so the best providers (started first) get the bandwidth
    // instead of 24 fighting over it and slow ones like 4KHDHub timing out.
    com.nuvio.app.features.plugins.PluginConcurrency.limit = 12
    // On Linux, initialize GTK BEFORE AWT/Compose/Skia to prevent GdkDisplayManager
    // type registration conflict (Skiko partially loads GDK without full GTK init).
    if (System.getProperty("os.name", "").lowercase().contains("linux")) {
        runCatching { NativePlayerBridge.initGtkEarly() }
    }
    applyDesktopRendererPreference()
    SentryInitializer.start()
    configureDesktopQuickJsLibrary()
    configureDesktopChrome()
    configureLinuxSwingGlobalsBeforeAwt()
    installDesktopOpenUriHandler()
    handleDesktopLaunchArgs(args)
    preloadNativePlayerBridgeAsync()
    DesktopUiMcpServer.startFromEnvironment()
    // Load cached profile data synchronously so the profile color is available
    // on the very first Compose frame (matching Android's SharedPreferences behavior).
    ProfileRepository.loadCachedProfiles()
    AppIconRepository.ensureLoaded()

    application {
        val appIconState by AppIconRepository.state.collectAsState()
        val smokePlayerUrl = (
            System.getProperty("nuvio.desktop.smokePlayerUrl")
                ?: System.getenv("NUVIO_DESKTOP_SMOKE_PLAYER_URL")
            )
            ?.takeIf { it.isNotBlank() }
        val smokePlayerControls = (
            System.getProperty("nuvio.desktop.smokePlayerControls")
                ?: System.getenv("NUVIO_DESKTOP_SMOKE_PLAYER_CONTROLS")
            ).equals("1", ignoreCase = true)
        val wasFullscreenOnLastExit = remember { DesktopWindowModeStorage.loadWasFullscreen() }
        val wasMaximizedOnLastExit = remember { DesktopWindowModeStorage.loadWasMaximized() }
        val savedGeometry = remember { DesktopWindowModeStorage.loadWindowedGeometry() }
        val restoresMaximizedWindowPlacement = DesktopHostOs.current != DesktopHostOs.MACOS
        val initialPlacement = when {
            wasFullscreenOnLastExit && DesktopHostOs.current != DesktopHostOs.WINDOWS -> {
                WindowPlacement.Fullscreen
            }
            wasMaximizedOnLastExit == true -> {
                WindowPlacement.Maximized
            }
            else -> WindowPlacement.Floating
        }
        val initialWidth = (savedGeometry?.width ?: 1280f).dp
        val initialHeight = (savedGeometry?.height ?: 800f).dp
        val initialPosition = savedGeometry?.takeIf { it.x >= 0f && it.y >= 0f && it.width >= 400f && it.height >= 300f }
            ?.let { WindowPosition.Absolute(x = it.x.dp, y = it.y.dp) }
            ?: WindowPosition.Aligned(androidx.compose.ui.Alignment.Center)
        val windowState = rememberWindowState(
            width = initialWidth,
            height = initialHeight,
            position = initialPosition,
            placement = initialPlacement,
        )
        val fullscreenController = remember { DesktopAppFullscreenController() }

        SwingWindow(
            onCloseRequest = {
                P2pStreamingEngine.shutdown()
                DesktopUiMcpServer.stop()
                SentryInitializer.close()
                exitApplication()
            },
            title = when {
                smokePlayerUrl == null -> "Morrow"
                smokePlayerControls -> "Morrow Player Review"
                else -> "Morrow Player Smoke"
            },
            state = windowState,
            icon = painterResource(appIconState.selected.transparentPreviewResource),
            init = ::configureMacosWindowBeforePeer,
        ) {
            SideEffect {
                window.background = NuvioDesktopNativeBackground
                window.rootPane.background = NuvioDesktopNativeBackground
                window.contentPane.background = NuvioDesktopNativeBackground
                (window.contentPane as? JComponent)?.isOpaque = true
            }
            LaunchedEffect(window) {
                window.isVisible = true
                window.toFront()
                window.requestFocus()
                DesktopUiMcpServer.attachWindow(window)
            }
            LaunchedEffect(window, appIconState.selected) {
                com.nuvio.app.features.settings.WindowsAppShortcutIconUpdater.updateAsync(
                    appIconState.selected, updateAllUsers = false, onComplete = {},
                )
                val backgroundSuffix = "-transparent"
                val iconPath = "icons/app-icon-${appIconState.selected.key}$backgroundSuffix.png"
                Thread.currentThread().contextClassLoader.getResourceAsStream(iconPath)?.use { stream ->
                    ImageIO.read(stream)?.let { image ->
                        window.iconImages = listOf(image)
                    }
                }
            }

            LaunchedEffect(window) {
                applyNativeDesktopWindowChrome(window)
                installLinuxExtendedMouseButtons()
                // Windows fullscreen is emulated natively and isn't reflected by
                // WindowPlacement, so it must be re-applied once the window peer exists.
                fullscreenController.applyRestoredFullscreenState(window, windowState, wasFullscreenOnLastExit)
            }
            LaunchedEffect(windowState) {
                // Covers OS-driven placement changes too (e.g. the native macOS
                // green-button fullscreen toggle), not just our own shortcuts.
                if (DesktopHostOs.current != DesktopHostOs.WINDOWS) {
                    snapshotFlow { windowState.placement }
                        .collect { placement ->
                            DesktopWindowModeStorage.saveWasFullscreen(placement == WindowPlacement.Fullscreen)
                        }
                }
            }
            LaunchedEffect(windowState) {
                // Only persist geometry while windowed: fullscreen/native-Windows-fullscreen
                // coordinates aren't a meaningful "windowed position" to restore later.
                snapshotFlow { Triple(windowState.placement, windowState.position, windowState.size) }
                    .collect { (placement, position, size) ->
                        val isFullscreen = fullscreenController.isFullscreen(window, windowState)
                        if (!isFullscreen && restoresMaximizedWindowPlacement) {
                            DesktopWindowModeStorage.saveWasMaximized(placement == WindowPlacement.Maximized)
                        }
                        val isWindowed = placement == WindowPlacement.Floating && !isFullscreen
                        if (isWindowed && position.isSpecified && position.x.value >= -200f && position.y.value >= -200f) {
                            DesktopWindowModeStorage.saveWindowedGeometry(
                                DesktopWindowGeometry(
                                    x = position.x.value,
                                    y = position.y.value,
                                    width = size.width.value,
                                    height = size.height.value,
                                ),
                            )
                        }
                    }
            }
            DisposableEffect(window, windowState) {
                val unregisterFullscreenToggle = registerDesktopAppFullscreenToggle(
                    handler = { targetWindow ->
                        if (targetWindow == null || targetWindow === window) {
                            fullscreenController.toggle(window, windowState)
                            DesktopWindowModeStorage.saveWasFullscreen(
                                fullscreenController.isFullscreen(window, windowState),
                            )
                        }
                    },
                    isFullscreen = { targetWindow ->
                        (targetWindow == null || targetWindow === window) &&
                            fullscreenController.isFullscreen(window, windowState)
                    },
                )
                val uninstallFullscreenShortcuts = installDesktopAppFullscreenShortcuts(window)
                val uninstallEscapeBack = installDesktopEscapeBack(
                    window = window,
                    isFullscreen = { fullscreenController.isFullscreen(window, windowState) },
                    exitFullscreen = {
                        fullscreenController.toggle(window, windowState)
                        DesktopWindowModeStorage.saveWasFullscreen(
                            fullscreenController.isFullscreen(window, windowState),
                        )
                    },
                )
                val untrackMaximizedBounds = window.trackMaximizedBoundsForCurrentScreen()
                onDispose {
                    fullscreenController.dispose(window)
                    uninstallFullscreenShortcuts()
                    uninstallEscapeBack()
                    untrackMaximizedBounds()
                    unregisterFullscreenToggle()
                }
            }

            if (smokePlayerUrl == null) {
                // Windows: app-drawn caption buttons + drag strip instead of the system caption.
                DesktopWindowTitleBarHost(window) {
                    App(bypassAppGate = false)
                }
            } else {
                NuvioTheme {
                    if (smokePlayerControls) {
                        PlayerScreen(
                            profileId = 1,
                            title = "Morrow Player Review",
                            sourceUrl = smokePlayerUrl,
                            providerName = "Public review sample",
                            streamTitle = "Playback controls review",
                            streamSubtitle = "Sample video · Desktop UI review",
                            onBack = { releaseBeforeBack ->
                                releaseBeforeBack({}, {})
                            },
                            modifier = Modifier.fillMaxSize(),
                            episodeTitle = null,
                            contentType = "movie",
                            parentMetaId = "morrow-desktop-player-review",
                            parentMetaType = "movie",
                        )
                    } else {
                        // The surface reads LocalNuvioPlatformDensity, which NuvioTheme provides.
                        PlatformPlayerSurface(
                            sourceUrl = smokePlayerUrl,
                            modifier = Modifier.fillMaxSize(),
                            onControllerReady = {},
                            onSnapshot = {},
                            onError = {},
                        )
                    }
                }
            }
        }
    }
}

// Escape = back. This runs after the focused component has handled the key, so an
// Escape that Compose already used (a dialog, a popup, a menu) is left alone; only an
// unused Escape leaves fullscreen first, then goes back like the back button.
// The player's controls live in an embedded WebView that handles Escape itself while
// it has keyboard focus; this covers the player when the focus is on the app window.
private fun installDesktopEscapeBack(
    window: java.awt.Window,
    isFullscreen: () -> Boolean,
    exitFullscreen: () -> Unit,
): () -> Unit {
    val processor = java.awt.KeyEventPostProcessor { event ->
        if (event.id != java.awt.event.KeyEvent.KEY_PRESSED ||
            event.keyCode != java.awt.event.KeyEvent.VK_ESCAPE ||
            event.isConsumed ||
            event.modifiersEx != 0
        ) {
            return@KeyEventPostProcessor false
        }
        val source = event.component
        val sourceWindow = source as? java.awt.Window ?: javax.swing.SwingUtilities.getWindowAncestor(source)
        if (sourceWindow !== window) return@KeyEventPostProcessor false
        val handled = runCatching {
            if (isFullscreen()) {
                exitFullscreen()
                true
            } else {
                com.nuvio.app.core.ui.DesktopEscapeBack.dispatch()
            }
        }.getOrDefault(false)
        if (handled) event.consume()
        handled
    }
    val focusManager = java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager()
    focusManager.addKeyEventPostProcessor(processor)
    return { focusManager.removeKeyEventPostProcessor(processor) }
}

private fun configureDesktopChrome() {
    if (System.getProperty("os.name").contains("mac", ignoreCase = true)) {
        System.setProperty("apple.awt.application.appearance", MacosDarkAquaAppearance)
    }
}

// application {} applies Compose's Swing globals, which on Linux include Skiko's
// display-scale detection (it sets sun.java2d.uiScale). AWT reads that property
// once, when its graphics environment starts, and installDesktopOpenUriHandler()
// starts it before application {} runs, which left the UI at 1x on HiDPI Linux
// desktops (#514). Apply the globals before anything touches AWT.
@OptIn(ExperimentalComposeUiApi::class)
private fun configureLinuxSwingGlobalsBeforeAwt() {
    if (DesktopHostOs.current != DesktopHostOs.LINUX) return
    if (System.getProperty("compose.application.configure.swing.globals") != "true") return
    // Skiko's detection overwrites sun.java2d.uiScale, so keep an explicitly
    // set scale (the documented #514 workaround) working by skipping it.
    configureSwingGlobalsForCompose(
        useAutoDpiOnLinux = System.getProperty("sun.java2d.uiScale") == null &&
            System.getProperty("skiko.linux.autodpi", "true") == "true",
    )
}

private fun installDesktopOpenUriHandler() {
    if (!Desktop.isDesktopSupported()) return
    val desktop = runCatching { Desktop.getDesktop() }.getOrNull() ?: return
    if (!desktop.isSupported(Desktop.Action.APP_OPEN_URI)) return

    runCatching {
        desktop.setOpenURIHandler { event ->
            event.uri
                ?.toString()
                ?.trim()
                ?.takeIf(::isDesktopAppUrl)
                ?.let(::handleAppUrl)
        }
    }
}

private fun handleDesktopLaunchArgs(args: Array<String>) {
    args.asSequence()
        .map(String::trim)
        .filter(::isDesktopAppUrl)
        .forEach(::handleAppUrl)
}

private fun isDesktopAppUrl(value: String): Boolean =
    value.startsWith("nuvio://", ignoreCase = true) ||
        value.startsWith("stremio://", ignoreCase = true)


/**
 * Write any uncaught error to %LOCALAPPDATA%\Morrow\logs\crash.log (or ~/.morrow/logs) so a crash
 * leaves evidence. Background-thread errors are logged and the app keeps running.
 */
private fun installCrashLog() {
    val base = System.getenv("LOCALAPPDATA")?.let { java.io.File(it, "Morrow") }
        ?: java.io.File(System.getProperty("user.home"), ".morrow")
    val logFile = java.io.File(base, "logs/crash.log")
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        runCatching {
            logFile.parentFile?.mkdirs()
            if (logFile.length() > 2_000_000L) logFile.delete()
            logFile.appendText(
                "=== ${java.time.LocalDateTime.now()} thread=${thread.name} ===\n" +
                    error.stackTraceToString() + "\n",
            )
        }
        // The UI thread can't safely continue after an error; let the default handling run there.
        if (thread.name.startsWith("AWT-EventQueue") || thread.name == "main") {
            previous?.uncaughtException(thread, error)
        }
    }
}
