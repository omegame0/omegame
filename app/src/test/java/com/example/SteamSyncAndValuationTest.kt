package com.example

import com.example.core.PlatformCatalog
import com.example.core.RegionCurrency
import com.example.data.model.ImportedLibraryGame
import com.example.data.remote.SteamLibraryApi
import com.example.data.remote.SteamProfileRef
import com.example.data.repository.LibraryImportRepository
import com.example.ui.components.buildShareableLibraryText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SteamSyncAndValuationTest {

    @Test
    fun `parseSteamProfileInput handles id64, vanity handle, and full urls`() {
        assertEquals(
            SteamProfileRef.SteamId64("76561198000000000"),
            SteamLibraryApi.parseSteamProfileInput("76561198000000000"),
        )
        assertEquals(
            SteamProfileRef.SteamId64("76561198000000000"),
            SteamLibraryApi.parseSteamProfileInput("https://steamcommunity.com/profiles/76561198000000000/games"),
        )
        assertEquals(
            SteamProfileRef.Vanity("gabelogannewell"),
            SteamLibraryApi.parseSteamProfileInput("https://steamcommunity.com/id/gabelogannewell/"),
        )
        assertEquals(
            SteamProfileRef.Vanity("cool_player-1"),
            SteamLibraryApi.parseSteamProfileInput("cool_player-1"),
        )
        assertNull(SteamLibraryApi.parseSteamProfileInput("   "))
    }

    @Test
    fun `parseSteamGamesXml extracts appId, title, playtime, and high-res cover`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <gamesList>
              <steamID64>76561198000000000</steamID64>
              <games>
                <game>
                  <appID>1145360</appID>
                  <name><![CDATA[Hades]]></name>
                  <hoursOnRecord>42.5</hoursOnRecord>
                </game>
                <game>
                  <appID>620</appID>
                  <name>Portal 2</name>
                  <hoursOnRecord>12.0</hoursOnRecord>
                </game>
              </games>
            </gamesList>
        """.trimIndent()

        val games = SteamLibraryApi.parseSteamGamesXml(xml)
        assertEquals(2, games.size)
        assertEquals("1145360", games[0].appId)
        assertEquals("Hades", games[0].title)
        assertEquals(42.5, games[0].playtimeHours, 0.01)
        assertEquals(
            "https://cdn.cloudflare.steamstatic.com/steam/apps/1145360/library_600x900.jpg",
            games[0].coverUrl,
        )
        assertEquals("620", games[1].appId)
        assertEquals("Portal 2", games[1].title)
    }

    @Test
    fun `calculateLibraryValuation sums claimed and imported values cleanly`() {
        val imported = listOf(
            ImportedLibraryGame(
                matchKey = "hades::steam",
                title = "Hades",
                store = "Steam",
                coverUrl = "",
                genre = "",
                description = "",
                releaseDate = "",
                matchSource = "Steam Live",
                externalUrl = "",
                isMatched = true,
                importedAtEpoch = 1L,
                estimatedValueUsd = 24.99,
                currentPriceUsd = 9.99,
                steamAppId = "1145360",
                playtimeHours = 30.0,
            ),
            ImportedLibraryGame(
                matchKey = "cyberpunk2077::gog",
                title = "Cyberpunk 2077",
                store = "GOG",
                coverUrl = "",
                genre = "",
                description = "",
                releaseDate = "",
                matchSource = "Store Catalog",
                externalUrl = "",
                isMatched = true,
                importedAtEpoch = 2L,
                estimatedValueUsd = 59.99,
                currentPriceUsd = 29.99,
                steamAppId = "",
                playtimeHours = 0.0,
            ),
            ImportedLibraryGame(
                matchKey = "warframe::steam",
                title = "Warframe",
                store = "Steam",
                coverUrl = "",
                genre = "Shooter",
                description = "",
                releaseDate = "",
                matchSource = "Steam Store",
                externalUrl = "",
                isMatched = true,
                importedAtEpoch = 3L,
                estimatedValueUsd = 0.0,
                currentPriceUsd = 0.0,
                steamAppId = "230410",
                playtimeHours = 10.5,
            ),
        )

        val valuation = LibraryImportRepository.calculateLibraryValuation(
            claimedValueUsd = 45.00,
            importedGames = imported,
        )
        assertEquals(84.98, valuation.importedValueUsd, 0.01)
        assertEquals(39.98, valuation.importedCurrentValueUsd, 0.01)
        assertEquals(45.00, valuation.claimedValueUsd, 0.01)
        assertEquals(129.98, valuation.totalValueUsd, 0.01)
        assertEquals(2, valuation.pricedImportedCount)
        assertEquals(3, valuation.totalImportedCount)
        assertEquals(2, valuation.steamSyncedCount)
        assertEquals(40.5, valuation.totalPlaytimeHours, 0.01)

        val shared = buildShareableLibraryText(
            displayName = "Alex",
            items = emptyList(),
            totalSavedUsd = 45.00,
            region = RegionCurrency.USD,
            importedValueUsd = 84.98,
        )
        assertTrue(shared.contains("Total Library Value: $129.98"))
        assertTrue(shared.contains("Imported Games Value: $84.98"))
        assertTrue(shared.contains("Claimed Free Value: $45.00"))
    }

    @Test
    fun `parseSteamGamesHtml parses data-profile-gameslist escaped json`() {
        val html = """
            <html>
            <body>
            <div id="gameslist_config" data-profile-gameslist="{&quot;rgGames&quot;:[{&quot;appid&quot;:1145360,&quot;name&quot;:&quot;Hades&quot;,&quot;hours_forever&quot;:&quot;12.4&quot;},{&quot;appid&quot;:620,&quot;name&quot;:&quot;Portal 2&quot;,&quot;playtime_forever&quot;:120}]}"></div>
            </body>
            </html>
        """.trimIndent()

        val games = SteamLibraryApi.parseSteamGamesPayload(html)
        assertEquals(2, games.size)
        assertEquals("1145360", games[0].appId)
        assertEquals("Hades", games[0].title)
        assertEquals(12.4, games[0].playtimeHours, 0.01)
        assertEquals("620", games[1].appId)
        assertEquals("Portal 2", games[1].title)
        assertEquals(2.0, games[1].playtimeHours, 0.01)
    }

    @Test
    fun `parseSteamGamesHtml parses legacy rgGames script variable`() {
        val html = """
            <html>
            <script>
            var rgGames = [{"appid":1091500,"name":"Cyberpunk 2077","hours_forever":"1,024.5"}];
            </script>
            </html>
        """.trimIndent()

        val games = SteamLibraryApi.parseSteamGamesHtml(html)
        assertEquals(1, games.size)
        assertEquals("1091500", games[0].appId)
        assertEquals("Cyberpunk 2077", games[0].title)
        assertEquals(1024.5, games[0].playtimeHours, 0.01)
    }

    @Test
    fun `buildDirectStoreUrl builds official URLs and sanitizeStoreUrl preserves exact deal redirect`() {
        val steamDirect = PlatformCatalog.buildDirectStoreUrl(
            storeId = "1",
            gameTitle = "Hades",
            steamAppId = "1145360",
            storeName = "Steam",
        )
        assertEquals("https://store.steampowered.com/app/1145360/", steamDirect)

        val epicDirect = PlatformCatalog.buildDirectStoreUrl(
            storeId = "25",
            gameTitle = "Alan Wake 2",
            steamAppId = "",
            storeName = "Epic Games Store",
        )
        assertTrue(epicDirect.contains("epicgames.com"))
        assertFalse(epicDirect.contains("cheapshark.com"))

        val preservedRedirect = PlatformCatalog.sanitizeStoreUrl(
            rawUrl = "https://www.cheapshark.com/redirect?dealID=abc123",
            storeId = "1",
            gameTitle = "Hades",
            steamAppId = "1145360",
            storeName = "Steam",
        )
        assertEquals("https://www.cheapshark.com/redirect?dealID=abc123", preservedRedirect)

        val blankFallback = PlatformCatalog.sanitizeStoreUrl(
            rawUrl = "",
            storeId = "1",
            gameTitle = "Hades",
            steamAppId = "1145360",
            storeName = "Steam",
        )
        assertEquals("https://store.steampowered.com/app/1145360/", blankFallback)

        val keptOfficial = PlatformCatalog.sanitizeStoreUrl(
            rawUrl = "https://www.gog.com/en/game/the_witcher_3",
            storeId = "7",
            gameTitle = "The Witcher 3",
            storeName = "GOG",
        )
        assertEquals("https://www.gog.com/en/game/the_witcher_3", keptOfficial)
    }
}

