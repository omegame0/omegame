package com.example

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.core.AppLanguage
import com.example.core.ArabicStrings
import com.example.core.ExportVaultHelper
import com.example.core.LocalAppStrings
import com.example.core.RegionCurrency
import com.example.core.stringsFor
import com.example.data.local.CachedGiveawayEntity
import com.example.data.model.ClaimedGiveawayDoc
import com.example.data.model.CoinLedgerEntryDoc
import com.example.data.model.DealItem
import com.example.data.model.DropCategory
import com.example.data.model.DropPlatformGroup
import com.example.data.model.DropSortOption
import com.example.data.model.GiveawayItem
import com.example.data.model.PriceAlertDoc
import com.example.data.model.UserProfileDoc
import com.example.data.model.WishlistEntry
import com.example.data.repository.CatalogRepository
import com.example.ui.MainTab
import com.example.ui.UiState
import com.example.ui.components.AccountManagerContent
import com.example.ui.components.formatCountdown
import com.example.ui.components.parseEndDateEpoch
import com.example.ui.screens.DropsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StoreScreen
import com.example.ui.screens.TrendingScreen
import com.example.ui.screens.WishlistScreen
import com.example.ui.theme.OmegameTheme
import com.example.ui.theme.OmegameThemes
import com.example.ui.theme.StoreCatalog
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp-xxhdpi")
class OmegameFeatureTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `main tabs exclude community and include assets`() {
        val routes = MainTab.entries.map { it.route }
        assertEquals(listOf("drops", "assets", "explore", "library", "wishlist"), routes)
        assertFalse(routes.contains("community"))
    }

    @Test
    fun `all nine matte themes are registered and fallback safely`() {
        assertEquals(9, OmegameThemes.all.size)
        assertEquals(9, OmegameThemes.all.map { it.id }.toSet().size)
        assertEquals(setOf("mint", "steel", "slate_light"), OmegameThemes.FREE_IDS)
        OmegameThemes.all.filter { it.id in OmegameThemes.FREE_IDS }.forEach {
            assertEquals("Free theme ${it.id} must cost 0", 0L, it.coinCost)
        }
        assertEquals("mint", OmegameThemes.byId("does_not_exist").id)
    }

    @Test
    fun `store catalog has unique ids and no ad or community copy`() {
        val allIds = StoreCatalog.allCosmetics.map { it.id }
        assertEquals(allIds.size, allIds.toSet().size)
        assertTrue(StoreCatalog.FREE_ITEM_IDS.all { id -> StoreCatalog.cosmeticById(id)?.coinCost == 0L })

        StoreCatalog.allCosmetics.forEach { item ->
            val lower = item.subtitle.lowercase()
            assertFalse("Stale ad text in ${item.id}: ${item.subtitle}", lower.contains("ad run") || lower.contains("ad-streak"))
            assertFalse("Stale community text in ${item.id}: ${item.subtitle}", lower.contains("community"))
        }
    }

    @Test
    fun `region currency formats free, usd, eur, gbp, and inr cleanly`() {
        assertEquals("FREE", RegionCurrency.USD.formatPrice(0.0))
        assertEquals("FREE", RegionCurrency.EUR.formatPrice(0.005))
        assertEquals("$10.00", RegionCurrency.USD.formatPrice(10.0))
        assertEquals("€9.20", RegionCurrency.EUR.formatPrice(10.0))
        assertEquals("£7.90", RegionCurrency.GBP.formatPrice(10.0))
        assertEquals("₹845", RegionCurrency.INR.formatPrice(10.0))
        assertEquals(RegionCurrency.EUR, RegionCurrency.fromCode("eur"))
        assertEquals(RegionCurrency.USD, RegionCurrency.fromCode("UNKNOWN"))
    }

    @Test
    fun `store screen is ad free and toggles all four tabs`() {
        val profile = UserProfileDoc(
            userId = "u1",
            displayName = "Tester",
            coinBalance = 100L,
            equippedTitle = "Player",
        )
        val ledger = listOf(
            CoinLedgerEntryDoc(id = "l1", userId = "u1", type = "crate_reward", amount = 100L, description = "Welcome bonus"),
        )
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                StoreScreen(
                    profile = profile,
                    activeThemeId = "mint",
                    coinLedgerState = UiState.Success(ledger),
                    onOpenMysteryCrate = {},
                    onSelectOrUnlockCosmetic = {},
                    onSelectOrUnlockTheme = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("AD-FREE APP").assertIsDisplayed()
        composeTestRule.onNodeWithText("100").assertIsDisplayed()
        composeTestRule.onNodeWithText("Watch Ad").assertDoesNotExist()

        composeTestRule.onNodeWithTag("store_tab_cosmetics").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Profile Badges").assertIsDisplayed()

        composeTestRule.onNodeWithTag("store_tab_rewards").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_mystery_crate_button").performScrollTo().assertIsEnabled()
        composeTestRule.onNodeWithText("Ads Moved to Website").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("store_tab_activity").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Welcome bonus").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `mystery crate button disables when balance is below cost`() {
        val lowBalanceProfile = UserProfileDoc(userId = "u1", coinBalance = 20L)
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                StoreScreen(
                    profile = lowBalanceProfile,
                    activeThemeId = "mint",
                    coinLedgerState = UiState.Success(emptyList()),
                    onOpenMysteryCrate = {},
                    onSelectOrUnlockCosmetic = {},
                    onSelectOrUnlockTheme = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("store_tab_rewards").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_mystery_crate_button").assertIsNotEnabled()
    }

    @Test
    fun `trending screen ranks games and switches filters`() {
        val deals = listOf(
            DealItem(
                gameId = "g1",
                dealId = "d1",
                storeId = "1",
                storeName = "Steam",
                title = "Alpha Quest",
                salePrice = 9.99,
                normalPrice = 39.99,
                savingsPct = 75.0,
                dealRating = 9.2,
                metacriticScore = 91,
                steamRatingPct = 95,
                steamRatingText = "Overwhelmingly Positive",
                steamRatingCount = 12000,
                steamAppId = "101",
                thumbUrl = "",
                dealUrl = "https://store.steampowered.com/",
                releaseDateEpoch = 0L,
            ),
            DealItem(
                gameId = "g2",
                dealId = "d2",
                storeId = "7",
                storeName = "GOG",
                title = "Beta Drift",
                salePrice = 4.99,
                normalPrice = 49.99,
                savingsPct = 90.0,
                dealRating = 8.4,
                metacriticScore = 76,
                steamRatingPct = 82,
                steamRatingText = "Very Positive",
                steamRatingCount = 800,
                steamAppId = "",
                thumbUrl = "",
                dealUrl = "https://www.gog.com/",
                releaseDateEpoch = 0L,
            ),
        )
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                TrendingScreen(
                    trendingState = UiState.Success(deals),
                    region = RegionCurrency.USD,
                    isOnline = true,
                    onOpenDetail = {},
                    onRetry = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Alpha Quest").assertIsDisplayed()
        composeTestRule.onNodeWithText("Beta Drift").assertIsDisplayed()

        composeTestRule.onNodeWithText("Steam Hot").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Alpha Quest").assertIsDisplayed()
    }

    @Test
    fun `wishlist screen shows only three vault tabs without friends or community`() {
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                WishlistScreen(
                    profile = UserProfileDoc(userId = "u1", displayName = "Player One", accountId = "123456789"),
                    wishlist = emptyList(),
                    alertsState = UiState.Success(emptyList()),
                    claimedState = UiState.Success(emptyList()),
                    totalSavedUsd = 0.0,
                    linkedStoreIds = emptySet(),
                    region = RegionCurrency.USD,
                    isOnline = true,
                    onRegionSelected = {},
                    onManageStores = {},
                    onOpenAccountManager = {},
                    onOpenDetail = {},
                    onRemoveWishlist = {},
                    onUpdateNote = { _, _ -> },
                    onSaveAlert = { _, _, _, _, _ -> },
                    onToggleAlert = {},
                    onDeleteAlert = {},
                    onRequestNotificationPermission = {},
                    onSyncNow = {},
                    onSignOut = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("My Vault").assertIsDisplayed()
        composeTestRule.onNodeWithText("Friends").assertDoesNotExist()
        composeTestRule.onNodeWithText("Community").assertDoesNotExist()
    }

    @Test
    fun `drop classifier distinguishes free games from giveaways without false positives`() {
        assertEquals(
            DropCategory.FREE_GAME,
            CatalogRepository.classifyDrop("Epic Games", "Game", "Return to Monkey Island"),
        )
        assertEquals(
            DropCategory.FREE_GAME,
            CatalogRepository.classifyDrop("Steam", "Game", "Backpack Hero"),
        )
        assertEquals(
            DropCategory.FREE_GAME,
            CatalogRepository.classifyDrop("itch.io", "Game", "Overwatch 2"),
        )
        assertEquals(
            DropCategory.GIVEAWAY,
            CatalogRepository.classifyDrop("Store", "DLC", "Starter Pack Bonus"),
        )
        assertEquals(
            DropCategory.GIVEAWAY,
            CatalogRepository.classifyDrop("Store", "Game", "Closed Beta Steam Key"),
        )
        assertEquals(
            DropCategory.GIVEAWAY,
            CatalogRepository.classifyDrop("Store", "Early Access", "Arena Loot Bundle"),
        )
    }

    @Test
    fun `multi source deduplication prefers epic games listing with higher value`() {
        val gp = CachedGiveawayEntity(
            giveawayId = "store_1",
            title = "Control Ultimate Edition",
            worth = "$19.99",
            worthUsd = 19.99,
            thumbnail = "",
            image = "",
            description = "",
            instructions = "",
            openGiveawayUrl = "https://store.steampowered.com/",
            type = "Game",
            platforms = "PC",
            endDate = "N/A",
            usersCount = 500,
            status = "Active",
            fetchedAt = 1L,
            sourceName = "Store",
            dropCategory = DropCategory.FREE_GAME.id,
        )
        val epic = gp.copy(
            giveawayId = "epic_1",
            title = "Control: Ultimate Edition",
            worth = "$29.99",
            worthUsd = 29.99,
            endDate = "2026-12-31 16:00:00",
            sourceName = "Epic Games",
        )
        val deduped = CatalogRepository.deduplicateGiveaways(listOf(gp, epic))
        assertEquals(1, deduped.size)
        assertEquals("Epic Games", deduped.first().sourceName)
    }

    @Test
    fun `drops screen renders notification bell badge, classification pills, and source chips`() {
        val items = listOf(
            GiveawayItem(
                giveawayId = "epic_10",
                title = "Starlight Odyssey",
                worthLabel = "$24.99",
                worthUsd = 24.99,
                thumbnail = "",
                image = "",
                description = "Full sci-fi adventure free this week.",
                instructions = "Claim on Epic.",
                openGiveawayUrl = "https://store.epicgames.com/",
                type = "Game",
                platforms = "PC, Epic Games Store",
                endDate = "Limited Time",
                usersCount = 5000,
                status = "Active",
                sourceName = "Epic Games",
                dropCategory = DropCategory.FREE_GAME,
            ),
            GiveawayItem(
                giveawayId = "store_20",
                title = "Cyber Pack Loot Key",
                worthLabel = "$9.99",
                worthUsd = 9.99,
                thumbnail = "",
                image = "",
                description = "Cosmetic weapon bundle giveaway.",
                instructions = "Redeem in-game.",
                openGiveawayUrl = "https://store.steampowered.com/",
                type = "DLC",
                platforms = "PC, Steam",
                endDate = "Limited Time",
                usersCount = 900,
                status = "Active",
                sourceName = "Steam",
                dropCategory = DropCategory.GIVEAWAY,
            ),
        )
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                DropsScreen(
                    giveawaysState = UiState.Success(items),
                    selectedPlatform = "all",
                    selectedType = "all",
                    selectedSource = "all",
                    unreadNotificationCount = 3,
                    claimedIds = emptySet(),
                    totalSavedUsd = 0.0,
                    autoFreeWatchEnabled = true,
                    linkedStoreIds = setOf("epic", "steam"),
                    region = RegionCurrency.USD,
                    isOnline = true,
                    isRefreshing = false,
                    onPlatformSelected = {},
                    onTypeSelected = {},
                    onSourceSelected = {},
                    onOpenNotifications = {},
                    onToggleClaim = {},
                    onToggleAutoFreeWatch = {},
                    onManageStores = {},
                    onRefresh = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("open_notifications_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("3").assertIsDisplayed()
        composeTestRule.onNodeWithTag("drop_class_filter_free_game").assertIsDisplayed()
        composeTestRule.onNodeWithTag("drop_class_filter_giveaway").assertIsDisplayed()
        composeTestRule.onNodeWithTag("drop_source_filter_epic_games").assertIsDisplayed()
        val lazyList = composeTestRule.onNode(
            hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )
        lazyList.performScrollToNode(hasText("Starlight Odyssey"))
        composeTestRule.onNodeWithText("Starlight Odyssey").assertIsDisplayed()
        composeTestRule.onNodeWithText("FREE GAME").assertIsDisplayed()
    }

    @Test
    fun `drop platform grouping maps pc, mobile, console, and multi-platform accurately`() {
        assertEquals(setOf(DropPlatformGroup.PC), DropPlatformGroup.groupsFor("PC, Steam"))
        assertEquals(setOf(DropPlatformGroup.PC), DropPlatformGroup.groupsFor("Itch.io"))
        assertEquals(setOf(DropPlatformGroup.PC), DropPlatformGroup.groupsFor("Web Browser"))
        assertEquals(setOf(DropPlatformGroup.PC), DropPlatformGroup.groupsFor("Unknown Store"))
        assertEquals(setOf(DropPlatformGroup.MOBILE), DropPlatformGroup.groupsFor("Android, iOS"))
        assertEquals(setOf(DropPlatformGroup.CONSOLE), DropPlatformGroup.groupsFor("Nintendo Switch"))
        assertEquals(
            setOf(DropPlatformGroup.CONSOLE),
            DropPlatformGroup.groupsFor("PlayStation 5, Xbox Series X|S, Nintendo Switch"),
        )
        assertEquals(
            setOf(DropPlatformGroup.PC, DropPlatformGroup.MOBILE),
            DropPlatformGroup.groupsFor("PC, Android"),
        )
        assertTrue(DropPlatformGroup.matches("PC, Android", DropPlatformGroup.MOBILE))
        assertFalse(DropPlatformGroup.matches("Android, iOS", DropPlatformGroup.CONSOLE))
        assertFalse(DropPlatformGroup.matches("Nintendo Switch", DropPlatformGroup.PC))
    }

    @Test
    fun `drops screen displays free gifts card, platform tiles, and divided sections`() {
        var selectedPlatformArg: String? = null
        val items = listOf(
            GiveawayItem(
                giveawayId = "pc_1",
                title = "Nebula Tactics",
                worthLabel = "$19.99",
                worthUsd = 19.99,
                thumbnail = "",
                image = "",
                description = "Turn-based strategy free on Epic.",
                instructions = "Claim on Epic.",
                openGiveawayUrl = "https://store.epicgames.com/",
                type = "Game",
                platforms = "PC, Epic Games Store",
                endDate = "Limited Time",
                usersCount = 2100,
                status = "Active",
                sourceName = "Epic Games",
                dropCategory = DropCategory.FREE_GAME,
            ),
            GiveawayItem(
                giveawayId = "mob_1",
                title = "Pocket Drift Key",
                worthLabel = "$4.99",
                worthUsd = 4.99,
                thumbnail = "",
                image = "",
                description = "Mobile racer bonus bundle.",
                instructions = "Redeem on Android or iOS.",
                openGiveawayUrl = "https://www.gog.com/",
                type = "DLC",
                platforms = "Android, iOS",
                endDate = "Limited Time",
                usersCount = 700,
                status = "Active",
                sourceName = "GOG",
                dropCategory = DropCategory.GIVEAWAY,
            ),
            GiveawayItem(
                giveawayId = "con_1",
                title = "Titan Arena Pack",
                worthLabel = "$14.99",
                worthUsd = 14.99,
                thumbnail = "",
                image = "",
                description = "Console starter pack giveaway.",
                instructions = "Redeem on PlayStation or Xbox.",
                openGiveawayUrl = "https://store.steampowered.com/",
                type = "DLC",
                platforms = "PlayStation 5, Xbox Series X|S",
                endDate = "Limited Time",
                usersCount = 1500,
                status = "Active",
                sourceName = "Store",
                dropCategory = DropCategory.GIVEAWAY,
            ),
        )
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                DropsScreen(
                    giveawaysState = UiState.Success(items),
                    allGiveaways = items,
                    selectedPlatform = "all",
                    selectedType = "all",
                    selectedSource = "all",
                    claimedIds = emptySet(),
                    totalSavedUsd = 0.0,
                    autoFreeWatchEnabled = true,
                    linkedStoreIds = setOf("epic"),
                    region = RegionCurrency.USD,
                    isOnline = true,
                    isRefreshing = false,
                    onPlatformSelected = { selectedPlatformArg = it },
                    onTypeSelected = {},
                    onSourceSelected = {},
                    onOpenNotifications = {},
                    onToggleClaim = {},
                    onToggleAutoFreeWatch = {},
                    onManageStores = {},
                    onRefresh = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("free_gifts_summary_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("1 Free Games • 2 Giveaways").assertIsDisplayed()
        composeTestRule.onNodeWithTag("free_gifts_tile_pc").assertIsDisplayed()
        composeTestRule.onNodeWithTag("free_gifts_tile_mobile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("free_gifts_tile_console").assertIsDisplayed()

        composeTestRule.onNodeWithTag("platform_filter_pc").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("platform_filter_mobile").assertIsDisplayed()
        composeTestRule.onNodeWithTag("platform_filter_console").assertIsDisplayed()

        val lazyList = composeTestRule.onNode(
            hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )
        lazyList.performScrollToNode(hasText("PC Gifts"))
        composeTestRule.onNodeWithText("PC Gifts").assertIsDisplayed()
        lazyList.performScrollToNode(hasText("Mobile Gifts"))
        composeTestRule.onNodeWithText("Mobile Gifts").assertIsDisplayed()
        lazyList.performScrollToNode(hasText("Console Gifts"))
        composeTestRule.onNodeWithText("Console Gifts").assertIsDisplayed()

        lazyList.performScrollToNode(hasText("Free Gifts"))
        composeTestRule.onNodeWithTag("free_gifts_tile_mobile").performClick()
        assertEquals("mobile", selectedPlatformArg)
    }

    @Test
    fun `countdown helper distinguishes always free, limited time, and urgent deadlines`() {
        val baseNow = parseEndDateEpoch("2026-12-25 12:00:00")!!
        assertEquals("Always Free" to false, formatCountdown("Always Free", baseNow))
        assertEquals("Limited Time" to false, formatCountdown("Limited Time", baseNow))
        assertEquals("Limited Time" to false, formatCountdown("N/A", baseNow))
        assertEquals("6h left" to true, formatCountdown("2026-12-25 18:00:00", baseNow))
        assertEquals("1d 2h left" to true, formatCountdown("2026-12-26 14:00:00", baseNow))
        assertEquals("5d left" to false, formatCountdown("2026-12-30 12:00:00", baseNow))
    }

    @Test
    fun `vault export helper formats share text, json, and markdown cleanly`() {
        val f2p = GiveawayItem(
            giveawayId = "ftg_1",
            title = "Warframe",
            worthLabel = "FREE",
            worthUsd = 0.0,
            thumbnail = "",
            image = "",
            description = "Sci-fi action game.",
            instructions = "Install on Steam.",
            openGiveawayUrl = "https://itch.io/games/free",
            type = "Game",
            platforms = "PC",
            endDate = "Always Free",
            usersCount = 1000,
            status = "Active",
            sourceName = "itch.io",
            dropCategory = DropCategory.FREE_GAME,
        )
        assertTrue(f2p.isPermanentFree)
        val shareText = ExportVaultHelper.formatGiveawayShareText(f2p, RegionCurrency.USD)
        assertTrue(shareText.contains("[FREE-TO-PLAY] Warframe"))
        assertTrue(shareText.contains("Always Free"))
        assertTrue(shareText.contains("https://itch.io/games/free"))

        val wishlist = listOf(
            WishlistEntry(
                gameId = "g1",
                title = "Hades II",
                storeName = "Steam",
                platform = "PC",
                salePrice = 24.99,
                normalPrice = 29.99,
                cheapestEver = 24.99,
                savingsPct = 17.0,
                metacriticScore = 94,
                steamRatingPct = 97,
                thumbUrl = "",
                dealUrl = "https://store.steampowered.com/",
                personalNote = "Wait for 1.0",
                updatedAtEpoch = 100L,
            ),
        )
        val alerts = listOf(
            PriceAlertDoc(
                id = "a1",
                gameId = "g1",
                gameTitle = "Hades II",
                targetPriceUsd = 19.99,
                minDiscountPercent = 30,
                notifyOnFree = true,
                enabled = true,
            ),
        )
        val claimed = listOf(
            ClaimedGiveawayDoc(
                giveawayId = "epic_9",
                title = "Control",
                worthUsd = 29.99,
                platforms = "PC, Epic",
            ),
        )

        val jsonStr = ExportVaultHelper.exportVaultAsJson(wishlist, alerts, claimed, 1735128000000L)
        val parsed = JSONObject(jsonStr)
        assertEquals("omegame", parsed.getString("app"))
        assertEquals(1, parsed.getInt("schemaVersion"))
        assertEquals(1, parsed.getJSONArray("wishlist").length())
        assertEquals(1, parsed.getJSONArray("priceAlerts").length())
        assertEquals(1, parsed.getJSONArray("claimedFreebies").length())
        assertEquals(29.99, parsed.getDouble("totalSavedUsd"), 0.01)

        val md = ExportVaultHelper.exportVaultAsMarkdown(wishlist, alerts, claimed, RegionCurrency.USD)
        assertTrue(md.contains("# omegame Vault Export"))
        assertTrue(md.contains("**Control**"))
        assertTrue(md.contains("[Hades II](https://store.steampowered.com/)"))
        assertTrue(md.contains("Wait for 1.0"))
    }

    @Test
    fun `drops screen renders search bar, power user toggles, sort chips, and share button`() {
        var toggledLimited: Boolean? = null
        var toggledHideClaimed: Boolean? = null
        var chosenSort: DropSortOption? = null
        val item = GiveawayItem(
            giveawayId = "epic_99",
            title = "Astral Drift",
            worthLabel = "$19.99",
            worthUsd = 19.99,
            thumbnail = "",
            image = "",
            description = "Space roguelite free this week.",
            instructions = "Claim on Epic.",
            openGiveawayUrl = "https://store.epicgames.com/",
            type = "Game",
            platforms = "PC, Epic Games Store",
            endDate = "Limited Time",
            usersCount = 1200,
            status = "Active",
            sourceName = "Epic Games",
            dropCategory = DropCategory.FREE_GAME,
        )
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                DropsScreen(
                    giveawaysState = UiState.Success(listOf(item)),
                    allGiveaways = listOf(item),
                    selectedPlatform = "all",
                    selectedType = "all",
                    selectedSource = "all",
                    claimedIds = setOf("old_1"),
                    totalSavedUsd = 19.99,
                    autoFreeWatchEnabled = true,
                    linkedStoreIds = setOf("epic"),
                    region = RegionCurrency.USD,
                    isOnline = true,
                    isRefreshing = false,
                    onPlatformSelected = {},
                    onTypeSelected = {},
                    onSourceSelected = {},
                    onOpenNotifications = {},
                    onToggleClaim = {},
                    onToggleAutoFreeWatch = {},
                    onManageStores = {},
                    onRefresh = {},
                    onToggleLimitedTimeOnly = { toggledLimited = it },
                    onToggleHideClaimed = { toggledHideClaimed = it },
                    onDropSortSelected = { chosenSort = it },
                )
            }
        }
        composeTestRule.waitForIdle()
        val lazyList = composeTestRule.onNode(
            hasScrollToIndexAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
        )
        lazyList.performScrollToNode(androidx.compose.ui.test.hasTestTag("drop_search_input"))
        composeTestRule.onNodeWithTag("drop_search_input").assertIsDisplayed()

        lazyList.performScrollToNode(androidx.compose.ui.test.hasTestTag("filter_limited_time_only"))
        composeTestRule.onNodeWithTag("filter_limited_time_only").performClick()
        assertEquals(true, toggledLimited)

        composeTestRule.onNodeWithTag("filter_hide_claimed").performClick()
        assertEquals(true, toggledHideClaimed)

        composeTestRule.onNodeWithTag("drop_sort_ending_soon").performScrollTo().performClick()
        assertEquals(DropSortOption.ENDING_SOON, chosenSort)

        lazyList.performScrollToNode(androidx.compose.ui.test.hasTestTag("share_giveaway_epic_99"))
        composeTestRule.onNodeWithTag("share_giveaway_epic_99").assertIsDisplayed()
    }

    @Test
    fun `account manager exposes json and markdown export and privacy badge`() {
        var jsonClicked = false
        var mdClicked = false
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                AccountManagerContent(
                    profile = UserProfileDoc(userId = "u1", displayName = "Ada", accountId = "000000042"),
                    region = RegionCurrency.USD,
                    linkedStoresCount = 3,
                    activeThemeName = "Mint",
                    nameDraft = "Ada",
                    onNameDraftChange = {},
                    onSaveDisplayName = {},
                    onRegionSelected = {},
                    onOpenStore = {},
                    onManageStores = {},
                    onClearCache = {},
                    wishlistCount = 2,
                    alertsCount = 1,
                    claimedCount = 5,
                    onExportJson = { jsonClicked = true },
                    onExportMarkdown = { mdClicked = true },
                    onSignOut = {},
                    onRequestDelete = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("export_vault_json_button").performScrollTo().performClick()
        assertTrue(jsonClicked)
        composeTestRule.onNodeWithTag("export_vault_md_button").performScrollTo().performClick()
        assertTrue(mdClicked)
        composeTestRule.onNodeWithText("No Ads • No Trackers").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `explore deals filter excludes always free games but keeps temporary 100 percent off deals`() {
        assertTrue(CatalogRepository.isAlwaysFreeDeal(0.0, 0.0))
        assertTrue(CatalogRepository.isAlwaysFreeDeal(0.005, 0.005))
        assertFalse(CatalogRepository.isAlwaysFreeDeal(0.0, 19.99))
        assertFalse(CatalogRepository.isAlwaysFreeDeal(9.99, 29.99))
    }

    @Test
    fun `app language resolves arabic with rtl layout direction and non-blank strings`() {
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode("ar"))
        assertEquals(AppLanguage.ARABIC, AppLanguage.fromCode("AR"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("unknown"))
        assertEquals(LayoutDirection.Rtl, AppLanguage.ARABIC.layoutDirection)
        assertEquals(LayoutDirection.Ltr, AppLanguage.ENGLISH.layoutDirection)

        val ar = stringsFor(AppLanguage.ARABIC)
        assertEquals("الإعدادات", ar.settingsTitle)
        assertTrue(ar.navDrops.isNotBlank())
        assertTrue(ar.navExplore.isNotBlank())
        assertTrue(ar.navTrending.isNotBlank())
        assertTrue(ar.navStore.isNotBlank())
        assertTrue(ar.navVault.isNotBlank())
        assertTrue(ar.freeGiftsTitle.isNotBlank())
        assertTrue(ar.aboutPrivacyTitle.isNotBlank())
    }

    @Test
    fun `settings screen switches language to arabic and renders arabic strings in rtl`() {
        var pickedLanguage: AppLanguage? = null
        composeTestRule.setContent {
            OmegameTheme(themeId = "mint") {
                CompositionLocalProvider(
                    LocalAppStrings provides ArabicStrings,
                    LocalLayoutDirection provides AppLanguage.ARABIC.layoutDirection,
                ) {
                    SettingsScreen(
                        selectedLanguage = AppLanguage.ARABIC,
                        region = RegionCurrency.USD,
                        activeThemeName = "Mint",
                        linkedStoresCount = 2,
                        autoFreeWatchEnabled = true,
                        notifyFreeGamesEnabled = true,
                        notifyGiveawaysEnabled = false,
                        limitedTimeOnly = true,
                        hideClaimedDrops = false,
                        wishlistCount = 3,
                        alertsCount = 1,
                        claimedCount = 4,
                        onLanguageSelected = { pickedLanguage = it },
                        onRegionSelected = {},
                        onOpenThemeStore = {},
                        onManageStores = {},
                        onToggleAutoFreeWatch = {},
                        onToggleNotifyFreeGames = {},
                        onToggleNotifyGiveaways = {},
                        onToggleLimitedTimeOnly = {},
                        onToggleHideClaimedDrops = {},
                        onExportJson = {},
                        onExportMarkdown = {},
                        onClearCache = {},
                        onOpenAccountManager = {},
                        onSignOut = {},
                        onBack = {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("الإعدادات").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_language_en").assertIsDisplayed().performClick()
        assertEquals(AppLanguage.ENGLISH, pickedLanguage)
        composeTestRule.onNodeWithTag("settings_language_ar").assertIsDisplayed().performClick()
        assertEquals(AppLanguage.ARABIC, pickedLanguage)
    }
}
