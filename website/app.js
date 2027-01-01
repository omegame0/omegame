(function () {
  "use strict";

  const STORAGE_KEY = "omegame_pc_web_v2";
  const ALLOWED_THEMES = ["mint", "cobalt", "amber", "crimson", "mono"];
  const RATES = {
    USD: { symbol: "$", rate: 1, decimals: 2 },
    EUR: { symbol: "€", rate: 0.92, decimals: 2 },
    GBP: { symbol: "£", rate: 0.79, decimals: 2 },
    INR: { symbol: "₹", rate: 84.5, decimals: 0 },
  };
  const STORE_NAMES = {
    "1": "Steam",
    "2": "GamersGate",
    "3": "GreenManGaming",
    "7": "GOG",
    "8": "EA",
    "11": "Humble",
    "13": "Ubisoft",
    "15": "Fanatical",
    "21": "WinGameStore",
    "25": "Epic Games",
  };

  const PC_PATTERNS = [/\bpc\b/i, /\bwindows\b/i, /\bsteam\b/i, /\bepic\b/i, /\bgog\b/i, /\bitch(\.io)?\b/i, /\bamazon\b/i, /\bprime\b/i, /\bbrowser\b/i, /\bmac\b/i, /\blinux\b/i, /\bdrm-free\b/i];
  const MOBILE_PATTERNS = [/\bandroid\b/i, /\bios\b/i, /\bmobile\b/i, /\biphone\b/i, /\bipad\b/i];
  const CONSOLE_PATTERNS = [/\bplaystation\b/i, /\bps4\b/i, /\bps5\b/i, /\bxbox\b/i, /\bswitch\b/i, /\bnintendo\b/i, /\bconsole\b/i];
  const GIVEAWAY_WORDS = /\b(dlc|beta|key|keys|pack|bundle|loot|starter|cosmetic|skin|currency|booster|trial|voucher|code|pass)\b/i;

  const FALLBACK_DROPS = [
    {
      id: "fallback_epic",
      title: "Epic Games Weekly Free Game",
      worthUsd: 0,
      worthLabel: "FREE",
      thumbnail: "",
      description: "Claim this week's rotating paid PC game free to keep forever on the Epic Games Store.",
      url: "https://store.epicgames.com/en-US/free-games",
      platforms: "PC, Epic Games Store",
      endDate: "Limited Time",
      users: 5000,
      sourceName: "Epic Games",
      dropCategory: "free_game",
    },
    {
      id: "fallback_gog",
      title: "GOG Giveaways",
      worthUsd: 0,
      worthLabel: "FREE",
      thumbnail: "",
      description: "Check active DRM-free giveaway offers directly on GOG.",
      url: "https://www.gog.com/#giveaway",
      platforms: "PC, GOG",
      endDate: "Limited Time",
      users: 2400,
      sourceName: "GOG",
      dropCategory: "giveaway",
    },
    {
      id: "fallback_itch",
      title: "itch.io Free Indie Games",
      worthUsd: 0,
      worthLabel: "FREE",
      thumbnail: "",
      description: "Browse newly released and popular free indie games on itch.io.",
      url: "https://itch.io/games/free",
      platforms: "PC, itch.io",
      endDate: "Always Free",
      users: 1500,
      sourceName: "itch.io",
      dropCategory: "free_game",
    },
  ];

  const I18N = {
    en: {
      navDrops: "Drops",
      navAssets: "Assets",
      navExplore: "Explore",
      navLibrary: "Library",
      navTrending: "Trending",
      navVault: "Vault",
      navInstall: "Install",
      navAdmin: "Admin",
      navCreator: "Creator",
      navSettings: "Settings",
      libraryEyebrow: "MY GAME LIBRARY",
      librarySub: "Search, filter by store, verify Steam via OpenID, or add Epic & PC games manually.",
      getApkBtn: "Get Android APK",
      refreshBtn: "Refresh",
      installPcBtn: "Install PC App",
      downloadApkBtn: "Download APK",
      freeGiftsEyebrow: "FREE GIFTS",
      platformPc: "PC",
      platformMobile: "Mobile",
      platformConsole: "Console",
      allPlatforms: "All Platforms",
      allGifts: "All Gifts",
      freeGamesChip: "Free Games",
      giveawaysChip: "Giveaways",
      limitedOnlyBtn: "Limited-Time Only",
      limitedOnlyDesc: "Hide permanent Free-to-Play games from Drops",
      hideClaimedBtn: "Hide Claimed",
      hideClaimedDesc: "Keep your feed focused on unclaimed gifts",
      clearBtn: "Clear",
      searchBtn: "Search",
      allStores: "All Stores",
      dropSearchPlaceholder: "Search free games, stores, or giveaway keys…",
      dealSearchPlaceholder: "Search PC deals (e.g. Hades, Cyberpunk, Witcher)…",
      sortValue: "Sort: Top Value",
      sortEnding: "Sort: Ending Soon",
      sortPopular: "Sort: Popular",
      exportJsonBtn: "Export JSON",
      exportMdBtn: "Export Markdown",
      clearVaultBtn: "Clear Local Vault",
      settingsLangEyebrow: "LANGUAGE",
      settingsLangTitle: "Language & Direction",
      settingsLangSub: "Choose your language. Arabic switches the entire layout to right-to-left automatically.",
      settingsCurrencyEyebrow: "REGION",
      settingsCurrencyTitle: "Currency",
      settingsCurrencySub: "Convert game prices and gift values automatically.",
      settingsThemeEyebrow: "APPEARANCE",
      settingsThemeTitle: "Accent Theme",
      settingsThemeSub: "Matches the matte charcoal palette of the omegame Android app.",
      settingsDropsEyebrow: "FEED",
      settingsDropsTitle: "Drop Feed Defaults",
      settingsDataEyebrow: "DATA",
      settingsDataTitle: "Vault Export & Privacy",
      settingsPrivacyBody: "No ads, no trackers, zero API keys in the client. Deals, Steam info, and assets are cached server-side and follow each source's attribution rules.",
      tabs: {
        drops: ["omegame Free Drops", "Free games & giveaways across Epic, Steam, GOG & itch.io"],
        assets: ["Free Dev Assets", "Fab biweekly freebies, Unity weekly pack & CC0 assets"],
        explore: ["Explore Deals", "Compare PC game discounts side by side, cheapest store first"],
        library: ["My Library", "Search, filter by store, link Steam (OpenID), and add Epic games manually"],
        trending: ["Trending Deals", "Top-rated offers ranked by Steam & Metacritic scores"],
        vault: ["My Vault", "Claimed freebies & saved deals stored privately in your browser"],
        install: ["Install omegame", "Download the Android APK from GitHub Releases or install on PC"],
        admin: ["Admin Console", "Send FCM push notifications (server-verified ID 0 or ID 1)"],
        creator: ["Creator Console", "Publish signed APK updates & Fab/Unity asset batches (ID 0)"],
        settings: ["Settings", "Language, currency, theme & drop feed preferences"],
      },
      viewOnly: "View Only",
      claimBtn: "Claim",
      markBtn: "Mark",
      ownedBtn: "Owned",
      shareBtn: "Share",
      openDealBtn: "Get",
      saveBtn: "Save",
      savedBtn: "Saved",
      freeGamesLabel: "Free Games",
      giveawaysLabel: "Giveaways",
      langToast: "Language set to English.",
    },
    ar: {
      navDrops: "الهدايا",
      navAssets: "الأصول",
      navExplore: "استكشاف",
      navLibrary: "المكتبة",
      navTrending: "الرائج",
      navVault: "الخزنة",
      navInstall: "تثبيت",
      navAdmin: "الإدارة",
      navCreator: "المطور",
      navSettings: "الإعدادات",
      libraryEyebrow: "مكتبة ألعابي",
      librarySub: "ابحث وصفِّ حسب المتجر، واربط Steam عبر OpenID، أو أضف ألعاب Epic يدوياً.",
      getApkBtn: "تحميل تطبيق أندرويد",
      refreshBtn: "تحديث",
      installPcBtn: "تثبيت على الحاسوب",
      downloadApkBtn: "تحميل APK",
      freeGiftsEyebrow: "الهدايا المجانية",
      platformPc: "الحاسوب",
      platformMobile: "الهاتف",
      platformConsole: "الكونسول",
      allPlatforms: "كل المنصات",
      allGifts: "كل الهدايا",
      freeGamesChip: "ألعاب مجانية",
      giveawaysChip: "هدايا ومفاتيح",
      limitedOnlyBtn: "محدودة الوقت فقط",
      limitedOnlyDesc: "إخفاء الألعاب المجانية دائماً من قائمة الهدايا",
      hideClaimedBtn: "إخفاء ما تم استلامه",
      hideClaimedDesc: "عرض الهدايا غير المستلمة فقط",
      clearBtn: "مسح",
      searchBtn: "بحث",
      allStores: "كل المتاجر",
      dropSearchPlaceholder: "ابحث عن الألعاب المجانية أو المتاجر أو المفاتيح…",
      dealSearchPlaceholder: "ابحث في عروض الحاسوب…",
      sortValue: "الترتيب: الأعلى قيمة",
      sortEnding: "الترتيب: تنتهي قريباً",
      sortPopular: "الترتيب: الأكثر شعبية",
      exportJsonBtn: "تصدير JSON",
      exportMdBtn: "تصدير Markdown",
      clearVaultBtn: "مسح الخزنة المحلية",
      settingsLangEyebrow: "اللغة",
      settingsLangTitle: "اللغة واتجاه العرض",
      settingsLangSub: "اختر لغتك. اللغة العربية تقوم بتحويل التطبيق تلقائياً من اليمين إلى اليسار.",
      settingsCurrencyEyebrow: "المنطقة",
      settingsCurrencyTitle: "العملة",
      settingsCurrencySub: "تحويل أسعار الألعاب وقيم الهدايا تلقائياً.",
      settingsThemeEyebrow: "المظهر",
      settingsThemeTitle: "لون الثيم",
      settingsThemeSub: "مطابق لتصميم تطبيق omegame على أندرويد.",
      settingsDropsEyebrow: "القائمة",
      settingsDropsTitle: "تفضيلات قائمة الهدايا",
      settingsDataEyebrow: "البيانات",
      settingsDataTitle: "تصدير الخزنة والخصوصية",
      settingsPrivacyBody: "بدون إعلانات وبدون تتبع وبدون مفاتيح API داخل الموقع. تُجلب العروض والأصول عبر الخادم مع احترام قواعد النسب لكل مصدر.",
      tabs: {
        drops: ["هدايا omegame المجانية", "ألعاب مجانية وهدايا عبر Epic و Steam و GOG و itch.io"],
        assets: ["أصول التطوير المجانية", "عروض Fab و Unity وأصول CC0 المجانية دائماً"],
        explore: ["استكشاف العروض", "قارن أسعار الألعاب عبر المتاجر من الأرخص أولاً"],
        library: ["مكتبتي", "ابحث وصفِّ حسب المتجر واربط Steam وأضف ألعاب Epic يدوياً"],
        trending: ["العروض الرائجة", "أفضل العروض تقييماً حسب Steam و Metacritic"],
        vault: ["خزنتي", "الهدايا المستلمة والعروض المحفوظة محلياً"],
        install: ["تثبيت omegame", "حمّل تطبيق أندرويد APK من GitHub Releases أو ثبّت نسخة الحاسوب"],
        admin: ["لوحة الإدارة", "إرسال إشعارات FCM (للمعرّف 0 أو 1 فقط عبر الخادم)"],
        creator: ["لوحة المطور", "نشر تحديثات APK وعروض Fab و Unity (للمعرّف 0 فقط)"],
        settings: ["الإعدادات", "اللغة والعملة والمظهر وتفضيلات الهدايا"],
      },
      viewOnly: "عرض فقط",
      claimBtn: "استلام",
      markBtn: "تم",
      ownedBtn: "مملوكة",
      shareBtn: "مشاركة",
      openDealBtn: "احصل",
      saveBtn: "حفظ",
      savedBtn: "محفوظ",
      freeGamesLabel: "ألعاب مجانية",
      giveawaysLabel: "هدايا",
      langToast: "تم تغيير اللغة إلى العربية.",
    },
  };

  const FIREBASE_CFG_KEY = "omegame_firebase_web_cfg_v1";

  function defaultState() {
    return {
      accent: "mint",
      currency: "USD",
      language: "en",
      claimedDrops: [],
      wishlist: [],
      library: [],
      steamLink: null,
      hideClaimed: false,
      limitedOnly: false,
      dropSort: "value",
    };
  }

  function loadState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return defaultState();
      const p = JSON.parse(raw);
      return {
        accent: ALLOWED_THEMES.includes(p.accent) ? p.accent : "mint",
        currency: RATES[p.currency] ? p.currency : "USD",
        language: p.language === "ar" ? "ar" : "en",
        claimedDrops: Array.isArray(p.claimedDrops) ? p.claimedDrops : [],
        wishlist: Array.isArray(p.wishlist) ? p.wishlist : [],
        library: Array.isArray(p.library) ? p.library : [],
        steamLink: p.steamLink && typeof p.steamLink === "object" ? p.steamLink : null,
        hideClaimed: Boolean(p.hideClaimed),
        limitedOnly: Boolean(p.limitedOnly),
        dropSort: ["value", "ending", "popular"].includes(p.dropSort) ? p.dropSort : "value",
      };
    } catch (_) {
      return defaultState();
    }
  }

  let state = loadState();
  let currentTab = "drops";
  let allDrops = [];
  let exploreDeals = [];
  let trendingDeals = [];
  let assetsData = { limitedTime: [], alwaysFree: [] };
  let assetCc0Filter = "all";
  let dropFilter = { platform: "all", type: "all", store: "", search: "" };
  let dealFilter = { storeId: "", sortBy: "Deal Rating", search: "" };
  let libraryFilter = { store: "all", search: "" };
  let firebaseUser = null;
  let firebaseAuthInstance = null;
  let currentWebRole = "user";
  let currentAccountNumber = null;
  let isRoleVerified = false;
  let deferredInstallPrompt = null;
  let toastTimer = null;
  let assetCountdownTimer = null;

  function t(key) {
    const pack = I18N[state.language] || I18N.en;
    return pack[key] !== undefined ? pack[key] : I18N.en[key];
  }

  function saveState() {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch (_) {
      // Ignore storage quota errors in private mode.
    }
  }

  function safeHttpsUrl(raw, fallback) {
    try {
      const u = new URL(String(raw || ""));
      return u.protocol === "https:" ? u.href : fallback;
    } catch (_) {
      return fallback;
    }
  }

  function formatPrice(usd) {
    const num = Number(usd) || 0;
    if (num <= 0.009) return "FREE";
    const info = RATES[state.currency] || RATES.USD;
    const val = num * info.rate;
    return `${info.symbol}${info.decimals === 0 ? Math.round(val) : val.toFixed(info.decimals)}`;
  }

  function parseWorthUsd(raw) {
    const clean = String(raw || "").replace(/[^0-9.]/g, "");
    const n = parseFloat(clean);
    return Number.isFinite(n) && n > 0 ? n : 0;
  }

  function platformGroupsFor(platformsRaw) {
    const str = String(platformsRaw || "");
    const groups = [];
    if (PC_PATTERNS.some((rx) => rx.test(str))) groups.push("pc");
    if (MOBILE_PATTERNS.some((rx) => rx.test(str))) groups.push("mobile");
    if (CONSOLE_PATTERNS.some((rx) => rx.test(str))) groups.push("console");
    if (groups.length === 0) groups.push("pc");
    return groups;
  }

  function formatExpiry(endDateRaw) {
    const raw = String(endDateRaw || "");
    if (/always free/i.test(raw)) return { label: "Always Free", urgent: false };
    if (!raw || raw === "N/A" || /limited time/i.test(raw)) return { label: "Limited Time", urgent: false };
    const ts = Date.parse(raw.replace(" ", "T") + "Z");
    if (Number.isNaN(ts)) return { label: "Active Drop", urgent: false };
    const diff = ts - Date.now();
    if (diff <= 0) return { label: "Ending Soon", urgent: true };
    const hrs = Math.floor(diff / 3600000);
    const days = Math.floor(hrs / 24);
    if (days >= 2) return { label: `${days}d left`, urgent: false };
    if (hrs >= 24) return { label: `${days}d ${hrs % 24}h left`, urgent: true };
    if (hrs >= 1) return { label: `${hrs}h left`, urgent: true };
    return { label: "<1h left", urgent: true };
  }

  function showToast(msg) {
    const el = document.getElementById("toast");
    el.textContent = msg;
    el.hidden = false;
    window.clearTimeout(toastTimer);
    toastTimer = window.setTimeout(() => { el.hidden = true; }, 2600);
  }

  function applyTheme(theme) {
    const chosen = ALLOWED_THEMES.includes(theme) ? theme : "mint";
    document.body.dataset.accent = chosen;
    state.accent = chosen;
    saveState();
    document.querySelectorAll(".swatch").forEach((s) => {
      s.classList.toggle("is-active", s.dataset.theme === chosen);
    });
  }

  function updateTopbarMeta(tabId) {
    const tabs = (I18N[state.language] || I18N.en).tabs;
    const meta = tabs[tabId] || tabs.drops;
    document.getElementById("topbar-title").textContent = meta[0];
    document.getElementById("topbar-subtitle").textContent = meta[1];
  }

  function applyLanguage(lang, showNotification) {
    const chosen = lang === "ar" ? "ar" : "en";
    state.language = chosen;
    saveState();
    document.documentElement.lang = chosen;
    document.documentElement.dir = chosen === "ar" ? "rtl" : "ltr";

    document.querySelectorAll("[data-i18n]").forEach((el) => {
      const val = t(el.dataset.i18n);
      if (typeof val === "string") el.textContent = val;
    });
    document.querySelectorAll("[data-i18n-placeholder]").forEach((el) => {
      const val = t(el.dataset.i18nPlaceholder);
      if (typeof val === "string") el.placeholder = val;
    });
    document.querySelectorAll(".lang-btn").forEach((btn) => {
      btn.classList.toggle("is-active", btn.dataset.lang === chosen);
    });
    updateTopbarMeta(currentTab);
    renderDrops();
    renderExplore();
    renderTrending();
    renderVault();
    if (showNotification) showToast(t("langToast"));
  }

  function syncSettingsControls() {
    document.getElementById("currency-select").value = state.currency;
    const sCur = document.getElementById("settings-currency-select");
    if (sCur) sCur.value = state.currency;
    const sLim = document.getElementById("settings-toggle-limited");
    if (sLim) sLim.checked = state.limitedOnly;
    const sHide = document.getElementById("settings-toggle-hide-claimed");
    if (sHide) sHide.checked = state.hideClaimed;
  }

  function canAccessAdmin() {
    return Boolean(firebaseUser && isRoleVerified && (currentWebRole === "admin" || currentWebRole === "creator"));
  }

  function canAccessCreator() {
    return Boolean(firebaseUser && isRoleVerified && currentWebRole === "creator");
  }

  function switchTab(tabId) {
    if (tabId === "admin" && !canAccessAdmin()) {
      showToast("Admin access required.");
      tabId = "settings";
    } else if (tabId === "creator" && !canAccessCreator()) {
      showToast("Creator access required.");
      tabId = "settings";
    }
    currentTab = tabId;
    document.querySelectorAll(".tab-view").forEach((v) => {
      v.classList.toggle("is-active", v.dataset.view === tabId);
    });
    document.querySelectorAll(".nav-btn").forEach((b) => {
      const active = b.dataset.tab === tabId;
      b.classList.toggle("is-active", active);
      if (active) b.setAttribute("aria-current", "page");
      else b.removeAttribute("aria-current");
    });
    updateTopbarMeta(tabId);
    window.scrollTo({ top: 0, behavior: "instant" });
    if (tabId === "assets") renderAssets();
    if (tabId === "library") renderLibrary();
    if (tabId === "vault") renderVault();
    if (tabId === "admin" && canAccessAdmin()) loadAdminBroadcasts();
    if (tabId === "settings") syncSettingsControls();
  }

  function claimedIdSet() {
    return new Set(state.claimedDrops.map((c) => c.id));
  }

  function isWishlisted(gameId) {
    return state.wishlist.some((w) => w.gameId === gameId);
  }

  function updateNavCount() {
    document.getElementById("vault-nav-count").textContent = String(state.claimedDrops.length + state.wishlist.length);
    const libCount = document.getElementById("library-nav-count");
    if (libCount) libCount.textContent = String(state.library.length);
  }

  function toggleClaimDrop(item) {
    const idx = state.claimedDrops.findIndex((c) => c.id === item.id);
    if (idx >= 0) {
      state.claimedDrops.splice(idx, 1);
      showToast(`Removed ${item.title} from Vault.`);
    } else {
      state.claimedDrops.unshift({
        id: item.id,
        title: item.title,
        worthUsd: item.worthUsd,
        platforms: item.platforms,
        sourceName: item.sourceName,
        url: item.url,
      });
      showToast(`Marked ${item.title} as owned.`);
    }
    saveState();
    updateNavCount();
    renderDrops();
    renderVault();
  }

  function toggleWishlistDeal(deal) {
    const idx = state.wishlist.findIndex((w) => w.gameId === deal.gameId);
    if (idx >= 0) {
      state.wishlist.splice(idx, 1);
      showToast(`Removed ${deal.title} from wishlist.`);
    } else {
      state.wishlist.unshift(deal);
      showToast(`Saved ${deal.title} to Vault.`);
    }
    saveState();
    updateNavCount();
    renderExplore();
    renderTrending();
    renderVault();
  }

  function shareDrop(item) {
    const text = `[${item.dropCategory === "free_game" ? "FREE GAME" : "GIVEAWAY"}] ${item.title} (${item.worthUsd > 0 ? `${formatPrice(item.worthUsd)} -> FREE` : "FREE"})\nPlatform: ${item.platforms}\nSource: ${item.sourceName}\n${item.url}`;
    if (navigator.share) {
      navigator.share({ title: item.title, text }).catch(() => {});
      return;
    }
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(() => showToast("Drop link copied to clipboard!")).catch(() => showToast("Copy failed."));
      return;
    }
    showToast("Ready to share.");
  }

  function makeMedia(imageUrl, altText, badgesLeft, badgeRight) {
    const media = document.createElement("div");
    media.className = "card-media";
    if (imageUrl && imageUrl.startsWith("https://")) {
      const img = document.createElement("img");
      img.src = imageUrl;
      img.alt = altText;
      img.loading = "lazy";
      media.appendChild(img);
    } else {
      const fb = document.createElement("div");
      fb.className = "media-fallback";
      fb.textContent = "omegame";
      media.appendChild(fb);
    }
    const bar = document.createElement("div");
    bar.className = "media-badges";
    const leftGroup = document.createElement("div");
    leftGroup.className = "pill-group";
    badgesLeft.forEach((b) => {
      const s = document.createElement("span");
      s.className = `pill ${b.cls || ""}`;
      s.textContent = b.text;
      leftGroup.appendChild(s);
    });
    bar.appendChild(leftGroup);
    if (badgeRight) {
      const r = document.createElement("span");
      r.className = `pill ${badgeRight.cls || ""}`;
      r.textContent = badgeRight.text;
      bar.appendChild(r);
    }
    media.appendChild(bar);
    return media;
  }

  function renderDrops() {
    const claimed = claimedIdSet();
    const activeUnclaimed = allDrops.filter((d) => !claimed.has(d.id));
    const freeGameCount = activeUnclaimed.filter((d) => d.dropCategory === "free_game").length;
    const giveawayCount = activeUnclaimed.filter((d) => d.dropCategory === "giveaway").length;
    const totalUsd = activeUnclaimed.reduce((s, d) => s + (d.worthUsd || 0), 0);

    document.getElementById("gifts-summary-counts").textContent = `${freeGameCount} ${t("freeGamesLabel")} • ${giveawayCount} ${t("giveawaysLabel")}`;
    document.getElementById("gifts-total-value").textContent = totalUsd > 0 ? formatPrice(totalUsd) : `${activeUnclaimed.length} FREE`;
    document.getElementById("tile-pc-count").textContent = String(activeUnclaimed.filter((d) => platformGroupsFor(d.platforms).includes("pc")).length);
    document.getElementById("tile-mobile-count").textContent = String(activeUnclaimed.filter((d) => platformGroupsFor(d.platforms).includes("mobile")).length);
    document.getElementById("tile-console-count").textContent = String(activeUnclaimed.filter((d) => platformGroupsFor(d.platforms).includes("console")).length);

    document.querySelectorAll(".platform-tile").forEach((tEl) => {
      tEl.classList.toggle("is-selected", dropFilter.platform === tEl.dataset.platformTile);
    });
    document.getElementById("pc-store-row").hidden = !(dropFilter.platform === "all" || dropFilter.platform === "pc");
    document.getElementById("toggle-limited-btn").classList.toggle("is-selected", state.limitedOnly);
    document.getElementById("toggle-hide-claimed-btn").classList.toggle("is-selected", state.hideClaimed);
    document.getElementById("toggle-hide-claimed-btn").textContent = state.claimedDrops.length > 0 ? `${t("hideClaimedBtn")} (${state.claimedDrops.length})` : t("hideClaimedBtn");
    document.getElementById("drop-sort-select").value = state.dropSort;
    syncSettingsControls();

    const q = dropFilter.search.trim().toLowerCase();
    const filtered = allDrops.filter((item) => {
      const groups = platformGroupsFor(item.platforms);
      const pLower = item.platforms.toLowerCase();
      if (dropFilter.platform !== "all" && !groups.includes(dropFilter.platform)) return false;
      if (dropFilter.type !== "all" && item.dropCategory !== dropFilter.type) return false;
      if (dropFilter.store && !pLower.includes(dropFilter.store)) return false;
      if (state.limitedOnly && /always free/i.test(item.endDate)) return false;
      if (state.hideClaimed && claimed.has(item.id)) return false;
      if (q && !(item.title + " " + item.platforms + " " + item.sourceName + " " + item.description).toLowerCase().includes(q)) return false;
      return true;
    });

    filtered.sort((a, b) => {
      if (state.dropSort === "ending") {
        const ta = Date.parse((a.endDate || "").replace(" ", "T") + "Z") || (/always free/i.test(a.endDate) ? 9e15 : 8e15);
        const tb = Date.parse((b.endDate || "").replace(" ", "T") + "Z") || (/always free/i.test(b.endDate) ? 9e15 : 8e15);
        return ta - tb;
      }
      if (state.dropSort === "popular") return (b.users || 0) - (a.users || 0);
      if (b.worthUsd !== a.worthUsd) return b.worthUsd - a.worthUsd;
      return (b.dropCategory === "free_game" ? 1 : 0) - (a.dropCategory === "free_game" ? 1 : 0);
    });

    const container = document.getElementById("drops-sections");
    container.textContent = "";

    const groupsToShow = dropFilter.platform === "all" ? ["pc", "mobile", "console"] : [dropFilter.platform];
    const titles = { pc: "PC Gifts", mobile: "Mobile Gifts", console: "Console Gifts" };
    let renderedAny = false;

    groupsToShow.forEach((groupKey) => {
      const items = filtered.filter((it) => platformGroupsFor(it.platforms).includes(groupKey));
      if (items.length === 0) return;
      renderedAny = true;

      const header = document.createElement("div");
      header.className = "section-header";
      const h = document.createElement("h3");
      h.className = "section-header-title";
      h.textContent = titles[groupKey];
      const count = document.createElement("span");
      count.className = "section-count";
      count.textContent = String(items.length);
      h.appendChild(count);
      header.appendChild(h);

      if (dropFilter.platform === "all") {
        const onlyBtn = document.createElement("button");
        onlyBtn.type = "button";
        onlyBtn.className = "btn btn-ghost btn-small";
        onlyBtn.textContent = t("viewOnly");
        onlyBtn.addEventListener("click", () => {
          dropFilter.platform = groupKey;
          syncFilterChips();
          renderDrops();
        });
        header.appendChild(onlyBtn);
      }
      container.appendChild(header);

      const grid = document.createElement("div");
      grid.className = "cards-grid";
      items.forEach((item) => {
        const isClaimed = claimed.has(item.id);
        const expiry = formatExpiry(item.endDate);
        const card = document.createElement("article");
        card.className = `drop-card${isClaimed ? " is-claimed" : ""}`;

        card.appendChild(
          makeMedia(
            item.thumbnail,
            item.title,
            [
              isClaimed
                ? { text: "CLAIMED", cls: "pill-free" }
                : item.dropCategory === "free_game"
                  ? { text: "FREE GAME", cls: "pill-free" }
                  : { text: "GIVEAWAY", cls: "pill-giveaway" },
              { text: groupKey.toUpperCase(), cls: "pill-platform" },
            ],
            { text: expiry.label, cls: expiry.urgent ? "pill-urgent" : "" },
          ),
        );

        const body = document.createElement("div");
        body.className = "card-body";

        const meta = document.createElement("div");
        meta.className = "card-meta-row";
        const metaText = document.createElement("span");
        metaText.className = "card-meta-text";
        metaText.textContent = `${item.sourceName} • ${item.platforms.split(",")[0].trim()}`;
        meta.appendChild(metaText);
        if (item.worthUsd > 0) {
          const pw = document.createElement("div");
          pw.className = "price-wrap";
          const s1 = document.createElement("span");
          s1.className = "price-strike";
          s1.textContent = formatPrice(item.worthUsd);
          const s2 = document.createElement("span");
          s2.className = "price-now";
          s2.textContent = "FREE";
          pw.appendChild(s1);
          pw.appendChild(s2);
          meta.appendChild(pw);
        }
        body.appendChild(meta);

        const title = document.createElement("h4");
        title.className = "card-title";
        title.textContent = item.title;
        body.appendChild(title);

        const desc = document.createElement("p");
        desc.className = "card-desc";
        desc.textContent = item.description || "Claim directly from the official store page.";
        body.appendChild(desc);

        const actions = document.createElement("div");
        actions.className = "card-actions";
        const claim = document.createElement("a");
        claim.className = "btn btn-primary btn-small";
        claim.href = safeHttpsUrl(item.url, "https://store.epicgames.com/en-US/free-games");
        claim.target = "_blank";
        claim.rel = "noopener noreferrer";
        claim.textContent = t("claimBtn");
        const mark = document.createElement("button");
        mark.type = "button";
        mark.className = "btn btn-secondary btn-small";
        mark.textContent = isClaimed ? t("ownedBtn") : t("markBtn");
        mark.addEventListener("click", () => toggleClaimDrop(item));
        const share = document.createElement("button");
        share.type = "button";
        share.className = "btn btn-ghost btn-small";
        share.textContent = t("shareBtn");
        share.addEventListener("click", () => shareDrop(item));
        actions.appendChild(claim);
        actions.appendChild(mark);
        actions.appendChild(share);
        body.appendChild(actions);

        card.appendChild(body);
        grid.appendChild(card);
      });
      container.appendChild(grid);
    });

    if (!renderedAny) {
      const empty = document.createElement("div");
      empty.className = "empty-box";
      empty.textContent = "No matching gifts for these filters. Clear search or switch platform filters.";
      container.appendChild(empty);
    }
  }

  function buildDealCard(deal) {
    const saved = isWishlisted(deal.gameId);
    const offers = Array.isArray(deal.offers) && deal.offers.length > 0
      ? deal.offers
      : [{
          dealId: deal.dealId,
          storeName: deal.storeName,
          salePrice: deal.salePrice,
          normalPrice: deal.normalPrice,
          savingsPct: deal.savingsPct,
          getUrl: deal.dealUrl,
        }];
    const best = offers[0];
    const card = document.createElement("article");
    card.className = "merged-deal-card";

    card.appendChild(
      makeMedia(
        deal.thumb,
        deal.title,
        [{ text: best.savingsPct > 0 ? `-${Math.round(best.savingsPct)}%` : "DEAL", cls: best.salePrice <= 0.01 ? "pill-free" : "pill-platform" }],
        deal.metacritic > 0 ? { text: `MC ${deal.metacritic}` } : null,
      ),
    );

    const body = document.createElement("div");
    body.className = "card-body";

    const title = document.createElement("h4");
    title.className = "card-title";
    title.textContent = deal.title;
    body.appendChild(title);

    const meta = document.createElement("div");
    meta.className = "card-meta-row";
    const lowPill = document.createElement("span");
    lowPill.className = "lowest-pill";
    const lowestVal = Number.isFinite(deal.lowestPrice) ? deal.lowestPrice : best.salePrice;
    lowPill.textContent = `Lowest: ${formatPrice(lowestVal)}`;
    meta.appendChild(lowPill);
    if (offers.length > 1) {
      const cnt = document.createElement("span");
      cnt.className = "card-meta-text";
      cnt.textContent = `${offers.length} stores`;
      meta.appendChild(cnt);
    }
    body.appendChild(meta);

    // Store offers sorted cheapest first; exact redirect URL on every "Get" button
    const offerList = document.createElement("div");
    offerList.className = "offer-list";
    offers.slice(0, 4).forEach((offer, idx) => {
      const row = document.createElement("div");
      row.className = `offer-row${idx === 0 ? " is-cheapest" : ""}`;

      const storeEl = document.createElement("span");
      storeEl.className = "offer-store";
      storeEl.textContent = offer.storeName || "Store";

      const right = document.createElement("div");
      right.className = "offer-right";

      if (offer.savingsPct > 0 || offer.salePrice <= 0.009) {
        const disc = document.createElement("span");
        disc.className = "offer-discount";
        disc.textContent = offer.salePrice <= 0.009 ? "FREE" : `-${Math.round(offer.savingsPct)}%`;
        right.appendChild(disc);
      }

      const priceCol = document.createElement("div");
      priceCol.className = "offer-price-col";
      const saleEl = document.createElement("span");
      saleEl.className = "price-now";
      saleEl.textContent = formatPrice(offer.salePrice);
      priceCol.appendChild(saleEl);
      if (offer.normalPrice > offer.salePrice + 0.05) {
        const oldEl = document.createElement("span");
        oldEl.className = "price-strike";
        oldEl.textContent = formatPrice(offer.normalPrice);
        priceCol.appendChild(oldEl);
      }
      right.appendChild(priceCol);

      const getBtn = document.createElement("a");
      getBtn.className = "btn btn-primary btn-small";
      getBtn.href = safeHttpsUrl(offer.getUrl, "https://store.steampowered.com/");
      getBtn.target = "_blank";
      getBtn.rel = "noopener noreferrer";
      getBtn.textContent = t("openDealBtn");
      right.appendChild(getBtn);

      row.appendChild(storeEl);
      row.appendChild(right);
      offerList.appendChild(row);
    });
    body.appendChild(offerList);

    const actions = document.createElement("div");
    actions.className = "card-actions";
    const save = document.createElement("button");
    save.type = "button";
    save.className = "btn btn-secondary btn-small btn-block";
    save.textContent = saved ? t("savedBtn") : t("saveBtn");
    save.addEventListener("click", () => toggleWishlistDeal(deal));
    actions.appendChild(save);
    body.appendChild(actions);

    card.appendChild(body);
    return card;
  }

  function renderExplore() {
    const grid = document.getElementById("explore-grid");
    grid.textContent = "";
    if (exploreDeals.length === 0) {
      const e = document.createElement("div");
      e.className = "empty-box";
      e.textContent = "No deals found. Try another search or store filter.";
      grid.appendChild(e);
      return;
    }
    exploreDeals.forEach((d) => grid.appendChild(buildDealCard(d)));
  }

  function renderTrending() {
    const grid = document.getElementById("trending-grid");
    grid.textContent = "";
    document.getElementById("trending-count-badge").textContent = `${trendingDeals.length} deals`;
    trendingDeals.forEach((d) => grid.appendChild(buildDealCard(d)));
  }

  function renderVault() {
    const totalSaved = state.claimedDrops.reduce((s, c) => s + (c.worthUsd || 0), 0);
    document.getElementById("vault-saved-total").textContent = `${formatPrice(totalSaved)} saved`;
    document.getElementById("vault-claimed-count").textContent = String(state.claimedDrops.length);
    document.getElementById("vault-wishlist-count").textContent = String(state.wishlist.length);

    const cGrid = document.getElementById("vault-claimed-grid");
    cGrid.textContent = "";
    if (state.claimedDrops.length === 0) {
      const e = document.createElement("div");
      e.className = "empty-box";
      e.textContent = "No claimed freebies yet. Tap Mark on any gift in Drops.";
      cGrid.appendChild(e);
    } else {
      state.claimedDrops.forEach((c) => {
        const card = document.createElement("article");
        card.className = "drop-card is-claimed";
        const body = document.createElement("div");
        body.className = "card-body";
        const title = document.createElement("h4");
        title.className = "card-title";
        title.textContent = c.title;
        const meta = document.createElement("p");
        meta.className = "card-desc";
        meta.textContent = `${c.platforms} • ${c.worthUsd > 0 ? formatPrice(c.worthUsd) : "FREE"}`;
        const actions = document.createElement("div");
        actions.className = "card-actions";
        const open = document.createElement("a");
        open.className = "btn btn-secondary btn-small";
        open.href = safeHttpsUrl(c.url, "https://store.epicgames.com/en-US/free-games");
        open.target = "_blank";
        open.rel = "noopener noreferrer";
        open.textContent = "Open";
        const rem = document.createElement("button");
        rem.type = "button";
        rem.className = "btn btn-ghost btn-small";
        rem.textContent = "Remove";
        rem.addEventListener("click", () => {
          state.claimedDrops = state.claimedDrops.filter((x) => x.id !== c.id);
          saveState();
          updateNavCount();
          renderVault();
          renderDrops();
        });
        actions.appendChild(open);
        actions.appendChild(rem);
        body.appendChild(title);
        body.appendChild(meta);
        body.appendChild(actions);
        card.appendChild(body);
        cGrid.appendChild(card);
      });
    }

    const wGrid = document.getElementById("vault-wishlist-grid");
    wGrid.textContent = "";
    if (state.wishlist.length === 0) {
      const e = document.createElement("div");
      e.className = "empty-box";
      e.textContent = "No saved deals yet. Tap Save on any deal in Explore or Trending.";
      wGrid.appendChild(e);
    } else {
      state.wishlist.forEach((d) => wGrid.appendChild(buildDealCard(d)));
    }
  }

  function downloadFile(filename, content, mime) {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    URL.revokeObjectURL(url);
  }

  function syncFilterChips() {
    document.querySelectorAll("[data-drop-platform]").forEach((b) => {
      b.classList.toggle("is-selected", b.dataset.dropPlatform === dropFilter.platform);
    });
    document.querySelectorAll("[data-drop-type]").forEach((b) => {
      b.classList.toggle("is-selected", b.dataset.dropType === dropFilter.type);
    });
    document.querySelectorAll("[data-drop-store]").forEach((b) => {
      b.classList.toggle("is-selected", b.dataset.dropStore === dropFilter.store);
    });
  }

  async function fetchJsonSafe(url) {
    const res = await fetch(url);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return res.json();
  }

  async function loadAllDrops() {
    const activeSources = [];
    const collected = [];

    try {
      const res = await fetchJsonSafe("/.netlify/functions/catalog?source=free-games");
      const rows = Array.isArray(res?.items) ? res.items : [];
      if (rows.length > 0) {
        activeSources.push(res.cached ? "server cache" : "live server");
        rows.forEach((g) => {
          collected.push({
            id: String(g.id || `free_${Math.random().toString(36).slice(2, 8)}`),
            title: String(g.title || "Free Game"),
            worthUsd: parseWorthUsd(g.worth),
            worthLabel: g.worth ? String(g.worth) : "FREE",
            thumbnail: String(g.thumbnail || ""),
            description: String(g.description || ""),
            url: String(g.url || "https://store.epicgames.com/en-US/free-games"),
            platforms: String(g.platforms || "PC"),
            endDate: String(g.endDate || "Limited Time"),
            users: 500,
            sourceName: String(g.sourceStore || "Store"),
            dropCategory: String(g.dropCategory || "free_game"),
          });
        });
      }
    } catch (_) {
      // Server proxy unreachable — fall back to official portals below
    }

    if (collected.length > 0) {
      const seen = new Set();
      allDrops = collected.filter((it) => {
        const key = it.title.toLowerCase().replace(/[^a-z0-9]/g, "");
        if (seen.has(key)) return false;
        seen.add(key);
        return true;
      });
      document.getElementById("drops-source-status").textContent = `Live from official store deals & itch.io RSS (${activeSources.join(", ")}).`;
    } else {
      allDrops = FALLBACK_DROPS;
      document.getElementById("drops-source-status").textContent = "Showing official store links (Epic Games, GOG, itch.io).";
    }
    renderDrops();
  }

  async function loadDeals(isInitialTrending) {
    const proxyParams = new URLSearchParams({ source: "deals", sortBy: dealFilter.sortBy });
    if (dealFilter.search.trim()) proxyParams.set("q", dealFilter.search.trim());
    if (dealFilter.storeId) proxyParams.set("storeId", dealFilter.storeId);

    const statusEl = document.getElementById("explore-status");
    statusEl.textContent = "Loading live deals from server cache…";

    let mapped = [];
    let sourceLabel = "server cache";
    try {
      const proxyData = await fetchJsonSafe(`/.netlify/functions/catalog?${proxyParams.toString()}`);
      if (Array.isArray(proxyData?.items)) {
        mapped = proxyData.items.map((d) => ({
          gameId: String(d.id || d.dealId),
          dealId: String(d.dealId || d.id),
          title: String(d.title || "Game Deal"),
          storeName: String(d.sourceStore || d.storeName || STORE_NAMES[String(d.storeId)] || "PC Store"),
          salePrice: Number(d.salePrice) || 0,
          normalPrice: Number(d.normalPrice) || 0,
          savingsPct: Number(d.savingsPct) || 0,
          lowestPrice: Number.isFinite(Number(d.lowestPrice)) ? Number(d.lowestPrice) : Number(d.salePrice) || 0,
          dealRating: Number(d.dealRating) || 0,
          metacritic: Number(d.metacriticScore) || 0,
          steamRating: Number(d.steamRatingPct) || 0,
          thumb: String(d.thumb || ""),
          dealUrl: String(d.url || "https://store.steampowered.com/"),
          offers: Array.isArray(d.offers) ? d.offers : [],
        })).filter((d) => !(d.salePrice <= 0.009 && d.normalPrice <= 0.009));
        sourceLabel = proxyData.cached ? "server cache" : "live server";
      }
    } catch (_) {
      statusEl.textContent = "Deals server is temporarily unreachable. Press Refresh to retry.";
      exploreDeals = [];
      renderExplore();
      return;
    }

    exploreDeals = mapped;
    statusEl.textContent = `Showing ${mapped.length} games (cheapest store first) via ${sourceLabel}.`;
    if (isInitialTrending || (!dealFilter.search.trim() && !dealFilter.storeId)) {
      trendingDeals = [...mapped].sort((a, b) => (b.steamRating * 0.6 + b.dealRating * 4 + b.metacritic * 0.3) - (a.steamRating * 0.6 + a.dealRating * 4 + a.metacritic * 0.3));
      renderTrending();
    }
    renderExplore();
  }

  // ================= ASSETS TAB =================
  function formatAssetCountdown(endsAtMs) {
    if (!endsAtMs || endsAtMs <= 0) return { text: "Limited Time", urgent: false };
    const diff = endsAtMs - Date.now();
    if (diff <= 0) return { text: "Expired", urgent: true };
    const totalSec = Math.floor(diff / 1000);
    const days = Math.floor(totalSec / 86400);
    const hours = Math.floor((totalSec % 86400) / 3600);
    const mins = Math.floor((totalSec % 3600) / 60);
    const secs = totalSec % 60;
    const urgent = diff < 48 * 3600 * 1000;
    if (days > 0) return { text: `${days}d ${hours}h ${mins}m left`, urgent };
    if (hours > 0) return { text: `${hours}h ${mins}m ${secs}s left`, urgent };
    return { text: `${mins}m ${secs}s left`, urgent: true };
  }

  function renderLimitedAssetGrid(containerId, items, providerName, emptyUrl, buttonLabel) {
    const grid = document.getElementById(containerId);
    if (!grid) return;
    grid.textContent = "";
    const active = items.filter((it) => !it.endsAtEpochMs || it.endsAtEpochMs > Date.now());
    if (active.length === 0) {
      const empty = document.createElement("div");
      empty.className = "empty-box";
      const msg = document.createElement("p");
      msg.style.margin = "0 0 10px";
      msg.textContent = `No active ${providerName} offer posted yet. New batches are added manually to respect store terms.`;
      const link = document.createElement("a");
      link.className = "btn btn-secondary btn-small";
      link.href = emptyUrl;
      link.target = "_blank";
      link.rel = "noopener noreferrer";
      link.textContent = `Open ${providerName}`;
      empty.appendChild(msg);
      empty.appendChild(link);
      grid.appendChild(empty);
      return;
    }

    active.forEach((offer) => {
      const card = document.createElement("article");
      card.className = "drop-card";
      const cd = formatAssetCountdown(offer.endsAtEpochMs);
      card.appendChild(
        makeMedia(
          offer.imageUrl,
          offer.title,
          [{ text: offer.provider === "fab" ? "FAB FREE" : "UNITY FREE", cls: "pill-free" }],
          { text: cd.text, cls: cd.urgent ? "pill-urgent" : "" },
        ),
      );
      const body = document.createElement("div");
      body.className = "card-body";
      const title = document.createElement("h4");
      title.className = "card-title";
      title.textContent = offer.title;
      const desc = document.createElement("p");
      desc.className = "card-desc";
      desc.textContent = offer.description || `Claim directly on ${providerName}.`;
      const endRow = document.createElement("span");
      endRow.className = `countdown-badge${cd.urgent ? " is-urgent" : ""}`;
      endRow.dataset.endsAtMs = String(offer.endsAtEpochMs || 0);
      endRow.textContent = offer.endsAtEpochMs
        ? `Ends ${new Date(offer.endsAtEpochMs).toLocaleDateString()} • ${cd.text}`
        : cd.text;
      const actions = document.createElement("div");
      actions.className = "card-actions";
      const claim = document.createElement("a");
      claim.className = "btn btn-primary btn-small";
      claim.href = safeHttpsUrl(offer.claimUrl, emptyUrl);
      claim.target = "_blank";
      claim.rel = "noopener noreferrer";
      claim.textContent = buttonLabel;
      actions.appendChild(claim);
      body.appendChild(title);
      body.appendChild(desc);
      body.appendChild(endRow);
      body.appendChild(actions);
      card.appendChild(body);
      grid.appendChild(card);
    });
  }

  function renderCreatorActiveAssets() {
    const listEl = document.getElementById("creator-active-assets-list");
    if (!listEl) return;
    listEl.textContent = "";
    if (!canAccessCreator()) return;
    const active = (assetsData.limitedTime || []).filter((it) => !it.endsAtEpochMs || it.endsAtEpochMs > Date.now());
    if (active.length === 0) return;
    const heading = document.createElement("h4");
    heading.style.margin = "0 0 8px";
    heading.textContent = `Active Published Offers (${active.length})`;
    listEl.appendChild(heading);
    active.forEach((offer) => {
      const row = document.createElement("div");
      row.className = "search-result-row";
      const info = document.createElement("div");
      info.className = "search-result-info";
      const tEl = document.createElement("span");
      tEl.className = "search-result-title";
      tEl.textContent = offer.title;
      const mEl = document.createElement("span");
      mEl.className = "search-result-meta";
      mEl.textContent = `${String(offer.provider || "").toUpperCase()} • Ends ${offer.endsAtEpochMs ? new Date(offer.endsAtEpochMs).toLocaleDateString() : "TBD"}`;
      info.appendChild(tEl);
      info.appendChild(mEl);
      const delBtn = document.createElement("button");
      delBtn.type = "button";
      delBtn.className = "btn btn-ghost btn-small";
      delBtn.textContent = "Delete";
      delBtn.addEventListener("click", async () => {
        try {
          await postAuthorizedFunction("/.netlify/functions/creator-assets", {
            action: "delete",
            dropId: offer.id,
          });
          showToast("Removed asset offer.");
          loadAssets();
        } catch (err) {
          showToast(err.message || "Delete failed.");
        }
      });
      row.appendChild(info);
      row.appendChild(delBtn);
      listEl.appendChild(row);
    });
  }

  function renderAssets() {
    const limited = Array.isArray(assetsData.limitedTime) ? assetsData.limitedTime : [];
    const fabItems = limited.filter((it) => it.provider === "fab");
    const unityItems = limited.filter((it) => it.provider === "unity");
    renderLimitedAssetGrid("assets-fab-grid", fabItems, "Fab Limited-Time Free", "https://www.fab.com/limited-time-free", "Claim on Fab");
    renderLimitedAssetGrid("assets-unity-grid", unityItems, "Unity Publisher of the Week", "https://assetstore.unity.com/publisher-of-the-week", "Claim on Unity");

    const cc0Grid = document.getElementById("assets-cc0-grid");
    if (cc0Grid) {
      cc0Grid.textContent = "";
      const cc0 = (assetsData.alwaysFree || []).filter(
        (it) => assetCc0Filter === "all" || it.provider === assetCc0Filter
      );
      if (cc0.length === 0) {
        const empty = document.createElement("div");
        empty.className = "empty-box";
        empty.textContent = "No free CC0 assets loaded yet. Press Refresh Assets.";
        cc0Grid.appendChild(empty);
      } else {
        cc0.forEach((asset) => {
          const card = document.createElement("article");
          card.className = "drop-card";
          card.appendChild(
            makeMedia(
              asset.imageUrl,
              asset.title,
              [{ text: "CC0 1.0", cls: "pill-platform" }],
              null,
            ),
          );
          const body = document.createElement("div");
          body.className = "card-body";
          const meta = document.createElement("span");
          meta.className = "card-meta-text";
          meta.textContent = asset.attribution || asset.provider;
          const title = document.createElement("h4");
          title.className = "card-title";
          title.textContent = asset.title;
          const desc = document.createElement("p");
          desc.className = "card-desc";
          desc.textContent = asset.description || "Free CC0 asset.";
          const actions = document.createElement("div");
          actions.className = "card-actions";
          const open = document.createElement("a");
          open.className = "btn btn-primary btn-small";
          open.href = safeHttpsUrl(asset.claimUrl, "https://polyhaven.com/");
          open.target = "_blank";
          open.rel = "noopener noreferrer";
          open.textContent = "Get";
          actions.appendChild(open);
          body.appendChild(meta);
          body.appendChild(title);
          body.appendChild(desc);
          body.appendChild(actions);
          card.appendChild(body);
          cc0Grid.appendChild(card);
        });
      }
    }
    renderCreatorActiveAssets();
  }

  async function loadAssets() {
    try {
      const data = await fetchJsonSafe("/.netlify/functions/catalog?source=assets");
      assetsData = {
        limitedTime: Array.isArray(data?.limitedTime) ? data.limitedTime : [],
        alwaysFree: Array.isArray(data?.alwaysFree) ? data.alwaysFree : [],
      };
    } catch (_) {
      assetsData = { limitedTime: [], alwaysFree: assetsData.alwaysFree || [] };
    }
    renderAssets();
    if (!assetCountdownTimer) {
      assetCountdownTimer = window.setInterval(() => {
        if (currentTab !== "assets") return;
        let expiredAny = false;
        document.querySelectorAll(".countdown-badge[data-ends-at-ms]").forEach((el) => {
          const ms = Number(el.dataset.endsAtMs || 0);
          if (!ms) return;
          if (ms <= Date.now()) {
            expiredAny = true;
            return;
          }
          const cd = formatAssetCountdown(ms);
          el.textContent = `Ends ${new Date(ms).toLocaleDateString()} • ${cd.text}`;
          el.classList.toggle("is-urgent", cd.urgent);
        });
        if (expiredAny) renderAssets();
      }, 1000);
    }
  }

  // ================= LIBRARY TAB =================
  function renderSteamStatus() {
    const statusEl = document.getElementById("steam-link-status");
    const disBtn = document.getElementById("steam-disconnect-btn");
    if (!statusEl || !disBtn) return;
    if (state.steamLink && state.steamLink.steamId64) {
      const countText = state.steamLink.gameCount ? ` • ${state.steamLink.gameCount} owned games detected` : "";
      statusEl.textContent = `Verified SteamID64: ${state.steamLink.steamId64}${countText}`;
      disBtn.hidden = false;
    } else {
      statusEl.textContent = "Not linked yet.";
      disBtn.hidden = true;
    }
  }

  function renderLibrary() {
    renderSteamStatus();
    const totalUsd = state.library.reduce((sum, g) => sum + (Number(g.priceUsd) || 0), 0);
    const titleEl = document.getElementById("library-summary-title");
    const valEl = document.getElementById("library-total-value");
    if (titleEl) titleEl.textContent = `${state.library.length} game${state.library.length === 1 ? "" : "s"} in your library`;
    if (valEl) valEl.textContent = totalUsd > 0 ? `${formatPrice(totalUsd)} value` : "$0.00 value";

    const grid = document.getElementById("library-grid");
    if (!grid) return;
    grid.textContent = "";

    const q = libraryFilter.search.trim().toLowerCase();
    const filtered = state.library.filter((g) => {
      if (libraryFilter.store !== "all") {
        const gs = String(g.sourceStore || "Other");
        if (libraryFilter.store === "Other") {
          if (gs === "Steam" || gs === "Epic Games Store" || gs === "GOG") return false;
        } else if (gs !== libraryFilter.store) {
          return false;
        }
      }
      if (q && !(String(g.title || "") + " " + String(g.sourceStore || "")).toLowerCase().includes(q)) return false;
      return true;
    });

    if (filtered.length === 0) {
      const e = document.createElement("div");
      e.className = "empty-box";
      e.textContent = state.library.length === 0
        ? "Your library is empty. Sign in through Steam or search & add Epic/PC games above."
        : "No games match your current search or store filter.";
      grid.appendChild(e);
      return;
    }

    filtered.forEach((g) => {
      const card = document.createElement("article");
      card.className = "cover-card";

      const art = document.createElement("div");
      art.className = "cover-art";
      if (g.coverUrl && String(g.coverUrl).startsWith("https://")) {
        const img = document.createElement("img");
        img.src = g.coverUrl;
        img.alt = g.title;
        img.loading = "lazy";
        art.appendChild(img);
      } else {
        const fb = document.createElement("div");
        fb.className = "media-fallback";
        fb.textContent = g.title;
        fb.style.padding = "12px";
        fb.style.textAlign = "center";
        art.appendChild(fb);
      }
      const badgeBar = document.createElement("div");
      badgeBar.className = "media-badges";
      const storePill = document.createElement("span");
      storePill.className = "pill pill-platform";
      storePill.textContent = g.sourceStore || "Other";
      badgeBar.appendChild(storePill);
      art.appendChild(badgeBar);
      card.appendChild(art);

      const body = document.createElement("div");
      body.className = "cover-body";
      const title = document.createElement("h4");
      title.className = "card-title";
      title.textContent = g.title;
      const meta = document.createElement("span");
      meta.className = "card-meta-text";
      meta.textContent = g.priceUsd > 0 ? formatPrice(g.priceUsd) : "Added manually";
      const rem = document.createElement("button");
      rem.type = "button";
      rem.className = "btn btn-ghost btn-small";
      rem.style.marginTop = "auto";
      rem.textContent = "Remove";
      rem.addEventListener("click", () => {
        state.library = state.library.filter((x) => x.id !== g.id);
        saveState();
        updateNavCount();
        renderLibrary();
        showToast(`Removed ${g.title} from library.`);
      });
      body.appendChild(title);
      body.appendChild(meta);
      body.appendChild(rem);
      card.appendChild(body);
      grid.appendChild(card);
    });
  }

  function addGameToLibrary(item) {
    const cleanTitle = String(item.title || "").trim();
    if (!cleanTitle) return;
    const store = String(item.sourceStore || "Epic Games Store");
    const exists = state.library.some(
      (g) => g.title.toLowerCase() === cleanTitle.toLowerCase() && g.sourceStore === store
    );
    if (exists) {
      showToast(`${cleanTitle} is already in your ${store} library.`);
      return;
    }
    state.library.unshift({
      id: `lib_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
      title: cleanTitle,
      sourceStore: store,
      priceUsd: Number(item.priceUsd) || 0,
      coverUrl: item.coverUrl && String(item.coverUrl).startsWith("https://") ? item.coverUrl : "",
      url: item.url ? safeHttpsUrl(item.url, "") : "",
    });
    saveState();
    updateNavCount();
    renderLibrary();
    showToast(`Added ${cleanTitle} (${store}) to library.`);
  }

  async function searchGamesToAdd() {
    const query = (document.getElementById("lib-add-search-input").value || "").trim();
    const store = document.getElementById("lib-add-store-select").value || "Epic Games Store";
    const listEl = document.getElementById("lib-add-results");
    listEl.textContent = "";
    if (!query) return;

    const loading = document.createElement("p");
    loading.className = "card-meta-text";
    loading.textContent = `Searching ${store} for "${query}"…`;
    listEl.appendChild(loading);

    let results = [];
    const sourceParam = store === "Steam" ? "steam-search" : "epic-search";
    try {
      const res = await fetchJsonSafe(`/.netlify/functions/catalog?source=${sourceParam}&q=${encodeURIComponent(query)}`);
      if (Array.isArray(res?.items)) {
        results = res.items.slice(0, 8).map((it) => ({
          title: String(it.title || ""),
          sourceStore: store,
          priceUsd: Number(it.normalPrice || it.retailUsd || it.priceUsd || it.salePrice || 0),
          coverUrl: String(it.coverUrl || it.thumb || ""),
          url: String(it.url || ""),
        }));
      }
    } catch (_) {
      // Server proxy unreachable
    }

    listEl.textContent = "";
    if (results.length === 0) {
      const empty = document.createElement("p");
      empty.className = "card-meta-text";
      empty.textContent = "No matches found. You can still type the title manually below.";
      listEl.appendChild(empty);
      return;
    }

    results.forEach((item) => {
      const row = document.createElement("div");
      row.className = "search-result-row";
      if (item.coverUrl && item.coverUrl.startsWith("https://")) {
        const img = document.createElement("img");
        img.src = item.coverUrl;
        img.alt = item.title;
        row.appendChild(img);
      }
      const info = document.createElement("div");
      info.className = "search-result-info";
      const tEl = document.createElement("span");
      tEl.className = "search-result-title";
      tEl.textContent = item.title;
      const mEl = document.createElement("span");
      mEl.className = "search-result-meta";
      mEl.textContent = `${item.sourceStore}${item.priceUsd > 0 ? ` • ${formatPrice(item.priceUsd)}` : ""}`;
      info.appendChild(tEl);
      info.appendChild(mEl);
      const addBtn = document.createElement("button");
      addBtn.type = "button";
      addBtn.className = "btn btn-primary btn-small";
      addBtn.textContent = "+ Add";
      addBtn.addEventListener("click", () => addGameToLibrary(item));
      row.appendChild(info);
      row.appendChild(addBtn);
      listEl.appendChild(row);
    });
  }

  function handleSteamCallbackFromUrl() {
    const qs = new URLSearchParams(window.location.search);
    const status = qs.get("status");
    const steamId64 = qs.get("steamId64");
    const banner = document.getElementById("steam-callback-banner");
    if (!status && window.location.hash !== "#library") return;
    if (window.location.hash === "#library") switchTab("library");
    if (!status || !banner) return;

    banner.hidden = false;
    banner.classList.remove("is-warning");
    if (status === "ok" && steamId64) {
      const gameCount = Number(qs.get("gameCount") || 0);
      state.steamLink = { steamId64, gameCount, linkedAt: new Date().toISOString() };
      saveState();
      banner.textContent = `Steam verified! SteamID64 ${steamId64} linked (${gameCount} owned games detected).`;
    } else if (status === "verified" && steamId64) {
      state.steamLink = { steamId64, gameCount: 0, linkedAt: new Date().toISOString() };
      saveState();
      banner.textContent = `Steam OpenID verified (${steamId64}). ${qs.get("note") || qs.get("warning") || "Ready."}`;
    } else if (status === "private") {
      banner.classList.add("is-warning");
      banner.textContent = qs.get("reason") || "Your Steam Game details are private. Set My profile and Game details to Public, then try again.";
    } else {
      banner.classList.add("is-warning");
      banner.textContent = qs.get("reason") || "Steam sign-in failed. Please try again.";
    }
    renderSteamStatus();
    if (window.history && window.history.replaceState) {
      window.history.replaceState({}, document.title, window.location.pathname + "#library");
    }
  }

  // ================= ADMIN & CREATOR (FIREBASE WEB AUTH — DEFAULT DENY) =================
  function parseRoleFromFirestoreProfile(doc) {
    const rawVal = doc?.fields?.accountNumber?.integerValue;
    if (typeof rawVal !== "string" || !/^\d+$/.test(rawVal)) {
      return { accountNumber: null, role: "user" };
    }
    const num = Number.parseInt(rawVal, 10);
    if (!Number.isSafeInteger(num)) return { accountNumber: null, role: "user" };
    if (num === 0) return { accountNumber: 0, role: "creator" };
    if (num === 1) return { accountNumber: 1, role: "admin" };
    return { accountNumber: num, role: "user" };
  }

  function resetWebRole() {
    currentWebRole = "user";
    currentAccountNumber = null;
    isRoleVerified = false;
    const listEl = document.getElementById("admin-broadcasts-list");
    if (listEl) listEl.innerHTML = "";
    const statusEl = document.getElementById("admin-broadcasts-status");
    if (statusEl) statusEl.textContent = "";
  }

  function applyRoleUiGating() {
    const adminAllowed = canAccessAdmin();
    const creatorAllowed = canAccessCreator();
    document.querySelectorAll('[data-role-gate="admin"]').forEach((el) => {
      el.hidden = !adminAllowed;
    });
    document.querySelectorAll('[data-role-gate="creator"]').forEach((el) => {
      el.hidden = !creatorAllowed;
    });
    const adminDenied = document.getElementById("admin-access-denied");
    const adminControls = document.getElementById("admin-controls-wrap");
    if (adminDenied) adminDenied.hidden = adminAllowed;
    if (adminControls) adminControls.hidden = !adminAllowed;

    const creatorDenied = document.getElementById("creator-access-denied");
    const creatorControls = document.getElementById("creator-controls-wrap");
    if (creatorDenied) creatorDenied.hidden = creatorAllowed;
    if (creatorControls) creatorControls.hidden = !creatorAllowed;

    renderCreatorActiveAssets();
    if (currentTab === "admin" && !adminAllowed) switchTab("settings");
    if (currentTab === "creator" && !creatorAllowed) switchTab("settings");
  }

  function updateWebAuthUi() {
    const badge = document.getElementById("web-auth-badge");
    const emailEl = document.getElementById("web-auth-email");
    const signInBtn = document.getElementById("web-google-signin-btn");
    const signOutBtn = document.getElementById("web-signout-btn");
    if (!badge || !emailEl) return;
    if (firebaseUser) {
      if (!isRoleVerified) {
        badge.textContent = "Verifying…";
        badge.className = "pill";
      } else if (currentWebRole === "creator") {
        badge.textContent = "Creator (ID 0)";
        badge.className = "pill pill-free";
      } else if (currentWebRole === "admin") {
        badge.textContent = "Admin (ID 1)";
        badge.className = "pill pill-free";
      } else {
        badge.textContent = "Signed In · Player";
        badge.className = "pill";
      }
      const idSuffix = currentAccountNumber !== null ? ` · ID #${currentAccountNumber}` : "";
      emailEl.textContent = `${firebaseUser.email || firebaseUser.uid}${idSuffix}`;
      if (signInBtn) signInBtn.hidden = true;
      if (signOutBtn) signOutBtn.hidden = false;
    } else {
      badge.textContent = "Signed Out";
      badge.className = "pill";
      emailEl.textContent = localStorage.getItem(FIREBASE_CFG_KEY)
        ? "Click Sign in with Google to sync your library."
        : "Paste your public Firebase Web App config below, then sign in with Google.";
      if (signInBtn) signInBtn.hidden = false;
      if (signOutBtn) signOutBtn.hidden = true;
    }
    applyRoleUiGating();
  }

  async function refreshWebUserRole(user) {
    if (!user) {
      resetWebRole();
      updateWebAuthUi();
      return;
    }
    const targetUid = user.uid;
    resetWebRole();
    updateWebAuthUi();
    try {
      const idToken = await user.getIdToken(false);
      const rawCfg = localStorage.getItem(FIREBASE_CFG_KEY);
      const projectId = (rawCfg ? JSON.parse(rawCfg).projectId : "") || "gen-lang-client-0287332820";
      const dbId = "ai-studio-android-lootpuls-132a008a-690d-498c-b44f-2a35a0e36cce";
      const url =
        `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}` +
        `/databases/${encodeURIComponent(dbId)}` +
        `/documents/users/${encodeURIComponent(targetUid)}`;
      const res = await fetch(url, { headers: { Authorization: `Bearer ${idToken}` } });
      if (!firebaseUser || firebaseUser.uid !== targetUid) return;
      if (res.ok) {
        const doc = await res.json();
        const parsed = parseRoleFromFirestoreProfile(doc);
        currentAccountNumber = parsed.accountNumber;
        currentWebRole = parsed.role;
      } else {
        currentAccountNumber = null;
        currentWebRole = "user";
      }
    } catch (_) {
      if (!firebaseUser || firebaseUser.uid !== targetUid) return;
      currentAccountNumber = null;
      currentWebRole = "user";
    } finally {
      if (firebaseUser && firebaseUser.uid === targetUid) {
        isRoleVerified = true;
        updateWebAuthUi();
        if (canAccessAdmin()) loadAdminBroadcasts();
      }
    }
  }

  async function ensureFirebaseAuth() {
    if (firebaseAuthInstance) return firebaseAuthInstance;
    const raw = localStorage.getItem(FIREBASE_CFG_KEY);
    if (!raw) throw new Error("Save your public Firebase Web App config JSON first (expand the panel below).");
    const cfg = JSON.parse(raw);
    if (!cfg.apiKey || !cfg.projectId) throw new Error("Config JSON must include apiKey and projectId.");
    const [{ initializeApp, getApps }, authMod] = await Promise.all([
      import("https://www.gstatic.com/firebasejs/10.12.5/firebase-app.js"),
      import("https://www.gstatic.com/firebasejs/10.12.5/firebase-auth.js"),
    ]);
    const app = getApps().length ? getApps()[0] : initializeApp(cfg);
    const auth = authMod.getAuth(app);
    authMod.onAuthStateChanged(auth, (u) => {
      firebaseUser = u || null;
      if (firebaseUser) {
        refreshWebUserRole(firebaseUser);
        loadCloudLibraryGames();
      } else {
        resetWebRole();
        updateWebAuthUi();
      }
    });
    firebaseAuthInstance = { auth, authMod };
    return firebaseAuthInstance;
  }

  async function loadCloudLibraryGames() {
    if (!firebaseUser) return;
    try {
      const idToken = await firebaseUser.getIdToken(false);
      const rawCfg = localStorage.getItem(FIREBASE_CFG_KEY);
      const projectId = (rawCfg ? JSON.parse(rawCfg).projectId : "") || "gen-lang-client-0287332820";
      const dbId = "ai-studio-android-lootpuls-132a008a-690d-498c-b44f-2a35a0e36cce";
      const url =
        `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}` +
        `/databases/${encodeURIComponent(dbId)}` +
        `/documents/users/${encodeURIComponent(firebaseUser.uid)}/library?pageSize=200`;
      const res = await fetch(url, { headers: { Authorization: `Bearer ${idToken}` } });
      if (!res.ok) return;
      const data = await res.json();
      const docs = Array.isArray(data.documents) ? data.documents : [];
      const cloudGames = docs
        .map((d) => {
          const f = d.fields || {};
          return {
            id: f.gameId?.stringValue || "",
            title: f.title?.stringValue || "",
            sourceStore: f.sourceStore?.stringValue || "Epic Games Store",
            coverUrl: f.coverUrl?.stringValue || "",
            priceUsd: 0,
            syncedFromApp: true,
          };
        })
        .filter((g) => g.id && g.title);
      if (cloudGames.length === 0) return;
      const localOnly = state.library.filter((g) => !g.syncedFromApp);
      state.library = [...cloudGames, ...localOnly];
      saveState();
      updateNavCount();
      renderLibrary();
    } catch (_) {
      // Keep existing local library untouched if cloud read fails.
    }
  }

  async function signInWebGoogle() {
    try {
      const { auth, authMod } = await ensureFirebaseAuth();
      const provider = new authMod.GoogleAuthProvider();
      const cred = await authMod.signInWithPopup(auth, provider);
      firebaseUser = cred.user;
      await refreshWebUserRole(firebaseUser);
      loadCloudLibraryGames();
      showToast(`Signed in as ${firebaseUser.email || "user"}.`);
    } catch (err) {
      showToast(err?.message || "Google Sign-In failed.");
    }
  }

  async function signOutWebGoogle() {
    if (!firebaseAuthInstance) return;
    await firebaseAuthInstance.authMod.signOut(firebaseAuthInstance.auth);
    firebaseUser = null;
    resetWebRole();
    updateWebAuthUi();
    showToast("Signed out.");
  }

  async function postAuthorizedFunction(endpoint, bodyObj) {
    if (!firebaseUser) throw new Error("Please sign in with Google on the Settings tab first.");
    const idToken = await firebaseUser.getIdToken(true);
    const res = await fetch(endpoint, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${idToken}`,
      },
      body: JSON.stringify(bodyObj),
    });
    const data = await res.json().catch(() => ({}));
    if (!res.ok) throw new Error(data.error || `Server rejected request (HTTP ${res.status}).`);
    return data;
  }

  async function checkApkAvailability() {
    const note = document.getElementById("apk-status-note");
    if (!note) return;
    note.textContent = "Direct download ready: omegame_1.0.1.apk (GitHub Releases)";
  }

  // Event Wiring
  document.querySelectorAll(".nav-btn").forEach((b) => {
    b.addEventListener("click", () => switchTab(b.dataset.tab));
  });
  document.getElementById("rail-apk-btn").addEventListener("click", () => switchTab("install"));
  document.getElementById("refresh-all-btn").addEventListener("click", () => {
    loadAllDrops();
    loadDeals(false);
    loadAssets();
    showToast("Refreshing live drops, deals & assets…");
  });
  const assetsRefreshBtn = document.getElementById("assets-refresh-btn");
  if (assetsRefreshBtn) assetsRefreshBtn.addEventListener("click", () => {
    loadAssets();
    showToast("Refreshing free assets…");
  });
  document.querySelectorAll("[data-asset-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      assetCc0Filter = btn.dataset.assetFilter || "all";
      document.querySelectorAll("[data-asset-filter]").forEach((x) => x.classList.toggle("is-selected", x === btn));
      renderAssets();
    });
  });

  function setCurrency(nextCurrency) {
    state.currency = RATES[nextCurrency] ? nextCurrency : "USD";
    saveState();
    syncSettingsControls();
    renderDrops();
    renderExplore();
    renderTrending();
    renderVault();
  }

  document.getElementById("currency-select").addEventListener("change", (e) => setCurrency(e.target.value));
  document.getElementById("settings-currency-select").addEventListener("change", (e) => setCurrency(e.target.value));

  document.querySelectorAll(".lang-btn").forEach((btn) => {
    btn.addEventListener("click", () => applyLanguage(btn.dataset.lang, true));
  });

  document.getElementById("settings-toggle-limited").addEventListener("change", (e) => {
    state.limitedOnly = Boolean(e.target.checked);
    saveState();
    renderDrops();
  });
  document.getElementById("settings-toggle-hide-claimed").addEventListener("change", (e) => {
    state.hideClaimed = Boolean(e.target.checked);
    saveState();
    renderDrops();
  });

  document.querySelectorAll(".swatch").forEach((b) => {
    b.addEventListener("click", () => applyTheme(b.dataset.theme));
  });

  document.querySelectorAll(".platform-tile").forEach((tile) => {
    tile.addEventListener("click", () => {
      const p = tile.dataset.platformTile;
      dropFilter.platform = dropFilter.platform === p ? "all" : p;
      if (dropFilter.platform !== "pc" && dropFilter.platform !== "all") dropFilter.store = "";
      syncFilterChips();
      renderDrops();
    });
  });

  document.querySelectorAll("[data-drop-platform]").forEach((b) => {
    b.addEventListener("click", () => {
      dropFilter.platform = b.dataset.dropPlatform;
      if (dropFilter.platform !== "pc" && dropFilter.platform !== "all") dropFilter.store = "";
      syncFilterChips();
      renderDrops();
    });
  });
  document.querySelectorAll("[data-drop-type]").forEach((b) => {
    b.addEventListener("click", () => {
      dropFilter.type = b.dataset.dropType;
      syncFilterChips();
      renderDrops();
    });
  });
  document.querySelectorAll("[data-drop-store]").forEach((b) => {
    b.addEventListener("click", () => {
      const s = b.dataset.dropStore;
      dropFilter.store = dropFilter.store === s ? "" : s;
      syncFilterChips();
      renderDrops();
    });
  });

  document.getElementById("drop-search-input").addEventListener("input", (e) => {
    dropFilter.search = e.target.value;
    renderDrops();
  });
  document.getElementById("clear-drop-search-btn").addEventListener("click", () => {
    dropFilter.search = "";
    document.getElementById("drop-search-input").value = "";
    renderDrops();
  });
  document.getElementById("toggle-limited-btn").addEventListener("click", () => {
    state.limitedOnly = !state.limitedOnly;
    saveState();
    renderDrops();
  });
  document.getElementById("toggle-hide-claimed-btn").addEventListener("click", () => {
    state.hideClaimed = !state.hideClaimed;
    saveState();
    renderDrops();
  });
  document.getElementById("drop-sort-select").addEventListener("change", (e) => {
    state.dropSort = e.target.value;
    saveState();
    renderDrops();
  });

  document.getElementById("deal-search-btn").addEventListener("click", () => {
    dealFilter.search = document.getElementById("deal-search-input").value;
    loadDeals(false);
  });
  document.getElementById("deal-search-input").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      dealFilter.search = e.target.value;
      loadDeals(false);
    }
  });
  document.querySelectorAll("[data-deal-store]").forEach((b) => {
    b.addEventListener("click", () => {
      dealFilter.storeId = b.dataset.dealStore;
      document.querySelectorAll("[data-deal-store]").forEach((x) => x.classList.toggle("is-selected", x === b));
      loadDeals(false);
    });
  });
  document.getElementById("deal-sort-select").addEventListener("change", (e) => {
    dealFilter.sortBy = e.target.value;
    loadDeals(false);
  });

  function exportVaultJson() {
    const payload = JSON.stringify({
      app: "omegame",
      schemaVersion: 1,
      exportedAt: new Date().toISOString(),
      claimedFreebies: state.claimedDrops,
      wishlist: state.wishlist,
      totalSavedUsd: state.claimedDrops.reduce((s, c) => s + (c.worthUsd || 0), 0),
    }, null, 2);
    downloadFile("omegame-vault.json", payload, "application/json");
    showToast("Exported omegame-vault.json");
  }
  function exportVaultMarkdown() {
    const lines = [
      "# omegame Vault Export",
      "",
      `- Claimed freebies: ${state.claimedDrops.length}`,
      `- Wishlist deals: ${state.wishlist.length}`,
      "",
      "## Claimed Free Games & Giveaways",
      ...(state.claimedDrops.length ? state.claimedDrops.map((c) => `- **${c.title}** (${c.platforms})`) : ["_None yet._"]),
      "",
      "## Saved Wishlist Deals",
      ...(state.wishlist.length ? state.wishlist.map((d) => `- [${d.title}](${d.dealUrl}) — ${formatPrice(d.salePrice)} on ${d.storeName}`) : ["_Empty._"]),
    ];
    downloadFile("omegame-vault.md", lines.join("\n"), "text/markdown");
    showToast("Exported omegame-vault.md");
  }
  function clearLocalVault() {
    state.claimedDrops = [];
    state.wishlist = [];
    saveState();
    updateNavCount();
    renderVault();
    renderDrops();
    renderExplore();
    renderTrending();
    showToast("Local vault cleared.");
  }

  document.getElementById("export-json-btn").addEventListener("click", exportVaultJson);
  document.getElementById("export-md-btn").addEventListener("click", exportVaultMarkdown);
  document.getElementById("clear-vault-btn").addEventListener("click", clearLocalVault);
  document.getElementById("settings-export-json-btn").addEventListener("click", exportVaultJson);
  document.getElementById("settings-export-md-btn").addEventListener("click", exportVaultMarkdown);
  document.getElementById("settings-clear-vault-btn").addEventListener("click", clearLocalVault);

  document.getElementById("copy-site-link-btn").addEventListener("click", () => {
    const link = "https://omegame.netlify.app/";
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(link).then(() => showToast("Copied https://omegame.netlify.app/")).catch(() => {});
    }
  });

  // PWA Desktop Install Support
  window.addEventListener("beforeinstallprompt", (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
    const pwaBtn = document.getElementById("install-pwa-btn");
    const hdrBtn = document.getElementById("header-install-pwa-btn");
    pwaBtn.disabled = false;
    pwaBtn.textContent = t("installPcBtn");
    hdrBtn.hidden = false;
    document.getElementById("pwa-status-note").textContent = "Ready to install directly as a desktop window!";
  });
  async function triggerPwaInstall() {
    if (!deferredInstallPrompt) return;
    deferredInstallPrompt.prompt();
    await deferredInstallPrompt.userChoice;
    deferredInstallPrompt = null;
    document.getElementById("header-install-pwa-btn").hidden = true;
  }
  document.getElementById("install-pwa-btn").addEventListener("click", triggerPwaInstall);
  document.getElementById("header-install-pwa-btn").addEventListener("click", triggerPwaInstall);

  // Library event wiring
  document.getElementById("lib-add-search-btn").addEventListener("click", searchGamesToAdd);
  document.getElementById("lib-add-search-input").addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      searchGamesToAdd();
    }
  });
  document.getElementById("lib-manual-form").addEventListener("submit", (e) => {
    e.preventDefault();
    const titleInput = document.getElementById("lib-manual-title");
    const priceInput = document.getElementById("lib-manual-price");
    const store = document.getElementById("lib-add-store-select").value || "Epic Games Store";
    addGameToLibrary({
      title: titleInput.value,
      sourceStore: store,
      priceUsd: parseFloat(priceInput.value) || 0,
    });
    titleInput.value = "";
    priceInput.value = "";
  });
  document.getElementById("library-search-input").addEventListener("input", (e) => {
    libraryFilter.search = e.target.value;
    renderLibrary();
  });
  document.getElementById("clear-library-search-btn").addEventListener("click", () => {
    libraryFilter.search = "";
    document.getElementById("library-search-input").value = "";
    renderLibrary();
  });
  document.querySelectorAll("[data-lib-store]").forEach((btn) => {
    btn.addEventListener("click", () => {
      libraryFilter.store = btn.dataset.libStore;
      document.querySelectorAll("[data-lib-store]").forEach((x) => x.classList.toggle("is-selected", x === btn));
      renderLibrary();
    });
  });
  document.getElementById("steam-disconnect-btn").addEventListener("click", () => {
    state.steamLink = null;
    saveState();
    renderSteamStatus();
    const banner = document.getElementById("steam-callback-banner");
    if (banner) banner.hidden = true;
    showToast("Disconnected Steam account.");
  });

  // Admin & Creator event wiring
  const savedFbCfg = localStorage.getItem(FIREBASE_CFG_KEY);
  if (savedFbCfg) {
    document.getElementById("firebase-web-config-input").value = savedFbCfg;
  }
  document.getElementById("save-firebase-config-btn").addEventListener("click", () => {
    const raw = document.getElementById("firebase-web-config-input").value.trim();
    try {
      const parsed = JSON.parse(raw);
      if (!parsed.apiKey || !parsed.projectId) throw new Error("Missing apiKey or projectId");
      localStorage.setItem(FIREBASE_CFG_KEY, JSON.stringify(parsed));
      firebaseAuthInstance = null;
      updateWebAuthUi();
      showToast("Saved public Firebase config locally.");
    } catch (err) {
      showToast(`Invalid JSON: ${err.message}`);
    }
  });
  document.getElementById("clear-firebase-config-btn").addEventListener("click", () => {
    localStorage.removeItem(FIREBASE_CFG_KEY);
    document.getElementById("firebase-web-config-input").value = "";
    firebaseAuthInstance = null;
    firebaseUser = null;
    resetWebRole();
    updateWebAuthUi();
    showToast("Cleared saved Firebase config.");
  });
  document.getElementById("web-google-signin-btn").addEventListener("click", signInWebGoogle);
  document.getElementById("web-signout-btn").addEventListener("click", signOutWebGoogle);
  const adminGoSignInBtn = document.getElementById("admin-go-signin-btn");
  if (adminGoSignInBtn) adminGoSignInBtn.addEventListener("click", () => switchTab("settings"));
  document.getElementById("creator-go-signin-btn").addEventListener("click", () => switchTab("settings"));

  function formatFcmDeliveryMessage(prefix, res) {
    const fcm = res && res.fcm;
    if (fcm && fcm.sent === true) {
      return `${prefix} & sent to FCM${fcm.messageId ? ` (Message ID: ${fcm.messageId})` : "!"}`;
    }
    const reason = (fcm && fcm.reason) ? fcm.reason : "FCM did not return confirmation.";
    return `${prefix} — saved in DB only, FCM NOT sent: ${reason}`;
  }

  function escapeHtmlSafe(str) {
    return String(str || "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  async function loadAdminBroadcasts() {
    const listEl = document.getElementById("admin-broadcasts-list");
    const statusEl = document.getElementById("admin-broadcasts-status");
    if (!listEl) return;
    if (!canAccessAdmin()) {
      if (statusEl) statusEl.textContent = "Admin or Creator access required to view delivery logs.";
      listEl.innerHTML = "";
      return;
    }
    if (statusEl) statusEl.textContent = "Loading delivery logs from Firestore…";
    try {
      const idToken = await firebaseUser.getIdToken(false);
      const rawCfg = localStorage.getItem(FIREBASE_CFG_KEY);
      const projectId = (rawCfg ? JSON.parse(rawCfg).projectId : "") || "gen-lang-client-0287332820";
      const dbId = "ai-studio-android-lootpuls-132a008a-690d-498c-b44f-2a35a0e36cce";
      const base =
        `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(projectId)}` +
        `/databases/${encodeURIComponent(dbId)}/documents`;
      const res = await fetch(`${base}/broadcasts?pageSize=50`, {
        headers: { Authorization: `Bearer ${idToken}` },
      });
      if (!res.ok) {
        if (statusEl) statusEl.textContent = `Could not load broadcasts (HTTP ${res.status}).`;
        return;
      }
      const data = await res.json();
      const docs = (Array.isArray(data.documents) ? data.documents : [])
        .map((d) => {
          const f = d.fields || {};
          const id = String(d.name || "").split("/").pop() || "";
          const fcmSent = f.fcmSent?.booleanValue === true;
          const deliveryStatus = f.deliveryStatus?.stringValue || (fcmSent ? "fcm_sent" : "db_only");
          const createdMs = Date.parse(f.createdAt?.timestampValue || "") || 0;
          const targetRaw = f.targetUserCount?.integerValue;
          const subscribedRaw = f.subscribedCount?.integerValue;
          return {
            id,
            type: f.type?.stringValue || "custom",
            title: f.title?.stringValue || "(Untitled)",
            deliveryStatus,
            fcmSent,
            fcmMessageId: f.fcmMessageId?.stringValue || "",
            fcmError: f.fcmError?.stringValue || "",
            targetUserCount: targetRaw !== undefined ? Math.max(0, parseInt(targetRaw, 10) || 0) : 0,
            subscribedCount: subscribedRaw !== undefined ? Math.max(0, parseInt(subscribedRaw, 10) || 0) : 0,
            createdMs,
          };
        })
        .sort((a, b) => b.createdMs - a.createdMs)
        .slice(0, 15);

      if (docs.length === 0) {
        if (statusEl) statusEl.textContent = "No broadcasts found yet.";
        listEl.innerHTML = "";
        return;
      }

      const withCounts = await Promise.all(
        docs.map(async (item) => {
          try {
            const rr = await fetch(`${base}/broadcasts/${encodeURIComponent(item.id)}/receipts?pageSize=200`, {
              headers: { Authorization: `Bearer ${idToken}` },
            });
            if (!rr.ok) return { ...item, receivedCount: null };
            const rJson = await rr.json();
            return { ...item, receivedCount: Array.isArray(rJson.documents) ? rJson.documents.length : 0 };
          } catch (_) {
            return { ...item, receivedCount: null };
          }
        })
      );

      listEl.innerHTML = withCounts
        .map((item) => {
          const pillClass =
            item.deliveryStatus === "fcm_sent"
              ? "pill pill-free"
              : item.deliveryStatus === "fcm_failed"
                ? "pill pill-urgent"
                : "pill";
          const pillLabel =
            item.deliveryStatus === "fcm_sent"
              ? "FCM Sent"
              : item.deliveryStatus === "fcm_failed"
                ? "FCM Failed"
                : "DB Only";
          const dateLabel = item.createdMs ? new Date(item.createdMs).toLocaleString() : "Pending";
          const totalTarget = Math.max(item.targetUserCount || 0, item.subscribedCount || 0);
          const countText =
            item.receivedCount === null
              ? "Receipts hidden (Admin/Creator only)"
              : totalTarget > 0
                ? `${item.receivedCount} / ${totalTarget} ${totalTarget === 1 ? "user" : "users"} confirmed`
                : `${item.receivedCount} ${item.receivedCount === 1 ? "user" : "users"} confirmed`;
          const detailLine = item.fcmMessageId
            ? `<small style="color:var(--accent);display:block;word-break:break-all;">FCM ID: ${escapeHtmlSafe(item.fcmMessageId)}</small>`
            : item.fcmError
              ? `<small style="color:var(--muted);display:block;">${escapeHtmlSafe(item.fcmError)}</small>`
              : "";
          return `
            <div style="border:1px solid var(--border);border-radius:12px;padding:12px;background:var(--surface-2);">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:4px;">
                <strong>${escapeHtmlSafe(item.title)}</strong>
                <span class="${pillClass}">${pillLabel}</span>
              </div>
              <small style="color:var(--muted);display:block;">${escapeHtmlSafe(item.type.replace(/_/g, " "))} · ${escapeHtmlSafe(dateLabel)} · ${escapeHtmlSafe(countText)}</small>
              ${detailLine}
            </div>
          `;
        })
        .join("");
      if (statusEl) statusEl.textContent = `Showing latest ${withCounts.length} broadcasts.`;
    } catch (err) {
      if (statusEl) statusEl.textContent = `Error loading broadcasts: ${err.message}`;
    }
  }

  const refreshBroadcastsBtn = document.getElementById("admin-refresh-broadcasts-btn");
  if (refreshBroadcastsBtn) {
    refreshBroadcastsBtn.addEventListener("click", loadAdminBroadcasts);
  }

  document.getElementById("admin-notify-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const statusEl = document.getElementById("admin-notify-status");
    const submitBtn = document.getElementById("admin-notify-submit-btn");
    submitBtn.disabled = true;
    statusEl.textContent = "Verifying role on server and sending…";
    try {
      const res = await postAuthorizedFunction("/.netlify/functions/admin-notify", {
        type: document.getElementById("admin-notify-type").value,
        title: document.getElementById("admin-notify-title").value.trim(),
        message: document.getElementById("admin-notify-message").value.trim(),
        link: document.getElementById("admin-notify-link").value.trim() || "",
      });
      statusEl.textContent = formatFcmDeliveryMessage(
        `Saved broadcast ${res.broadcastId} (role: ${res.role})`,
        res
      );
      showToast(res.fcm?.sent ? "Sent to FCM & saved in DB!" : "Saved in DB only — FCM not sent.");
      e.target.reset();
      loadAdminBroadcasts();
    } catch (err) {
      statusEl.textContent = `Error: ${err.message}`;
    } finally {
      submitBtn.disabled = false;
    }
  });

  document.getElementById("creator-publish-form").addEventListener("submit", async (e) => {
    e.preventDefault();
    const statusEl = document.getElementById("creator-publish-status");
    const submitBtn = document.getElementById("creator-publish-submit-btn");
    submitBtn.disabled = true;
    statusEl.textContent = "Verifying Creator role (ID 0) on server and publishing…";
    try {
      const res = await postAuthorizedFunction("/.netlify/functions/creator-publish", {
        versionCode: Number.parseInt(document.getElementById("creator-version-code").value, 10),
        versionName: document.getElementById("creator-version-name").value.trim(),
        apkUrl: document.getElementById("creator-apk-url").value.trim(),
        changelog: document.getElementById("creator-changelog").value.trim(),
      });
      statusEl.textContent = formatFcmDeliveryMessage(
        `Published v${res.versionName} (#${res.versionCode})`,
        res
      );
      showToast(res.fcm?.sent ? `Published v${res.versionName} & sent FCM!` : `Published v${res.versionName} (DB only)`);
      loadAdminBroadcasts();
    } catch (err) {
      statusEl.textContent = `Error: ${err.message}`;
    } finally {
      submitBtn.disabled = false;
    }
  });

  const creatorAssetForm = document.getElementById("creator-asset-form");
  if (creatorAssetForm) {
    const endsInput = document.getElementById("creator-asset-ends");
    if (endsInput && !endsInput.value) {
      endsInput.value = new Date(Date.now() + 14 * 86400 * 1000).toISOString().slice(0, 16);
    }
    creatorAssetForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      const statusEl = document.getElementById("creator-asset-status");
      const submitBtn = document.getElementById("creator-asset-submit-btn");
      submitBtn.disabled = true;
      statusEl.textContent = "Verifying Creator role (ID 0) and publishing asset offer…";
      try {
        const rawEnd = document.getElementById("creator-asset-ends").value;
        const endsIso = rawEnd ? new Date(rawEnd + (rawEnd.endsWith("Z") ? "" : "Z")).toISOString() : "";
        const notify = document.getElementById("creator-asset-notify").checked;
        const res = await postAuthorizedFunction("/.netlify/functions/creator-assets", {
          provider: document.getElementById("creator-asset-provider").value,
          title: document.getElementById("creator-asset-title").value.trim(),
          claimUrl: document.getElementById("creator-asset-claim-url").value.trim(),
          imageUrl: document.getElementById("creator-asset-image-url").value.trim(),
          description: document.getElementById("creator-asset-desc").value.trim(),
          endsAt: endsIso,
          notify,
        });
        statusEl.textContent = notify
          ? formatFcmDeliveryMessage(`Published "${res.title}"`, res)
          : `Published "${res.title}" (notification skipped).`;
        showToast("Asset offer published!");
        document.getElementById("creator-asset-title").value = "";
        document.getElementById("creator-asset-image-url").value = "";
        document.getElementById("creator-asset-desc").value = "";
        loadAssets();
        if (notify) loadAdminBroadcasts();
      } catch (err) {
        statusEl.textContent = `Error: ${err.message}`;
      } finally {
        submitBtn.disabled = false;
      }
    });
  }

  function purgeLegacyLocalStorage() {
    try {
      const legacyPrefixes = ["lootpulse_", "gamerpower_", "isthereanydeal_", "freetogame_"];
      const legacyExact = new Set(["omegame_pc_web_v1", "omegame_deals_cache_v1", "omegame_drops_cache_v1"]);
      const toRemove = [];
      for (let i = 0; i < localStorage.length; i++) {
        const key = localStorage.key(i);
        if (!key || key === STORAGE_KEY || key === FIREBASE_CFG_KEY) continue;
        if (legacyExact.has(key) || legacyPrefixes.some((p) => key.startsWith(p))) {
          toRemove.push(key);
        }
      }
      toRemove.forEach((k) => localStorage.removeItem(k));
    } catch (_) {
      // Ignore storage access errors in restricted private browsing modes.
    }
  }

  // Boot
  purgeLegacyLocalStorage();
  applyTheme(state.accent);
  syncSettingsControls();
  applyLanguage(state.language, false);
  syncFilterChips();
  updateNavCount();
  updateWebAuthUi();
  renderLibrary();
  handleSteamCallbackFromUrl();
  loadAllDrops();
  loadDeals(true);
  loadAssets();
  checkApkAvailability();
})();
