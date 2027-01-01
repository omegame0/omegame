import test from "node:test";
import assert from "node:assert/strict";
import {
  deliveryFirestoreFields,
  isAllowedApkUrl,
  resolveDeliveryStatus,
  roleFromAccountNumber,
  safeHttpsUrl,
} from "../netlify/functions/lib/security.mjs";
import { extractSteamId64, PRIVATE_PROFILE_HELP } from "../netlify/functions/auth-steam-callback.mjs";
import {
  filterActiveAssetDrops,
  mergeDealsByGame,
  parseItchRssItems,
} from "../netlify/functions/catalog.mjs";

test("roleFromAccountNumber enforces 0=creator, 1=admin, else user", () => {
  assert.equal(roleFromAccountNumber(0), "creator");
  assert.equal(roleFromAccountNumber(1), "admin");
  assert.equal(roleFromAccountNumber(2), "user");
  assert.equal(roleFromAccountNumber(-1), "user");
  assert.equal(roleFromAccountNumber(null), "user");
});

test("safeHttpsUrl rejects non-HTTPS schemes", () => {
  assert.equal(safeHttpsUrl("http://example.com/a.apk"), null);
  assert.equal(safeHttpsUrl("javascript:alert(1)"), null);
  assert.equal(safeHttpsUrl("https://github.com/dheekerrx-prog/omegames/releases"), "https://github.com/dheekerrx-prog/omegames/releases");
});

test("isAllowedApkUrl allows GitHub Releases, raw GitHub, and omegame.netlify.app only", () => {
  assert.equal(
    isAllowedApkUrl("https://github.com/dheekerrx-prog/omegames/releases/download/v2/omegame.apk"),
    true
  );
  assert.equal(
    isAllowedApkUrl("https://raw.githubusercontent.com/dheekerrx-prog/omegames/main/downloads/omegame.apk"),
    true
  );
  assert.equal(isAllowedApkUrl("https://omegame.netlify.app/downloads/omegame.apk"), true);
  assert.equal(isAllowedApkUrl("https://evil.example.com/omegame.apk"), false);
  assert.equal(isAllowedApkUrl("http://github.com/dheekerrx-prog/omegames/releases/download/v2/omegame.apk"), false);
});

test("extractSteamId64 parses valid Steam OpenID claimed_id", () => {
  assert.equal(
    extractSteamId64("https://steamcommunity.com/openid/id/76561198000000000"),
    "76561198000000000"
  );
  assert.equal(extractSteamId64("https://evil.example.com/openid/id/76561198000000000"), null);
  assert.equal(extractSteamId64("not-a-url"), null);
  assert.ok(PRIVATE_PROFILE_HELP.includes("Game details"));
});

test("mergeDealsByGame merges by Steam app ID/title, sorts cheapest first, keeps exact redirect URLs, attaches lowest price", () => {
  const out = mergeDealsByGame(
    [
      {
        gameID: "123",
        dealID: "d_steam",
        title: "Hades",
        storeID: "1",
        salePrice: "12.49",
        normalPrice: "24.99",
        savings: "50",
        steamAppID: "1145360",
      },
      {
        gameID: "123",
        dealID: "d_epic",
        title: "Hades Standard Edition",
        storeID: "25",
        salePrice: "9.99",
        normalPrice: "24.99",
        savings: "60",
        steamAppID: "1145360",
      },
      {
        gameID: "456",
        dealID: "d_gog",
        title: "The Witcher 3",
        storeID: "7",
        salePrice: "11.99",
        normalPrice: "39.99",
        savings: "70",
        steamAppID: "0",
        thumb: "https://example.com/w3.jpg",
      },
    ],
    { "123": 7.49, "456": 9.99 }
  );
  assert.equal(out.length, 2);
  const hades = out.find((x) => x.steamAppId === "1145360");
  assert.ok(hades);
  assert.equal(hades.offers.length, 2);
  assert.equal(hades.offers[0].storeName, "Epic Games Store");
  assert.equal(hades.offers[0].salePrice, 9.99);
  assert.equal(hades.offers[0].getUrl, "https://www.cheapshark.com/redirect?dealID=d_epic");
  assert.equal(hades.offers[1].storeName, "Steam");
  assert.equal(hades.lowestPrice, 7.49);
  assert.equal(hades.url, "https://www.cheapshark.com/redirect?dealID=d_epic");
});

test("parseItchRssItems parses official itch.io XML feed safely", () => {
  const xml = `
    <rss><channel>
      <item>
        <title><![CDATA[Pixel Quest]]></title>
        <link>https://dev.itch.io/pixel-quest</link>
        <guid>https://dev.itch.io/pixel-quest</guid>
        <description><![CDATA[<img src="https://img.itch.zone/cover.png" /> Fun free indie game]]></description>
      </item>
    </channel></rss>
  `;
  const items = parseItchRssItems(xml);
  assert.equal(items.length, 1);
  assert.equal(items[0].title, "Pixel Quest");
  assert.equal(items[0].sourceStore, "itch.io");
  assert.equal(items[0].thumbnail, "https://img.itch.zone/cover.png");
});

test("filterActiveAssetDrops excludes expired Fab/Unity offers", () => {
  const now = Date.parse("2026-12-29T12:00:00Z");
  const docs = [
    {
      name: "projects/p/databases/d/documents/assetDrops/expired_1",
      fields: {
        provider: { stringValue: "fab" },
        title: { stringValue: "Old Pack" },
        claimUrl: { stringValue: "https://www.fab.com/limited-time-free" },
        endsAt: { timestampValue: "2026-12-20T00:00:00Z" },
      },
    },
    {
      name: "projects/p/databases/d/documents/assetDrops/active_1",
      fields: {
        provider: { stringValue: "fab" },
        title: { stringValue: "Fresh Dungeon Kit" },
        claimUrl: { stringValue: "https://www.fab.com/listings/abc" },
        endsAt: { timestampValue: "2027-01-12T15:00:00Z" },
      },
    },
  ];
  const active = filterActiveAssetDrops(docs, now);
  assert.equal(active.length, 1);
  assert.equal(active[0].title, "Fresh Dungeon Kit");
});

test("resolveDeliveryStatus and deliveryFirestoreFields distinguish fcm_sent, db_only, and fcm_failed", () => {
  const ts = "2026-12-29T12:00:00.000Z";
  assert.equal(resolveDeliveryStatus({ sent: true, messageId: "projects/p/messages/1" }), "fcm_sent");
  assert.equal(
    resolveDeliveryStatus({ sent: false, reason: "FIREBASE_SERVICE_ACCOUNT_JSON not configured on server." }),
    "db_only"
  );
  assert.equal(resolveDeliveryStatus({ sent: false, reason: "FCM HTTP 403: forbidden" }), "fcm_failed");

  const sentFields = deliveryFirestoreFields({ sent: true, messageId: "projects/p/messages/42" }, ts);
  assert.equal(sentFields.deliveryStatus, "fcm_sent");
  assert.equal(sentFields.fields.fcmSent.booleanValue, true);
  assert.equal(sentFields.fields.fcmMessageId.stringValue, "projects/p/messages/42");
  assert.equal(sentFields.fields.fcmError, undefined);

  const failFields = deliveryFirestoreFields({ sent: false, reason: "FCM HTTP 401: invalid auth" }, ts);
  assert.equal(failFields.deliveryStatus, "fcm_failed");
  assert.equal(failFields.fields.fcmSent.booleanValue, false);
  assert.equal(failFields.fields.fcmError.stringValue, "FCM HTTP 401: invalid auth");
});
