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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Games
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.RegionCurrency
import com.example.data.model.ImportedLibraryGame
import com.example.data.model.LibraryValuation
import com.example.data.repository.ManualGameCandidate
import com.example.ui.components.EpicLiveSyncCard
import com.example.ui.components.EpicSyncUiState
import com.example.ui.components.LibraryValueSummaryCard
import com.example.ui.components.SteamLiveSyncCard
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import com.example.ui.theme.DsStroke

@Composable
fun LibraryScreen(
    games: List<ImportedLibraryGame>,
    valuation: LibraryValuation,
    region: RegionCurrency,
    linkedSteamProfile: String,
    lastSteamSyncEpoch: Long,
    isSyncingSteam: Boolean,
    isRefreshingValues: Boolean,
    manualSearchResults: List<ManualGameCandidate>,
    isSearchingManual: Boolean,
    onSearchManual: (query: String, store: String) -> Unit,
    onClearManualSearch: () -> Unit,
    onAddManualCandidate: (ManualGameCandidate) -> Unit,
    onAddCustomGame: (title: String, store: String) -> Unit,
    onDeleteGame: (matchKey: String) -> Unit,
    onSyncSteam: (profileInput: String, apiKey: String?) -> Unit,
    onDisconnectSteam: () -> Unit,
    onRefreshValues: () -> Unit,
    onOpenImportSheet: () -> Unit,
    modifier: Modifier = Modifier,
    epicSyncState: EpicSyncUiState = EpicSyncUiState(),
    onConnectEpic: () -> Unit = {},
    onSyncEpicNow: () -> Unit = {},
    onUnlinkEpic: () -> Unit = {},
) {
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedStore by rememberSaveable { mutableStateOf("All") }
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var showSteamPanel by rememberSaveable { mutableStateOf(false) }

    val availableStores = remember(games) {
        val stores = games.map { it.store.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        listOf("All") + stores
    }

    val filteredGames = remember(games, searchQuery, selectedStore) {
        val q = searchQuery.trim().lowercase()
        games.filter { game ->
            val storeOk = selectedStore == "All" || game.store.equals(selectedStore, ignoreCase = true)
            val queryOk = q.isBlank() ||
                game.title.lowercase().contains(q) ||
                game.store.lowercase().contains(q) ||
                game.genre.lowercase().contains(q)
            storeOk && queryOk
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 152.dp),
            modifier = Modifier
                .widthIn(max = DsLayout.contentMaxWidth)
                .fillMaxSize()
                .testTag("library_grid"),
            contentPadding = PaddingValues(
                horizontal = DsLayout.screenGutter,
                vertical = DsSpace.md,
            ),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
            verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(DsSpace.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "My Library",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = "${games.size} games across your collection • Steam & Epic sync",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = { showAddDialog = true },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(DsSize.touchTarget)
                                .testTag("library_add_game_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    LibraryValueSummaryCard(
                        valuation = valuation,
                        region = region,
                        isRefreshingValues = isRefreshingValues,
                        onRefreshValues = onRefreshValues,
                    )

                    // Quick Action Strip: Steam OpenID + Import CSV/JSON
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        OutlinedButton(
                            onClick = { showSteamPanel = !showSteamPanel },
                            modifier = Modifier
                                .weight(1f)
                                .height(DsSize.touchTarget)
                                .testTag("library_toggle_steam_sync"),
                        ) {
                            Icon(
                                imageVector = if (linkedSteamProfile.isNotBlank()) Icons.Rounded.CheckCircle else Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (linkedSteamProfile.isNotBlank()) "Steam Synced" else "Link Steam",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenImportSheet,
                            modifier = Modifier
                                .weight(1f)
                                .height(DsSize.touchTarget)
                                .testTag("library_open_import_button"),
                        ) {
                            Icon(Icons.Outlined.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import CSV", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }

                    if (showSteamPanel || linkedSteamProfile.isBlank() && games.isEmpty()) {
                        SteamLiveSyncCard(
                            linkedSteamProfile = linkedSteamProfile,
                            lastSyncEpoch = lastSteamSyncEpoch,
                            isSyncing = isSyncingSteam,
                            onSyncSteam = onSyncSteam,
                            onDisconnect = onDisconnectSteam,
                        )
                    }

                    EpicLiveSyncCard(
                        state = epicSyncState,
                        onConnectClick = onConnectEpic,
                        onSyncNowClick = onSyncEpicNow,
                        onUnlinkClick = onUnlinkEpic,
                    )

                    // Search Bar
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search your library…") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search library") },
                        trailingIcon = {
                            if (searchQuery.isNotBlank()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(DsRadius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_search_input"),
                    )

                    // Store Filter Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(DsSpace.xs),
                    ) {
                        availableStores.forEach { store ->
                            val selected = selectedStore.equals(store, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { selectedStore = store },
                                label = { Text(store, style = MaterialTheme.typography.labelMedium) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier
                                    .height(DsSize.touchTarget)
                                    .testTag("library_filter_${store.lowercase().replace(" ", "_")}"),
                            )
                        }
                    }

                    // Note about Epic manual adding
                    Text(
                        text = "Tip: Epic Games library linking is disabled — use Add to search and add Epic games manually.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (filteredGames.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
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
                        Icon(
                            imageVector = Icons.Rounded.Games,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp),
                        )
                        Text(
                            text = if (games.isEmpty()) "Your Library is Empty" else "No matching games",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = if (games.isEmpty()) {
                                "Sign in through Steam to import your games, or tap Add to search Epic & custom titles."
                            } else {
                                "Try clearing your search or switching the store filter."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(
                    items = filteredGames,
                    key = { it.matchKey },
                ) { game ->
                    LibraryShowcaseCard(
                        game = game,
                        region = region,
                        onOpen = {
                            if (game.externalUrl.startsWith("https://", ignoreCase = true)) {
                                openExternalUrl(context, game.externalUrl)
                            }
                        },
                        onRemove = { onDeleteGame(game.matchKey) },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        ManualAddGameDialog(
            searchResults = manualSearchResults,
            isSearching = isSearchingManual,
            region = region,
            onSearch = onSearchManual,
            onAddCandidate = { candidate ->
                onAddManualCandidate(candidate)
            },
            onAddCustom = { title, store ->
                onAddCustomGame(title, store)
                showAddDialog = false
                onClearManualSearch()
            },
            onDismiss = {
                showAddDialog = false
                onClearManualSearch()
            },
        )
    }
}

@Composable
private fun LibraryShowcaseCard(
    game: ImportedLibraryGame,
    region: RegionCurrency,
    onOpen: () -> Unit,
    onRemove: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
            .clickable(enabled = game.externalUrl.startsWith("https://", ignoreCase = true), onClick = onOpen)
            .testTag("library_card_${game.matchKey}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (game.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = game.coverUrl,
                    contentDescription = game.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = game.title.take(2).uppercase(),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)),
                        ),
                    ),
            )
            // Source store badge
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
            ) {
                Text(
                    text = game.store.ifBlank { "PC" },
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            // Remove icon button with 48.dp touch target
            IconButton(
                onClick = onRemove,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("library_remove_${game.matchKey}"),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.62f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Remove ${game.title}",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            if (game.estimatedValueUsd > 0.0) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = region.formatPrice(game.estimatedValueUsd),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = game.title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildList {
                if (game.playtimeHours > 0.0) add("${String.format(java.util.Locale.US, "%.1f", game.playtimeHours)}h")
                if (game.genre.isNotBlank()) add(game.genre)
                if (isEmpty()) add(game.matchSource.ifBlank { game.store })
            }.joinToString(" • ")
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ManualAddGameDialog(
    searchResults: List<ManualGameCandidate>,
    isSearching: Boolean,
    region: RegionCurrency,
    onSearch: (query: String, store: String) -> Unit,
    onAddCandidate: (ManualGameCandidate) -> Unit,
    onAddCustom: (title: String, store: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedStore by rememberSaveable { mutableStateOf("Epic Games Store") }
    val storeChoices = listOf("Epic Games Store", "Steam", "GOG", "Ubisoft Connect", "EA App", "Other")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Add Game Manually",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DsSpace.sm)) {
                Text(
                    text = "Search and add Epic Games Store or other games manually (no account linking).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    storeChoices.forEach { st ->
                        FilterChip(
                            selected = selectedStore == st,
                            onClick = { selectedStore = st },
                            label = { Text(st.replace(" Store", "").replace(" Games", ""), style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.height(DsSize.touchTarget),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Game title") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("manual_add_query_input"),
                    )
                    Button(
                        onClick = { onSearch(query, selectedStore) },
                        enabled = query.trim().length >= 2 && !isSearching,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier
                            .height(DsSize.touchTarget)
                            .testTag("manual_add_search_button"),
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Icon(Icons.Outlined.Search, contentDescription = "Search games", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                if (searchResults.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(searchResults) { candidate ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(DsRadius.sm))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.sm))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AsyncImage(
                                    model = candidate.coverUrl,
                                    contentDescription = candidate.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 40.dp, height = 54.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = candidate.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${candidate.store} • ${if (candidate.retailPriceUsd > 0) region.formatPrice(candidate.retailPriceUsd) else "Listed"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                IconButton(
                                    onClick = { onAddCandidate(candidate.copy(store = selectedStore)) },
                                    modifier = Modifier.testTag("manual_add_result_${candidate.title.lowercase().replace(" ", "_")}"),
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = "Add ${candidate.title}", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAddCustom(query, selectedStore) },
                enabled = query.trim().isNotBlank(),
                modifier = Modifier
                    .height(DsSize.touchTarget)
                    .testTag("manual_add_custom_confirm"),
            ) {
                Text("Add \"$selectedStore\"")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(DsSize.touchTarget),
            ) {
                Text("Close")
            }
        },
    )
}
