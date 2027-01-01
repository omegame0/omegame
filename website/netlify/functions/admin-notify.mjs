import crypto from "node:crypto";
import {
  countNotificationAudience,
  deliveryFirestoreFields,
  jsonResponse,
  requireAuthorizedJsonPost,
  safeHttpsUrl,
  sendFcmTopicBroadcast,
  writeFirestoreDoc,
} from "./lib/security.mjs";

const ALLOWED_TYPES = new Set(["new_update", "free_game", "custom"]);

export const handler = async (event) => {
  const ctx = await requireAuthorizedJsonPost(
    event,
    ["creator", "admin"],
    "Admin or Creator role required."
  );
  if (ctx.response) return ctx.response;
  const { origin, verifiedAuth, roleInfo, body } = ctx;

  const type = ALLOWED_TYPES.has(body.type) ? body.type : "custom";
  const title = String(body.title || "").trim().slice(0, 120);
  const message = String(body.message || "").trim().slice(0, 1000);
  const link = body.link ? safeHttpsUrl(body.link) : null;
  if (!title || !message) {
    return jsonResponse(400, { error: "Title and message are required." }, {}, origin);
  }
  if (body.link && !link) {
    return jsonResponse(400, { error: "Notification link must start with https://." }, {}, origin);
  }

  const broadcastId = `bc_${Date.now()}_${crypto.randomBytes(3).toString("hex")}`;
  const nowIso = new Date(Date.now() - 2000).toISOString();

  try {
    const [fcm, audience] = await Promise.all([
      sendFcmTopicBroadcast({ broadcastId, type, title, message, link }),
      countNotificationAudience(verifiedAuth.idToken),
    ]);
    const delivery = deliveryFirestoreFields(fcm, nowIso, audience);
    const fields = {
      type: { stringValue: type },
      title: { stringValue: title },
      message: { stringValue: message },
      senderUid: { stringValue: verifiedAuth.uid },
      senderRole: { stringValue: roleInfo.role },
      createdAt: { timestampValue: nowIso },
      ...delivery.fields,
    };
    if (link) fields.link = { stringValue: link };

    await writeFirestoreDoc("broadcasts", broadcastId, fields, verifiedAuth.idToken);
    return jsonResponse(
      200,
      {
        ok: true,
        broadcastId,
        role: roleInfo.role,
        deliveryStatus: delivery.deliveryStatus,
        audience,
        fcm,
      },
      {},
      origin
    );
  } catch (err) {
    return jsonResponse(500, { error: err?.message || "Failed to send notification." }, {}, origin);
  }
};
