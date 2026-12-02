package com.nuvio.app.features.details.components

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopDetailHeroLayoutTest {
    @Test
    fun `hero uses half of desktop viewport within readable bounds`() {
        assertEquals(450.dp, desktopDetailHeroHeight(900.dp))
        assertEquals(420.dp, desktopDetailHeroHeight(700.dp))
        assertEquals(660.dp, desktopDetailHeroHeight(1600.dp))
    }
}
