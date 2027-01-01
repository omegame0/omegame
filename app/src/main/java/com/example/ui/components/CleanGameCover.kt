package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.core.PlatformCatalog
import com.example.ui.theme.DsRadius

private val steamAppIdRegex = Regex("""/steam/apps/(\d+)/""", RegexOption.IGNORE_CASE)

/**
 * Extracts a numeric Steam App ID either from an explicit field or from a Steam CDN thumbnail URL.
 */
fun extractSteamAppId(rawUrl: String?, steamAppId: String? = null): String? {
    val explicit = steamAppId?.trim().orEmpty()
    if (explicit.isNotEmpty() && explicit.all { it.isDigit() }) {
        return explicit
    }
    val url = rawUrl?.trim().orEmpty()
    if (url.isEmpty()) return null
    return steamAppIdRegex.find(url)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
}

/**
 * Produces an ordered, deduplicated list of clean HTTPS artwork URLs.
 * Upgrades tiny Steam `capsule_sm_120` thumbnails to crisp 2:3 vertical posters
 * (`library_600x900.jpg`) or HD landscape headers (`header.jpg`), then falls back to [rawUrl].
 */
fun resolveHighResCoverCandidates(
    rawUrl: String?,
    steamAppId: String? = null,
    preferLandscape: Boolean = false,
): List<String> {
    val cleanRaw = rawUrl?.trim().orEmpty()
        .replaceFirst(Regex("^http://", RegexOption.IGNORE_CASE), "https://")
        .takeIf { it.startsWith("https://", ignoreCase = true) }

    val appId = extractSteamAppId(cleanRaw, steamAppId)
    val candidates = linkedSetOf<String>()

    if (appId != null) {
        val portraitUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/library_600x900.jpg"
        val headerUrl = "https://cdn.cloudflare.steamstatic.com/steam/apps/$appId/header.jpg"
        if (preferLandscape) {
            candidates.add(headerUrl)
            candidates.add(portraitUrl)
        } else {
            candidates.add(portraitUrl)
            candidates.add(headerUrl)
        }
    }

    if (cleanRaw != null) {
        candidates.add(cleanRaw)
    }

    return candidates.toList()
}

/**
 * Clean, distraction-free game cover frame.
 * Attempts high-res artwork candidates in order and gracefully degrades to a sharp
 * typographic poster card when no artwork URL is available or all URLs fail.
 */
@Composable
fun CleanGameCover(
    title: String,
    storeName: String,
    coverUrl: String,
    steamAppId: String = "",
    modifier: Modifier = Modifier,
    aspectRatio: Float? = 2f / 3f,
    cornerRadius: Dp = DsRadius.md,
    preferLandscape: Boolean = false,
    targetWidthPx: Int = 480,
    targetHeightPx: Int = 720,
    compactFallback: Boolean = false,
) {
    val context = LocalContext.current
    val candidates = remember(coverUrl, steamAppId, preferLandscape) {
        resolveHighResCoverCandidates(
            rawUrl = coverUrl,
            steamAppId = steamAppId,
            preferLandscape = preferLandscape,
        )
    }

    var candidateIndex by remember(candidates) { mutableIntStateOf(0) }
    LaunchedEffect(candidates) {
        candidateIndex = 0
    }

    val currentUrl = candidates.getOrNull(candidateIndex)
    val shape = RoundedCornerShape(cornerRadius)
    val sizedModifier = if (aspectRatio != null) modifier.aspectRatio(aspectRatio) else modifier

    Box(
        modifier = sizedModifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), shape),
        contentAlignment = Alignment.Center,
    ) {
        if (currentUrl != null) {
            val request = remember(context, currentUrl, targetWidthPx, targetHeightPx) {
                ImageRequest.Builder(context)
                    .data(currentUrl)
                    .size(targetWidthPx, targetHeightPx)
                    .allowHardware(true)
                    .crossfade(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onError = {
                    if (candidateIndex < candidates.size) {
                        candidateIndex += 1
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            TypographicPosterFallback(
                title = title,
                storeName = storeName,
                compact = compactFallback,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TypographicPosterFallback(
    title: String,
    storeName: String,
    compact: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = remember(storeName) { PlatformCatalog.storeColorForName(storeName) }
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val deep = MaterialTheme.colorScheme.surfaceContainerLowest
    val monogram = remember(title) {
        val parts = title.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.isNotEmpty() -> parts[0].take(2).uppercase()
            else -> "OG"
        }
    }

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colors = listOf(
                    accent.copy(alpha = 0.24f),
                    base,
                    deep,
                ),
            ),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = accent.copy(alpha = 0.14f),
                radius = size.minDimension * 0.6f,
                center = Offset(size.width * 0.85f, size.height * 0.15f),
            )
            drawLine(
                color = accent.copy(alpha = 0.25f),
                start = Offset(size.width * 0.12f, size.height * 0.82f),
                end = Offset(size.width * 0.88f, size.height * 0.82f),
                strokeWidth = 1.5.dp.toPx(),
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (compact) 6.dp else 12.dp, vertical = if (compact) 6.dp else 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = monogram,
                style = if (compact) {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                } else {
                    MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black)
                },
                color = accent,
                maxLines = 1,
            )
            if (!compact) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (storeName.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = storeName.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
