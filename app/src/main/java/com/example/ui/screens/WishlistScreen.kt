package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.AddAlert
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.core.LinkedStoreCatalog
import com.example.core.LocalAppStrings
import com.example.core.RegionCurrency
import com.example.data.model.ClaimedGiveawayDoc
import com.example.data.model.DealItem
import com.example.data.model.ImportedLibraryGame
import com.example.data.model.PriceAlertDoc
import com.example.data.model.UserProfileDoc
import com.example.data.model.WishlistEntry
import com.example.ui.UiState
import com.example.ui.components.CleanGameCover
import com.example.ui.components.EmptyPlaceholderState
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.LibraryListRow
import com.example.ui.components.LibraryPosterTile
import com.example.ui.components.LibraryShowcaseDialog
import com.example.ui.components.LibraryShowcaseHeader
import com.example.ui.components.LibraryShowcaseItem
import com.example.ui.components.LibrarySortMode
import com.example.ui.components.LibrarySourceType
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.StoreBadgePill
import com.example.ui.components.buildLibraryShowcaseItems
import com.example.ui.components.buildShareableLibraryText
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSpace
import kotlin.math.roundToInt

@Composable
fun WishlistScreen(
    profile: UserProfileDoc?,
    wishlist: List<WishlistEntry>,
    alertsState: UiState<List<PriceAlertDoc>>,
    claimedState: UiState<List<ClaimedGiveawayDoc>>,
    totalSavedUsd: Double,
    linkedStoreIds: Set<String>,
    region: RegionCurrency,
    isOnline: Boolean,
    onRegionSelected: (RegionCurrency) -> Unit,
    onManageStores: () -> Unit,
    onOpenAccountManager: () -> Unit,
    onOpenDetail: (DealItem) -> Unit,
    onRemoveWishlist: (DealItem) -> Unit,
    onUpdateNote: (String, String) -> Unit,
    onSaveAlert: (gameId: String, gameTitle: String, targetPriceUsd: Double, minDiscountPct: Int, notifyOnFree: Boolean) -> Unit,
    onToggleAlert: (PriceAlertDoc) -> Unit,
    onDeleteAlert: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenSettings: () -> Unit = {},
    importedLibraryCount: Int = 0,
    unmatchedLibraryCount: Int = 0,
    onOpenLibraryImport: () -> Unit = {},
    linkableStores: List<com.example.core.LinkableGameStore> = LinkedStoreCatalog.stores,
    importedLibrary: List<ImportedLibraryGame> = emptyList(),
    onShareLibrary: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var sectionIndex by rememberSaveable { mutableIntStateOf(0) }
    var libraryFilterKey by rememberSaveable { mutableStateOf("all") }
    var librarySortKey by rememberSaveable { mutableStateOf(LibrarySortMode.RECENT.key) }
    var isGridMode by rememberSaveable { mutableStateOf(true) }
    var showVaultTools by rememberSaveable { mutableStateOf(false) }

    var editingNoteEntry by remember { mutableStateOf<WishlistEntry?>(null) }
    var creatingAlertEntry by remember { mutableStateOf<WishlistEntry?>(null) }
    var selectedShowcaseItem by remember { mutableStateOf<LibraryShowcaseItem?>(null) }

    val alertsList = (alertsState as? UiState.Success)?.data ?: emptyList()
    val claimedList = (claimedState as? UiState.Success)?.data ?: emptyList()
    val effectiveImportedCount = maxOf(importedLibraryCount, importedLibrary.size)
    val importedValueUsd = remember(importedLibrary) {
        importedLibrary.sumOf { it.estimatedValueUsd.coerceAtLeast(0.0) }
    }

    val libraryFilter = remember(libraryFilterKey) {
        LibrarySourceType.entries.firstOrNull { it.key == libraryFilterKey }
    }
    val librarySort = remember(librarySortKey) {
        LibrarySortMode.entries.firstOrNull { it.key == librarySortKey } ?: LibrarySortMode.RECENT
    }

    val allLibraryItems = remember(claimedList, importedLibrary, wishlist, librarySort) {
        buildLibraryShowcaseItems(
            claimed = claimedList,
            imported = importedLibrary,
            wishlist = wishlist,
            filter = null,
            sortMode = librarySort,
        )
    }
    val displayedLibraryItems = remember(allLibraryItems, libraryFilter) {
        if (libraryFilter == null) allLibraryItems else allLibraryItems.filter { it.source == libraryFilter }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        val gridColumns = if (maxWidth >= 600.dp) 4 else 3
        val posterRows = remember(displayedLibraryItems, gridColumns) {
            displayedLibraryItems.chunked(gridColumns)
        }

        LazyColumn(
            modifier = Modifier
                .widthIn(max = DsLayout.contentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(bottom = DsSpace.xl),
        ) {
            // Top Header
            item(key = "vault_top_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = DsLayout.screenGutter, end = DsSpace.sm, top = DsSpace.md, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.vaultTitle,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "${allLibraryItems.size} games on your shelf",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onOpenSettings, modifier = Modifier.testTag("vault_open_settings_button")) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = strings.openSettingsContentDesc,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onOpenAccountManager, modifier = Modifier.testTag("open_account_manager_button")) {
                        Icon(
                            Icons.Outlined.ManageAccounts,
                            contentDescription = "Account Manager",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    IconButton(onClick = onSyncNow, modifier = Modifier.testTag("sync_vault_button")) {
                        Icon(
                            Icons.Rounded.Sync,
                            contentDescription = "Sync now",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(onClick = onSignOut, modifier = Modifier.testTag("sign_out_button")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Sign out",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!isOnline) {
                item(key = "vault_offline_banner") { OfflineStatusBanner() }
            }

            // Flex Collector Showcase Hero
            item(key = "vault_showcase_header") {
                LibraryShowcaseHeader(
                    profile = profile,
                    totalGames = allLibraryItems.size,
                    claimedCount = claimedList.size,
                    importedCount = effectiveImportedCount,
                    totalSavedUsd = totalSavedUsd,
                    region = region,
                    onCopyAccountId = { accId, numLabel ->
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("Account ID", accId))
                        Toast.makeText(context, "Copied ID: $accId$numLabel", Toast.LENGTH_SHORT).show()
                    },
                    onShareShelf = {
                        val shareText = buildShareableLibraryText(
                            displayName = profile?.displayName ?: "Player",
                            items = allLibraryItems,
                            totalSavedUsd = totalSavedUsd,
                            region = region,
                            importedValueUsd = importedValueUsd,
                        )
                        onShareLibrary(shareText)
                    },
                    importedValueUsd = importedValueUsd,
                    modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.sm),
                )
            }

            // Compact Quick Actions Bar (Sync & Import, Linked Stores, Currency/Tools toggle)
            item(key = "vault_quick_actions") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                ) {
                    item(key = "qa_import") {
                        OutlinedButton(
                            onClick = onOpenLibraryImport,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_open_library_import_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (unmatchedLibraryCount > 0) {
                                    "Sync ($unmatchedLibraryCount fix)"
                                } else if (effectiveImportedCount > 0) {
                                    "Sync & Import ($effectiveImportedCount)"
                                } else {
                                    "Sync & Import"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (unmatchedLibraryCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    item(key = "qa_stores") {
                        OutlinedButton(
                            onClick = onManageStores,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_manage_stores_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Stores (${linkedStoreIds.size})",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    item(key = "qa_region") {
                        OutlinedButton(
                            onClick = { showVaultTools = !showVaultTools },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("vault_toggle_tools_button"),
                        ) {
                            Text(
                                text = "Region: ${region.code}",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            if (showVaultTools) {
                item(key = "vault_tools_panel") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DsLayout.screenGutter, vertical = 6.dp)
                            .clip(RoundedCornerShape(DsRadius.lg))
                            .background(MaterialTheme.colorScheme.surface)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
                            .padding(12.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Region:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            RegionCurrency.entries.forEach { curr ->
                                FilterChip(
                                    selected = region == curr,
                                    onClick = { onRegionSelected(curr) },
                                    label = { Text(curr.code, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                    ),
                                )
                            }
                        }
                        val activeStores = remember(linkedStoreIds, linkableStores) {
                            linkableStores.filter { it.id in linkedStoreIds }
                        }
                        if (activeStores.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(activeStores, key = { it.id }) { store ->
                                    Surface(
                                        color = store.color.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clickable { openExternalUrl(context, store.signInUrl) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(store.color),
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                text = store.shortName,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = store.color,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Showcase-first Segmented Tabs: Library | Saved | Alerts | Claimed
            item(key = "vault_tabs_row") {
                val tabs = listOf(
                    "Library (${allLibraryItems.size})",
                    "Saved (${wishlist.size})",
                    "Alerts (${alertsList.size})",
                    "Claimed (${claimedList.size})",
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tabs.indices.toList(), key = { idx -> "vault_tab_key_$idx" }) { idx ->
                        FilterChip(
                            selected = sectionIndex == idx,
                            onClick = { sectionIndex = idx },
                            label = {
                                Text(
                                    tabs[idx],
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier.testTag("vault_tab_$idx"),
                        )
                    }
                }
            }

            when (sectionIndex) {
                0 -> {
                    // Library Controls: Source filter + Sort + Grid/List toggle
                    item(key = "library_controls_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = DsLayout.screenGutter, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilterChip(
                                    selected = libraryFilter == null,
                                    onClick = { libraryFilterKey = "all" },
                                    label = { Text("All", style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                    ),
                                    modifier = Modifier.testTag("library_filter_all"),
                                )
                                LibrarySourceType.entries.forEach { src ->
                                    FilterChip(
                                        selected = libraryFilter == src,
                                        onClick = { libraryFilterKey = src.key },
                                        label = { Text(src.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                        ),
                                        modifier = Modifier.testTag("library_filter_${src.key}"),
                                    )
                                }
                            }
                            IconButton(
                                onClick = { isGridMode = !isGridMode },
                                modifier = Modifier.testTag("library_view_toggle"),
                            ) {
                                Icon(
                                    imageVector = if (isGridMode) Icons.AutoMirrored.Rounded.ViewList else Icons.Outlined.GridView,
                                    contentDescription = if (isGridMode) "Switch to list view" else "Switch to poster grid",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = DsLayout.screenGutter, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LibrarySortMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = librarySort == mode,
                                    onClick = { librarySortKey = mode.key },
                                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("library_sort_${mode.key}"),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }

                    if (displayedLibraryItems.isEmpty()) {
                        item(key = "library_empty") {
                            EmptyPlaceholderState(
                                icon = Icons.Outlined.CollectionsBookmark,
                                title = "Build your game shelf",
                                subtitle = "Claim free games in Drops, save favorites in Explore, or import your CSV/JSON library to flex clean covers here.",
                            )
                        }
                    } else if (isGridMode) {
                        items(
                            items = posterRows,
                            key = { row -> "poster_row_${row.joinToString("_") { it.id }}" },
                        ) { rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = DsLayout.screenGutter, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowItems.forEach { showcaseItem ->
                                    LibraryPosterTile(
                                        item = showcaseItem,
                                        onClick = { selectedShowcaseItem = showcaseItem },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(gridColumns - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(displayedLibraryItems, key = { it.id }) { showcaseItem ->
                            LibraryListRow(
                                item = showcaseItem,
                                region = region,
                                onClick = { selectedShowcaseItem = showcaseItem },
                                modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = 5.dp),
                            )
                        }
                    }
                }

                1 -> {
                    if (wishlist.isEmpty()) {
                        item(key = "wishlist_empty") {
                            EmptyPlaceholderState(
                                icon = Icons.Outlined.BookmarkBorder,
                                title = "No saved games yet",
                                subtitle = "Tap the heart on any game in Explore to cache prices, ratings, and offline notes here.",
                            )
                        }
                    } else {
                        items(wishlist, key = { it.gameId }) { entry ->
                            val asDeal = DealItem(
                                gameId = entry.gameId,
                                dealId = "",
                                storeId = "1",
                                storeName = entry.storeName,
                                title = entry.title,
                                salePrice = entry.salePrice,
                                normalPrice = entry.normalPrice,
                                savingsPct = entry.savingsPct,
                                dealRating = 0.0,
                                metacriticScore = entry.metacriticScore,
                                steamRatingPct = entry.steamRatingPct,
                                steamRatingText = "",
                                steamRatingCount = 0,
                                steamAppId = "",
                                thumbUrl = entry.thumbUrl,
                                dealUrl = entry.dealUrl,
                                releaseDateEpoch = 0L,
                                cheapestEver = entry.cheapestEver,
                            )
                            WishlistItemCard(
                                entry = entry,
                                region = region,
                                onOpen = { onOpenDetail(asDeal) },
                                onEditNote = { editingNoteEntry = entry },
                                onSetAlert = {
                                    onRequestNotificationPermission()
                                    creatingAlertEntry = entry
                                },
                                onRemove = { onRemoveWishlist(asDeal) },
                                modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = 5.dp),
                            )
                        }
                    }
                }

                2 -> when (alertsState) {
                    is UiState.Loading -> item(key = "alerts_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    is UiState.Error -> item(key = "alerts_error") {
                        ErrorRetryCard(message = alertsState.message, onRetry = onSyncNow)
                    }
                    is UiState.Success -> {
                        if (alertsList.isEmpty()) {
                            item(key = "alerts_empty") {
                                EmptyPlaceholderState(
                                    icon = Icons.Outlined.Notifications,
                                    title = "No active alerts yet",
                                    subtitle = "Open any game or tap the bell on a saved title to get notified when it drops free or hits your target price.",
                                )
                            }
                        } else {
                            items(alertsList, key = { it.id.ifBlank { it.gameId } }) { alert ->
                                AlertRuleCard(
                                    alert = alert,
                                    region = region,
                                    onToggle = { onToggleAlert(alert) },
                                    onDelete = { onDeleteAlert(alert.id.ifBlank { "alert_${alert.gameId}" }) },
                                    modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }

                3 -> when (claimedState) {
                    is UiState.Loading -> item(key = "claimed_loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    is UiState.Error -> item(key = "claimed_error") {
                        ErrorRetryCard(message = claimedState.message, onRetry = onSyncNow)
                    }
                    is UiState.Success -> {
                        if (claimedList.isEmpty()) {
                            item(key = "claimed_empty") {
                                EmptyPlaceholderState(
                                    icon = Icons.Outlined.CardGiftcard,
                                    title = "No claimed free games yet",
                                    subtitle = "Head to Drops, claim a giveaway, and tap Mark Owned to build your shelf.",
                                )
                            }
                        } else {
                            items(claimedList, key = { it.giveawayId }) { claim ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = DsLayout.screenGutter, vertical = 5.dp)
                                        .clip(RoundedCornerShape(DsRadius.md))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(DsRadius.md))
                                        .clickable { openExternalUrl(context, claim.claimUrl) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CleanGameCover(
                                        title = claim.title,
                                        storeName = claim.platforms.substringBefore(",").trim().ifBlank { "PC" },
                                        coverUrl = claim.thumbnail.orEmpty(),
                                        aspectRatio = null,
                                        cornerRadius = DsRadius.sm,
                                        targetWidthPx = 156,
                                        targetHeightPx = 234,
                                        compactFallback = true,
                                        modifier = Modifier
                                            .width(52.dp)
                                            .height(78.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = claim.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = claim.platforms,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Claimed",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = if (claim.worthUsd > 0) "Saved ${region.formatPrice(claim.worthUsd)}" else "FREE",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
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

    selectedShowcaseItem?.let { showcase ->
        val rawEntry = showcase.rawWishlistEntry
        val asDeal = showcase.toDealItem()
        LibraryShowcaseDialog(
            item = showcase,
            region = region,
            onDismiss = { selectedShowcaseItem = null },
            onOpenDealDetail = asDeal?.let { deal -> { onOpenDetail(deal) } },
            onEditNote = rawEntry?.let { entry -> { editingNoteEntry = entry } },
            onSetAlert = rawEntry?.let { entry ->
                {
                    onRequestNotificationPermission()
                    creatingAlertEntry = entry
                }
            },
            onRemove = asDeal?.let { deal -> { onRemoveWishlist(deal) } },
        )
    }

    editingNoteEntry?.let { entry ->
        var noteText by remember(entry.gameId) { mutableStateOf(entry.personalNote) }
        AlertDialog(
            onDismissRequest = { editingNoteEntry = null },
            title = { Text("Personal Note") },
            text = {
                Column {
                    Text(entry.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it.take(500) },
                        label = { Text("Offline-synced note") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateNote(entry.gameId, noteText)
                    editingNoteEntry = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingNoteEntry = null }) { Text("Cancel") }
            },
        )
    }

    creatingAlertEntry?.let { entry ->
        AlertRuleDialog(
            gameTitle = entry.title,
            defaultTargetPrice = (entry.salePrice * 0.75).coerceAtLeast(1.0),
            onDismiss = { creatingAlertEntry = null },
            onConfirm = { targetPrice, minPct, notifyFree ->
                onSaveAlert(entry.gameId, entry.title, targetPrice, minPct, notifyFree)
                creatingAlertEntry = null
            },
        )
    }
}

@Composable
private fun WishlistItemCard(
    entry: WishlistEntry,
    region: RegionCurrency,
    onOpen: () -> Unit,
    onEditNote: () -> Unit,
    onSetAlert: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.lg))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
            .clickable(onClick = onOpen)
            .padding(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CleanGameCover(
                title = entry.title,
                storeName = entry.storeName,
                coverUrl = entry.thumbUrl,
                aspectRatio = null,
                cornerRadius = DsRadius.sm,
                targetWidthPx = 156,
                targetHeightPx = 234,
                compactFallback = true,
                modifier = Modifier
                    .width(52.dp)
                    .height(78.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                StoreBadgePill(storeName = entry.storeName)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = region.formatPrice(entry.salePrice),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Low ${region.formatPrice(entry.cheapestEver)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (entry.personalNote.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Note: ${entry.personalNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            OutlinedButton(
                onClick = onEditNote,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Outlined.EditNote, contentDescription = "Edit note", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Note", style = MaterialTheme.typography.labelMedium)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onSetAlert,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Icon(Icons.Rounded.AddAlert, contentDescription = "Set alert", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Alert", style = MaterialTheme.typography.labelMedium)
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "Remove from saved games",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun AlertRuleCard(
    alert: PriceAlertDoc,
    region: RegionCurrency,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = alert.gameTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val ruleText = buildString {
                if (alert.notifyOnFree) append("Free alert • ")
                append("Under ${region.formatPrice(alert.targetPriceUsd)} or ≥${alert.minDiscountPercent}% off")
            }
            Text(
                text = ruleText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Switch(checked = alert.enabled, onCheckedChange = { onToggle() })
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Delete alert",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun AlertRuleDialog(
    gameTitle: String,
    defaultTargetPrice: Double,
    onDismiss: () -> Unit,
    onConfirm: (targetPriceUsd: Double, minDiscountPct: Int, notifyOnFree: Boolean) -> Unit,
) {
    var targetPrice by remember { mutableFloatStateOf(defaultTargetPrice.toFloat().coerceIn(0f, 70f)) }
    var minDiscount by remember { mutableFloatStateOf(50f) }
    var notifyFree by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Price & Free Alert") },
        text = {
            Column {
                Text(gameTitle, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text(
                    "Notify when under $${"%.2f".format(targetPrice)} USD",
                    style = MaterialTheme.typography.bodySmall,
                )
                Slider(
                    value = targetPrice,
                    onValueChange = { targetPrice = it },
                    valueRange = 0f..70f,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Or at least ${minDiscount.roundToInt()}% off",
                    style = MaterialTheme.typography.bodySmall,
                )
                Slider(
                    value = minDiscount,
                    onValueChange = { minDiscount = it },
                    valueRange = 10f..95f,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { notifyFree = !notifyFree },
                ) {
                    Checkbox(checked = notifyFree, onCheckedChange = { notifyFree = it })
                    Text("Always notify if game becomes FREE", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(targetPrice.toDouble(), minDiscount.roundToInt(), notifyFree) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) { Text("Enable Alert") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
