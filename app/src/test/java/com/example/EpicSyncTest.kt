package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.EpicSessionTokens
import com.example.core.EpicTokenStore
import com.example.core.TokenCipher
import com.example.data.local.OmegameDatabase
import com.example.data.remote.EpicAuthExpiredException
import com.example.data.remote.EpicLibraryClient
import com.example.data.remote.EpicSyncedGame
import com.example.data.repository.LibraryImportRepository
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EpicSyncTest {

    private lateinit var context: Context
    private lateinit var db: OmegameDatabase
    private lateinit var repo: LibraryImportRepository

    private class TestCipher : TokenCipher {
        override fun encrypt(plainText: String): String =
            "enc:" + Base64.encodeToString(plainText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

        override fun decrypt(cipherText: String): String? {
            if (!cipherText.startsWith("enc:")) return null
            return String(Base64.decode(cipherText.removePrefix("enc:"), Base64.NO_WRAP), Charsets.UTF_8)
        }
    }

    private fun fakeClient(handler: (Request) -> Pair<Int, String>): EpicLibraryClient {
        val ok = OkHttpClient.Builder()
            .addInterceptor(
                Interceptor { chain ->
                    val req = chain.request()
                    val (code, body) = handler(req)
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(code)
                        .message("OK")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                },
            )
            .build()
        return EpicLibraryClient(
            httpClient = ok,
            clientIdProvider = { "test_client_id" },
            clientSecretProvider = { "test_client_secret" },
        )
    }

    private fun bodyText(req: Request): String {
        val buf = Buffer()
        req.body?.writeTo(buf)
        return buf.readUtf8()
    }

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OmegameDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = LibraryImportRepository(db.dao())
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `parseAuthorizationCode extracts code and surfaces exact error message`() {
        val ok = EpicLibraryClient.parseAuthorizationCode("""{"redirectUrl":"https://localhost","authorizationCode":"abc123def","sid":null}""")
        assertTrue(ok.isSuccess)
        assertEquals("abc123def", ok.getOrThrow())

        val err = EpicLibraryClient.parseAuthorizationCode("""{"errorMessage":"Authorization code is invalid or expired"}""")
        assertTrue(err.isFailure)
        assertTrue(err.exceptionOrNull()!!.message!!.contains("invalid or expired"))
    }

    @Test
    fun `missing client credentials returns clear error without crashing`() = runTest {
        val unconfigured = EpicLibraryClient(
            httpClient = OkHttpClient(),
            clientIdProvider = { "" },
            clientSecretProvider = { "" },
        )
        val res = unconfigured.exchangeAuthorizationCode("some_code")
        assertTrue(res.isFailure)
        assertTrue(res.exceptionOrNull()!!.message!!.contains("EPIC_CLIENT_ID"))
    }

    @Test
    fun `token exchange, encrypted persistence across restart, refresh, and unlink`() = runTest {
        var lastTokenBody = ""
        var lastAuthHeader = ""
        val client = fakeClient { req ->
            lastAuthHeader = req.header("Authorization").orEmpty()
            lastTokenBody = bodyText(req)
            200 to """
                {
                  "access_token": "eg1~access_one",
                  "refresh_token": "eg1~refresh_one",
                  "expires_in": 7200,
                  "refresh_expires_in": 28800,
                  "account_id": "acct_42",
                  "displayName": "TestPlayer"
                }
            """.trimIndent()
        }

        val exchanged = client.exchangeAuthorizationCode("auth_code_99").getOrThrow()
        assertTrue(lastAuthHeader.startsWith("Basic "))
        assertTrue(lastTokenBody.contains("grant_type=authorization_code"))
        assertTrue(lastTokenBody.contains("token_type=eg1"))
        assertTrue(lastTokenBody.contains("code=auth_code_99"))
        assertEquals("acct_42", exchanged.accountId)

        val prefs = context.getSharedPreferences("test_epic_prefs", Context.MODE_PRIVATE)
        val store1 = EpicTokenStore(prefs, TestCipher())
        store1.saveSession(exchanged)

        // Ensure raw SharedPreferences does NOT contain plaintext tokens
        assertFalse(prefs.getString("enc_access", "").orEmpty().contains("eg1~access_one"))

        // Simulate app restart with a fresh EpicTokenStore instance
        val store2 = EpicTokenStore(prefs, TestCipher())
        val restored = store2.loadSession()
        assertNotNull(restored)
        assertEquals("eg1~access_one", restored!!.accessToken)
        assertEquals("TestPlayer", restored.displayName)

        // Refresh flow
        val refreshed = client.refreshAccessToken(restored.refreshToken).getOrThrow()
        assertTrue(lastTokenBody.contains("grant_type=refresh_token"))
        assertEquals("eg1~access_one", refreshed.accessToken)

        // Unlink wipes session cleanly
        store2.clearSession()
        assertFalse(store2.hasStoredAccount())
    }

    @Test
    fun `cursor pagination and catalog enrichment return titles and cover art`() = runTest {
        val seenUrls = mutableListOf<String>()
        val client = fakeClient { req ->
            val u = req.url.toString()
            seenUrls.add(u)
            when {
                u.contains("/library/api/public/items") && !u.contains("cursor=") -> 200 to """
                    {
                      "records": [
                        {"appName":"fn_app","namespace":"ns1","catalogItemId":"cat1","productId":"p1"},
                        {"appName":"ue_engine","namespace":"ue","catalogItemId":"ue1","productId":"pue"}
                      ],
                      "responseMetadata": {"nextCursor": "page_2_cursor"}
                    }
                """.trimIndent()
                u.contains("cursor=page_2_cursor") -> 200 to """
                    {
                      "records": [
                        {"appName":"hades_app","namespace":"ns2","catalogItemId":"cat2","productId":"p2"}
                      ],
                      "responseMetadata": {"nextCursor": null}
                    }
                """.trimIndent()
                u.contains("/namespace/ns1/bulk/items") -> 200 to """
                    {
                      "cat1": {
                        "title": "Control",
                        "description": "Supernatural action-adventure.",
                        "releaseDate": "2019-08-27T00:00:00.000Z",
                        "keyImages": [
                          {"type":"OfferImageWide","url":"https://cdn.example/wide.jpg"},
                          {"type":"DieselGameBoxTall","url":"https://cdn.example/control_tall.jpg"}
                        ]
                      }
                    }
                """.trimIndent()
                u.contains("/namespace/ns2/bulk/items") -> 200 to """
                    {
                      "cat2": {
                        "title": "Alan Wake 2",
                        "description": "Survival horror.",
                        "releaseDate": "2023-10-27T00:00:00.000Z",
                        "keyImages": [
                          {"type":"OfferImageTall","url":"https://cdn.example/aw2.jpg"}
                        ]
                      }
                    }
                """.trimIndent()
                else -> 404 to "{}"
            }
        }

        val games = client.syncFullLibrary("eg1~access_ok").getOrThrow()
        assertEquals(2, games.size) // ue namespace filtered out
        assertEquals("Alan Wake 2", games[0].title)
        assertEquals("https://cdn.example/aw2.jpg", games[0].coverUrl)
        assertEquals("Control", games[1].title)
        assertEquals("https://cdn.example/control_tall.jpg", games[1].coverUrl)
        assertTrue(seenUrls.any { it.contains("cursor=page_2_cursor") })
    }

    @Test
    fun `expired session triggers EpicAuthExpiredException and failed sync keeps old list`() = runTest {
        // Seed existing synced Epic game in Room
        repo.replaceEpicSyncedGames(
            listOf(
                EpicSyncedGame(
                    appName = "control",
                    namespace = "ns1",
                    catalogItemId = "cat1",
                    title = "Control",
                    description = "Saved game",
                    coverUrl = "https://cdn.example/control.jpg",
                    releaseDate = "2019-08-27",
                ),
            ),
        )
        assertEquals(1, repo.getEpicSyncedGames().size)

        // Simulate 401 on library fetch & 400 on refresh
        val failingClient = fakeClient { req ->
            if (req.url.toString().contains("/oauth/token")) {
                400 to """{"errorCode":"errors.com.epicgames.account.auth_token.invalid_refresh_token","errorMessage":"Refresh token revoked."}"""
            } else {
                401 to """{"errorMessage":"Access token expired."}"""
            }
        }

        val libRes = failingClient.syncFullLibrary("eg1~expired")
        assertTrue(libRes.isFailure)
        assertTrue(libRes.exceptionOrNull() is EpicAuthExpiredException)

        val refRes = failingClient.refreshAccessToken("eg1~revoked")
        assertTrue(refRes.isFailure)
        assertTrue(refRes.exceptionOrNull() is EpicAuthExpiredException)
        assertTrue(refRes.exceptionOrNull()!!.message!!.contains("revoked"))

        // Old synced Epic game list MUST still be intact
        val afterFailure = repo.getEpicSyncedGames()
        assertEquals(1, afterFailure.size)
        assertEquals("Control", afterFailure[0].title)

        // Unlink clears synced Epic games cleanly
        repo.clearEpicSyncedGames()
        assertEquals(0, repo.getEpicSyncedGames().size)
    }
}
