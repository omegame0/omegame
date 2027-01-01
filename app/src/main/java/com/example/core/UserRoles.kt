package com.example.core

import com.example.data.model.UserProfileDoc

/**
 * Server-derived roles mapped from the authenticated user's immutable sequential accountNumber.
 * Actual authorization is ALWAYS enforced on the server / Firestore rules, never from client state.
 */
enum class UserRole(val label: String) {
    CREATOR("Creator"),
    ADMIN("Admin"),
    USER("Player");

    val canSendNotifications: Boolean
        get() = this == CREATOR || this == ADMIN

    val canPublishUpdates: Boolean
        get() = this == CREATOR

    companion object {
        fun fromAccountNumber(accountNumber: Long?): UserRole = when (accountNumber) {
            0L -> CREATOR
            1L -> ADMIN
            else -> USER
        }

        fun fromProfile(profile: UserProfileDoc?): UserRole =
            fromAccountNumber(profile?.accountNumber)
    }
}

object OmegameBackendConfig {
    const val BASE_URL = "https://omegame.netlify.app"
    const val API_CATALOG_URL = "$BASE_URL/.netlify/functions/catalog"
    const val STEAM_OPENID_START_ANDROID_URL = "$BASE_URL/.netlify/functions/auth-steam-start?client=android"
    const val ADMIN_NOTIFY_URL = "$BASE_URL/.netlify/functions/admin-notify"
    const val CREATOR_PUBLISH_URL = "$BASE_URL/.netlify/functions/creator-publish"
    const val CREATOR_ASSETS_URL = "$BASE_URL/.netlify/functions/creator-assets"
    const val GITHUB_REPO_OWNER = ""
    const val GITHUB_REPO_NAME = ""
    const val GITHUB_DOWNLOADS_TREE_URL = ""
    const val GITHUB_RELEASES_API_URL = ""
    const val GITHUB_DOWNLOADS_API_URL = ""
}
