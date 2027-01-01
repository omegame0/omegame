package com.example.data.remote

import android.util.Base64
import com.example.BuildConfig
import com.example.core.EpicSessionTokens
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class EpicOwnedLibraryItem(
    val appName: String,
    val namespace: String,
    val catalogItemId: String,
    val productId: String,
)

data class EpicCatalogMetadata(
    val title: String,
    val description: String,
    val coverUrl: String,
    val releaseDate: String,
)

data class EpicSyncedGame(
    val appName: String,
    val namespace: String,
    val catalogItemId: String,
    val title: String,
    val description: String,
    val coverUrl: String,
    val releaseDate: String,
)

class EpicAuthExpiredException(message: String) : IllegalStateException(message)

/**
 * Native Android HTTP client for Epic Games OAuth, paginated library items, and catalog metadata.
 * - Never executes fetch() inside WebView.
 * - Never logs access tokens, refresh tokens, auth codes, or Authorization headers.
 * - Reads OAuth client credentials from BuildConfig (Secrets panel / .env), never hardcoded.
 */
class EpicLibraryClient(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val clientIdProvider: () -> String = { BuildConfig.EPIC_CLIENT_ID.trim() },
    private val clientSecretProvider: () -> String = { BuildConfig.EPIC_CLIENT_SECRET.trim() },
) {
    fun getConfiguredClientId(): String = clientIdProvider().trim()

    fun getRedirectUrl(): String {
        val cid = getConfiguredClientId()
        require(cid.isNotBlank()) {
            "Epic OAuth client credentials are not configured (EPIC_CLIENT_ID / EPIC_CLIENT_SECRET). Add them in the AI Studio Secrets panel or .env and rebuild."
        }
        val encoded = URLEncoder.encode(cid, "UTF-8")
        return "$EPIC_REDIRECT_BASE_URL?clientId=$encoded&responseType=code"
    }

    fun requireClientCredentials(): Pair<String, String> {
        val cid = clientIdProvider().trim()
        val secret = clientSecretProvider().trim()
        if (cid.isBlank() || secret.isBlank()) {
            throw IllegalStateException(
                "Epic OAuth client credentials are not configured (EPIC_CLIENT_ID / EPIC_CLIENT_SECRET). Add them in the AI Studio Secrets panel or .env and rebuild.",
            )
        }
        return cid to secret
    }

    private fun basicAuthHeader(clientId: String, clientSecret: String): String {
        val raw = "$clientId:$clientSecret".toByteArray(Charsets.UTF_8)
        return "Basic " + Base64.encodeToString(raw, Base64.NO_WRAP)
    }

    suspend fun exchangeAuthorizationCode(authorizationCode: String): Result<EpicSessionTokens> =
        withContext(Dispatchers.IO) {
            try {
                val cleanCode = authorizationCode.trim()
                if (cleanCode.isBlank()) {
                    return@withContext Result.failure(IllegalArgumentException("Authorization code is empty."))
                }
                val (cid, secret) = requireClientCredentials()
                val form = FormBody.Builder()
                    .add("grant_type", "authorization_code")
                    .add("code", cleanCode)
                    .add("token_type", "eg1")
                    .build()
                val req = Request.Builder()
                    .url(EPIC_TOKEN_URL)
                    .header("Authorization", basicAuthHeader(cid, secret))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .post(form)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            IllegalStateException("Epic token exchange failed (HTTP ${resp.code}): ${extractEpicError(body)}"),
                        )
                    }
                    Result.success(parseTokenResponse(body))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(IllegalStateException(sanitizeMessage(e.localizedMessage ?: "Epic token exchange failed."), e))
            }
        }

    suspend fun refreshAccessToken(refreshToken: String): Result<EpicSessionTokens> =
        withContext(Dispatchers.IO) {
            try {
                val cleanRefresh = refreshToken.trim()
                if (cleanRefresh.isBlank()) {
                    return@withContext Result.failure(EpicAuthExpiredException("No refresh token available. Please reconnect Epic."))
                }
                val (cid, secret) = requireClientCredentials()
                val form = FormBody.Builder()
                    .add("grant_type", "refresh_token")
                    .add("refresh_token", cleanRefresh)
                    .add("token_type", "eg1")
                    .build()
                val req = Request.Builder()
                    .url(EPIC_TOKEN_URL)
                    .header("Authorization", basicAuthHeader(cid, secret))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .post(form)
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext Result.failure(
                            EpicAuthExpiredException("Epic token refresh failed (HTTP ${resp.code}): ${extractEpicError(body)}"),
                        )
                    }
                    Result.success(parseTokenResponse(body))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: EpicAuthExpiredException) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(IllegalStateException(sanitizeMessage(e.localizedMessage ?: "Epic token refresh failed."), e))
            }
        }

    /**
     * Fetches all owned library items by following responseMetadata.nextCursor until exhausted.
     */
    suspend fun fetchOwnedLibraryItems(accessToken: String): Result<List<EpicOwnedLibraryItem>> =
        withContext(Dispatchers.IO) {
            try {
                val collected = mutableListOf<EpicOwnedLibraryItem>()
                val seenKeys = mutableSetOf<String>()
                val seenCursors = mutableSetOf<String>()
                var cursor: String? = null
                var page = 0

                while (page < MAX_LIBRARY_PAGES) {
                    val url = buildString {
                        append(EPIC_LIBRARY_ITEMS_URL)
                        append("?includeMetadata=true")
                        if (!cursor.isNullOrBlank()) {
                            append("&cursor=")
                            append(URLEncoder.encode(cursor, "UTF-8"))
                        }
                    }
                    val req = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $accessToken")
                        .header("Accept", "application/json")
                        .get()
                        .build()

                    val nextCursor = httpClient.newCall(req).execute().use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (resp.code == 401) {
                            throw EpicAuthExpiredException("Epic session expired (HTTP 401): ${extractEpicError(body)}")
                        }
                        if (!resp.isSuccessful) {
                            throw IllegalStateException("Epic library fetch failed (HTTP ${resp.code}): ${extractEpicError(body)}")
                        }
                        val json = JSONObject(body)
                        val records = json.optJSONArray("records")
                        if (records != null) {
                            for (i in 0 until records.length()) {
                                val rec = records.optJSONObject(i) ?: continue
                                val namespace = rec.optString("namespace").trim()
                                val catalogItemId = rec.optString("catalogItemId").trim()
                                val appName = rec.optString("appName").trim()
                                val productId = rec.optString("productId").trim()
                                if (namespace.isBlank() || catalogItemId.isBlank()) continue
                                if (namespace.equals("ue", ignoreCase = true)) continue
                                val key = "$namespace:$catalogItemId"
                                if (seenKeys.add(key)) {
                                    collected.add(
                                        EpicOwnedLibraryItem(
                                            appName = appName.ifBlank { catalogItemId },
                                            namespace = namespace,
                                            catalogItemId = catalogItemId,
                                            productId = productId,
                                        ),
                                    )
                                }
                            }
                        }
                        val metadata = json.optJSONObject("responseMetadata")
                        metadata?.optString("nextCursor")?.takeIf { it.isNotBlank() && it != "null" }
                    }

                    if (nextCursor.isNullOrBlank() || !seenCursors.add(nextCursor)) {
                        break
                    }
                    cursor = nextCursor
                    page++
                }
                Result.success(collected)
            } catch (e: CancellationException) {
                throw e
            } catch (e: EpicAuthExpiredException) {
                Result.failure(e)
            } catch (e: Exception) {
                Result.failure(IllegalStateException(sanitizeMessage(e.localizedMessage ?: "Failed to load Epic library."), e))
            }
        }

    /**
     * Resolves titles and cover art from Epic's catalog service, batched by namespace.
     */
    suspend fun fetchCatalogMetadata(
        accessToken: String,
        items: List<EpicOwnedLibraryItem>,
    ): Map<String, EpicCatalogMetadata> = withContext(Dispatchers.IO) {
        val out = mutableMapOf<String, EpicCatalogMetadata>()
        val byNamespace = items.groupBy { it.namespace }
        for ((namespace, nsItems) in byNamespace) {
            val chunks = nsItems.map { it.catalogItemId }.distinct().chunked(CATALOG_BATCH_SIZE)
            for (chunk in chunks) {
                val idParams = chunk.joinToString("&") { id -> "id=${URLEncoder.encode(id, "UTF-8")}" }
                val url = "$EPIC_CATALOG_BASE_URL/${URLEncoder.encode(namespace, "UTF-8")}/bulk/items" +
                    "?$idParams&includeDLCDetails=false&includeMainGameDetails=false&country=US&locale=en"
                val req = Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $accessToken")
                    .header("Accept", "application/json")
                    .get()
                    .build()
                try {
                    httpClient.newCall(req).execute().use { resp ->
                        if (resp.code == 401) {
                            throw EpicAuthExpiredException("Epic session expired while loading catalog metadata (HTTP 401).")
                        }
                        if (!resp.isSuccessful) {
                            return@use
                        }
                        val body = resp.body?.string().orEmpty()
                        val root = JSONObject(body)
                        val keys = root.keys()
                        while (keys.hasNext()) {
                            val itemId = keys.next()
                            val obj = root.optJSONObject(itemId) ?: continue
                            val title = obj.optString("title").trim()
                            if (title.isBlank()) continue
                            val description = obj.optString("description").trim()
                            val releaseDate = obj.optString("releaseDate").trim().take(10)
                            val coverUrl = pickBestCoverImage(obj)
                            out["$namespace:$itemId"] = EpicCatalogMetadata(
                                title = title,
                                description = description,
                                coverUrl = coverUrl,
                                releaseDate = releaseDate,
                            )
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: EpicAuthExpiredException) {
                    throw e
                } catch (_: Exception) {
                    // Non-fatal metadata miss: game keeps its appName fallback.
                }
            }
        }
        out
    }

    suspend fun syncFullLibrary(accessToken: String): Result<List<EpicSyncedGame>> {
        val ownedRes = fetchOwnedLibraryItems(accessToken)
        if (ownedRes.isFailure) return Result.failure(ownedRes.exceptionOrNull()!!)
        val owned = ownedRes.getOrThrow()
        val metadata = try {
            fetchCatalogMetadata(accessToken, owned)
        } catch (e: EpicAuthExpiredException) {
            return Result.failure(e)
        }
        val synced = owned.mapNotNull { item ->
            val meta = metadata["${item.namespace}:${item.catalogItemId}"]
            val resolvedTitle = meta?.title?.takeIf { it.isNotBlank() } ?: item.appName
            if (resolvedTitle.isBlank()) return@mapNotNull null
            EpicSyncedGame(
                appName = item.appName,
                namespace = item.namespace,
                catalogItemId = item.catalogItemId,
                title = resolvedTitle,
                description = meta?.description.orEmpty(),
                coverUrl = meta?.coverUrl.orEmpty(),
                releaseDate = meta?.releaseDate.orEmpty(),
            )
        }.sortedBy { it.title.lowercase(Locale.US) }
        return Result.success(synced)
    }

    companion object {
        const val EPIC_LOGIN_URL = "https://www.epicgames.com/id/login"
        const val EPIC_REDIRECT_BASE_URL = "https://www.epicgames.com/id/api/redirect"
        const val EPIC_TOKEN_URL = "https://account-public-service-prod03.ol.epicgames.com/account/api/oauth/token"
        const val EPIC_LIBRARY_ITEMS_URL = "https://library-service.live.use1a.on.epicgames.com/library/api/public/items"
        const val EPIC_CATALOG_BASE_URL = "https://catalog-public-service-prod06.ol.epicgames.com/catalog/api/shared/namespace"
        private const val CATALOG_BATCH_SIZE = 40
        private const val MAX_LIBRARY_PAGES = 50

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()

        /**
         * Extracts authorizationCode from Epic's /id/api/redirect JSON response.
         * Never logs or echoes raw tokens.
         */
        fun parseAuthorizationCode(rawJsonOrText: String): Result<String> {
            val trimmed = rawJsonOrText.trim().removeSurrounding("\"")
            val candidates = mutableListOf<String>()
            if (trimmed.startsWith("{")) {
                candidates.add(trimmed)
            }
            // Scan balanced JSON objects so stray HTML braces (e.g. <style>body{}</style>) never break parsing.
            var i = 0
            while (i < trimmed.length) {
                if (trimmed[i] == '{') {
                    var depth = 0
                    var inString = false
                    var escaped = false
                    for (j in i until trimmed.length) {
                        val ch = trimmed[j]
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
                                '{' -> depth++
                                '}' -> {
                                    depth--
                                    if (depth == 0) {
                                        candidates.add(trimmed.substring(i, j + 1))
                                        break
                                    }
                                }
                            }
                        }
                    }
                }
                i++
            }
            if (candidates.isEmpty()) {
                return Result.failure(IllegalStateException("Could not parse authorizationCode JSON from Epic redirect page."))
            }
            var lastError: String? = null
            for (candidate in candidates) {
                val json = runCatching { JSONObject(candidate) }.getOrNull() ?: continue
                val code = json.optString("authorizationCode").trim()
                if (code.isNotBlank() && code != "null") {
                    return Result.success(code)
                }
                val errMsg = json.optString("errorMessage")
                    .ifBlank { json.optString("error") }
                    .trim()
                if (errMsg.isNotBlank()) lastError = errMsg
            }
            return Result.failure(
                IllegalStateException(
                    sanitizeMessage(lastError ?: "No authorizationCode field found in redirect response."),
                ),
            )
        }

        internal fun parseTokenResponse(rawJson: String, nowMs: Long = System.currentTimeMillis()): EpicSessionTokens {
            val json = JSONObject(rawJson)
            val accessToken = json.optString("access_token").trim()
            val refreshToken = json.optString("refresh_token").trim()
            if (accessToken.isBlank() || refreshToken.isBlank()) {
                throw IllegalStateException("Epic token response missing access_token or refresh_token.")
            }
            val rawExpiresInSec = json.optLong("expires_in", 7200L)
            val safeExpiresInSec = if (rawExpiresInSec <= 0L) 7200L else rawExpiresInSec.coerceAtMost(365L * 24L * 3600L)
            val rawRefreshInSec = json.optLong("refresh_expires_in", 28800L)
            val safeRefreshInSec = if (rawRefreshInSec <= 0L) 28800L else rawRefreshInSec.coerceAtMost(365L * 24L * 3600L)
            val expiresAt = parseEpicIsoTime(json.optString("expires_at"))
                ?: (nowMs + safeExpiresInSec * 1000L)
            val refreshExpiresAt = parseEpicIsoTime(json.optString("refresh_expires_at"))
                ?: (nowMs + safeRefreshInSec * 1000L)
            return EpicSessionTokens(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochMs = expiresAt,
                refreshExpiresAtEpochMs = refreshExpiresAt,
                accountId = json.optString("account_id").trim(),
                displayName = json.optString("displayName").trim(),
            )
        }

        private fun parseEpicIsoTime(raw: String): Long? {
            val clean = raw.trim()
            if (clean.isBlank() || clean == "null") return null
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
            )
            for (pattern in patterns) {
                val parsed = runCatching {
                    SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                        isLenient = false
                    }.parse(clean)?.time
                }.getOrNull()
                if (parsed != null) return parsed
            }
            return null
        }

        internal fun pickBestCoverImage(obj: JSONObject): String {
            val images = obj.optJSONArray("keyImages") ?: return ""
            val preferred = listOf("DieselGameBoxTall", "OfferImageTall", "DieselGameBox", "OfferImageWide", "Thumbnail")
            val byType = mutableMapOf<String, String>()
            var firstHttps = ""
            for (i in 0 until images.length()) {
                val img = images.optJSONObject(i) ?: continue
                val url = img.optString("url").trim()
                if (!url.startsWith("https://")) continue
                if (firstHttps.isBlank()) firstHttps = url
                val type = img.optString("type").trim()
                if (type.isNotBlank() && type !in byType) byType[type] = url
            }
            for (p in preferred) {
                val hit = byType[p]
                if (!hit.isNullOrBlank()) return hit
            }
            return firstHttps
        }

        private fun extractEpicError(body: String): String {
            val parsed = runCatching {
                val json = JSONObject(body)
                val code = json.optString("errorCode").trim()
                val msg = json.optString("errorMessage")
                    .ifBlank { json.optString("error_description") }
                    .ifBlank { json.optString("error") }
                    .trim()
                listOfNotNull(code.takeIf { it.isNotBlank() }, msg.takeIf { it.isNotBlank() }).joinToString(" — ")
            }.getOrDefault("")
            return sanitizeMessage(parsed.ifBlank { body.take(180).ifBlank { "Unknown error" } })
        }

        private fun sanitizeMessage(raw: String): String =
            raw.replace(Regex("""eg1~[A-Za-z0-9._\-]+"""), "[REDACTED]")
                .replace(Regex("""Bearer\s+[A-Za-z0-9._\-]+""", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
                .take(240)
    }
}
