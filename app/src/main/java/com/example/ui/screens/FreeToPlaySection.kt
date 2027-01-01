package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.ExportVaultHelper
import com.example.core.LocalAppStrings
import com.example.core.RegionCurrency
import com.example.data.model.FreeToPlayGame
import com.example.data.model.GiveawayItem
import com.example.ui.UiState
import com.example.ui.components.DiscountPill
import com.example.ui.components.EmptyPlaceholderState
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.openExternalUrl
import com.example.ui.components.sharePlainText
import com.example.ui.components.tactileClickable
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace

fun LazyListScope.freeToPlayTabItems(
    state: UiState<List<FreeToPlayGame>>,
    filteredGames: List<FreeToPlayGame>,
    genres: List<String>,
    totalCount: Int,
    searchQuery: String,
    selectedGenre: String,
    errorBanner: String?,
    isRefreshing: Boolean,
    claimedIds: Set<String>,
    region: RegionCurrency,
    onSearchChange: (String) -> Unit,
    onGenreSelected: (String) -> Unit,
    onRetry: () -> Unit,
    onToggleClaim: (GiveawayItem) -> Unit,
) {
    item(key = "f2p_search") {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = {
                Text(
                    text = "Search free-to-play titles, genres, publishers...",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = "Search free-to-play games",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onSearchChange("") },
                        modifier = Modifier.testTag("f2p_clear_search_button"),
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
                .testTag("f2p_search_input"),
        )
    }

    if (genres.size > 1) {
        item(key = "f2p_genres") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = DsSpace.xs),
                horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
            ) {
                items(items = genres, key = { "f2p_genre_$it" }) { genre ->
                    val isSelected = selectedGenre.equals(genre, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = { onGenreSelected(genre) },
                        label = { Text(genre, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("f2p_genre_chip_${genre.lowercase().replace(" ", "_")}"),
                    )
                }
            }
        }
    }

    if (!errorBanner.isNullOrBlank() && state is UiState.Success && state.data.isNotEmpty()) {
        item(key = "f2p_error_banner") {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(DsRadius.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.xs)
                    .testTag("f2p_offline_error_banner"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DsSpace.md, vertical = DsSpace.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = errorBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(DsSpace.sm))
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("f2p_banner_retry_button"),
                    ) {
                        Text(LocalAppStrings.current.retryLabel)
                    }
                }
            }
        }
    }

    when (state) {
        is UiState.Loading -> {
            item(key = "f2p_loading") {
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
            item(key = "f2p_error") {
                ErrorRetryCard(
                    message = state.message,
                    onRetry = onRetry,
                )
            }
        }

        is UiState.Success -> {
            item(key = "f2p_count_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.xs),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Showing ${filteredGames.size} of $totalCount always-free games",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else if (searchQuery.isNotBlank() || !selectedGenre.equals("All", ignoreCase = true)) {
                        TextButton(
                            onClick = {
                                onSearchChange("")
                                onGenreSelected("All")
                            },
                            modifier = Modifier.testTag("f2p_reset_filters_button"),
                        ) {
                            Text("Reset")
                        }
                    } else {
                        IconButton(
                            onClick = onRetry,
                            modifier = Modifier.testTag("f2p_refresh_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh free-to-play games",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (filteredGames.isEmpty()) {
                item(key = "f2p_empty") {
                    EmptyPlaceholderState(
                        icon = Icons.Outlined.SportsEsports,
                        title = if (totalCount == 0) "No free-to-play games cached" else "No matching games",
                        subtitle = if (totalCount == 0) {
                            "Reconnect and tap retry to refresh the free-to-play catalog."
                        } else {
                            "Try a different search term or switch back to All genres."
                        },
                    )
                }
            } else {
                items(
                    items = filteredGames,
                    key = { game -> "f2p_card_${game.id}" },
                ) { game ->
                    val asGiveaway = remember(game) { game.toGiveawayItem() }
                    FreeToPlayGameCard(
                        game = game,
                        isClaimed = claimedIds.contains(asGiveaway.giveawayId),
                        region = region,
                        onOpen = { openExternalUrl(it, game.gameUrl.ifBlank { game.profileUrl }) },
                        onToggleClaim = { onToggleClaim(asGiveaway) },
                        modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FreeToPlayGameCard(
    game: FreeToPlayGame,
    isClaimed: Boolean,
    region: RegionCurrency,
    onOpen: (android.content.Context) -> Unit,
    onToggleClaim: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageRequest = remember(context, game.thumbnail) {
        ImageRequest.Builder(context)
            .data(game.thumbnail)
            .size(720, 405)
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
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = RoundedCornerShape(DsRadius.lg),
            )
            .tactileClickable { onOpen(context) },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = imageRequest,
                contentDescription = game.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DsSpace.md),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                DiscountPill(
                    text = if (isClaimed) "OWNED" else "ALWAYS FREE",
                    isFreeOrLow = !isClaimed,
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = game.genre,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(DsSpace.lg)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = game.platform.ifBlank { "PC" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (game.releaseDate.isNotBlank()) {
                    Text(
                        text = game.releaseDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(Modifier.height(DsSpace.sm))

            Text(
                text = game.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (game.shortDescription.isNotBlank()) {
                Spacer(Modifier.height(DsSpace.xs))
                Text(
                    text = game.shortDescription,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (game.publisher.isNotBlank() || game.developer.isNotBlank()) {
                Spacer(Modifier.height(DsSpace.xs))
                Text(
                    text = buildString {
                        if (game.developer.isNotBlank()) append(game.developer)
                        if (game.developer.isNotBlank() && game.publisher.isNotBlank() && game.developer != game.publisher) {
                            append(" • ")
                        }
                        if (game.publisher.isNotBlank() && game.publisher != game.developer) append(game.publisher)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(DsSpace.md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { onOpen(context) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(DsRadius.sm),
                    modifier = Modifier
                        .weight(1f)
                        .height(DsSize.compactButton)
                        .testTag("play_f2p_${game.id}"),
                ) {
                    Text("Play Free", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                }
                OutlinedButton(
                    onClick = onToggleClaim,
                    shape = RoundedCornerShape(DsRadius.sm),
                    modifier = Modifier
                        .height(DsSize.compactButton)
                        .testTag("mark_f2p_${game.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = if (isClaimed) "Owned" else "Mark owned",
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
                        val shareText = ExportVaultHelper.formatGiveawayShareText(game.toGiveawayItem(), region)
                        sharePlainText(context, game.title, shareText)
                    },
                    modifier = Modifier.testTag("share_f2p_${game.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share ${game.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}
