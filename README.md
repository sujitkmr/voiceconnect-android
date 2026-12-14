# VoiceConnect (Android)

Native Android app in Kotlin and Jetpack Compose for voice calls between verified adults, built from the supplied reference designs, with the Google Play pre-release document set.

> Status: client app and business logic are written; core logic is unit tested (41/41). The Android module has not been compiled in the authoring environment (no access to Google's Maven); run the CI workflow or open in Android Studio to build. A backend implementing `docs/api-contract.md` and a voice provider are required before production. The app has not been submitted to or approved by Google Play.

## Modules
| Module | What it holds |
|---|---|
| `core` | Pure Kotlin: models, age policy, validators, content screen, moderation policy, chip catalogue and honest offers, call metering, chip ledger, reconciliation. JVM unit tests |
| `app` | Compose UI, navigation, Play Billing, call service, data layer with `demo` (in-memory) and `prod` (Retrofit) flavours |

## Tech
Kotlin 2.4.21 · AGP 9.5.3 (built-in Kotlin) · Gradle 9.9.4 · compileSdk/targetSdk 36 · minSdk 26 · Compose BOM 2026.12.00 · Material 3 · Navigation (type-safe) · Paging 3 · Coil 3 · Retrofit 3 + kotlinx.serialization · DataStore · Play Billing 9.2.1. No DI framework or annotation processing, for fast builds and start-up.

## Run
```
./gradlew :core:test                 # business logic tests
./gradlew :app:installDemoDebug      # demo build: fictional profiles, any valid mobile, OTP 123456
./gradlew :app:bundleProdRelease     # production bundle (needs backend URL and signing)
```

## Design
See the UI specification doc (shared separately) and `docs/release/11-store-graphics-requirements.md`. Light lavender and purple theme, white cards, gradient headers, pill buttons; the call screen uses the dark purple-to-navy gradient from the references.

Deliberate changes from the references for Play policy: neutral "Home/Discover" instead of "Find Girls"/"Females"; chips-only balance; no "50% OFF"; bonus figures computed from real pack values; Report and Block everywhere; 18+ age gate first.

## Versions
What each version added is in [RELEASE_NOTES.md](RELEASE_NOTES.md). Add a section there with every version bump.

## Before release
Work through `docs/release/README.md`, especially the production deployment checklist and the payment compliance checklist. UPI through India user choice billing stays off (`USER_CHOICE_BILLING_ENABLED = false`) until Google approves enrolment; UPI is already available inside Google Play's own checkout.

## Layout
```
app/src/main/java/com/voiceconnect/app/
  billing/        Play Billing + user choice billing
  call/           CallEngine interface, demo engine, foreground CallService
  data/           repositories, demo backend, Retrofit backend, session store
  ui/components/  reusable Compose components
  ui/onboarding/  welcome, age gate, mobile, OTP, email, details, verification, consent, all set
  ui/home, call, history, wallet, safety, profile, notifications, navigation
app/src/main/assets/legal/   in-app legal texts
docs/release/    Play pre-release document set
docs/site/       public privacy, terms and account deletion pages
docs/api-contract.md
```
