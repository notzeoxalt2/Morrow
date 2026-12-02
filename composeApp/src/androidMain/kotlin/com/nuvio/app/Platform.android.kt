package com.nuvio.app

import android.app.ActivityManager
import android.os.Build

class AndroidPlatform : Platform {
    override val name: String = "Android ${Build.VERSION.SDK_INT}"
}

actual fun getPlatform(): Platform = AndroidPlatform()

internal actual val isIos: Boolean = false
internal actual val isDesktop: Boolean = false
internal actual val isWindows: Boolean = false
internal actual val isTv: Boolean
    get() = AndroidTvEnvironment.isTv
internal actual val isLowEndDevice: Boolean
    get() = AndroidDeviceEnvironment.isLowEnd

internal object AndroidTvEnvironment {
    @Volatile
    var isTv: Boolean = false
}

internal object AndroidDeviceEnvironment {
    @Volatile
    var isLowEnd: Boolean = false
}

internal actual val supportsPosterNavigationMotion: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
