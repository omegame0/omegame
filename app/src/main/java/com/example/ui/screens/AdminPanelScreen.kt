package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.UserRole
import com.example.data.model.AssetOffer
import com.example.data.model.BroadcastHistoryItem
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import com.example.ui.theme.DsStroke

@Composable
fun AdminPanelScreen(
    role: UserRole,
    accountNumber: Long?,
    isBusy: Boolean,
    statusMessage: String?,
    onSendNotification: (type: String, title: String, message: String, link: String) -> Unit,
    onPublishRelease: (versionCode: Int, versionName: String, apkUrl: String, changelog: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    activeAssetDrops: List<AssetOffer> = emptyList(),
    onPublishAsset: (
        provider: String,
        title: String,
        claimUrl: String,
        imageUrl: String,
        description: String,
        endsAtIso: String,
        notify: Boolean,
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteAsset: (dropId: String) -> Unit = {},
    recentBroadcasts: List<BroadcastHistoryItem> = emptyList(),
    isLoadingBroadcasts: Boolean = false,
    onRefreshBroadcasts: () -> Unit = {},
) {
    BackHandler { onBack() }

    val showReleasesTab = role.canPublishUpdates
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(role.canSendNotifications) {
        if (role.canSendNotifications) {
            onRefreshBroadcasts()
        }
    }

    // Notification form state
    var notifType by rememberSaveable { mutableStateOf("free_game") }
    var notifTitle by rememberSaveable { mutableStateOf("") }
    var notifBody by rememberSaveable { mutableStateOf("") }
    var notifLink by rememberSaveable { mutableStateOf("") }

    // Creator Release form state
    var verCodeInput by rememberSaveable { mutableStateOf((BuildConfig.VERSION_CODE + 1).toString()) }
    var verNameInput by rememberSaveable { mutableStateOf("1.0.2") }
    var apkUrlInput by rememberSaveable { mutableStateOf("") }
    var changelogInput by rememberSaveable { mutableStateOf("") }

    // Creator Asset Offer form state (Fab / Unity)
    var assetProvider by rememberSaveable { mutableStateOf("fab") }
    var assetTitle by rememberSaveable { mutableStateOf("") }
    var assetClaimUrl by rememberSaveable { mutableStateOf("https://www.fab.com/limited-time-free") }
    var assetImageUrl by rememberSaveable { mutableStateOf("") }
    var assetDescription by rememberSaveable { mutableStateOf("") }
    var assetEndsAtIso by rememberSaveable { mutableStateOf(futureIsoDays(14)) }
    var assetNotifyUsers by rememberSaveable { mutableStateOf(true) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = DsLayout.contentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = DsSpace.md),
            verticalArrangement = Arrangement.spacedBy(DsSpace.md),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("admin_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (showReleasesTab) "Creator & Admin" else "Admin Console",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Verified role: ${role.label} (ID #${accountNumber ?: "?"}) • Enforced server-side",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            if (!role.canSendNotifications) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DsRadius.lg))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
                            .padding(DsSpace.xl),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text("Access Denied", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "Only ID 0 (Creator) and ID 1 (Admin) can open this panel. Permissions are verified on the server from your signed-in session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                return@LazyColumn
            }

            if (showReleasesTab) {
                item {
                    TabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("Notify") },
                            icon = { Icon(Icons.Outlined.Campaign, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("admin_tab_notifications"),
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Update") },
                            icon = { Icon(Icons.Outlined.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("admin_tab_publish"),
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("Assets") },
                            icon = { Icon(Icons.Outlined.Category, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.testTag("admin_tab_assets"),
                        )
                    }
                }
            }

            if (!statusMessage.isNullOrBlank()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(DsRadius.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            if (selectedTab == 0 || !showReleasesTab) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DsRadius.lg))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
                            .padding(DsSpace.md),
                        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        Text(
                            text = "Send Push Notification (FCM)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Broadcasts via Firebase Cloud Messaging to all subscribed users (topic: omegame_all).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpace.xs)) {
                            listOf("free_game" to "Free Game", "new_update" to "New Update", "custom" to "Custom").forEach { (key, label) ->
                                FilterChip(
                                    selected = notifType == key,
                                    onClick = { notifType = key },
                                    label = { Text(label) },
                                    modifier = Modifier
                                        .height(DsSize.touchTarget)
                                        .testTag("admin_notif_type_$key"),
                                )
                            }
                        }
                        OutlinedTextField(
                            value = notifTitle,
                            onValueChange = { if (it.length <= 120) notifTitle = it },
                            label = { Text("Title") },
                            placeholder = { Text("e.g. Free game live now!") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_notif_title_input"),
                        )
                        OutlinedTextField(
                            value = notifBody,
                            onValueChange = { if (it.length <= 400) notifBody = it },
                            label = { Text("Message") },
                            placeholder = { Text("Write a short announcement...") },
                            minLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_notif_body_input"),
                        )
                        OutlinedTextField(
                            value = notifLink,
                            onValueChange = { notifLink = it },
                            label = { Text("Optional Link (https://...)") },
                            placeholder = { Text("https://store.epicgames.com/...") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_notif_link_input"),
                        )
                        Button(
                            onClick = {
                                onSendNotification(notifType, notifTitle.trim(), notifBody.trim(), notifLink.trim())
                            },
                            enabled = !isBusy && notifTitle.trim().isNotBlank() && notifBody.trim().isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(DsSize.touchTarget)
                                .testTag("admin_send_notification_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Send Notification")
                            }
                        }
                    }
                }
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = DsSpace.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Recent Broadcasts & Delivery",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        IconButton(
                            onClick = onRefreshBroadcasts,
                            enabled = !isLoadingBroadcasts,
                            modifier = Modifier.testTag("admin_refresh_broadcasts_button"),
                        ) {
                            if (isLoadingBroadcasts) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh delivery status")
                            }
                        }
                    }
                }
                if (recentBroadcasts.isEmpty()) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(DsRadius.md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md)),
                        ) {
                            Text(
                                text = if (isLoadingBroadcasts) "Loading broadcast delivery logs..." else "No broadcasts recorded yet. Send a test notification above to verify FCM delivery and database logging.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(DsSpace.md),
                            )
                        }
                    }
                } else {
                    recentBroadcasts.forEach { item ->
                        item(key = "bc_history_${item.id}") {
                            BroadcastDeliveryCard(item = item)
                        }
                    }
                }
            } else if (selectedTab == 1) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DsRadius.lg))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
                            .padding(DsSpace.md),
                        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        Text(
                            text = "Publish APK Update (Creator ID 0)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Upload your signed APK to your release host (using the same signing key and a higher versionCode), paste the direct HTTPS APK link below, then publish to notify all users.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpace.sm)) {
                            OutlinedTextField(
                                value = verCodeInput,
                                onValueChange = { ch -> verCodeInput = ch.filter { it.isDigit() } },
                                label = { Text("versionCode") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("creator_version_code_input"),
                            )
                            OutlinedTextField(
                                value = verNameInput,
                                onValueChange = { verNameInput = it },
                                label = { Text("versionName") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("creator_version_name_input"),
                            )
                        }
                        OutlinedTextField(
                            value = apkUrlInput,
                            onValueChange = { apkUrlInput = it },
                            label = { Text("Direct APK URL (https://...)") },
                            placeholder = { Text("https://github.com/YOUR_USER/YOUR_REPO/releases/download/v1.0.2/omegame.apk") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_apk_url_input"),
                        )
                        OutlinedTextField(
                            value = changelogInput,
                            onValueChange = { changelogInput = it },
                            label = { Text("Changelog") },
                            placeholder = { Text("What's new in this update...") },
                            minLines = 3,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_changelog_input"),
                        )
                        val parsedCode = verCodeInput.toIntOrNull() ?: 0
                        Button(
                            onClick = {
                                onPublishRelease(
                                    parsedCode,
                                    verNameInput.trim(),
                                    apkUrlInput.trim(),
                                    changelogInput.trim(),
                                )
                            },
                            enabled = !isBusy && parsedCode > 0 && verNameInput.isNotBlank() && apkUrlInput.startsWith("https://"),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(DsSize.touchTarget)
                                .testTag("creator_publish_release_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Icon(Icons.Outlined.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Publish & Notify Users")
                            }
                        }
                    }
                }
            } else {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(DsRadius.lg))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
                            .padding(DsSpace.md),
                        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        Text(
                            text = "Publish Fab / Unity Free Asset",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = "Expired offers are hidden automatically. Never invent offers — paste official Fab or Unity Asset Store links.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpace.sm)) {
                            listOf("fab" to "Fab Free", "unity" to "Unity Weekly").forEach { (key, label) ->
                                FilterChip(
                                    selected = assetProvider == key,
                                    onClick = {
                                        assetProvider = key
                                        if (assetClaimUrl.isBlank() ||
                                            assetClaimUrl.startsWith("https://www.fab.com/limited-time-free") ||
                                            assetClaimUrl.startsWith("https://assetstore.unity.com/publisher-of-the-week")
                                        ) {
                                            assetClaimUrl = if (key == "fab") {
                                                "https://www.fab.com/limited-time-free"
                                            } else {
                                                "https://assetstore.unity.com/publisher-of-the-week"
                                            }
                                        }
                                        assetEndsAtIso = futureIsoDays(if (key == "fab") 14 else 7)
                                    },
                                    label = { Text(label) },
                                    modifier = Modifier
                                        .height(DsSize.touchTarget)
                                        .testTag("creator_asset_provider_$key"),
                                )
                            }
                        }
                        OutlinedTextField(
                            value = assetTitle,
                            onValueChange = { if (it.length <= 140) assetTitle = it },
                            label = { Text("Asset Title") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_asset_title_input"),
                        )
                        OutlinedTextField(
                            value = assetClaimUrl,
                            onValueChange = { assetClaimUrl = it },
                            label = { Text("Claim URL (https://...)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_asset_claim_url_input"),
                        )
                        OutlinedTextField(
                            value = assetImageUrl,
                            onValueChange = { assetImageUrl = it },
                            label = { Text("Optional Image URL (https://...)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_asset_image_url_input"),
                        )
                        OutlinedTextField(
                            value = assetDescription,
                            onValueChange = { if (it.length <= 600) assetDescription = it },
                            label = { Text("Short Description") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_asset_desc_input"),
                        )
                        OutlinedTextField(
                            value = assetEndsAtIso,
                            onValueChange = { assetEndsAtIso = it },
                            label = { Text("End Date ISO (UTC)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("creator_asset_end_input"),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(DsSpace.sm)) {
                            OutlinedButton(
                                onClick = { assetEndsAtIso = futureIsoDays(7) },
                                modifier = Modifier.height(DsSize.touchTarget),
                            ) {
                                Text("+7 days")
                            }
                            OutlinedButton(
                                onClick = { assetEndsAtIso = futureIsoDays(14) },
                                modifier = Modifier.height(DsSize.touchTarget),
                            ) {
                                Text("+14 days")
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Notify all users (FCM)", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = assetNotifyUsers,
                                onCheckedChange = { assetNotifyUsers = it },
                                modifier = Modifier.testTag("creator_asset_notify_switch"),
                            )
                        }
                        Button(
                            onClick = {
                                onPublishAsset(
                                    assetProvider,
                                    assetTitle.trim(),
                                    assetClaimUrl.trim(),
                                    assetImageUrl.trim(),
                                    assetDescription.trim(),
                                    assetEndsAtIso.trim(),
                                    assetNotifyUsers,
                                )
                            },
                            enabled = !isBusy && assetTitle.isNotBlank() && assetClaimUrl.startsWith("https://") && assetEndsAtIso.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(DsSize.touchTarget)
                                .testTag("creator_publish_asset_button"),
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            } else {
                                Text("Publish Asset Offer")
                            }
                        }
                    }
                }
                if (activeAssetDrops.isNotEmpty()) {
                    item {
                        Text(
                            text = "Active Published Offers (${activeAssetDrops.size})",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(top = DsSpace.xs),
                        )
                    }
                    activeAssetDrops.forEach { offer ->
                        item(key = "active_drop_${offer.id}") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(DsRadius.md))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
                                    .padding(horizontal = DsSpace.md, vertical = DsSpace.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(offer.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                    Text(
                                        offer.provider.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteAsset(offer.id) },
                                    modifier = Modifier.testTag("creator_delete_asset_${offer.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete ${offer.title}",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun futureIsoDays(days: Int): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(System.currentTimeMillis() + days * 24L * 3600L * 1000L))
}

@Composable
private fun BroadcastDeliveryCard(item: BroadcastHistoryItem) {
    val (badgeLabel, badgeBg, badgeFg) = when (item.deliveryStatus) {
        "fcm_sent" -> Triple(
            "FCM Sent",
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        "fcm_failed" -> Triple(
            "FCM Failed",
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
        )
        else -> Triple(
            "DB Only",
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val formattedDate = rememberFormattedBroadcastTime(item.createdAtEpoch)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
            .padding(DsSpace.md)
            .testTag("broadcast_delivery_card_${item.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                modifier = Modifier.weight(1f).padding(end = DsSpace.xs),
            )
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(DsRadius.sm),
            ) {
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = badgeFg,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        val totalAudience = maxOf(item.targetUserCount, item.subscribedCount)
        val confirmText = if (totalAudience > 0) {
            "${item.receivedCount} / $totalAudience ${if (totalAudience == 1) "user" else "users"} confirmed"
        } else {
            "${item.receivedCount} ${if (item.receivedCount == 1) "user" else "users"} confirmed"
        }
        Text(
            text = "${item.type.replace('_', ' ')} • $formattedDate • $confirmText",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!item.fcmMessageId.isNullOrBlank()) {
            Text(
                text = "FCM ID: ${item.fcmMessageId}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        } else if (!item.fcmError.isNullOrBlank()) {
            Text(
                text = item.fcmError,
                style = MaterialTheme.typography.labelSmall,
                color = if (item.deliveryStatus == "fcm_failed") {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

private fun rememberFormattedBroadcastTime(epochMs: Long): String {
    if (epochMs <= 0L) return "Pending"
    val sdf = SimpleDateFormat("MMM d, HH:mm", Locale.US)
    return sdf.format(Date(epochMs))
}
