package com.nuvio.app.features.profiles

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AvatarAccessTest {
    @Test
    fun supporterAvatarsAreOnlyPublishedWithAccess() {
        val standard = AvatarCatalogItem(id = "standard", storagePath = "standard.png")
        val supporter = AvatarCatalogItem(
            id = "supporter-gold",
            storagePath = "gold.png",
            localImageUrl = "file:///cache/supporter-gold.png",
            memberOnly = true,
        )

        assertEquals(
            listOf(standard),
            availableAvatarCatalog(listOf(standard), listOf(supporter), hasMemberAccess = false),
        )
        assertEquals(
            listOf(standard, supporter),
            availableAvatarCatalog(listOf(standard), listOf(supporter), hasMemberAccess = true),
        )
    }

    @Test
    fun bundledNetflixAndCrunchyrollAvatarsRemainAvailableWithRemoteCatalogs() {
        val catalog = withBundledAvatarCatalog(listOf(AvatarCatalogItem(id = "remote-standard")))

        assertTrue(catalog.any { it.id == "remote-standard" })
        assertTrue(catalog.any { it.id == "netflix-classic-1" })
        assertTrue(catalog.any { it.id == "crunchyroll-hime-1" })
        assertTrue(catalog.any { it.id == "crunchyroll-sudachi-2" })
        assertTrue(catalog.any { it.id == "crunchyroll-yuzu-3" })
        val crunchyroll = catalog.filter { it.category.startsWith("Crunchyroll") }
        assertEquals(9, crunchyroll.size)
        assertTrue(crunchyroll.all {
            it.storagePath.startsWith(
                "https://raw.githubusercontent.com/eueueue292/Fusion-Profile-Avatars/main/" +
                    "Crunchyroll%20Classic%20Collection/",
            )
        })
        assertEquals("Netflix · Classics", catalog.first { it.id == "netflix-classic-1" }.category)
        assertEquals("Crunchyroll · Classics", catalog.first { it.id == "crunchyroll-hime-1" }.category)
        assertTrue(catalog.filter { it.id.startsWith("netflix-") }.all {
            it.category.startsWith("Netflix · ")
            it.storagePath.startsWith("https://occ-")
        })
    }

    @Test
    fun supporterAvatarUsesAuthenticatedLocalAsset() {
        val supporter = AvatarCatalogItem(
            id = "supporter-gold",
            storagePath = "private/gold.png",
            localImageUrl = "file:///cache/supporter-gold.png",
            memberOnly = true,
        )

        assertEquals("file:///cache/supporter-gold.png", avatarImageUrl(supporter))
        assertNull(avatarImageUrl(supporter.copy(localImageUrl = null)))
    }
}
