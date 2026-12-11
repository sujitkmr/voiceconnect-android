# Reviewer demo account and testing instructions

Google reviewers cannot receive a live OTP and may be outside India, so the server must accept a fixed reviewer number and code from any location, permanently ([App access requirements](https://support.google.com/googleplay/android-developer/answer/15748846)).

## Server setup (before submission)
- Reviewer mobile number: `{{REVIEWER_MOBILE}}` (a 10-digit number you control, starting 6–9). OTP for this number only: `{{REVIEWER_OTP}}` (6 digits), never expires, works from any IP or country
- Pre-approved profile (onboarding complete, selfie verified) with **100 chips** topped up daily by a cron job
- A test profile **"VoiceConnect Test Line"** that is always online and auto-answers with a recorded message, rate 1 chip/min, so the reviewer can complete a call alone
- Second reviewer account `{{REVIEWER_MOBILE_2}}` / `{{REVIEWER_OTP_2}}`, reset nightly to unregistered
- Reviewer accounts are excluded from moderation auto-actions and from analytics

## Text to paste in Play Console > App content > App access
> All functionality requires sign-in. Use these credentials:
> Mobile number: {{REVIEWER_MOBILE}} (country code +91 is pre-filled)
> One-time code: {{REVIEWER_OTP}} (fixed for this account; no SMS is needed)
>
> Steps:
> 1. Open the app and tap "Log in".
> 2. Enter the mobile number, tap "Send OTP", enter the code, tap "Verify & Continue". The account opens on Home.
> 3. To test a call: tap "Call" on "VoiceConnect Test Line", review the cost sheet, tap "Start call", allow the microphone. The test line answers with a recorded message. End the call to see the charge summary.
> 4. Safety: on any profile, tap the card, then Report or Block. During a call, tap More for Report or Block. The Safety tab lists blocks and reports.
> 5. Purchases: Wallet tab, choose a pack, "Buy now" opens Google Play billing. The account already has 100 chips, so no purchase is needed to test calls.
> 6. Registration and account deletion: log out, then tap "Register with Mobile" and use the second account, {{REVIEWER_MOBILE_2}} with code {{REVIEWER_OTP_2}}. It is reset to an unregistered state every night, so you can complete registration (age gate, profile, verification, consent) and then delete it from the avatar (top right) > Delete account.

## Demo flavour
The `demo` build (`./gradlew :app:installDemoDebug`) runs entirely on device with fictional profiles and accepts any valid number with code 123456. It is for development and screenshots only and must not be uploaded to Play.
