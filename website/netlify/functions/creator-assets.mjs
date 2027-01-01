import crypto from "node:crypto";
import {
  countNotificationAudience,
  deleteFirestoreDoc,
  deliveryFirestoreFields,
  jsonResponse,
  requireAuthorizedJsonPost,
  safeHttpsUrl,
  sendFcmTopicBroadcast,
  writeFirestoreDoc,
} from "./lib/security.mjs";

const ALLOWED_PROVIDERS = new Set(["fab", "unity"]);

export const handler = async (event) => {
  const ctx = await requireAuthorizedJsonPost(
    event,
    ["creator"],
    "Only Creator (ID 0) can manage Fab/Unity asset batches."
  );
  if (ctx.response) return ctx.response;
  const { origin, verifiedAuth, body } = ctx;

  if (body.action === "delete") {
    const dropId = String(body.dropId || "").trim();
    if (!/^[a-zA-Z0-9_-]{1,128}$/.test(dropId)) {
      return jsonResponse(400, { error: "Invalid dropId." }, {}, origin);
    }
    try {
      await deleteFirestoreDoc("assetDrops", dropId, verifiedAuth.idToken);
      return jsonResponse(200, { ok: true, deleted: dropId }, {}, origin);
    } catch (err) {
      return jsonResponse(500, { error: err?.message || "Delete failed." }, {}, origin);
    }
  }

  const provider = ALLOWED_PROVIDERS.has(String(body.provider || "").toLowerCase())
    ? String(body.provider).toLowerCase()
    : "fab";
  const title = String(body.title || "").trim().slice(0, 140);
  const claimUrl = safeHttpsUrl(body.claimUrl);
  const imageUrl = body.imageUrl ? safeHttpsUrl(body.imageUrl) : "";
  const description = String(body.description || "").trim().slice(0, 600);
  const batchId = String(body.batchId || `${provider}_${new Date().toISOString().slice(0, 10)}`)
    .replace(/[^a-zA-Z0-9_-]/g, "")
    .slice(0, 64);

  if (!title) {
    return jsonResponse(400, { error: "Asset title is required." }, {}, origin);
  }
  if (!claimUrl) {
    return jsonResponse(400, { error: "Valid https:// claim URL is required." }, {}, origin);
  }
  if (body.imageUrl && !imageUrl) {
    return jsonResponse(400, { error: "Image URL must start with https://." }, {}, origin);
  }

  // Require a valid future end date within Firestore RFC3339 bounds so expired/invalid offers can never be published.
  const endsAtMs = body.endsAt ? Date.parse(String(body.endsAt)) : NaN;
  const maxValidEpochMs = Date.parse("9999-12-31T23:59:59.999Z");
  if (!Number.isFinite(endsAtMs) || endsAtMs <= Date.now() || endsAtMs > maxValidEpochMs) {
    return jsonResponse(400, { error: "End date must be a valid future date/time (year <= 9999)." }, {}, origin);
  }
  const endsAtIso = new Date(endsAtMs).toISOString();
  const nowIso = new Date(Date.now() - 2000).toISOString();
  const dropId = `${provider}_${Date.now()}_${crypto.randomBytes(2).toString("hex")}`;

  const fields = {
    provider: { stringValue: provider },
    title: { stringValue: title },
    claimUrl: { stringValue: claimUrl },
    imageUrl: { stringValue: imageUrl || "" },
    description: { stringValue: description },
    batchId: { stringValue: batchId || provider },
    endsAt: { timestampValue: endsAtIso },
    publishedBy: { stringValue: verifiedAuth.uid },
    publishedAt: { timestampValue: nowIso },
  };

  try {
    await writeFirestoreDoc("assetDrops", dropId, fields, verifiedAuth.idToken);

    let fcm = { sent: false, reason: "Notification skipped." };
    let deliveryStatus = null;
    let broadcastId = null;
    let audience = null;
    if (body.notify !== false) {
      const providerLabel = provider === "fab" ? "Fab Limited-Time Free" : "Unity Publisher of the Week";
      const notifTitle = `New ${providerLabel} asset!`;
      const notifMsg = `${title} is free until ${endsAtIso.slice(0, 10)}. Claim it now.`;
      broadcastId = `asset_${Date.now()}_${crypto.randomBytes(2).toString("hex")}`;
      [fcm, audience] = await Promise.all([
        sendFcmTopicBroadcast({
          broadcastId,
          type: "free_game",
          title: notifTitle,
          message: notifMsg,
          link: claimUrl,
        }),
        countNotificationAudience(verifiedAuth.idToken),
      ]);
      const delivery = deliveryFirestoreFields(fcm, nowIso, audience);
      deliveryStatus = delivery.deliveryStatus;
      await writeFirestoreDoc(
        "broadcasts",
        broadcastId,
        {
          type: { stringValue: "free_game" },
          title: { stringValue: notifTitle },
          message: { stringValue: notifMsg },
          link: { stringValue: claimUrl },
          senderUid: { stringValue: verifiedAuth.uid },
          senderRole: { stringValue: "creator" },
          createdAt: { timestampValue: nowIso },
          ...delivery.fields,
        },
        verifiedAuth.idToken
      );
    }

    return jsonResponse(
      200,
      {
        ok: true,
        dropId,
        provider,
        title,
        endsAt: endsAtIso,
        broadcastId,
        deliveryStatus,
        audience,
        fcm,
      },
      {},
      origin
    );
  } catch (err) {
    return jsonResponse(500, { error: err?.message || "Failed to publish asset offer." }, {}, origin);
  }
};
