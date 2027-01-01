package com.example.data.repository

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import com.example.core.PlatformCatalog
import com.example.data.local.CachedDealEntity
import com.example.data.local.CachedFreeToPlayEntity
import com.example.data.local.CachedGameStoreEntity
import com.example.data.local.CachedGiveawayEntity
import com.example.data.local.ImportedLibraryGameEntity
import com.example.data.local.OmegameDao
import com.example.data.model.ImportedLibraryGame
import com.example.data.model.LibraryImportSummary
import com.example.data.model.LibraryValuation
import com.example.data.remote.GogCatalogApi
import com.example.data.remote.SteamLibraryApi
import com.example.data.remote.SteamStorefrontApi
import org.json.JSONObject as SteamJsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val IMPORT_TAG = "LibraryImportRepo"
private const val MAX_IMPORT_ROWS = 500
private const val MAX_FILE_BYTES = 2 * 1024 * 1024 // 2 MB guard
private const val MATCH_CONCURRENCY = 4

data class RawLibraryRow(
    val title: String,
    val store: String,
)

class LibraryImportRepository(
    private val dao: OmegameDao,
    private val steamStorefrontApi: SteamStorefrontApi? = null,
    private val gogCatalogApi: GogCatalogApi? = null,
) {
    val importedLibraryFlow: Flow<List<ImportedLibraryGame>> = dao.observeImportedLibrary().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun importFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        fileName: String? = null,
    ): Result<LibraryImportSummary> = withContext(Dispatchers.IO) {
        try {
            val rawText = contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("The selected file is empty."))
                }
                if (bytes.size > MAX_FILE_BYTES) {
                    return@withContext Result.failure(IllegalArgumentException("File is too large (max 2 MB)."))
                }
                decodeBytesToText(bytes)
            } ?: return@withContext Result.failure(IllegalStateException("Could not open the selected file."))

            importFromRawText(rawText = rawText, fileName = fileName ?: uri.lastPathSegment)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(IMPORT_TAG, "Failed to read library file", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Could not read the selected file.", e))
        }
    }

    suspend fun importFromRawText(
        rawText: String,
        fileName: String? = null,
    ): Result<LibraryImportSummary> = withContext(Dispatchers.IO) {
        try {
            val trimmed = stripBom(rawText).trim()
            if (trimmed.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("No game data found. Choose a CSV/JSON file or paste game titles."))
            }
            val parsedRows = try {
                parseLibraryRows(trimmed, fileName)
            } catch (e: JSONException) {
                return@withContext Result.failure(
                    IllegalArgumentException("Invalid JSON format. Check brackets/quotes or paste one game per line."),
                )
            }
            if (parsedRows.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("No game rows found. Use CSV (title,store), JSON, or one title per line."),
                )
            }

            val cappedRows = parsedRows.take(MAX_IMPORT_ROWS)
            val existingKeys = dao.getImportedLibraryKeys().toMutableSet()
            val f2pCatalog = loadFreeToPlayCatalog()
            val cachedDeals = runCatching { dao.observeDeals().first() }.getOrDefault(emptyList())
            val cachedGiveaways = runCatching { dao.observeGiveaways().first() }.getOrDefault(emptyList())
            val gameStores = dao.getGameStoresOnce()
            val storeNameMap = gameStores
                .filter { !it.cheapSharkId.isNullOrBlank() }
                .associate { it.cheapSharkId.orEmpty() to it.name }
            val now = System.currentTimeMillis()

            val newRows = mutableListOf<Triple<String, String, String>>() // matchKey, cleanTitle, cleanStore
            var skippedDuplicates = 0

            for (row in cappedRows) {
                val cleanTitle = row.title.trim().take(160)
                if (cleanTitle.isBlank()) continue
                val cleanStore = resolveCanonicalStoreName(row.store, gameStores)
                    .trim()
                    .take(60)
                    .ifBlank { "Unknown" }
                val matchKey = buildMatchKey(cleanTitle, cleanStore)
                if (!existingKeys.add(matchKey)) {
                    skippedDuplicates++
                    continue
                }
                newRows.add(Triple(matchKey, cleanTitle, cleanStore))
            }

            val semaphore = Semaphore(MATCH_CONCURRENCY)
            val toInsert = coroutineScope {
                newRows.map { (matchKey, cleanTitle, cleanStore) ->
                    async {
                        semaphore.withPermit {
                            resolveMetadata(
                                matchKey = matchKey,
                                title = cleanTitle,
                                store = cleanStore,
                                f2pCatalog = f2pCatalog,
                                cachedDeals = cachedDeals,
                                cachedGiveaways = cachedGiveaways,
                                storeNameMap = storeNameMap,
                                now = now,
                            )
                        }
                    }
                }.awaitAll()
            }

            if (toInsert.isNotEmpty()) {
                dao.insertImportedLibraryGamesIgnore(toInsert)
            }

            val matchedCount = toInsert.count { it.isMatched }
            val unmatchedCount = toInsert.size - matchedCount
            val addedValueUsd = toInsert.sumOf { it.estimatedValueUsd }

            Result.success(
                LibraryImportSummary(
                    totalRows = cappedRows.size,
                    importedCount = toInsert.size,
                    matchedCount = matchedCount,
                    unmatchedCount = unmatchedCount,
                    skippedDuplicates = skippedDuplicates,
                    addedValueUsd = addedValueUsd,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(IMPORT_TAG, "Library import failed", e)
            Result.failure(e)
        }
    }

    /**
     * Fetches a live Steam library (public XML feed or optional Web API key),
     * enriches games with official Steam Storefront USD pricing in batches,
     * and persists them into Room while updating playtime for existing entries.
     */
    suspend fun syncSteamLibrary(
        profileInput: String,
        apiKey: String? = null,
    ): Result<Pair<String, LibraryImportSummary>> = withContext(Dispatchers.IO) {
        try {
            val fetched = SteamLibraryApi.fetchOwnedGames(profileInput, apiKey).getOrElse { err ->
                return@withContext Result.failure(err)
            }
            val cappedGames = fetched.games.take(MAX_IMPORT_ROWS)
            val existingByKey = dao.getImportedLibraryOnce().associateBy { it.matchKey }
            val pricesByAppId = SteamLibraryApi.fetchUsdPricesBatch(cappedGames.map { it.appId })
            val now = System.currentTimeMillis()

            val toUpsert = mutableListOf<ImportedLibraryGameEntity>()
            var importedCount = 0
            var skippedDuplicates = 0
            var addedValueUsd = 0.0

            for (game in cappedGames) {
                val matchKey = buildMatchKey(game.title, "Steam")
                val existing = existingByKey[matchKey]
                val pricePair = pricesByAppId[game.appId]
                val retailUsd = pricePair?.first ?: existing?.estimatedValueUsd ?: 0.0
                val currentUsd = pricePair?.second ?: existing?.currentPriceUsd ?: 0.0

                val descParts = buildList {
                    if (retailUsd > 0.0) add("Retail $${String.format(Locale.US, "%.2f", retailUsd)} on Steam")
                    if (game.playtimeHours > 0.0) add("${String.format(Locale.US, "%.1f", game.playtimeHours)}h played")
                }

                if (existing == null) {
                    importedCount++
                    addedValueUsd += retailUsd
                    toUpsert.add(
                        ImportedLibraryGameEntity(
                            matchKey = matchKey,
                            title = game.title.take(160),
                            store = "Steam",
                            coverUrl = game.coverUrl,
                            genre = "",
                            description = descParts.joinToString(" • ").ifBlank { "Synced live from Steam." },
                            releaseDate = "",
                            matchSource = fetched.sourceLabel,
                            externalUrl = "https://store.steampowered.com/app/${game.appId}/",
                            isMatched = true,
                            importedAtEpoch = now,
                            estimatedValueUsd = retailUsd,
                            currentPriceUsd = currentUsd,
                            steamAppId = game.appId,
                            playtimeHours = game.playtimeHours,
                        ),
                    )
                } else {
                    skippedDuplicates++
                    val needsUpdate = existing.steamAppId != game.appId ||
                        existing.playtimeHours != game.playtimeHours ||
                        (retailUsd > 0.0 && existing.estimatedValueUsd <= 0.0) ||
                        existing.coverUrl.isBlank()
                    if (needsUpdate) {
                        toUpsert.add(
                            existing.copy(
                                coverUrl = existing.coverUrl.ifBlank { game.coverUrl },
                                steamAppId = game.appId,
                                playtimeHours = game.playtimeHours,
                                estimatedValueUsd = retailUsd,
                                currentPriceUsd = currentUsd,
                                isMatched = true,
                                matchSource = existing.matchSource.ifBlank { fetched.sourceLabel },
                                externalUrl = existing.externalUrl.ifBlank { "https://store.steampowered.com/app/${game.appId}/" },
                            ),
                        )
                    }
                }
            }

            if (toUpsert.isNotEmpty()) {
                toUpsert.forEach { dao.upsertImportedLibraryGame(it) }
            }

            Result.success(
                fetched.profileLabel to LibraryImportSummary(
                    totalRows = cappedGames.size,
                    importedCount = importedCount,
                    matchedCount = importedCount,
                    unmatchedCount = 0,
                    skippedDuplicates = skippedDuplicates,
                    addedValueUsd = addedValueUsd,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(IMPORT_TAG, "Steam library sync failed", e)
            Result.failure(e)
        }
    }

    /**
     * Re-prices existing imported games using Steam Storefront batch pricing (for Steam App IDs)
     * and the live Store Catalog (for non-Steam or missing-price titles).
     */
    suspend fun refreshImportedValues(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val all = dao.getImportedLibraryOnce()
            if (all.isEmpty()) return@withContext Result.success(0)

            val f2pCatalog = loadFreeToPlayCatalog()
            val cachedDeals = runCatching { dao.observeDeals().first() }.getOrDefault(emptyList())
            val cachedGiveaways = runCatching { dao.observeGiveaways().first() }.getOrDefault(emptyList())
            val gameStores = dao.getGameStoresOnce()
            val storeNameMap = gameStores
                .filter { !it.cheapSharkId.isNullOrBlank() }
                .associate { it.cheapSharkId.orEmpty() to it.name }

            val steamIds = all.mapNotNull { it.steamAppId.takeIf { id -> id.isNotBlank() && id != "0" } }
            val steamPrices = SteamLibraryApi.fetchUsdPricesBatch(steamIds)
            val now = System.currentTimeMillis()
            var updatedCount = 0

            val semaphore = Semaphore(MATCH_CONCURRENCY)
            val updates = coroutineScope {
                all.map { entity ->
                    async {
                        val steamPair = entity.steamAppId.takeIf { it.isNotBlank() }?.let { steamPrices[it] }
                        if (steamPair != null) {
                            val updated = entity.copy(
                                estimatedValueUsd = steamPair.first,
                                currentPriceUsd = steamPair.second,
                                isMatched = true,
                            )
                            return@async if (updated != entity) updated else null
                        }
                        if (entity.estimatedValueUsd > 0.0 && entity.coverUrl.isNotBlank()) {
                            return@async null
                        }
                        semaphore.withPermit {
                            val resolved = resolveMetadata(
                                matchKey = entity.matchKey,
                                title = entity.title,
                                store = entity.store,
                                f2pCatalog = f2pCatalog,
                                cachedDeals = cachedDeals,
                                cachedGiveaways = cachedGiveaways,
                                storeNameMap = storeNameMap,
                                now = entity.importedAtEpoch.takeIf { it > 0L } ?: now,
                            )
                            val merged = resolved.copy(
                                playtimeHours = entity.playtimeHours,
                                steamAppId = resolved.steamAppId.ifBlank { entity.steamAppId },
                                estimatedValueUsd = if (resolved.estimatedValueUsd > 0.0) resolved.estimatedValueUsd else entity.estimatedValueUsd,
                                currentPriceUsd = if (resolved.currentPriceUsd > 0.0) resolved.currentPriceUsd else entity.currentPriceUsd,
                                coverUrl = resolved.coverUrl.ifBlank { entity.coverUrl },
                                isMatched = resolved.isMatched || entity.isMatched,
                            )
                            if (merged != entity) merged else null
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            updates.forEach { entity ->
                dao.upsertImportedLibraryGame(entity)
                updatedCount++
            }
            Result.success(updatedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(IMPORT_TAG, "Failed to refresh imported library values", e)
            Result.failure(e)
        }
    }

    suspend fun rematchGame(
        existingKey: String,
        newTitle: String,
        newStore: String,
    ): Result<ImportedLibraryGame> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = newTitle.trim().take(160)
            val gameStores = dao.getGameStoresOnce()
            val storeNameMap = gameStores
                .filter { !it.cheapSharkId.isNullOrBlank() }
                .associate { it.cheapSharkId.orEmpty() to it.name }
            val cleanStore = resolveCanonicalStoreName(newStore, gameStores)
                .trim()
                .take(60)
                .ifBlank { "Unknown" }
            if (cleanTitle.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Game title cannot be empty."))
            }
            val newKey = buildMatchKey(cleanTitle, cleanStore)
            val f2pCatalog = loadFreeToPlayCatalog()
            val cachedDeals = runCatching { dao.observeDeals().first() }.getOrDefault(emptyList())
            val cachedGiveaways = runCatching { dao.observeGiveaways().first() }.getOrDefault(emptyList())
            val updated = resolveMetadata(
                matchKey = newKey,
                title = cleanTitle,
                store = cleanStore,
                f2pCatalog = f2pCatalog,
                cachedDeals = cachedDeals,
                cachedGiveaways = cachedGiveaways,
                storeNameMap = storeNameMap,
                now = System.currentTimeMillis(),
            )
            if (newKey != existingKey) {
                dao.deleteImportedLibraryGame(existingKey)
            }
            dao.upsertImportedLibraryGame(updated)
            Result.success(updated.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveManualMetadata(
        existingKey: String,
        title: String,
        store: String,
        genre: String,
        description: String,
        releaseDate: String,
    ): Result<ImportedLibraryGame> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = title.trim().take(160)
            val cleanStore = store.trim().take(60).ifBlank { "Unknown" }
            if (cleanTitle.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Game title cannot be empty."))
            }
            val newKey = buildMatchKey(cleanTitle, cleanStore)
            val entity = ImportedLibraryGameEntity(
                matchKey = newKey,
                title = cleanTitle,
                store = cleanStore,
                coverUrl = "",
                genre = genre.trim().take(60),
                description = description.trim().take(400),
                releaseDate = releaseDate.trim().take(40),
                matchSource = "Manual",
                externalUrl = "",
                isMatched = true,
                importedAtEpoch = System.currentTimeMillis(),
            )
            if (newKey != existingKey) {
                dao.deleteImportedLibraryGame(existingKey)
            }
            dao.upsertImportedLibraryGame(entity)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addManualGame(
        title: String,
        store: String,
        coverUrl: String = "",
        genre: String = "",
        description: String = "",
        releaseDate: String = "",
        externalUrl: String = "",
        estimatedValueUsd: Double = 0.0,
        currentPriceUsd: Double = 0.0,
        steamAppId: String = "",
        matchSource: String = "Manual",
    ): Result<ImportedLibraryGame> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = title.trim().take(160)
            val cleanStore = store.trim().take(60).ifBlank { "Epic Games Store" }
            if (cleanTitle.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Game title cannot be empty."))
            }
            val matchKey = buildMatchKey(cleanTitle, cleanStore)
            val entity = ImportedLibraryGameEntity(
                matchKey = matchKey,
                title = cleanTitle,
                store = cleanStore,
                coverUrl = coverUrl.trim().takeIf { it.startsWith("https://", ignoreCase = true) }.orEmpty(),
                genre = genre.trim().take(60),
                description = description.trim().take(400).ifBlank { "Added manually to your $cleanStore library." },
                releaseDate = releaseDate.trim().take(40),
                matchSource = matchSource.trim().take(40).ifBlank { "Manual" },
                externalUrl = externalUrl.trim().takeIf { it.startsWith("https://", ignoreCase = true) }.orEmpty(),
                isMatched = coverUrl.isNotBlank() || estimatedValueUsd > 0.0 || matchSource != "Manual",
                importedAtEpoch = System.currentTimeMillis(),
                estimatedValueUsd = estimatedValueUsd.coerceAtLeast(0.0),
                currentPriceUsd = currentPriceUsd.coerceAtLeast(0.0),
                steamAppId = steamAppId.trim(),
            )
            dao.upsertImportedLibraryGame(entity)
            Result.success(entity.toDomain())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteImportedGame(matchKey: String) = withContext(Dispatchers.IO) {
        dao.deleteImportedLibraryGame(matchKey)
    }

    private suspend fun loadFreeToPlayCatalog(): List<CachedFreeToPlayEntity> = emptyList()

    private suspend fun resolveMetadata(
        matchKey: String,
        title: String,
        store: String,
        f2pCatalog: List<CachedFreeToPlayEntity>,
        cachedDeals: List<CachedDealEntity>,
        cachedGiveaways: List<CachedGiveawayEntity>,
        storeNameMap: Map<String, String>,
        now: Long,
    ): ImportedLibraryGameEntity {
        val normalizedQuery = normalizeTitle(title)
        @Suppress("UNUSED_VARIABLE")
        val ignoredCatalog = f2pCatalog

        // 1) Try official Steam Storefront public API (no key, full metadata + USD pricing + 600x900 cover)
        val steamApi = steamStorefrontApi
        if (steamApi != null) {
            try {
                val items = steamApi.searchGames(term = title).items
                val exact = items.filter { normalizeTitle(it.name) == normalizedQuery }
                val fuzzy = if (exact.isEmpty() && normalizedQuery.length >= 3) {
                    items.filter { item ->
                        val normItem = normalizeTitle(item.name)
                        normItem.isNotBlank() && (
                            normItem.contains(normalizedQuery) ||
                                normalizedQuery.contains(normItem)
                            )
                    }
                } else {
                    emptyList()
                }
                val best = exact.firstOrNull() ?: fuzzy.firstOrNull()
                if (best != null && best.id > 0L) {
                    val appIdStr = best.id.toString()
                    var genre = ""
                    var description = ""
                    var releaseDate = ""
                    var retailUsd = ((best.price?.initial ?: best.price?.final ?: 0L) / 100.0).coerceAtLeast(0.0)
                    var currentUsd = ((best.price?.final ?: 0L) / 100.0).coerceAtLeast(0.0)

                    // Enrich with Steam appdetails (genre, short_description, release_date, USD price)
                    runCatching {
                        val raw = steamApi.getAppDetailsRaw(appIds = appIdStr).use { it.string() }
                        val entry = SteamJsonObject(raw).optJSONObject(appIdStr)
                        if (entry != null && entry.optBoolean("success", false)) {
                            val data = entry.optJSONObject("data")
                            if (data != null) {
                                description = data.optString("short_description").trim()
                                releaseDate = data.optJSONObject("release_date")?.optString("date").orEmpty().trim()
                                val genresArr = data.optJSONArray("genres")
                                if (genresArr != null && genresArr.length() > 0) {
                                    genre = genresArr.optJSONObject(0)?.optString("description").orEmpty().trim()
                                }
                                data.optJSONObject("price_overview")?.let { p ->
                                    val initVal = (p.optLong("initial", 0L) / 100.0).coerceAtLeast(0.0)
                                    val finalVal = (p.optLong("final", 0L) / 100.0).coerceAtLeast(0.0)
                                    if (initVal > 0.0) retailUsd = initVal
                                    if (finalVal > 0.0) currentUsd = finalVal
                                }
                            }
                        }
                    }

                    val estimatedUsd = if (retailUsd > 0.0) retailUsd else currentUsd
                    val metaText = buildList {
                        if (estimatedUsd > 0.0) add("Retail $${String.format(Locale.US, "%.2f", estimatedUsd)} on Steam")
                        best.metascore?.toIntOrNull()?.takeIf { it > 0 }?.let { add("Metacritic $it") }
                    }.joinToString(" • ")

                    return ImportedLibraryGameEntity(
                        matchKey = matchKey,
                        title = title,
                        store = store,
                        coverUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/$appIdStr/library_600x900.jpg",
                        genre = genre,
                        description = description.ifBlank { metaText },
                        releaseDate = releaseDate,
                        matchSource = "Steam",
                        externalUrl = "https://store.steampowered.com/app/$appIdStr/",
                        isMatched = true,
                        importedAtEpoch = now,
                        estimatedValueUsd = estimatedUsd,
                        currentPriceUsd = currentUsd,
                        steamAppId = appIdStr,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(IMPORT_TAG, "Steam catalog lookup failed for '$title': ${e.message}")
            }
        }

        // 3) Try official GOG Public Catalog API (no key)
        if (gogCatalogApi != null) {
            try {
                val products = gogCatalogApi.getCatalog(
                    limit = 8,
                    query = "like:$title",
                    discounted = null,
                    order = null,
                ).products
                val exact = products.filter { normalizeTitle(it.title) == normalizedQuery }
                val fuzzy = if (exact.isEmpty() && normalizedQuery.length >= 3) {
                    products.filter { prod ->
                        val normProd = normalizeTitle(prod.title)
                        normProd.isNotBlank() && (
                            normProd.contains(normalizedQuery) ||
                                normalizedQuery.contains(normProd)
                            )
                    }
                } else {
                    emptyList()
                }
                val best = exact.firstOrNull() ?: fuzzy.firstOrNull()
                if (best != null) {
                    val baseUsd = best.price?.baseMoney?.amount?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    val finalUsd = best.price?.finalMoney?.amount?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: baseUsd
                    val estimatedUsd = if (baseUsd > 0.0) baseUsd else finalUsd
                    val genre = best.genres.firstOrNull()?.name.orEmpty()
                    val gogUrl = best.storeLink?.takeIf { it.startsWith("https://www.gog.com/", ignoreCase = true) }
                        ?: best.slug?.takeIf { it.isNotBlank() }?.let { "https://www.gog.com/en/game/$it" }
                        ?: PlatformCatalog.buildDirectStoreUrl(storeId = "7", gameTitle = title, storeName = "GOG")
                    val priceDesc = if (estimatedUsd > 0.0) {
                        "Retail $${String.format(Locale.US, "%.2f", estimatedUsd)} on GOG (DRM-Free)."
                    } else {
                        "Listed on GOG (DRM-Free)."
                    }
                    return ImportedLibraryGameEntity(
                        matchKey = matchKey,
                        title = title,
                        store = store,
                        coverUrl = best.coverVertical?.ifBlank { best.coverHorizontal.orEmpty() } ?: best.coverHorizontal.orEmpty(),
                        genre = genre,
                        description = priceDesc,
                        releaseDate = best.releaseDate?.take(10).orEmpty(),
                        matchSource = "GOG",
                        externalUrl = gogUrl,
                        isMatched = true,
                        importedAtEpoch = now,
                        estimatedValueUsd = estimatedUsd,
                        currentPriceUsd = finalUsd,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(IMPORT_TAG, "GOG catalog lookup failed for '$title': ${e.message}")
            }
        }

        // 3) Offline fallback: match cached Room deals & giveaways
        val cachedDeal = cachedDeals.firstOrNull { normalizeTitle(it.title) == normalizedQuery }
        if (cachedDeal != null) {
            val coverUrl = if (cachedDeal.steamAppId.isNotBlank() && cachedDeal.steamAppId != "0") {
                "https://cdn.cloudflare.steamstatic.com/steam/apps/${cachedDeal.steamAppId}/library_600x900.jpg"
            } else {
                cachedDeal.thumbUrl
            }
            val estimatedUsd = if (cachedDeal.normalPrice > 0.0) cachedDeal.normalPrice else cachedDeal.salePrice
            return ImportedLibraryGameEntity(
                matchKey = matchKey,
                title = title,
                store = store,
                coverUrl = coverUrl,
                genre = "",
                description = "Cached deal from ${cachedDeal.storeName}.",
                releaseDate = cachedDeal.releaseDateEpoch.takeIf { it > 0L }?.let { formatEpochSeconds(it) }.orEmpty(),
                matchSource = "Store Catalog",
                externalUrl = PlatformCatalog.sanitizeStoreUrl(
                    rawUrl = cachedDeal.dealUrl,
                    storeId = cachedDeal.storeId,
                    gameTitle = title,
                    steamAppId = cachedDeal.steamAppId,
                    storeName = cachedDeal.storeName,
                ),
                isMatched = true,
                importedAtEpoch = now,
                estimatedValueUsd = estimatedUsd.coerceAtLeast(0.0),
                currentPriceUsd = cachedDeal.salePrice.coerceAtLeast(0.0),
                steamAppId = cachedDeal.steamAppId.takeIf { it != "0" }.orEmpty(),
            )
        }

        val cachedGiveaway = cachedGiveaways.firstOrNull { normalizeTitle(it.title) == normalizedQuery }
        if (cachedGiveaway != null) {
            return ImportedLibraryGameEntity(
                matchKey = matchKey,
                title = title,
                store = store,
                coverUrl = cachedGiveaway.thumbnail.ifBlank { cachedGiveaway.image },
                genre = cachedGiveaway.type,
                description = cachedGiveaway.description,
                releaseDate = "",
                matchSource = cachedGiveaway.sourceName.ifBlank { "Store Catalog" },
                externalUrl = PlatformCatalog.sanitizeStoreUrl(
                    rawUrl = cachedGiveaway.openGiveawayUrl,
                    gameTitle = title,
                    storeName = store,
                ),
                isMatched = true,
                importedAtEpoch = now,
                estimatedValueUsd = cachedGiveaway.worthUsd.coerceAtLeast(0.0),
                currentPriceUsd = 0.0,
            )
        }

        // 4) Leave unmatched so the user can review/edit and retry
        return ImportedLibraryGameEntity(
            matchKey = matchKey,
            title = title,
            store = store,
            coverUrl = "",
            genre = "",
            description = "",
            releaseDate = "",
            matchSource = "Unmatched",
            externalUrl = "",
            isMatched = false,
            importedAtEpoch = now,
        )
    }

    suspend fun getEpicSyncedGames(): List<ImportedLibraryGame> = withContext(Dispatchers.IO) {
        dao.getImportedLibraryBySource(EPIC_SYNC_SOURCE).map { it.toDomain() }
    }

    /**
     * Replaces only Epic-synced library entries AFTER a successful fetch.
     * Never deletes existing games on failed/error syncs.
     */
    suspend fun replaceEpicSyncedGames(games: List<com.example.data.remote.EpicSyncedGame>): Int =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val entities = games.map { g ->
                val safeId = g.catalogItemId.ifBlank { g.appName }.lowercase(Locale.US)
                    .replace(Regex("[^a-z0-9_\\-]"), "_")
                val matchKey = "epic_sync::$safeId"
                ImportedLibraryGameEntity(
                    matchKey = matchKey,
                    title = g.title,
                    store = "Epic Games Store",
                    coverUrl = g.coverUrl,
                    genre = "Epic Library",
                    description = g.description.take(400),
                    releaseDate = g.releaseDate,
                    matchSource = EPIC_SYNC_SOURCE,
                    externalUrl = "https://store.epicgames.com/en-US/browse?q=${java.net.URLEncoder.encode(g.title, "UTF-8")}",
                    isMatched = true,
                    importedAtEpoch = now,
                    estimatedValueUsd = 0.0,
                    currentPriceUsd = 0.0,
                    steamAppId = "",
                    playtimeHours = 0.0,
                )
            }
            dao.deleteImportedLibraryBySource(EPIC_SYNC_SOURCE)
            if (entities.isNotEmpty()) {
                dao.upsertImportedLibraryGames(entities)
            }
            entities.size
        }

    suspend fun clearEpicSyncedGames() = withContext(Dispatchers.IO) {
        dao.deleteImportedLibraryBySource(EPIC_SYNC_SOURCE)
    }

    companion object {
        const val EPIC_SYNC_SOURCE = "Epic Library"
        private val TITLE_KEYS = setOf("title", "name", "game", "game title", "game_title", "gametitle", "app_name", "appname", "producttitle")
        private val STORE_KEYS = setOf("store", "platform", "launcher", "store name", "store_name", "storename", "source", "client")

        /**
         * Computes Claimed Value + Imported Game Value = Total Library Value,
         * avoiding negative values and counting priced/synced games cleanly.
         */
        fun calculateLibraryValuation(
            claimedValueUsd: Double,
            importedGames: List<ImportedLibraryGame>,
        ): LibraryValuation {
            val safeClaimed = claimedValueUsd.coerceAtLeast(0.0)
            val importedRetail = importedGames.sumOf { it.estimatedValueUsd.coerceAtLeast(0.0) }
            val importedCurrent = importedGames.sumOf {
                if (it.currentPriceUsd > 0.0) it.currentPriceUsd else it.estimatedValueUsd.coerceAtLeast(0.0)
            }
            val pricedCount = importedGames.count { it.estimatedValueUsd > 0.0 }
            val steamCount = importedGames.count { it.steamAppId.isNotBlank() || it.store.equals("Steam", ignoreCase = true) }
            val playtime = importedGames.sumOf { it.playtimeHours.coerceAtLeast(0.0) }
            return LibraryValuation(
                totalValueUsd = safeClaimed + importedRetail,
                claimedValueUsd = safeClaimed,
                importedValueUsd = importedRetail,
                importedCurrentValueUsd = importedCurrent,
                pricedImportedCount = pricedCount,
                totalImportedCount = importedGames.size,
                steamSyncedCount = steamCount,
                totalPlaytimeHours = playtime,
            )
        }

        private fun stripBom(text: String): String =
            text.removePrefix("\uFEFF").removePrefix("\uFFFE")

        fun decodeBytesToText(bytes: ByteArray): String {
            return when {
                bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() ->
                    bytes.toString(Charset.forName("UTF-16LE"))
                bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() ->
                    bytes.toString(Charset.forName("UTF-16BE"))
                else -> bytes.toString(Charsets.UTF_8)
            }
        }

        fun normalizeTitle(raw: String): String =
            raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")

        fun resolveCanonicalStoreName(rawStore: String, dbStores: List<CachedGameStoreEntity>): String {
            val trimmed = rawStore.trim()
            if (trimmed.isBlank()) return "Unknown"
            val lower = trimmed.lowercase(Locale.US)
            val exact = dbStores.firstOrNull {
                it.id.equals(lower, ignoreCase = true) ||
                    it.name.equals(trimmed, ignoreCase = true) ||
                    it.shortName.equals(trimmed, ignoreCase = true)
            }
            if (exact != null) return exact.name
            val byKeyword = dbStores.firstOrNull { entity ->
                entity.platformKeywordsCsv
                    .split(",")
                    .map { it.trim().lowercase(Locale.US) }
                    .any { kw -> kw.length >= 2 && (lower == kw || lower.contains(kw)) }
            }
            return byKeyword?.name ?: trimmed
        }

        fun buildMatchKey(title: String, store: String): String {
            val t = normalizeTitle(title).ifBlank { title.trim().lowercase(Locale.US) }
            val s = normalizeTitle(store).ifBlank { "unknown" }
            return "${t}::${s}"
        }

        fun formatEpochSeconds(epochSeconds: Long): String {
            return try {
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                fmt.format(Date(epochSeconds * 1000L))
            } catch (_: Exception) {
                ""
            }
        }

        fun parseLibraryRows(rawText: String, fileName: String? = null): List<RawLibraryRow> {
            val trimmed = stripBom(rawText).trim()
            if (trimmed.isBlank()) return emptyList()
            val isJson = fileName?.endsWith(".json", ignoreCase = true) == true ||
                trimmed.startsWith("[") ||
                trimmed.startsWith("{")
            return if (isJson) parseJsonRows(trimmed) else parseCsvRows(trimmed)
        }

        fun parseJsonRows(rawJson: String): List<RawLibraryRow> {
            val array: JSONArray = when {
                rawJson.startsWith("[") -> JSONArray(rawJson)
                rawJson.startsWith("{") -> {
                    val obj = JSONObject(rawJson)
                    val matchedKey = listOf("games", "library", "items", "data", "apps", "results")
                        .firstOrNull { key ->
                            obj.keys().asSequence().any { it.equals(key, ignoreCase = true) }
                        }
                    if (matchedKey != null) {
                        val realKey = obj.keys().asSequence().first { it.equals(matchedKey, ignoreCase = true) }
                        obj.optJSONArray(realKey) ?: return emptyList()
                    } else {
                        return emptyList()
                    }
                }
                else -> return emptyList()
            }
            val result = mutableListOf<RawLibraryRow>()
            for (i in 0 until array.length()) {
                val stringEntry = array.optString(i).takeIf { array.optJSONObject(i) == null }?.trim()
                if (!stringEntry.isNullOrBlank() && stringEntry != "null") {
                    result.add(RawLibraryRow(title = stringEntry, store = "Unknown"))
                    continue
                }
                val obj = array.optJSONObject(i) ?: continue
                val keyMap = mutableMapOf<String, String>()
                obj.keys().forEach { k ->
                    val v = obj.opt(k)
                    if (v != null && v != JSONObject.NULL) {
                        val str = v.toString().trim()
                        if (str.isNotBlank()) keyMap[k.lowercase(Locale.US)] = str
                    }
                }
                val title = TITLE_KEYS.firstNotNullOfOrNull { keyMap[it] }.orEmpty().trim()
                if (title.isBlank()) continue
                val store = STORE_KEYS.firstNotNullOfOrNull { keyMap[it] }.orEmpty().trim().ifBlank { "Unknown" }
                result.add(RawLibraryRow(title = title, store = store))
            }
            return result
        }

        fun parseCsvRows(rawCsv: String): List<RawLibraryRow> {
            var lines = stripBom(rawCsv)
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .split("\n")
                .map { it.trimEnd() }
                .filter { it.isNotBlank() }
            if (lines.isEmpty()) return emptyList()

            var forcedDelimiter: Char? = null
            if (lines.first().startsWith("sep=", ignoreCase = true) && lines.first().length >= 5) {
                forcedDelimiter = lines.first()[4]
                lines = lines.drop(1)
            }
            if (lines.isEmpty()) return emptyList()

            val delimiter = forcedDelimiter ?: detectCsvDelimiter(lines.first())
            val firstFields = splitCsvLine(lines.first(), delimiter).map { it.trim().lowercase(Locale.US) }
            val titleHeaderIdx = firstFields.indexOfFirst { it in TITLE_KEYS }
            val storeHeaderIdx = firstFields.indexOfFirst { it in STORE_KEYS }
            val hasHeader = titleHeaderIdx >= 0

            val titleIdx = if (hasHeader) titleHeaderIdx else 0
            val storeIdx = if (hasHeader) storeHeaderIdx else 1
            val startIdx = if (hasHeader) 1 else 0

            val rows = mutableListOf<RawLibraryRow>()
            for (i in startIdx until lines.size) {
                val cols = splitCsvLine(lines[i], delimiter)
                val title = cols.getOrNull(titleIdx)?.trim().orEmpty()
                if (title.isBlank()) continue
                val store = if (storeIdx >= 0) {
                    cols.getOrNull(storeIdx)?.trim().orEmpty().ifBlank { "Unknown" }
                } else {
                    "Unknown"
                }
                rows.add(RawLibraryRow(title = title, store = store))
            }
            return rows
        }

        private fun detectCsvDelimiter(firstLine: String): Char {
            val commaCount = firstLine.count { it == ',' }
            val semiCount = firstLine.count { it == ';' }
            val tabCount = firstLine.count { it == '\t' }
            return when {
                tabCount > commaCount && tabCount > semiCount -> '\t'
                semiCount > commaCount -> ';'
                else -> ','
            }
        }

        /** RFC-4180 quote-aware single CSV line splitter supporting custom delimiter. */
        fun splitCsvLine(line: String, delimiter: Char = ','): List<String> {
            val result = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val ch = line[i]
                when {
                    ch == '"' -> {
                        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = !inQuotes
                        }
                    }
                    ch == delimiter && !inQuotes -> {
                        result.add(current.toString())
                        current.setLength(0)
                    }
                    else -> current.append(ch)
                }
                i++
            }
            result.add(current.toString())
            return result
        }
    }
}

private fun ImportedLibraryGameEntity.toDomain() = ImportedLibraryGame(
    matchKey = matchKey,
    title = title,
    store = store,
    coverUrl = coverUrl,
    genre = genre,
    description = description,
    releaseDate = releaseDate,
    matchSource = matchSource,
    externalUrl = externalUrl,
    isMatched = isMatched,
    importedAtEpoch = importedAtEpoch,
    estimatedValueUsd = estimatedValueUsd,
    currentPriceUsd = currentPriceUsd,
    steamAppId = steamAppId,
    playtimeHours = playtimeHours,
)
