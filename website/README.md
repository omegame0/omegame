# omegame — GitHub Pages Web App & Android APK Hub

Expected GitHub Pages URL: **`https://dheekerrx-prog.github.io/omegames/`**
Repository & Releases: **`https://github.com/dheekerrx-prog/omegames`**

This folder is a **100% static website** (HTML, CSS, JS, PWA manifest, and icons) designed to be hosted on **GitHub Pages** with zero server config.

## What's Inside
- `index.html` — Main web app shell and SEO metadata
- `styles.css` — Matte charcoal Material 3 styles (with 5 accent themes & RTL Arabic support)
- `app.js` — Client logic (Drops, Assets, Explore, Library, Trending, Vault, Settings, and role-gated Firestore Admin/Creator forms)
- `manifest.webmanifest`, `logo.png`, `robots.txt`, `sitemap.xml` — PWA & search metadata
- `scripts/cleanup-firestore.mjs` — Local CLI script (dry-run by default) to inspect or remove trashed Firestore documents
- `tests/qa-edge-cases.test.mjs` — Automated Node test suite for static site checks and security guards

## Deploy on GitHub Pages
1. Push this repository to GitHub (`dheekerrx-prog/omegames`).
2. Open **Settings → Pages** in your GitHub repository.
3. Under **Build and deployment**, set **Source** to **GitHub Actions** (uses `.github/workflows/pages.yml` to publish `website/` automatically on every push to `main`).
4. Wait ~1 minute and open **`https://dheekerrx-prog.github.io/omegames/`**.

## Android APK Releases
APKs are hosted directly on **GitHub Releases**, not inside `website/`:
1. Create a new GitHub Release in `dheekerrx-prog/omegames` (for example tag `1.0.2`).
2. Attach your signed APK (same signing key, higher `versionCode`).
3. Update the release download link in `website/index.html` (and publish via the Creator console to update Firestore `appReleases/latest`).

## Static Hosting Notes (GitHub Pages vs. Backend Server)
Because GitHub Pages serves static files only:
- **Public feeds & assets** load directly from browser-reachable public APIs and Firestore (`assetDrops` public read). Any blocked upstream falls back cleanly to official store links.
- **Admin/Creator consoles** stay hidden unless a Google-authenticated user verifies as Creator (`accountNumber == 0`) or Admin (`accountNumber == 1`) in Firestore. Saves write directly to Firestore (`deliveryStatus: "db_only"`) — **FCM push notifications** require a server holding `FIREBASE_SERVICE_ACCOUNT_JSON`.
- **Steam OpenID linking** requires a server callback; on GitHub Pages, use search/manual add in the Library tab or the Android app.
