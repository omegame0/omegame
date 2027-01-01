package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.LocalAppStrings
import com.example.data.model.AssetOffer
import com.example.data.repository.AssetsCatalogResult
import com.example.ui.UiState
import com.example.ui.components.ErrorRetryCard
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.openExternalUrl
import com.example.ui.theme.DsLayout
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSize
import com.example.ui.theme.DsSpace
import com.example.ui.theme.DsStroke
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val FAB_LIMITED_FREE_URL = "https://www.fab.com/limited-time-free"
private const val UNITY_PUBLISHER_WEEK_URL = "https://assetstore.unity.com/publisher-of-the-week"
private const val POLY_HAVEN_URL = "https://polyhaven.com/"

@Composable
fun AssetsScreen(
    assetsState: UiState<AssetsCatalogResult>,
    isOnline: Boolean,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var selectedCc0Filter by rememberSaveable { mutableStateOf("all") }

    // Live 1-second tick so Fab / Unity countdowns stay accurate and expired offers vanish automatically.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            nowMs = System.currentTimeMillis()
        }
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
            contentPadding = PaddingValues(horizontal = DsLayout.screenGutter, vertical = DsSpace.md),
            verticalArrangement = Arrangement.spacedBy(DsSpace.md),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.navAssets,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Fab biweekly freebies, Unity free pack & always-free CC0 assets",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        modifier = Modifier.testTag("assets_refresh_button"),
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh assets",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }
                }
            }

            if (!isOnline) {
                item { OfflineStatusBanner() }
            }

            when (assetsState) {
                is UiState.Loading -> {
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

                is UiState.Error -> {
                    item {
                        ErrorRetryCard(
                            message = assetsState.message,
                            onRetry = onRefresh,
                        )
                    }
                }

                is UiState.Success -> {
                    val data = assetsState.data
                    val activeLimited = data.limitedTime.filterNot { it.isExpired(nowMs) }
                    val fabOffers = activeLimited.filter { it.provider.equals("fab", ignoreCase = true) }
                    val unityOffers = activeLimited.filter { it.provider.equals("unity", ignoreCase = true) }
                    val filteredCc0 = data.alwaysFree.filter {
                        selectedCc0Filter == "all" || it.provider.equals(selectedCc0Filter, ignoreCase = true)
                    }

                    // Fab Limited-Time Free Section
                    item {
                        AssetsSectionHeader(
                            title = "Fab Limited-Time Free",
                            subtitle = "Rotates every two weeks • Claim directly on Fab",
                        )
                    }
                    if (fabOffers.isEmpty()) {
                        item {
                            EmptyPortalCard(
                                title = "No active Fab batch posted yet",
                                subtitle = "New biweekly offers are published manually to respect Fab terms. Check Fab directly for the latest free rotation.",
                                buttonLabel = "Open Fab Limited-Time Free",
                                testTag = "assets_open_fab_portal",
                                onClick = { openExternalUrl(context, FAB_LIMITED_FREE_URL) },
                            )
                        }
                    } else {
                        items(fabOffers, key = { it.id }) { offer ->
                            LimitedAssetOfferCard(
                                offer = offer,
                                nowMs = nowMs,
                                buttonLabel = "Claim on Fab",
                                onClaim = { openExternalUrl(context, offer.claimUrl) },
                            )
                        }
                    }

                    // Unity Publisher of the Week Section
                    item {
                        AssetsSectionHeader(
                            title = "Unity Publisher of the Week",
                            subtitle = "Weekly free asset giveaway on the Unity Asset Store",
                        )
                    }
                    if (unityOffers.isEmpty()) {
                        item {
                            EmptyPortalCard(
                                title = "No active Unity offer posted yet",
                                subtitle = "Open the official Unity Asset Store page to check this week's free publisher pack.",
                                buttonLabel = "Open Unity Asset Store",
                                testTag = "assets_open_unity_portal",
                                onClick = { openExternalUrl(context, UNITY_PUBLISHER_WEEK_URL) },
                            )
                        }
                    } else {
                        items(unityOffers, key = { it.id }) { offer ->
                            LimitedAssetOfferCard(
                                offer = offer,
                                nowMs = nowMs,
                                buttonLabel = "Claim on Unity",
                                onClaim = { openExternalUrl(context, offer.claimUrl) },
                            )
                        }
                    }

                    // Always-Free CC0 Assets Section
                    item {
                        AssetsSectionHeader(
                            title = "Always-Free CC0 Assets",
                            subtitle = "Public domain textures, materials, 2D/3D kits & audio",
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
                        ) {
                            listOf(
                                "all" to "All",
                                "polyhaven" to "Poly Haven",
                                "ambientcg" to "ambientCG",
                                "kenney" to "Kenney",
                            ).forEach { (key, label) ->
                                FilterChip(
                                    selected = selectedCc0Filter == key,
                                    onClick = { selectedCc0Filter = key },
                                    label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.primary,
                                    ),
                                    modifier = Modifier.testTag("assets_filter_$key"),
                                )
                            }
                        }
                    }

                    // Required attribution banner for Poly Haven + CC0 sources
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(DsRadius.md),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = DsSpace.md, vertical = DsSpace.sm),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Verified,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "${data.polyHavenAttribution} • ambientCG (CC0) • Kenney (CC0)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                OutlinedButton(
                                    onClick = { openExternalUrl(context, POLY_HAVEN_URL) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .height(DsSize.touchTarget)
                                        .testTag("assets_polyhaven_credit_link"),
                                ) {
                                    Text("Visit", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    items(filteredCc0, key = { it.id }) { asset ->
                        AlwaysFreeAssetCard(
                            asset = asset,
                            onOpen = { openExternalUrl(context, asset.claimUrl) },
                        )
                    }

                    item { Spacer(Modifier.height(DsSpace.lg)) }
                }
            }
        }
    }
}

@Composable
private fun AssetsSectionHeader(
    title: String,
    subtitle: String,
) {
    Column(modifier = Modifier.padding(top = DsSpace.xs)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyPortalCard(
    title: String,
    subtitle: String,
    buttonLabel: String,
    testTag: String,
    onClick: () -> Unit,
) {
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
                imageVector = Icons.Outlined.Inventory2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(DsRadius.sm),
            modifier = Modifier
                .fillMaxWidth()
                .height(DsSize.touchTarget)
                .testTag(testTag),
        ) {
            Text(buttonLabel, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun LimitedAssetOfferCard(
    offer: AssetOffer,
    nowMs: Long,
    buttonLabel: String,
    onClaim: () -> Unit,
) {
    val context = LocalContext.current
    val endDateLabel = remember(offer.endsAtEpochMs) {
        if (offer.endsAtEpochMs > 0L) {
            SimpleDateFormat("MMM d, yyyy HH:mm", Locale.US).format(Date(offer.endsAtEpochMs))
        } else {
            "Limited Time"
        }
    }
    val countdownText = formatAssetCountdown(offer.endsAtEpochMs, nowMs)
    val isUrgent = offer.endsAtEpochMs > nowMs && (offer.endsAtEpochMs - nowMs) < 48L * 3600L * 1000L

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.lg))
            .background(MaterialTheme.colorScheme.surface)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
            .testTag("asset_limited_card_${offer.id}"),
    ) {
        if (offer.imageUrl.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(offer.imageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = offer.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
                    .clip(RoundedCornerShape(topStart = DsRadius.lg, topEnd = DsRadius.lg)),
            )
        }
        Column(
            modifier = Modifier.padding(DsSpace.md),
            verticalArrangement = Arrangement.spacedBy(DsSpace.xs),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = if (offer.provider.equals("fab", ignoreCase = true)) "FAB FREE" else "UNITY FREE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = countdownText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isUrgent) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            Text(
                text = offer.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (offer.description.isNotBlank()) {
                Text(
                    text = offer.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Ends: $endDateLabel",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Button(
                onClick = onClaim,
                shape = RoundedCornerShape(DsRadius.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(DsSize.touchTarget)
                    .testTag("asset_claim_button_${offer.id}"),
            ) {
                Text(buttonLabel, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun AlwaysFreeAssetCard(
    asset: AssetOffer,
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.md))
            .background(MaterialTheme.colorScheme.surface)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.md))
            .padding(DsSpace.sm)
            .testTag("asset_cc0_card_${asset.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (asset.imageUrl.isNotBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(asset.imageUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = asset.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(DsRadius.sm))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(DsRadius.sm))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Category,
                    contentDescription = asset.provider,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Spacer(Modifier.width(DsSpace.md))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = asset.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (asset.description.isNotBlank()) {
                Text(
                    text = asset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = if (asset.license.isNotBlank()) asset.license else "CC0 1.0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (asset.attribution.isNotBlank()) {
                    Text(
                        text = asset.attribution,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        OutlinedButton(
            onClick = onOpen,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            shape = RoundedCornerShape(DsRadius.sm),
            modifier = Modifier
                .height(DsSize.touchTarget)
                .testTag("asset_open_button_${asset.id}"),
        ) {
            Text("Get", style = MaterialTheme.typography.labelMedium)
        }
    }
}

private fun formatAssetCountdown(endsAtEpochMs: Long, nowMs: Long): String {
    if (endsAtEpochMs <= 0L) return "Limited Time"
    val diffMs = endsAtEpochMs - nowMs
    if (diffMs <= 0L) return "Expired"
    val totalSec = diffMs / 1000L
    val days = totalSec / 86400L
    val hours = (totalSec % 86400L) / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    return when {
        days > 0 -> "${days}d ${hours}h ${mins}m left"
        hours > 0 -> "${hours}h ${mins}m ${secs}s left"
        else -> "${mins}m ${secs}s left"
    }
}
