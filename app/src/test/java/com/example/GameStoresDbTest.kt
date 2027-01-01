package com.example

import com.example.core.LinkedStoreCatalog
import com.example.data.repository.CatalogRepository
import com.example.data.repository.LibraryImportRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameStoresDbTest {

    @Test
    fun seedGameStores_containsAll38OfficialStoresWithNoAggregatorIcons() {
        val seed = CatalogRepository.buildSeedGameStores(now = 1_000L)
        assertEquals(38, seed.size)
        assertTrue(seed.all { it.iconUrl == null })
        assertTrue(seed.all { it.source == "official" })
    }

    @Test
    fun seedGameStores_preservesAllLinkableStoreIds() {
        val seed = CatalogRepository.buildSeedGameStores(now = 1_000L)
        val seededLinkIds = seed.filter { it.isLinkable }.mapNotNull { it.linkedStoreId }.toSet()
        val expectedLinkIds = LinkedStoreCatalog.stores.map { it.id }.toSet()
        assertEquals(expectedLinkIds, seededLinkIds)

        val ps = seed.firstOrNull { it.id == "ps" }
        assertNotNull(ps)
        assertEquals("playstation", ps?.linkedStoreId)

        val sw = seed.firstOrNull { it.id == "switch" }
        assertNotNull(sw)
        assertEquals("nintendo", sw?.linkedStoreId)

        val steam = seed.firstOrNull { it.id == "steam" }
        assertNotNull(steam)
        assertNull(steam?.iconUrl)
    }

    @Test
    fun resolveCanonicalStoreName_normalizesAliasesFromDb() {
        val seed = CatalogRepository.buildSeedGameStores(now = 1_000L)
        assertEquals("Green Man Gaming", LibraryImportRepository.resolveCanonicalStoreName("gmg", seed))
        assertEquals("Epic Games Store", LibraryImportRepository.resolveCanonicalStoreName("Epic", seed))
        assertEquals("PlayStation Store", LibraryImportRepository.resolveCanonicalStoreName("ps5", seed))
        assertEquals("Nintendo eShop", LibraryImportRepository.resolveCanonicalStoreName("switch", seed))
        assertEquals("Custom Store", LibraryImportRepository.resolveCanonicalStoreName("Custom Store", seed))
        assertEquals("Unknown", LibraryImportRepository.resolveCanonicalStoreName("   ", seed))
    }
}
