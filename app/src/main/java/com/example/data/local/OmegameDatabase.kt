package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cached_giveaways")
data class CachedGiveawayEntity(
    @PrimaryKey val giveawayId: String,
    val title: String,
    val worth: String,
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
    val fetchedAt: Long,
    val sourceName: String = "Store",
    val dropCategory: String = "giveaway",
)

@Entity(tableName = "cached_deals")
data class CachedDealEntity(
    @PrimaryKey val gameId: String,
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
    val fetchedAt: Long,
)

@Entity(tableName = "cached_wishlist")
data class CachedWishlistEntity(
    @PrimaryKey val gameId: String,
    val userId: String,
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

@Entity(
    tableName = "cached_price_snapshots",
    primaryKeys = ["gameId", "timestampEpoch"],
)
data class CachedPriceSnapshotEntity(
    val gameId: String,
    val timestampEpoch: Long,
    val priceUsd: Double,
    val storeName: String,
)

@Entity(tableName = "app_notifications")
data class CachedNotificationEntity(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val category: String,
    val sourceName: String,
    val actionUrl: String?,
    val isRead: Boolean,
    val createdAtEpoch: Long,
)

@Entity(tableName = "cached_f2p_games")
data class CachedFreeToPlayEntity(
    @PrimaryKey val id: Long,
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
    val fetchedAt: Long,
)

@Entity(tableName = "imported_library_games")
data class ImportedLibraryGameEntity(
    @PrimaryKey val matchKey: String,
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

@Entity(tableName = "cached_game_stores")
data class CachedGameStoreEntity(
    @PrimaryKey val id: String,
    val name: String,
    val shortName: String,
    val categoryName: String,
    val colorArgb: Long,
    val cheapSharkId: String?,
    val note: String?,
    val searchUrlTemplate: String?,
    val signInUrl: String?,
    val freeGamesUrl: String?,
    val platformKeywordsCsv: String,
    val iconUrl: String?,
    val linkedStoreId: String?,
    val isLinkable: Boolean,
    val isActive: Boolean,
    val source: String,
    val syncedAtEpoch: Long,
)


@Dao
interface OmegameDao {
    @Query("SELECT * FROM cached_giveaways ORDER BY usersCount DESC")
    fun observeGiveaways(): Flow<List<CachedGiveawayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGiveaways(items: List<CachedGiveawayEntity>)

    @Query("DELETE FROM cached_giveaways")
    suspend fun clearGiveaways()

    @Query("SELECT * FROM cached_deals ORDER BY dealRating DESC")
    fun observeDeals(): Flow<List<CachedDealEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeals(items: List<CachedDealEntity>)

    @Query("SELECT * FROM cached_wishlist WHERE userId = :userId ORDER BY updatedAtEpoch DESC")
    fun observeWishlistForUser(userId: String): Flow<List<CachedWishlistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWishlist(items: List<CachedWishlistEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWishlistItem(item: CachedWishlistEntity)

    @Query("DELETE FROM cached_wishlist WHERE userId = :userId AND gameId = :gameId")
    suspend fun deleteWishlistItem(userId: String, gameId: String)

    @Query("UPDATE cached_wishlist SET personalNote = :note, updatedAtEpoch = :updatedAt WHERE userId = :userId AND gameId = :gameId")
    suspend fun updateWishlistNote(userId: String, gameId: String, note: String, updatedAt: Long)

    @Query("SELECT * FROM cached_price_snapshots WHERE gameId = :gameId ORDER BY timestampEpoch ASC")
    suspend fun getSnapshotsForGame(gameId: String): List<CachedPriceSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: CachedPriceSnapshotEntity)

    @Query("SELECT * FROM app_notifications ORDER BY createdAtEpoch DESC LIMIT 100")
    fun observeNotifications(): Flow<List<CachedNotificationEntity>>

    @Query("SELECT COUNT(*) FROM app_notifications WHERE id = :id")
    suspend fun notificationExists(id: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNotificationIfNew(entity: CachedNotificationEntity): Long

    @Query("UPDATE app_notifications SET isRead = 1 WHERE id = :id")
    suspend fun markNotificationRead(id: String)

    @Query("UPDATE app_notifications SET isRead = 1")
    suspend fun markAllNotificationsRead()

    @Query("DELETE FROM app_notifications")
    suspend fun clearNotifications()

    @Query("SELECT * FROM cached_f2p_games ORDER BY releaseDate DESC, title ASC")
    fun observeFreeToPlayGames(): Flow<List<CachedFreeToPlayEntity>>

    @Query("SELECT * FROM cached_f2p_games ORDER BY title ASC")
    suspend fun getFreeToPlayGamesOnce(): List<CachedFreeToPlayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFreeToPlayGames(items: List<CachedFreeToPlayEntity>)

    @Query("DELETE FROM cached_f2p_games")
    suspend fun clearFreeToPlayGames()

    @Query("SELECT * FROM imported_library_games ORDER BY isMatched ASC, importedAtEpoch DESC")
    fun observeImportedLibrary(): Flow<List<ImportedLibraryGameEntity>>

    @Query("SELECT * FROM imported_library_games ORDER BY isMatched ASC, importedAtEpoch DESC")
    suspend fun getImportedLibraryOnce(): List<ImportedLibraryGameEntity>

    @Query("SELECT matchKey FROM imported_library_games")
    suspend fun getImportedLibraryKeys(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportedLibraryGamesIgnore(items: List<ImportedLibraryGameEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportedLibraryGame(item: ImportedLibraryGameEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImportedLibraryGames(items: List<ImportedLibraryGameEntity>)

    @Query("SELECT * FROM imported_library_games WHERE matchSource = :source")
    suspend fun getImportedLibraryBySource(source: String): List<ImportedLibraryGameEntity>

    @Query("DELETE FROM imported_library_games WHERE matchSource = :source")
    suspend fun deleteImportedLibraryBySource(source: String)

    @Query("DELETE FROM imported_library_games WHERE matchKey = :matchKey")
    suspend fun deleteImportedLibraryGame(matchKey: String)

    @Query("DELETE FROM imported_library_games")
    suspend fun clearImportedLibrary()

    @Query("SELECT * FROM cached_game_stores ORDER BY categoryName ASC, name ASC")
    fun observeGameStores(): Flow<List<CachedGameStoreEntity>>

    @Query("SELECT * FROM cached_game_stores ORDER BY categoryName ASC, name ASC")
    suspend fun getGameStoresOnce(): List<CachedGameStoreEntity>

    @Query("SELECT COUNT(*) FROM cached_game_stores")
    suspend fun countGameStores(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertGameStores(items: List<CachedGameStoreEntity>)

    @Query(
        "DELETE FROM cached_giveaways WHERE " +
            "LOWER(sourceName) LIKE '%gamerpower%' OR LOWER(openGiveawayUrl) LIKE '%gamerpower%' OR " +
            "LOWER(sourceName) LIKE '%freetogame%' OR LOWER(openGiveawayUrl) LIKE '%freetogame%' OR " +
            "LOWER(sourceName) LIKE '%isthereanydeal%' OR LOWER(openGiveawayUrl) LIKE '%isthereanydeal%'",
    )
    suspend fun purgeLegacyGiveaways(): Int

    @Query(
        "DELETE FROM cached_deals WHERE " +
            "LOWER(storeName) LIKE '%gamerpower%' OR LOWER(dealUrl) LIKE '%gamerpower%' OR " +
            "LOWER(storeName) LIKE '%freetogame%' OR LOWER(dealUrl) LIKE '%freetogame%' OR " +
            "LOWER(storeName) LIKE '%isthereanydeal%' OR LOWER(dealUrl) LIKE '%isthereanydeal%'",
    )
    suspend fun purgeLegacyDeals(): Int

    @Query(
        "DELETE FROM cached_f2p_games WHERE " +
            "LOWER(gameUrl) LIKE '%freetogame%' OR LOWER(profileUrl) LIKE '%freetogame%' OR " +
            "LOWER(gameUrl) LIKE '%gamerpower%' OR LOWER(profileUrl) LIKE '%gamerpower%' OR " +
            "LOWER(gameUrl) LIKE '%isthereanydeal%' OR LOWER(profileUrl) LIKE '%isthereanydeal%'",
    )
    suspend fun purgeLegacyFreeToPlayGames(): Int

    @Query(
        "DELETE FROM app_notifications WHERE " +
            "LOWER(sourceName) LIKE '%gamerpower%' OR LOWER(IFNULL(actionUrl, '')) LIKE '%gamerpower%' OR " +
            "LOWER(sourceName) LIKE '%freetogame%' OR LOWER(IFNULL(actionUrl, '')) LIKE '%freetogame%' OR " +
            "LOWER(sourceName) LIKE '%isthereanydeal%' OR LOWER(IFNULL(actionUrl, '')) LIKE '%isthereanydeal%'",
    )
    suspend fun purgeLegacyNotifications(): Int

    @Query(
        "DELETE FROM cached_game_stores WHERE " +
            "LOWER(id) LIKE '%gamerpower%' OR LOWER(name) LIKE '%gamerpower%' OR " +
            "LOWER(id) LIKE '%freetogame%' OR LOWER(name) LIKE '%freetogame%' OR " +
            "LOWER(id) LIKE '%isthereanydeal%' OR LOWER(name) LIKE '%isthereanydeal%'",
    )
    suspend fun purgeLegacyGameStores(): Int

    @Query("DELETE FROM cached_price_snapshots WHERE timestampEpoch < :cutoffEpoch")
    suspend fun purgeOldPriceSnapshots(cutoffEpoch: Long): Int
}

@Database(
    entities = [
        CachedGiveawayEntity::class,
        CachedDealEntity::class,
        CachedWishlistEntity::class,
        CachedPriceSnapshotEntity::class,
        CachedNotificationEntity::class,
        CachedFreeToPlayEntity::class,
        ImportedLibraryGameEntity::class,
        CachedGameStoreEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class OmegameDatabase : RoomDatabase() {
    abstract fun dao(): OmegameDao

    companion object {
        @Volatile
        private var instance: OmegameDatabase? = null

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE imported_library_games ADD COLUMN estimatedValueUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE imported_library_games ADD COLUMN currentPriceUsd REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE imported_library_games ADD COLUMN steamAppId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE imported_library_games ADD COLUMN playtimeHours REAL NOT NULL DEFAULT 0.0")
            }
        }

        fun getInstance(context: Context): OmegameDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    OmegameDatabase::class.java,
                    "omegame_offline_cache.db",
                )
                    .addMigrations(MIGRATION_5_6)
                    .fallbackToDestructiveMigration(true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
