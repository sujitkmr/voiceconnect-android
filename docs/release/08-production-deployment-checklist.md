# Production deployment checklist

## Must be done before the first production release
### Backend (not in this repository)
- [ ] Implement the API in `docs/api-contract.md` with HTTPS, rate limits on OTP (5 per hour per number), and server-side checks for every rule the app checks
- [ ] SMS OTP provider with DLT registration (India); OTP expiry 5 minutes; reviewer bypass number
- [ ] Choose and integrate a voice provider (WebRTC/LiveKit/Agora/100ms); replace `UnconfiguredCallEngine`; server issues short-lived call tokens; heartbeats so the server ends calls if the app dies
- [ ] Ledger with idempotent credits, per-minute settlement on call end, voided-purchase polling, daily reconciliation
- [ ] Moderation console: report queue by severity, verification review, actions (warn, hide, suspend, ban), audit log
- [ ] Storage for photos with encryption at rest; selfie/ID auto-delete 30 days after decision
- [ ] Account deletion job and web deletion endpoint
- [ ] Grievance officer appointed and published (IT Rules 2021)

### App configuration
- [ ] Set real URLs and support email in `app/build.gradle.kts` (`PRIVACY_POLICY_URL`, `TERMS_URL`, `DELETE_ACCOUNT_URL`, `SUPPORT_EMAIL`, `API_BASE_URL`)
- [ ] Replace `{{PLACEHOLDERS}}` in `app/src/main/assets/legal/*.md` and `docs/site/*.html`; legal review
- [ ] Create Play in-app products `chips_100`, `chips_200`, `chips_300`, `chips_400`, `chips_500` with matching prices (chips: 110, 240, 390, 600, 750)
- [ ] Commission the illustrated avatar set and app icon artwork (the build uses gradient initials as placeholders)
- [ ] Release signing with Play App Signing; upload key stored outside the repo

### Play Console
- [ ] App content: privacy policy URL, ads (none), app access (reviewer account), content rating, target audience 18+, Restrict Minor Access, Data safety, foreground service declaration, financial features (none)
- [ ] Store listing from `10-store-listing.md`; graphics per `11-store-graphics-requirements.md`
- [ ] Internal testing track, then closed testing. New personal developer accounts must run a closed test with at least 12 testers for 14 days before applying for production ([Play Console Help](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en))
- [ ] Pre-launch report reviewed; fix crashes and accessibility warnings

### Operations
- [ ] Crash reporting (if added, update Data safety)
- [ ] Alerts: OTP failures, call setup failure rate, purchase verification failures, reconciliation breaks, report queue age
- [ ] Support inbox monitored; moderation staffed before launch, with on-call for critical reports
- [ ] Staged rollout: 5% → 20% → 50% → 100%, watching Android vitals (ANR < 0.47%, crash < 1.09% user-perceived)

## Build commands
```
./gradlew :core:test
./gradlew :app:lintProdRelease :app:testProdReleaseUnitTest
./gradlew :app:bundleProdRelease
```
