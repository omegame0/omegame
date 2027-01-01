package com.example.data.remote

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val STEAM_TAG = "SteamLibraryApi"

sealed class SteamProfileRef {
    data class SteamId64(val id: String) : SteamProfileRef()
    data class Vanity(val handle: String) : SteamProfileRef()
}

data class SteamOwnedGame(
    val appId: String,
    val title: String,
    val playtimeHours: Double,
    val coverUrl: String,
)

data class SteamLibraryFetchResult(
    val profileLabel: String,
    val games: List<SteamOwnedGame>,
    val sourceLabel: String,
)

private data class VanityResolution(
    val steamId64: String? = null,
    val isPrivate: Boolean = false,
    val errorMessage: String? = null,
)

object SteamLibraryApi {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
                    )
                    .header("Accept", "application/xml,text/xml,text/html,application/json;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    private val profileUrlIdRegex = Regex("""steamcommunity\.com/profiles/(\d{15,20})(?:[/?#]|$)""", RegexOption.IGNORE_CASE)
    private val profileUrlVanityRegex = Regex("""steamcommunity\.com/id/([a-zA-Z0-9_-]{2,64})(?:[/?#]|$)""", RegexOption.IGNORE_CASE)
    private val digitsOnlyRegex = Regex("""^\d{15,20}$""")
    private val steamId64XmlRegex = Regex("""<steamID64>\s*(\d{15,20})\s*</steamID64>""", RegexOption.IGNORE_CASE)
    private val privacyStateXmlRegex = Regex("""<privacyState>\s*([^<]+?)\s*</privacyState>""", RegexOption.IGNORE_CASE)
    private val dataProfileGamesListRegex = Regex(
        """data-profile-gameslist\s*=\s*(["'])(.*?)\1""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val rgGamesStartRegex = Regex("""\brgGames\s*=\s*\[""", setOf(RegexOption.IGNORE_CASE))
    private val htmlEntityRegex = Regex("""&(#x[0-9a-fA-F]+|#[0-9]+|quot|amp|apos|lt|gt);""")

    /**
     * Parses a user-entered SteamID64, custom vanity handle, or full Steam Community URL.
     */
    fun parseSteamProfileInput(raw: String): SteamProfileRef? {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return null

        profileUrlIdRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { id ->
            return SteamProfileRef.SteamId64(id)
        }
        profileUrlVanityRegex.find(trimmed)?.groupValues?.getOrNull(1)?.let { handle ->
            return SteamProfileRef.Vanity(handle)
        }
        if (digitsOnlyRegex.matches(trimmed)) {
            return SteamProfileRef.SteamId64(trimmed)
        }
        if (trimmed.all { it.isDigit() }) {
            return null
        }
        val cleanHandle = trimmed.removePrefix("@").trim()
        return if (cleanHandle.matches(Regex("""^[a-zA-Z0-9_-]{2,64}$"""))) {
            SteamProfileRef.Vanity(cleanHandle)
        } else {
            null
        }
    }

    /**
     * Fetches a live Steam library.
     * - If [apiKey] is provided, uses the official Steam Web API (`GetOwnedGames/v1`).
     * - Otherwise tries Steam Community's public XML feed AND modern HTML embedded JSON
     *   (`data-profile-gameslist` / `rgGames`), resolving vanity URLs to SteamID64 first.
     */
    suspend fun fetchOwnedGames(
        profileInput: String,
        apiKey: String? = null,
    ): Result<SteamLibraryFetchResult> = withContext(Dispatchers.IO) {
        val ref = parseSteamProfileInput(profileInput)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Enter a valid SteamID64, custom ID, or steamcommunity.com profile URL."),
            )
        val cleanKey = apiKey?.trim().orEmpty()
        try {
            if (cleanKey.isNotEmpty()) {
                val steamId64 = when (ref) {
                    is SteamProfileRef.SteamId64 -> ref.id
                    is SteamProfileRef.Vanity -> resolveVanityUrl(ref.handle, cleanKey)
                }
                val games = fetchViaWebApi(steamId64, cleanKey)
                return@withContext Result.success(
                    SteamLibraryFetchResult(
                        profileLabel = steamId64,
                        games = games,
                        sourceLabel = "Steam API",
                    ),
                )
            }

            val resolvedId: String?
            val profileLabel: String
            when (ref) {
                is SteamProfileRef.SteamId64 -> {
                    resolvedId = ref.id
                    profileLabel = ref.id
                }
                is SteamProfileRef.Vanity -> {
                    val resolution = resolveVanityViaPublicXml(ref.handle)
                    if (resolution.isPrivate) {
                        return@withContext Result.failure(
                            IllegalStateException(
                                "Steam profile '${ref.handle}' is private. Set Profile & Game Details to Public in Steam Privacy Settings.",
                            ),
                        )
                    }
                    resolvedId = resolution.steamId64
                    profileLabel = ref.handle
                    if (resolution.errorMessage != null && resolvedId == null) {
                        return@withContext Result.failure(IllegalStateException(resolution.errorMessage))
                    }
                }
            }

            val candidateUrls = buildList {
                if (resolvedId != null) {
                    add("https://steamcommunity.com/profiles/$resolvedId/games?tab=all&xml=1&l=english")
                    add("https://steamcommunity.com/profiles/$resolvedId/games/?tab=all&l=english")
                }
                if (ref is SteamProfileRef.Vanity) {
                    val encoded = encodePathSegment(ref.handle)
                    add("https://steamcommunity.com/id/$encoded/games?tab=all&xml=1&l=english")
                    add("https://steamcommunity.com/id/$encoded/games/?tab=all&l=english")
                }
            }.distinct()

            var lastError: Exception? = null
            var sawPrivacyOrLoginError = false
            for (url in candidateUrls) {
                try {
                    val body = executeGet(url)
                    val games = parseSteamGamesPayload(body)
                    if (games.isNotEmpty()) {
                        return@withContext Result.success(
                            SteamLibraryFetchResult(
                                profileLabel = profileLabel,
                                games = games,
                                sourceLabel = "Steam Live",
                            ),
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val msg = e.message.orEmpty()
                    Log.w(STEAM_TAG, "Steam candidate failed ($url): $msg")
                    if (msg.contains("private", ignoreCase = true) ||
                        msg.contains("Game Details", ignoreCase = true) ||
                        msg.contains("could not be found", ignoreCase = true)
                    ) {
                        sawPrivacyOrLoginError = true
                        lastError = e
                    } else if (!sawPrivacyOrLoginError) {
                        lastError = e
                    }
                }
            }

            Result.failure(
                lastError ?: IllegalStateException(
                    "Could not load public Steam games. Make sure both Profile and Game Details are set to Public in Steam Privacy Settings.",
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(STEAM_TAG, "Steam library sync failed: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Batch-fetches official USD pricing for up to 20 Steam App IDs per call via the
     * public Steam Storefront `appdetails` endpoint (`filters=price_overview`).
     * Returns map of `appId -> Pair(retailPriceUsd, currentPriceUsd)`.
     */
    suspend fun fetchUsdPricesBatch(appIds: List<String>): Map<String, Pair<Double, Double>> =
        withContext(Dispatchers.IO) {
            val cleanIds = appIds.map { it.trim() }
                .filter { it.isNotEmpty() && it.all { ch -> ch.isDigit() } && it != "0" }
                .distinct()
            if (cleanIds.isEmpty()) return@withContext emptyMap()

            val results = mutableMapOf<String, Pair<Double, Double>>()
            cleanIds.chunked(20).forEach { chunk ->
                try {
                    val joined = chunk.joinToString(",")
                    val url = "https://store.steampowered.com/api/appdetails?appids=$joined&cc=us&filters=price_overview"
                    val body = executeGet(url)
                    val root = JSONObject(body)
                    chunk.forEach { appId ->
                        val entry = root.optJSONObject(appId) ?: return@forEach
                        if (!entry.optBoolean("success", false)) return@forEach
                        val data = entry.optJSONObject("data") ?: return@forEach
                        val priceObj = data.optJSONObject("price_overview") ?: return@forEach
                        val initialCents = priceObj.optLong("initial", 0L)
                        val finalCents = priceObj.optLong("final", 0L)
                        val retailUsd = (initialCents / 100.0).coerceAtLeast(0.0)
                        val currentUsd = (finalCents / 100.0).coerceAtLeast(0.0)
                        val bestRetail = if (retailUsd > 0.0) retailUsd else currentUsd
                        if (bestRetail > 0.0 || currentUsd > 0.0) {
                            results[appId] = bestRetail to currentUsd
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(STEAM_TAG, "Steam price batch failed: ${e.message}")
                }
            }
            results
        }

    private fun resolveVanityViaPublicXml(handle: String): VanityResolution {
        val encoded = encodePathSegment(handle)
        return try {
            val body = executeGet("https://steamcommunity.com/id/$encoded/?xml=1")
            if (body.contains("specified profile could not be found", ignoreCase = true)) {
                return VanityResolution(errorMessage = "Steam profile '$handle' could not be found. Check spelling or use your 17-digit SteamID64.")
            }
            val id = steamId64XmlRegex.find(body)?.groupValues?.getOrNull(1)
            val privacy = privacyStateXmlRegex.find(body)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)
            VanityResolution(
                steamId64 = id,
                isPrivate = privacy == "private",
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(STEAM_TAG, "Public vanity XML resolve skipped for '$handle': ${e.message}")
            VanityResolution()
        }
    }

    private fun resolveVanityUrl(handle: String, apiKey: String): String {
        val encodedHandle = encodeQuery(handle)
        val encodedKey = encodeQuery(apiKey)
        val url = "https://api.steampowered.com/ISteamUser/ResolveVanityURL/v1/?key=$encodedKey&vanityurl=$encodedHandle"
        val body = executeGet(url)
        val resp = JSONObject(body).optJSONObject("response")
            ?: throw IllegalStateException("Steam returned an unexpected response while resolving '$handle'.")
        if (resp.optInt("success", 0) != 1) {
            throw IllegalStateException("Could not find Steam profile '$handle'.")
        }
        return resp.optString("steamid").takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Steam profile '$handle' did not return a SteamID64.")
    }

    private fun fetchViaWebApi(steamId64: String, apiKey: String): List<SteamOwnedGame> {
        val encodedKey = encodeQuery(apiKey)
        val url = "https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/?key=$encodedKey&steamid=$steamId64&include_appinfo=1&include_played_free_games=1&format=json"
        val body = executeGet(url)
        val resp = JSONObject(body).optJSONObject("response")
            ?: throw IllegalStateException("Invalid Steam Web API response. Check your API key.")
        val gamesArray = resp.optJSONArray("games")
            ?: throw IllegalStateException("No public games found. Make sure Steam Game Details are set to Public.")
        val list = parseSteamGamesJsonArray(gamesArray)
        if (list.isEmpty()) {
            throw IllegalStateException("Steam returned 0 games. Verify your profile's Game Details are public.")
        }
        return list
    }

    /**
     * Parses either a legacy Steam Community XML response (`<gamesList>`) OR a modern HTML page
     * containing embedded `data-profile-gameslist` / `rgGames` JSON data.
     */
    fun parseSteamGamesPayload(payload: String): List<SteamOwnedGame> {
        val trimmed = payload.trim()
        if (trimmed.isBlank()) {
            throw IllegalStateException("Steam returned an empty response. Try again shortly.")
        }
        return if (trimmed.contains("<gamesList", ignoreCase = true) ||
            trimmed.startsWith("<?xml", ignoreCase = true) ||
            trimmed.contains("<error>", ignoreCase = true)
        ) {
            parseSteamGamesXml(trimmed)
        } else {
            parseSteamGamesHtml(trimmed)
        }
    }

    /**
     * Parses modern Steam Community `/games/?tab=all` HTML pages that embed owned games inside
     * `data-profile-gameslist="..."` or `var rgGames = [...]`.
     */
    fun parseSteamGamesHtml(html: String): List<SteamOwnedGame> {
        val trimmed = html.trim()
        if (trimmed.isBlank()) {
            throw IllegalStateException("Steam returned an empty page. Try again shortly.")
        }

        // 1) Modern React profile page: data-profile-gameslist="...JSON..."
        dataProfileGamesListRegex.find(trimmed)?.groupValues?.getOrNull(2)?.let { rawAttr ->
            val decoded = unescapeHtml(rawAttr).trim()
            if (decoded.startsWith("{")) {
                val root = runCatching { JSONObject(decoded) }.getOrNull()
                val arr = root?.optJSONArray("rgGames")
                if (arr != null && arr.length() > 0) {
                    val games = parseSteamGamesJsonArray(arr)
                    if (games.isNotEmpty()) return games
                }
            }
        }

        // 2) Legacy HTML script block: var rgGames = [...] (balanced bracket scan handles ] inside titles/nested arrays)
        extractRgGamesArray(trimmed)?.let { jsonStr ->
            val arr = runCatching { JSONArray(jsonStr) }.getOrNull()
            if (arr != null && arr.length() > 0) {
                val games = parseSteamGamesJsonArray(arr)
                if (games.isNotEmpty()) return games
            }
        }

        // Detect common non-public / error states for helpful guidance
        when {
            trimmed.contains("profile_private_info", ignoreCase = true) ||
                trimmed.contains("This profile is private", ignoreCase = true) ->
                throw IllegalStateException(
                    "Steam profile is private. Set Profile & Game Details to Public in Steam Privacy Settings.",
                )
            trimmed.contains("specified profile could not be found", ignoreCase = true) ->
                throw IllegalStateException(
                    "Steam profile could not be found. Check spelling or use your 17-digit SteamID64.",
                )
            trimmed.contains("g_rgProfileData", ignoreCase = true) ||
                trimmed.contains("data-profile-gameslist", ignoreCase = true) ->
                throw IllegalStateException(
                    "No public games visible. Open Steam Privacy Settings and set Game Details to Public (or add a Steam Web API key).",
                )
            else ->
                throw IllegalStateException(
                    "Steam returned a login or blocked page instead of your games. Set Game Details to Public in Steam Privacy Settings, or use an optional Steam Web API key.",
                )
        }
    }

    /**
     * Parses Steam Community `/games?tab=all&xml=1` XML payload into [SteamOwnedGame] items.
     */
    fun parseSteamGamesXml(xml: String): List<SteamOwnedGame> {
        val trimmed = xml.trim()
        if (trimmed.isBlank()) {
            throw IllegalStateException("Steam returned an empty response. Try again shortly.")
        }
        if (trimmed.contains("<error>", ignoreCase = true)) {
            val errMatch = Regex(
                "<error><!\\[CDATA\\[(.*?)]]></error>|<error>(.*?)</error>",
                setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
            ).find(trimmed)
            val errMsg = errMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.trim()
                ?: "Steam profile could not be loaded."
            throw IllegalStateException(errMsg)
        }
        if (!trimmed.contains("<gamesList", ignoreCase = true)) {
            throw IllegalStateException(
                "Steam profile is private or returned a login page. Set Game Details to Public in Steam Privacy Settings.",
            )
        }

        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
            runCatching { setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false) }
        }
        val parser = factory.newPullParser()
        parser.setInput(StringReader(trimmed))

        val games = mutableListOf<SteamOwnedGame>()
        var inGame = false
        var currentTag = ""
        var appId = ""
        var name = ""
        var hoursStr = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.orEmpty().lowercase(Locale.US)
                    currentTag = tag
                    if (tag == "game") {
                        inGame = true
                        appId = ""
                        name = ""
                        hoursStr = ""
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inGame) {
                        val txt = parser.text.orEmpty().trim()
                        if (txt.isNotEmpty()) {
                            when (currentTag) {
                                "appid" -> appId += txt
                                "name" -> name += txt
                                "hoursonrecord" -> hoursStr += txt
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.orEmpty().lowercase(Locale.US)
                    if (tag == "game" && inGame) {
                        val cleanId = appId.trim()
                        val cleanName = name.trim()
                        val rawHours = hoursStr.replace(",", "").toDoubleOrNull() ?: 0.0
                        val safeHours = if (rawHours.isFinite()) rawHours.coerceAtLeast(0.0) else 0.0
                        if (cleanId.isNotBlank() && cleanId.all { it.isDigit() } && cleanName.isNotBlank()) {
                            games.add(
                                SteamOwnedGame(
                                    appId = cleanId,
                                    title = cleanName,
                                    playtimeHours = safeHours,
                                    coverUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/$cleanId/library_600x900.jpg",
                                ),
                            )
                        }
                        inGame = false
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }

        if (games.isEmpty()) {
            throw IllegalStateException("No public games found. Make sure Steam Game Details are set to Public, or use a Steam Web API key.")
        }
        return games
    }

    private fun parseSteamGamesJsonArray(gamesArray: JSONArray): List<SteamOwnedGame> {
        val list = mutableListOf<SteamOwnedGame>()
        val seenIds = HashSet<String>()
        for (i in 0 until gamesArray.length()) {
            val obj = gamesArray.optJSONObject(i) ?: continue
            val rawId = obj.opt("appid")?.toString()?.trim().orEmpty()
            val cleanId = rawId.takeIf { it.isNotEmpty() && it.all { ch -> ch.isDigit() } && it != "0" } ?: continue
            if (!seenIds.add(cleanId)) continue
            val name = obj.optString("name").trim().ifBlank { continue }
            val hours = when {
                obj.has("hours_forever") -> {
                    obj.optString("hours_forever").replace(",", "").trim().toDoubleOrNull() ?: 0.0
                }
                obj.has("playtime_forever") -> {
                    val mins = obj.optDouble("playtime_forever", 0.0)
                    kotlin.math.round((mins / 60.0) * 10.0) / 10.0
                }
                else -> 0.0
            }
            val safeHours = if (hours.isFinite()) hours.coerceAtLeast(0.0) else 0.0
            list.add(
                SteamOwnedGame(
                    appId = cleanId,
                    title = name,
                    playtimeHours = safeHours,
                    coverUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/$cleanId/library_600x900.jpg",
                ),
            )
        }
        return list
    }

    private fun extractRgGamesArray(html: String): String? {
        val match = rgGamesStartRegex.find(html) ?: return null
        val startIdx = match.range.last // index of '['
        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIdx until html.length) {
            val ch = html[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) {
                            return html.substring(startIdx, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun unescapeHtml(raw: String): String =
        htmlEntityRegex.replace(raw) { match ->
            val entity = match.groupValues[1]
            when {
                entity == "quot" -> "\""
                entity == "amp" -> "&"
                entity == "apos" -> "'"
                entity == "lt" -> "<"
                entity == "gt" -> ">"
                entity.startsWith("#x", ignoreCase = true) -> {
                    val code = entity.substring(2).toIntOrNull(16)
                    if (code != null && Character.isValidCodePoint(code)) {
                        String(Character.toChars(code))
                    } else {
                        match.value
                    }
                }
                entity.startsWith("#") -> {
                    val code = entity.substring(1).toIntOrNull(10)
                    if (code != null && Character.isValidCodePoint(code)) {
                        String(Character.toChars(code))
                    } else {
                        match.value
                    }
                }
                else -> match.value
            }
        }

    private fun encodePathSegment(value: String): String =
        encodeQuery(value).replace("+", "%20")

    private fun encodeQuery(value: String): String =
        try {
            URLEncoder.encode(value.trim(), StandardCharsets.UTF_8.name())
        } catch (_: Exception) {
            value.trim()
        }

    private fun executeGet(url: String): String {
        val request = Request.Builder().url(url).get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} from Steam. Check your profile ID or try again.")
            }
            return response.body?.string().orEmpty()
        }
    }
}
