# VoiceConnect release notes

Newest version first. Each delivered APK is named `VC-v<version>-demo.apk` (sample data) or `VC-v<version>-live.apk` (real server).

## v1.3.0 (2026-12-14)
- **Woman or man at sign-up.** Women are listeners, men are speakers. The choice is locked after sign-up. Accounts made earlier are asked once.
- **Male speaker flow.** Men see and call only women, recharge chips and get billed. Women don't browse or place calls; they set themselves available and receive calls. Listeners have no Wallet tab.
- **Listener sets her own rate** (1 to 20 chips per minute, default 3), at sign-up and any time from her Home screen.
- **Recharge bonus.** 1 chip = ₹1 plus extra talk time: up to ₹100 +10% (₹100 = 110 chips), ₹101–199 +15%, ₹200–299 +20%, ₹300–399 +30%, ₹400 and above +50%. Packs: ₹100, 200, 300, 400, 500.
- **Custom amount.** Speakers can type their own amount; it must be more than ₹100 (₹101 minimum, ₹10,000 maximum) and shows the chips it buys before paying. Works in the demo build; the live build needs UPI checkout switched on first (Google Play sells fixed packs only).
- **Billing by the whole minute** at the listener's rate, starting only when she answers. Never charged per second.
- **Low-balance warning when 2 minutes are left**, before and during the call; the call ends automatically when chips run out.
- Server: gender and rate stored per user, role rules enforced (only men call, only women receive), welcome chips for speakers only.

## v1.2.0 (2026-12-11)
- Premium look: deep purple and gold, Playfair Display titles and Manrope text.
- Springy press animation with a light haptic tap on buttons and cards.

## v1.1.1 (2026-12-11)
- Demo build simulates chip purchases so the wallet can be tried without paying.
- Clear message when Google Play can't sell (app not installed from Play).
- APK files named by version (VC-v1.1.1-demo.apk).

## v1.1.0 (2026-12-11)
- Own API server (Ktor) with admin panel, ready to deploy on Render.
- Real voice calls through Agora in the live build; incoming call screen.
- Shorter sign-up: Welcome, mobile number with one consent tick, code, About you.
- Fixed sign-out data leak and expired-login handling; login token encrypted on the phone.

## v1.0.0 (2026-12-11)
- First version: sign-up with mobile code and 18+ age check, profile and verification, discovery with search and language filter, favourites.
- Calls with per-minute chip billing, call history and summary.
- Wallet with Google Play chip packs and transaction history.
- Safety: report, block, community guidelines; privacy settings; account deletion.
- Legal pages and the Google Play release document set.
