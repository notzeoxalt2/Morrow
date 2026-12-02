package com.nuvio.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nuvio.app.core.ui.NuvioTheme
import com.nuvio.app.features.streams.StreamLaunch
import com.nuvio.app.features.streams.StreamsUiState
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertTrue

class StreamLoadingScreenDesktopTest {
    @get:Rule val compose = createComposeRule()

    @Test fun manualChoiceRemainsAvailableWhenLoadingStatusIsHidden() {
        val manualChoice = mutableStateOf(false)
        compose.setContent {
            NuvioTheme {
                StreamLoadingScreen(
                    launch = StreamLaunch(1, "series", "test:1:2", title = "Test series"),
                    state = StreamsUiState(),
                    showStatus = false,
                    resolvingDebridStream = false,
                    onBack = {},
                    onChooseServer = { manualChoice.value = true },
                )
            }
        }
        compose.onNodeWithText("Choose a server").performClick()
        compose.runOnIdle { assertTrue(manualChoice.value) }
    }
}
