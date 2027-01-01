package com.example.ui

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiSummaryState {
    data object Idle : AiSummaryState
    data object Loading : AiSummaryState
    data class Ready(
        val pros: List<String>,
        val cons: List<String>,
        val recentSentiment: String,
        val verdict: String,
        val sentimentScore: Int,
        val fromCache: Boolean = false,
    ) : AiSummaryState
    data class Error(val message: String) : AiSummaryState
}

enum class MainTab(val route: String, val label: String) {
    DROPS("drops", "Drops"),
    ASSETS("assets", "Assets"),
    EXPLORE("explore", "Explore"),
    LIBRARY("library", "Library"),
    WISHLIST("wishlist", "Vault"),
}
