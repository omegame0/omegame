import { resolveAllowedOrigin } from "./lib/security.mjs";

export const handler = async (event) => {
  const params = event.queryStringParameters || {};
  const client = params.client === "android" ? "android" : "web";
  const host = event.headers?.["x-forwarded-host"] || event.headers?.host || "";
  const proto = event.headers?.["x-forwarded-proto"] === "http" ? "http" : "https";
  const realm = resolveAllowedOrigin(host ? `${proto}://${host}` : "");
  const returnTo = `${realm}/.netlify/functions/auth-steam-callback?client=${encodeURIComponent(client)}`;

  const openIdParams = new URLSearchParams({
    "openid.ns": "http://specs.openid.net/auth/2.0",
    "openid.mode": "checkid_setup",
    "openid.return_to": returnTo,
    "openid.realm": realm,
    "openid.identity": "http://specs.openid.net/auth/2.0/identifier_select",
    "openid.claimed_id": "http://specs.openid.net/auth/2.0/identifier_select",
  });

  return {
    statusCode: 302,
    headers: {
      Location: `https://steamcommunity.com/openid/login?${openIdParams.toString()}`,
      "Cache-Control": "no-store",
    },
    body: "",
  };
};
