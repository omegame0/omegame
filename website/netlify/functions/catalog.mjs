import { jsonResponse, listPublicFirestoreDocs } from "./lib/security.mjs";

const SHORT_CACHE_MS = 5 * 60 * 1000;
const LONG_CACHE_MS = 30 * 60 * 1000;
const MAX_LOWEST_CACHE_SIZE = 500;
const UPSTREAM_TIMEOUT_MS = 12_000;
const DEFAULT_HEADERS = { "User-Agent": "omegame/1.0 (+https://omegame.netlify.app)" };
const memoryCache = new Map();
const lowestPriceCache = new Map();

function fetchWithTimeout(url, opts = {}) {
  return fetch(url, {
    ...opts,
    headers: { ...DEFAULT_HEADERS, ...(opts.headers || {}) },
    signal: AbortSignal.timeout(UPSTREAM_TIMEOUT_MS),
  });
}

function steamCoverUrl(appId) {
  return `https://cdn.cloudflare.steamstatic.com/steam/apps/${appId}/library_600x900.jpg`;
}

function clampNumber(raw, min, max, fallback = 0) {
  const n = Number(raw);
  if (!Number.isFinite(n)) return fallback;
  return Math.min(max, Math.max(min, n));
}

function setLowestCached(id, price, expiresAt) {
  if (lowestPriceCache.size >= MAX_LOWEST_CACHE_SIZE) {
    const oldestKey = lowestPriceCache.keys().next().value;
    if (oldestKey) lowestPriceCache.delete(oldestKey);
  }
  lowestPriceCache.set(id, { price, expiresAt });
}

const STORE_NAMES = {
  "1": "Steam",
  "2": "GamersGate",
  "3": "Green Man Gaming",
  "7": "GOG",
  "8": "EA App",
  "11": "Humble Store",
  "13": "Ubisoft Connect",
  "15": "Fanatical",
  "21": "WinGameStore",
  "23": "GameBillet",
  "24": "Voidu",
  "25": "Epic Games Store",
  "27": "Gamesplanet",
  "29": "2Game",
  "30": "IndieGala",
  "31": "Battle.net",
  "33": "DLGamer",
  "34": "Noctre",
  "35": "DreamGame",
};

const KENNEY_CC0_PACKS = [
  {
    id: "kenney_2d",
    provider: "kenney",
    title: "Kenney 2D Game Assets (CC0)",
    imageUrl: "",
    claimUrl: "https://kenney.nl/assets/category:2D",
    license: "CC0 1.0 Public Domain",
    description: "Thousands of free sprites, tilesets, characters, and environments for commercial or personal games.",
    attribution: "Kenney (CC0)",
    isAlwaysFree: true,
  },
  {
    id: "kenney_3d",
    provider: "kenney",
    title: "Kenney 3D Low-Poly Kits (CC0)",
    imageUrl: "",
    claimUrl: "https://kenney.nl/assets/category:3D",
    license: "CC0 1.0 Public Domain",
    description: "Modular 3D city, dungeon, racing, platformer, and nature kits ready for any engine.",
    attribution: "Kenney (CC0)",
    isAlwaysFree: true,
  },
  {
    id: "kenney_ui",
    provider: "kenney",
    title: "Kenney UI & Icons Packs (CC0)",
    imageUrl: "",
    claimUrl: "https://kenney.nl/assets/category:UI",
    license: "CC0 1.0 Public Domain",
    description: "Clean HUD panels, buttons, controller glyphs, and pixel or vector interface icons.",
    attribution: "Kenney (CC0)",
    isAlwaysFree: true,
  },
  {
    id: "kenney_audio",
    provider: "kenney",
    title: "Kenney Sound Effects & Audio (CC0)",
    imageUrl: "",
    claimUrl: "https://kenney.nl/assets/category:Audio",
    license: "CC0 1.0 Public Domain",
    description: "Impact, UI click, sci-fi, RPG, and ambient sound effects in public domain.",
    attribution: "Kenney (CC0)",
    isAlwaysFree: true,
  },
];

function getCached(key) {
  const hit = memoryCache.get(key);
  if (hit && hit.expiresAt > Date.now()) return hit.payload;
  return null;
}

function setCached(key, payload, ttlMs = SHORT_CACHE_MS) {
  if (memoryCache.size > 120) {
    const firstKey = memoryCache.keys().next().value;
    if (firstKey) memoryCache.delete(firstKey);
  }
  memoryCache.set(key, { payload, expiresAt: Date.now() + ttlMs });
}

export function normalizeTitleKey(title) {
  return String(title || "")
    .toLowerCase()
    .replace(/\b(edition|goty|game of the year|deluxe|standard|complete|definitive|enhanced|remastered)\b/g, "")
    .replace(/[^\p{L}\p{N}]/gu, "")
    .trim();
}

export function decodeXmlEntities(raw) {
  return String(raw || "")
    .replace(/<!\[CDATA\[([\s\S]*?)\]\]>/g, "$1")
    .replace(/&#x([0-9a-fA-F]+);/g, (m, hex) => {
      const cp = Number.parseInt(hex, 16);
      return Number.isInteger(cp) && cp >= 0 && cp <= 0x10ffff ? String.fromCodePoint(cp) : m;
    })
    .replace(/&#([0-9]+);/g, (m, dec) => {
      const cp = Number.parseInt(dec, 10);
      return Number.isInteger(cp) && cp >= 0 && cp <= 0x10ffff ? String.fromCodePoint(cp) : m;
    })
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&#39;/g, "'")
    .replace(/<[^>]+>/g, " ")
    .replace(/\s+/g, " ")
    .trim();
}

export function parseItchRssItems(xmlText) {
  if (!xmlText || typeof xmlText !== "string") return [];
  const items = [];
  const itemMatches = xmlText.match(/<item>[\s\S]*?<\/item>/gi) || [];
  for (const block of itemMatches.slice(0, 20)) {
    const title = decodeXmlEntities((block.match(/<title>([\s\S]*?)<\/title>/i) || [])[1] || "");
    const link = ((block.match(/<link>([\s\S]*?)<\/link>/i) || [])[1] || "").trim();
    const guid = decodeXmlEntities((block.match(/<guid[^>]*>([\s\S]*?)<\/guid>/i) || [])[1] || link);
    const rawDesc = (block.match(/<description>([\s\S]*?)<\/description>/i) || [])[1] || "";
    const imgMatch =
      rawDesc.match(/<img[^>]+src=["'](https:\/\/[^"']+)["']/i) ||
      block.match(/<media:content[^>]+url=["'](https:\/\/[^"']+)["']/i);
    const plainDesc = decodeXmlEntities(rawDesc).slice(0, 220);
    if (!title || !link.startsWith("https://")) continue;
    items.push({
      id: `itch_${Buffer.from(guid).toString("base64url").slice(0, 24)}`,
      title,
      worth: "FREE",
      thumbnail: imgMatch ? imgMatch[1] : "",
      description: plainDesc || "Free indie game available on itch.io.",
      platforms: "PC, itch.io",
      endDate: "Always Free",
      url: link,
      sourceStore: "itch.io",
      dropCategory: "free_game",
    });
  }
  return items;
}

/**
 * Merges raw deal rows by game: matches Steam App ID first, then normalized title.
 * Sorts each game's store offers cheapest first, preserving exact redirect URLs.
 */
export function mergeDealsByGame(rows, lowestPriceMap = {}) {
  if (!Array.isArray(rows)) return [];
  const groups = new Map();

  for (const d of rows) {
    const dealId = String(d.dealID || "").trim();
    if (!dealId) continue;
    const steamAppId = d.steamAppID && d.steamAppID !== "0" ? String(d.steamAppID).trim() : "";
    const title = String(d.title || "Untitled Game").trim();
    const groupKey = steamAppId ? `steam:${steamAppId}` : `title:${normalizeTitleKey(title) || dealId}`;
    const storeId = String(d.storeID || "1");
    const storeName = STORE_NAMES[storeId] || "Official Store";
    const salePrice = clampNumber(d.salePrice ?? 0, 0, Number.MAX_SAFE_INTEGER, 0);
    const normalPrice = clampNumber(d.normalPrice ?? 0, 0, Number.MAX_SAFE_INTEGER, salePrice);
    const savingsPct = clampNumber(d.savings ?? 0, 0, 100, 0);
    const gameId = String(d.gameID || dealId);
    // Exact redirect link as required — no custom affiliate links.
    const getUrl = `https://www.cheapshark.com/redirect?dealID=${encodeURIComponent(dealId)}`;

    const offer = {
      dealId,
      gameId,
      storeId,
      storeName,
      salePrice,
      normalPrice,
      savingsPct,
      getUrl,
    };

    const rawLowest = lowestPriceMap?.[gameId];
    const lowestCandidate = rawLowest !== undefined && rawLowest !== null ? Number(rawLowest) : NaN;
    const validLowest = Number.isFinite(lowestCandidate) && lowestCandidate >= 0 ? lowestCandidate : null;
    const safeMeta = clampNumber(d.metacriticScore || 0, 0, 100, 0);
    const safeSteamPct = clampNumber(d.steamRatingPercent || 0, 0, 100, 0);
    const safeDealRating = clampNumber(d.dealRating || 0, 0, Number.MAX_SAFE_INTEGER, 0);

    const existing = groups.get(groupKey);
    if (!existing) {
      groups.set(groupKey, {
        id: gameId,
        steamAppId,
        title,
        thumb: steamAppId ? steamCoverUrl(steamAppId) : String(d.thumb || ""),
        metacriticScore: safeMeta,
        steamRatingPct: safeSteamPct,
        dealRating: safeDealRating,
        lowestPrice: validLowest !== null ? validLowest : salePrice,
        offers: [offer],
      });
    } else {
      // Avoid duplicate entries from the exact same store unless cheaper
      const sameStoreIdx = existing.offers.findIndex((o) => o.storeId === storeId);
      if (sameStoreIdx === -1) {
        existing.offers.push(offer);
      } else if (offer.salePrice < existing.offers[sameStoreIdx].salePrice) {
        existing.offers[sameStoreIdx] = offer;
      }
      if (validLowest !== null && validLowest < existing.lowestPrice) {
        existing.lowestPrice = validLowest;
      } else if (salePrice < existing.lowestPrice) {
        existing.lowestPrice = salePrice;
      }
      if (!existing.steamAppId && steamAppId) {
        existing.steamAppId = steamAppId;
        existing.thumb = steamCoverUrl(steamAppId);
      }
      existing.metacriticScore = Math.max(existing.metacriticScore, safeMeta);
      existing.steamRatingPct = Math.max(existing.steamRatingPct, safeSteamPct);
      existing.dealRating = Math.max(existing.dealRating, safeDealRating);
    }
  }

  return Array.from(groups.values()).map((g) => {
    const sortedOffers = g.offers.sort((a, b) => a.salePrice - b.salePrice);
    const best = sortedOffers[0];
    return {
      id: g.id,
      dealId: best.dealId,
      steamAppId: g.steamAppId,
      title: g.title,
      thumb: g.thumb,
      storeId: best.storeId,
      storeName: best.storeName,
      sourceStore: best.storeName,
      salePrice: best.salePrice,
      normalPrice: best.normalPrice,
      savingsPct: best.savingsPct,
      lowestPrice: Math.min(g.lowestPrice, best.salePrice),
      metacriticScore: g.metacriticScore,
      steamRatingPct: g.steamRatingPct,
      dealRating: g.dealRating,
      url: best.getUrl,
      offers: sortedOffers,
    };
  });
}

async function fetchLowestPricesMap(rows) {
  const result = {};
  const uniqueIds = Array.from(
    new Set(
      (Array.isArray(rows) ? rows : [])
        .map((r) => String(r.gameID || "").trim())
        .filter((id) => id && /^\d+$/.test(id))
    )
  ).slice(0, 25);

  const missing = [];
  const now = Date.now();
  for (const id of uniqueIds) {
    const cached = lowestPriceCache.get(id);
    if (cached && cached.expiresAt > now) {
      result[id] = cached.price;
    } else {
      missing.push(id);
    }
  }

  if (missing.length > 0) {
    try {
      const resp = await fetchWithTimeout(
        `https://www.cheapshark.com/api/1.0/games?ids=${encodeURIComponent(missing.join(","))}`
      );
      if (resp.ok) {
        const mapJson = await resp.json();
        for (const id of missing) {
          const rawLow = mapJson?.[id]?.cheapestPriceEver?.price;
          const num = rawLow !== undefined ? Number(rawLow) : null;
          if (num !== null && Number.isFinite(num) && num >= 0) {
            result[id] = num;
            setLowestCached(id, num, now + LONG_CACHE_MS);
          }
        }
      }
    } catch {
      // Non-fatal: still return current deal prices
    }
  }
  return result;
}

export function filterActiveAssetDrops(docs, nowMs = Date.now()) {
  if (!Array.isArray(docs)) return [];
  const out = [];
  for (const doc of docs) {
    const f = doc?.fields || {};
    const nameParts = String(doc?.name || "").split("/");
    const id = nameParts[nameParts.length - 1] || "";
    const provider = f.provider?.stringValue || "fab";
    const title = f.title?.stringValue || "";
    const claimUrl = f.claimUrl?.stringValue || "";
    const imageUrl = f.imageUrl?.stringValue || "";
    const description = f.description?.stringValue || "";
    const endsAtIso = f.endsAt?.timestampValue || "";
    const endsAtMs = endsAtIso ? Date.parse(endsAtIso) : 0;

    if (!title || !claimUrl.startsWith("https://")) continue;
    // Never return expired limited-time offers!
    if (endsAtMs > 0 && endsAtMs <= nowMs) continue;

    out.push({
      id,
      provider,
      title,
      imageUrl: imageUrl.startsWith("https://") ? imageUrl : "",
      claimUrl,
      description,
      endsAt: endsAtIso || null,
      endsAtEpochMs: endsAtMs,
      batchId: f.batchId?.stringValue || "",
      license: provider === "fab" ? "Fab Standard License" : "Unity Standard EULA",
      attribution: provider === "fab" ? "Fab" : "Unity Asset Store",
      isAlwaysFree: false,
    });
  }
  return out.sort((a, b) => (a.endsAtEpochMs || 9e15) - (b.endsAtEpochMs || 9e15));
}

async function fetchPolyHavenAssets() {
  const resp = await fetchWithTimeout("https://api.polyhaven.com/assets?t=textures");
  if (!resp.ok) throw new Error(`Poly Haven HTTP ${resp.status}`);
  const data = await resp.json();
  return Object.entries(data)
    .slice(0, 12)
    .map(([slug, meta]) => ({
      id: `ph_${slug}`,
      provider: "polyhaven",
      title: String(meta?.name || slug.replace(/_/g, " ")),
      imageUrl: `https://cdn.polyhaven.com/asset_img/thumbs/${encodeURIComponent(slug)}.png?width=512`,
      claimUrl: `https://polyhaven.com/a/${encodeURIComponent(slug)}`,
      license: "CC0 1.0 Public Domain",
      description: `Free CC0 PBR texture from Poly Haven (${Array.isArray(meta?.categories) ? meta.categories.slice(0, 2).join(", ") : "Texture"}).`,
      attribution: "Powered by Poly Haven",
      isAlwaysFree: true,
    }));
}

async function fetchAmbientCgAssets() {
  const resp = await fetchWithTimeout(
    "https://ambientcg.com/api/v2/full_json?limit=12&include=imageData,displayData&type=Material"
  );
  if (!resp.ok) throw new Error(`ambientCG HTTP ${resp.status}`);
  const data = await resp.json();
  const rows = Array.isArray(data?.foundAssets) ? data.foundAssets : [];
  return rows.map((asset) => {
    const id = String(asset.assetId || "");
    const thumbs = asset?.previewImage || {};
    const thumb =
      thumbs["512-JPG-242424"] ||
      thumbs["512-PNG"] ||
      thumbs["256-JPG-242424"] ||
      Object.values(thumbs).find((v) => typeof v === "string" && v.startsWith("https://")) ||
      "";
    return {
      id: `acg_${id}`,
      provider: "ambientcg",
      title: String(asset?.displayName || id),
      imageUrl: typeof thumb === "string" && thumb.startsWith("https://") ? thumb : "",
      claimUrl: `https://ambientcg.com/view?id=${encodeURIComponent(id)}`,
      license: "CC0 1.0 Public Domain",
      description: `Free CC0 material (${String(asset?.dataType || "Material")}) from ambientCG.`,
      attribution: "ambientCG (CC0)",
      isAlwaysFree: true,
    };
  });
}

export const handler = async (event) => {
  const origin = event.headers?.origin || "";
  if (event.httpMethod === "OPTIONS") return jsonResponse(204, {}, {}, origin);

  const params = event.queryStringParameters || {};
  const source = (params.source || "deals").toLowerCase();
  const q = (params.q || "").trim().slice(0, 120);
  const storeId = (params.storeId || "").trim();
  const cacheKey = `${source}|${q}|${storeId}|${params.sortBy || ""}|${params.upperPrice || ""}`;

  const cached = getCached(cacheKey);
  if (cached) {
    return jsonResponse(
      200,
      { ...cached, cached: true },
      { "Cache-Control": "public, s-maxage=300, stale-while-revalidate=600" },
      origin
    );
  }

  try {
    let payload;
    let cacheTtl = SHORT_CACHE_MS;

    if (source === "deals") {
      const url = new URL("https://www.cheapshark.com/api/1.0/deals");
      url.searchParams.set("pageSize", "60");
      url.searchParams.set("sortBy", params.sortBy || "Deal Rating");
      if (q) url.searchParams.set("title", q);
      if (storeId) url.searchParams.set("storeID", storeId);
      if (params.upperPrice) url.searchParams.set("upperPrice", params.upperPrice);

      const resp = await fetchWithTimeout(url.toString());
      if (!resp.ok) throw new Error(`Deals upstream HTTP ${resp.status}`);
      const rawRows = await resp.json();
      const lowMap = await fetchLowestPricesMap(rawRows);
      const items = mergeDealsByGame(rawRows, lowMap);
      payload = { source: "deals", count: items.length, items };
    } else if (source === "free-games") {
      // Combine Epic free promotions (active + upcoming) + 100%-off store deals + itch.io official RSS + GOG free catalog.
      // Zero third-party giveaway aggregators.
      const collected = [];
      const [epicResult, csResult, itchResult, gogResult] = await Promise.allSettled([
        fetchWithTimeout(
          "https://store-site-backend-static.ak.epicgames.com/freeGamesPromotions?locale=en-US&country=US&allowCountries=US"
        ).then((r) => (r.ok ? r.json() : null)),
        fetchWithTimeout("https://www.cheapshark.com/api/1.0/deals?upperPrice=0&pageSize=25").then((r) => (r.ok ? r.json() : [])),
        fetchWithTimeout("https://itch.io/games/price-free.xml").then((r) => (r.ok ? r.text() : "")),
        fetchWithTimeout(
          "https://catalog.gog.com/v1/catalog?limit=16&price=free&order=desc:trending&countryCode=US&currencyCode=USD&locale=en-US"
        ).then((r) => (r.ok ? r.json() : null)),
      ]);

      if (epicResult.status === "fulfilled" && epicResult.value) {
        const elements = epicResult.value?.data?.Catalog?.searchStore?.elements || [];
        for (const el of elements) {
          const activeOffer = (el?.promotions?.promotionalOffers || [])
            .flatMap((g) => g?.promotionalOffers || [])
            .find((o) => o?.discountSetting?.discountPercentage === 0);
          const upcomingOffer = !activeOffer
            ? (el?.promotions?.upcomingPromotionalOffers || [])
                .flatMap((g) => g?.promotionalOffers || [])
                .find((o) => o?.discountSetting?.discountPercentage === 0)
            : null;
          if (!activeOffer && !upcomingOffer) continue;
          const isUpcoming = !activeOffer && Boolean(upcomingOffer);
          const offer = activeOffer || upcomingOffer;
          const imgs = Array.isArray(el.keyImages) ? el.keyImages : [];
          const thumb =
            (imgs.find((i) => i.type === "OfferImageWide" || i.type === "DieselStoreFrontWide" || i.type === "Thumbnail") || imgs[0])?.url || "";
          const rawSlug =
            el?.catalogNs?.mappings?.[0]?.pageSlug ||
            (el?.productSlug && el.productSlug !== "[]" ? el.productSlug : "") ||
            el?.urlSlug ||
            "";
          const safeSlugPath = String(rawSlug)
            .split("/")
            .filter(Boolean)
            .map((seg) => encodeURIComponent(seg))
            .join("/");
          const url = safeSlugPath
            ? `https://store.epicgames.com/en-US/p/${safeSlugPath}`
            : "https://store.epicgames.com/en-US/free-games";
          const origCents = Number(el?.price?.totalPrice?.originalPrice || 0);
          const worth = origCents > 0 ? `$${(origCents / 100).toFixed(2)}` : "FREE";
          collected.push({
            id: `epic_${el.id || normalizeTitleKey(el.title)}`,
            title: isUpcoming ? `${el.title || "Epic Free Game"} (Upcoming)` : (el.title || "Epic Free Game"),
            worth,
            thumbnail: thumb,
            description: (isUpcoming ? "Upcoming free game event. " : "") + String(el.description || ""),
            platforms: "PC, Epic Games Store",
            endDate: String(offer?.endDate || "Limited Time").slice(0, 19).replace("T", " "),
            url,
            sourceStore: "Epic Games",
            dropCategory: "free_game",
          });
        }
      }

      if (csResult.status === "fulfilled" && Array.isArray(csResult.value)) {
        const merged = mergeDealsByGame(csResult.value, {});
        for (const d of merged) {
          collected.push({
            id: `free_${d.dealId}`,
            title: d.title,
            worth: d.normalPrice > 0 ? `$${d.normalPrice.toFixed(2)}` : "FREE",
            thumbnail: d.thumb,
            description: `100% off limited-time deal on ${d.storeName}.`,
            platforms: `PC, ${d.storeName}`,
            endDate: "Limited Time",
            url: d.url, // exact redirect link
            sourceStore: d.storeName,
            dropCategory: "free_game",
          });
        }
      }

      if (gogResult.status === "fulfilled" && Array.isArray(gogResult.value?.products)) {
        for (const prod of gogResult.value.products) {
          const finalAmt = Number(prod?.price?.finalMoney?.amount || 0);
          const baseAmt = Number(prod?.price?.baseMoney?.amount || 0);
          if (finalAmt > 0.01 || !prod?.title) continue;
          const url = String(prod.storeLink || "").startsWith("https://")
            ? prod.storeLink
            : `https://www.gog.com/en/game/${prod.slug || ""}`;
          collected.push({
            id: `gog_${prod.id || normalizeTitleKey(prod.title)}`,
            title: prod.title,
            worth: baseAmt > 0 ? `$${baseAmt.toFixed(2)}` : "FREE",
            thumbnail: prod.coverHorizontal || prod.coverVertical || "",
            description: baseAmt > 0 ? "100% off giveaway on GOG." : "Free DRM-free game on GOG.",
            platforms: "PC, GOG",
            endDate: baseAmt > 0 ? "Limited Time" : "Always Free",
            url,
            sourceStore: "GOG",
            dropCategory: "free_game",
          });
        }
      }

      if (itchResult.status === "fulfilled" && itchResult.value) {
        collected.push(...parseItchRssItems(itchResult.value));
      }

      const seenTitles = new Set();
      const dedupedFree = [];
      for (const item of collected) {
        const key = normalizeTitleKey(item.title) || item.id;
        if (seenTitles.has(key)) continue;
        seenTitles.add(key);
        dedupedFree.push(item);
      }

      payload = {
        source: "free-games",
        count: dedupedFree.length,
        items: dedupedFree,
        portals: [
          { store: "GOG", title: "GOG Giveaways", url: "https://www.gog.com/#giveaway" },
          { store: "itch.io", title: "itch.io Free Games", url: "https://itch.io/games/free" },
          { store: "Epic Games Store", title: "Epic Weekly Free Games", url: "https://store.epicgames.com/en-US/free-games" },
        ],
      };
    } else if (source === "assets") {
      // Strictly respects each source's terms:
      // - Poly Haven: public API with custom User-Agent + "Powered by Poly Haven" credit
      // - ambientCG: public CC0 API
      // - Kenney: official CC0 portal links (no scraping)
      // - Fab / Unity: NEVER scraped automatically (served from Creator-published /assetDrops)
      cacheTtl = LONG_CACHE_MS;
      const [phRes, acgRes, dropsRes] = await Promise.allSettled([
        fetchPolyHavenAssets(),
        fetchAmbientCgAssets(),
        listPublicFirestoreDocs("assetDrops"),
      ]);

      const activeDrops =
        dropsRes.status === "fulfilled" ? filterActiveAssetDrops(dropsRes.value) : [];
      const polyHaven = phRes.status === "fulfilled" ? phRes.value : [];
      const ambientCg = acgRes.status === "fulfilled" ? acgRes.value : [];
      payload = {
        source: "assets",
        limitedTime: activeDrops,
        alwaysFree: [...polyHaven, ...ambientCg, ...KENNEY_CC0_PACKS],
        attributions: {
          polyhaven: "Powered by Poly Haven (CC0)",
          ambientcg: "ambientCG (CC0 1.0 Public Domain)",
          kenney: "Kenney (CC0 1.0 Public Domain)",
        },
        count: activeDrops.length + polyHaven.length + ambientCg.length + KENNEY_CC0_PACKS.length,
      };
    } else if (source === "asset-drops") {
      const docs = await listPublicFirestoreDocs("assetDrops");
      const items = filterActiveAssetDrops(docs);
      cacheTtl = 60 * 1000;
      payload = { source: "asset-drops", count: items.length, items };
    } else if (source === "steam-featured") {
      const resp = await fetchWithTimeout("https://store.steampowered.com/api/featuredcategories?cc=us&l=english");
      if (!resp.ok) throw new Error(`Steam featured HTTP ${resp.status}`);
      const data = await resp.json();
      const specials = (data?.specials?.items || []).map((item) => ({
        appId: String(item.id),
        title: String(item.name || ""),
        sourceStore: "Steam",
        discountPercent: Number(item.discount_percent || 0),
        originalPrice: Number(item.original_price || 0) / 100,
        finalPrice: Number(item.final_price || 0) / 100,
        coverUrl: steamCoverUrl(item.id),
        url: `https://store.steampowered.com/app/${item.id}/`,
      }));
      payload = { source: "Steam", count: specials.length, items: specials };
    } else if (source === "steam-search" && q) {
      const resp = await fetchWithTimeout(
        `https://store.steampowered.com/api/storesearch/?term=${encodeURIComponent(q)}&l=english&cc=US`
      );
      if (!resp.ok) throw new Error(`Steam search HTTP ${resp.status}`);
      const data = await resp.json();
      const items = (data?.items || []).map((item) => ({
        appId: String(item.id),
        title: String(item.name || ""),
        sourceStore: "Steam",
        priceUsd: item.price ? Number(item.price.final || 0) / 100 : 0,
        retailUsd: item.price ? Number(item.price.initial || 0) / 100 : 0,
        coverUrl: steamCoverUrl(item.id),
        url: `https://store.steampowered.com/app/${item.id}/`,
      }));
      payload = { source: "Steam", count: items.length, items };
    } else if (source === "epic-search" && q) {
      const url = `https://www.cheapshark.com/api/1.0/deals?storeID=25&title=${encodeURIComponent(q)}&pageSize=12`;
      const resp = await fetchWithTimeout(url);
      if (!resp.ok) throw new Error(`Epic search HTTP ${resp.status}`);
      const items = mergeDealsByGame(await resp.json(), {}).map((d) => ({
        ...d,
        sourceStore: "Epic Games Store",
        url: `https://store.epicgames.com/en-US/browse?q=${encodeURIComponent(d.title)}`,
      }));
      payload = { source: "Epic Games Store", count: items.length, items };
    } else {
      return jsonResponse(400, { error: "Unsupported catalog source or missing query." }, {}, origin);
    }

    setCached(cacheKey, payload, cacheTtl);
    const maxAge = Math.floor(cacheTtl / 1000);
    return jsonResponse(
      200,
      { ...payload, cached: false },
      { "Cache-Control": `public, s-maxage=${maxAge}, stale-while-revalidate=${maxAge * 2}` },
      origin
    );
  } catch (err) {
    return jsonResponse(502, { error: err?.message || "Upstream catalog error." }, {}, origin);
  }
};
