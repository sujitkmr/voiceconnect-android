# VoiceConnect API contract (v1)

Base URL: `https://api.voiceconnect.example/v1/`. JSON over HTTPS. Authenticated calls send `Authorization: Bearer <token>`. Errors use HTTP status codes; the app maps 400/401/402/403/404/409/429/5xx to user messages. The Retrofit interface is `app/src/main/java/com/voiceconnect/app/data/remote/ApiService.kt`.

Every rule the app enforces must also be enforced here: age 18+, content screen, balance checks, blocks, rate limits.

## Auth
| Method | Path | Body | Returns | Server rules |
|---|---|---|---|---|
| POST | auth/otp/mobile | `{mobile}` | `OtpTicket` | 10-digit Indian number; 5 sends/hour/number, 20/hour/IP; reviewer number bypass |
| POST | auth/otp/mobile/verify | `{requestId, code}` | `AuthSession{userId, accessToken, isNewUser}` | 5 attempts per code; code expires in 5 min |
| POST | auth/otp/email | `{email}` | `OtpTicket` | |
| POST | auth/otp/email/verify | `{requestId, code}` | — | |
| POST | auth/logout | — | — | Revoke token |

## Profile
| Method | Path | Notes |
|---|---|---|
| GET | me | `MyProfile` |
| PUT | me/basics | `{fullName, dateOfBirth, city, state}`; reject under 18 and delete the partial account |
| PUT | me/details | `{languages, bio, interests}`; bio screened and queued for review |
| POST | me/avatar, me/verification/selfie, me/verification/id | multipart `file`, ≤ 8 MB, images only; strip EXIF |
| GET/PUT | me/privacy | `PrivacySettings` |
| POST | me/onboarding/complete | `{legalVersion, acceptedTerms, acceptedPrivacy, acceptedGuidelines}`; store consent with timestamp |
| POST / DELETE | me/deletion | Request / cancel deletion; returns `{requestId, scheduledForEpochMs}` |

## Discovery
| Method | Path | Notes |
|---|---|---|
| GET | profiles?q&language&favourites&online&cursor&limit | Cursor pagination, limit ≤ 50. Exclude blocked (both directions), hidden, suspended, unavailable and under-review profiles. Never return phone, email or DOB |
| GET | profiles/{id} | |
| PUT / DELETE | profiles/{id}/favourite | |

## Wallet
| Method | Path | Notes |
|---|---|---|
| GET | wallet | `{balanceChips}` |
| GET | wallet/catalog | `{packs[], promotions[], serverTimeEpochMs}`; product IDs must match Play Console |
| POST | wallet/purchases/play | `{productId, purchaseToken, orderId}`; verify with Play Developer API; credit once per token; return new balance |
| POST | wallet/purchases/alternative | `{productId, externalTransactionToken}`; only when user choice billing is enrolled; create PSP order; report to Google within 24 h |
| GET | wallet/transactions?cursor&limit | |

## Calls
| Method | Path | Notes |
|---|---|---|
| POST | calls | `{peerId}` → `CallTicket{callId, peerId, ratePerMinuteChips, balanceChips, graceSeconds, rtcToken}`. Check: both accounts active, not blocked, callee available and allows caller, balance ≥ 1 minute |
| POST | calls/{id}/end | `{connectedSeconds}` → `CallReceipt`. Server uses its own media-server timestamps, not the client's number, to charge |
| GET | calls?cursor&limit | History |

## Safety
| Method | Path | Notes |
|---|---|---|
| POST | reports | `{userId, reason, note, callId, alsoBlock}`; apply `ModerationPolicy` |
| GET | reports/mine | |
| PUT / DELETE | blocks/{id} | |
| GET | blocks | |

## Notifications
`GET notifications?cursor&limit`, `POST notifications/read-all`, `GET notifications/unread-count`.

## Public (no auth, for the web deletion page)
`POST public/deletion/otp {mobile}` → `{requestId}` (always 200 to avoid revealing which numbers have accounts); `POST public/deletion/confirm {requestId, code}` → `{scheduledForEpochMs}`.
