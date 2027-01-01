package com.example.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val changelog: String,
    val sourceLabel: String = "Release",
)

object AppUpdateManager {
    private const val TAG = "AppUpdateManager"

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addNetworkInterceptor { chain ->
                val reqUrl = chain.request().url.toString()
                if (!isAllowedApkUrl(reqUrl)) {
                    throw SecurityException("Blocked redirect to untrusted APK host: ${chain.request().url.host}")
                }
                chain.proceed(chain.request())
            }
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "omegame/${BuildConfig.VERSION_NAME} (Android)")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    private val ALLOWED_APK_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "raw.githubusercontent.com",
        "dheekerrx-prog.github.io",
    )

    fun isAllowedApkUrl(url: String): Boolean {
        val clean = url.trim()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        return try {
            val host = Uri.parse(clean).host?.lowercase().orEmpty()
            host in ALLOWED_APK_HOSTS
        } catch (_: Exception) {
            false
        }
    }

    fun isNewerRelease(remoteVersionCode: Int, localVersionCode: Int = BuildConfig.VERSION_CODE): Boolean =
        remoteVersionCode > localVersionCode

    /**
     * Checks for an update from Firestore `appReleases/latest` (published from Creator Page ID 0),
     * plus optional GitHub Releases / downloads folder fallbacks when configured.
     */
    suspend fun checkForUpdate(
        firestore: FirebaseFirestore,
        localVersionCode: Int = BuildConfig.VERSION_CODE,
    ): AppReleaseInfo? = withContext(Dispatchers.IO) {
        // 1) Firestore Creator-published release metadata
        val firestoreRelease = runCatching {
            val snap = firestore.collection("appReleases").document("latest").get().await()
            if (snap.exists()) {
                val rawCode = snap.getLong("versionCode") ?: 0L
                val code = if (rawCode in 1L..Int.MAX_VALUE.toLong()) rawCode.toInt() else 0
                val name = snap.getString("versionName").orEmpty()
                val url = snap.getString("apkUrl").orEmpty()
                val notes = snap.getString("changelog").orEmpty()
                if (code > 0 && url.isNotBlank() && isAllowedApkUrl(url)) {
                    AppReleaseInfo(
                        versionCode = code,
                        versionName = name.ifBlank { code.toString() },
                        apkUrl = url,
                        changelog = notes.ifBlank { "New omegame update available." },
                        sourceLabel = "Official Release",
                    )
                } else null
            } else null
        }.getOrNull()

        if (firestoreRelease != null && isNewerRelease(firestoreRelease.versionCode, localVersionCode)) {
            return@withContext firestoreRelease
        }

        // 2) GitHub Releases fallback
        val ghRelease = fetchLatestGitHubRelease()
        if (ghRelease != null && isNewerRelease(ghRelease.versionCode, localVersionCode)) {
            return@withContext ghRelease
        }

        // 3) GitHub downloads/ folder fallback (reads version.json if present, or omegame.apk)
        val ghDownloads = fetchGitHubDownloadsFolder()
        if (ghDownloads != null && isNewerRelease(ghDownloads.versionCode, localVersionCode)) {
            return@withContext ghDownloads
        }

        null
    }

    fun parseGitHubReleaseJson(jsonBody: String): AppReleaseInfo? {
        val root = runCatching { JSONObject(jsonBody) }.getOrNull() ?: return null
        val tagName = root.optString("tag_name").trim()
        val body = root.optString("body").trim()
        val assets = root.optJSONArray("assets") ?: return null
        var apkUrl = ""
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").lowercase()
            if (name.endsWith(".apk")) {
                apkUrl = asset.optString("browser_download_url").trim()
                break
            }
        }
        if (apkUrl.isBlank() || !isAllowedApkUrl(apkUrl)) return null
        val versionCode = extractVersionCodeFromTag(tagName)
        if (versionCode <= 0) return null
        return AppReleaseInfo(
            versionCode = versionCode,
            versionName = tagName.removePrefix("v").removePrefix("V").ifBlank { versionCode.toString() },
            apkUrl = apkUrl,
            changelog = body.ifBlank { "Update downloaded from GitHub Releases." },
            sourceLabel = "GitHub Releases",
        )
    }

    fun extractVersionCodeFromTag(tag: String): Int {
        val trimmed = tag.trim()
        if (trimmed.isBlank() || trimmed.startsWith("-")) return 0
        val digits = mutableListOf<Long>()
        for (match in Regex("""\d+""").findAll(trimmed)) {
            val parsed = match.value.toLongOrNull() ?: return 0
            digits.add(parsed)
        }
        val computed: Long = when {
            digits.isEmpty() -> 0L
            digits.size == 1 -> digits[0]
            digits.size == 2 -> digits[0] * 100L + digits[1].coerceAtMost(99L)
            else -> digits[0] * 10_000L + digits[1].coerceAtMost(99L) * 100L + digits[2].coerceAtMost(99L)
        }
        return if (computed in 1L..Int.MAX_VALUE.toLong()) computed.toInt() else 0
    }

    private fun fetchLatestGitHubRelease(): AppReleaseInfo? {
        val url = OmegameBackendConfig.GITHUB_RELEASES_API_URL
        if (url.isBlank()) return null
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                parseGitHubReleaseJson(body)
            }
        }.getOrNull()
    }

    private fun fetchGitHubDownloadsFolder(): AppReleaseInfo? {
        val url = OmegameBackendConfig.GITHUB_DOWNLOADS_API_URL
        if (url.isBlank()) return null
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val arr = JSONArray(resp.body?.string().orEmpty())
            var versionJsonUrl = ""
            var apkDownloadUrl = ""
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").lowercase()
                val dl = obj.optString("download_url").trim()
                if (name == "version.json" && isAllowedApkUrl(dl)) versionJsonUrl = dl
                if (name.endsWith(".apk") && isAllowedApkUrl(dl)) apkDownloadUrl = dl
            }
            if (versionJsonUrl.isNotBlank()) {
                val vReq = Request.Builder().url(versionJsonUrl).get().build()
                httpClient.newCall(vReq).execute().use { vResp ->
                    if (!vResp.isSuccessful) return@use null
                    val obj = JSONObject(vResp.body?.string().orEmpty())
                    val code = obj.optInt("versionCode", 0)
                    val verName = obj.optString("versionName", code.toString())
                    val url = obj.optString("apkUrl").ifBlank { apkDownloadUrl }
                    val notes = obj.optString("changelog", "New update from GitHub downloads.")
                    if (code > 0 && isAllowedApkUrl(url)) {
                        return@use AppReleaseInfo(
                            versionCode = code,
                            versionName = verName,
                            apkUrl = url,
                            changelog = notes,
                            sourceLabel = "GitHub Downloads",
                        )
                    }
                    null
                }
            } else {
                null
            }
            }
        }.getOrNull()
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (Int) -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (release.versionCode <= 0) {
            return@withContext Result.failure(
                IllegalArgumentException("Invalid release versionCode: ${release.versionCode}"),
            )
        }
        if (!isAllowedApkUrl(release.apkUrl)) {
            return@withContext Result.failure(
                IllegalArgumentException("Blocked untrusted APK download host. Use GitHub Releases, raw.githubusercontent.com, or dheekerrx-prog.github.io."),
            )
        }
        var outFile: File? = null
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val targetFile = File(updatesDir, "omegame-${release.versionCode}.apk")
            outFile = targetFile
            // Remove stale downloads
            updatesDir.listFiles()?.filter { it != targetFile }?.forEach { it.delete() }

            val req = Request.Builder().url(release.apkUrl).get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("APK download failed (HTTP ${resp.code}).")
                }
                val finalUrl = resp.request.url.toString()
                if (!isAllowedApkUrl(finalUrl)) {
                    throw SecurityException("Blocked redirect to untrusted APK host.")
                }
                val body = resp.body ?: throw IllegalStateException("Empty APK response.")
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                onProgress(pct)
                            }
                        }
                        output.flush()
                    }
                }
            }
            if (!targetFile.exists() || targetFile.length() < 1024L) {
                throw IllegalStateException("Downloaded APK file appears incomplete.")
            }
            onProgress(100)
            Result.success(targetFile)
        } catch (e: CancellationException) {
            runCatching { outFile?.delete() }
            throw e
        } catch (e: Exception) {
            runCatching { outFile?.delete() }
            Log.w(TAG, "APK download failed: ${e.message}")
            Result.failure(e)
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openInstallUnknownAppsSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch APK installer: ${e.message}")
            false
        }
    }
}
