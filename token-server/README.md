# VoiceConnect token server

Cloudflare Worker that signs Agora tokens, so the App Certificate never ships inside the APK.

- `GET /rtm?uid=<phone id>`: Signaling login token (24 h)
- `GET /rtc?channel=vc1to1<call id>`: Voice token for one call channel (1 h)
- `GET /health`

Tests: `node --test token-server/test/agoraToken.test.mjs` (vectors from Agora's own token tools).

CI deploys it on every push when the repository has the `CLOUDFLARE_API_TOKEN` secret
(Cloudflare: My Profile > API Tokens > "Edit Cloudflare Workers" template). It uses the
`AGORA_APP_CERTIFICATE` secret and the app's App ID, and passes the Worker URL into the app build.
