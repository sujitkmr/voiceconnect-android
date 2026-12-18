// VoiceConnect token server (Cloudflare Worker). Keeps the Agora App Certificate off the phones.
//   GET /rtm?uid=<phone id>        -> { appId, token }  Signaling login, 24 h
//   GET /rtc?channel=vc1to1<call>  -> { appId, token }  Voice for one call channel, 1 h
//   GET /health                    -> ok
// Secrets (wrangler secret put / CI): AGORA_APP_ID, AGORA_APP_CERTIFICATE.
import { rtcToken, rtmToken } from "./agoraToken.js";

const ID = /^[A-Za-z0-9]{6,64}$/;
const CHANNEL = /^vc1to1[A-Za-z0-9]{4,40}$/;

const json = (status, body) => new Response(JSON.stringify(body), {
  status,
  headers: { "content-type": "application/json", "cache-control": "no-store" },
});

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/health") return new Response("ok");
    const appId = env.AGORA_APP_ID;
    const cert = env.AGORA_APP_CERTIFICATE;
    if (!appId || !cert) return json(503, { error: "Token server is not configured" });
    if (request.method !== "GET") return json(405, { error: "GET only" });

    if (url.pathname === "/rtm") {
      const uid = url.searchParams.get("uid") ?? "";
      if (!ID.test(uid)) return json(400, { error: "Bad uid" });
      return json(200, { appId, token: await rtmToken(appId, cert, uid), expiresIn: 86400 });
    }
    if (url.pathname === "/rtc") {
      const channel = url.searchParams.get("channel") ?? "";
      if (!CHANNEL.test(channel)) return json(400, { error: "Bad channel" });
      return json(200, { appId, token: await rtcToken(appId, cert, channel), expiresIn: 3600 });
    }
    return json(404, { error: "Not found" });
  },
};
