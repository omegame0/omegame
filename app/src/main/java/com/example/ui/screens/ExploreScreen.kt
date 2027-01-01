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
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ui.components.tactileClickable
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import com.example.ui.theme.DsStroke
import com.example.ui.theme.LocalAppCustomization
import com.example.R
import com.example.core.LocalAppStrings
import com.example.core.PlatformCatalog
import com.example.core.RegionCurrency
import com.example.core.StoreCategory
import com.example.data.model.DealItem
import com.example.data.model.MergedGameDeal
import com.example.ui.UiState
import com.example.ui.components.CleanGameCover
import com.example.ui.components.DiscountPill
import com.example.ui.components.EmptyPlaceholderState
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.StoreBadgePill
import com.example.ui.components.openExternalUrl
import kotlin.math.roundToInt

private val sortOptions = listOf(
    "Deal Rating" to "Best Value",
    "Price" to "Lowest Price",
    "Savings" to "Biggest % Off",
    "Metacritic" to "Top Rated",
)

@Composable
fun ExploreScreen(
    dealsState: UiState<List<DealItem>>,
    searchQuery: String,
    selectedStoreId: String?,
    selectedSort: String,
    wishlistedIds: Set<String>,
    region: RegionCurrency,
    isOnline: Boolean,
    onSearchChange: (String) -> Unit,
    onStoreSelected: (String?) -> Unit,
    onSortSelected: (String) -> Unit,
    onToggleWishlist: (DealItem) -> Unit,
    onOpenDetail: (DealItem) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    allStorefronts: List<com.example.core.StorefrontInfo> = PlatformCatalog.allStorefronts,
    mergedDeals: List<MergedGameDeal> = emptyList(),
    onOpenTrending: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var selectedCategory by remember { mutableStateOf(StoreCategory.PC_OFFICIAL) }
    val visibleStorefronts = remember(selectedCategory, allStorefronts) {
        allStorefronts.filter { it.category == selectedCategory }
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
                Column(modifier = Modifier.padding(horizontal = DsLayout.screenGutter, vertical = DsSpace.md)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.exploreTitle,
                                style = MaterialTheme.typography.headlineLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.semantics { heading() },
                            )
                            Text(
                                text = strings.exploreSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (onOpenTrending != null) {
                            OutlinedButton(
                                onClick = onOpenTrending,
                                shape = RoundedCornerShape(DsRadius.sm),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(DsSize.touchTarget)
                                    .testTag("explore_open_trending_button"),
                            ) {
                                Text(strings.navTrending, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Spacer(Modifier.height(DsSpace.md))
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search games (e.g. Hades, Elden, Cyberpunk)...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search") },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explore_search_input"),
                )
            }
        }

        if (!isOnline) {
            item { OfflineStatusBanner() }
        }

        // 5-Category Storefront Tabs (starts cleanly on PC Official instead of an All Live dump)
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(StoreCategory.entries, key = { "cat_${it.name}" }) { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = {
                            selectedCategory = category
                            if (category != StoreCategory.PC_OFFICIAL && category != StoreCategory.AUTHORIZED_RESELLER) {
                                onStoreSelected(null)
                            }
                        },
                        label = { Text(category.shortLabel, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.secondary,
                        ),
                        modifier = Modifier.testTag("category_chip_${category.name.lowercase()}"),
                    )
                }
            }
        }

        // Contextual hint for store categories
        item {
            val hintText = when (selectedCategory) {
                StoreCategory.PC_OFFICIAL -> "${visibleStorefronts.size} official PC stores • Filter deals or tap a store to browse"
                StoreCategory.AUTHORIZED_RESELLER -> "${visibleStorefronts.size} authorized key stores • Gray-market sites excluded"
                StoreCategory.CONSOLE -> "Tap any of ${visibleStorefronts.size} console stores to search official listings"
                StoreCategory.MOBILE -> "Tap any of ${visibleStorefronts.size} mobile stores to search official listings"
                StoreCategory.SUBSCRIPTION_CLOUD -> "Tap any of ${visibleStorefronts.size} services to check its live catalog"
            }
            Text(
                text = hintText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
            )
        }

        // Storefront Chips (price-tracked filter OR clickable official storefront search)
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (selectedCategory == StoreCategory.PC_OFFICIAL || selectedCategory == StoreCategory.AUTHORIZED_RESELLER) {
                    item {
                        FilterChip(
                            selected = selectedStoreId == null,
                            onClick = { onStoreSelected(null) },
                            label = { Text("All Stores", style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
                items(visibleStorefronts, key = { it.id }) { store ->
                    val filterStoreId = when (store.id) {
                        "steam" -> "steam"
                        "gog" -> "gog"
                        else -> null
                    }
                    val isLiveFilter = filterStoreId != null
                    FilterChip(
                        selected = isLiveFilter && selectedStoreId != null && selectedStoreId == filterStoreId,
                        onClick = {
                            if (filterStoreId != null) {
                                onStoreSelected(filterStoreId)
                            } else {
                                openExternalUrl(
                                    context,
                                    PlatformCatalog.buildStoreSearchUrl(store, searchQuery.trim()),
                                )
                            }
                        },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = store.shortName,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                if (!isLiveFilter) {
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open ${store.name}",
                                        modifier = Modifier.size(12.dp),
                                    )
                                }
                            }
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.testTag("store_chip_${store.id}"),
                    )
                }
            }
        }

        // Sort Chips
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sortOptions, key = { "sort_${it.first}" }) { (key, label) ->
                    FilterChip(
                        selected = selectedSort == key,
                        onClick = { onSortSelected(key) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.secondary,
                        ),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        val showMergedList = mergedDeals.isNotEmpty() && selectedStoreId == null
        when {
            showMergedList -> {
                items(mergedDeals, key = { "merged_${it.gameId}_${it.title}" }) { merged ->
                    MergedGameDealCard(
                        deal = merged,
                        region = region,
                        isWishlisted = wishlistedIds.contains("g_${merged.gameId}"),
                        onOpenStore = { url -> openExternalUrl(context, url) },
                        onToggleWishlist = {
                            val best = merged.offers.first()
                            onToggleWishlist(
                                DealItem(
                                    gameId = "g_${merged.gameId}",
                                    dealId = best.dealId,
                                    storeId = "1",
                                    storeName = best.storeName,
                                    title = merged.title,
                                    salePrice = best.salePrice,
                                    normalPrice = best.normalPrice,
                                    savingsPct = best.savingsPct,
                                    dealRating = (best.savingsPct / 10.0).coerceIn(0.0, 10.0),
                                    metacriticScore = 0,
                                    steamRatingPct = 0,
                                    steamRatingText = "",
                                    steamRatingCount = 0,
                                    steamAppId = merged.steamAppId,
                                    thumbUrl = merged.thumbUrl,
                                    dealUrl = best.getUrl,
                                    releaseDateEpoch = 0L,
                                    cheapestEver = merged.lowestPrice,
                                ),
                            )
                        },
                        onClickCard = {
                            val best = merged.offers.first()
                            onOpenDetail(
                                DealItem(
                                    gameId = "g_${merged.gameId}",
                                    dealId = best.dealId,
                                    storeId = "1",
                                    storeName = best.storeName,
                                    title = merged.title,
                                    salePrice = best.salePrice,
                                    normalPrice = best.normalPrice,
                                    savingsPct = best.savingsPct,
                                    dealRating = (best.savingsPct / 10.0).coerceIn(0.0, 10.0),
                                    metacriticScore = 0,
                                    steamRatingPct = 0,
                                    steamRatingText = "",
                                    steamRatingCount = 0,
                                    steamAppId = merged.steamAppId,
                                    thumbUrl = merged.thumbUrl,
                                    dealUrl = best.getUrl,
                                    releaseDateEpoch = 0L,
                                    cheapestEver = merged.lowestPrice,
                                ),
                            )
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "Authorized PC stores • Cheapest offer shown first",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.attribution_direct_stores),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }

            dealsState is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            dealsState is UiState.Error -> {
                item {
                    ErrorRetryCard(
                        message = dealsState.message,
                        onRetry = onRetry,
                    )
                }
            }

            dealsState is UiState.Success -> {
                if (dealsState.data.isEmpty()) {
                    item {
                        EmptyPlaceholderState(
                            icon = Icons.Outlined.Search,
                            title = "No matching deals found",
                            subtitle = "Try a shorter game title or clear the storefront filter.",
                        )
                    }
                } else {
                    items(dealsState.data, key = { it.gameId }) { deal ->
                        DealComparisonCard(
                            deal = deal,
                            region = region,
                            isWishlisted = wishlistedIds.contains(deal.gameId),
                            onClick = { onOpenDetail(deal) },
                            onToggleWishlist = { onToggleWishlist(deal) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                        )
                    }
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "Authorized PC stores • Gray-market excluded",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.attribution_direct_stores),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun MergedGameDealCard(
    deal: MergedGameDeal,
    region: RegionCurrency,
    isWishlisted: Boolean,
    onOpenStore: (String) -> Unit,
    onToggleWishlist: () -> Unit,
    onClickCard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = MaterialTheme.shapes.medium
    val bestOffer = deal.offers.first()
    val custom = LocalAppCustomization.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, cardShape)
            .tactileClickable(onClick = onClickCard)
            .padding(DsSpace.md)
            .testTag("merged_deal_card_${deal.gameId}"),
        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CleanGameCover(
                title = deal.title,
                storeName = bestOffer.storeName,
                coverUrl = deal.thumbUrl,
                steamAppId = deal.steamAppId,
                aspectRatio = null,
                cornerRadius = DsRadius.sm,
                preferLandscape = true,
                targetWidthPx = 360,
                targetHeightPx = 225,
                compactFallback = true,
                modifier = Modifier
                    .width(96.dp)
                    .height(60.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = deal.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = "Lowest: ${region.formatPrice(deal.lowestPrice)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    if (deal.offers.size > 1) {
                        Text(
                            text = "${deal.offers.size} stores",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            IconButton(
                onClick = onToggleWishlist,
                modifier = Modifier.testTag("merged_wishlist_${deal.gameId}"),
            ) {
                Icon(
                    imageVector = if (isWishlisted) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isWishlisted) "Remove from wishlist" else "Save to wishlist",
                    tint = if (isWishlisted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Store offers sorted cheapest first
        deal.offers.take(4).forEachIndexed { idx, offer ->
            val discPct = offer.savingsPct.roundToInt()
            val isFree = offer.salePrice <= 0.009
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DsRadius.sm))
                    .background(
                        if (idx == 0) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (custom.showStoreNames) {
                    StoreBadgePill(storeName = offer.storeName)
                }
                Spacer(Modifier.weight(1f))
                if (custom.showSavingsBadge && (discPct > 0 || isFree)) {
                    DiscountPill(
                        text = if (isFree) "FREE" else "-$discPct%",
                        isFreeOrLow = isFree || discPct >= 75,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = region.formatPrice(offer.salePrice),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                    if (!custom.compactPrices && offer.normalPrice > offer.salePrice + 0.05) {
                        Text(
                            text = region.formatPrice(offer.normalPrice),
                            style = MaterialTheme.typography.labelSmall.copy(textDecoration = TextDecoration.LineThrough),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onOpenStore(offer.getUrl) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    shape = RoundedCornerShape(DsRadius.sm),
                    modifier = Modifier
                        .height(DsSize.touchTarget)
                        .testTag("merged_get_${offer.dealId}"),
                ) {
                    Text("Get", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun DealComparisonCard(
    deal: DealItem,
    region: RegionCurrency,
    isWishlisted: Boolean,
    onClick: () -> Unit,
    onToggleWishlist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val custom = LocalAppCustomization.current
    val cardPadding = when (custom.cardStyle) {
        "compact" -> DsSpace.sm
        "showcase" -> DsSpace.lg
        else -> DsSpace.md
    }
    val thumbWidth = when (custom.cardStyle) {
        "compact" -> 76.dp
        "showcase" -> 114.dp
        else -> 96.dp
    }
    val thumbHeight = when (custom.cardStyle) {
        "compact" -> 48.dp
        "showcase" -> 72.dp
        else -> 60.dp
    }
    val cardShape = MaterialTheme.shapes.medium
    val discountPct = deal.savingsPct.roundToInt()
    val isFree = deal.salePrice <= 0.009

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
            .tactileClickable(onClick = onClick)
            .padding(cardPadding)
            .testTag("deal_card_${deal.gameId}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CleanGameCover(
            title = deal.title,
            storeName = deal.storeName,
            coverUrl = deal.thumbUrl,
            steamAppId = deal.steamAppId,
            aspectRatio = null,
            cornerRadius = DsRadius.sm,
            preferLandscape = true,
            targetWidthPx = 360,
            targetHeightPx = 225,
            compactFallback = true,
            modifier = Modifier
                .width(thumbWidth)
                .height(thumbHeight),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = deal.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (custom.showStoreNames) {
                    StoreBadgePill(storeName = deal.storeName)
                }
                if (deal.metacriticScore > 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Metacritic",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(11.dp),
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = deal.metacriticScore.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (custom.showSavingsBadge && (discountPct > 0 || isFree)) {
                    DiscountPill(
                        text = if (isFree) "FREE" else "-$discountPct%",
                        isFreeOrLow = isFree || discountPct >= 75,
                    )
                }
                Text(
                    text = region.formatPrice(deal.salePrice),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                )
                if (!custom.compactPrices && deal.normalPrice > deal.salePrice + 0.05) {
                    Text(
                        text = region.formatPrice(deal.normalPrice),
                        style = MaterialTheme.typography.labelSmall.copy(
                            textDecoration = TextDecoration.LineThrough,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        IconButton(
            onClick = onToggleWishlist,
            modifier = Modifier.testTag("wishlist_toggle_${deal.gameId}"),
        ) {
            Icon(
                imageVector = if (isWishlisted) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                contentDescription = if (isWishlisted) "Remove from wishlist" else "Save to wishlist",
                tint = if (isWishlisted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}
