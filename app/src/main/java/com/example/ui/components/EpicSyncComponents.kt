package com.example.ui.components

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.remote.EpicLibraryClient
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import com.example.ui.theme.DsStroke
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EpicSyncUiState(
    val isConnected: Boolean = false,
    val accountDisplayName: String = "",
    val syncedGameCount: Int = 0,
    val lastSyncEpochMs: Long = 0L,
    val isSyncing: Boolean = false,
    val needsReconnect: Boolean = false,
    val errorMessage: String? = null,
    val isCredentialsConfigured: Boolean = false,
)

@Composable
fun EpicLiveSyncCard(
    state: EpicSyncUiState,
    onConnectClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onUnlinkClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val formattedSync = if (state.lastSyncEpochMs > 0L) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(state.lastSyncEpochMs))
    } else {
        ""
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
            .padding(DsSpace.md),
        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    color = if (state.needsReconnect) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = if (state.needsReconnect) "RECONNECT" else "EPIC",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (state.needsReconnect) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Epic Account Sync",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (state.isConnected && !state.needsReconnect) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Epic connected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Text(
            text = when {
                state.needsReconnect -> "Session refresh failed — reconnect Epic to resume syncing. Your previously synced games are kept safely."
                state.isConnected -> buildString {
                    append("Connected")
                    if (state.accountDisplayName.isNotBlank()) append(" (${state.accountDisplayName})")
                    append(" • ${state.syncedGameCount} game${if (state.syncedGameCount == 1) "" else "s"}")
                    if (formattedSync.isNotBlank()) append(" • Synced $formattedSync")
                }
                else -> "Sign in through Epic Games in-app to sync your owned library. Tokens stay encrypted on this device; only your game list syncs to the web."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!state.errorMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(DsRadius.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("epic_sync_error_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }

        if (state.isSyncing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Syncing Epic library via native HTTP…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            if (!state.isConnected || state.needsReconnect) {
                Button(
                    onClick = onConnectClick,
                    enabled = !state.isSyncing,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(DsSize.touchTarget)
                        .testTag("epic_connect_button"),
                ) {
                    Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.needsReconnect) "Reconnect Epic" else "Connect Epic")
                }
            } else {
                Button(
                    onClick = onSyncNowClick,
                    enabled = !state.isSyncing,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(DsSize.touchTarget)
                        .testTag("epic_sync_now_button"),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync now")
                }
            }

            if (state.isConnected) {
                OutlinedButton(
                    onClick = onUnlinkClick,
                    enabled = !state.isSyncing,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .height(DsSize.touchTarget)
                        .testTag("epic_unlink_button"),
                ) {
                    Icon(Icons.Outlined.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Unlink")
                }
            }
        }
    }
}

/**
 * In-app Epic login WebView.
 * Step 1: Loads https://www.epicgames.com/id/login
 * Step 2: After login completes, opens https://www.epicgames.com/id/api/redirect?clientId=...&responseType=code
 * Step 3: Reads authorizationCode from the rendered JSON text (read-only DOM read, zero fetch() calls).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun EpicLoginWebViewDialog(
    redirectUrl: String,
    onAuthorizationCode: (String) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var currentUrl by remember { mutableStateOf(EpicLibraryClient.EPIC_LOGIN_URL) }
    var codeCaptured by remember { mutableStateOf(false) }

    fun readRedirectJson(view: WebView) {
        if (codeCaptured) return
        // Read-only text extraction of the rendered redirect JSON page (no fetch() / XHR).
        view.evaluateJavascript("(function(){return document.body ? document.body.innerText : '';})()") { raw ->
            if (codeCaptured || raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
            val decoded = raw
                .removeSurrounding("\"")
                .replace("\\\"", "\"")
                .replace("\\n", "\n")
                .replace("\\u003C", "<")
                .replace("\\\\", "\\")
            if (decoded.contains("authorizationCode") || decoded.contains("errorMessage")) {
                val parsed = EpicLibraryClient.parseAuthorizationCode(decoded)
                parsed.onSuccess { code ->
                    codeCaptured = true
                    onAuthorizationCode(code)
                }.onFailure { err ->
                    onError(err.message ?: "Failed to read authorization code from Epic.")
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(DsSpace.sm),
            shape = RoundedCornerShape(DsRadius.lg),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DsSpace.sm, vertical = DsSpace.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Sign in to Epic Games",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = currentUrl.take(56),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = { webViewRef?.loadUrl(redirectUrl) },
                        modifier = Modifier.testTag("epic_webview_get_code_button"),
                    ) {
                        Text("Get Code")
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("epic_webview_close_button"),
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close Epic sign-in")
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Box(modifier = Modifier.weight(1f)) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        isLoading = false
                                        val loaded = url.orEmpty()
                                        currentUrl = loaded
                                        if (view == null) return
                                        if (loaded.startsWith(EpicLibraryClient.EPIC_REDIRECT_BASE_URL)) {
                                            readRedirectJson(view)
                                        } else if (
                                            loaded.startsWith("https://www.epicgames.com/account") ||
                                            loaded.startsWith("https://store.epicgames.com")
                                        ) {
                                            view.loadUrl(redirectUrl)
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        if (request?.isForMainFrame == true) {
                                            isLoading = false
                                            onError("WebView error: ${error?.description ?: "Failed to load Epic login page."}")
                                        }
                                    }
                                }
                                webViewRef = this
                                loadUrl(EpicLibraryClient.EPIC_LOGIN_URL)
                            }
                        },
                    )
                }

                Text(
                    text = "After signing in, tap \"Get Code\" above if Epic doesn't redirect automatically.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(DsSpace.sm),
                )
            }
        }
    }
}
