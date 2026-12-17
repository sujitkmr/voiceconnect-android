# VoiceConnect release notes

Newest first. APKs: `VC-v<version>-demo.apk` / `VC-v<version>-live.apk`.

## v1.4.2 (2026-12-17)
- Smaller demo APK: built for 64-bit phones only (about 35 MB smaller)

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
