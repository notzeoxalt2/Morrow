package com.nuvio.app.features.profiles

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.nuvio.app.core.ui.NuvioTheme
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w1400dp-h1400dp-mdpi")
class AvatarPickerTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun platformAndCollectionFiltersShowRealBrandedCatalogs() {
        val selectedAvatar = mutableStateOf<String?>("netflix-classic-1")
        val avatars = listOf(
            AvatarCatalogItem(
                id = "netflix-classic-1",
                displayName = "Netflix Classic 1",
                category = "Netflix · Classics",
            ),
            AvatarCatalogItem(
                id = "netflix-stranger-1",
                displayName = "Stranger Things 1",
                category = "Netflix · Stranger Things",
            ),
            AvatarCatalogItem(
                id = "crunchyroll-hime-1",
                displayName = "Crunchyroll Hime 1",
                category = "Crunchyroll · Classics",
            ),
            AvatarCatalogItem(
                id = "community-avatar",
                displayName = "Community Avatar",
                category = "Community",
            ),
        )

        compose.setContent {
            NuvioTheme {
                Box {
                    AvatarPicker(
                        avatars = avatars,
                        selectedAvatarId = selectedAvatar.value,
                        onAvatarSelected = { selectedAvatar.value = it.id },
                        modifier = Modifier.testTag("avatars"),
                    )
                }
            }
        }

        compose.onNodeWithTag("avatars").assertExists()
        compose.onNodeWithContentDescription("Netflix Classic 1").assertExists()
        compose.onNodeWithContentDescription("Stranger Things 1").assertDoesNotExist()
        compose.onNodeWithContentDescription("Crunchyroll Hime 1").assertDoesNotExist()

        compose.onNodeWithText("Stranger Things").performClick()
        compose.onNodeWithContentDescription("Stranger Things 1").performClick()
        compose.runOnIdle { assertEquals("netflix-stranger-1", selectedAvatar.value) }

        compose.onNodeWithText("Crunchyroll").performClick()
        compose.onNodeWithContentDescription("Crunchyroll Hime 1").performClick()
        compose.runOnIdle { assertEquals("crunchyroll-hime-1", selectedAvatar.value) }

        compose.onNodeWithText("More").performClick()
        compose.onNodeWithContentDescription("Community Avatar").performClick()
        compose.runOnIdle { assertEquals("community-avatar", selectedAvatar.value) }
    }
}
