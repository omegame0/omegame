package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.LocalAppStrings
import com.example.core.RegionCurrency
import com.example.ui.theme.AppCustomization
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import com.example.ui.theme.DsStroke

@Composable
fun SettingsScreen(
    selectedLanguage: AppLanguage,
    region: RegionCurrency,
    activeThemeName: String,
    linkedStoresCount: Int,
    autoFreeWatchEnabled: Boolean,
    notifyFreeGamesEnabled: Boolean,
    notifyGiveawaysEnabled: Boolean,
    limitedTimeOnly: Boolean,
    hideClaimedDrops: Boolean,
    wishlistCount: Int,
    alertsCount: Int,
    claimedCount: Int,
    onLanguageSelected: (AppLanguage) -> Unit,
    onRegionSelected: (RegionCurrency) -> Unit,
    onOpenThemeStore: () -> Unit,
    onManageStores: () -> Unit,
    onToggleAutoFreeWatch: (Boolean) -> Unit,
    onToggleNotifyFreeGames: (Boolean) -> Unit,
    onToggleNotifyGiveaways: (Boolean) -> Unit,
    onToggleLimitedTimeOnly: (Boolean) -> Unit,
    onToggleHideClaimedDrops: (Boolean) -> Unit,
    onExportJson: () -> Unit,
    onExportMarkdown: () -> Unit,
    onClearCache: () -> Unit,
    onOpenAccountManager: () -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    ownerEmail: String? = null,
    customization: AppCustomization = AppCustomization(),
    onSaveBio: (String) -> Unit = {},
    onSelectGenre: (String) -> Unit = {},
    onSelectCardStyle: (String) -> Unit = {},
    onSelectCornerStyle: (String) -> Unit = {},
    onSelectFontScale: (String) -> Unit = {},
    onSelectDefaultTab: (String) -> Unit = {},
    onToggleShowSavingsBadge: (Boolean) -> Unit = {},
    onToggleShowStoreNames: (Boolean) -> Unit = {},
    onToggleCompactPrices: (Boolean) -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    showAdminConsole: Boolean = false,
    adminRoleLabel: String = "",
    onOpenAdminConsole: () -> Unit = {},
) {
    val strings = LocalAppStrings.current
    var bioDraft by remember(customization.bio) { mutableStateOf(customization.bio) }
    BackHandler { onBack() }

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
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = strings.backContentDesc,
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Spacer(Modifier.width(DsSpace.xs))
                    Column {
                        Text(
                            text = strings.settingsTitle,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = strings.settingsSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Language (English / العربية)
            item {
                SettingsCard(title = strings.languageSection, subtitle = strings.languageSubtitle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        AppLanguage.entries.forEach { lang ->
                            val selected = selectedLanguage == lang
                            FilterChip(
                                selected = selected,
                                onClick = { onLanguageSelected(lang) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Language,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = lang.nativeLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("settings_language_${lang.code}"),
                            )
                        }
                    }
                }
            }

            // Currency / Region
            item {
                SettingsCard(title = strings.currencySection) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        RegionCurrency.entries.forEach { curr ->
                            FilterChip(
                                selected = region == curr,
                                onClick = { onRegionSelected(curr) },
                                label = { Text("${curr.symbol} ${curr.code}", style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("settings_currency_${curr.code.lowercase()}"),
                            )
                        }
                    }
                }
            }

            // Cloud Customization (DB-backed under user's Google email)
            item {
                val genres = listOf("All", "Action", "RPG", "FPS", "Indie", "Strategy", "Co-Op")
                val cardStyles = listOf(
                    "compact" to "Compact",
                    "comfortable" to "Balanced",
                    "showcase" to "Showcase",
                )
                val cornerStyles = listOf(
                    "sharp" to "Sharp",
                    "rounded" to "Rounded",
                    "pill" to "Pill",
                )
                val fontScales = listOf(
                    "small" to "Small",
                    "normal" to "Normal",
                    "large" to "Large",
                )
                val defaultTabs = listOf(
                    "drops" to strings.navDrops,
                    "assets" to strings.navAssets,
                    "deals" to strings.navExplore,
                    "library" to strings.navLibrary,
                    "wishlist" to strings.navVault,
                )

                SettingsCard(
                    title = strings.dbCustomizationSection,
                    subtitle = strings.dbCustomizationSubtitle,
                ) {
                    Text(
                        text = strings.bioLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    OutlinedTextField(
                        value = bioDraft,
                        onValueChange = { if (it.length <= 160) bioDraft = it },
                        placeholder = { Text(strings.bioPlaceholder, style = MaterialTheme.typography.bodySmall) },
                        supportingText = { Text("${bioDraft.length}/160") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_bio_input"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = { onSaveBio(bioDraft) },
                            enabled = bioDraft != customization.bio,
                            shape = RoundedCornerShape(DsRadius.sm),
                            modifier = Modifier
                                .height(DsSize.compactButton)
                                .testTag("settings_save_bio"),
                        ) {
                            Text(strings.saveBioLabel, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    SettingsChipRow(
                        label = strings.favoriteGenreLabel,
                        options = genres.map { it to it },
                        selectedKey = customization.favoriteGenre,
                        tagPrefix = "settings_genre",
                        onSelect = onSelectGenre,
                    )
                    SettingsChipRow(
                        label = strings.cardStyleLabel,
                        options = cardStyles,
                        selectedKey = customization.cardStyle,
                        tagPrefix = "settings_card_style",
                        onSelect = onSelectCardStyle,
                    )
                    SettingsChipRow(
                        label = strings.cornerStyleLabel,
                        options = cornerStyles,
                        selectedKey = customization.cornerStyle,
                        tagPrefix = "settings_corner",
                        onSelect = onSelectCornerStyle,
                    )
                    SettingsChipRow(
                        label = strings.fontScaleLabel,
                        options = fontScales,
                        selectedKey = customization.fontScaleMode,
                        tagPrefix = "settings_font_scale",
                        onSelect = onSelectFontScale,
                    )
                    SettingsChipRow(
                        label = strings.defaultTabLabel,
                        options = defaultTabs,
                        selectedKey = customization.defaultTab,
                        tagPrefix = "settings_default_tab",
                        onSelect = onSelectDefaultTab,
                    )

                    Spacer(Modifier.height(DsSpace.xs))
                    SettingsToggleRow(
                        title = strings.showSavingsBadgeLabel,
                        subtitle = strings.showSavingsBadgeSub,
                        checked = customization.showSavingsBadge,
                        onCheckedChange = onToggleShowSavingsBadge,
                        testTag = "settings_toggle_savings_badge",
                    )
                    SettingsToggleRow(
                        title = strings.showStoreNamesLabel,
                        subtitle = strings.showStoreNamesSub,
                        checked = customization.showStoreNames,
                        onCheckedChange = onToggleShowStoreNames,
                        testTag = "settings_toggle_store_names",
                    )
                    SettingsToggleRow(
                        title = strings.compactPricesLabel,
                        subtitle = strings.compactPricesSub,
                        checked = customization.compactPrices,
                        onCheckedChange = onToggleCompactPrices,
                        testTag = "settings_toggle_compact_prices",
                    )
                }
            }

            // Appearance & Linked Stores
            item {
                SettingsCard(title = strings.appearanceSection) {
                    SettingsActionRow(
                        icon = Icons.Outlined.Palette,
                        title = strings.openThemeStore,
                        subtitle = activeThemeName,
                        onClick = onOpenThemeStore,
                        testTag = "settings_open_themes",
                    )
                    Spacer(Modifier.height(DsSpace.xs))
                    SettingsActionRow(
                        icon = Icons.Rounded.Link,
                        title = strings.manageStoresLabel,
                        subtitle = "${strings.storesSection}: $linkedStoresCount",
                        onClick = onManageStores,
                        testTag = "settings_manage_stores",
                    )
                    Spacer(Modifier.height(DsSpace.xs))
                    SettingsActionRow(
                        icon = Icons.Outlined.SystemUpdate,
                        title = "Check for Updates",
                        subtitle = "Version ${com.example.BuildConfig.VERSION_NAME} (#${com.example.BuildConfig.VERSION_CODE})",
                        onClick = onCheckForUpdates,
                        testTag = "settings_check_updates",
                    )
                    if (showAdminConsole) {
                        Spacer(Modifier.height(DsSpace.xs))
                        SettingsActionRow(
                            icon = Icons.Outlined.AdminPanelSettings,
                            title = if (adminRoleLabel == "Creator") "Creator & Admin Console" else "Admin Console",
                            subtitle = "Role: $adminRoleLabel • Push notifications & releases",
                            onClick = onOpenAdminConsole,
                            testTag = "settings_open_admin",
                        )
                    }
                }
            }

            // Notifications
            item {
                SettingsCard(title = strings.notificationsSection) {
                    SettingsToggleRow(
                        title = strings.autoFreeWatchLabel,
                        subtitle = strings.autoFreeWatchSub,
                        checked = autoFreeWatchEnabled,
                        onCheckedChange = onToggleAutoFreeWatch,
                        testTag = "settings_toggle_auto_free",
                    )
                    SettingsToggleRow(
                        title = strings.freeGameAlertsLabel,
                        subtitle = "Steam, Epic Games, GOG & itch.io",
                        checked = notifyFreeGamesEnabled,
                        onCheckedChange = onToggleNotifyFreeGames,
                        testTag = "settings_toggle_free_games",
                    )
                    SettingsToggleRow(
                        title = strings.giveawayAlertsLabel,
                        subtitle = "Store giveaways, Fab & Unity free assets",
                        checked = notifyGiveawaysEnabled,
                        onCheckedChange = onToggleNotifyGiveaways,
                        testTag = "settings_toggle_giveaways",
                    )
                }
            }

            // Drop Feed Defaults
            item {
                SettingsCard(title = strings.dropPrefsSection) {
                    SettingsToggleRow(
                        title = strings.limitedTimeOnlyLabel,
                        subtitle = strings.limitedTimeOnlySub,
                        checked = limitedTimeOnly,
                        onCheckedChange = onToggleLimitedTimeOnly,
                        testTag = "settings_toggle_limited_only",
                    )
                    SettingsToggleRow(
                        title = strings.hideClaimedLabel,
                        subtitle = strings.hideClaimedSub,
                        checked = hideClaimedDrops,
                        onCheckedChange = onToggleHideClaimedDrops,
                        testTag = "settings_toggle_hide_claimed",
                    )
                }
            }

            // Data & Export
            item {
                SettingsCard(
                    title = strings.dataSection,
                    subtitle = "$wishlistCount • $alertsCount • $claimedCount",
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        OutlinedButton(
                            onClick = onExportJson,
                            shape = RoundedCornerShape(DsRadius.sm),
                            modifier = Modifier
                                .weight(1f)
                                .height(DsSize.compactButton)
                                .testTag("settings_export_json"),
                        ) {
                            Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.exportJsonLabel, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = onExportMarkdown,
                            shape = RoundedCornerShape(DsRadius.sm),
                            modifier = Modifier
                                .weight(1f)
                                .height(DsSize.compactButton)
                                .testTag("settings_export_md"),
                        ) {
                            Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.exportMarkdownLabel, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Spacer(Modifier.height(DsSpace.xs))
                    SettingsActionRow(
                        icon = Icons.Outlined.CleaningServices,
                        title = strings.clearCacheLabel,
                        subtitle = "Room offline cache",
                        onClick = onClearCache,
                        testTag = "settings_clear_cache",
                    )
                }
            }

            // Account
            item {
                SettingsCard(title = strings.accountSection) {
                    if (!ownerEmail.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(DsRadius.sm))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.sm))
                                .padding(horizontal = DsSpace.md, vertical = 10.dp)
                                .testTag("settings_owner_email"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AlternateEmail,
                                contentDescription = strings.ownerEmailLabel,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(DsSpace.sm))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.ownerEmailLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = ownerEmail,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.height(DsSpace.xs))
                    }
                    SettingsActionRow(
                        icon = Icons.Outlined.ManageAccounts,
                        title = strings.accountManagerLabel,
                        subtitle = "ID, display name & data removal",
                        onClick = onOpenAccountManager,
                        testTag = "settings_open_account",
                    )
                    Spacer(Modifier.height(DsSpace.xs))
                    OutlinedButton(
                        onClick = onSignOut,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        shape = RoundedCornerShape(DsRadius.sm),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(DsSize.compactButton)
                            .testTag("settings_sign_out"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.signOutLabel, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Privacy & About
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(DsRadius.md))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
                        .padding(DsSpace.md),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(DsSpace.sm))
                    Column {
                        Text(
                            text = strings.aboutPrivacyTitle,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = strings.aboutPrivacyBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(DsSpace.lg))
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.lg))
            .background(MaterialTheme.colorScheme.surface)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
            .padding(DsSpace.md),
        verticalArrangement = Arrangement.spacedBy(DsSpace.xs),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(2.dp))
        content()
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(DsSpace.sm))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.sm))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.sm))
            .clickable(onClick = onClick)
            .padding(horizontal = DsSpace.md, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(DsSpace.sm))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SettingsChipRow(
    label: String,
    options: List<Pair<String, String>>,
    selectedKey: String,
    tagPrefix: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = DsSpace.xs),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            options.forEach { (key, title) ->
                FilterChip(
                    selected = selectedKey.equals(key, ignoreCase = true),
                    onClick = { onSelect(key) },
                    label = { Text(title, style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.testTag("${tagPrefix}_${key.lowercase().replace('-', '_')}"),
                )
            }
        }
    }
}
