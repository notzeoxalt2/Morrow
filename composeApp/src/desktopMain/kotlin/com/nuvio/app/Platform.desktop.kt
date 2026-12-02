package com.nuvio.app

class DesktopPlatform : Platform {
    override val name: String = "Desktop ${System.getProperty("os.name").orEmpty()}".trim()
}

actual fun getPlatform(): Platform = DesktopPlatform()

internal actual val isIos: Boolean = false
internal actual val isDesktop: Boolean = true
internal actual val isWindows: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("win")
internal actual val isTv: Boolean = false
internal actual val isLowEndDevice: Boolean = false
internal actual val supportsPosterNavigationMotion: Boolean = false
