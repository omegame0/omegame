package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.LinkedStoreCatalog
import com.example.core.RegionCurrency
import com.example.data.model.LibraryValuation
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LibraryValueSummaryCard(
    valuation: LibraryValuation,
    region: RegionCurrency,
    isRefreshingValues: Boolean,
    onRefreshValues: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val surfaceHigh = MaterialTheme.colorScheme.surfaceContainerHigh
    val surfaceBase = MaterialTheme.colorScheme.surface

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.lg))
            .background(
                Brush.linearGradient(
                    colors = listOf(primary.copy(alpha = 0.14f), surfaceHigh, surfaceBase),
                ),
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
            .padding(DsSpace.md)
            .testTag("library_value_summary_card"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TOTAL LIBRARY VALUE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = region.formatPrice(valuation.totalValueUsd),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(
                onClick = onRefreshValues,
                enabled = !isRefreshingValues && valuation.totalImportedCount > 0,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(DsSize.touchTarget)
                    .testTag("refresh_library_values_button"),
            ) {
                if (isRefreshingValues) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh values", modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(4.dp))
                Text("Prices", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(Modifier.height(DsSpace.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            ValueMetricBox(
                label = "Imported Value",
                value = region.formatPrice(valuation.importedValueUsd),
                sub = "${valuation.pricedImportedCount}/${valuation.totalImportedCount} priced",
                modifier = Modifier.weight(1f),
            )
            ValueMetricBox(
                label = "Claimed Value",
                value = region.formatPrice(valuation.claimedValueUsd),
                sub = "Free drops",
                modifier = Modifier.weight(1f),
            )
        }
        if (valuation.totalPlaytimeHours > 0.0) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Steam playtime synced: ${String.format(Locale.US, "%.1f", valuation.totalPlaytimeHours)} hrs",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ValueMetricBox(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(DsRadius.sm))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(DsRadius.sm))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = sub,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
fun SteamLiveSyncCard(
    linkedSteamProfile: String,
    lastSyncEpoch: Long,
    isSyncing: Boolean,
    onSyncSteam: (profileInput: String, apiKey: String?) -> Unit,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var profileInput by rememberSaveable(linkedSteamProfile) { mutableStateOf(linkedSteamProfile) }
    var showApiKeyField by rememberSaveable { mutableStateOf(false) }
    var apiKeyInput by rememberSaveable { mutableStateOf("") }

    val formattedSync = if (lastSyncEpoch > 0L) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastSyncEpoch))
    } else {
        ""
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
            .padding(DsSpace.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = "LIVE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Steam Library Sync",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            if (linkedSteamProfile.isNotBlank()) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Steam linked",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        val steamOpenIdUrl = com.example.core.OmegameBackendConfig.STEAM_OPENID_START_ANDROID_URL
        Text(
            text = if (formattedSync.isNotBlank()) {
                "Connected: $linkedSteamProfile • Last synced $formattedSync"
            } else if (steamOpenIdUrl.isBlank()) {
                "Steam OpenID login requires a backend server. Use Steam search or manual add below to track your Steam games."
            } else {
                "Sign in through Steam (OpenID verified on server) to import your games with GetOwnedGames. No password is ever shared."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(DsSpace.sm))
        val context = LocalContext.current
        Button(
            onClick = {
                if (steamOpenIdUrl.isNotBlank()) {
                    openExternalUrl(context, steamOpenIdUrl)
                }
            },
            enabled = steamOpenIdUrl.isNotBlank(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(DsSize.touchTarget)
                .testTag("steam_openid_signin_button"),
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (steamOpenIdUrl.isBlank()) "Steam OpenID Unavailable (No Server)" else "Sign in through Steam",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            )
        }
        Spacer(Modifier.height(DsSpace.xs))
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(DsRadius.sm),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "If your profile is private: Steam → Profile → Edit Profile → Privacy Settings → set 'My profile' and 'Game details' to Public, then sign in again.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        Spacer(Modifier.height(DsSpace.sm))
        OutlinedTextField(
            value = profileInput,
            onValueChange = { profileInput = it },
            label = { Text("Or enter SteamID64 / profile URL manually") },
            placeholder = { Text("e.g. gabelogannewell or 76561198...") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("steam_profile_input"),
        )
        Spacer(Modifier.height(DsSpace.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = { showApiKeyField = !showApiKeyField },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                modifier = Modifier.height(DsSize.touchTarget),
            ) {
                Icon(Icons.Outlined.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    text = if (showApiKeyField) "Hide API key" else "Optional API key",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
            TextButton(
                onClick = { openExternalUrl(context, "https://steamcommunity.com/my/edit/settings") },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(DsSize.touchTarget)
                    .testTag("steam_privacy_settings_button"),
            ) {
                Text(
                    text = "Privacy Settings",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = "Open Steam Privacy Settings",
                    modifier = Modifier.size(13.dp),
                )
            }
        }
        if (showApiKeyField) {
            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = { Text("Steam Web API key (memory only)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("steam_api_key_input"),
            )
            Spacer(Modifier.height(DsSpace.xs))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    onSyncSteam(profileInput, apiKeyInput.takeIf { it.isNotBlank() })
                },
                enabled = !isSyncing && profileInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(DsSize.touchTarget)
                    .testTag("sync_steam_library_button"),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Syncing...")
                } else {
                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (linkedSteamProfile.isNotBlank()) "Re-sync Steam" else "Sync Steam")
                }
            }
            if (linkedSteamProfile.isNotBlank()) {
                OutlinedButton(
                    onClick = {
                        profileInput = ""
                        onDisconnect()
                    },
                    enabled = !isSyncing,
                    modifier = Modifier.height(DsSize.touchTarget),
                ) {
                    Text("Unlink")
                }
            }
        }
    }
}

@Composable
fun OtherStoreSyncItemRow(
    storeName: String,
    storeColor: androidx.compose.ui.graphics.Color,
    signInUrl: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
            .padding(horizontal = DsSpace.md, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(storeColor),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = storeName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "No public API • Export or paste games in Import tab",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = { openExternalUrl(context, signInUrl) },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(DsSize.touchTarget),
        ) {
            Text("Open", style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(4.dp))
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "Open $storeName", modifier = Modifier.size(13.dp))
        }
    }
}
