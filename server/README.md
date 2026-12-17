# VoiceConnect server

Kotlin (Ktor) API for the VoiceConnect app. It implements `docs/api-contract.md`, shares the business rules in `core/` with the app, stores data in Postgres, and also serves the public legal pages, the web account-deletion page and the `/admin` moderation panel.

## Run locally
```
./gradlew -p server test          # API tests (in-memory database)
OTP_TEST_MODE=true ./gradlew -p server run
```
Without `DATABASE_URL` it uses an in-memory database, so data is lost on restart.

## Deploy on Render (free to start)
1. Sign in to [Render](https://render.com) with GitHub and allow access to this repository.
2. New > Blueprint > pick this repository. Render reads `render.yaml` and creates the `voiceconnect-api` web service and the `voiceconnect-db` database.
3. When asked, fill in `AGORA_APP_ID` and `AGORA_APP_CERTIFICATE` (leave empty to test without audio). Leave the Firebase and reviewer values empty for now.
4. When it's live, copy the service URL (like `https://voiceconnect-api.onrender.com`). In GitHub: Settings > Secrets and variables > Actions > Variables > New variable `API_BASE_URL` = that URL + `/v1/`. The next CI build makes a live APK that talks to it.
5. The admin panel is at `<service URL>/admin`. Its password is the generated `ADMIN_TOKEN` (Render > voiceconnect-api > Environment).

Free plan limits: the service sleeps after 15 minutes without traffic (first request then takes about a minute), and the free database is deleted after 30 days. Move the database to a paid plan before real users join.

## Settings (environment variables)
| Name | Needed | What it does |
| --- | --- | --- |
| `DATABASE_URL` | Production | Postgres URL. Set by the blueprint |
| `ADMIN_TOKEN` | Production | Password for `/admin`, at least 16 characters |
| `OTP_TEST_MODE` | Testing only | `true` = every number logs in with 123456 and no SMS is sent. Must be `false` for real users |
| `MSG91_AUTH_KEY`, `MSG91_TEMPLATE_ID` | One SMS option | Sends login codes through MSG91 (needs India DLT registration) |
| `FIREBASE_PROJECT_ID` | Other SMS option | Accepts Firebase phone-login tokens at `POST /v1/auth/firebase` |
| `AGORA_APP_ID`, `AGORA_APP_CERTIFICATE` | For audio | Voice calls. Without them calls ring, connect and bill, but carry no sound |
| `PLAY_SERVICE_ACCOUNT_JSON` | Before selling chips | Google Play Developer API key used to verify purchases |
| `PLAY_TEST_MODE` | Testing only | Credits purchases without asking Google |
| `REVIEWER_MOBILE`, `REVIEWER_OTP` | Play review | A number that always accepts a fixed code, for Google's reviewers |
| `WELCOME_CHIPS` | Optional | Free chips at sign-up (default 10) |
| `DEFAULT_RATE_PER_MINUTE` | Optional | Chips per minute for new profiles (default 2); change per person in `/admin` |
| `AUTO_APPROVE` | Optional | `true` (default) = profiles go live at once; `false` = an admin approves each |
| `REQUIRE_VERIFIED_CALLERS` | Optional | `true` = "Verified users only" really requires a verified selfie |
| `FIREBASE_SERVICE_ACCOUNT_JSON` | For calls with the app closed | Firebase service-account key (Cloud Messaging). Rings listeners' phones by push. The app also needs the `FIREBASE_*` repository variables |
| `PAYOUT_PAISE_PER_CHIP` | Optional | What a listener earns per chip spent with them (default 40 = ₹0.40) |
| `MIN_PAYOUT_PAISE` | Optional | Smallest withdrawal (default 50000 = ₹500) |
| `REQUIRE_LISTENER_SELFIE` | Optional | `true` (default) = listeners are hidden until an admin approves their selfie |

The Play service account also needs "View financial data" so the server can read refunds (Voided Purchases API) and take those chips back.

## Paying listeners
Listeners ask to withdraw in the app (needs a verified ID, UPI ID and PAN). In `/admin` > Payouts, send each amount by UPI from the company account, then press **Mark paid** and enter the UTR. **Couldn't send** returns the amount to their balance.

## How a call works
1. Caller `POST /calls` → server checks account, blocks, privacy, presence, busy and balance, creates a RINGING call and returns an Agora token for uid 1.
2. The server pushes a high-priority `incoming_call` message (FCM) so the listener's phone rings even when the app is closed; while open, the app also polls `GET /calls/incoming` every 3 s. The listener sees the caller's verified status and past calls, then `POST /calls/{id}/accept` (token for uid 2) or `/decline`.
3. Both send `POST /calls/{id}/heartbeat`, which also returns the call's status.
4. Either side `POST /calls/{id}/end`. The server charges the caller from its own clock (answer to hang-up), capped by the balance, and credits the listener ₹0.40 per chip charged.
5. A sweeper every 10 s marks unanswered calls as missed after 45 s, ends calls whose apps stopped sending heartbeats, ends calls when chips run out, and completes account deletions after the 30-day grace period.
