package com.example

import com.example.core.AppUpdateManager
import com.example.core.LinkedStoreCatalog
import com.example.core.UserRole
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
class UpdateAndRolesTest {

    @Test
    fun `roles map strictly from accountNumber`() {
        assertEquals(UserRole.CREATOR, UserRole.fromAccountNumber(0L))
        assertEquals(UserRole.ADMIN, UserRole.fromAccountNumber(1L))
        assertEquals(UserRole.USER, UserRole.fromAccountNumber(2L))
        assertEquals(UserRole.USER, UserRole.fromAccountNumber(null))
        assertEquals(UserRole.USER, UserRole.fromAccountNumber(-1L))

        assertTrue(UserRole.CREATOR.canSendNotifications)
        assertTrue(UserRole.CREATOR.canPublishUpdates)
        assertTrue(UserRole.ADMIN.canSendNotifications)
        assertFalse(UserRole.ADMIN.canPublishUpdates)
        assertFalse(UserRole.USER.canSendNotifications)
        assertFalse(UserRole.USER.canPublishUpdates)
    }

    @Test
    fun `epic library linking is removed from LinkedStoreCatalog`() {
        val hasEpic = LinkedStoreCatalog.stores.any { store ->
            store.id.contains("epic", ignoreCase = true) ||
                store.name.contains("epic", ignoreCase = true)
        }
        assertFalse("Epic Games Store must not be linkable", hasEpic)
    }

    @Test
    fun `apk url allowlist accepts trusted hosts and rejects others`() {
        assertTrue(
            AppUpdateManager.isAllowedApkUrl(
                "https://github.com/dheekerrx-prog/omegames/releases/download/v2.0/omegame.apk",
            ),
        )
        assertTrue(
            AppUpdateManager.isAllowedApkUrl(
                "https://raw.githubusercontent.com/dheekerrx-prog/omegames/main/downloads/omegame.apk",
            ),
        )
        assertTrue(
            AppUpdateManager.isAllowedApkUrl("https://dheekerrx-prog.github.io/omegames/downloads/omegame.apk"),
        )
        assertFalse(
            AppUpdateManager.isAllowedApkUrl("https://omegame.netlify.app/downloads/omegame.apk"),
        )
        assertFalse(
            AppUpdateManager.isAllowedApkUrl("http://github.com/dheekerrx-prog/omegames/releases/omegame.apk"),
        )
        assertFalse(
            AppUpdateManager.isAllowedApkUrl("https://evil.example.com/omegame.apk"),
        )
    }

    @Test
    fun `version comparison and GitHub release parsing work`() {
        assertTrue(AppUpdateManager.isNewerRelease(remoteVersionCode = 5, localVersionCode = 4))
        assertFalse(AppUpdateManager.isNewerRelease(remoteVersionCode = 4, localVersionCode = 4))
        assertFalse(AppUpdateManager.isNewerRelease(remoteVersionCode = 3, localVersionCode = 4))

        assertEquals(201, AppUpdateManager.extractVersionCodeFromTag("v2.1"))
        assertEquals(12, AppUpdateManager.extractVersionCodeFromTag("build-12"))

        val json = """
            {
              "tag_name": "v2.3",
              "body": "Added auto-update and Library tab",
              "assets": [
                {
                  "name": "omegame-v2.3.apk",
                  "browser_download_url": "https://github.com/dheekerrx-prog/omegames/releases/download/v2.3/omegame-v2.3.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = AppUpdateManager.parseGitHubReleaseJson(json)
        assertNotNull(parsed)
        assertEquals(203, parsed!!.versionCode)
        assertEquals("2.3", parsed.versionName)
        assertEquals("GitHub Releases", parsed.sourceLabel)

        val badJson = """{"tag_name":"v2.3","assets":[{"name":"app.apk","browser_download_url":"https://untrusted.test/app.apk"}]}"""
        assertNull(AppUpdateManager.parseGitHubReleaseJson(badJson))
    }
}
