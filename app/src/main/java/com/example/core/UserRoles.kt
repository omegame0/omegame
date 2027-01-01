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
    const val BASE_URL = "https://dheekerrx-prog.github.io/omegames"
    const val API_CATALOG_URL = ""
    const val STEAM_OPENID_START_ANDROID_URL = ""
    const val ADMIN_NOTIFY_URL = ""
    const val CREATOR_PUBLISH_URL = ""
    const val CREATOR_ASSETS_URL = ""
    const val GITHUB_REPO_OWNER = "dheekerrx-prog"
    const val GITHUB_REPO_NAME = "omegames"
    const val GITHUB_DOWNLOADS_TREE_URL = "https://github.com/dheekerrx-prog/omegames/releases"
    const val GITHUB_RELEASES_API_URL = "https://api.github.com/repos/dheekerrx-prog/omegames/releases/latest"
    const val GITHUB_DOWNLOADS_API_URL = ""
}
