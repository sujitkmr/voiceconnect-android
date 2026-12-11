# App testing report

Date: 11 Dec 2026 · Build: 1.0.0 (versionCode 1) · Commit: initial

## Summary
| Area | Result |
|---|---|
| Core business logic (`:core`, JVM) | **41 of 41 unit tests pass** on JDK 21, Kotlin 2.4.21, Gradle 9.9.4 |
| Kotlin syntax (all 50+ source files) | Parsed cleanly by ktlint 1.8.0; no parse errors (style findings only) |
| Android app compile (`:app`) | **Not run yet.** This build environment could not reach Google's Maven host (dl.google.com), so the Android Gradle Plugin and SDK could not be downloaded. The CI workflow in `.github/workflows/android.yml` compiles, lints and tests on GitHub |
| On-device testing | **Not run yet.** Plan below |

## Unit tests (pass)
| Suite | Tests | What it proves |
|---|---|---|
| AgePolicyTest | 7 | 18th birthday boundary, one day short is blocked, leap-day birthdays, future and >100-year dates rejected |
| ValidatorsTest | 6 | Indian mobile normalisation (+91, 0 prefix), OTP, email, names including Devanagari |
| ContentScreenTest | 5 | Blocks phone numbers (spaced too), emails, UPI IDs, links, social handles and solicitation terms; no false positive on "Sussex" |
| ModerationPolicyTest | 6 | Under-18 and threat reports escalate at once; 2 high-severity or 3 unique reporters hide a profile; repeat reports by one person don't stack; 24 h window |
| ChipCatalogTest | 7 | True bonus percentages per pack (16%, 20%, 26%); the reference "50% OFF" and "50% extra" claims are rejected; real promotions add the chips; Indian rupee formatting |
| CallMeterTest | 5 | 10 s free grace, per-started-minute charging, balance limits, last-minute warning, auto-end |
| ChipLedgerTest | 3 | Purchase credit is idempotent; call charges need balance; refund reverses purchase and promo chips |
| ReconciliationTest | 2 | Detects unreversed refunds, amount mismatches, credits unknown to the provider, and payments never credited |

One defect was found and fixed during testing: Hindi names such as "प्रिया" failed validation because vowel signs are combining marks. The name rule now accepts them.

## Device test plan (to run before release)
Devices: one low-end (2 GB RAM, Android 8/API 26), one mid-range (Android 13), one current (Android 16), one tablet or foldable.

| # | Scenario | Expected |
|---|---|---|
| 1 | Cold start, signed out | Splash then Welcome in under 1.5 s on mid-range |
| 2 | Age gate with a date 17 years ago | "Sorry, you can't use VoiceConnect"; nothing sent to server |
| 3 | Register: mobile, OTP, skip email, details, languages, skip verification, consent | Reaches All set; Home loads |
| 4 | About me containing a phone number or "whatsapp" | Blocked with a clear message |
| 5 | Home: scroll 100 profiles | No dropped frames visible; pages load 20 at a time; images don't flicker |
| 6 | Language filter and search | List updates after 300 ms; empty state when no match |
| 7 | Call with enough chips | Calling, Ringing, In call; timer and chips update; notification shows; screen off keeps call |
| 8 | Call with chips for 2 minutes | Warning at 1 minute left; call ends at the limit; summary shows correct charge |
| 9 | Deny microphone | Explanation screen; no crash |
| 10 | Report during call with "also block" | Call ends; profile disappears from Home |
| 11 | Buy smallest pack with a licence tester | Play sheet; chips credited once; transaction listed |
| 12 | Kill app after paying, before credit | On next launch chips are credited, not twice |
| 13 | Pending payment (test card "slow") | "Payment pending" message; chips arrive when it completes |
| 14 | Delete account | Completion date shown; signed out; profile hidden |
| 15 | Font size 200%, TalkBack on | Text wraps; all buttons have labels |
| 16 | Airplane mode on Home | Error state with retry |
| 17 | Rotate and resize on tablet | Content capped at 720 dp, no stretched forms |

## Performance checks to record
- Startup time (Android Studio > App startup, or `adb shell am start -W`)
- Jank on Home scroll (Macrobenchmark `FrameTimingMetric`)
- APK/AAB size after R8 (target under 15 MB download)
- Battery: 30-minute call with screen off, compare to a dialer call
