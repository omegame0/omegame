#!/usr/bin/env node
/**
 * Safe dry-run-by-default cleanup utility for trashed/legacy omegame Firestore records.
 * Kept under website/scripts/ (run locally — never deployed on GitHub Pages).
 *
 * Usage:
 *   FIREBASE_SERVICE_ACCOUNT_JSON='{"client_email":"...","private_key":"..."}' \
 *     node website/scripts/cleanup-firestore.mjs
 *   FIREBASE_SERVICE_ACCOUNT_JSON='...' node website/scripts/cleanup-firestore.mjs --confirm
 */
import crypto from "node:crypto";
import fs from "node:fs";
import { pathToFileURL } from "node:url";

const PROJECT_ID = process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0287332820";
const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-lootpuls-132a008a-690d-498c-b44f-2a35a0e36cce";

const LEGACY_TOKENS = ["gamerpower", "freetogame", "isthereanydeal"];

export function isLegacyAggregatorText(value) {
  const s = String(value || "").toLowerCase();
  return LEGACY_TOKENS.some((tok) => s.includes(tok));
}

export function classifyCleanupCandidate(collectionName, doc, nowMs = Date.now()) {
  const fields = doc?.fields || {};
  const id = String(doc?.name || "").split("/").pop() || "";

  if (collectionName === "assetDrops") {
    const endsRaw = fields.endsAt?.timestampValue;
    const endsMs = endsRaw ? Date.parse(endsRaw) : NaN;
    if (Number.isFinite(endsMs) && endsMs <= nowMs) {
      return { id, reason: "expired_asset_drop" };
    }
    const blob = [
      fields.title?.stringValue,
      fields.claimUrl?.stringValue,
      fields.description?.stringValue,
      fields.imageUrl?.stringValue,
    ].join(" ");
    if (isLegacyAggregatorText(blob)) {
      return { id, reason: "legacy_aggregator_asset" };
    }
  }

  if (collectionName === "broadcasts") {
    const blob = [
      fields.title?.stringValue,
      fields.message?.stringValue,
      fields.link?.stringValue,
    ].join(" ");
    if (isLegacyAggregatorText(blob)) {
      return { id, reason: "legacy_aggregator_broadcast" };
    }
  }

  return null;
}

function loadServiceAccount() {
  if (process.env.FIREBASE_SERVICE_ACCOUNT_JSON) {
    return JSON.parse(process.env.FIREBASE_SERVICE_ACCOUNT_JSON);
  }
  const credPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (credPath && fs.existsSync(credPath)) {
    return JSON.parse(fs.readFileSync(credPath, "utf8"));
  }
  throw new Error(
    "Set FIREBASE_SERVICE_ACCOUNT_JSON or GOOGLE_APPLICATION_CREDENTIALS before running this script."
  );
}

function base64Url(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
}

async function getAccessToken(sa) {
  const nowSec = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const claim = base64Url(
    JSON.stringify({
      iss: sa.client_email,
      scope: "https://www.googleapis.com/auth/datastore",
      aud: "https://oauth2.googleapis.com/token",
      iat: nowSec,
      exp: nowSec + 3600,
    })
  );
  const signer = crypto.createSign("RSA-SHA256");
  signer.update(`${header}.${claim}`);
  signer.end();
  const sig = base64Url(signer.sign(sa.private_key));
  const resp = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${header}.${claim}.${sig}`,
    }).toString(),
  });
  if (!resp.ok) throw new Error(`OAuth token request failed (HTTP ${resp.status})`);
  const data = await resp.json();
  return data.access_token;
}

async function listCollectionDocs(collectionName, token) {
  const base =
    `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(PROJECT_ID)}` +
    `/databases/${encodeURIComponent(DATABASE_ID)}/documents/${collectionName}?pageSize=300`;
  const all = [];
  let pageToken = "";
  while (true) {
    const url = pageToken ? `${base}&pageToken=${encodeURIComponent(pageToken)}` : base;
    const resp = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
    if (!resp.ok) throw new Error(`Failed listing ${collectionName} (HTTP ${resp.status})`);
    const data = await resp.json();
    if (Array.isArray(data.documents)) all.push(...data.documents);
    if (!data.nextPageToken) break;
    pageToken = data.nextPageToken;
  }
  return all;
}

async function deleteDocByName(docName, token) {
  const resp = await fetch(`https://firestore.googleapis.com/v1/${docName}`, {
    method: "DELETE",
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!resp.ok && resp.status !== 404) {
    throw new Error(`Failed deleting ${docName} (HTTP ${resp.status})`);
  }
}

async function main() {
  const confirm = process.argv.includes("--confirm");
  const sa = loadServiceAccount();
  const token = await getAccessToken(sa);
  const nowMs = Date.now();

  console.log(`Mode: ${confirm ? "DELETE (--confirm)" : "DRY RUN (no changes)"}`);
  console.log(`Database: ${PROJECT_ID} / ${DATABASE_ID}`);

  let totalCandidates = 0;
  let totalDeleted = 0;

  for (const col of ["assetDrops", "broadcasts"]) {
    const docs = await listCollectionDocs(col, token);
    const matches = [];
    for (const doc of docs) {
      const hit = classifyCleanupCandidate(col, doc, nowMs);
      if (hit) matches.push({ doc, ...hit });
    }
    totalCandidates += matches.length;
    console.log(`\n[${col}] scanned=${docs.length}, toDelete=${matches.length}`);
    for (const m of matches) {
      console.log(`  - ${m.id} (${m.reason})`);
      if (confirm) {
        await deleteDocByName(m.doc.name, token);
        totalDeleted++;
      }
    }
  }

  // Audit reserved roles (read-only — never auto-deletes user profiles).
  const users = await listCollectionDocs("users", token);
  const privileged = users.filter((d) => {
    const raw = d?.fields?.accountNumber?.integerValue;
    return raw === "0" || raw === "1";
  });
  console.log(`\n[users] scanned=${users.length}, reserved_role_holders=${privileged.length}`);
  for (const u of privileged) {
    const uid = String(u.name || "").split("/").pop();
    const num = u.fields?.accountNumber?.integerValue;
    const email = u.fields?.ownerEmail?.stringValue || u.fields?.email?.stringValue || "(no email)";
    console.log(`  ! uid=${uid} accountNumber=${num} email=${email}`);
  }

  console.log(
    confirm
      ? `\nDone. Deleted ${totalDeleted} of ${totalCandidates} trashed documents.`
      : `\nDry run complete. Found ${totalCandidates} trashed documents. Re-run with --confirm to delete them.`
  );
}

if (import.meta.url === pathToFileURL(process.argv[1] || "").href) {
  main().catch((err) => {
    console.error(`Cleanup failed: ${err.message}`);
    process.exitCode = 1;
  });
}
