package com.nuvio.app.features.profiles

/**
 * Real Crunchyroll profile artwork. Crunchyroll's legacy avatar CDN now rejects public
 * requests, so these current image URLs point at a public mirror of the original artwork.
 */
object CrunchyrollAvatars {
    private data class AvatarAsset(
        val id: String,
        val fileName: String,
        val displayName: String,
    )

    private const val AVATAR_BASE_URL =
        "https://raw.githubusercontent.com/eueueue292/Fusion-Profile-Avatars/main/" +
            "Crunchyroll%20Classic%20Collection/"

    private val assets = listOf(
        AvatarAsset("crunchyroll-hime-1", "Classic%20Hime%20Avatar%201.PNG", "Crunchyroll Hime · 1"),
        AvatarAsset("crunchyroll-hime-2", "Classic%20Hime%20Avatar%202.PNG", "Crunchyroll Hime · 2"),
        AvatarAsset("crunchyroll-hime-3", "Classic%20Hime%20Avatar%203.PNG", "Crunchyroll Hime · 3"),
        AvatarAsset("crunchyroll-sudachi-1", "Classic%20Sudachi%20Avatar%201.PNG", "Crunchyroll Sudachi · 1"),
        AvatarAsset("crunchyroll-sudachi-2", "Classic%20Sudachi%20Avatar%202.PNG", "Crunchyroll Sudachi · 2"),
        AvatarAsset("crunchyroll-sudachi-3", "Classic%20Sudachi%20Avatar%203.PNG", "Crunchyroll Sudachi · 3"),
        AvatarAsset("crunchyroll-yuzu-1", "Classic%20Yuzu%20Avatar%201.PNG", "Crunchyroll Yuzu · 1"),
        AvatarAsset("crunchyroll-yuzu-2", "Classic%20Yuzu%20Avatar%202.PNG", "Crunchyroll Yuzu · 2"),
        AvatarAsset("crunchyroll-yuzu-3", "Classic%20Yuzu%20Avatar%203.PNG", "Crunchyroll Yuzu · 3"),
    )

    val DEFAULT_CATALOG: List<AvatarCatalogItem> = assets.mapIndexed { index, asset ->
        AvatarCatalogItem(
            id = asset.id,
            displayName = asset.displayName,
            category = "Crunchyroll · Classics",
            storagePath = AVATAR_BASE_URL + asset.fileName,
            sortOrder = 156 + index,
            isActive = true,
            bgColor = "#F47521",
        )
    }
}
