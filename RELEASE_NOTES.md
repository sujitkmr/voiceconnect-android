# VoiceConnect release notes

Newest first. APKs: `VC-v<version>-demo.apk` / `VC-v<version>-live.apk`.

## v2.2.0 (2026-12-18) – profile choice and onboarding (VC-v2.2.0.apk)
- Phone OTP login first (Firebase); skipped until the Firebase project is connected
- Choose your profile: Male or Female cards with animated avatars
- Male: username + languages, avatar, Safety & Respect pledge, then Home
- Female: on-phone face check (no photo saved or uploaded), avatar, username + languages, pledge, then Home
- Pledge must be accepted; onboarding never repeats once finished, and resumes where it stopped
- 16 original illustrated avatars (no real photos anywhere); change avatar from Home
- Avatars and languages show on Home cards and call screens
- Calling unchanged; others see you only after setup
- New fixed signing key: uninstall the old app once, then future APKs update in place
- Light: avatars 128 KB, face check uses Android's built-in detector

## v2.1.0 (2026-12-18)
- App Certificate removed from the app: a small token server (Cloudflare Worker) signs Agora tokens
- Error card: App ID + Try again only

## v2.0.3 (2026-12-18) – STABLE (commit d38c7b4)
- Marked stable by the owner after two-phone calling worked on real phones
- "Invalid token" fixed: your App Certificate is built in, so the app connects on its own
- Error card has an App Certificate box as a fallback (saved on the phone)
- Clearer error messages (no more "Testing mode" advice)
- Fixed: voice didn't start after answering (Agora Signaling "lite" library)
- Fixed: crash right after answering a call
- Verified on two emulators: see each other, availability switch, decline, answer + voice connected, hang up, no answer / missed call

## v2.0.2 (2026-12-18)
- Works with your existing Agora App ID (project with tokens): the app makes its own tokens
- For testing only: the certificate is inside the APK

## v2.0.1 (2026-12-18)
- Smaller APK: unused code and resources removed (release build)

## v2.0.0 (2026-12-18) – fresh start: simple 1-to-1 calling (VC-v2.0.0.apk)
- New lean app, earlier features parked
- Opens straight onto one screen: no login, signup or setup
- You: your name (tap to change) and an "Available for calls" switch
- Other person: Available, In a call, Not taking calls or Offline, updated live
- Either phone can call and either can answer
- Calling (ringback), Incoming (ring + vibrate, Accept or Decline), Connected (timer, Mute, Speaker, Hang up), Ended (says why)
- No answer after 30 s; busy phones decline automatically; both calling at once joins one call
- Mic stays on with the screen off during a call
- Phones and tablets, portrait and landscape
- Only reachable while the app is open (no server or push)

## v1.5.0 (2026-12-17)
- Simple caller journey, modelled on the shared screenshots
- Login: one screen, +91 number, Get OTP; Google number picker fills it in one tap
- Home: ₹ balance with + at the top, Random Call, tabs (All, Star, Relationship, Marriage, Confidence...)
- Listener cards: Online / Busy / Offline, ₹/min, rating, languages, Call Now (straight to the call)
- Bottom bar for callers: Home and Recents only
- Recents: calls by date, live status, call button active only when online, "Online" filter
- Wallet: My Balance ₹, amounts ₹50 to ₹2,000, Add Balance; Transactions with Txn ID copy and Help
- Balance shown in ₹ everywhere (₹1 = 1 chip), so recharges and call charges are visible right away
- Ringing tone while a call connects, short beep when answered
- No extra talk time on any recharge
- Demo starts with ₹100
- Removed: emergency call section, Payments and Refunds policy page links
- Wallet and Safety now open from Profile

## v1.4.2 (2026-12-17)
- Smaller demo APK: built for 64-bit phones only (40 MB, was 64 MB)

## v1.4.1 (2026-12-17)
- Test APK: Profile > Voice test. Real calls between two phones over Agora, no server needed
- Private 6-digit room codes; each room holds 2 phones, a 3rd is muted and sent away (no cross-talk)
- Optional temporary-token field for Agora projects that need one

## v1.4.0 (2026-12-17)
- Anyone picks listener or caller at sign-up (not tied to gender)
- Listeners earn ₹0.40 per chip; Earnings tab, withdraw to UPI (ID + PAN needed)
- Phone rings for calls even when the app is closed, over the lock screen
- Listeners go live only after selfie approval
- Incoming call shows caller: verified, new member, past calls
- 3 unanswered calls in an hour to the same listener: no more rings that hour
- Rate calls 1-5 stars; ratings show on profiles
- "Problem with this call?" on summary and history; support can refund
- Google Play refunds take the chips back
- Favourites get "is available" alerts
- Slimmer header
- Admin: funnel, payouts, call problems
- Terms, privacy and Play docs updated
- Fixed: rare crash right after logout
- New emulator test runs caller + listener flows on every build

## v1.3.2 (2026-12-14)
- Offline dot and disabled +/- rate buttons now soft purple, not grey

## v1.3.1 (2026-12-14)
- Logo on start-up screen now on purple (was white on white)
- Disabled buttons (Send code, Verify) stay light purple, not grey
- Phone "dark mode for all apps" can no longer turn colours grey/white
- Dialogs, date picker and switches use the purple theme

## v1.3.0 (2026-12-14)
- Woman/man chosen at sign-up, locked after
- Women = listeners: receive calls, set own rate (1-20 chips/min)
- Men = speakers: see and call only women, recharge chips
- Recharge bonus: ≤₹100 +10%, ₹101-199 +15%, ₹200-299 +20%, ₹300-399 +30%, ₹400+ +50%
- Packs ₹100/200/300/400/500 = 110/240/390/600/750 chips
- Custom amount, minimum ₹101
- Billed per whole minute from answer, at her rate
- Warning at 2 minutes left; call ends at zero

## v1.2.0 (2026-12-11)
- Premium purple and gold look, new fonts
- Springy tap animation with haptics

## v1.1.1 (2026-12-11)
- Demo simulates chip purchases
- Clear message when Play can't sell
- Versioned APK names

## v1.1.0 (2026-12-11)
- Own API server with admin panel
- Real voice calls (Agora), incoming call screen
- Shorter sign-up
- Sign-out and login security fixes

## v1.0.0 (2026-12-11)
- Sign-up with mobile code, 18+ check
- Discovery, favourites, profiles
- Per-minute calls, history
- Wallet with Play chip packs
- Report, block, privacy, account deletion
- Legal pages and Play release docs
