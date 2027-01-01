package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.PlatformCatalog
import com.example.core.RegionCurrency
import com.example.data.model.ClaimedGiveawayDoc
import com.example.data.model.DealItem
import com.example.data.model.ImportedLibraryGame
import com.example.data.model.UserProfileDoc
import com.example.data.model.WishlistEntry
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import java.util.Locale

enum class LibrarySourceType(val key: String, val label: String) {
    CLAIMED("claimed", "Claimed"),
    IMPORTED("imported", "Imported"),
    SAVED("saved", "Saved"),
}

enum class LibrarySortMode(val key: String, val label: String) {
    RECENT("recent", "Recent"),
    TITLE_ASC("title", "A–Z"),
    TOP_VALUE("value", "Top Value"),
}

@Immutable
data class LibraryShowcaseItem(
    val id: String,
    val title: String,
    val storeName: String,
    val platform: String,
    val source: LibrarySourceType,
    val coverUrl: String,
    val steamAppId: String = "",
    val genre: String = "",
    val releaseDate: String = "",
    val description: String = "",
    val worthUsd: Double = 0.0,
    val salePrice: Double = 0.0,
    val cheapestEver: Double = 0.0,
    val metacriticScore: Int = 0,
    val steamRatingPct: Int = 0,
    val personalNote: String = "",
    val actionUrl: String = "",
    val addedEpoch: Long = 0L,
    val playtimeHours: Double = 0.0,
    val rawWishlistEntry: WishlistEntry? = null,
) {
    fun toDealItem(): DealItem? {
        val entry = rawWishlistEntry ?: return null
        return DealItem(
            gameId = entry.gameId,
            dealId = "",
            storeId = "1",
            storeName = entry.storeName,
            title = entry.title,
            salePrice = entry.salePrice,
            normalPrice = entry.normalPrice,
            savingsPct = entry.savingsPct,
            dealRating = 0.0,
            metacriticScore = entry.metacriticScore,
            steamRatingPct = entry.steamRatingPct,
            steamRatingText = "",
            steamRatingCount = 0,
            steamAppId = extractSteamAppId(entry.thumbUrl).orEmpty(),
            thumbUrl = entry.thumbUrl,
            dealUrl = entry.dealUrl,
            releaseDateEpoch = 0L,
            cheapestEver = entry.cheapestEver,
        )
    }
}

/**
 * Combines Claimed, Imported, and Saved games into one clean showcase library.
 * Deduplicates by normalized title while preferring Claimed > Imported > Saved so
 * users don't see duplicate posters on their shelf.
 */
fun buildLibraryShowcaseItems(
    claimed: List<ClaimedGiveawayDoc>,
    imported: List<ImportedLibraryGame>,
    wishlist: List<WishlistEntry>,
    filter: LibrarySourceType? = null,
    sortMode: LibrarySortMode = LibrarySortMode.RECENT,
): List<LibraryShowcaseItem> {
    val all = mutableListOf<LibraryShowcaseItem>()
    val seenTitles = mutableSetOf<String>()

    fun normKey(title: String): String =
        title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "")

    claimed.forEach { claim ->
        val key = normKey(claim.title)
        if (key.isBlank() || seenTitles.add(key)) {
            all.add(
                LibraryShowcaseItem(
                    id = "claimed_${claim.giveawayId}",
                    title = claim.title,
                    storeName = inferStoreFromPlatforms(claim.platforms),
                    platform = claim.platforms.ifBlank { "PC" },
                    source = LibrarySourceType.CLAIMED,
                    coverUrl = claim.thumbnail.orEmpty(),
                    steamAppId = extractSteamAppId(claim.thumbnail).orEmpty(),
                    worthUsd = claim.worthUsd,
                    actionUrl = claim.claimUrl,
                    addedEpoch = claim.claimedAt?.toDate()?.time ?: 0L,
                ),
            )
        }
    }

    imported.forEach { game ->
        val key = normKey(game.title)
        if (key.isBlank() || seenTitles.add(key)) {
            all.add(
                LibraryShowcaseItem(
                    id = "imported_${game.matchKey}",
                    title = game.title,
                    storeName = game.store.ifBlank { "PC" },
                    platform = game.store.ifBlank { "PC" },
                    source = LibrarySourceType.IMPORTED,
                    coverUrl = game.coverUrl,
                    steamAppId = game.steamAppId.ifBlank { extractSteamAppId(game.coverUrl).orEmpty() },
                    genre = game.genre,
                    releaseDate = game.releaseDate,
                    description = game.description,
                    worthUsd = game.estimatedValueUsd,
                    salePrice = game.currentPriceUsd,
                    actionUrl = game.externalUrl,
                    addedEpoch = game.importedAtEpoch,
                    playtimeHours = game.playtimeHours,
                ),
            )
        }
    }

    wishlist.forEach { entry ->
        val key = normKey(entry.title)
        if (key.isBlank() || seenTitles.add(key)) {
            all.add(
                LibraryShowcaseItem(
                    id = "saved_${entry.gameId}",
                    title = entry.title,
                    storeName = entry.storeName.ifBlank { "PC" },
                    platform = entry.platform.ifBlank { "PC" },
                    source = LibrarySourceType.SAVED,
                    coverUrl = entry.thumbUrl,
                    steamAppId = extractSteamAppId(entry.thumbUrl).orEmpty(),
                    worthUsd = entry.normalPrice,
                    salePrice = entry.salePrice,
                    cheapestEver = entry.cheapestEver,
                    metacriticScore = entry.metacriticScore,
                    steamRatingPct = entry.steamRatingPct,
                    personalNote = entry.personalNote,
                    actionUrl = entry.dealUrl,
                    addedEpoch = entry.updatedAtEpoch,
                    rawWishlistEntry = entry,
                ),
            )
        }
    }

    val filtered = if (filter == null) all else all.filter { it.source == filter }

    return when (sortMode) {
        LibrarySortMode.RECENT -> filtered.sortedWith(
            compareByDescending<LibraryShowcaseItem> { it.addedEpoch }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
        LibrarySortMode.TITLE_ASC -> filtered.sortedBy { it.title.lowercase(Locale.ROOT) }
        LibrarySortMode.TOP_VALUE -> filtered.sortedWith(
            compareByDescending<LibraryShowcaseItem> { it.worthUsd }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
    }
}

fun buildShareableLibraryText(
    displayName: String,
    items: List<LibraryShowcaseItem>,
    totalSavedUsd: Double,
    region: RegionCurrency,
    importedValueUsd: Double = 0.0,
): String = buildString {
    val totalValue = totalSavedUsd + importedValueUsd
    appendLine("$displayName's omegame Library (${items.size} games)")
    if (totalValue > 0.0) {
        appendLine("Total Library Value: ${region.formatPrice(totalValue)}")
    }
    if (importedValueUsd > 0.0) {
        appendLine("Imported Games Value: ${region.formatPrice(importedValueUsd)}")
    }
    if (totalSavedUsd > 0.0) {
        appendLine("Claimed Free Value: ${region.formatPrice(totalSavedUsd)}")
    }
    appendLine()
    items.take(25).forEachIndexed { idx, item ->
        val valueSuffix = if (item.worthUsd > 0.0) " (${region.formatPrice(item.worthUsd)})" else ""
        appendLine("${idx + 1}. ${item.title} [${item.storeName} • ${item.source.label}]$valueSuffix")
    }
    if (items.size > 25) {
        appendLine("...and ${items.size - 25} more games")
    }
}

private fun inferStoreFromPlatforms(platforms: String): String {
    val lower = platforms.lowercase(Locale.ROOT)
    return when {
        "epic" in lower -> "Epic Games"
        "steam" in lower -> "Steam"
        "gog" in lower -> "GOG"
        "itch" in lower -> "Itch.io"
        "xbox" in lower -> "Xbox"
        "playstation" in lower || "ps4" in lower || "ps5" in lower -> "PlayStation"
        "switch" in lower || "nintendo" in lower -> "Nintendo"
        "android" in lower || "google play" in lower -> "Google Play"
        "ios" in lower -> "App Store"
        "amazon" in lower || "prime" in lower -> "Amazon Games"
        "ubisoft" in lower -> "Ubisoft"
        else -> platforms.substringBefore(",").trim().ifBlank { "PC" }
    }
}

@Composable
fun LibraryShowcaseHeader(
    profile: UserProfileDoc?,
    totalGames: Int,
    claimedCount: Int,
    importedCount: Int,
    totalSavedUsd: Double,
    region: RegionCurrency,
    onCopyAccountId: (String, String) -> Unit,
    onShareShelf: () -> Unit,
    modifier: Modifier = Modifier,
    importedValueUsd: Double = 0.0,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceLow = MaterialTheme.colorScheme.surface
    val displayName = profile?.displayName?.takeIf { it.isNotBlank() } ?: "Player"
    val initials = remember(displayName) {
        displayName.split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }
            .ifBlank { "P" }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.lg))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.14f),
                        surfaceHigh,
                        surfaceLow,
                    ),
                ),
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
            .padding(DsSpace.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(1.5.dp, primary.copy(alpha = 0.6f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                        color = primary,
                    )
                }
                Spacer(Modifier.width(DsSpace.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = profile?.equippedTitle?.takeIf { it.isNotBlank() } ?: "Collector"
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = primary,
                        maxLines = 1,
                    )
                    profile?.accountId?.takeIf { it.isNotBlank() }?.let { accId ->
                        val accNumLabel = profile.accountNumber?.let { " (#$it)" }.orEmpty()
                        Spacer(Modifier.height(2.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .minimumInteractiveComponentSize()
                                .clickable { onCopyAccountId(accId, accNumLabel) }
                                .padding(vertical = 2.dp)
                                .testTag("account_id_badge"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "ID: $accId$accNumLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy account ID",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onShareShelf,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(DsSize.touchTarget)
                    .testTag("vault_share_shelf_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = "Share library shelf",
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("Flex", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(Modifier.height(DsSpace.md))
        val combinedTotalUsd = totalSavedUsd + importedValueUsd
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            ShelfKpiTile(label = "Total Value", value = region.formatPrice(combinedTotalUsd), modifier = Modifier.weight(1.15f), emphasize = true)
            ShelfKpiTile(label = "Imported", value = region.formatPrice(importedValueUsd), modifier = Modifier.weight(1.05f))
            ShelfKpiTile(label = "Claimed", value = claimedCount.toString(), modifier = Modifier.weight(0.75f))
            ShelfKpiTile(label = "Games", value = totalGames.toString(), modifier = Modifier.weight(0.75f))
        }
        if (importedCount > 0 || totalSavedUsd > 0.0) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Claimed ${region.formatPrice(totalSavedUsd)} + $importedCount imported (${region.formatPrice(importedValueUsd)})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ShelfKpiTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    emphasize: Boolean = false,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(DsRadius.sm))
            .background(
                if (emphasize) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                },
            )
            .border(
                1.dp,
                if (emphasize) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                },
                RoundedCornerShape(DsRadius.sm),
            )
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = if (emphasize) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * Clean 2:3 vertical game poster tile — pure artwork on the cover with zero overlaid badges.
 */
@Composable
fun LibraryPosterTile(
    item: LibraryShowcaseItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val storeAccent = remember(item.storeName) { PlatformCatalog.storeColorForName(item.storeName) }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(DsRadius.md))
            .clickable(onClick = onClick)
            .testTag("library_poster_${item.id}"),
    ) {
        CleanGameCover(
            title = item.title,
            storeName = item.storeName,
            coverUrl = item.coverUrl,
            steamAppId = item.steamAppId,
            aspectRatio = 2f / 3f,
            cornerRadius = DsRadius.md,
            targetWidthPx = 420,
            targetHeightPx = 630,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(storeAccent),
            )
            Text(
                text = item.storeName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun LibraryListRow(
    item: LibraryShowcaseItem,
    region: RegionCurrency,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("library_row_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CleanGameCover(
            title = item.title,
            storeName = item.storeName,
            coverUrl = item.coverUrl,
            steamAppId = item.steamAppId,
            aspectRatio = null,
            cornerRadius = DsRadius.sm,
            targetWidthPx = 156,
            targetHeightPx = 234,
            compactFallback = true,
            modifier = Modifier
                .width(52.dp)
                .height(78.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StoreBadgePill(storeName = item.storeName)
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = item.source.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            val metaLine = listOf(item.genre, item.releaseDate).filter { it.isNotBlank() }.joinToString(" • ")
            if (metaLine.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = metaLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.worthUsd > 0.0) {
            Text(
                text = region.formatPrice(item.worthUsd),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
fun LibraryShowcaseDialog(
    item: LibraryShowcaseItem,
    region: RegionCurrency,
    onDismiss: () -> Unit,
    onOpenDealDetail: (() -> Unit)? = null,
    onEditNote: (() -> Unit)? = null,
    onSetAlert: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(DsRadius.lg))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
                .padding(DsSpace.lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DsSpace.md),
                verticalAlignment = Alignment.Top,
            ) {
                CleanGameCover(
                    title = item.title,
                    storeName = item.storeName,
                    coverUrl = item.coverUrl,
                    steamAppId = item.steamAppId,
                    aspectRatio = null,
                    cornerRadius = DsRadius.md,
                    targetWidthPx = 420,
                    targetHeightPx = 630,
                    modifier = Modifier
                        .width(126.dp)
                        .height(189.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(DsSpace.sm))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StoreBadgePill(storeName = item.storeName)
                    }
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = item.source.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    Spacer(Modifier.height(DsSpace.sm))
                    if (item.genre.isNotBlank()) {
                        Text(
                            text = item.genre,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (item.releaseDate.isNotBlank()) {
                        Text(
                            text = "Released ${item.releaseDate}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (item.metacriticScore > 0 || item.steamRatingPct > 0) {
                        Spacer(Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (item.metacriticScore > 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = "Metacritic",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = "${item.metacriticScore}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                }
                            }
                            if (item.steamRatingPct > 0) {
                                Text(
                                    text = "${item.steamRatingPct}% positive",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    if (item.playtimeHours > 0.0) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${String.format(Locale.US, "%.1f", item.playtimeHours)} hrs played",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (item.worthUsd > 0.0) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = if (item.source == LibrarySourceType.CLAIMED) {
                                "Saved ${region.formatPrice(item.worthUsd)}"
                            } else {
                                "Value ${region.formatPrice(item.worthUsd)}"
                            },
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(DsSpace.md))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (item.personalNote.isNotBlank()) {
                Spacer(Modifier.height(DsSpace.sm))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(DsRadius.sm),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Note: ${item.personalNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }

            Spacer(Modifier.height(DsSpace.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
            ) {
                if (onOpenDealDetail != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenDealDetail()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(DsSize.touchTarget),
                    ) {
                        Text("View Deal")
                    }
                } else if (item.actionUrl.startsWith("https://", ignoreCase = true)) {
                    Button(
                        onClick = { openExternalUrl(context, item.actionUrl) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(DsSize.touchTarget),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Open Store")
                    }
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(DsSize.touchTarget),
                ) {
                    Text("Close")
                }
            }

            if (onEditNote != null || onSetAlert != null || onRemove != null) {
                Spacer(Modifier.height(DsSpace.xs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onEditNote != null) {
                        TextButton(
                            onClick = {
                                onDismiss()
                                onEditNote()
                            },
                            modifier = Modifier.height(DsSize.touchTarget),
                        ) {
                            Icon(Icons.Outlined.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Note")
                        }
                    }
                    if (onSetAlert != null) {
                        TextButton(
                            onClick = {
                                onDismiss()
                                onSetAlert()
                            },
                            modifier = Modifier.height(DsSize.touchTarget),
                        ) {
                            Icon(Icons.Rounded.AddAlert, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Alert")
                        }
                    }
                    if (onRemove != null) {
                        TextButton(
                            onClick = {
                                onDismiss()
                                onRemove()
                            },
                            modifier = Modifier.height(DsSize.touchTarget),
                        ) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Remove", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
