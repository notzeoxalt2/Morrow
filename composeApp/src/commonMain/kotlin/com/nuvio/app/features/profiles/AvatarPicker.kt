package com.nuvio.app.features.profiles

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

private const val NetflixAvatarProvider = "Netflix"
private const val CrunchyrollAvatarProvider = "Crunchyroll"
private const val OtherAvatarProvider = "More"

@Composable
internal fun AvatarPicker(
    avatars: List<AvatarCatalogItem>,
    selectedAvatarId: String?,
    onAvatarSelected: (AvatarCatalogItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (avatars.isEmpty()) return

    val providerFor: (AvatarCatalogItem) -> String = { avatar ->
        when {
            avatar.category.startsWith("$NetflixAvatarProvider ·") -> NetflixAvatarProvider
            avatar.category.startsWith("$CrunchyrollAvatarProvider ·") -> CrunchyrollAvatarProvider
            else -> OtherAvatarProvider
        }
    }
    val providers = remember(avatars) {
        listOf(NetflixAvatarProvider, CrunchyrollAvatarProvider, OtherAvatarProvider)
            .filter { provider -> avatars.any { providerFor(it) == provider } }
    }
    val savedProvider = avatars.firstOrNull { it.id == selectedAvatarId }?.let(providerFor)
    var selectedProvider by remember(avatars, selectedAvatarId) {
        mutableStateOf(savedProvider ?: providers.firstOrNull() ?: OtherAvatarProvider)
    }
    val providerAvatars = remember(avatars, selectedProvider) {
        avatars.filter { providerFor(it) == selectedProvider }
    }
    val categoryName: (AvatarCatalogItem) -> String = { avatar ->
        avatar.category
            .removePrefix("$selectedProvider ·")
            .trim()
            .ifBlank { "Other" }
    }
    val categories = remember(providerAvatars, selectedProvider) {
        providerAvatars.groupBy(categoryName)
    }
    val selectedAvatarCategory = providerAvatars
        .firstOrNull { it.id == selectedAvatarId }
        ?.let(categoryName)
    var selectedCategory by remember(providerAvatars, selectedAvatarId) {
        mutableStateOf(selectedAvatarCategory ?: categories.keys.firstOrNull().orEmpty())
    }
    val visibleAvatars = categories[selectedCategory].orEmpty()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            items(providers, key = { it }) { provider ->
                FilterChip(
                    selected = provider == selectedProvider,
                    onClick = { selectedProvider = provider },
                    label = { Text(provider, maxLines = 1) },
                )
            }
        }

        if (categories.size > 1) {
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
            ) {
                items(categories.keys.toList(), key = { it }) { category ->
                    FilterChip(
                        selected = category == selectedCategory,
                        onClick = { selectedCategory = category },
                        label = { Text(category, maxLines = 1) },
                    )
                }
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            items(visibleAvatars, key = { it.id }) { avatar ->
                AvatarChoiceItem(
                    avatar = avatar,
                    modifier = Modifier.size(64.dp),
                    isSelected = avatar.id == selectedAvatarId,
                    onClick = { onAvatarSelected(avatar) },
                )
            }
        }
    }
}

@Composable
private fun AvatarChoiceItem(
    avatar: AvatarCatalogItem,
    modifier: Modifier,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(
                avatar.bgColor?.let(::parseHexColor)
                    ?: MaterialTheme.colorScheme.surfaceVariant,
            )
            .border(
                width = if (isSelected) 3.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = avatarImageUrl(avatar),
            contentDescription = avatar.displayName,
            modifier = Modifier.fillMaxSize().clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
    }
}
