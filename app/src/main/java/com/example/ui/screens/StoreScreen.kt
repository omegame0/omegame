package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MonetizationOn
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppStrings
import com.example.data.model.CoinLedgerEntryDoc
import com.example.data.model.UserProfileDoc
import com.example.ui.UiState
import com.example.ui.components.CosmeticItemCard
import com.example.ui.components.EmptyPlaceholderState
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.HairlineDivider
import com.example.ui.components.MysteryCrateCard
import com.example.ui.components.MysteryCrateOutcomeDialog
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.CrateOutcome
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import com.example.ui.theme.DsStroke
import com.example.ui.theme.OmegameThemeOption
import com.example.ui.theme.OmegameThemes
import com.example.ui.theme.StoreCatalog
import com.example.ui.theme.StoreCosmeticItem

private enum class StoreSection(val label: String) {
    THEMES("Themes"),
    COSMETICS("Cosmetics"),
    REWARDS("Crates & Web"),
    ACTIVITY("Activity"),
}

@Composable
fun StoreScreen(
    profile: UserProfileDoc?,
    activeThemeId: String,
    coinLedgerState: UiState<List<CoinLedgerEntryDoc>>,
    onOpenMysteryCrate: () -> Unit,
    onSelectOrUnlockCosmetic: (StoreCosmeticItem) -> Unit,
    onSelectOrUnlockTheme: (OmegameThemeOption) -> Unit,
    modifier: Modifier = Modifier,
    isStoreBusy: Boolean = false,
    lastCrateOutcome: CrateOutcome? = null,
    onClearCrateOutcome: () -> Unit = {},
    isOnline: Boolean = true,
    onRetry: () -> Unit = {},
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var selectedSection by rememberSaveable { mutableStateOf(StoreSection.THEMES) }

    val coinBalance = profile?.coinBalance ?: 0L
    val unlockedItems = remember(profile?.unlockedItems) {
        (profile?.unlockedItems ?: emptyList()).toSet() + StoreCatalog.FREE_ITEM_IDS
    }
    val unlockedThemes = remember(profile?.unlockedThemes) {
        (profile?.unlockedThemes ?: emptyList()).toSet() + OmegameThemes.FREE_IDS
    }
    val equippedBadge = remember(profile?.equippedBadgeId) {
        StoreCatalog.badgeById(profile?.equippedBadgeId ?: "badge_starter")
    }
    val equippedFrame = remember(profile?.equippedFrameId) {
        StoreCatalog.frameById(profile?.equippedFrameId ?: "frame_default")
    }
    val equippedTitle = profile?.equippedTitle?.takeIf { it.isNotBlank() } ?: "Player"
    val ledger = (coinLedgerState as? UiState.Success)?.data ?: emptyList()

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
            contentPadding = PaddingValues(
                start = DsLayout.screenGutter,
                end = DsLayout.screenGutter,
                top = DsSpace.md,
                bottom = DsSpace.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(DsSpace.md),
        ) {
            item {
                Column {
                    Text(
                        text = strings.storeTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = "100% ad-free app • Customize themes, badges, titles & frames",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!isOnline) {
                item(key = "store_offline_banner") { OfflineStatusBanner() }
            }

            // Clean Ad-Free Coin Wallet Hero Card
            item(key = "store_wallet_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DsRadius.lg))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
                        .padding(DsSpace.lg),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "COIN WALLET",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(DsRadius.sm),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(12.dp),
                                        )
                                        Spacer(Modifier.width(3.dp))
                                        Text(
                                            text = "AD-FREE APP",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(DsSpace.xs))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.MonetizationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(28.dp),
                                )
                                Spacer(Modifier.width(DsSpace.sm))
                                Text(
                                    text = coinBalance.toString(),
                                    style = MaterialTheme.typography.displaySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            Text(
                                text = "Ads have moved to the omegame website — zero ads inside this app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .border(
                                        width = 2.5.dp,
                                        color = equippedFrame.frameColor ?: MaterialTheme.colorScheme.outline,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = equippedBadge.badgeIcon ?: Icons.Rounded.Bolt,
                                    contentDescription = equippedBadge.name,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Text(
                                text = equippedTitle,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // Section Tabs
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                ) {
                    StoreSection.entries.forEach { section ->
                        FilterChip(
                            selected = selectedSection == section,
                            onClick = { selectedSection = section },
                            label = { Text(section.label, style = MaterialTheme.typography.labelLarge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("store_tab_${section.name.lowercase()}"),
                        )
                    }
                }
            }

            when (selectedSection) {
                StoreSection.THEMES -> {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(DsSize.iconMd),
                            )
                            Spacer(Modifier.width(DsSpace.sm))
                            Text(
                                text = "9 Matte Themes",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                    }

                    items(OmegameThemes.all, key = { it.id }) { theme ->
                        val unlocked = theme.id in unlockedThemes
                        val isSelected = activeThemeId == theme.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DsRadius.md))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(
                                    width = DsStroke.hairline,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(DsRadius.md),
                                )
                                .clickable(enabled = !isStoreBusy) { onSelectOrUnlockTheme(theme) }
                                .padding(DsSpace.md)
                                .testTag("theme_option_${theme.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(DsRadius.sm))
                                    .background(theme.previewSurface)
                                    .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.sm)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(theme.previewAccent),
                                )
                            }
                            Spacer(Modifier.width(DsSpace.md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = theme.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = theme.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            when {
                                isSelected -> Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(DsRadius.sm),
                                ) {
                                    Text(
                                        text = "Active",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                                unlocked -> OutlinedButton(
                                    onClick = { onSelectOrUnlockTheme(theme) },
                                    enabled = !isStoreBusy,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier.height(DsSize.compactButton),
                                ) {
                                    Text("Apply", style = MaterialTheme.typography.labelSmall)
                                }
                                else -> Button(
                                    onClick = { onSelectOrUnlockTheme(theme) },
                                    enabled = coinBalance >= theme.coinCost && !isStoreBusy,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.tertiary,
                                        contentColor = MaterialTheme.colorScheme.onTertiary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                    modifier = Modifier.height(DsSize.compactButton),
                                ) {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${theme.coinCost}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }

                StoreSection.COSMETICS -> {
                    item {
                        Text(
                            text = "Profile Badges",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    items(StoreCatalog.badges, key = { it.id }) { item ->
                        CosmeticItemCard(
                            item = item,
                            isUnlocked = item.id in unlockedItems,
                            isEquipped = equippedBadge.id == item.id,
                            coinBalance = coinBalance,
                            busy = isStoreBusy,
                            onClick = { onSelectOrUnlockCosmetic(item) },
                        )
                    }
                    item {
                        Text(
                            text = "Player Titles",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    items(StoreCatalog.titles, key = { it.id }) { item ->
                        CosmeticItemCard(
                            item = item,
                            isUnlocked = item.id in unlockedItems,
                            isEquipped = equippedTitle == (item.titleValue ?: item.name),
                            coinBalance = coinBalance,
                            busy = isStoreBusy,
                            onClick = { onSelectOrUnlockCosmetic(item) },
                        )
                    }
                    item {
                        Text(
                            text = "Avatar Frames",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    items(StoreCatalog.frames, key = { it.id }) { item ->
                        CosmeticItemCard(
                            item = item,
                            isUnlocked = item.id in unlockedItems,
                            isEquipped = equippedFrame.id == item.id,
                            coinBalance = coinBalance,
                            busy = isStoreBusy,
                            onClick = { onSelectOrUnlockCosmetic(item) },
                        )
                    }
                }

                StoreSection.REWARDS -> {
                    item {
                        MysteryCrateCard(
                            coinBalance = coinBalance,
                            busy = isStoreBusy,
                            onOpenCrate = onOpenMysteryCrate,
                        )
                    }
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(DsSize.iconMd),
                                )
                                Spacer(Modifier.width(DsSpace.sm))
                                Text(
                                    text = "Ads Moved to Website",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            Text(
                                text = "The omegame Android app is completely ad-free. All sponsored banners and rewarded ad previews live on the companion web site, keeping your in-app experience fast and clean.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = { openExternalUrl(context, com.example.core.OmegameBackendConfig.BASE_URL) },
                                shape = RoundedCornerShape(DsRadius.md),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(DsSize.compactButton)
                                    .testTag("open_web_deals_button"),
                            ) {
                                Text("Browse Live Free Drops on Web")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                StoreSection.ACTIVITY -> {
                    item {
                        Text(
                            text = "Coin Activity Ledger",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    when (coinLedgerState) {
                        is UiState.Error -> item(key = "ledger_error") {
                            ErrorRetryCard(
                                message = coinLedgerState.message,
                                onRetry = onRetry,
                            )
                        }
                        is UiState.Loading -> item(key = "ledger_loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(DsSpace.xl),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        is UiState.Success -> if (ledger.isEmpty()) {
                            item(key = "ledger_empty") {
                                EmptyPlaceholderState(
                                    icon = Icons.Outlined.ReceiptLong,
                                    title = "No coin activity recorded yet",
                                    subtitle = "Earn coins by marking free games owned or opening crates.",
                                )
                            }
                        } else {
                            items(items = ledger, key = { entry -> entry.id.ifBlank { "${entry.createdAt?.seconds ?: 0L}_${entry.description}" } }) { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(DsRadius.md))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
                                        .padding(horizontal = DsSpace.md, vertical = DsSpace.md),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = entry.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.width(DsSpace.sm))
                                    Text(
                                        text = if (entry.amount >= 0) "+${entry.amount}" else "${entry.amount}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (entry.amount >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    lastCrateOutcome?.let { outcome ->
        MysteryCrateOutcomeDialog(
            outcome = outcome,
            canOpenAnother = coinBalance >= StoreCatalog.MYSTERY_CRATE_COST && !isStoreBusy,
            onOpenAnother = onOpenMysteryCrate,
            onDismiss = onClearCrateOutcome,
        )
    }
}
