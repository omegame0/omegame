import crypto from "node:crypto";

export const FIREBASE_PROJECT_ID =
  process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0287332820";
export const FIRESTORE_DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-lootpuls-132a008a-690d-498c-b44f-2a35a0e36cce";

const ALLOWED_ORIGINS = new Set([
  "https://omegame.netlify.app",
  "http://localhost:8888",
  "http://localhost:3000",
]);

let cachedCerts = { value: null, expiresAt: 0 };
let cachedSaToken = { value: null, expiresAt: 0 };

export function resolveAllowedOrigin(rawCandidate) {
  if (!rawCandidate || typeof rawCandidate !== "string") {
    return "https://omegame.netlify.app";
  }
  try {
    const parsed = new URL(rawCandidate.trim());
    if (ALLOWED_ORIGINS.has(parsed.origin)) return parsed.origin;
  } catch {
    // Fall through to default canonical origin.
  }
  return "https://omegame.netlify.app";
}

export function corsHeaders(origin) {
  const safeOrigin = ALLOWED_ORIGINS.has(origin) ? origin : "https://omegame.netlify.app";
  return {
    "Access-Control-Allow-Origin": safeOrigin,
    "Access-Control-Allow-Headers": "Authorization, Content-Type",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
    "Vary": "Origin",
  };
}

export function jsonResponse(statusCode, payload, extraHeaders = {}, origin = "") {
  return {
    statusCode,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "X-Content-Type-Options": "nosniff",
      ...corsHeaders(origin),
      ...extraHeaders,
    },
    body: JSON.stringify(payload),
  };
}

/**
 * Shared guard for privileged POST endpoints: handles CORS preflight, HTTP method check,
 * Firebase ID token verification, server-side Firestore role lookup, and JSON body parsing.
 */
export async function requireAuthorizedJsonPost(event, allowedRoles, deniedMessage) {
  const origin = event.headers?.origin || "";
  if (event.httpMethod === "OPTIONS") return { response: jsonResponse(204, {}, {}, origin) };
  if (event.httpMethod !== "POST") {
    return { response: jsonResponse(405, { error: "Method not allowed." }, {}, origin) };
  }

  let verifiedAuth;
  try {
    verifiedAuth = await verifyFirebaseIdToken(
      event.headers?.authorization || event.headers?.Authorization
    );
  } catch (err) {
    return { response: jsonResponse(401, { error: err?.message || "Unauthorized." }, {}, origin) };
  }

  let roleInfo;
  try {
    roleInfo = await fetchVerifiedUserRole(verifiedAuth);
  } catch (err) {
    return { response: jsonResponse(403, { error: err?.message || "Could not verify user role." }, {}, origin) };
  }

  if (!allowedRoles.includes(roleInfo.role)) {
    return { response: jsonResponse(403, { error: deniedMessage }, {}, origin) };
  }

  let body;
  try {
    body = JSON.parse(event.body || "{}");
  } catch {
    return { response: jsonResponse(400, { error: "Invalid JSON body." }, {}, origin) };
  }

  return { origin, verifiedAuth, roleInfo, body };
}

export function safeHttpsUrl(raw) {
  if (!raw || typeof raw !== "string") return null;
  const trimmed = raw.trim();
  if (!trimmed) return null;
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== "https:") return null;
    if (parsed.username || parsed.password) return null;
    return parsed.toString();
  } catch {
    return null;
  }
}

export function isAllowedApkUrl(raw) {
  const url = safeHttpsUrl(raw);
  if (!url) return false;
  try {
    const parsed = new URL(url);
    const host = parsed.hostname.toLowerCase();
    return (
      host === "github.com" ||
      host === "objects.githubusercontent.com" ||
      host === "raw.githubusercontent.com" ||
      host === "omegame.netlify.app"
    );
  } catch {
    return false;
  }
}

export function roleFromAccountNumber(accountNumber) {
  if (accountNumber === 0) return "creator";
  if (accountNumber === 1) return "admin";
  return "user";
}

function base64UrlDecode(segment) {
  const pad = "=".repeat((4 - (segment.length % 4)) % 4);
  return Buffer.from(segment.replace(/-/g, "+").replace(/_/g, "/") + pad, "base64");
}

async function fetchGoogleSecureTokenCerts() {
  const now = Date.now();
  if (cachedCerts.value && cachedCerts.expiresAt > now) {
    return cachedCerts.value;
  }
  const resp = await fetch(
    "https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com",
    { signal: AbortSignal.timeout(12_000) }
  );
  if (!resp.ok) throw new Error("Unable to fetch Firebase public verification certificates.");
  const certs = await resp.json();
  const maxAgeMatch = (resp.headers.get("cache-control") || "").match(/max-age=(\d+)/i);
  const ttlMs = (maxAgeMatch ? parseInt(maxAgeMatch[1], 10) : 3600) * 1000;
  cachedCerts = { value: certs, expiresAt: now + Math.max(60_000, ttlMs - 60_000) };
  return certs;
}

/**
 * Verifies a Firebase Auth ID token using Google's public x509 certificates.
 * Requires ZERO private keys or client API keys.
 */
export async function verifyFirebaseIdToken(authHeader, projectId = FIREBASE_PROJECT_ID) {
  if (!authHeader || typeof authHeader !== "string" || !authHeader.startsWith("Bearer ")) {
    throw new Error("Missing Bearer Firebase ID token.");
  }
  const token = authHeader.slice("Bearer ".length).trim();
  const parts = token.split(".");
  if (parts.length !== 3) throw new Error("Malformed Firebase ID token.");

  const header = JSON.parse(base64UrlDecode(parts[0]).toString("utf8"));
  const payload = JSON.parse(base64UrlDecode(parts[1]).toString("utf8"));
  const signature = base64UrlDecode(parts[2]);

  if (header.alg !== "RS256" || !header.kid) {
    throw new Error("Unsupported Firebase token algorithm.");
  }

  const nowSec = Math.floor(Date.now() / 1000);
  if (payload.aud !== projectId) throw new Error("Token audience mismatch.");
  if (payload.iss !== `https://securetoken.google.com/${projectId}`) {
    throw new Error("Token issuer mismatch.");
  }
  if (!payload.sub || typeof payload.sub !== "string") {
    throw new Error("Token subject missing.");
  }
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw new Error("Firebase ID token expired.");
  }

  const certs = await fetchGoogleSecureTokenCerts();
  const certPem = certs[header.kid];
  if (!certPem) throw new Error("Unknown Firebase signing key.");

  const verifier = crypto.createVerify("RSA-SHA256");
  verifier.update(`${parts[0]}.${parts[1]}`);
  verifier.end();
  if (!verifier.verify(certPem, signature)) {
    throw new Error("Invalid Firebase ID token signature.");
  }

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : null,
    idToken: token,
  };
}

/**
 * Fetches the authenticated user's accountNumber directly from Firestore on the server
 * using their verified session token (never trusting an ID sent from the client body).
 */
export async function fetchVerifiedUserRole(verifiedAuth) {
  const url =
    `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(FIREBASE_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(FIRESTORE_DATABASE_ID)}` +
    `/documents/users/${encodeURIComponent(verifiedAuth.uid)}`;

  const resp = await fetch(url, {
    headers: { Authorization: `Bearer ${verifiedAuth.idToken}` },
    signal: AbortSignal.timeout(12_000),
  });
  if (!resp.ok) {
    throw new Error(`Could not load user profile from Firestore (HTTP ${resp.status}).`);
  }
  const doc = await resp.json();
  const rawNum = doc?.fields?.accountNumber?.integerValue;
  const accountNumber = rawNum !== undefined && rawNum !== null ? parseInt(rawNum, 10) : -1;
  return {
    accountNumber,
    role: roleFromAccountNumber(accountNumber),
  };
}

function base64UrlEncode(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
}

async function getServiceAccountAccessToken() {
  const rawSa = process.env.FIREBASE_SERVICE_ACCOUNT_JSON;
  if (!rawSa) return null;

  const now = Date.now();
  if (cachedSaToken.value && cachedSaToken.expiresAt > now) {
    return cachedSaToken.value;
  }

  let sa;
  try {
    sa = JSON.parse(rawSa);
  } catch {
    throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON is not valid JSON.");
  }
  if (!sa?.client_email || !sa?.private_key) {
    throw new Error("FIREBASE_SERVICE_ACCOUNT_JSON is missing client_email or private_key.");
  }
  const nowSec = Math.floor(now / 1000);
  const jwtHeader = base64UrlEncode(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const jwtClaim = base64UrlEncode(
    JSON.stringify({
      iss: sa.client_email,
      scope:
        "https://www.googleapis.com/auth/firebase.messaging https://www.googleapis.com/auth/datastore",
      aud: "https://oauth2.googleapis.com/token",
      iat: nowSec,
      exp: nowSec + 3600,
    })
  );
  const signer = crypto.createSign("RSA-SHA256");
  signer.update(`${jwtHeader}.${jwtClaim}`);
  signer.end();
  const sig = signer
    .sign(sa.private_key)
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");

  const tokenResp = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${jwtHeader}.${jwtClaim}.${sig}`,
    }).toString(),
    signal: AbortSignal.timeout(12_000),
  });
  if (!tokenResp.ok) {
    throw new Error(`Service account OAuth failed (${tokenResp.status}).`);
  }
  const tokenData = await tokenResp.json();
  cachedSaToken = {
    value: tokenData.access_token,
    expiresAt: now + Math.max(60_000, ((tokenData.expires_in || 3600) - 120) * 1000),
  };
  return tokenData.access_token;
}

export async function writeFirestoreDoc(collectionPath, docId, fields, bearerToken) {
  const url =
    `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(FIREBASE_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(FIRESTORE_DATABASE_ID)}` +
    `/documents/${collectionPath}/${encodeURIComponent(docId)}`;

  const resp = await fetch(url, {
    method: "PATCH",
    headers: {
      Authorization: `Bearer ${bearerToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ fields }),
    signal: AbortSignal.timeout(12_000),
  });
  if (!resp.ok) {
    const errText = await resp.text();
    throw new Error(`Firestore write failed (${resp.status}): ${errText.slice(0, 200)}`);
  }
  return resp.json();
}

export async function deleteFirestoreDoc(collectionPath, docId, bearerToken) {
  const url =
    `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(FIREBASE_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(FIRESTORE_DATABASE_ID)}` +
    `/documents/${collectionPath}/${encodeURIComponent(docId)}`;

  const resp = await fetch(url, {
    method: "DELETE",
    headers: { Authorization: `Bearer ${bearerToken}` },
    signal: AbortSignal.timeout(12_000),
  });
  if (!resp.ok && resp.status !== 404) {
    const errText = await resp.text();
    throw new Error(`Firestore delete failed (${resp.status}): ${errText.slice(0, 200)}`);
  }
  return { deleted: true };
}

export async function listPublicFirestoreDocs(collectionPath) {
  const url =
    `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(FIREBASE_PROJECT_ID)}` +
    `/databases/${encodeURIComponent(FIRESTORE_DATABASE_ID)}` +
    `/documents/${collectionPath}?pageSize=100`;

  const resp = await fetch(url, { signal: AbortSignal.timeout(12_000) });
  if (!resp.ok) {
    throw new Error(`Firestore list failed (${resp.status}).`);
  }
  const json = await resp.json();
  return Array.isArray(json.documents) ? json.documents : [];
}

export function resolveDeliveryStatus(fcm) {
  if (fcm && fcm.sent === true) return "fcm_sent";
  const reason = String(fcm?.reason || "").toLowerCase();
  if (reason.includes("not configured")) return "db_only";
  return "fcm_failed";
}

export async function countNotificationAudience(idToken) {
  const token = idToken || (await getServiceAccountAccessToken());
  if (!token) return null;
  try {
    const baseUrl =
      `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(FIREBASE_PROJECT_ID)}` +
      `/databases/${encodeURIComponent(FIRESTORE_DATABASE_ID)}` +
      `/documents/notificationDevices?pageSize=300`;
    let totalUsers = 0;
    let subscribedUsers = 0;
    let enabledUsers = 0;
    let pageToken = "";
    for (let page = 0; page < 10; page++) {
      const url = pageToken
        ? `${baseUrl}&pageToken=${encodeURIComponent(pageToken)}`
        : baseUrl;
      const resp = await fetch(url, {
        headers: { Authorization: `Bearer ${token}` },
        signal: AbortSignal.timeout(10_000),
      });
      if (!resp.ok) return totalUsers > 0 ? { totalUsers, subscribedUsers, enabledUsers } : null;
      const json = await resp.json();
      const docs = Array.isArray(json.documents) ? json.documents : [];
      totalUsers += docs.length;
      for (const d of docs) {
        const f = d.fields || {};
        if (f.fcmTopicAll?.booleanValue === true) subscribedUsers++;
        if (f.notificationsEnabled?.booleanValue === true) enabledUsers++;
      }
      if (!json.nextPageToken || typeof json.nextPageToken !== "string") break;
      pageToken = json.nextPageToken;
    }
    return { totalUsers, subscribedUsers, enabledUsers };
  } catch {
    return null;
  }
}

export function deliveryFirestoreFields(fcm, timestampIso, audience = null) {
  const deliveryStatus = resolveDeliveryStatus(fcm);
  const out = {
    deliveryStatus: { stringValue: deliveryStatus },
    fcmSent: { booleanValue: Boolean(fcm?.sent) },
    updatedAt: { timestampValue: timestampIso },
  };
  if (fcm?.messageId) {
    out.fcmMessageId = { stringValue: String(fcm.messageId).slice(0, 200) };
  }
  if (!fcm?.sent && fcm?.reason) {
    out.fcmError = { stringValue: String(fcm.reason).slice(0, 500) };
  }
  if (audience && Number.isInteger(audience.totalUsers) && audience.totalUsers >= 0) {
    out.targetUserCount = { integerValue: String(audience.totalUsers) };
  }
  if (audience && Number.isInteger(audience.subscribedUsers) && audience.subscribedUsers >= 0) {
    out.subscribedCount = { integerValue: String(audience.subscribedUsers) };
  }
  return { deliveryStatus, fields: out };
}

export async function sendFcmTopicBroadcast({
  broadcastId,
  type,
  title,
  message,
  link,
  versionCode,
}) {
  const accessToken = await getServiceAccountAccessToken();
  if (!accessToken) {
    return { sent: false, reason: "FIREBASE_SERVICE_ACCOUNT_JSON not configured on server." };
  }
  const fcmUrl = `https://fcm.googleapis.com/v1/projects/${encodeURIComponent(FIREBASE_PROJECT_ID)}/messages:send`;
  const dataPayload = {
    type: String(type || "custom"),
    title: String(title || "omegame"),
    message: String(message || ""),
  };
  if (broadcastId) dataPayload.broadcastId = String(broadcastId);
  if (link) dataPayload.link = String(link);
  if (versionCode) dataPayload.versionCode = String(versionCode);

  const resp = await fetch(fcmUrl, {
    method: "POST",
    headers: {
      Authorization: `Bearer ${accessToken}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      message: {
        topic: "omegame_all",
        notification: {
          title: String(title).slice(0, 120),
          body: String(message).slice(0, 400),
        },
        data: dataPayload,
        android: {
          priority: "high",
          notification: { channel_id: "omegame_drops" },
        },
      },
    }),
    signal: AbortSignal.timeout(12_000),
  });
  if (!resp.ok) {
    const text = await resp.text();
    return { sent: false, reason: `FCM HTTP ${resp.status}: ${text.slice(0, 180)}` };
  }
  const json = await resp.json();
  return { sent: true, messageId: json.name || null };
}
