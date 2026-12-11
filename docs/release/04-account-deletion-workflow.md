# Account deletion workflow

Google Play requires that users can start account deletion inside the app and from a web page, and that the Data safety form links that page ([requirements](https://support.google.com/googleplay/android-developer/answer/13327111?hl=en)).

## In the app
1. Profile > Delete account.
2. Screen lists what is deleted, what is kept and for how long, and that unused chips are lost.
3. User types DELETE and taps "Delete my account".
4. App calls `POST /me/deletion`; server returns a request ID and the date deletion completes (30 days).
5. App signs out and shows the completion date. The profile is hidden from discovery immediately.
6. Signing in again within 30 days and confirming cancels the request (`DELETE /me/deletion`).

## On the web (`docs/site/delete-account.html`)
1. User enters the mobile number on the account.
2. Server sends an OTP; user enters it (prevents deleting someone else's account).
3. Same deletion request is created as in the app; confirmation shown with the date.
4. Page also lists what is deleted and kept, and an email fallback ({{SUPPORT_EMAIL}}).

## Server job (day 30)
| Data | Action |
|---|---|
| Profile, photos, About me, languages, interests, favourites, blocks, settings | Hard delete |
| Verification selfie and ID images | Hard delete (already deleted 30 days after decision) |
| Phone number and email | Replace with a salted hash kept only to enforce bans for 1 year, then delete |
| Call and purchase records | Keep up to 8 years for tax law, de-linked from profile data |
| Reports and moderation decisions | Keep 1 year, then delete |
| Backups | Expire within 35 days by backup rotation |
| Voice provider, SMS provider logs | Covered by their retention (check contracts) |

## Test cases
- Delete from app, confirm profile disappears from another account's Home immediately.
- Delete from web without the app installed.
- Cancel within 30 days by logging in.
- Deleted user's purchase still appears in reconciliation and tax exports.
