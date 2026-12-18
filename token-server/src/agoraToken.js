// Agora AccessToken2 ("007") builder for Signaling (RTM) and Voice (RTC), ported from Agora's open-source
// token tools. Runs on Cloudflare Workers (Web Crypto + CompressionStream) and on Node 18+ for tests.

const RTC = 1;
const RTM = 2;

class Buf {
  constructor() { this.parts = []; }
  u16(v) { const b = new Uint8Array(2); new DataView(b.buffer).setUint16(0, v, true); this.parts.push(b); return this; }
  u32(v) { const b = new Uint8Array(4); new DataView(b.buffer).setUint32(0, v >>> 0, true); this.parts.push(b); return this; }
  bytes(b) { this.u16(b.length); this.parts.push(b); return this; }
  str(s) { return this.bytes(new TextEncoder().encode(s)); }
  raw(b) { this.parts.push(b); return this; }
  service(type, privileges) {
    this.u16(type).u16(privileges.length);
    for (const [k, v] of [...privileges].sort((a, b) => a[0] - b[0])) this.u16(k).u32(v);
    return this;
  }
  out() {
    const n = this.parts.reduce((a, p) => a + p.length, 0);
    const r = new Uint8Array(n);
    let o = 0;
    for (const p of this.parts) { r.set(p, o); o += p.length; }
    return r;
  }
}

async function hmac(key, msg) {
  const k = await crypto.subtle.importKey("raw", key, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return new Uint8Array(await crypto.subtle.sign("HMAC", k, msg));
}

async function deflate(data) {
  const stream = new Blob([data]).stream().pipeThrough(new CompressionStream("deflate"));
  return new Uint8Array(await new Response(stream).arrayBuffer());
}

function base64(bytes) {
  let s = "";
  for (const b of bytes) s += String.fromCharCode(b);
  return btoa(s);
}

async function build(appId, cert, expire, issueTs, salt, writeService) {
  const body = new Buf().str(appId).u32(issueTs).u32(expire).u32(salt).u16(1);
  writeService(body);
  const bodyBytes = body.out();
  const enc = new TextEncoder();
  const signingKey = await hmac(new Buf().u32(salt).out(), await hmac(new Buf().u32(issueTs).out(), enc.encode(cert)));
  const signature = await hmac(signingKey, bodyBytes);
  return "007" + base64(await deflate(new Buf().bytes(signature).raw(bodyBytes).out()));
}

const now = () => Math.floor(Date.now() / 1000);
const randomSalt = () => 1 + Math.floor(Math.random() * 99999999);

/** Voice token: join + publish audio for one channel, any uid (""). */
export function rtcToken(appId, cert, channel, expire = 3600, uid = "", issueTs = now(), salt = randomSalt(), privileges = null) {
  const p = privileges ?? [[1, expire], [2, expire], [3, expire], [4, expire]];
  return build(appId, cert, expire, issueTs, salt, (b) => b.service(RTC, p).str(channel).str(uid));
}

/** Signaling login token for one user ID. */
export function rtmToken(appId, cert, userId, expire = 86400, issueTs = now(), salt = randomSalt()) {
  return build(appId, cert, expire, issueTs, salt, (b) => b.service(RTM, [[1, expire]]).str(userId));
}
