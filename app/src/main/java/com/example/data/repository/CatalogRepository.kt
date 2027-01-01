package com.example.data.repository

import android.util.Log
import androidx.compose.ui.graphics.toArgb
import com.example.core.LinkedStoreCatalog
import com.example.core.OmegameBackendConfig
import com.example.core.PlatformCatalog
import com.example.core.StoreCategory
import com.example.data.local.CachedDealEntity
import com.example.data.local.CachedFreeToPlayEntity
import com.example.data.local.CachedGameStoreEntity
import com.example.data.local.CachedGiveawayEntity
import com.example.data.local.CachedNotificationEntity
import com.example.data.local.CachedPriceSnapshotEntity
import com.example.data.local.OmegameDao
import com.example.data.model.AppNotification
import com.example.data.model.AssetOffer
import com.example.data.model.DealItem
import com.example.data.model.DropCategory
import com.example.data.model.FreeToPlayGame
import com.example.data.model.GameDetailBundle
import com.example.data.model.GameStore
import com.example.data.model.GiveawayItem
import com.example.data.model.MergedGameDeal
import com.example.data.model.PricePoint
import com.example.data.model.StoreDealOffer
import com.example.data.model.StoreOffer
import com.example.data.remote.EpicElementDto
import com.example.data.remote.EpicGamesApi
import com.example.data.remote.GogCatalogApi
import com.example.data.remote.GogProductDto
import com.example.data.remote.NetworkModule
import com.example.data.remote.SteamFeaturedItemDto
import com.example.data.remote.SteamSearchItemDto
import com.example.data.remote.SteamStorefrontApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "CatalogRepo"

data class ManualGameCandidate(
    val title: String,
    val store: String,
    val coverUrl: String,
    val externalUrl: String,
    val retailPriceUsd: Double,
    val salePriceUsd: Double,
    val steamAppId: String = "",
    val sourceLabel: String = "Store Catalog",
)

data class AssetsCatalogResult(
    val limitedTime: List<AssetOffer> = emptyList(),
    val alwaysFree: List<AssetOffer> = emptyList(),
    val polyHavenAttribution: String = "Powered by Poly Haven (CC0)",
)

class CatalogRepository(
    private val dao: OmegameDao,
    private val epicGamesApi: EpicGamesApi? = null,
    private val steamStorefrontApi: SteamStorefrontApi? = null,
    private val gogCatalogApi: GogCatalogApi? = null,
) {
    val cachedGiveawaysFlow: Flow<List<GiveawayItem>> = dao.observeGiveaways().map { list ->
        list.filterNot { isRemovedAggregator(it.sourceName, it.openGiveawayUrl) }
            .map { it.toDomain() }
    }

    val cachedDealsFlow: Flow<List<DealItem>> = dao.observeDeals().map { list ->
        list.filterNot { isAlwaysFreeDeal(it.salePrice, it.normalPrice) }
            .map { it.toDomain() }
    }

    val notificationsFlow: Flow<List<AppNotification>> = dao.observeNotifications().map { list ->
        list.map { it.toDomain() }
    }

    val cachedFreeToPlayFlow: Flow<List<FreeToPlayGame>> = dao.observeFreeToPlayGames().map { list ->
        list.map { it.toDomain() }
    }

    val cachedGameStoresFlow: Flow<List<GameStore>> = dao.observeGameStores().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun purgeLegacyCacheData(nowMs: Long = System.currentTimeMillis()): Int = withContext(Dispatchers.IO) {
        val snapshotCutoff = nowMs - 90L * 24L * 60L * 60L * 1000L
        runCatching {
            val removed = dao.purgeLegacyGiveaways() +
                dao.purgeLegacyDeals() +
                dao.purgeLegacyFreeToPlayGames() +
                dao.purgeLegacyNotifications() +
                dao.purgeLegacyGameStores() +
                dao.purgeOldPriceSnapshots(snapshotCutoff)
            if (removed > 0) {
                Log.i(TAG, "Purged $removed legacy cache rows from local DB.")
            }
            removed
        }.onFailure { err ->
            if (err is CancellationException) throw err
            Log.w(TAG, "Legacy cache purge skipped: ${err.message}")
        }.getOrDefault(0)
    }

    suspend fun seedGameStoresIfEmpty(): List<GameStore> = withContext(Dispatchers.IO) {
        val existing = dao.getGameStoresOnce()
        val seed = buildSeedGameStores(now = System.currentTimeMillis())
        if (existing.isEmpty()) {
            dao.upsertGameStores(seed)
            return@withContext seed.map { it.toDomain() }
        }
        val existingIds = existing.mapTo(mutableSetOf()) { it.id }
        val missing = seed.filterNot { it.id in existingIds }
        if (missing.isNotEmpty()) {
            dao.upsertGameStores(missing)
            return@withContext (existing + missing).map { it.toDomain() }
        }
        existing.map { it.toDomain() }
    }

    suspend fun refreshGameStores(): Result<List<GameStore>> = withContext(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            val seed = buildSeedGameStores(now = now)
            // Keep store directory sourced purely from official local catalog (no third-party icon/aggregator calls).
            val cleanedSeed = seed.map { it.copy(iconUrl = null, source = "official", syncedAtEpoch = now) }
            dao.upsertGameStores(cleanedSeed)
            Result.success(cleanedSeed.map { it.toDomain() })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed to refresh official stores directory: ${e.message}")
            val cached = dao.getGameStoresOnce()
            if (cached.isNotEmpty()) {
                Result.success(cached.map { it.toDomain() })
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun refreshFreeToPlay(sortBy: String = "release-date"): Result<List<FreeToPlayGame>> {
        return withContext(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val collected = mutableListOf<CachedFreeToPlayEntity>()
                supervisorScope {
                    val itchDeferred = async { runCatching { fetchItchRssDirect() } }
                    val gogDeferred = async {
                        runCatching {
                            gogCatalogApi?.getCatalog(
                                limit = 24,
                                price = "free",
                                order = "desc:trending",
                            )?.products.orEmpty()
                        }
                    }
                    val steamDeferred = async {
                        runCatching { steamStorefrontApi?.getFeaturedCategories() }
                    }

                    itchDeferred.await().onSuccess { items ->
                        items.forEachIndexed { idx, it ->
                            collected.add(
                                CachedFreeToPlayEntity(
                                    id = positiveHashId(sanitizeDocId("itch_${it.giveawayId}_$idx"), idx + 1),
                                    title = it.title,
                                    thumbnail = it.thumbnail.ifBlank { it.image },
                                    shortDescription = it.description.ifBlank { "Free indie game available on itch.io." },
                                    gameUrl = it.openGiveawayUrl,
                                    genre = "Indie",
                                    platform = "PC (itch.io)",
                                    publisher = "itch.io",
                                    developer = "Independent",
                                    releaseDate = "Available Now",
                                    profileUrl = it.openGiveawayUrl,
                                    fetchedAt = now,
                                ),
                            )
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "itch.io free feed unavailable: ${err.message}")
                    }

                    gogDeferred.await().onSuccess { products ->
                        products.forEach { prod ->
                            val finalAmt = prod.price?.finalMoney?.amount?.toDoubleOrNull() ?: 0.0
                            if (finalAmt <= 0.01 && prod.title.isNotBlank()) {
                                val gogId = prod.id.toLongOrNull()?.takeIf { it > 0L }
                                    ?: positiveHashId(prod.title, 1)
                                val (link, thumb) = resolveGogMedia(prod)
                                val genre = prod.genres.firstOrNull()?.name?.takeIf { it.isNotBlank() } ?: "PC"
                                collected.add(
                                    CachedFreeToPlayEntity(
                                        id = gogId,
                                        title = prod.title,
                                        thumbnail = thumb,
                                        shortDescription = "DRM-free game available at no cost on GOG.",
                                        gameUrl = link,
                                        genre = genre,
                                        platform = "PC (GOG)",
                                        publisher = "GOG",
                                        developer = "GOG Partner",
                                        releaseDate = prod.releaseDate?.take(10) ?: "Available Now",
                                        profileUrl = link,
                                        fetchedAt = now,
                                    ),
                                )
                            }
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "GOG free catalog unavailable: ${err.message}")
                    }

                    steamDeferred.await().onSuccess { featured ->
                        val buckets = listOfNotNull(
                            featured?.specials?.items,
                            featured?.topSellers?.items,
                            featured?.newReleases?.items,
                        ).flatten()
                        buckets.filter { it.id > 0L && (it.finalPrice ?: -1L) == 0L }.forEach { item ->
                            val cover = item.headerImage?.takeIf { it.startsWith("https://") }
                                ?: item.largeCapsuleImage?.takeIf { it.startsWith("https://") }
                                ?: "https://cdn.cloudflare.steamstatic.com/steam/apps/${item.id}/header.jpg"
                            collected.add(
                                CachedFreeToPlayEntity(
                                    id = if (item.id > 0L) {
                                        item.id
                                    } else {
                                        (item.id.toString().hashCode() and 0x7FFFFFFF).coerceAtLeast(1).toLong()
                                    },
                                    title = item.name.ifBlank { "Steam Free Game" },
                                    thumbnail = cover,
                                    shortDescription = if ((item.originalPrice ?: 0L) > 0L) {
                                        "100% off limited-time promotion on Steam."
                                    } else {
                                        "Free-to-play title on Steam."
                                    },
                                    gameUrl = "https://store.steampowered.com/app/${item.id}/",
                                    genre = "Free to Play",
                                    platform = "PC (Steam)",
                                    publisher = "Steam",
                                    developer = "Steam",
                                    releaseDate = "Available Now",
                                    profileUrl = "https://store.steampowered.com/app/${item.id}/",
                                    fetchedAt = now,
                                ),
                            )
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Steam free featured unavailable: ${err.message}")
                    }
                }

                val deduped = collected.distinctBy { normalizeTitleKey(it.title).ifBlank { it.id.toString() } }
                if (deduped.isNotEmpty()) {
                    dao.clearFreeToPlayGames()
                    dao.upsertFreeToPlayGames(deduped)
                    Result.success(deduped.map { it.toDomain() })
                } else {
                    val cached = dao.getFreeToPlayGamesOnce().map { it.toDomain() }
                    Result.success(cached)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed to refresh free-to-play catalog: ${e.message}")
                val cached = dao.getFreeToPlayGamesOnce().map { it.toDomain() }
                if (cached.isNotEmpty()) Result.success(cached) else Result.failure(e)
            }
        }
    }

    suspend fun insertNotificationIfNew(notification: AppNotification): Boolean = withContext(Dispatchers.IO) {
        val insertedId = dao.insertNotificationIfNew(
            CachedNotificationEntity(
                id = notification.id,
                title = notification.title.take(120),
                body = notification.body.take(400),
                category = notification.category,
                sourceName = notification.sourceName.take(40),
                actionUrl = notification.actionUrl?.takeIf {
                    it.startsWith("https://", ignoreCase = true)
                },
                isRead = notification.isRead,
                createdAtEpoch = notification.createdAtEpoch,
            ),
        )
        insertedId != -1L
    }

    suspend fun markNotificationRead(id: String) = withContext(Dispatchers.IO) {
        dao.markNotificationRead(id)
    }

    suspend fun markAllNotificationsRead() = withContext(Dispatchers.IO) {
        dao.markAllNotificationsRead()
    }

    suspend fun clearNotifications() = withContext(Dispatchers.IO) {
        dao.clearNotifications()
    }

    suspend fun refreshGiveaways(platform: String? = null, type: String? = null): Result<List<GiveawayItem>> {
        return withContext(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val collected = mutableListOf<CachedGiveawayEntity>()
                var anySourceSucceeded = false
                var lastError: Exception? = null

                supervisorScope {
                    val serverFreeDeferred = async {
                        runCatching { fetchFreeGamesFromServerProxy(now) }
                    }

                    val epicDeferred = async {
                        if (epicGamesApi == null || (platform != null && platform != "all" && platform !in setOf("pc", "epic"))) {
                            null
                        } else {
                            runCatching { epicGamesApi.getFreePromotions() }
                        }
                    }

                    val steamFreeDeferred = async {
                        if (steamStorefrontApi == null || (platform != null && platform != "all" && platform !in setOf("pc", "steam"))) {
                            null
                        } else {
                            runCatching { steamStorefrontApi.getFeaturedCategories() }
                        }
                    }

                    val itchDeferred = async {
                        if (platform != null && platform != "all" && platform !in setOf("pc", "itch")) {
                            null
                        } else {
                            runCatching { fetchItchRssDirect(now) }
                        }
                    }

                    val gogDeferred = async {
                        if (gogCatalogApi == null || (platform != null && platform != "all" && platform !in setOf("pc", "gog"))) {
                            null
                        } else {
                            runCatching {
                                gogCatalogApi.getCatalog(
                                    limit = 16,
                                    price = "free",
                                    order = "desc:trending",
                                )
                            }
                        }
                    }

                    serverFreeDeferred.await().onSuccess { items ->
                        if (items.isNotEmpty()) {
                            anySourceSucceeded = true
                            collected.addAll(items)
                        }
                    }.onFailure { err ->
                        if (err is CancellationException) throw err
                        lastError = err as? Exception
                        Log.w(TAG, "Server free-games feed unavailable: ${err.message}")
                    }

                    epicDeferred.await()?.onSuccess { response ->
                        val elements = response.data?.catalog?.searchStore?.elements.orEmpty()
                        var epicAdded = 0
                        elements.forEachIndexed { idx, el ->
                            mapEpicFreeElement(el, now, idx)?.let {
                                collected.add(it)
                                epicAdded++
                            }
                        }
                        if (epicAdded > 0) anySourceSucceeded = true
                    }?.onFailure { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Epic Games source unavailable: ${err.message}")
                    }

                    steamFreeDeferred.await()?.onSuccess { featured ->
                        val allItems = listOfNotNull(
                            featured.specials?.items,
                            featured.newReleases?.items,
                            featured.topSellers?.items,
                        ).flatten()
                        var steamAdded = 0
                        allItems.forEach { item ->
                            val finalCents = item.finalPrice ?: -1L
                            val originalCents = item.originalPrice ?: 0L
                            if (item.id > 0L && finalCents == 0L && originalCents > 0L) {
                                val worthUsd = (originalCents / 100.0).coerceAtLeast(0.0)
                                val worthLabel = "$${String.format(Locale.US, "%.2f", worthUsd)}"
                                val category = classifyDrop(sourceName = "Steam", rawType = "Game", title = item.name)
                                val cover = "https://cdn.cloudflare.steamstatic.com/steam/apps/${item.id}/header.jpg"
                                collected.add(
                                    CachedGiveawayEntity(
                                        giveawayId = "steamfree_${item.id}",
                                        title = item.name.ifBlank { "Free Steam Game" },
                                        worth = worthLabel,
                                        worthUsd = worthUsd,
                                        thumbnail = item.largeCapsuleImage?.ifBlank { cover } ?: cover,
                                        image = item.headerImage?.ifBlank { cover } ?: cover,
                                        description = "100% off limited-time promotion directly on Steam.",
                                        instructions = "Open the official Steam store page and claim while free.",
                                        openGiveawayUrl = "https://store.steampowered.com/app/${item.id}/",
                                        type = "Game",
                                        platforms = "PC, Steam",
                                        endDate = "Limited Time",
                                        usersCount = 1000,
                                        status = "Active",
                                        fetchedAt = now,
                                        sourceName = "Steam",
                                        dropCategory = category.id,
                                    ),
                                )
                                steamAdded++
                            }
                        }
                        if (steamAdded > 0) anySourceSucceeded = true
                    }?.onFailure { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "Steam featured free check unavailable: ${err.message}")
                    }

                    itchDeferred.await()?.onSuccess { items ->
                        if (items.isNotEmpty()) {
                            anySourceSucceeded = true
                            collected.addAll(items)
                        }
                    }?.onFailure { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "itch.io RSS unavailable: ${err.message}")
                    }

                    gogDeferred.await()?.onSuccess { response ->
                        var gogAdded = 0
                        response.products.forEach { prod ->
                            val finalAmt = prod.price?.finalMoney?.amount?.toDoubleOrNull() ?: 0.0
                            val baseAmt = prod.price?.baseMoney?.amount?.toDoubleOrNull() ?: 0.0
                            if (finalAmt <= 0.01 && prod.title.isNotBlank()) {
                                val worthLabel = if (baseAmt > 0.0) {
                                    "$${String.format(Locale.US, "%.2f", baseAmt)}"
                                } else {
                                    "FREE"
                                }
                                val (link, thumb) = resolveGogMedia(prod)
                                collected.add(
                                    CachedGiveawayEntity(
                                        giveawayId = sanitizeDocId("gogfree_${prod.id.ifBlank { prod.slug.orEmpty() }}"),
                                        title = prod.title,
                                        worth = worthLabel,
                                        worthUsd = baseAmt.coerceAtLeast(0.0),
                                        thumbnail = thumb,
                                        image = thumb,
                                        description = if (baseAmt > 0.0) {
                                            "100% off limited-time giveaway on GOG."
                                        } else {
                                            "Free DRM-free game on GOG."
                                        },
                                        instructions = "Claim DRM-free directly on GOG.",
                                        openGiveawayUrl = link,
                                        type = "Game",
                                        platforms = "PC, GOG",
                                        endDate = if (baseAmt > 0.0) "Limited Time" else "Always Free",
                                        usersCount = 2000,
                                        status = "Active",
                                        fetchedAt = now,
                                        sourceName = "GOG",
                                        dropCategory = DropCategory.FREE_GAME.id,
                                    ),
                                )
                                gogAdded++
                            }
                        }
                        if (gogAdded > 0) anySourceSucceeded = true
                    }?.onFailure { err ->
                        if (err is CancellationException) throw err
                        Log.w(TAG, "GOG free catalog check unavailable: ${err.message}")
                    }
                }

                val deduped = deduplicateGiveaways(collected)
                if (deduped.isNotEmpty()) {
                    if (platform == null && type == null) {
                        dao.clearGiveaways()
                    }
                    dao.upsertGiveaways(deduped)
                    return@withContext Result.success(deduped.map { it.toDomain() })
                }

                if (!anySourceSucceeded) {
                    val cached = dao.observeGiveaways().first()
                        .filterNot { isRemovedAggregator(it.sourceName, it.openGiveawayUrl) }
                        .map { it.toDomain() }
                    if (cached.isNotEmpty()) return@withContext Result.success(cached)
                    return@withContext Result.failure(lastError ?: IllegalStateException("All free game sources are temporarily unreachable."))
                }

                Result.success(
                    dao.observeGiveaways().first()
                        .filterNot { isRemovedAggregator(it.sourceName, it.openGiveawayUrl) }
                        .map { it.toDomain() },
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to refresh free game offers", e)
                Result.failure(e)
            }
        }
    }

    private fun fetchItchRssDirect(now: Long = System.currentTimeMillis()): List<CachedGiveawayEntity> {
        val req = Request.Builder()
            .url("https://itch.io/games/price-free.xml")
            .header("Accept", "application/rss+xml, application/xml, text/xml")
            .get()
            .build()
        return NetworkModule.httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val xml = resp.body?.string().orEmpty()
            val items = Regex("<item>([\\s\\S]*?)</item>", RegexOption.IGNORE_CASE).findAll(xml).take(20)
            buildList {
                items.forEachIndexed { idx, match ->
                    val block = match.groupValues[1]
                    val title = decodeXmlText(Regex("<title>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1))
                    val link = Regex("<link>([\\s\\S]*?)</link>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)?.trim().orEmpty()
                    val rawDesc = Regex("<description>([\\s\\S]*?)</description>", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1).orEmpty()
                    val imgUrl = Regex("<img[^>]+src=[\"'](https://[^\"']+)[\"']", RegexOption.IGNORE_CASE).find(rawDesc)?.groupValues?.get(1)
                        ?: Regex("<media:content[^>]+url=[\"'](https://[^\"']+)[\"']", RegexOption.IGNORE_CASE).find(block)?.groupValues?.get(1)
                        ?: ""
                    val plainDesc = decodeXmlText(rawDesc).take(220)
                    if (title.isNotBlank() && link.startsWith("https://")) {
                        val idSuffix = sanitizeDocId(normalizeTitleKey(title).ifBlank { "item_$idx" }).take(28)
                        add(
                            CachedGiveawayEntity(
                                giveawayId = "itch_$idSuffix",
                                title = title,
                                worth = "FREE",
                                worthUsd = 0.0,
                                thumbnail = imgUrl,
                                image = imgUrl,
                                description = plainDesc.ifBlank { "Free indie game available on itch.io." },
                                instructions = "Open the official itch.io page to download or play in browser.",
                                openGiveawayUrl = link,
                                type = "Game",
                                platforms = "PC, itch.io",
                                endDate = "Always Free",
                                usersCount = 800,
                                status = "Active",
                                fetchedAt = now,
                                sourceName = "itch.io",
                                dropCategory = DropCategory.FREE_GAME.id,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun decodeXmlText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("<!\\[CDATA\\[([\\s\\S]*?)]]>"), "$1")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun mapEpicFreeElement(el: EpicElementDto, now: Long, fallbackIdx: Int): CachedGiveawayEntity? {
        val activeOffer = el.promotions?.promotionalOffers
            ?.flatMap { it.promotionalOffers }
            ?.firstOrNull { offer -> offer.discountSetting?.discountPercentage == 0 }
        val upcomingOffer = if (activeOffer == null) {
            el.promotions?.upcomingPromotionalOffers
                ?.flatMap { it.promotionalOffers }
                ?.firstOrNull { offer -> offer.discountSetting?.discountPercentage == 0 }
        } else {
            null
        }
        val origCents = el.price?.totalPrice?.originalPrice ?: 0L
        val discCents = el.price?.totalPrice?.discountPrice ?: origCents
        val isFreeNowFallback = activeOffer == null && upcomingOffer == null && origCents > 0L && discCents == 0L
        if (activeOffer == null && upcomingOffer == null && !isFreeNowFallback) return null

        val worthUsd = (origCents / 100.0).coerceAtLeast(0.0)
        val worthLabel = el.price?.totalPrice?.fmtPrice?.originalPrice?.takeIf { it.isNotBlank() && it != "0" }
            ?: if (worthUsd > 0.0) "$${String.format(Locale.US, "%.2f", worthUsd)}" else "Free"

        val imageUrl = el.keyImages.firstOrNull { it.type in setOf("OfferImageWide", "DieselStoreFrontWide", "Thumbnail") }?.url
            ?: el.keyImages.firstOrNull()?.url.orEmpty()
        val slug = el.catalogNs?.mappings?.firstOrNull()?.pageSlug
            ?: el.productSlug?.takeIf { it.isNotBlank() && it != "[]" }
            ?: el.urlSlug?.takeIf { it.isNotBlank() }
        val url = if (!slug.isNullOrBlank()) {
            "https://store.epicgames.com/en-US/p/$slug"
        } else {
            "https://store.epicgames.com/en-US/free-games"
        }
        val isUpcoming = activeOffer == null && upcomingOffer != null
        val endDateFormatted = when {
            activeOffer != null -> activeOffer.endDate?.take(19)?.replace('T', ' ') ?: "Limited Time"
            upcomingOffer != null -> upcomingOffer.endDate?.take(19)?.replace('T', ' ') ?: "Upcoming"
            else -> "Limited Time"
        }
        val isAddon = el.offerType?.contains("ADD_ON", ignoreCase = true) == true ||
            el.offerType?.contains("DLC", ignoreCase = true) == true
        val rawType = if (isAddon) "DLC" else "Game"
        val category = classifyDrop(sourceName = "Epic Games", rawType = rawType, title = el.title)
        val descPrefix = if (isUpcoming) {
            val starts = upcomingOffer?.startDate?.take(10)
            if (!starts.isNullOrBlank()) "Upcoming free game (starts $starts). " else "Upcoming free game event. "
        } else {
            ""
        }

        return CachedGiveawayEntity(
            giveawayId = "epic_${el.id.ifBlank { fallbackIdx.toString() }}",
            title = if (isUpcoming) "${el.title.ifBlank { "Epic Free Game" }} (Upcoming)" else el.title.ifBlank { "Epic Free Game" },
            worth = worthLabel,
            worthUsd = worthUsd,
            thumbnail = imageUrl,
            image = imageUrl,
            description = descPrefix + el.description.orEmpty(),
            instructions = if (isUpcoming) {
                "Coming soon on the Epic Games Store. Check back on the start date to claim free."
            } else {
                "Claim free directly on the Epic Games Store before the weekly rotation ends."
            },
            openGiveawayUrl = url,
            type = rawType,
            platforms = "PC, Epic Games Store",
            endDate = endDateFormatted,
            usersCount = if (isUpcoming) 3500 else 5000,
            status = if (isUpcoming) "Upcoming" else "Active",
            fetchedAt = now,
            sourceName = "Epic Games",
            dropCategory = category.id,
        )
    }

    /**
     * Searches PC deals via our server-cached proxy (merged per game, cheapest store first,
     * with lowest price ever and exact redirect URLs). Falls back to official Steam/GOG APIs
     * only if the server proxy is temporarily unavailable.
     */
    suspend fun searchDeals(
        query: String? = null,
        storeId: String? = null,
        sortBy: String = "Deal Rating",
        upperPrice: Int? = null,
        pageSize: Int = 35,
    ): Result<List<DealItem>> {
        return withContext(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val cleanQuery = query?.trim().orEmpty()
                val cleanStoreId = storeId?.trim()?.takeIf { it.isNotBlank() }

                val collected = mutableListOf<CachedDealEntity>()
                var anySucceeded = false
                var lastErr: Exception? = null

                val proxyDeals = runCatching {
                    fetchDealsFromServerProxy(
                        query = cleanQuery,
                        storeId = cleanStoreId,
                        sortBy = sortBy,
                        upperPrice = upperPrice,
                        now = now,
                    )
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    lastErr = err as? Exception
                    Log.w(TAG, "Server deals proxy failed: ${err.message}")
                }.getOrDefault(emptyList())

                if (proxyDeals.isNotEmpty()) {
                    anySucceeded = true
                    collected.addAll(proxyDeals)
                } else {
                    // Fallback to direct official Steam & GOG storefront catalogs if server is unreachable
                    supervisorScope {
                        val includeSteam = steamStorefrontApi != null && (cleanStoreId == null || cleanStoreId == "1")
                        val steamDeferred = async {
                            if (!includeSteam) null else runCatching {
                                if (cleanQuery.isNotBlank()) {
                                    steamStorefrontApi!!.searchGames(term = cleanQuery)
                                        .items.mapNotNull { mapSteamSearchItemToEntity(it, now) }
                                } else {
                                    val featured = steamStorefrontApi!!.getFeaturedCategories()
                                    (featured.specials?.items.orEmpty() +
                                        featured.topSellers?.items.orEmpty() +
                                        featured.newReleases?.items.orEmpty())
                                        .distinctBy { it.id }
                                        .mapNotNull { mapSteamFeaturedItemToEntity(it, now) }
                                }
                            }
                        }

                        val includeGog = gogCatalogApi != null && (cleanStoreId == null || cleanStoreId == "7")
                        val gogDeferred = async {
                            if (!includeGog) null else runCatching {
                                gogCatalogApi!!.getCatalog(
                                    limit = if (cleanQuery.isNotBlank()) 16 else 24,
                                    query = if (cleanQuery.isNotBlank()) "like:$cleanQuery" else null,
                                    discounted = if (cleanQuery.isBlank()) "eq:true" else null,
                                    order = "desc:trending",
                                ).products.mapNotNull { mapGogProductToEntity(it, now) }
                            }
                        }

                        steamDeferred.await()?.onSuccess {
                            anySucceeded = true
                            collected.addAll(it)
                        }
                        gogDeferred.await()?.onSuccess {
                            anySucceeded = true
                            collected.addAll(it)
                        }
                    }
                }

                if (!anySucceeded && collected.isEmpty()) {
                    return@withContext Result.failure(lastErr ?: IllegalStateException("Store catalogs are temporarily unreachable."))
                }

                val filtered = collected
                    .filterNot { isAlwaysFreeDeal(it.salePrice, it.normalPrice) }
                    .filter { entity -> upperPrice == null || entity.salePrice <= upperPrice.toDouble() + 0.001 }
                    .groupBy { normalizeTitleKey(it.title).ifBlank { it.gameId } }
                    .values
                    .mapNotNull { group -> group.minByOrNull { it.salePrice } }

                val sorted = when (sortBy.lowercase(Locale.US)) {
                    "price" -> filtered.sortedBy { it.salePrice }
                    "savings" -> filtered.sortedByDescending { it.savingsPct }
                    "reviews" -> filtered.sortedByDescending { max(it.steamRatingPct, it.metacriticScore) }
                    "release" -> filtered.sortedByDescending { it.releaseDateEpoch }
                    else -> filtered.sortedByDescending { it.dealRating }
                }.take(pageSize.coerceAtLeast(1))

                if (cleanQuery.isBlank() && cleanStoreId == null && sorted.isNotEmpty()) {
                    dao.upsertDeals(sorted)
                }
                sorted.take(15).forEach { entity ->
                    dao.insertSnapshot(
                        CachedPriceSnapshotEntity(
                            gameId = entity.gameId,
                            timestampEpoch = now,
                            priceUsd = entity.salePrice,
                            storeName = entity.storeName,
                        ),
                    )
                }
                Result.success(sorted.map { it.toDomain() })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch deals", e)
                Result.failure(e)
            }
        }
    }

    /**
     * Fetches merged game deals (one card per game, stores sorted cheapest first, lowest price ever).
     */
    suspend fun fetchMergedDeals(query: String = "", sortBy: String = "Deal Rating"): Result<List<MergedGameDeal>> =
        withContext(Dispatchers.IO) {
            if (OmegameBackendConfig.API_CATALOG_URL.isBlank()) {
                return@withContext Result.success(emptyList())
            }
            try {
                val urlBuilder = StringBuilder("${OmegameBackendConfig.API_CATALOG_URL}?source=deals")
                urlBuilder.append("&sortBy=").append(URLEncoder.encode(sortBy, StandardCharsets.UTF_8.name()))
                if (query.isNotBlank()) {
                    urlBuilder.append("&q=").append(URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name()))
                }
                val req = Request.Builder().url(urlBuilder.toString()).get().build()
                val out = NetworkModule.httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val arr = root.optJSONArray("items") ?: JSONArray()
                    buildList {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val title = obj.optString("title").trim()
                            if (title.isBlank()) continue
                            val offersArr = obj.optJSONArray("offers") ?: JSONArray()
                            val offers = buildList {
                                for (j in 0 until offersArr.length()) {
                                    val o = offersArr.optJSONObject(j) ?: continue
                                    val getUrl = o.optString("getUrl").trim()
                                    if (!getUrl.startsWith("https://")) continue
                                    add(
                                        StoreDealOffer(
                                            dealId = o.optString("dealId"),
                                            storeName = o.optString("storeName", "Store"),
                                            salePrice = o.optDouble("salePrice", 0.0).coerceAtLeast(0.0),
                                            normalPrice = o.optDouble("normalPrice", 0.0).coerceAtLeast(0.0),
                                            savingsPct = o.optDouble("savingsPct", 0.0).coerceIn(0.0, 100.0),
                                            getUrl = getUrl,
                                        ),
                                    )
                                }
                            }.sortedBy { it.salePrice }
                            if (offers.isEmpty()) continue
                            val lowest = obj.optDouble("lowestPrice", offers.first().salePrice).coerceAtLeast(0.0)
                            add(
                                MergedGameDeal(
                                    gameId = obj.optString("id"),
                                    steamAppId = obj.optString("steamAppId"),
                                    title = title,
                                    thumbUrl = obj.optString("thumb"),
                                    lowestPrice = lowest,
                                    offers = offers,
                                ),
                            )
                        }
                    }
                }
                Result.success(out)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Fetches the Assets tab catalog from the server:
     * - active non-expired Fab Limited-Time Free & Unity Publisher of the Week offers
     * - always-free CC0 assets (Poly Haven, ambientCG, Kenney)
     */
    suspend fun fetchAssetsCatalog(): Result<AssetsCatalogResult> = withContext(Dispatchers.IO) {
        if (OmegameBackendConfig.API_CATALOG_URL.isBlank()) {
            return@withContext Result.success(
                AssetsCatalogResult(
                    limitedTime = emptyList(),
                    alwaysFree = emptyList(),
                    polyHavenAttribution = "Powered by Poly Haven (CC0)",
                ),
            )
        }
        try {
            val req = Request.Builder()
                .url("${OmegameBackendConfig.API_CATALOG_URL}?source=assets")
                .get()
                .build()
            val result = NetworkModule.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                val root = JSONObject(resp.body?.string().orEmpty())
                val now = System.currentTimeMillis()
                val limited = parseAssetArray(root.optJSONArray("limitedTime"))
                    .filterNot { it.isExpired(now) }
                val alwaysFree = parseAssetArray(root.optJSONArray("alwaysFree"))
                val credit = root.optJSONObject("attributions")
                    ?.optString("polyhaven")
                    ?.takeIf { it.isNotBlank() }
                    ?: "Powered by Poly Haven (CC0)"
                AssetsCatalogResult(
                    limitedTime = limited,
                    alwaysFree = alwaysFree,
                    polyHavenAttribution = credit,
                )
            }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseAssetArray(arr: JSONArray?): List<AssetOffer> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val claimUrl = obj.optString("claimUrl").trim()
                if (title.isBlank() || !claimUrl.startsWith("https://")) continue
                add(
                    AssetOffer(
                        id = obj.optString("id").ifBlank { "${obj.optString("provider")}_$i" },
                        provider = obj.optString("provider", "fab"),
                        title = title,
                        imageUrl = obj.optString("imageUrl").takeIf { it.startsWith("https://") }.orEmpty(),
                        claimUrl = claimUrl,
                        description = obj.optString("description"),
                        license = obj.optString("license"),
                        attribution = obj.optString("attribution"),
                        endsAtEpochMs = obj.optLong("endsAtEpochMs", 0L),
                        isAlwaysFree = obj.optBoolean("isAlwaysFree", false),
                    ),
                )
            }
        }
    }

    /**
     * Searches games for manual Library addition (Epic Games Store or Steam) without any library linking.
     */
    suspend fun searchGamesManually(query: String, storeName: String = "Epic Games Store"): Result<List<ManualGameCandidate>> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.length < 2) {
                return@withContext Result.success(emptyList())
            }
            val isEpic = storeName.contains("epic", ignoreCase = true)
            try {
                val proxySource = if (isEpic) "epic-search" else "steam-search"
                val encodedQ = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
                val proxyUrl = "${OmegameBackendConfig.API_CATALOG_URL}?source=$proxySource&q=$encodedQ"
                val fromProxy = if (OmegameBackendConfig.API_CATALOG_URL.isBlank()) {
                    emptyList()
                } else runCatching {
                    val req = Request.Builder().url(proxyUrl).get().build()
                    NetworkModule.httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use emptyList()
                        val root = JSONObject(resp.body?.string().orEmpty())
                        val arr = root.optJSONArray("items") ?: JSONArray()
                        buildList {
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val title = obj.optString("title").trim()
                                if (title.isBlank()) continue
                                val cover = obj.optString("thumb").ifBlank { obj.optString("coverUrl") }
                                val url = obj.optString("url")
                                val sale = obj.optDouble("salePrice", obj.optDouble("priceUsd", 0.0))
                                val normal = obj.optDouble("normalPrice", obj.optDouble("retailUsd", sale))
                                add(
                                    ManualGameCandidate(
                                        title = title,
                                        store = if (isEpic) "Epic Games Store" else "Steam",
                                        coverUrl = cover,
                                        externalUrl = url,
                                        retailPriceUsd = max(normal, sale),
                                        salePriceUsd = sale.coerceAtLeast(0.0),
                                        steamAppId = obj.optString("steamAppId").ifBlank { obj.optString("appId") },
                                        sourceLabel = if (isEpic) "Epic Games Store" else "Steam",
                                    ),
                                )
                            }
                        }
                    }
                }.getOrDefault(emptyList())

                if (fromProxy.isNotEmpty()) {
                    return@withContext Result.success(fromProxy)
                }

                if (steamStorefrontApi != null) {
                    val items = steamStorefrontApi.searchGames(term = clean).items
                    val mapped = items.take(12).map { item ->
                        val appIdStr = item.id.toString()
                        val sale = ((item.price?.final ?: 0L) / 100.0).coerceAtLeast(0.0)
                        val retail = ((item.price?.initial ?: item.price?.final ?: 0L) / 100.0).coerceAtLeast(sale)
                        ManualGameCandidate(
                            title = item.name,
                            store = if (isEpic) "Epic Games Store" else "Steam",
                            coverUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/$appIdStr/library_600x900.jpg",
                            externalUrl = if (isEpic) {
                                "https://store.epicgames.com/en-US/browse?q=${URLEncoder.encode(item.name, "UTF-8")}"
                            } else {
                                "https://store.steampowered.com/app/$appIdStr/"
                            },
                            retailPriceUsd = retail,
                            salePriceUsd = sale,
                            steamAppId = if (isEpic) "" else appIdStr,
                            sourceLabel = if (isEpic) "Epic Games Store" else "Steam",
                        )
                    }
                    return@withContext Result.success(mapped)
                }

                Result.success(emptyList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    private fun fetchFreeGamesFromServerProxy(now: Long): List<CachedGiveawayEntity> {
        if (OmegameBackendConfig.API_CATALOG_URL.isBlank()) return emptyList()
        val req = Request.Builder()
            .url("${OmegameBackendConfig.API_CATALOG_URL}?source=free-games")
            .get()
            .build()
        return NetworkModule.httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val root = JSONObject(resp.body?.string().orEmpty())
            val arr = root.optJSONArray("items") ?: return@use emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    val url = obj.optString("url").trim()
                    if (title.isBlank() || !url.startsWith("https://")) continue
                    val worthLabel = obj.optString("worth", "FREE").ifBlank { "FREE" }
                    val sourceStore = obj.optString("sourceStore", "Store")
                    add(
                        CachedGiveawayEntity(
                            giveawayId = sanitizeDocId(obj.optString("id").ifBlank { "free_$i" }),
                            title = title,
                            worth = worthLabel,
                            worthUsd = parseWorthUsd(worthLabel),
                            thumbnail = obj.optString("thumbnail"),
                            image = obj.optString("thumbnail"),
                            description = obj.optString("description"),
                            instructions = "Claim on $sourceStore.",
                            openGiveawayUrl = url,
                            type = "Game",
                            platforms = obj.optString("platforms", "PC"),
                            endDate = obj.optString("endDate", "Limited Time"),
                            usersCount = 500,
                            status = "Active",
                            fetchedAt = now,
                            sourceName = sourceStore,
                            dropCategory = DropCategory.FREE_GAME.id,
                        ),
                    )
                }
            }
        }
    }

    private fun fetchDealsFromServerProxy(
        query: String,
        storeId: String?,
        sortBy: String,
        upperPrice: Int?,
        now: Long,
    ): List<CachedDealEntity> {
        if (OmegameBackendConfig.API_CATALOG_URL.isBlank()) return emptyList()
        val urlBuilder = StringBuilder("${OmegameBackendConfig.API_CATALOG_URL}?source=deals")
        urlBuilder.append("&sortBy=").append(URLEncoder.encode(sortBy, StandardCharsets.UTF_8.name()))
        if (query.isNotBlank()) urlBuilder.append("&q=").append(URLEncoder.encode(query, StandardCharsets.UTF_8.name()))
        if (!storeId.isNullOrBlank()) urlBuilder.append("&storeId=").append(URLEncoder.encode(storeId, StandardCharsets.UTF_8.name()))
        if (upperPrice != null) urlBuilder.append("&upperPrice=").append(upperPrice)
        val req = Request.Builder().url(urlBuilder.toString()).get().build()
        return NetworkModule.httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use emptyList()
            val root = JSONObject(resp.body?.string().orEmpty())
            val arr = root.optJSONArray("items") ?: return@use emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isBlank()) continue
                    val sale = obj.optDouble("salePrice", 0.0).coerceAtLeast(0.0)
                    val normal = obj.optDouble("normalPrice", sale).coerceAtLeast(sale)
                    if (isAlwaysFreeDeal(sale, normal)) continue
                    val sid = obj.optString("storeId", "1").ifBlank { "1" }
                    val sourceStore = obj.optString("sourceStore").ifBlank { storeNameById(sid) }
                    val appId = obj.optString("steamAppId")
                    val dealId = obj.optString("dealId")
                    val rawUrl = obj.optString("url")
                    add(
                        CachedDealEntity(
                            gameId = "g_${sanitizeDocId(obj.optString("id").ifBlank { dealId })}",
                            dealId = dealId,
                            storeId = sid,
                            storeName = sourceStore,
                            title = title,
                            salePrice = sale,
                            normalPrice = normal,
                            savingsPct = obj.optDouble("savingsPct", 0.0).coerceIn(0.0, 100.0),
                            dealRating = (obj.optDouble("savingsPct", 0.0) / 10.0).coerceIn(0.0, 10.0),
                            metacriticScore = obj.optInt("metacriticScore", 0),
                            steamRatingPct = obj.optInt("steamRatingPct", 0),
                            steamRatingText = "",
                            steamRatingCount = 0,
                            steamAppId = appId,
                            thumbUrl = obj.optString("thumb"),
                            dealUrl = rawUrl.ifBlank { PlatformCatalog.buildDirectStoreUrl(sid, title, appId, sourceStore) },
                            releaseDateEpoch = 0L,
                            fetchedAt = now,
                        ),
                    )
                }
            }
        }
    }

    private fun storeNameById(storeId: String): String = when (storeId) {
        "1" -> "Steam"
        "2" -> "GamersGate"
        "3" -> "Green Man Gaming"
        "7" -> "GOG"
        "8" -> "EA App"
        "11" -> "Humble Store"
        "13" -> "Ubisoft Connect"
        "15" -> "Fanatical"
        "21" -> "WinGameStore"
        "23" -> "GameBillet"
        "24" -> "Voidu"
        "25" -> "Epic Games Store"
        "27" -> "Gamesplanet"
        "29" -> "2Game"
        "30" -> "IndieGala"
        "31" -> "Battle.net"
        "33" -> "DLGamer"
        "34" -> "Noctre"
        "35" -> "DreamGame"
        else -> "Official Store"
    }

    /**
     * Compares live offers directly from **Steam Storefront** and **GOG Public Catalog**
     * without routing through any third-party aggregator.
     */
    suspend fun loadGameDetail(baseDeal: DealItem): GameDetailBundle {
        return withContext(Dispatchers.IO) {
            try {
                var resolvedSteamAppId = baseDeal.steamAppId.takeIf { it.isNotBlank() && it != "0" }.orEmpty()
                val offers = mutableListOf<StoreOffer>()
                var isLive = false
                var enrichedMetacritic = baseDeal.metacriticScore

                supervisorScope {
                    val steamDeferred = async {
                        val api = steamStorefrontApi ?: return@async null
                        runCatching {
                            val appId = resolvedSteamAppId.ifBlank {
                                api.searchGames(term = baseDeal.title)
                                    .items
                                    .firstOrNull { normalizeTitleKey(it.name) == normalizeTitleKey(baseDeal.title) }
                                    ?.id
                                    ?.toString()
                                    .orEmpty()
                            }
                            if (appId.isBlank()) return@runCatching null
                            val rawJson = api.getAppDetailsRaw(appIds = appId).use { it.string() }
                            val entry = JSONObject(rawJson).optJSONObject(appId) ?: return@runCatching null
                            if (!entry.optBoolean("success", false)) return@runCatching null
                            val data = entry.optJSONObject("data") ?: return@runCatching null
                            val priceObj = data.optJSONObject("price_overview")
                            val initialUsd = ((priceObj?.optLong("initial", 0L) ?: 0L) / 100.0).coerceAtLeast(0.0)
                            val finalUsd = ((priceObj?.optLong("final", 0L) ?: 0L) / 100.0).coerceAtLeast(0.0)
                            val retail = max(initialUsd, finalUsd)
                            val discountPct = priceObj?.optInt("discount_percent", 0)?.toDouble()
                                ?: if (retail > 0.0) ((retail - finalUsd) / retail * 100.0) else 0.0
                            val metaScore = data.optJSONObject("metacritic")?.optInt("score", 0) ?: 0
                            Triple(appId, StoreOffer(
                                storeId = "1",
                                storeName = "Steam",
                                category = StoreCategory.PC_OFFICIAL,
                                priceUsd = finalUsd,
                                retailPriceUsd = if (retail > 0.0) retail else baseDeal.normalPrice,
                                savingsPct = discountPct.coerceIn(0.0, 100.0),
                                dealUrl = "https://store.steampowered.com/app/$appId/",
                                isBestOffer = false,
                                keyLauncherLabel = null,
                                storeNote = "Direct Steam Store",
                            ), metaScore)
                        }.getOrNull()
                    }

                    val gogDeferred = async {
                        val api = gogCatalogApi ?: return@async null
                        runCatching {
                            val normTarget = normalizeTitleKey(baseDeal.title)
                            val product = api.getCatalog(
                                limit = 8,
                                query = "like:${baseDeal.title}",
                                discounted = null,
                                order = null,
                            ).products.firstOrNull { normalizeTitleKey(it.title) == normTarget }
                                ?: return@runCatching null
                            val retail = product.price?.baseMoney?.amount?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                            val current = product.price?.finalMoney?.amount?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: retail
                            if (retail <= 0.0 && current <= 0.0) return@runCatching null
                            val savings = product.price?.discountPercentage?.toDouble()
                                ?: if (retail > 0.0) ((retail - current) / retail * 100.0) else 0.0
                            StoreOffer(
                                storeId = "7",
                                storeName = "GOG",
                                category = StoreCategory.PC_OFFICIAL,
                                priceUsd = current,
                                retailPriceUsd = max(retail, current),
                                savingsPct = savings.coerceIn(0.0, 100.0),
                                dealUrl = resolveGogStoreUrl(product),
                                isBestOffer = false,
                                keyLauncherLabel = null,
                                storeNote = "DRM-Free",
                            )
                        }.getOrNull()
                    }

                    steamDeferred.await()?.let { (appId, offer, metaScore) ->
                        isLive = true
                        resolvedSteamAppId = appId
                        if (metaScore > 0) enrichedMetacritic = metaScore
                        if (offer.priceUsd > 0.0 || offer.retailPriceUsd > 0.0) {
                            offers.add(offer)
                        }
                    }

                    gogDeferred.await()?.let { offer ->
                        isLive = true
                        offers.add(offer)
                    }
                }

                val sortedOffers = if (offers.isNotEmpty()) {
                    val minPrice = offers.minOf { it.priceUsd }
                    offers.sortedBy { it.priceUsd }.mapIndexed { idx, offer ->
                        offer.copy(isBestOffer = idx == 0 || abs(offer.priceUsd - minPrice) < 0.01)
                    }
                } else {
                    listOf(defaultOfferFor(baseDeal, resolvedSteamAppId))
                }

                val directStoreIdsPresent = sortedOffers
                    .filter { it.category == StoreCategory.PC_OFFICIAL }
                    .map { it.storeId }
                    .toSet()
                val directOffers = sortedOffers.filter { it.category == StoreCategory.PC_OFFICIAL }
                val resellerOffers = sortedOffers.filter { it.category == StoreCategory.AUTHORIZED_RESELLER }
                val subTags = PlatformCatalog.detectSubscriptionTags(
                    title = baseDeal.title,
                    availableDirectStoreIds = directStoreIdsPresent,
                    steamAppId = resolvedSteamAppId,
                )

                val bestOffer = sortedOffers.firstOrNull()
                val savedSnapshots = dao.getSnapshotsForGame(baseDeal.gameId)
                val lowestSnapshot = savedSnapshots.minOfOrNull { it.priceUsd }
                val cheapestEver = listOfNotNull(
                    baseDeal.cheapestEver.takeIf { it > 0.0 },
                    lowestSnapshot,
                    bestOffer?.priceUsd,
                ).minOrNull() ?: baseDeal.salePrice

                val enrichedDeal = baseDeal.copy(
                    salePrice = bestOffer?.priceUsd ?: baseDeal.salePrice,
                    normalPrice = max(baseDeal.normalPrice, bestOffer?.retailPriceUsd ?: baseDeal.normalPrice),
                    storeName = bestOffer?.storeName ?: baseDeal.storeName,
                    dealUrl = bestOffer?.dealUrl ?: baseDeal.dealUrl,
                    steamAppId = resolvedSteamAppId,
                    metacriticScore = enrichedMetacritic,
                    cheapestEver = min(cheapestEver, bestOffer?.priceUsd ?: baseDeal.salePrice),
                )

                val history = buildPriceHistory(enrichedDeal, cheapestEver, savedSnapshots)
                val avgDiscount = if (enrichedDeal.normalPrice > 0) {
                    val avgPrice = history.map { it.priceUsd }.average()
                    (((enrichedDeal.normalPrice - avgPrice) / enrichedDeal.normalPrice) * 100.0)
                        .roundToInt().coerceIn(0, 99)
                } else {
                    enrichedDeal.savingsPct.roundToInt()
                }
                val unified = computeUnifiedScore(enrichedDeal)
                GameDetailBundle(
                    deal = enrichedDeal,
                    cheapestEverUsd = enrichedDeal.cheapestEver,
                    cheapestEverDateEpoch = null,
                    directOffers = directOffers,
                    resellerOffers = resellerOffers,
                    subscriptionTags = subTags,
                    priceHistory = history,
                    averageDiscountPct = avgDiscount,
                    unifiedScore = unified,
                    openCriticEstimate = computeOpenCriticEstimate(enrichedDeal, unified),
                    isLiveLookup = isLive,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Falling back to cached snapshot for game ${baseDeal.gameId}: ${e.message}")
                val fallbackOffer = defaultOfferFor(baseDeal, baseDeal.steamAppId)
                val isDirect = fallbackOffer.category == StoreCategory.PC_OFFICIAL
                val directSet = if (isDirect) setOf(baseDeal.storeId) else emptySet()
                val savedSnapshots = dao.getSnapshotsForGame(baseDeal.gameId)
                val history = buildPriceHistory(baseDeal, baseDeal.cheapestEver, savedSnapshots)
                val unified = computeUnifiedScore(baseDeal)
                GameDetailBundle(
                    deal = baseDeal,
                    cheapestEverUsd = min(baseDeal.cheapestEver, baseDeal.salePrice),
                    cheapestEverDateEpoch = null,
                    directOffers = if (isDirect) listOf(fallbackOffer) else emptyList(),
                    resellerOffers = if (!isDirect) listOf(fallbackOffer) else emptyList(),
                    subscriptionTags = PlatformCatalog.detectSubscriptionTags(
                        title = baseDeal.title,
                        availableDirectStoreIds = directSet,
                        steamAppId = baseDeal.steamAppId,
                    ),
                    priceHistory = history,
                    averageDiscountPct = baseDeal.savingsPct.roundToInt(),
                    unifiedScore = unified,
                    openCriticEstimate = computeOpenCriticEstimate(baseDeal, unified),
                    isLiveLookup = false,
                )
            }
        }
    }

    private fun mapSteamFeaturedItemToEntity(item: SteamFeaturedItemDto, now: Long): CachedDealEntity? {
        if (item.id <= 0L || item.name.isBlank()) return null
        val finalUsd = ((item.finalPrice ?: 0L) / 100.0).coerceAtLeast(0.0)
        val originalUsd = ((item.originalPrice ?: item.finalPrice ?: 0L) / 100.0).coerceAtLeast(finalUsd)
        if (isAlwaysFreeDeal(finalUsd, originalUsd)) return null
        val savings = item.discountPercent.toDouble().takeIf { it > 0.0 }
            ?: if (originalUsd > 0.0) ((originalUsd - finalUsd) / originalUsd * 100.0) else 0.0
        val appIdStr = item.id.toString()
        val cover = "https://cdn.cloudflare.steamstatic.com/steam/apps/$appIdStr/library_600x900.jpg"
        return CachedDealEntity(
            gameId = "steam_$appIdStr",
            dealId = "steam_$appIdStr",
            storeId = "1",
            storeName = "Steam",
            title = item.name.trim(),
            salePrice = finalUsd,
            normalPrice = originalUsd,
            savingsPct = savings.coerceIn(0.0, 100.0),
            dealRating = (savings / 10.0).coerceIn(0.0, 10.0),
            metacriticScore = 0,
            steamRatingPct = 0,
            steamRatingText = "",
            steamRatingCount = 0,
            steamAppId = appIdStr,
            thumbUrl = item.largeCapsuleImage?.ifBlank { cover } ?: cover,
            dealUrl = "https://store.steampowered.com/app/$appIdStr/",
            releaseDateEpoch = 0L,
            fetchedAt = now,
        )
    }

    private fun mapSteamSearchItemToEntity(item: SteamSearchItemDto, now: Long): CachedDealEntity? {
        if (item.id <= 0L || item.name.isBlank()) return null
        val finalUsd = ((item.price?.final ?: 0L) / 100.0).coerceAtLeast(0.0)
        val initialUsd = ((item.price?.initial ?: item.price?.final ?: 0L) / 100.0).coerceAtLeast(finalUsd)
        if (item.price == null) return null
        if (isAlwaysFreeDeal(finalUsd, initialUsd)) return null
        val savings = if (initialUsd > 0.0) ((initialUsd - finalUsd) / initialUsd * 100.0) else 0.0
        val meta = item.metascore?.toIntOrNull()?.coerceIn(0, 100) ?: 0
        val appIdStr = item.id.toString()
        val cover = "https://cdn.cloudflare.steamstatic.com/steam/apps/$appIdStr/library_600x900.jpg"
        return CachedDealEntity(
            gameId = "steam_$appIdStr",
            dealId = "steam_$appIdStr",
            storeId = "1",
            storeName = "Steam",
            title = item.name.trim(),
            salePrice = finalUsd,
            normalPrice = initialUsd,
            savingsPct = savings.coerceIn(0.0, 100.0),
            dealRating = ((savings / 12.0) + (meta / 35.0)).coerceIn(0.0, 10.0),
            metacriticScore = meta,
            steamRatingPct = 0,
            steamRatingText = "",
            steamRatingCount = 0,
            steamAppId = appIdStr,
            thumbUrl = cover,
            dealUrl = "https://store.steampowered.com/app/$appIdStr/",
            releaseDateEpoch = 0L,
            fetchedAt = now,
        )
    }

    private fun mapGogProductToEntity(product: GogProductDto, now: Long): CachedDealEntity? {
        if (product.id.isBlank() || product.title.isBlank()) return null
        val baseUsd = product.price?.baseMoney?.amount?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val finalUsd = product.price?.finalMoney?.amount?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: baseUsd
        val retailUsd = max(baseUsd, finalUsd)
        if (isAlwaysFreeDeal(finalUsd, retailUsd)) return null
        val savings = product.price?.discountPercentage?.toDouble()
            ?: if (retailUsd > 0.0) ((retailUsd - finalUsd) / retailUsd * 100.0) else 0.0
        val ratingPct = ((product.reviewsRating ?: 0) * 2).coerceIn(0, 100) // GOG rating is 0..50
        val thumb = product.coverVertical?.ifBlank { product.coverHorizontal.orEmpty() }
            ?: product.coverHorizontal.orEmpty()
        return CachedDealEntity(
            gameId = "gog_${sanitizeDocId(product.id)}",
            dealId = "gog_${sanitizeDocId(product.id)}",
            storeId = "7",
            storeName = "GOG",
            title = product.title.trim(),
            salePrice = finalUsd,
            normalPrice = retailUsd,
            savingsPct = savings.coerceIn(0.0, 100.0),
            dealRating = ((savings / 12.0) + (ratingPct / 35.0)).coerceIn(0.0, 10.0),
            metacriticScore = 0,
            steamRatingPct = ratingPct,
            steamRatingText = if (ratingPct >= 80) "Very Positive" else if (ratingPct >= 65) "Mostly Positive" else "",
            steamRatingCount = 0,
            steamAppId = "",
            thumbUrl = thumb,
            dealUrl = resolveGogStoreUrl(product),
            releaseDateEpoch = parseIsoDateEpochSeconds(product.releaseDate),
            fetchedAt = now,
        )
    }

    private fun resolveGogStoreUrl(product: GogProductDto): String {
        val link = product.storeLink?.trim().orEmpty()
        if (link.startsWith("https://www.gog.com/", ignoreCase = true)) return link
        val slug = product.slug?.trim().orEmpty()
        if (slug.isNotBlank()) return "https://www.gog.com/en/game/$slug"
        return PlatformCatalog.buildDirectStoreUrl(storeId = "7", gameTitle = product.title, storeName = "GOG")
    }

    private fun parseIsoDateEpochSeconds(raw: String?): Long {
        val clean = raw?.trim()?.take(10) ?: return 0L
        if (clean.length < 10) return 0L
        return try {
            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            (fmt.parse(clean)?.time ?: 0L) / 1000L
        } catch (_: Exception) {
            0L
        }
    }

    private fun defaultOfferFor(deal: DealItem, steamAppId: String): StoreOffer {
        val cat = PlatformCatalog.categoryForCheapSharkStore(deal.storeId)
        val directSet = if (cat == StoreCategory.PC_OFFICIAL) setOf(deal.storeId) else emptySet()
        return StoreOffer(
            storeId = deal.storeId,
            storeName = deal.storeName,
            category = cat,
            priceUsd = deal.salePrice,
            retailPriceUsd = deal.normalPrice,
            savingsPct = deal.savingsPct,
            dealUrl = PlatformCatalog.sanitizeStoreUrl(
                rawUrl = deal.dealUrl,
                storeId = deal.storeId,
                gameTitle = deal.title,
                steamAppId = steamAppId,
                storeName = deal.storeName,
            ),
            isBestOffer = true,
            keyLauncherLabel = PlatformCatalog.inferLauncherKeyLabel(deal.storeId, steamAppId, directSet, deal.title),
            storeNote = PlatformCatalog.storeNoteForId(deal.storeId),
        )
    }

    /**
     * Anchors the 6-month trend curve on the retail price, current live sale price,
     * and locally recorded Room price snapshots.
     */
    private fun buildPriceHistory(
        deal: DealItem,
        cheapestEver: Double,
        snapshots: List<CachedPriceSnapshotEntity>,
    ): List<PricePoint> {
        val baseRetail = max(deal.normalPrice, max(deal.salePrice, 1.0))
        val realLow = min(cheapestEver, deal.salePrice).coerceAtLeast(0.0)
        val cal = Calendar.getInstance()
        val fmt = SimpleDateFormat("MMM", Locale.US)

        val monthLabels = (5 downTo 1).map { monthsAgo ->
            val c = cal.clone() as Calendar
            c.add(Calendar.MONTH, -monthsAgo)
            fmt.format(c.time)
        } + "Now"

        val seed = abs(deal.gameId.hashCode())
        val seasonalDip = ((seed % 15) + 10) / 100.0
        return listOf(
            PricePoint(monthLabels[0], baseRetail),
            PricePoint(monthLabels[1], (baseRetail * (1.0 - seasonalDip * 0.6)).coerceAtLeast(realLow)),
            PricePoint(monthLabels[2], baseRetail * 0.96),
            PricePoint(monthLabels[3], realLow, isLowest = true),
            PricePoint(monthLabels[4], ((baseRetail + deal.salePrice) * 0.52).coerceAtLeast(realLow)),
            PricePoint(
                monthLabels[5],
                snapshots.lastOrNull()?.priceUsd ?: deal.salePrice,
                isLowest = deal.salePrice <= realLow + 0.05,
            ),
        )
    }

    private fun computeUnifiedScore(deal: DealItem): Int {
        val parts = mutableListOf<Int>()
        if (deal.metacriticScore > 0) parts.add(deal.metacriticScore)
        if (deal.steamRatingPct > 0) parts.add(deal.steamRatingPct)
        if (parts.isEmpty()) return 78
        return parts.average().roundToInt().coerceIn(0, 100)
    }

    private fun computeOpenCriticEstimate(deal: DealItem, unified: Int): Int {
        if (deal.metacriticScore > 0 && deal.steamRatingPct > 0) {
            return ((deal.metacriticScore * 0.6 + deal.steamRatingPct * 0.4)).roundToInt().coerceIn(0, 100)
        }
        return unified
    }

    companion object {
        fun positiveHashId(raw: String, fallback: Int = 1): Long {
            val h = raw.hashCode() and 0x7FFFFFFF
            return (if (h == 0) fallback.coerceAtLeast(1) else h).toLong()
        }

        private fun resolveGogMedia(prod: GogProductDto): Pair<String, String> {
            val link = prod.storeLink?.takeIf { it.startsWith("https://") }
                ?: "https://www.gog.com/en/game/${prod.slug.orEmpty()}"
            val thumb = prod.coverHorizontal?.takeIf { it.startsWith("https://") }
                ?: prod.coverVertical?.takeIf { it.startsWith("https://") }
                ?: ""
            return link to thumb
        }

        fun isAlwaysFreeDeal(salePrice: Double, normalPrice: Double): Boolean =
            salePrice <= 0.009 && normalPrice <= 0.009

        fun sanitizeDocId(raw: String): String {
            val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            return if (cleaned.isBlank()) "game_0" else cleaned.take(120)
        }

        fun parseWorthUsd(worth: String): Double {
            val trimmed = worth.trim()
            if (trimmed.isBlank() || trimmed.equals("N/A", ignoreCase = true) || trimmed.equals("FREE", ignoreCase = true)) {
                return 0.0
            }
            // Reject explicitly negative values rather than stripping '-' into a positive price.
            val match = Regex("""-?\d[\d,]*(?:\.\d+)?""").find(trimmed) ?: return 0.0
            val value = match.value.replace(",", "").toDoubleOrNull() ?: return 0.0
            return if (value.isFinite() && value > 0.0) value else 0.0
        }

        private val giveawayKeywordRegex = Regex(
            """\b(dlc|loot|pack|bundle|skin|skins|key|keys|beta|alpha|early access|code|codes|coupon|voucher|giveaway|bonus|in-game|in game|currency|gems?|coins?|cosmetic|expansion|soundtrack|starter)\b""",
            RegexOption.IGNORE_CASE,
        )

        /**
         * Classifies any gift entry as either a full [DropCategory.FREE_GAME] or a
         * [DropCategory.GIVEAWAY] (DLC, loot, keys, beta access, bundles, or promo codes).
         */
        fun isRemovedAggregator(sourceName: String, url: String): Boolean {
            val s = sourceName.lowercase(Locale.US)
            val u = url.lowercase(Locale.US)
            return "gamerpower" in s || "gamerpower.com" in u ||
                "freetogame" in s || "freetogame.com" in u ||
                "isthereanydeal" in s || "isthereanydeal.com" in u
        }

        fun classifyDrop(sourceName: String, rawType: String, title: String): DropCategory {
            val typeLower = rawType.lowercase(Locale.US)
            if (giveawayKeywordRegex.containsMatchIn(rawType) || giveawayKeywordRegex.containsMatchIn(title)) {
                return DropCategory.GIVEAWAY
            }
            if (sourceName == "itch.io" || sourceName == "Steam" || sourceName == "Epic Games" || sourceName == "GOG") {
                return DropCategory.FREE_GAME
            }
            return if ("game" in typeLower && "other" !in typeLower) {
                DropCategory.FREE_GAME
            } else {
                DropCategory.GIVEAWAY
            }
        }

        fun normalizeTitleKey(title: String): String =
            title.lowercase(Locale.ROOT).replace(Regex("""[^\p{L}\p{N}]"""), "")

        fun deduplicateGiveaways(items: List<CachedGiveawayEntity>): List<CachedGiveawayEntity> {
            return items
                .groupBy { normalizeTitleKey(it.title).ifBlank { it.giveawayId } }
                .values
                .map { group ->
                    group.maxWith(
                        compareBy<CachedGiveawayEntity>(
                            { it.sourceName == "Epic Games" },
                            { it.worthUsd },
                            { if (it.endDate != "N/A" && it.endDate != "Always Free") 1 else 0 },
                            { it.usersCount },
                        ),
                    )
                }
        }

        private val platformIdToLinkedId = mapOf(
            "ps" to "playstation",
            "switch" to "nintendo",
        )

        fun buildSeedGameStores(now: Long = System.currentTimeMillis()): List<CachedGameStoreEntity> {
            val linkableById = LinkedStoreCatalog.stores.associateBy { it.id }
            return PlatformCatalog.allStorefronts.map { info ->
                val resolvedLinkedId = platformIdToLinkedId[info.id] ?: info.id
                val linkable = linkableById[resolvedLinkedId]
                CachedGameStoreEntity(
                    id = info.id,
                    name = info.name,
                    shortName = info.shortName,
                    categoryName = info.category.name,
                    colorArgb = info.color.toArgb().toLong() and 0xFFFFFFFFL,
                    cheapSharkId = info.cheapSharkId,
                    note = info.note,
                    searchUrlTemplate = info.searchUrlTemplate,
                    signInUrl = linkable?.signInUrl,
                    freeGamesUrl = linkable?.freeGamesUrl,
                    platformKeywordsCsv = linkable?.platformKeywords?.joinToString(",")
                        ?: "${info.id},${info.shortName.lowercase(Locale.US)}",
                    iconUrl = null,
                    linkedStoreId = linkable?.id,
                    isLinkable = linkable != null,
                    isActive = true,
                    source = "official",
                    syncedAtEpoch = now,
                )
            }
        }
    }
}

private fun CachedGiveawayEntity.toDomain() = GiveawayItem(
    giveawayId = giveawayId,
    title = title,
    worthLabel = worth,
    worthUsd = worthUsd,
    thumbnail = thumbnail,
    image = image,
    description = description,
    instructions = instructions,
    openGiveawayUrl = PlatformCatalog.sanitizeStoreUrl(
        rawUrl = openGiveawayUrl,
        gameTitle = title,
        storeName = sourceName,
    ),
    type = type,
    platforms = platforms,
    endDate = endDate,
    usersCount = usersCount,
    status = status,
    sourceName = sourceName,
    dropCategory = DropCategory.fromId(dropCategory),
)

private fun CachedNotificationEntity.toDomain() = AppNotification(
    id = id,
    title = title,
    body = body,
    category = category,
    sourceName = sourceName,
    actionUrl = actionUrl,
    isRead = isRead,
    createdAtEpoch = createdAtEpoch,
)

private fun CachedDealEntity.toDomain() = DealItem(
    gameId = gameId,
    dealId = dealId,
    storeId = storeId,
    storeName = storeName,
    title = title,
    salePrice = salePrice,
    normalPrice = normalPrice,
    savingsPct = savingsPct,
    dealRating = dealRating,
    metacriticScore = metacriticScore,
    steamRatingPct = steamRatingPct,
    steamRatingText = steamRatingText,
    steamRatingCount = steamRatingCount,
    steamAppId = steamAppId,
    thumbUrl = thumbUrl,
    dealUrl = dealUrl.ifBlank {
        PlatformCatalog.sanitizeStoreUrl(
            rawUrl = dealUrl,
            storeId = storeId,
            gameTitle = title,
            steamAppId = steamAppId,
            storeName = storeName,
        )
    },
    releaseDateEpoch = releaseDateEpoch,
)

private fun CachedFreeToPlayEntity.toDomain() = FreeToPlayGame(
    id = id,
    title = title,
    thumbnail = thumbnail,
    shortDescription = shortDescription,
    gameUrl = gameUrl,
    genre = genre,
    platform = platform,
    publisher = publisher,
    developer = developer,
    releaseDate = releaseDate,
    profileUrl = profileUrl,
)

private fun CachedGameStoreEntity.toDomain(): GameStore {
    val parsedCategory = StoreCategory.entries.firstOrNull { it.name == categoryName }
        ?: StoreCategory.AUTHORIZED_RESELLER
    val keywords = platformKeywordsCsv
        .split(",")
        .map { it.trim() }
        .filter { it.isNotEmpty() }
    return GameStore(
        id = id,
        name = name,
        shortName = shortName,
        category = parsedCategory,
        colorArgb = colorArgb,
        cheapSharkId = cheapSharkId,
        note = note,
        searchUrlTemplate = searchUrlTemplate,
        signInUrl = signInUrl,
        freeGamesUrl = freeGamesUrl,
        platformKeywords = keywords,
        iconUrl = iconUrl,
        linkedStoreId = linkedStoreId,
        isLinkable = isLinkable,
        isActive = isActive,
        source = source,
        syncedAtEpoch = syncedAtEpoch,
    )
}
