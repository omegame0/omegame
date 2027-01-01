package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.core.ExportVaultHelper
import com.example.core.LinkedStoreCatalog
import com.example.core.LocalAppStrings
import com.example.core.RegionCurrency
import com.example.data.model.DropCategory
import com.example.data.model.DropPlatformGroup
import com.example.data.model.DropSortOption
import com.example.data.model.FreeToPlayGame
import com.example.data.model.GiveawayItem
import com.example.ui.UiState
import com.example.ui.components.DiscountPill
import com.example.ui.components.EmptyPlaceholderState
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.FreeGiftsSummaryCard
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.OmegameIcons
import com.example.ui.components.PlatformSectionHeader
import com.example.ui.components.StoreBadgePill
import com.example.ui.components.formatCountdown
import com.example.ui.components.openExternalUrl
import com.example.ui.components.sharePlainText
import com.example.ui.components.tactileClickable
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace

private val primaryPlatformFilters = listOf(
    "all" to "All Platforms",
    "pc" to "PC",
    "mobile" to "Mobile",
    "console" to "Console",
)

private val pcStoreFilters = listOf(
    "steam" to "Steam",
    "epic" to "Epic",
    "gog" to "GOG",
    "itch" to "Itch.io",
    "amazon" to "Amazon",
)

private val typeFilters = listOf(
    "all" to "All Gifts",
    "free_game" to "Free Games",
    "giveaway" to "Giveaways",
)

private val sourceFilters = listOf(
    "all" to "All Sources",
    "Epic Games" to "Epic Games",
    "GOG" to "GOG",
    "Steam" to "Steam",
    "itch.io" to "itch.io",
)

@Composable
fun DropsScreen(
    giveawaysState: UiState<List<GiveawayItem>>,
    selectedPlatform: String,
    selectedType: String,
    claimedIds: Set<String>,
    totalSavedUsd: Double,
    autoFreeWatchEnabled: Boolean,
    linkedStoreIds: Set<String>,
    region: RegionCurrency,
    isOnline: Boolean,
    isRefreshing: Boolean,
    onPlatformSelected: (String) -> Unit,
    onTypeSelected: (String) -> Unit,
    onToggleClaim: (GiveawayItem) -> Unit,
    onToggleAutoFreeWatch: (Boolean) -> Unit,
    onManageStores: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    selectedSource: String = "all",
    unreadNotificationCount: Int = 0,
    onSourceSelected: (String) -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    allGiveaways: List<GiveawayItem> = (giveawaysState as? UiState.Success)?.data ?: emptyList(),
    dropSearchQuery: String = "",
    selectedDropSort: DropSortOption = DropSortOption.LINKED_FIRST,
    hideClaimedDrops: Boolean = false,
    limitedTimeOnly: Boolean = false,
    onDropSearchChange: (String) -> Unit = {},
    onDropSortSelected: (DropSortOption) -> Unit = {},
    onToggleHideClaimed: (Boolean) -> Unit = {},
    onToggleLimitedTimeOnly: (Boolean) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    freeToPlayState: UiState<List<FreeToPlayGame>> = UiState.Loading,
    filteredFreeToPlay: List<FreeToPlayGame> = emptyList(),
    f2pGenres: List<String> = listOf("All"),
    f2pTotalCount: Int = 0,
    f2pSearchQuery: String = "",
    selectedF2pGenre: String = "All",
    f2pErrorBanner: String? = null,
    isF2pRefreshing: Boolean = false,
    onF2pSearchChange: (String) -> Unit = {},
    onF2pGenreSelected: (String) -> Unit = {},
    onRetryFreeToPlay: () -> Unit = {},
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val haptics = LocalHapticFeedback.current
    var activeSubTab by rememberSaveable { mutableIntStateOf(0) }
    val previewBanner = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_brand_drops_1798141520443)
    } else {
        null
    }
    val bannerRequest = remember(context) {
        ImageRequest.Builder(context)
            .data(R.drawable.img_brand_drops_1798141520443)
            .size(960, 420)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }

    val orderedGiveaways = remember(giveawaysState) {
        (giveawaysState as? UiState.Success)?.data ?: emptyList()
    }

    val nextUnclaimedDrop = remember(orderedGiveaways, claimedIds) {
        orderedGiveaways.firstOrNull { !claimedIds.contains(it.giveawayId) }
    }

    val unclaimedReadyCount = remember(orderedGiveaways, claimedIds, linkedStoreIds) {
        orderedGiveaways.count {
            !claimedIds.contains(it.giveawayId) &&
                LinkedStoreCatalog.matchesLinkedStore(it.platforms, linkedStoreIds)
        }
    }

    val totalUnclaimedUsd = remember(orderedGiveaways, claimedIds) {
        orderedGiveaways
            .filterNot { claimedIds.contains(it.giveawayId) }
            .sumOf { it.worthUsd }
    }

    val isPcStoreSelected = selectedPlatform.lowercase() in setOf("pc", "steam", "epic", "gog", "itch", "amazon")
    val platformSections = remember(orderedGiveaways, selectedPlatform) {
        val groupsToShow = when (selectedPlatform.lowercase()) {
            "pc", "steam", "epic", "gog", "itch", "amazon" -> listOf(DropPlatformGroup.PC)
            "mobile" -> listOf(DropPlatformGroup.MOBILE)
            "console" -> listOf(DropPlatformGroup.CONSOLE)
            else -> listOf(DropPlatformGroup.PC, DropPlatformGroup.MOBILE, DropPlatformGroup.CONSOLE)
        }
        groupsToShow.map { group ->
            group to orderedGiveaways.filter { DropPlatformGroup.matches(it.platforms, group) }
        }.filter { (_, items) -> items.isNotEmpty() }
    }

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
            contentPadding = PaddingValues(bottom = DsSpace.xl),
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = DsLayout.screenGutter, end = DsSpace.sm, top = DsSpace.md, bottom = DsSpace.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.dropsTitle,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = strings.dropsSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("open_notifications_button"),
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationCount > 0) {
                                    Badge(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ) {
                                        Text(
                                            text = if (unreadNotificationCount > 9) "9+" else unreadNotificationCount.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = "Open notifications",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("open_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = strings.openSettingsContentDesc,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("refresh_drops_button"),
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh free drops",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (!isOnline) {
                item(key = "drops_offline_banner") { OfflineStatusBanner() }
            }

            item(key = "drops_subtab_switcher") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.xs)
                        .clip(RoundedCornerShape(DsRadius.md))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val dropsTabSelected = activeSubTab == 0
                    Surface(
                        color = if (dropsTabSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = RoundedCornerShape(DsRadius.sm),
                        modifier = Modifier
                            .weight(1f)
                            .height(DsSize.touchTarget)
                            .clip(RoundedCornerShape(DsRadius.sm))
                            .clickable { activeSubTab = 0 }
                            .testTag("drops_subtab_giveaways"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.dropsAndGiftsTab,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (dropsTabSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    val f2pSelected = activeSubTab == 1
                    Surface(
                        color = if (f2pSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = RoundedCornerShape(DsRadius.sm),
                        modifier = Modifier
                            .weight(1f)
                            .height(DsSize.touchTarget)
                            .clip(RoundedCornerShape(DsRadius.sm))
                            .clickable { activeSubTab = 1 }
                            .testTag("drops_subtab_f2p"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (f2pTotalCount > 0) "${strings.freeToPlayTab} ($f2pTotalCount)" else strings.freeToPlayTab,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (f2pSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (activeSubTab == 1) {
                freeToPlayTabItems(
                    state = freeToPlayState,
                    filteredGames = filteredFreeToPlay,
                    genres = f2pGenres,
                    totalCount = f2pTotalCount,
                    searchQuery = f2pSearchQuery,
                    selectedGenre = selectedF2pGenre,
                    errorBanner = f2pErrorBanner,
                    isRefreshing = isF2pRefreshing,
                    claimedIds = claimedIds,
                    region = region,
                    onSearchChange = onF2pSearchChange,
                    onGenreSelected = onF2pGenreSelected,
                    onRetry = onRetryFreeToPlay,
                    onToggleClaim = onToggleClaim,
                )
            } else {
            // Editorial Matte Banner (no heavy gradient overlay)
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.sm)
                        .clip(RoundedCornerShape(DsRadius.lg))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
                        .background(MaterialTheme.colorScheme.surface),
                ) {
                    AsyncImage(
                        model = bannerRequest,
                        contentDescription = "Minimalist gaming cartridges on dark slate",
                        placeholder = previewBanner,
                        error = previewBanner,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 7f),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = DsSpace.lg, vertical = DsSpace.md),
                    ) {
                        Text(
                            text = "AVAILABLE NOW",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(DsSpace.xs))
                        Text(
                            text = if (totalUnclaimedUsd > 0) {
                                region.formatPrice(totalUnclaimedUsd)
                            } else {
                                "100% Off"
                            },
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(DsSpace.xxs))
                        Text(
                            text = "Vault saved ${region.formatPrice(totalSavedUsd)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Free Gifts Card with PC / Mobile / Console Breakdown
            item {
                FreeGiftsSummaryCard(
                    allGiveaways = allGiveaways,
                    claimedIds = claimedIds,
                    selectedPlatform = selectedPlatform,
                    region = region,
                    onSelectPlatformGroup = { group ->
                        onPlatformSelected(group?.id ?: "all")
                    },
                    modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.xs),
                )
            }

            // Simplified High-Conversion Action Hub
            item {
                QuickClaimHubCard(
                    autoFreeWatchEnabled = autoFreeWatchEnabled,
                    linkedCount = linkedStoreIds.size,
                    unclaimedReadyCount = unclaimedReadyCount,
                    nextDrop = nextUnclaimedDrop,
                    onToggleAutoFreeWatch = onToggleAutoFreeWatch,
                    onClaimNext = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        nextUnclaimedDrop?.let { drop ->
                            openExternalUrl(context, drop.openGiveawayUrl)
                        }
                    },
                    onManageStores = onManageStores,
                    modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.xs),
                )
                Spacer(Modifier.height(DsSpace.sm))
            }

            // Primary Platform Division Strip (All / PC / Mobile / Console)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = DsLayout.screenGutter),
                    horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                ) {
                    items(primaryPlatformFilters, key = { "plat_${it.first}" }) { (key, label) ->
                        FilterChip(
                            selected = selectedPlatform.equals(key, ignoreCase = true) ||
                                (key == "pc" && selectedPlatform.lowercase() in setOf("steam", "epic", "gog", "itch", "amazon")),
                            onClick = { onPlatformSelected(key) },
                            label = { Text(label, style = MaterialTheme.typography.labelLarge) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("platform_filter_$key"),
                        )
                    }
                }
            }

            // PC Sub-store Chips (shown only on All or PC views)
            if (selectedPlatform == "all" || isPcStoreSelected) {
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        items(pcStoreFilters, key = { "pc_${it.first}" }) { (key, label) ->
                            FilterChip(
                                selected = selectedPlatform.equals(key, ignoreCase = true),
                                onClick = {
                                    onPlatformSelected(if (selectedPlatform == key) "pc" else key)
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    selectedLabelColor = MaterialTheme.colorScheme.onBackground,
                                ),
                                modifier = Modifier.testTag("pc_store_filter_$key"),
                            )
                        }
                    }
                }
            }

            // Classification Filter Strip (All Gifts / Free Games / Giveaways)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = DsSpace.xs),
                    horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                ) {
                    items(typeFilters, key = { "type_${it.first}" }) { (key, label) ->
                        FilterChip(
                            selected = selectedType == key,
                            onClick = { onTypeSelected(key) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when (key) {
                                    "free_game" -> MaterialTheme.colorScheme.primaryContainer
                                    "giveaway" -> MaterialTheme.colorScheme.tertiaryContainer
                                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                selectedLabelColor = when (key) {
                                    "free_game" -> MaterialTheme.colorScheme.primary
                                    "giveaway" -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onBackground
                                },
                            ),
                            modifier = Modifier.testTag("drop_class_filter_$key"),
                        )
                    }
                }
            }

            // Source Filter Strip
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                ) {
                    items(sourceFilters, key = { "src_${it.first}" }) { (key, label) ->
                        FilterChip(
                            selected = selectedSource == key,
                            onClick = { onSourceSelected(key) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.secondary,
                            ),
                            modifier = Modifier.testTag("drop_source_filter_${key.lowercase().replace(" ", "_")}"),
                        )
                    }
                }
                Spacer(Modifier.height(DsSpace.xs))
            }

            // Instant Drop Search Bar
            item {
                OutlinedTextField(
                    value = dropSearchQuery,
                    onValueChange = onDropSearchChange,
                    placeholder = {
                        Text(
                            text = "Search free games, stores, or keys...",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search drops",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        if (dropSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { onDropSearchChange("") },
                                modifier = Modifier.testTag("clear_drop_search_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(DsRadius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.xs)
                        .testTag("drop_search_input"),
                )
            }

            // Community Power-User Toggles & Sort Row (Hide Claimed, Limited-Time, Sort)
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                ) {
                    item {
                        FilterChip(
                            selected = limitedTimeOnly,
                            onClick = { onToggleLimitedTimeOnly(!limitedTimeOnly) },
                            label = { Text("Limited-Time Only", style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.tertiary,
                            ),
                            modifier = Modifier.testTag("filter_limited_time_only"),
                        )
                    }
                    item {
                        FilterChip(
                            selected = hideClaimedDrops,
                            onClick = { onToggleHideClaimed(!hideClaimedDrops) },
                            label = {
                                val label = if (claimedIds.isNotEmpty()) {
                                    "Hide Claimed (${claimedIds.size})"
                                } else {
                                    "Hide Claimed"
                                }
                                Text(label, style = MaterialTheme.typography.labelSmall)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("filter_hide_claimed"),
                        )
                    }
                    items(DropSortOption.entries, key = { "sort_${it.id}" }) { sort ->
                        FilterChip(
                            selected = selectedDropSort == sort,
                            onClick = { onDropSortSelected(sort) },
                            label = { Text(sort.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                selectedLabelColor = MaterialTheme.colorScheme.onBackground,
                            ),
                            modifier = Modifier.testTag("drop_sort_${sort.id}"),
                        )
                    }
                }
                Spacer(Modifier.height(DsSpace.xs))
            }

            when (giveawaysState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 64.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 2.dp,
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        ErrorRetryCard(
                            message = giveawaysState.message,
                            onRetry = onRefresh,
                        )
                    }
                }

                is UiState.Success -> {
                    if (platformSections.isEmpty()) {
                        item {
                            EmptyPlaceholderState(
                                icon = OmegameIcons.DropTag,
                                title = "No matching gifts",
                                subtitle = "Switch platform or source filters to see all active free games and giveaways.",
                            )
                        }
                    } else {
                        platformSections.forEach { (group, groupItems) ->
                            item(key = "header_${group.id}") {
                                PlatformSectionHeader(
                                    group = group,
                                    itemCount = groupItems.size,
                                    showOnlyAction = selectedPlatform == "all",
                                    onFilterToGroup = { onPlatformSelected(group.id) },
                                    modifier = Modifier.padding(
                                        start = DsLayout.screenGutter,
                                        end = DsLayout.screenGutter,
                                        top = DsSpace.md,
                                        bottom = DsSpace.xs,
                                    ),
                                )
                            }
                            items(groupItems, key = { "${group.id}_${it.giveawayId}" }) { item ->
                                val isClaimed = claimedIds.contains(item.giveawayId)
                                val isLinkedStore = LinkedStoreCatalog.matchesLinkedStore(item.platforms, linkedStoreIds)
                                GiveawayCard(
                                    item = item,
                                    platformGroupLabel = group.label.uppercase(),
                                    isClaimed = isClaimed,
                                    isLinkedStore = isLinkedStore,
                                    region = region,
                                    onClaimClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openExternalUrl(context, item.openGiveawayUrl)
                                    },
                                    onToggleClaimed = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleClaim(item)
                                    },
                                    modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = 6.dp),
                                )
                            }
                        }
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = DsSpace.lg, horizontal = DsLayout.screenGutter),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(R.string.attribution_sources),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
private fun QuickClaimHubCard(
    autoFreeWatchEnabled: Boolean,
    linkedCount: Int,
    unclaimedReadyCount: Int,
    nextDrop: GiveawayItem?,
    onToggleAutoFreeWatch: (Boolean) -> Unit,
    onClaimNext: () -> Unit,
    onManageStores: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Drop Watch",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = if (unclaimedReadyCount > 0) {
                        "$unclaimedReadyCount ready on linked stores"
                    } else {
                        "Notify when paid games go free"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = autoFreeWatchEnabled,
                onCheckedChange = onToggleAutoFreeWatch,
                modifier = Modifier.testTag("auto_free_watch_switch"),
            )
        }
        Spacer(Modifier.height(DsSpace.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            Button(
                onClick = onClaimNext,
                enabled = nextDrop != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(DsRadius.sm),
                modifier = Modifier
                    .weight(1f)
                    .height(DsSize.compactButton)
                    .testTag("claim_next_free_button"),
            ) {
                Text(
                    text = if (nextDrop != null) "Claim Next Free" else "All Claimed",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
                if (nextDrop != null) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            OutlinedButton(
                onClick = onManageStores,
                shape = RoundedCornerShape(DsRadius.sm),
                modifier = Modifier
                    .height(DsSize.compactButton)
                    .testTag("manage_stores_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Link,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Stores ($linkedCount)",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun GiveawayCard(
    item: GiveawayItem,
    platformGroupLabel: String,
    isClaimed: Boolean,
    isLinkedStore: Boolean,
    region: RegionCurrency,
    onClaimClick: () -> Unit,
    onToggleClaimed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val (countdownText, isUrgent) = remember(item.endDate) { formatCountdown(item.endDate) }
    val imageUrl = item.image.ifBlank { item.thumbnail }
    val imageRequest = remember(imageUrl) {
        ImageRequest.Builder(context)
            .data(imageUrl)
            .size(720, 380)
            .allowHardware(true)
            .crossfade(false)
            .build()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.lg))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (isClaimed) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(DsRadius.lg),
            )
            .tactileClickable(onClick = onClaimClick),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = imageRequest,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 8.5f)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            )
            // Opaque matte badges (no translucent glassmorphism)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DsSpace.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val isFreeGame = item.dropCategory == DropCategory.FREE_GAME
                    DiscountPill(
                        text = if (isClaimed) "CLAIMED" else if (isFreeGame) "FREE GAME" else "GIVEAWAY",
                        isFreeOrLow = !isClaimed && isFreeGame,
                    )
                    if (!isClaimed && !isFreeGame) {
                        Surface(
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = item.sourceName.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    } else if (isLinkedStore && !isClaimed) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                text = "1-TAP",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
                Surface(
                    color = if (isUrgent) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = if (isUrgent) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = countdownText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isUrgent) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onBackground,
                        )
                    }
                }
            }
        }

        Column(modifier = Modifier.padding(DsSpace.lg)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = platformGroupLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    StoreBadgePill(storeName = item.platforms.split(",").firstOrNull()?.trim() ?: "PC")
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = item.sourceName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (item.worthUsd > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = region.formatPrice(item.worthUsd),
                            style = MaterialTheme.typography.labelMedium.copy(
                                textDecoration = TextDecoration.LineThrough,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "FREE",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Spacer(Modifier.height(DsSpace.sm))

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (item.description.isNotBlank()) {
                Spacer(Modifier.height(DsSpace.xs))
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(DsSpace.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
            ) {
                Button(
                    onClick = onClaimClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(DsRadius.sm),
                    modifier = Modifier
                        .weight(1f)
                        .height(DsSize.compactButton)
                        .testTag("claim_giveaway_${item.giveawayId}"),
                ) {
                    Text("Claim on Store", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                }
                OutlinedButton(
                    onClick = onToggleClaimed,
                    shape = RoundedCornerShape(DsRadius.sm),
                    modifier = Modifier
                        .height(DsSize.compactButton)
                        .testTag("mark_claimed_${item.giveawayId}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = if (isClaimed) "Claimed" else "Mark owned",
                        tint = if (isClaimed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isClaimed) "Owned" else "Mark",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isClaimed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(
                    onClick = {
                        val shareText = ExportVaultHelper.formatGiveawayShareText(item, region)
                        sharePlainText(context, item.title, shareText)
                    },
                    modifier = Modifier.testTag("share_giveaway_${item.giveawayId}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share ${item.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}
