import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";

const WEBSITE_DIR = new URL("../", import.meta.url);
const readWeb = (rel) => fs.readFileSync(new URL(rel, WEBSITE_DIR), "utf8");

test("website contains no Netlify config, functions, or netlify.app references", () => {
  assert.equal(fs.existsSync(new URL("netlify.toml", WEBSITE_DIR)), false);
  assert.equal(fs.existsSync(new URL("_headers", WEBSITE_DIR)), false);
  assert.equal(fs.existsSync(new URL("netlify", WEBSITE_DIR)), false);
  assert.equal(fs.existsSync(new URL("downloads", WEBSITE_DIR)), false);

  for (const file of ["index.html", "app.js", "styles.css", "README.md", "robots.txt", "sitemap.xml", "manifest.webmanifest", "scripts/cleanup-firestore.mjs"]) {
    const text = readWeb(file);
    assert.ok(!/\.netlify/i.test(text), `Unexpected .netlify reference in ${file}`);
    assert.ok(!/netlify\.app/i.test(text), `Unexpected netlify.app reference in ${file}`);
    assert.ok(!/\bnetlify\b/i.test(text), `Unexpected netlify mention in ${file}`);
  }
});

test("website SEO, manifest, and APK download links target GitHub Pages & GitHub Releases", () => {
  const html = readWeb("index.html");
  const robots = readWeb("robots.txt");
  const sitemap = readWeb("sitemap.xml");
  const manifest = JSON.parse(readWeb("manifest.webmanifest"));
  const workflow = fs.readFileSync(new URL("../../.github/workflows/pages.yml", import.meta.url), "utf8");

  assert.ok(html.includes('href="https://omegame0.github.io/omegame/"'));
  assert.ok(html.includes("https://github.com/omegame0/omegame/releases/download/1.0.1/omegame_1.0.1.apk"));
  assert.ok(robots.includes("https://omegame0.github.io/omegame/sitemap.xml"));
  assert.ok(sitemap.includes("https://omegame0.github.io/omegame/"));
  assert.equal(manifest.start_url, "./");
  assert.equal(manifest.scope, "./");
  assert.equal(manifest.icons[0].src, "logo.png");
  assert.ok(workflow.includes('path: "website"'));
  assert.ok(workflow.includes("enablement: true"));
  assert.ok(workflow.includes("actions/deploy-pages@"));
});

test("website hides Admin/Creator tabs and controls by default with [hidden] CSS enforcement", () => {
  const html = readWeb("index.html");
  const css = readWeb("styles.css");
  const appJs = readWeb("app.js");

  const adminButtons = html.match(/<button[^>]*data-tab="admin"[^>]*>/g) || [];
  const creatorButtons = html.match(/<button[^>]*data-tab="creator"[^>]*>/g) || [];
  assert.ok(adminButtons.length >= 2, "Expected desktop and mobile admin nav buttons");
  assert.ok(creatorButtons.length >= 2, "Expected desktop and mobile creator nav buttons");
  for (const btn of [...adminButtons, ...creatorButtons]) {
    assert.ok(/\bhidden\b/.test(btn), `Expected hidden attribute on nav button: ${btn}`);
    assert.ok(/data-role-gate="(admin|creator)"/.test(btn), `Expected data-role-gate on nav button: ${btn}`);
  }
  assert.ok(html.includes('id="admin-controls-wrap" hidden'));
  assert.ok(html.includes('id="creator-controls-wrap" hidden'));
  assert.ok(css.includes("[hidden]") && css.includes("display: none !important"));
  assert.ok(appJs.includes("function canAccessAdmin()"));
  assert.ok(appJs.includes("function canAccessCreator()"));
  assert.ok(appJs.includes('if (tabId === "admin" && !canAccessAdmin())'));
  assert.ok(appJs.includes('if (tabId === "creator" && !canAccessCreator())'));

  const settingsIdx = html.indexOf('id="view-settings"');
  const authCardIdx = html.indexOf('id="web-account-card"');
  assert.ok(settingsIdx !== -1 && authCardIdx > settingsIdx);
});

test("website app.js uses direct Firestore commit API with db_only status and APK host allowlist", () => {
  const appJs = readWeb("app.js");
  assert.ok(appJs.includes("function isAllowedApkUrl(raw)"));
  assert.ok(appJs.includes('"omegame0.github.io"'));
  assert.ok(appJs.includes("function firestoreCommitWrites(writes)"));
  assert.ok(appJs.includes('deliveryStatus: { stringValue: "db_only" }'));
  assert.ok(appJs.includes('setToServerValue: "REQUEST_TIME"'));
  assert.ok(!appJs.includes("postAuthorizedFunction"));
  assert.ok(!appJs.includes("formatFcmDeliveryMessage"));
});

test("website HTML references only existing local assets", () => {
  const html = readWeb("index.html");
  for (const asset of ["styles.css", "app.js", "logo.png", "manifest.webmanifest"]) {
    assert.ok(html.includes(asset), `Expected index.html to reference ${asset}`);
    assert.equal(fs.existsSync(new URL(asset, WEBSITE_DIR)), true, `Missing local asset: ${asset}`);
  }
});

test("firestore.rules prevents clients from self-assigning reserved accountNumber 0 or 1", () => {
  const rules = fs.readFileSync(new URL("../../firestore.rules", import.meta.url), "utf8");
  assert.ok(rules.includes("d.accountNumber >= 2"));
  assert.ok(rules.includes("data.accountNumber >= 2"));
  assert.ok(rules.includes("incoming().nextNumber == 3"));
  assert.ok(rules.includes("data.accountNumber == callerAccountNumber()"));
});

test("cleanup-firestore classifies only expired assetDrops and removed-aggregator docs", async () => {
  const { classifyCleanupCandidate } = await import("../scripts/cleanup-firestore.mjs");
  const now = Date.parse("2026-12-30T12:00:00Z");

  assert.deepEqual(
    classifyCleanupCandidate(
      "assetDrops",
      {
        name: "projects/p/databases/d/documents/assetDrops/old1",
        fields: {
          title: { stringValue: "Expired Pack" },
          endsAt: { timestampValue: "2026-12-01T00:00:00Z" },
        },
      },
      now
    ),
    { id: "old1", reason: "expired_asset_drop" }
  );

  assert.deepEqual(
    classifyCleanupCandidate(
      "broadcasts",
      {
        name: "projects/p/databases/d/documents/broadcasts/bc_old",
        fields: {
          title: { stringValue: "Deal alert" },
          link: { stringValue: "https://www.gamerpower.com/example" },
        },
      },
      now
    ),
    { id: "bc_old", reason: "legacy_aggregator_broadcast" }
  );

  assert.equal(
    classifyCleanupCandidate(
      "broadcasts",
      {
        name: "projects/p/databases/d/documents/broadcasts/bc_ok",
        fields: {
          title: { stringValue: "Epic Free Game" },
          link: { stringValue: "https://store.epicgames.com/en-US/free-games" },
        },
      },
      now
    ),
    null
  );
});
