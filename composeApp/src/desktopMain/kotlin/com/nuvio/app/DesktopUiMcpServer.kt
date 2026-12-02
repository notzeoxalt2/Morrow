package com.nuvio.app

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.navigation.DetailRoute
import com.nuvio.app.navigation.DownloadsSettingsRoute
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.awt.EventQueue
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.nio.file.Path
import java.util.concurrent.Executors
import javax.imageio.ImageIO

/**
 * Opt-in, loopback-only control surface for desktop UI review. It is not started by normal
 * packaged launches; set MORROW_UI_MCP_ENABLED=1 and a private token for a local dev run.
 */
internal object DesktopUiMcpServer {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var server: HttpServer? = null

    @Volatile
    private var authToken: String? = null

    @Volatile
    private var appWindow: Window? = null

    fun startFromEnvironment() {
        if (System.getenv("MORROW_UI_MCP_ENABLED") != "1" || server != null) return
        val token = System.getenv("MORROW_UI_MCP_TOKEN")?.takeIf { it.length >= 24 } ?: return
        val port = System.getenv("MORROW_UI_MCP_PORT")?.toIntOrNull()?.takeIf { it in 1024..65535 } ?: 37841

        runCatching {
            HttpServer.create(InetSocketAddress("127.0.0.1", port), 0).also { http ->
                authToken = token
                http.executor = Executors.newCachedThreadPool { task ->
                    Thread(task, "morrow-ui-mcp").apply { isDaemon = true }
                }
                http.createContext("/health") { exchange ->
                    if (exchange.requestMethod != "GET") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                    } else {
                        respondJson(exchange, 200, "{\"ok\":true}")
                    }
                }
                http.createContext("/status") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "GET") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                    } else {
                        val snapshot = DesktopUiControlBridgeState.snapshot.value
                        val body = buildJsonObject {
                            put("ok", true)
                            put("bridgeEnabled", DesktopUiControlBridgeState.enabled.value)
                            put("commandCollectorAttached", DesktopUiControlBridgeState.commandCollectorAttached.value)
                            put("consumedCommandCount", DesktopUiControlBridgeState.consumedCommandCount.value)
                            DesktopUiControlBridgeState.lastConsumedCommand.value?.let { put("lastConsumedCommand", it) }
                            DesktopUiControlBridgeState.lastDispatchState.value?.let { put("lastDispatchState", it) }
                            put("route", snapshot.route)
                            put("tab", snapshot.tab)
                            put("gate", snapshot.gate)
                            put("profileSelectionLoading", snapshot.profileSelectionLoading)
                            put("homeReady", snapshot.homeReady)
                            put("contentReady", snapshot.contentReady)
                            put("profileSwitchLoading", snapshot.profileSwitchLoading)
                            snapshot.activeProfileIndex?.let { put("activeProfileIndex", it) }
                            snapshot.title?.let { put("title", it) }
                        }
                        respondJson(exchange, 200, body.toString())
                    }
                } }
                http.createContext("/navigate") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                        return@withAuthorization
                    }
                    val tabName = requestBody(exchange)?.get("tab")?.jsonPrimitive?.contentOrNull
                    val tab = AppScreenTab.entries.firstOrNull { it.name.equals(tabName, ignoreCase = true) }
                    if (tab == null) {
                        respondJson(exchange, 400, "{\"error\":\"tab must be Home, Search, Library, or Settings\"}")
                        return@withAuthorization
                    }
                    val accepted = DesktopUiControlBridgeState.request(DesktopUiControlCommand.NavigateToTab(tab))
                    respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                } }
                http.createContext("/settings-page") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                        return@withAuthorization
                    }
                    val pageName = requestBody(exchange)?.get("pageName")?.jsonPrimitive?.contentOrNull
                    val page = pageName?.let { name ->
                        SettingsPage.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
                    }
                    if (page == null) {
                        val availablePages = SettingsPage.entries.joinToString { it.name }
                        respondJson(
                            exchange,
                            400,
                            "{\"error\":\"pageName must be one of: $availablePages\"}",
                        )
                        return@withAuthorization
                    }
                    val accepted = DesktopUiControlBridgeState.request(
                        DesktopUiControlCommand.NavigateToSettingsPage(page.name),
                    )
                    respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                } }
                http.createContext("/detail") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                        return@withAuthorization
                    }
                    val body = requestBody(exchange)
                    val type = body?.get("type")?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()
                    val id = body?.get("id")?.jsonPrimitive?.contentOrNull?.trim()
                    val title = body?.get("title")?.jsonPrimitive?.contentOrNull?.trim()?.takeIf(String::isNotEmpty)
                    val validType = type?.takeIf { it in setOf("movie", "series", "tv", "anime") }
                    val validId = id?.takeIf(String::isNotBlank)
                    if (validType == null || validId == null) {
                        respondJson(exchange, 400, "{\"error\":\"type must be movie, series, tv, or anime and id must be non-empty\"}")
                        return@withAuthorization
                    }
                    val accepted = DesktopUiControlBridgeState.request(
                        DesktopUiControlCommand.NavigateToDetail(validType, validId, title),
                    )
                    respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                } }
                http.createContext("/downloads") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                    } else {
                        val accepted = DesktopUiControlBridgeState.request(DesktopUiControlCommand.NavigateToDownloads)
                        respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                    }
                } }
                http.createContext("/player-demo") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                        return@withAuthorization
                    }
                    val demoFile = Path.of(System.getProperty("java.io.tmpdir"), "morrow-ui-review-sample.mp4")
                    if (!java.nio.file.Files.isRegularFile(demoFile) || java.nio.file.Files.size(demoFile) > 50L * 1024L * 1024L) {
                        respondJson(exchange, 409, "{\"error\":\"create the local review clip in the system temp directory first\"}")
                        return@withAuthorization
                    }
                    val accepted = DesktopUiControlBridgeState.request(
                        DesktopUiControlCommand.NavigateToPlayerDemo(demoFile.toUri().toString()),
                    )
                    respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                } }
                http.createContext("/cleanup-player-demo") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                    } else {
                        val accepted = DesktopUiControlBridgeState.request(
                            DesktopUiControlCommand.RemovePlayerDemoProgress,
                        )
                        respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                    }
                } }
                http.createContext("/profile") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                        return@withAuthorization
                    }
                    val profileIndex = requestBody(exchange)?.get("profileIndex")?.jsonPrimitive?.intOrNull
                    if (profileIndex == null || profileIndex < 1) {
                        respondJson(exchange, 400, "{\"error\":\"profileIndex must be a positive integer\"}")
                        return@withAuthorization
                    }
                    val accepted = DesktopUiControlBridgeState.request(
                        DesktopUiControlCommand.SelectProfile(profileIndex),
                    )
                    respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                } }
                http.createContext("/profile-selection") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                    } else {
                        val accepted = DesktopUiControlBridgeState.request(
                            DesktopUiControlCommand.ShowProfileSelection,
                        )
                        respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                    }
                } }
                http.createContext("/back") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                    } else {
                        val accepted = DesktopUiControlBridgeState.request(DesktopUiControlCommand.Back)
                        respondJson(exchange, if (accepted) 202 else 503, "{\"accepted\":$accepted}")
                    }
                } }
                http.createContext("/activate") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                    } else {
                        appWindow?.let { target ->
                            EventQueue.invokeLater {
                                if (target is Frame && (target.extendedState and Frame.ICONIFIED) != 0) {
                                    target.extendedState = target.extendedState and Frame.ICONIFIED.inv()
                                }
                                target.isVisible = true
                                if (!isWindowOnScreen(target)) {
                                    val usableBounds = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
                                    target.setLocation(
                                        usableBounds.x + ((usableBounds.width - target.width).coerceAtLeast(0) / 2),
                                        usableBounds.y + ((usableBounds.height - target.height).coerceAtLeast(0) / 2),
                                    )
                                }
                                target.toFront()
                                target.requestFocus()
                            }
                        }
                        respondJson(exchange, 202, "{\"accepted\":true}")
                    }
                } }
                http.createContext("/input") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "POST") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                        return@withAuthorization
                    }
                    val body = requestBody(exchange)
                    val action = body?.get("action")?.jsonPrimitive?.contentOrNull?.trim()?.lowercase()
                    val x = body?.get("x")?.jsonPrimitive?.intOrNull
                    val y = body?.get("y")?.jsonPrimitive?.intOrNull
                    val amount = body?.get("amount")?.jsonPrimitive?.intOrNull
                    val keyName = body?.get("key")?.jsonPrimitive?.contentOrNull?.trim()?.uppercase()
                    val keyCode = keyName?.let(REVIEW_KEY_CODES::get)
                    if (action !in setOf("move", "click", "scroll", "key")) {
                        respondJson(exchange, 400, "{\"error\":\"action must be move, click, scroll, or key\"}")
                        return@withAuthorization
                    }
                    if (action == "key" && keyCode == null) {
                        respondJson(exchange, 400, "{\"error\":\"key must be Enter, Escape, Space, Tab, arrows, Home, End, PageUp, or PageDown\"}")
                        return@withAuthorization
                    }
                    if (action != "key" && (x == null || y == null)) {
                        respondJson(exchange, 400, "{\"error\":\"move, click, and scroll require x and y window coordinates\"}")
                        return@withAuthorization
                    }
                    if (action == "scroll" && amount == null) {
                        respondJson(exchange, 400, "{\"error\":\"scroll requires an integer amount\"}")
                        return@withAuthorization
                    }
                    val target = appWindow
                    if (target == null || !target.isShowing || target.width < 1 || target.height < 1 || !isWindowOnScreen(target)) {
                        respondJson(exchange, 409, "{\"error\":\"Morrow window is minimized or outside the visible desktop; call /activate first\"}")
                        return@withAuthorization
                    }
                    if (action != "key" && (x !in 0 until target.width || y !in 0 until target.height)) {
                        respondJson(exchange, 400, "{\"error\":\"x and y must be inside the Morrow window\"}")
                        return@withAuthorization
                    }
                    EventQueue.invokeAndWait {
                        if (target is Frame && (target.extendedState and Frame.ICONIFIED) != 0) {
                            target.extendedState = target.extendedState and Frame.ICONIFIED.inv()
                        }
                        target.toFront()
                        target.requestFocus()
                    }
                    val robot = Robot(target.graphicsConfiguration.device)
                    robot.autoDelay = 35
                    when (action) {
                        "move" -> robot.mouseMove(target.locationOnScreen.x + x!!, target.locationOnScreen.y + y!!)
                        "click" -> {
                            robot.mouseMove(target.locationOnScreen.x + x!!, target.locationOnScreen.y + y!!)
                            robot.mousePress(InputEvent.BUTTON1_DOWN_MASK)
                            robot.mouseRelease(InputEvent.BUTTON1_DOWN_MASK)
                        }
                        "scroll" -> {
                            robot.mouseMove(target.locationOnScreen.x + x!!, target.locationOnScreen.y + y!!)
                            robot.mouseWheel(amount!!.coerceIn(-10, 10))
                        }
                        "key" -> {
                            robot.delay(100)
                            robot.keyPress(keyCode!!)
                            robot.keyRelease(keyCode)
                        }
                    }
                    robot.waitForIdle()
                    respondJson(exchange, 200, "{\"ok\":true,\"action\":\"$action\"}")
                } }
                http.createContext("/screenshot") { exchange -> withAuthorization(exchange) {
                    if (exchange.requestMethod != "GET") {
                        respondJson(exchange, 405, "{\"error\":\"method not allowed\"}")
                        return@withAuthorization
                    }
                    val target = appWindow
                    if (target == null || !target.isShowing || target.width < 1 || target.height < 1 || !isWindowOnScreen(target)) {
                        respondJson(exchange, 409, "{\"error\":\"Morrow window is minimized or outside the visible desktop; call /activate first\"}")
                        return@withAuthorization
                    }
                    val bounds = Rectangle(target.locationOnScreen, target.size)
                    val image = Robot(target.graphicsConfiguration.device).createScreenCapture(bounds)
                    val bytes = ByteArrayOutputStream().use { output ->
                        ImageIO.write(image, "png", output)
                        output.toByteArray()
                    }
                    exchange.responseHeaders.set("Content-Type", "image/png")
                    exchange.responseHeaders.set("Cache-Control", "no-store")
                    exchange.sendResponseHeaders(200, bytes.size.toLong())
                    exchange.responseBody.use { it.write(bytes) }
                } }
                http.start()
                server = http
                DesktopUiControlBridgeState.enable()
            }
        }.onFailure {
            authToken = null
        }
    }

    fun attachWindow(window: Window) {
        appWindow = window
    }

    fun stop() {
        server?.stop(0)
        server = null
        authToken = null
        appWindow = null
    }

    private inline fun withAuthorization(exchange: HttpExchange, block: () -> Unit) {
        val expected = authToken
        if (expected == null || exchange.requestHeaders.getFirst("Authorization") != "Bearer $expected") {
            respondJson(exchange, 401, "{\"error\":\"unauthorized\"}")
            return
        }
        runCatching(block).onFailure { error ->
            if (exchange.responseCode == -1) {
                respondJson(exchange, 500, "{\"error\":\"${error.message?.replace("\"", "'") ?: "internal error"}\"}")
            }
        }
    }

    private fun requestBody(exchange: HttpExchange) =
        runCatching {
            exchange.requestBody.bufferedReader().use { json.parseToJsonElement(it.readText()).jsonObject }
        }.getOrNull()

    private fun isWindowOnScreen(target: Window): Boolean {
        if (target is Frame && (target.extendedState and Frame.ICONIFIED) != 0) return false
        val bounds = target.bounds
        return GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.any { screen ->
            screen.defaultConfiguration.bounds.intersects(bounds)
        }
    }

    private fun respondJson(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.responseHeaders.set("Cache-Control", "no-store")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    private val REVIEW_KEY_CODES = mapOf(
        "ENTER" to KeyEvent.VK_ENTER,
        "ESCAPE" to KeyEvent.VK_ESCAPE,
        "SPACE" to KeyEvent.VK_SPACE,
        "TAB" to KeyEvent.VK_TAB,
        "LEFT" to KeyEvent.VK_LEFT,
        "RIGHT" to KeyEvent.VK_RIGHT,
        "UP" to KeyEvent.VK_UP,
        "DOWN" to KeyEvent.VK_DOWN,
        "HOME" to KeyEvent.VK_HOME,
        "END" to KeyEvent.VK_END,
        "PAGEUP" to KeyEvent.VK_PAGE_UP,
        "PAGEDOWN" to KeyEvent.VK_PAGE_DOWN,
    )
}
