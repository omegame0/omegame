package com.example.data.model

import com.example.core.StoreCategory
import com.example.core.SubscriptionTag

enum class DropCategory(val id: String, val label: String) {
    FREE_GAME("free_game", "Free Game"),
    GIVEAWAY("giveaway", "Giveaway");

    companion object {
        fun fromId(raw: String?): DropCategory =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GIVEAWAY
    }
}

enum class DropPlatformGroup(val id: String, val label: String) {
    PC("pc", "PC"),
    MOBILE("mobile", "Mobile"),
    CONSOLE("console", "Console");

    companion object {
        private fun wordRegex(vararg tokens: String): List<Regex> =
            tokens.map { Regex("\\b${Regex.escape(it)}\\b", RegexOption.IGNORE_CASE) }

        private val pcPatterns = wordRegex(
            "pc", "windows", "steam", "epic", "gog", "itch", "itch.io", "ubisoft",
            "ea", "ea app", "origin", "battle.net", "battlenet", "amazon", "prime",
            "legacy", "browser", "web", "mac", "macos", "linux", "drm-free",
        )
        private val mobilePatterns = wordRegex(
            "android", "ios", "mobile", "iphone", "ipad", "google play", "app store",
        )
        private val consolePatterns = wordRegex(
            "playstation", "ps4", "ps5", "xbox", "switch", "nintendo", "console",
        )

        fun groupsFor(platformsRaw: String): Set<DropPlatformGroup> {
            val result = linkedSetOf<DropPlatformGroup>()
            if (pcPatterns.any { it.containsMatchIn(platformsRaw) }) result.add(PC)
            if (mobilePatterns.any { it.containsMatchIn(platformsRaw) }) result.add(MOBILE)
            if (consolePatterns.any { it.containsMatchIn(platformsRaw) }) result.add(CONSOLE)
            if (result.isEmpty()) result.add(PC)
            return result
        }

        fun matches(platformsRaw: String, group: DropPlatformGroup): Boolean =
            group in groupsFor(platformsRaw)
    }
}

enum class DropSortOption(val id: String, val label: String) {
    LINKED_FIRST("linked_first", "Best Match"),
    ENDING_SOON("ending_soon", "Ending Soon"),
    HIGHEST_VALUE("highest_value", "Top Value"),
    MOST_POPULAR("most_popular", "Popular");

    companion object {
        fun fromId(raw: String?): DropSortOption =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: LINKED_FIRST
    }
}

data class GiveawayItem(
    val giveawayId: String,
    val title: String,
    val worthLabel: String,
    val worthUsd: Double,
    val thumbnail: String,
    val image: String,
    val description: String,
    val instructions: String,
    val openGiveawayUrl: String,
    val type: String,
    val platforms: String,
    val endDate: String,
    val usersCount: Int,
    val status: String,
    val sourceName: String = "Store",
    val dropCategory: DropCategory = DropCategory.GIVEAWAY,
) {
    val isPermanentFree: Boolean
        get() = endDate.equals("Always Free", ignoreCase = true)
}

data class FreeToPlayGame(
    val id: Long,
    val title: String,
    val thumbnail: String,
    val shortDescription: String,
    val gameUrl: String,
    val genre: String,
    val platform: String,
    val publisher: String,
    val developer: String,
    val releaseDate: String,
    val profileUrl: String,
) {
    fun toGiveawayItem(): GiveawayItem = GiveawayItem(
        giveawayId = "f2g_$id",
        title = title,
        worthLabel = "Free",
        worthUsd = 0.0,
        thumbnail = thumbnail,
        image = thumbnail,
        description = shortDescription,
        instructions = "Genre: $genre • Released $releaseDate • $publisher",
        openGiveawayUrl = gameUrl.ifBlank { profileUrl.ifBlank { "https://store.steampowered.com/" } },
        type = "Game",
        platforms = platform.ifBlank { "PC" },
        endDate = "Always Free",
        usersCount = 150,
        status = "Active",
        sourceName = "Store",
        dropCategory = DropCategory.FREE_GAME,
    )
}

data class AssetOffer(
    val id: String,
    val provider: String, // fab | unity | polyhaven | ambientcg | kenney
    val title: String,
    val imageUrl: String = "",
    val claimUrl: String,
    val description: String = "",
    val license: String = "",
    val attribution: String = "",
    val endsAtEpochMs: Long = 0L,
    val isAlwaysFree: Boolean = false,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        !isAlwaysFree && endsAtEpochMs > 0L && endsAtEpochMs <= nowMs
}

data class StoreDealOffer(
    val dealId: String,
    val storeName: String,
    val salePrice: Double,
    val normalPrice: Double,
    val savingsPct: Double,
    val getUrl: String,
)

data class MergedGameDeal(
    val gameId: String,
    val steamAppId: String,
    val title: String,
    val thumbUrl: String,
    val lowestPrice: Double,
    val offers: List<StoreDealOffer>,
)

data class AppNotification(
    val id: String,
    val title: String,
    val body: String,
    val category: String,
    val sourceName: String,
    val actionUrl: String?,
    val isRead: Boolean,
    val createdAtEpoch: Long,
)

data class DealItem(
    val gameId: String,
    val dealId: String,
    val storeId: String,
    val storeName: String,
    val title: String,
    val salePrice: Double,
    val normalPrice: Double,
    val savingsPct: Double,
    val dealRating: Double,
    val metacriticScore: Int,
    val steamRatingPct: Int,
    val steamRatingText: String,
    val steamRatingCount: Int,
    val steamAppId: String,
    val thumbUrl: String,
    val dealUrl: String,
    val releaseDateEpoch: Long,
    val cheapestEver: Double = salePrice,
)

data class StoreOffer(
    val storeId: String,
    val storeName: String,
    val category: StoreCategory,
    val priceUsd: Double,
    val retailPriceUsd: Double,
    val savingsPct: Double,
    val dealUrl: String,
    val isBestOffer: Boolean,
    val keyLauncherLabel: String? = null,
    val storeNote: String? = null,
)

data class PricePoint(
    val label: String,
    val priceUsd: Double,
    val isLowest: Boolean = false,
)

data class GameDetailBundle(
    val deal: DealItem,
    val cheapestEverUsd: Double,
    val cheapestEverDateEpoch: Long?,
    val directOffers: List<StoreOffer>,
    val resellerOffers: List<StoreOffer>,
    val subscriptionTags: List<SubscriptionTag>,
    val priceHistory: List<PricePoint>,
    val averageDiscountPct: Int,
    val unifiedScore: Int,
    val openCriticEstimate: Int,
    val isLiveLookup: Boolean,
)

data class AiSentimentResult(
    val pros: List<String>,
    val cons: List<String>,
    val recentSentiment: String,
    val verdict: String,
    val sentimentScore: Int,
)

data class WishlistEntry(
    val gameId: String,
    val title: String,
    val storeName: String,
    val platform: String,
    val salePrice: Double,
    val normalPrice: Double,
    val cheapestEver: Double,
    val savingsPct: Double,
    val metacriticScore: Int,
    val steamRatingPct: Int,
    val thumbUrl: String,
    val dealUrl: String,
    val personalNote: String,
    val updatedAtEpoch: Long,
)

data class ImportedLibraryGame(
    val matchKey: String,
    val title: String,
    val store: String,
    val coverUrl: String,
    val genre: String,
    val description: String,
    val releaseDate: String,
    val matchSource: String,
    val externalUrl: String,
    val isMatched: Boolean,
    val importedAtEpoch: Long,
    val estimatedValueUsd: Double = 0.0,
    val currentPriceUsd: Double = 0.0,
    val steamAppId: String = "",
    val playtimeHours: Double = 0.0,
)

data class LibraryImportSummary(
    val totalRows: Int,
    val importedCount: Int,
    val matchedCount: Int,
    val unmatchedCount: Int,
    val skippedDuplicates: Int,
    val addedValueUsd: Double = 0.0,
)

data class LibraryValuation(
    val totalValueUsd: Double = 0.0,
    val claimedValueUsd: Double = 0.0,
    val importedValueUsd: Double = 0.0,
    val importedCurrentValueUsd: Double = 0.0,
    val pricedImportedCount: Int = 0,
    val totalImportedCount: Int = 0,
    val steamSyncedCount: Int = 0,
    val totalPlaytimeHours: Double = 0.0,
)

data class GameStore(
    val id: String,
    val name: String,
    val shortName: String,
    val category: StoreCategory,
    val colorArgb: Long,
    val cheapSharkId: String? = null,
    val note: String? = null,
    val searchUrlTemplate: String? = null,
    val signInUrl: String? = null,
    val freeGamesUrl: String? = null,
    val platformKeywords: List<String> = emptyList(),
    val iconUrl: String? = null,
    val linkedStoreId: String? = null,
    val isLinkable: Boolean = false,
    val isActive: Boolean = true,
    val source: String = "seed",
    val syncedAtEpoch: Long = 0L,
) {
    val isLivePriceSupported: Boolean
        get() = !cheapSharkId.isNullOrBlank()
}

