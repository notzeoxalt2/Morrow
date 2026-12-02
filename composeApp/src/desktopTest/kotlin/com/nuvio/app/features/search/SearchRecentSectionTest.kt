package com.nuvio.app.features.search

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nuvio.app.core.ui.NuvioTheme
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchRecentSectionTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun clickingRecentQuerySelectsIt() {
        val selectedQuery = mutableStateOf("")
        val recentSearches = listOf("Attack on Titan", "Re:Zero")

        compose.setContent {
            NuvioTheme {
                SearchRecentSection(
                    recentSearches = recentSearches,
                    onSearchPress = { selectedQuery.value = it },
                    onRemoveSearch = {},
                )
            }
        }

        compose.onNodeWithText("Attack on Titan").performClick()

        compose.runOnIdle {
            assertEquals("Attack on Titan", selectedQuery.value)
        }
    }

    @Test
    fun removingRecentQueryDoesNotSelectIt() {
        val selectedQuery = mutableStateOf("")
        val recentSearches = mutableStateOf(listOf("Attack on Titan"))

        compose.setContent {
            NuvioTheme {
                SearchRecentSection(
                    recentSearches = recentSearches.value,
                    onSearchPress = { selectedQuery.value = it },
                    onRemoveSearch = { query ->
                        recentSearches.value = recentSearches.value - query
                    },
                )
            }
        }

        compose.onNodeWithContentDescription("Remove recent search").performClick()

        compose.runOnIdle {
            assertEquals(emptyList(), recentSearches.value)
            assertEquals("", selectedQuery.value)
        }
    }
}
