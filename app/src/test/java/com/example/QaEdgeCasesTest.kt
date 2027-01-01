package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.AppReleaseInfo
import com.example.core.AppUpdateManager
import com.example.core.EpicSessionTokens
import com.example.core.EpicTokenStore
import com.example.core.TokenCipher
import com.example.data.local.CachedGiveawayEntity
import com.example.data.remote.EpicLibraryClient
import com.example.data.remote.SteamLibraryApi
import com.example.data.remote.SteamProfileRef
import com.example.data.repository.CatalogRepository
import com.example.ui.components.formatCountdown
import com.example.ui.components.parseEndDateEpoch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QaEdgeCasesTest {

    // --- AppUpdateManager ---

    @Test
    fun appUpdate_versionTagParsing_distinguishesPatchAndPreventsOverflow() {
        assertEquals(201, AppUpdateManager.extractVersionCodeFromTag("v2.1"))
        assertEquals(12, AppUpdateManager.extractVersionCodeFromTag("build-12"))
        val v123 = AppUpdateManager.extractVersionCodeFromTag("v1.2.3")
        val v124 = AppUpdateManager.extractVersionCodeFromTag("v1.2.4")
        assertTrue("Patch version must advance versionCode ($v123 vs $v124)", v124 > v123)
        assertEquals(0, AppUpdateManager.extractVersionCodeFromTag("v99999999.1"))
        assertEquals(0, AppUpdateManager.extractVersionCodeFromTag("-5"))
        assertEquals(0, AppUpdateManager.extractVersionCodeFromTag("release-beta"))
        assertEquals(0, AppUpdateManager.extractVersionCodeFromTag("   "))
    }

    @Test
    fun appUpdate_isAllowedApkUrl_blocksSpoofsAndNonHttps() {
        assertTrue(AppUpdateManager.isAllowedApkUrl("https://github.com/org/repo/releases/download/v1/app.apk"))
        assertTrue(AppUpdateManager.isAllowedApkUrl("https://objects.githubusercontent.com/some/path.apk"))
        assertTrue(AppUpdateManager.isAllowedApkUrl("https://dheekerrx-prog.github.io/omegames/app.apk"))
        assertFalse(AppUpdateManager.isAllowedApkUrl("https://omegame.netlify.app/app.apk"))

        assertFalse(AppUpdateManager.isAllowedApkUrl("http://github.com/org/repo/releases/download/v1/app.apk"))
        assertFalse(AppUpdateManager.isAllowedApkUrl("https://github.com.evil.com/app.apk"))
        assertFalse(AppUpdateManager.isAllowedApkUrl("javascript:alert(1)"))
        assertFalse(AppUpdateManager.isAllowedApkUrl(""))
        assertFalse(AppUpdateManager.isAllowedApkUrl("https://evil.example/لعبة.apk"))
    }

    @Test
    fun appUpdate_parseGitHubReleaseJson_handlesMalformedAndMissingAssets() {
        assertNull(AppUpdateManager.parseGitHubReleaseJson("{not json"))
        assertNull(AppUpdateManager.parseGitHubReleaseJson("""{"tag_name":"v1.2.3"}"""))
        assertNull(
            AppUpdateManager.parseGitHubReleaseJson(
                """{"tag_name":"v1.2.3","assets":[{"name":"app.apk","browser_download_url":"https://evil.com/app.apk"}]}""",
            ),
        )
        val ok = AppUpdateManager.parseGitHubReleaseJson(
            """{"tag_name":"v1.2.3","body":"Notes","assets":[{"name":"omegame.apk","browser_download_url":"https://github.com/a/b/releases/download/v1.2.3/omegame.apk"}]}""",
        )
        assertNotNull(ok)
        assertEquals(10203, ok!!.versionCode)
    }

    @Test
    fun appUpdate_downloadApk_rejectsNonPositiveVersionCode() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val badRelease = AppReleaseInfo(
            versionCode = -1,
            versionName = "bad",
            apkUrl = "https://github.com/a/b/releases/download/v1/app.apk",
            changelog = "test",
        )
        val res = AppUpdateManager.downloadApk(ctx, badRelease) {}
        assertTrue(res.isFailure)
    }

    // --- SteamLibraryApi ---

    @Test
    fun steam_parseProfileInput_rejectsTraversalUnicodeAndInvalidLengths() {
        assertNull(SteamLibraryApi.parseSteamProfileInput(""))
        assertNull(SteamLibraryApi.parseSteamProfileInput("   "))
        assertNull(SteamLibraryApi.parseSteamProfileInput("https://steamcommunity.com/id/../../evil"))
        assertNull(SteamLibraryApi.parseSteamProfileInput("https://steamcommunity.com/id/لعبة_مجانية"))
        assertNull(SteamLibraryApi.parseSteamProfileInput("12345678901234")) // 14 digits
        assertNull(SteamLibraryApi.parseSteamProfileInput("123456789012345678901")) // 21 digits

        assertEquals(
            SteamProfileRef.SteamId64("76561198000000000"),
            SteamLibraryApi.parseSteamProfileInput("https://steamcommunity.com/profiles/76561198000000000/"),
        )
        assertEquals(
            SteamProfileRef.Vanity("gabe_newell"),
            SteamLibraryApi.parseSteamProfileInput("https://steamcommunity.com/id/gabe_newell/?xml=1"),
        )
    }

    @Test
    fun steam_parseGamesHtml_handlesNestedBracketsAndAstralEntities() {
        val html = """
            <html><body><script>
            var rgGames = [{"appid":570,"name":"Dota 2 [Reborn Edition]","hours_forever":"1,234.5","tags":["moba","free"]},{"appid":620,"name":"Portal 2 &#x1F3AE;","playtime_forever":120}];
            </script></body></html>
        """.trimIndent()
        val games = SteamLibraryApi.parseSteamGamesHtml(html)
        assertEquals(2, games.size)
        assertEquals("Dota 2 [Reborn Edition]", games[0].title)
        assertEquals(1234.5, games[0].playtimeHours, 0.001)
        assertEquals(2.0, games[1].playtimeHours, 0.001)

        val attrHtml = """
            <div data-profile-gameslist="{&quot;rgGames&quot;:[{&quot;appid&quot;:440,&quot;name&quot;:&quot;TF2 &#x1F3AE;&quot;,&quot;playtime_forever&quot;:null}]}"></div>
        """.trimIndent()
        val attrGames = SteamLibraryApi.parseSteamGamesHtml(attrHtml)
        assertEquals(1, attrGames.size)
        assertTrue(attrGames[0].title.contains("\uD83C\uDFAE"))
        assertTrue(attrGames[0].playtimeHours.isFinite())
        assertEquals(0.0, attrGames[0].playtimeHours, 0.001)
    }

    @Test
    fun steam_parseGamesXml_handlesNonFiniteHoursAndErrors() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gamesList>
              <games>
                <game><appID>730</appID><name>Counter-Strike 2</name><hoursOnRecord>NaN</hoursOnRecord></game>
                <game><appID>440</appID><name>Team Fortress 2</name><hoursOnRecord>-15.0</hoursOnRecord></game>
                <game><appID>570</appID><name>Dota 2</name><hoursOnRecord>Infinity</hoursOnRecord></game>
              </games>
            </gamesList>
        """.trimIndent()
        val games = SteamLibraryApi.parseSteamGamesXml(xml)
        assertEquals(3, games.size)
        games.forEach { g ->
            assertTrue("Expected finite non-negative hours for ${g.title}", g.playtimeHours.isFinite() && g.playtimeHours >= 0.0)
        }

        val errXml = "<response><error><![CDATA[The specified profile could not be found.]]></error></response>"
        val threw = runCatching { SteamLibraryApi.parseSteamGamesPayload(errXml) }.exceptionOrNull()
        assertNotNull(threw)
        assertTrue(threw!!.message!!.contains("could not be found"))
    }

    // --- EpicLibraryClient ---

    @Test
    fun epic_parseAuthorizationCode_handlesStrayHtmlBracesAndRedactsTokens() {
        val htmlWithStyle = """
            <html><head><style>body { color: #fff; }</style></head>
            <body><pre>{"authorizationCode":"abc123XYZ","redirectUrl":"https://epicgames.com"}</pre></body></html>
        """.trimIndent()
        val parsed = EpicLibraryClient.parseAuthorizationCode(htmlWithStyle)
        assertTrue(parsed.isSuccess)
        assertEquals("abc123XYZ", parsed.getOrNull())

        val bad = EpicLibraryClient.parseAuthorizationCode("""{"errorMessage":"Failed Bearer eg1~secretTokenValueHere"}""")
        assertTrue(bad.isFailure)
        val msg = bad.exceptionOrNull()!!.message.orEmpty()
        assertFalse("Must redact eg1 tokens", msg.contains("secretTokenValueHere"))
        assertTrue(msg.contains("[REDACTED]"))

        assertTrue(EpicLibraryClient.parseAuthorizationCode("not json at all").isFailure)
        assertTrue(EpicLibraryClient.parseAuthorizationCode("""{"authorizationCode":"null"}""").isFailure)
    }

    @Test
    fun epic_parseTokenResponse_clampsNegativeAndHugeExpiresIn() {
        val now = 1_700_000_000_000L
        val negJson = """{"access_token":"a","refresh_token":"r","expires_in":-500,"refresh_expires_in":-100}"""
        val negTokens = EpicLibraryClient.parseTokenResponse(negJson, now)
        assertTrue(negTokens.expiresAtEpochMs > now)
        assertTrue(negTokens.refreshExpiresAtEpochMs > now)

        val hugeJson = """{"access_token":"a","refresh_token":"r","expires_in":9999999999999999,"refresh_expires_in":9999999999999999}"""
        val hugeTokens = EpicLibraryClient.parseTokenResponse(hugeJson, now)
        assertTrue(hugeTokens.expiresAtEpochMs > now)
        assertTrue(hugeTokens.expiresAtEpochMs <= now + 366L * 24L * 3600L * 1000L)
    }

    @Test
    fun epic_pickBestCoverImage_rejectsHttpUrls() {
        val obj = JSONObject(
            """{"keyImages":[
                {"type":"DieselGameBoxTall","url":"http://insecure.example/cover.jpg"},
                {"type":"Thumbnail","url":"https://cdn1.epicgames.com/safe.jpg"}
            ]}""",
        )
        assertEquals("https://cdn1.epicgames.com/safe.jpg", EpicLibraryClient.pickBestCoverImage(obj))
    }

    // --- EpicTokenStore ---

    @Test
    fun epicTokenStore_corruptedCiphertext_setsNeedsReconnectAndHidesStoredAccount() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("qa_epic_token_store_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()

        var failDecrypt = false
        val cipher = object : TokenCipher {
            override fun encrypt(plainText: String): String = "enc:$plainText"
            override fun decrypt(cipherText: String): String? =
                if (failDecrypt) null else cipherText.removePrefix("enc:")
        }
        val store = EpicTokenStore(prefs, cipher)
        store.saveSession(
            EpicSessionTokens(
                accessToken = "tok_a",
                refreshToken = "tok_r",
                expiresAtEpochMs = System.currentTimeMillis() + 3600_000L,
                refreshExpiresAtEpochMs = System.currentTimeMillis() + 7200_000L,
                accountId = "acct_1",
                displayName = "PlayerOne",
            ),
        )
        assertTrue(store.hasStoredAccount())
        assertNotNull(store.loadSession())

        failDecrypt = true
        assertNull(store.loadSession())
        assertTrue("Corrupted session must flag needsReconnect", store.needsReconnect())
        assertFalse("Corrupted session must not look connected", store.hasStoredAccount())
    }

    // --- CatalogRepository & CommonComponents ---

    @Test
    fun catalog_parseWorthUsd_rejectsNegativeAndMultiNumberConcat() {
        assertEquals(0.0, CatalogRepository.parseWorthUsd("-19.99"), 0.001)
        assertEquals(0.0, CatalogRepository.parseWorthUsd("FREE"), 0.001)
        assertEquals(0.0, CatalogRepository.parseWorthUsd("N/A"), 0.001)
        assertEquals(0.0, CatalogRepository.parseWorthUsd(""), 0.001)
        assertEquals(1299.99, CatalogRepository.parseWorthUsd("$1,299.99"), 0.001)
        assertEquals(10.0, CatalogRepository.parseWorthUsd("$10.00 (was $20.00)"), 0.001)
    }

    @Test
    fun catalog_normalizeTitleKey_andDeduplicate_preserveArabicAndUnicode() {
        val arabicKey = CatalogRepository.normalizeTitleKey("لعبة مجانية رائعة!")
        assertTrue("Arabic title key must not collapse to empty string", arabicKey.isNotEmpty())
        assertEquals(arabicKey, CatalogRepository.normalizeTitleKey("لعبة مجانية رائعة"))

        val list = listOf(
            CachedGiveawayEntity(
                giveawayId = "g1",
                title = "لعبة مجانية",
                worth = "$10",
                worthUsd = 10.0,
                thumbnail = "",
                image = "",
                description = "",
                instructions = "",
                openGiveawayUrl = "https://store.steampowered.com/app/1",
                type = "Game",
                platforms = "PC",
                endDate = "Limited Time",
                usersCount = 1,
                status = "Active",
                fetchedAt = 1L,
                sourceName = "Steam",
                dropCategory = "free_game",
            ),
            CachedGiveawayEntity(
                giveawayId = "g2",
                title = "لعبة مجانية!",
                worth = "$15",
                worthUsd = 15.0,
                thumbnail = "",
                image = "",
                description = "",
                instructions = "",
                openGiveawayUrl = "https://store.epicgames.com/p/x",
                type = "Game",
                platforms = "PC",
                endDate = "Limited Time",
                usersCount = 1,
                status = "Active",
                fetchedAt = 1L,
                sourceName = "Epic Games",
                dropCategory = "free_game",
            ),
        )
        assertEquals(1, CatalogRepository.deduplicateGiveaways(list).size)
    }

    @Test
    fun commonComponents_parseEndDateEpoch_rejectsImpossibleDatesAndParsesIsoUtc() {
        assertNull(parseEndDateEpoch("2026-13-45 99:00:00"))
        assertNull(parseEndDateEpoch("not-a-date"))
        assertNotNull(parseEndDateEpoch("2026-12-30T15:00:00Z"))
        assertNotNull(parseEndDateEpoch("2026-12-30T15:00:00.000Z"))
        assertEquals("Active Drop" to false, formatCountdown("2026-13-45 99:00:00"))
        assertEquals("Always Free" to false, formatCountdown("Always Free"))
    }
}
