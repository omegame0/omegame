package com.example

import com.example.data.repository.LibraryImportRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.charset.Charset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LibraryImportTest {

    @Test
    fun `csv parser handles headers, quoted commas, and missing store`() {
        val csv = """
            title,store
            "Divinity: Original Sin 2, Definitive Edition",Steam
            Hades,Epic Games
            Warframe,
        """.trimIndent()

        val rows = LibraryImportRepository.parseLibraryRows(csv, "my_library.csv")
        assertEquals(3, rows.size)
        assertEquals("Divinity: Original Sin 2, Definitive Edition", rows[0].title)
        assertEquals("Steam", rows[0].store)
        assertEquals("Hades", rows[1].title)
        assertEquals("Epic Games", rows[1].store)
        assertEquals("Warframe", rows[2].title)
        assertEquals("Unknown", rows[2].store)
    }

    @Test
    fun `csv parser handles BOM, excel sep directive, semicolons, and tabs`() {
        val semiCsv = "\uFEFFsep=;\nTitle;Store\nControl;Epic Games\nPortal 2;Steam"
        val semiRows = LibraryImportRepository.parseLibraryRows(semiCsv, "export.csv")
        assertEquals(2, semiRows.size)
        assertEquals("Control", semiRows[0].title)
        assertEquals("Epic Games", semiRows[0].store)

        val tsv = "name\tlauncher\nElden Ring\tSteam\nAlan Wake 2\tEpic"
        val tsvRows = LibraryImportRepository.parseLibraryRows(tsv, "games.tsv")
        assertEquals(2, tsvRows.size)
        assertEquals("Elden Ring", tsvRows[0].title)
        assertEquals("Steam", tsvRows[0].store)
        assertEquals("Alan Wake 2", tsvRows[1].title)
        assertEquals("Epic", tsvRows[1].store)
    }

    @Test
    fun `plain text lines without headers import as game titles`() {
        val text = "Hades\nElden Ring\n\nControl"
        val rows = LibraryImportRepository.parseLibraryRows(text, null)
        assertEquals(3, rows.size)
        assertEquals(listOf("Hades", "Elden Ring", "Control"), rows.map { it.title })
        assertEquals(listOf("Unknown", "Unknown", "Unknown"), rows.map { it.store })
    }

    @Test
    fun `json parser handles arrays, wrapped objects, string arrays, and case-insensitive keys`() {
        val arrayJson = """
            [
              {"title": "Cyberpunk 2077", "store": "GOG"},
              {"name": "Genshin Impact", "platform": "PC"},
              {"App_Name": "Half-Life 2", "Client": "Steam"}
            ]
        """.trimIndent()
        val arrayRows = LibraryImportRepository.parseLibraryRows(arrayJson, "lib.json")
        assertEquals(3, arrayRows.size)
        assertEquals("Cyberpunk 2077", arrayRows[0].title)
        assertEquals("GOG", arrayRows[0].store)
        assertEquals("Genshin Impact", arrayRows[1].title)
        assertEquals("PC", arrayRows[1].store)
        assertEquals("Half-Life 2", arrayRows[2].title)
        assertEquals("Steam", arrayRows[2].store)

        val wrappedJson = """{"Games": [{"title": "Portal 2", "store": "Steam"}]}"""
        val wrappedRows = LibraryImportRepository.parseLibraryRows(wrappedJson, null)
        assertEquals(1, wrappedRows.size)
        assertEquals("Portal 2", wrappedRows[0].title)
        assertEquals("Steam", wrappedRows[0].store)

        val stringArray = """["Hollow Knight", "Celeste"]"""
        val stringRows = LibraryImportRepository.parseLibraryRows(stringArray, "simple.json")
        assertEquals(2, stringRows.size)
        assertEquals(listOf("Hollow Knight", "Celeste"), stringRows.map { it.title })
    }

    @Test
    fun `decodeBytesToText handles UTF-16LE BOM`() {
        val payload = "title,store\nHades,Steam"
        val utf16Bytes = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + payload.toByteArray(Charset.forName("UTF-16LE"))
        val decoded = LibraryImportRepository.decodeBytesToText(utf16Bytes)
        val rows = LibraryImportRepository.parseLibraryRows(decoded, "utf16.csv")
        assertEquals(1, rows.size)
        assertEquals("Hades", rows[0].title)
        assertEquals("Steam", rows[0].store)
    }

    @Test
    fun `match key normalizes punctuation and case to skip duplicates`() {
        val key1 = LibraryImportRepository.buildMatchKey("The Witcher 3: Wild Hunt", "GOG.com")
        val key2 = LibraryImportRepository.buildMatchKey("the witcher 3 wild hunt!", "gog com")
        assertEquals(key1, key2)
    }
}
