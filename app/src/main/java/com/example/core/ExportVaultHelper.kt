package com.example.core

import com.example.data.model.ClaimedGiveawayDoc
import com.example.data.model.GiveawayItem
import com.example.data.model.PriceAlertDoc
import com.example.data.model.WishlistEntry
import com.example.ui.components.formatCountdown
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExportVaultHelper {

    fun formatGiveawayShareText(item: GiveawayItem, region: RegionCurrency): String {
        val tag = if (item.isPermanentFree) "Free-to-Play" else item.dropCategory.label
        val valuePart = if (item.worthUsd > 0) " (worth ${region.formatPrice(item.worthUsd)} -> FREE)" else " (FREE)"
        val (expiry, _) = formatCountdown(item.endDate)
        return buildString {
            appendLine("[${tag.uppercase()}] ${item.title}$valuePart")
            appendLine("Platform: ${item.platforms}")
            appendLine("Source: ${item.sourceName} • $expiry")
            append(item.openGiveawayUrl)
        }
    }

    fun exportVaultAsJson(
        wishlist: List<WishlistEntry>,
        alerts: List<PriceAlertDoc>,
        claimed: List<ClaimedGiveawayDoc>,
        exportedAtEpoch: Long = System.currentTimeMillis(),
    ): String {
        val root = JSONObject()
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date(exportedAtEpoch))
        root.put("app", "omegame")
        root.put("schemaVersion", 1)
        root.put("exportedAt", iso)

        val wishlistArr = JSONArray()
        wishlist.forEach { entry ->
            wishlistArr.put(
                JSONObject().apply {
                    put("gameId", entry.gameId)
                    put("title", entry.title)
                    put("storeName", entry.storeName)
                    put("platform", entry.platform)
                    put("salePriceUsd", entry.salePrice)
                    put("normalPriceUsd", entry.normalPrice)
                    put("cheapestEverUsd", entry.cheapestEver)
                    put("savingsPct", entry.savingsPct)
                    put("dealUrl", entry.dealUrl)
                    put("note", entry.personalNote)
                },
            )
        }
        root.put("wishlist", wishlistArr)

        val alertsArr = JSONArray()
        alerts.forEach { alert ->
            alertsArr.put(
                JSONObject().apply {
                    put("id", alert.id)
                    put("gameId", alert.gameId)
                    put("gameTitle", alert.gameTitle)
                    put("targetPriceUsd", alert.targetPriceUsd)
                    put("minDiscountPercent", alert.minDiscountPercent)
                    put("notifyOnFree", alert.notifyOnFree)
                    put("enabled", alert.enabled)
                },
            )
        }
        root.put("priceAlerts", alertsArr)

        val claimedArr = JSONArray()
        claimed.forEach { item ->
            claimedArr.put(
                JSONObject().apply {
                    put("giveawayId", item.giveawayId)
                    put("title", item.title)
                    put("type", item.type)
                    put("worthUsd", item.worthUsd)
                    put("platforms", item.platforms)
                    put("claimUrl", item.claimUrl)
                },
            )
        }
        root.put("claimedFreebies", claimedArr)
        root.put("totalSavedUsd", claimed.sumOf { it.worthUsd })

        return root.toString(2)
    }

    fun exportVaultAsMarkdown(
        wishlist: List<WishlistEntry>,
        alerts: List<PriceAlertDoc>,
        claimed: List<ClaimedGiveawayDoc>,
        region: RegionCurrency,
    ): String = buildString {
        appendLine("# omegame Vault Export")
        appendLine()
        appendLine("- Wishlist games: ${wishlist.size}")
        appendLine("- Active alerts: ${alerts.count { it.enabled }} / ${alerts.size}")
        appendLine("- Claimed freebies: ${claimed.size} (Total saved: ${region.formatPrice(claimed.sumOf { it.worthUsd })})")
        appendLine()

        appendLine("## Claimed Free Games & Giveaways")
        if (claimed.isEmpty()) {
            appendLine("_None claimed yet._")
        } else {
            claimed.forEach { item ->
                val value = if (item.worthUsd > 0) " — ${region.formatPrice(item.worthUsd)}" else ""
                appendLine("- **${item.title}** (${item.platforms})$value")
            }
        }
        appendLine()

        appendLine("## Wishlist")
        if (wishlist.isEmpty()) {
            appendLine("_Empty._")
        } else {
            wishlist.forEach { entry ->
                val note = if (entry.personalNote.isNotBlank()) " — _${entry.personalNote}_" else ""
                appendLine("- [${entry.title}](${entry.dealUrl}) — ${region.formatPrice(entry.salePrice)} on ${entry.storeName}$note")
            }
        }
        appendLine()

        appendLine("## Price Alerts")
        if (alerts.isEmpty()) {
            appendLine("_None configured._")
        } else {
            alerts.forEach { alert ->
                val status = if (alert.enabled) "Active" else "Paused"
                val freeTag = if (alert.notifyOnFree) ", Free alert ON" else ""
                appendLine("- **${alert.gameTitle}** ≤ ${region.formatPrice(alert.targetPriceUsd)} (≥${alert.minDiscountPercent}% off$freeTag, $status)")
            }
        }
    }
}
