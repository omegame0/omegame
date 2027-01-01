package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.OmegameThemes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.storePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "omegame_store_prefs",
)

data class StorePrefsSnapshot(
    val autoFreeWatchEnabled: Boolean = true,
    val notifyFreeGamesEnabled: Boolean = true,
    val notifyGiveawaysEnabled: Boolean = true,
    val hideClaimedDrops: Boolean = false,
    val limitedTimeOnly: Boolean = false,
    val dropSortId: String = "linked_first",
    val linkedStoreIds: Set<String> = setOf("steam", "epic", "gog"),
    val activeThemeId: String = OmegameThemes.DEFAULT_ID,
    val appLanguageCode: String = "en",
    val linkedSteamProfile: String = "",
    val lastSteamSyncEpoch: Long = 0L,
)

class StorePreferences(private val context: Context) {

    private object Keys {
        val AUTO_FREE_WATCH = booleanPreferencesKey("auto_free_watch_enabled")
        val NOTIFY_FREE_GAMES = booleanPreferencesKey("notify_free_games_enabled")
        val NOTIFY_GIVEAWAYS = booleanPreferencesKey("notify_giveaways_enabled")
        val HIDE_CLAIMED_DROPS = booleanPreferencesKey("hide_claimed_drops")
        val LIMITED_TIME_ONLY = booleanPreferencesKey("limited_time_only")
        val DROP_SORT_ID = stringPreferencesKey("drop_sort_id")
        val LINKED_STORES = stringSetPreferencesKey("linked_store_ids")
        val ACTIVE_THEME = stringPreferencesKey("active_theme_id")
        val APP_LANGUAGE = stringPreferencesKey("app_language_code")
        val LINKED_STEAM_PROFILE = stringPreferencesKey("linked_steam_profile")
        val LAST_STEAM_SYNC_EPOCH = longPreferencesKey("last_steam_sync_epoch")
    }

    val prefsFlow: Flow<StorePrefsSnapshot> = context.storePrefsDataStore.data.map { prefs ->
        StorePrefsSnapshot(
            autoFreeWatchEnabled = prefs[Keys.AUTO_FREE_WATCH] ?: true,
            notifyFreeGamesEnabled = prefs[Keys.NOTIFY_FREE_GAMES] ?: true,
            notifyGiveawaysEnabled = prefs[Keys.NOTIFY_GIVEAWAYS] ?: true,
            hideClaimedDrops = prefs[Keys.HIDE_CLAIMED_DROPS] ?: false,
            limitedTimeOnly = prefs[Keys.LIMITED_TIME_ONLY] ?: false,
            dropSortId = prefs[Keys.DROP_SORT_ID] ?: "linked_first",
            linkedStoreIds = prefs[Keys.LINKED_STORES] ?: setOf("steam", "epic", "gog"),
            activeThemeId = prefs[Keys.ACTIVE_THEME] ?: OmegameThemes.DEFAULT_ID,
            appLanguageCode = prefs[Keys.APP_LANGUAGE] ?: "en",
            linkedSteamProfile = prefs[Keys.LINKED_STEAM_PROFILE] ?: "",
            lastSteamSyncEpoch = prefs[Keys.LAST_STEAM_SYNC_EPOCH] ?: 0L,
        )
    }

    suspend fun setAutoFreeWatchEnabled(enabled: Boolean) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.AUTO_FREE_WATCH] = enabled
        }
    }

    suspend fun setNotifyFreeGamesEnabled(enabled: Boolean) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_FREE_GAMES] = enabled
        }
    }

    suspend fun setNotifyGiveawaysEnabled(enabled: Boolean) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_GIVEAWAYS] = enabled
        }
    }

    suspend fun setHideClaimedDrops(enabled: Boolean) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.HIDE_CLAIMED_DROPS] = enabled
        }
    }

    suspend fun setLimitedTimeOnly(enabled: Boolean) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.LIMITED_TIME_ONLY] = enabled
        }
    }

    suspend fun setDropSortId(sortId: String) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.DROP_SORT_ID] = sortId
        }
    }

    suspend fun setActiveThemeId(themeId: String) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_THEME] = themeId
        }
    }

    suspend fun setAppLanguageCode(code: String) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = code
        }
    }

    suspend fun toggleLinkedStore(storeId: String) {
        context.storePrefsDataStore.edit { prefs ->
            val current = (prefs[Keys.LINKED_STORES] ?: setOf("steam", "epic", "gog")).toMutableSet()
            if (storeId in current) {
                current.remove(storeId)
            } else {
                current.add(storeId)
            }
            prefs[Keys.LINKED_STORES] = current
        }
    }

    suspend fun setLinkedSteamProfile(profile: String, syncedAtEpoch: Long = System.currentTimeMillis()) {
        context.storePrefsDataStore.edit { prefs ->
            prefs[Keys.LINKED_STEAM_PROFILE] = profile.trim()
            prefs[Keys.LAST_STEAM_SYNC_EPOCH] = if (profile.isBlank()) 0L else syncedAtEpoch
        }
    }
}
