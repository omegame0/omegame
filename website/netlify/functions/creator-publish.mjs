import crypto from "node:crypto";
import {
  countNotificationAudience,
  deliveryFirestoreFields,
  isAllowedApkUrl,
  jsonResponse,
  requireAuthorizedJsonPost,
  sendFcmTopicBroadcast,
  writeFirestoreDoc,
} from "./lib/security.mjs";

export const handler = async (event) => {
  const ctx = await requireAuthorizedJsonPost(
    event,
    ["creator"],
    "Only Creator (ID 0) can publish app updates."
  );
  if (ctx.response) return ctx.response;
  const { origin, verifiedAuth, body } = ctx;

  const rawCode = body.versionCode;
  const versionCode =
    typeof rawCode === "number" && Number.isInteger(rawCode)
      ? rawCode
      : typeof rawCode === "string" && /^\d+$/.test(rawCode.trim())
        ? Number.parseInt(rawCode.trim(), 10)
        : NaN;
  const versionName = String(body.versionName || "").trim().slice(0, 40);
  const apkUrl = String(body.apkUrl || "").trim();
  const changelog = String(body.changelog || "").trim().slice(0, 4000);

  if (!Number.isInteger(versionCode) || versionCode < 1 || versionCode > 1_000_000) {
    return jsonResponse(400, { error: "versionCode must be a positive integer." }, {}, origin);
  }
  if (!versionName) {
    return jsonResponse(400, { error: "versionName is required." }, {}, origin);
  }
  if (!isAllowedApkUrl(apkUrl)) {
    return jsonResponse(
      400,
      { error: "APK URL must be HTTPS on GitHub Releases, raw.githubusercontent.com, or omegame.netlify.app." },
      {},
      origin
    );
  }

  const nowIso = new Date(Date.now() - 2000).toISOString();
  const releaseFields = {
    versionCode: { integerValue: String(versionCode) },
    versionName: { stringValue: versionName },
    apkUrl: { stringValue: apkUrl },
    changelog: { stringValue: changelog || `Release ${versionName}` },
    publishedBy: { stringValue: verifiedAuth.uid },
    publishedAt: { timestampValue: nowIso },
  };

  try {
    await writeFirestoreDoc("appReleases", "latest", releaseFields, verifiedAuth.idToken);
    await writeFirestoreDoc("appReleases", `v_${versionCode}`, releaseFields, verifiedAuth.idToken);

    const broadcastId = `rel_${versionCode}_${crypto.randomBytes(2).toString("hex")}`;
    const title = `omegame v${versionName} is out!`;
    const message = changelog
      ? changelog.slice(0, 240)
      : "Tap to download and install the latest omegame update.";

    const [fcm, audience] = await Promise.all([
      sendFcmTopicBroadcast({
        broadcastId,
        type: "new_update",
        title,
        message,
        link: apkUrl,
        versionCode,
      }),
      countNotificationAudience(verifiedAuth.idToken),
    ]);
    const delivery = deliveryFirestoreFields(fcm, nowIso, audience);

    await writeFirestoreDoc(
      "broadcasts",
      broadcastId,
      {
        type: { stringValue: "new_update" },
        title: { stringValue: title },
        message: { stringValue: message },
        link: { stringValue: apkUrl },
        senderUid: { stringValue: verifiedAuth.uid },
        senderRole: { stringValue: "creator" },
        versionCode: { integerValue: String(versionCode) },
        createdAt: { timestampValue: nowIso },
        ...delivery.fields,
      },
      verifiedAuth.idToken
    );

    return jsonResponse(
      200,
      {
        ok: true,
        versionCode,
        versionName,
        apkUrl,
        broadcastId,
        deliveryStatus: delivery.deliveryStatus,
        audience,
        fcm,
      },
      {},
      origin
    );
  } catch (err) {
    return jsonResponse(500, { error: err?.message || "Failed to publish release." }, {}, origin);
  }
};
