# Google Play policy compliance checklist

Status as of 11 Dec 2026. "Built" means the app code implements it. "You" means an action for the developer account owner before submission. Nothing here means the app is approved; only Google's review decides that.

| # | Requirement | Where it is handled | Status |
|---|---|---|---|
| 1 | Privacy policy in the app and at a public URL | In app: Profile > Privacy Policy and onboarding consent (`assets/legal/privacy.md`). Public: host `docs/site/privacy.html` at `{{PRIVACY_POLICY_URL}}` and enter it in Play Console > App content > Privacy policy | Built; You: fill placeholders, host page |
| 2 | Accurate Data safety form | `02-data-safety-declaration.md` maps every data type the app sends to the server | You: enter in Play Console, re-check after any SDK change |
| 3 | In-app account deletion | Profile > Delete account (type DELETE, 30-day grace, retention explained) | Built; server must implement `POST /me/deletion` |
| 4 | External account deletion web page | `docs/site/delete-account.html`, enter URL in Data safety > Data deletion | You: host page and wire the form to support or the API |
| 5 | Secure handling of personal data | HTTPS only (network security config), no cleartext, backups disabled, only a revocable token on device, no contacts/location/SMS/ad ID | Built; server: encryption at rest, access logging |
| 6 | Age restriction and verification | Neutral 18+ age gate before any data is collected; server re-checks DOB; selfie review; Target audience set to 18+ only; consider Play Age Signals API (rolling out globally late 2026) | Built; You: set Target audience 18+, use Restrict Minor Access |
| 7 | Block and report | On every profile sheet, during calls (More menu) and on the call summary; Safety centre lists blocks and reports | Built |
| 8 | UGC moderation | Terms accepted before profile creation; objectionable content defined in Guidelines; client-side content screen on name and About me; server moderation queue with severity SLA (`ModerationPolicy`); profile text re-reviewed after edits | Built (client); You: staff the moderation queue before launch |
| 9 | Clear terms | `assets/legal/terms.md`, accepted at onboarding with version recorded | Built; You: legal review |
| 10 | Permissions with clear explanations | `05-permissions.md`; microphone asked only on first call with explanation; camera not requested (system camera intent); photos via Photo Picker | Built |
| 11 | No hidden functionality | Demo backend only in the `demo` flavour; `prod` has no debug menus or remote code; call engine fails visibly until a provider is configured | Built |
| 12 | No misleading promotional claims | "50% OFF" removed; bonus and promo figures computed from the catalog; promotions show end date; `PromoClaimValidator` tests reject the reference claims | Built |
| 13 | Payment disclosures | Rate shown on every card and before each call; per-minute rules on pre-call sheet and in Terms; chips have no cash value; refunds policy in app | Built |
| 14 | Reviewer demo account and instructions | `09-reviewer-access.md` | You: create the reviewer account on the server and enter it in App access |
| 15 | Target API level | `targetSdk = 36` (required for new apps since 31 Aug 2026); Play Billing Library 9.2.1 (8+ required) | Built |
| 16 | Content rating and store declarations | `03-content-rating-guidance.md`, `10-store-listing.md` | You: complete IARC questionnaire and declarations |
| 17 | Sexual content and compensated companionship | Paid calls must never be presented as companionship. Neutral labels ("Home", "Discover"), no gender filter, no "Find Girls", Guidelines ban sexual talk and money requests, call reports go to priority review | Built; You: keep store listing and marketing neutral |
| 18 | Financial features / money handling | Chips are consumable in-app products via Play Billing; no rupee wallet, no withdrawals, no cash-out | Built |
| 19 | Foreground service declaration | `microphone` FGS only during an active call; declare in Play Console > App content > Foreground services with a video of a call | You: declare and upload video |
| 20 | Families policy | Not designed for children; do not opt into Designed for Families | You |

Sources: [Developer Program Policy](https://support.google.com/googleplay/android-developer/answer/17190352?hl=en), [Inappropriate Content](https://support.google.com/googleplay/android-developer/answer/9878810?hl=en), [User Generated Content](https://support.google.com/googleplay/android-developer/answer/9876937?hl=en), [Account deletion requirements](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en), [Target API requirements](https://developer.android.com/google/play/requirements/target-sdk), [Age Signals API announcement](https://android-developers.googleblog.com/2026/07/google-play-age-signals-api-safer-experiences.html).
