import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import {
  deliveryFirestoreFields,
  isAllowedApkUrl,
  requireAuthorizedJsonPost,
  resolveAllowedOrigin,
  resolveDeliveryStatus,
  roleFromAccountNumber,
  safeHttpsUrl,
  verifyFirebaseIdToken,
} from "../netlify/functions/lib/security.mjs";
import { handler as steamStartHandler } from "../netlify/functions/auth-steam-start.mjs";
import {
  extractSteamId64,
  handler as steamCallbackHandler,
} from "../netlify/functions/auth-steam-callback.mjs";
import {
  decodeXmlEntities,
  filterActiveAssetDrops,
  mergeDealsByGame,
  normalizeTitleKey,
  parseItchRssItems,
} from "../netlify/functions/catalog.mjs";

test("safeHttpsUrl rejects userinfo, non-https, empty, and malformed inputs", () => {
  assert.equal(safeHttpsUrl(null), null);
  assert.equal(safeHttpsUrl(undefined), null);
  assert.equal(safeHttpsUrl("   "), null);
  assert.equal(safeHttpsUrl("http://omegame.netlify.app/a"), null);
  assert.equal(safeHttpsUrl("javascript:alert(1)"), null);
  assert.equal(safeHttpsUrl("data:text/html,<script>alert(1)</script>"), null);
  assert.equal(safeHttpsUrl("https://user:pass@omegame.netlify.app/a"), null);
  assert.equal(safeHttpsUrl("https://omegame.netlify.app/downloads"), "https://omegame.netlify.app/downloads");
});

test("isAllowedApkUrl blocks subdomain spoofs and userinfo URLs", () => {
  assert.equal(isAllowedApkUrl("https://github.com.evil.com/omegame.apk"), false);
  assert.equal(isAllowedApkUrl("https://evilgithub.com/omegame.apk"), false);
  assert.equal(isAllowedApkUrl("https://user:pass@github.com/a/b/c.apk"), false);
  assert.equal(isAllowedApkUrl("https://github.com/a/b/releases/download/v1/omegame.apk"), true);
});

test("resolveAllowedOrigin prevents host spoofing", () => {
  assert.equal(resolveAllowedOrigin("https://evil.example.com"), "https://omegame.netlify.app");
  assert.equal(resolveAllowedOrigin("https://omegame.netlify.app"), "https://omegame.netlify.app");
  assert.equal(resolveAllowedOrigin("http://localhost:8888"), "http://localhost:8888");
  assert.equal(resolveAllowedOrigin("not a url"), "https://omegame.netlify.app");
});

test("roleFromAccountNumber strictly rejects strings, floats, negatives, NaN, and null", () => {
  assert.equal(roleFromAccountNumber(0), "creator");
  assert.equal(roleFromAccountNumber(1), "admin");
  assert.equal(roleFromAccountNumber("0"), "user");
  assert.equal(roleFromAccountNumber("1"), "user");
  assert.equal(roleFromAccountNumber(0.5), "user");
  assert.equal(roleFromAccountNumber(-1), "user");
  assert.equal(roleFromAccountNumber(NaN), "user");
  assert.equal(roleFromAccountNumber(null), "user");
  assert.equal(roleFromAccountNumber(undefined), "user");
});

test("verifyFirebaseIdToken rejects missing, malformed, and non-RS256 JWTs", async () => {
  await assert.rejects(() => verifyFirebaseIdToken(undefined));
  await assert.rejects(() => verifyFirebaseIdToken("Basic abc"));
  await assert.rejects(() => verifyFirebaseIdToken("Bearer only.two"));
  await assert.rejects(() => verifyFirebaseIdToken("Bearer !!!.@@@.###"));
  const noneHeader = Buffer.from(JSON.stringify({ alg: "none" })).toString("base64url");
  const payload = Buffer.from(JSON.stringify({ sub: "u1" })).toString("base64url");
  await assert.rejects(() => verifyFirebaseIdToken(`Bearer ${noneHeader}.${payload}.sig`));
});

test("auth-steam-start ignores spoofed Host/x-forwarded-host headers", async () => {
  const res = await steamStartHandler({
    queryStringParameters: { client: "web" },
    headers: {
      "x-forwarded-host": "evil.attacker.example",
      "x-forwarded-proto": "https",
    },
  });
  assert.equal(res.statusCode, 302);
  const loc = new URL(res.headers.Location);
  assert.equal(loc.searchParams.get("openid.realm"), "https://omegame.netlify.app");
  assert.ok(loc.searchParams.get("openid.return_to").startsWith("https://omegame.netlify.app/"));
});

test("auth-steam-callback enforces https claimed_id and allowlisted return_to origin", async () => {
  assert.equal(extractSteamId64("http://steamcommunity.com/openid/id/76561198000000000"), null);
  assert.equal(extractSteamId64("https://steamcommunity.com/openid/id/12345"), null);
  assert.equal(extractSteamId64("https://steamcommunity.com/openid/id/76561198000000000"), "76561198000000000");

  const badReturn = await steamCallbackHandler({
    queryStringParameters: {
      client: "web",
      "openid.mode": "id_res",
      "openid.return_to": "https://evil.example.com/callback",
    },
  });
  assert.equal(badReturn.statusCode, 302);
  assert.ok(badReturn.headers.Location.includes("status=error"));

  const cancelled = await steamCallbackHandler({
    queryStringParameters: {
      client: "android",
      "openid.mode": "cancel",
    },
  });
  assert.equal(cancelled.statusCode, 302);
  assert.ok(cancelled.headers.Location.startsWith("omegame://steam-linked?"));
});

test("mergeDealsByGame handles malformed rows, NaN prices, negative prices, and Unicode titles", () => {
  const out = mergeDealsByGame(
    [
      { dealID: "", title: "Skipped" },
      {
        gameID: "1",
        dealID: "d_bad_price",
        title: "لعبة مجانية",
        storeID: "1",
        salePrice: "not-a-number",
        normalPrice: -5,
        savings: 999,
        metacriticScore: "NaN",
        steamAppID: "0",
      },
      {
        gameID: "2",
        dealID: "d_dup_expensive",
        title: "لعبة مجانية!",
        storeID: "1",
        salePrice: "20.00",
        normalPrice: "40.00",
        savings: "50",
        steamAppID: "0",
      },
    ],
    { "1": -10, "2": "NaN" }
  );
  assert.equal(out.length, 1);
  assert.equal(Number.isFinite(out[0].salePrice), true);
  assert.equal(out[0].salePrice, 0);
  assert.equal(out[0].lowestPrice, 0);
  assert.equal(out[0].savingsPct, 100);
  assert.equal(out[0].metacriticScore, 0);
  assert.ok(normalizeTitleKey("لعبة مجانية!").length > 0);
});

test("parseItchRssItems decodes numeric entities, strips XSS tags, and drops http:// links", () => {
  const xml = `
    <rss><channel>
      <item>
        <title>Hero&#39;s Quest &#x2605;</title>
        <link>https://dev.itch.io/heros-quest</link>
        <description><![CDATA[<script>alert(1)</script><img src="http://insecure/img.png" /> A &amp; B &#8217;ok&#8217;]]></description>
      </item>
      <item>
        <title>Insecure Game</title>
        <link>http://dev.itch.io/bad</link>
      </item>
    </channel></rss>
  `;
  const items = parseItchRssItems(xml);
  assert.equal(items.length, 1);
  assert.equal(items[0].title, "Hero's Quest ★");
  assert.equal(items[0].thumbnail, "");
  assert.ok(!items[0].description.includes("<script>"));
  assert.equal(decodeXmlEntities("&#x1F3AE; &apos;ok&apos;"), "🎮 'ok'");
});

test("filterActiveAssetDrops handles boundary endsAt===now and rejects non-https URLs", () => {
  const now = Date.parse("2026-12-30T12:00:00Z");
  const docs = [
    {
      name: "projects/p/databases/d/documents/assetDrops/exact_boundary",
      fields: {
        title: { stringValue: "Boundary Pack" },
        claimUrl: { stringValue: "https://www.fab.com/a" },
        endsAt: { timestampValue: "2026-12-30T12:00:00Z" },
      },
    },
    {
      name: "projects/p/databases/d/documents/assetDrops/http_bad",
      fields: {
        title: { stringValue: "Bad URL Pack" },
        claimUrl: { stringValue: "http://www.fab.com/b" },
        endsAt: { timestampValue: "2027-01-30T12:00:00Z" },
      },
    },
    {
      name: "projects/p/databases/d/documents/assetDrops/valid_one",
      fields: {
        title: { stringValue: "Valid Pack" },
        claimUrl: { stringValue: "https://www.fab.com/c" },
        endsAt: { timestampValue: "2026-12-30T12:00:01Z" },
      },
    },
  ];
  const active = filterActiveAssetDrops(docs, now);
  assert.equal(active.length, 1);
  assert.equal(active[0].title, "Valid Pack");
});

test("deliveryFirestoreFields handles negative or invalid audience counts safely", () => {
  const ts = "2026-12-30T12:00:00.000Z";
  assert.equal(resolveDeliveryStatus(null), "fcm_failed");
  const res = deliveryFirestoreFields(
    { sent: true, messageId: "m1" },
    ts,
    { totalUsers: -5, subscribedUsers: NaN }
  );
  assert.equal(res.fields.targetUserCount, undefined);
  assert.equal(res.fields.subscribedCount, undefined);

  const valid = deliveryFirestoreFields(
    { sent: true, messageId: "m2" },
    ts,
    { totalUsers: 42, subscribedUsers: 39 }
  );
  assert.equal(valid.fields.targetUserCount.integerValue, "42");
  assert.equal(valid.fields.subscribedCount.integerValue, "39");
});

test("requireAuthorizedJsonPost enforces POST method and rejects missing/invalid Bearer tokens", async () => {
  const wrongMethod = await requireAuthorizedJsonPost(
    { httpMethod: "GET", headers: {} },
    ["admin"],
    "Denied"
  );
  assert.equal(wrongMethod.response.statusCode, 405);

  const missingToken = await requireAuthorizedJsonPost(
    { httpMethod: "POST", headers: {}, body: "{}" },
    ["admin", "creator"],
    "Denied"
  );
  assert.equal(missingToken.response.statusCode, 401);
});

test("website hides Admin/Creator tabs and controls by default with [hidden] CSS enforcement", () => {
  const html = fs.readFileSync(new URL("../index.html", import.meta.url), "utf8");
  const css = fs.readFileSync(new URL("../styles.css", import.meta.url), "utf8");
  const appJs = fs.readFileSync(new URL("../app.js", import.meta.url), "utf8");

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
  // Ensure Google Sign-In card sits inside view-settings so normal users can sign in while Admin tab stays hidden.
  const settingsIdx = html.indexOf('id="view-settings"');
  const authCardIdx = html.indexOf('id="web-account-card"');
  assert.ok(settingsIdx !== -1 && authCardIdx > settingsIdx);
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


