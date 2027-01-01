package com.example

import com.example.core.RegionCurrency
import com.example.data.model.ClaimedGiveawayDoc
import com.example.data.model.ImportedLibraryGame
import com.example.data.model.WishlistEntry
import com.example.ui.components.LibrarySortMode
import com.example.ui.components.LibrarySourceType
import com.example.ui.components.buildLibraryShowcaseItems
import com.example.ui.components.buildShareableLibraryText
import com.example.ui.components.extractSteamAppId
import com.example.ui.components.resolveHighResCoverCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanCoverTest {

    @Test
    fun extractSteamAppId_prefersExplicitDigitsThenUrl() {
        assertEquals(
            "1245620",
            extractSteamAppId(
                rawUrl = "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/999/capsule_sm_120.jpg",
                steamAppId = "1245620",
            ),
        )
        assertEquals(
            "1091500",
            extractSteamAppId(
                rawUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/1091500/capsule_sm_120.jpg",
                steamAppId = "",
            ),
        )
        assertNull(extractSteamAppId("https://cdn.epicgames.com/art/cover.jpg", ""))
    }

    @Test
    fun resolveHighResCoverCandidates_upgradesSteamThumbnailOrder() {
        val portrait = resolveHighResCoverCandidates(
            rawUrl = "http://cdn.cloudflare.steamstatic.com/steam/apps/1091500/capsule_sm_120.jpg",
            preferLandscape = false,
        )
        assertEquals(
            "https://cdn.cloudflare.steamstatic.com/steam/apps/1091500/library_600x900.jpg",
            portrait[0],
        )
        assertEquals(
            "https://cdn.cloudflare.steamstatic.com/steam/apps/1091500/header.jpg",
            portrait[1],
        )
        assertEquals(
            "https://cdn.cloudflare.steamstatic.com/steam/apps/1091500/capsule_sm_120.jpg",
            portrait[2],
        )

        val landscape = resolveHighResCoverCandidates(
            rawUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/1091500/capsule_sm_120.jpg",
            preferLandscape = true,
        )
        assertEquals(
            "https://cdn.cloudflare.steamstatic.com/steam/apps/1091500/header.jpg",
            landscape[0],
        )
        assertEquals(
            "https://cdn.cloudflare.steamstatic.com/steam/apps/1091500/library_600x900.jpg",
            landscape[1],
        )
    }

    @Test
    fun buildLibraryShowcaseItems_deduplicatesByTitleAndSorts() {
        val claimed = listOf(
            ClaimedGiveawayDoc(
                giveawayId = "g1",
                title = "Control",
                platforms = "PC, Epic Games Store",
                worthUsd = 29.99,
            ),
        )
        val imported = listOf(
            ImportedLibraryGame(
                matchKey = "control_steam",
                title = "Control",
                store = "Steam",
                coverUrl = "",
                genre = "Action",
                description = "",
                releaseDate = "2019",
                matchSource = "Store Catalog",
                externalUrl = "",
                isMatched = true,
                importedAtEpoch = 500L,
            ),
            ImportedLibraryGame(
                matchKey = "hades_steam",
                title = "Hades",
                store = "Steam",
                coverUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/1145360/capsule_sm_120.jpg",
                genre = "Roguelike",
                description = "",
                releaseDate = "2020",
                matchSource = "Store Catalog",
                externalUrl = "",
                isMatched = true,
                importedAtEpoch = 900L,
            ),
        )
        val wishlist = listOf(
            WishlistEntry(
                gameId = "w1",
                title = "Alan Wake 2",
                storeName = "Epic Games",
                platform = "PC",
                salePrice = 39.99,
                normalPrice = 49.99,
                cheapestEver = 34.99,
                savingsPct = 20.0,
                metacriticScore = 89,
                steamRatingPct = 0,
                thumbUrl = "",
                dealUrl = "",
                personalNote = "",
                updatedAtEpoch = 300L,
            ),
        )

        val alpha = buildLibraryShowcaseItems(claimed, imported, wishlist, sortMode = LibrarySortMode.TITLE_ASC)
        assertEquals(3, alpha.size)
        assertEquals(listOf("Alan Wake 2", "Control", "Hades"), alpha.map { it.title })
        assertEquals(LibrarySourceType.CLAIMED, alpha.first { it.title == "Control" }.source)
        assertEquals("1145360", alpha.first { it.title == "Hades" }.steamAppId)

        val byValue = buildLibraryShowcaseItems(claimed, imported, wishlist, sortMode = LibrarySortMode.TOP_VALUE)
        assertEquals("Alan Wake 2", byValue.first().title)

        val shareText = buildShareableLibraryText("Alex", alpha, 29.99, RegionCurrency.USD)
        assertTrue(shareText.contains("Alex's omegame Library (3 games)"))
        assertTrue(shareText.contains("Control"))
    }
}
