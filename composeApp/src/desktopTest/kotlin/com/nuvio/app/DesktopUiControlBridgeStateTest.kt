package com.nuvio.app

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopUiControlBridgeStateTest {
    @Test
    fun navigationCommandWaitsForComposeCollector() = runBlocking {
        val queue = DesktopUiControlCommandQueue()
        val expected = DesktopUiControlCommand.NavigateToTab(AppScreenTab.Search)

        assertTrue(queue.request(expected))
        assertEquals(expected, queue.commands.first())
    }

    @Test
    fun settingsPageCommandWaitsForComposeCollector() = runBlocking {
        val queue = DesktopUiControlCommandQueue()
        val expected = DesktopUiControlCommand.NavigateToSettingsPage("Playback")

        assertTrue(queue.request(expected))
        assertEquals(expected, queue.commands.first())
    }

    @Test
    fun detailCommandWaitsForComposeCollector() = runBlocking {
        val queue = DesktopUiControlCommandQueue()
        val expected = DesktopUiControlCommand.NavigateToDetail("series", "tt0903747", "Breaking Bad")

        assertTrue(queue.request(expected))
        assertEquals(expected, queue.commands.first())
    }

    @Test
    fun downloadsCommandWaitsForComposeCollector() = runBlocking {
        val queue = DesktopUiControlCommandQueue()
        val expected = DesktopUiControlCommand.NavigateToDownloads

        assertTrue(queue.request(expected))
        assertEquals(expected, queue.commands.first())
    }

    @Test
    fun playerDemoCommandWaitsForComposeCollector() = runBlocking {
        val queue = DesktopUiControlCommandQueue()
        val expected = DesktopUiControlCommand.NavigateToPlayerDemo("file:///tmp/morrow-ui-review-sample.mp4")

        assertTrue(queue.request(expected))
        assertEquals(expected, queue.commands.first())
    }

    @Test
    fun playerDemoCleanupCommandWaitsForComposeCollector() = runBlocking {
        val queue = DesktopUiControlCommandQueue()
        val expected = DesktopUiControlCommand.RemovePlayerDemoProgress

        assertTrue(queue.request(expected))
        assertEquals(expected, queue.commands.first())
    }

    @Test
    fun profileSelectionCommandWaitsForComposeCollector() = runBlocking {
        val queue = DesktopUiControlCommandQueue()
        val expected = DesktopUiControlCommand.ShowProfileSelection

        assertTrue(queue.request(expected))
        assertEquals(expected, queue.commands.first())
    }
}
