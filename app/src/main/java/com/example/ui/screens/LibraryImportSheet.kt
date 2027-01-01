package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.LinkableGameStore
import com.example.core.LinkedStoreCatalog
import com.example.core.LocalAppStrings
import com.example.core.RegionCurrency
import com.example.data.model.ImportedLibraryGame
import com.example.data.model.LibraryImportSummary
import com.example.data.model.LibraryValuation
import com.example.ui.components.CleanGameCover
import com.example.ui.components.EmptyPlaceholderState
import com.example.ui.components.LibraryValueSummaryCard
import com.example.ui.components.OtherStoreSyncItemRow
import com.example.ui.components.SteamLiveSyncCard
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryImportSheet(
    importedGames: List<ImportedLibraryGame>,
    isImporting: Boolean,
    lastSummary: LibraryImportSummary?,
    onImportUri: (Uri, String?) -> Unit,
    onRematchGame: (existingKey: String, newTitle: String, newStore: String) -> Unit,
    onSaveManualMetadata: (
        existingKey: String,
        title: String,
        store: String,
        genre: String,
        description: String,
        releaseDate: String,
    ) -> Unit,
    onDeleteGame: (String) -> Unit,
    onDismissSummary: () -> Unit,
    onDismiss: () -> Unit,
    errorMessage: String? = null,
    onDismissError: () -> Unit = {},
    onImportText: (String) -> Unit = {},
    valuation: LibraryValuation = LibraryValuation(),
    region: RegionCurrency = RegionCurrency.USD,
    linkedSteamProfile: String = "",
    lastSteamSyncEpoch: Long = 0L,
    isSyncingSteam: Boolean = false,
    isRefreshingValues: Boolean = false,
    onSyncSteam: (profileInput: String, apiKey: String?) -> Unit = { _, _ -> },
    onDisconnectSteam: () -> Unit = {},
    onRefreshValues: () -> Unit = {},
    linkableStores: List<LinkableGameStore> = LinkedStoreCatalog.stores,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // 0 = Library, 1 = Sync Stores, 2 = Import File
    var activeSection by rememberSaveable { mutableIntStateOf(if (importedGames.isEmpty()) 1 else 0) }
    var filterTab by rememberSaveable { mutableIntStateOf(0) }
    var editingGame by remember { mutableStateOf<ImportedLibraryGame?>(null) }
    var showPasteBox by rememberSaveable { mutableStateOf(false) }
    var pastedText by rememberSaveable { mutableStateOf("") }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            val displayName = try {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
            } catch (_: Exception) {
                null
            }
            onImportUri(uri, displayName)
        }
    }

    val matchedCount = remember(importedGames) { importedGames.count { it.isMatched } }
    val unmatchedCount = remember(importedGames) { importedGames.count { !it.isMatched } }
    val visibleGames = remember(importedGames, filterTab) {
        when (filterTab) {
            1 -> importedGames.filter { it.isMatched }
            2 -> importedGames.filter { !it.isMatched }
            else -> importedGames
        }
    }
    val otherStores = remember(linkableStores) {
        linkableStores.filter { !it.id.equals("steam", ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .heightIn(max = 720.dp)
                .padding(horizontal = DsSpace.lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sync & Library Value",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Live Steam sync, file import & total game value",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_library_import_sheet"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close sync sheet",
                    )
                }
            }

            Spacer(Modifier.height(DsSpace.sm))

            // Always-visible total + imported value breakdown card
            LibraryValueSummaryCard(
                valuation = valuation,
                region = region,
                isRefreshingValues = isRefreshingValues,
                onRefreshValues = onRefreshValues,
            )

            Spacer(Modifier.height(DsSpace.sm))

            // Section switcher: Library | Sync Stores | Import File
            val sections = listOf(
                0 to "Games (${importedGames.size})",
                1 to "Sync Stores",
                2 to "Import File",
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(sections, key = { "sheet_sec_${it.first}" }) { (idx, label) ->
                    FilterChip(
                        selected = activeSection == idx,
                        onClick = { activeSection = idx },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("import_sheet_section_$idx"),
                    )
                }
            }

            errorMessage?.let { err ->
                Spacer(Modifier.height(DsSpace.xs))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(DsRadius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_import_error_banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DsSpace.md, vertical = DsSpace.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissError) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss error",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            lastSummary?.let { summary ->
                Spacer(Modifier.height(DsSpace.xs))
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(DsRadius.md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_import_summary_banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = DsSpace.md, vertical = DsSpace.sm),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Added ${summary.importedCount} games (${summary.skippedDuplicates} duplicates updated/skipped)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            val valText = if (summary.addedValueUsd > 0.0) {
                                " • +${region.formatPrice(summary.addedValueUsd)} value"
                            } else {
                                ""
                            }
                            Text(
                                text = "${summary.matchedCount} matched • ${summary.unmatchedCount} unmatched$valText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        IconButton(onClick = onDismissSummary) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss summary",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(DsSpace.sm))

            when (activeSection) {
                0 -> {
                    val tabs = remember(importedGames.size, matchedCount, unmatchedCount) {
                        listOf(
                            0 to "All (${importedGames.size})",
                            1 to "Matched ($matchedCount)",
                            2 to "Unmatched ($unmatchedCount)",
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(tabs, key = { "imp_tab_${it.first}" }) { (idx, label) ->
                            FilterChip(
                                selected = filterTab == idx,
                                onClick = { filterTab = idx },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.secondary,
                                ),
                                modifier = Modifier.testTag("library_import_tab_$idx"),
                            )
                        }
                    }
                    Spacer(Modifier.height(DsSpace.xs))
                    if (visibleGames.isEmpty()) {
                        EmptyPlaceholderState(
                            icon = Icons.AutoMirrored.Outlined.LibraryBooks,
                            title = if (filterTab == 2) "No unmatched games" else "No synced games yet",
                            subtitle = "Use Sync Stores to connect Steam live or Import File to upload CSV/JSON.",
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                            contentPadding = PaddingValues(bottom = DsSpace.xl),
                            verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
                        ) {
                            items(visibleGames, key = { it.matchKey }) { game ->
                                ImportedLibraryCard(
                                    game = game,
                                    region = region,
                                    onEdit = { editingGame = game },
                                    onDelete = { onDeleteGame(game.matchKey) },
                                    onOpen = {
                                        if (game.externalUrl.startsWith("https://", ignoreCase = true)) {
                                            openExternalUrl(context, game.externalUrl)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        contentPadding = PaddingValues(bottom = DsSpace.xl),
                        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        item(key = "steam_live_sync_card") {
                            SteamLiveSyncCard(
                                linkedSteamProfile = linkedSteamProfile,
                                lastSyncEpoch = lastSteamSyncEpoch,
                                isSyncing = isSyncingSteam,
                                onSyncSteam = onSyncSteam,
                                onDisconnect = onDisconnectSteam,
                            )
                        }
                        item(key = "other_stores_heading") {
                            Spacer(Modifier.height(DsSpace.xs))
                            Text(
                                text = "Other Game Stores",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Epic, GOG & console stores require private partner OAuth, so open your library to export or paste games in Import File.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(otherStores, key = { "other_sync_${it.id}" }) { store ->
                            OtherStoreSyncItemRow(
                                storeName = store.name,
                                storeColor = store.color,
                                signInUrl = store.signInUrl,
                            )
                        }
                    }
                }

                2 -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        contentPadding = PaddingValues(bottom = DsSpace.xl),
                        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
                    ) {
                        item(key = "file_import_controls") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {
                                        openDocumentLauncher.launch(arrayOf("*/*"))
                                    },
                                    enabled = !isImporting,
                                    shape = RoundedCornerShape(DsRadius.md),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(DsSize.ctaHeight)
                                        .testTag("pick_library_file_button"),
                                ) {
                                    if (isImporting) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                        Spacer(Modifier.width(DsSpace.sm))
                                        Text("Matching...")
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.UploadFile,
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(DsSpace.sm))
                                        Text(
                                            LocalAppStrings.current.chooseCsvJsonLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { showPasteBox = !showPasteBox },
                                    enabled = !isImporting,
                                    shape = RoundedCornerShape(DsRadius.md),
                                    modifier = Modifier
                                        .height(DsSize.ctaHeight)
                                        .testTag("toggle_paste_library_button"),
                                ) {
                                    Text(if (showPasteBox) "Hide" else "Paste")
                                }
                            }
                            Spacer(Modifier.height(DsSpace.xs))
                            Text(
                                text = "Accepts CSV (comma, semicolon, or tab), JSON, or one game title per line. Covers, dates & USD values are cached locally.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (showPasteBox) {
                            item(key = "paste_box") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(DsRadius.md))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
                                        .padding(DsSpace.sm),
                                ) {
                                    OutlinedTextField(
                                        value = pastedText,
                                        onValueChange = { pastedText = it },
                                        placeholder = {
                                            Text(
                                                "title,store\nHades,Steam\nControl,Epic Games\nCyberpunk 2077,GOG",
                                                style = MaterialTheme.typography.bodySmall,
                                            )
                                        },
                                        minLines = 3,
                                        maxLines = 6,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("paste_library_input"),
                                    )
                                    Spacer(Modifier.height(DsSpace.xs))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        TextButton(
                                            onClick = {
                                                pastedText = "title,store\nHades,Steam\nControl,Epic Games\nCyberpunk 2077,GOG\nWarframe,Steam"
                                            },
                                            modifier = Modifier.height(DsSize.touchTarget),
                                        ) {
                                            Text("Sample list")
                                        }
                                        Button(
                                            onClick = { onImportText(pastedText) },
                                            enabled = !isImporting && pastedText.isNotBlank(),
                                            modifier = Modifier
                                                .height(DsSize.touchTarget)
                                                .testTag("submit_paste_library_button"),
                                        ) {
                                            Text("Import List")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingGame?.let { target ->
        FixImportedGameDialog(
            game = target,
            onDismiss = { editingGame = null },
            onRematch = { newTitle, newStore ->
                onRematchGame(target.matchKey, newTitle, newStore)
                editingGame = null
            },
            onSaveManual = { newTitle, newStore, genre, desc, release ->
                onSaveManualMetadata(target.matchKey, newTitle, newStore, genre, desc, release)
                editingGame = null
            },
        )
    }
}

@Composable
private fun ImportedLibraryCard(
    game: ImportedLibraryGame,
    region: RegionCurrency,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (game.isMatched) {
                    MaterialTheme.colorScheme.outlineVariant
                } else {
                    MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                },
                shape = RoundedCornerShape(DsRadius.md),
            )
            .padding(DsSpace.md),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            CleanGameCover(
                title = game.title,
                storeName = game.store,
                coverUrl = game.coverUrl,
                steamAppId = game.steamAppId,
                aspectRatio = null,
                cornerRadius = DsRadius.sm,
                targetWidthPx = 156,
                targetHeightPx = 234,
                compactFallback = true,
                modifier = Modifier
                    .width(54.dp)
                    .height(80.dp),
            )
            Spacer(Modifier.width(DsSpace.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = game.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(DsSpace.xxs))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = game.store,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Surface(
                        color = if (game.isMatched) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = if (game.matchSource.equals("CheapShark", ignoreCase = true)) "Store Catalog" else game.matchSource,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (game.isMatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (game.estimatedValueUsd > 0.0) {
                        Text(
                            text = region.formatPrice(game.estimatedValueUsd),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                val metaParts = buildList {
                    if (game.genre.isNotBlank()) add(game.genre)
                    if (game.releaseDate.isNotBlank()) add(game.releaseDate)
                    if (game.playtimeHours > 0.0) add("${String.format(Locale.US, "%.1f", game.playtimeHours)}h")
                }
                if (metaParts.isNotEmpty()) {
                    Spacer(Modifier.height(DsSpace.xs))
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (game.description.isNotBlank()) {
            Spacer(Modifier.height(DsSpace.sm))
            Text(
                text = game.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(DsSpace.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (game.externalUrl.startsWith("https://", ignoreCase = true)) {
                TextButton(
                    onClick = onOpen,
                    modifier = Modifier.height(DsSize.touchTarget),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open")
                }
            }
            OutlinedButton(
                onClick = onEdit,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(DsSize.touchTarget)
                    .testTag("edit_imported_${game.matchKey}"),
            ) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (game.isMatched) "Edit" else "Fix")
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_imported_${game.matchKey}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete ${game.title}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun FixImportedGameDialog(
    game: ImportedLibraryGame,
    onDismiss: () -> Unit,
    onRematch: (newTitle: String, newStore: String) -> Unit,
    onSaveManual: (
        title: String,
        store: String,
        genre: String,
        description: String,
        releaseDate: String,
    ) -> Unit,
) {
    var title by remember(game.matchKey) { mutableStateOf(game.title) }
    var store by remember(game.matchKey) { mutableStateOf(game.store) }
    var genre by remember(game.matchKey) { mutableStateOf(game.genre) }
    var description by remember(game.matchKey) { mutableStateOf(game.description) }
    var releaseDate by remember(game.matchKey) { mutableStateOf(game.releaseDate) }
    var manualMode by remember(game.matchKey) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (game.isMatched) "Edit Game Metadata" else "Fix Unmatched Game") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(DsSpace.sm)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = store,
                    onValueChange = { store = it },
                    label = { Text("Store (Steam, Epic, GOG...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(DsSpace.sm)) {
                    FilterChip(
                        selected = !manualMode,
                        onClick = { manualMode = false },
                        label = { Text("Auto-match") },
                    )
                    FilterChip(
                        selected = manualMode,
                        onClick = { manualMode = true },
                        label = { Text("Manual") },
                    )
                }
                if (manualMode) {
                    OutlinedTextField(
                        value = genre,
                        onValueChange = { genre = it },
                        label = { Text("Genre") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = releaseDate,
                        onValueChange = { releaseDate = it },
                        label = { Text("Release Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (manualMode) {
                        onSaveManual(title, store, genre, description, releaseDate)
                    } else {
                        onRematch(title, store)
                    }
                },
                enabled = title.isNotBlank(),
            ) {
                Text(if (manualMode) "Save" else "Rematch")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
