package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppStrings
import com.example.core.RegionCurrency
import com.example.data.model.DropCategory
import com.example.data.model.DropPlatformGroup
import com.example.data.model.GiveawayItem
import com.example.ui.theme.DsRadius
import com.example.ui.theme.DsSpace
import com.example.ui.theme.DsStroke

@Composable
fun FreeGiftsSummaryCard(
    allGiveaways: List<GiveawayItem>,
    claimedIds: Set<String>,
    selectedPlatform: String,
    region: RegionCurrency,
    onSelectPlatformGroup: (DropPlatformGroup?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeItems = remember(allGiveaways, claimedIds) {
        allGiveaways.filterNot { it.giveawayId in claimedIds }
    }
    val freeGameCount = remember(activeItems) {
        activeItems.count { it.dropCategory == DropCategory.FREE_GAME }
    }
    val giveawayCount = remember(activeItems) {
        activeItems.count { it.dropCategory == DropCategory.GIVEAWAY }
    }
    val totalValueUsd = remember(activeItems) {
        activeItems.sumOf { it.worthUsd }
    }

    val pcCount = remember(activeItems) {
        activeItems.count { DropPlatformGroup.matches(it.platforms, DropPlatformGroup.PC) }
    }
    val mobileCount = remember(activeItems) {
        activeItems.count { DropPlatformGroup.matches(it.platforms, DropPlatformGroup.MOBILE) }
    }
    val consoleCount = remember(activeItems) {
        activeItems.count { DropPlatformGroup.matches(it.platforms, DropPlatformGroup.CONSOLE) }
    }

    val activeGroup = when (selectedPlatform.lowercase()) {
        "pc", "steam", "epic", "gog", "itch", "amazon" -> DropPlatformGroup.PC
        "mobile" -> DropPlatformGroup.MOBILE
        "console" -> DropPlatformGroup.CONSOLE
        else -> null
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DsRadius.lg))
            .background(MaterialTheme.colorScheme.surface)
            .border(DsStroke.hairline, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(DsRadius.lg))
            .padding(DsSpace.md)
            .testTag("free_gifts_summary_card"),
        verticalArrangement = Arrangement.spacedBy(DsSpace.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(DsRadius.sm))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CardGiftcard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(DsSpace.sm))
                Column {
                    Text(
                        text = LocalAppStrings.current.freeGiftsTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "$freeGameCount Free Games • $giveawayCount Giveaways",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(DsRadius.sm),
            ) {
                Text(
                    text = if (totalValueUsd > 0) region.formatPrice(totalValueUsd) else "${activeItems.size} Free",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        // 3 Platform Divider Tiles (PC / Mobile / Console)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DsSpace.sm),
        ) {
            PlatformGiftTile(
                group = DropPlatformGroup.PC,
                icon = Icons.Outlined.Computer,
                count = pcCount,
                selected = activeGroup == DropPlatformGroup.PC,
                onClick = {
                    onSelectPlatformGroup(if (activeGroup == DropPlatformGroup.PC) null else DropPlatformGroup.PC)
                },
                modifier = Modifier.weight(1f),
            )
            PlatformGiftTile(
                group = DropPlatformGroup.MOBILE,
                icon = Icons.Outlined.Smartphone,
                count = mobileCount,
                selected = activeGroup == DropPlatformGroup.MOBILE,
                onClick = {
                    onSelectPlatformGroup(if (activeGroup == DropPlatformGroup.MOBILE) null else DropPlatformGroup.MOBILE)
                },
                modifier = Modifier.weight(1f),
            )
            PlatformGiftTile(
                group = DropPlatformGroup.CONSOLE,
                icon = Icons.Outlined.SportsEsports,
                count = consoleCount,
                selected = activeGroup == DropPlatformGroup.CONSOLE,
                onClick = {
                    onSelectPlatformGroup(if (activeGroup == DropPlatformGroup.CONSOLE) null else DropPlatformGroup.CONSOLE)
                },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PlatformGiftTile(
    group: DropPlatformGroup,
    icon: ImageVector,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(DsRadius.md))
            .background(bg)
            .border(DsStroke.hairline, borderColor, RoundedCornerShape(DsRadius.md))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 8.dp)
            .testTag("free_gifts_tile_${group.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = group.label,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = group.label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
fun PlatformSectionHeader(
    group: DropPlatformGroup,
    itemCount: Int,
    showOnlyAction: Boolean,
    onFilterToGroup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon = when (group) {
        DropPlatformGroup.PC -> Icons.Outlined.Computer
        DropPlatformGroup.MOBILE -> Icons.Outlined.Smartphone
        DropPlatformGroup.CONSOLE -> Icons.Outlined.SportsEsports
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(DsSpace.xs))
                Text(
                    text = "${group.label} Gifts",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.width(DsSpace.xs))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(DsRadius.xs),
                ) {
                    Text(
                        text = "$itemCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            if (showOnlyAction) {
                TextButton(
                    onClick = onFilterToGroup,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("section_filter_${group.id}"),
                ) {
                    Text("View Only", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        HairlineDivider()
    }
}
