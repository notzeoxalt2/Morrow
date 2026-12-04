package com.nuvio.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppImageMemoryCachePolicyTest {
    @Test
    fun desktopDecodedImageCacheHasAFixedCeiling() {
        assertEquals(160L * 1024 * 1024, imageMemoryCacheLimitBytes(isDesktop = true, isLowEndDevice = false))
    }

    @Test
    fun lowEndDeviceUsesTheSmallerCacheLimit() {
        assertEquals(64L * 1024 * 1024, imageMemoryCacheLimitBytes(isDesktop = false, isLowEndDevice = true))
    }

    @Test
    fun regularMobileDevicesUsePlatformSizedCache() {
        assertNull(imageMemoryCacheLimitBytes(isDesktop = false, isLowEndDevice = false))
    }
}
