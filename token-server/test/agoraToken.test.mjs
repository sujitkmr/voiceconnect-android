// node --test token-server/test  — vectors from Agora's own AccessToken2 tests (AgoraIO/Tools).
import { test } from "node:test";
import { inflateSync } from "node:zlib";
import assert from "node:assert/strict";
import { rtcToken, rtmToken } from "../src/agoraToken.js";
import worker from "../src/worker.js";

// Deflate output can differ between zlib builds; Agora decompresses, so compare the decompressed token.
const payload = (t) => inflateSync(Buffer.from(t.slice(3), "base64")).toString("hex");
const same = (a, b) => assert.equal(payload(a), payload(b));

const appId = "970CA35de60c44645bbae8a215061b33";
const cert = "5CFd2fd1755d40ecb72977518be15d3b";
const channel = "7d72365eb983485397e3e3f9d460bdda";

test("rtc with uid", async () => {
  same(
    await rtcToken(appId, cert, channel, 600, "2882341273", 1111111, 1, [[1, 600]]),
    "007eJxTYBBbsMMnKq7p9Hf/HcIX5kce9b518kCiQgSr5Zrp4X1Tu6UUGCzNDZwdjU1TUs0Mkk1MzExMk5ISUy0SjQxNDcwMk4yN3b8IMEQwMTAwMoAwBIL4CgzmKeZGxmamqUmWFsYmFqbGluapxqnGaZYpJmYGSSkpiVwMRhYWRsYmhkbmxgDCaiTj",
  );
});

test("rtc any uid", async () => {
  same(
    await rtcToken(appId, cert, channel, 600, "", 1111111, 1, [[1, 600]]),
    "007eJxTYLhzZP08Lxa1Pg57+TcXb/3cZ3wi4V6kbpbOog0G2dOYk20UGCzNDZwdjU1TUs0Mkk1MzExMk5ISUy0SjQxNDcwMk4yN3b8IMEQwMTAwMoAwBIL4CgzmKeZGxmamqUmWFsYmFqbGluapxqnGaZYpJmYGSSkpiQwMADacImo=",
  );
});

test("rtm", async () => {
  same(
    await rtmToken(appId, cert, "test_user", 600, 1111111, 1),
    "007eJxTYOCdJftjyTM2zxW6Xhm/5T0j5LdcUt/xYVt48fb5Mp3PX9coMFiaGzg7GpumpJoZJJuYmJmYJiUlplokGhmaGpgZJhkbu38RYIhgYmBgZABhJiBmBPM5GUpSi0viS4tTiwBZVh6A",
  );
});

const env = { AGORA_APP_ID: appId, AGORA_APP_CERTIFICATE: cert };
const call = (path) => worker.fetch(new Request("https://x.dev" + path), env);

test("worker hands out tokens and rejects bad input", async () => {
  const ok = await call("/rtm?uid=abc123def456");
  assert.equal(ok.status, 200);
  const j = await ok.json();
  assert.ok(j.token.startsWith("007") && j.appId === appId && !JSON.stringify(j).includes(cert));
  assert.equal((await call("/rtc?channel=vc1to1abc123")).status, 200);
  assert.equal((await call("/rtc?channel=someoneelse")).status, 400);
  assert.equal((await call("/rtm?uid=bad%20id")).status, 400);
  assert.equal((await call("/nope")).status, 404);
  assert.equal((await worker.fetch(new Request("https://x.dev/rtm?uid=abc"), {})).status, 503);
});
