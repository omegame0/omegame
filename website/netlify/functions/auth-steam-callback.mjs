import { resolveAllowedOrigin } from "./lib/security.mjs";

const CLAIMED_ID_REGEX = /^https:\/\/steamcommunity\.com\/openid\/id\/(\d{15,20})$/i;

export const PRIVATE_PROFILE_HELP =
  "Your Steam Game details are private. Open Steam -> Profile -> Edit Profile -> Privacy Settings -> set 'My profile' to Public and 'Game details' to Public, then try again.";

export function extractSteamId64(claimedId) {
  if (!claimedId || typeof claimedId !== "string") return null;
  const match = claimedId.trim().match(CLAIMED_ID_REGEX);
  return match ? match[1] : null;
}

function redirectResult(client, queryObj) {
  const qs = new URLSearchParams(queryObj).toString();
  const target =
    client === "android"
      ? `omegame://steam-linked?${qs}`
      : `https://omegame.netlify.app/?${qs}#library`;
  return {
    statusCode: 302,
    headers: {
      Location: target,
      "Cache-Control": "no-store",
    },
    body: "",
  };
}

export const handler = async (event) => {
  const params = event.queryStringParameters || {};
  const client = params.client === "android" ? "android" : "web";

  if (params["openid.mode"] !== "id_res") {
    return redirectResult(client, {
      status: "error",
      reason: "Steam sign-in was cancelled or returned an invalid mode.",
    });
  }

  const returnTo = params["openid.return_to"];
  if (returnTo && typeof returnTo === "string") {
    let returnToOrigin = "";
    try {
      returnToOrigin = new URL(returnTo).origin;
    } catch {
      returnToOrigin = "";
    }
    if (!returnToOrigin || returnToOrigin !== resolveAllowedOrigin(returnToOrigin)) {
      return redirectResult(client, {
        status: "error",
        reason: "Steam OpenID return_to origin is not allowed.",
      });
    }
  }

  // 1) Verify OpenID assertion directly with Steam on the server
  const verifyParams = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (key.startsWith("openid.") && typeof value === "string") {
      verifyParams.set(key, value);
    }
  }
  verifyParams.set("openid.mode", "check_authentication");

  let isValid = false;
  try {
    const verifyResp = await fetch("https://steamcommunity.com/openid/login", {
      method: "POST",
      headers: { "Content-Type": "application/x-www-form-urlencoded" },
      body: verifyParams.toString(),
      signal: AbortSignal.timeout(12_000),
    });
    const verifyText = await verifyResp.text();
    isValid = /is_valid\s*:\s*true/i.test(verifyText);
  } catch {
    return redirectResult(client, {
      status: "error",
      reason: "Could not verify Steam OpenID response. Please try again.",
    });
  }

  if (!isValid) {
    return redirectResult(client, {
      status: "error",
      reason: "Steam OpenID verification failed. Please retry sign-in.",
    });
  }

  const steamId64 = extractSteamId64(params["openid.claimed_id"]);
  if (!steamId64) {
    return redirectResult(client, {
      status: "error",
      reason: "Steam did not return a valid 64-bit Steam ID.",
    });
  }

  // 2) Optionally check GetOwnedGames server-side using process.env.STEAM_WEB_API_KEY
  const apiKey = process.env.STEAM_WEB_API_KEY;
  if (!apiKey) {
    // Still return verified SteamID64 so the client can complete public sync or ask admin to set server key
    return redirectResult(client, {
      status: "verified",
      steamId64,
      note: "Server Steam Web API key is not configured yet; verified SteamID64 returned.",
    });
  }

  try {
    const gamesUrl =
      `https://api.steampowered.com/IPlayerService/GetOwnedGames/v1/` +
      `?key=${encodeURIComponent(apiKey)}&steamid=${encodeURIComponent(steamId64)}` +
      `&include_appinfo=1&include_played_free_games=1&format=json`;
    const gamesResp = await fetch(gamesUrl, { signal: AbortSignal.timeout(12_000) });
    if (!gamesResp.ok) {
      return redirectResult(client, {
        status: "verified",
        steamId64,
        warning: `Steam API returned HTTP ${gamesResp.status}.`,
      });
    }
    const data = await gamesResp.json();
    const games = data?.response?.games;
    if (!Array.isArray(games) || games.length === 0) {
      return redirectResult(client, {
        status: "private",
        steamId64,
        reason: PRIVATE_PROFILE_HELP,
      });
    }

    return redirectResult(client, {
      status: "ok",
      steamId64,
      gameCount: String(games.length),
    });
  } catch {
    return redirectResult(client, {
      status: "verified",
      steamId64,
      warning: "Network error reaching Steam GetOwnedGames.",
    });
  }
};
