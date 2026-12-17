# Data safety declaration guidance

Fill Play Console > App content > Data safety with the answers below. They describe the code in this repository plus the server contract in `docs/api-contract.md`. Re-check them if you add any SDK (analytics, crash reporting, voice provider, ads), because SDK data collection counts as yours.

## Overview answers
| Question | Answer |
|---|---|
| Does your app collect or share any required user data types? | Yes |
| Is all user data encrypted in transit? | Yes (HTTPS only, cleartext blocked) |
| Do you provide a way for users to request that their data is deleted? | Yes: in app and at `{{DELETE_ACCOUNT_URL}}` |
| Data shared with third parties | None. Service providers acting on your behalf (hosting, SMS, voice, payments) are not "sharing" under Play's definitions |

## Data types collected
| Category > type | Collected | Optional? | Purpose | Processed ephemerally? |
|---|---|---|---|---|
| Personal info > Name | Yes | Required | App functionality, Account management | No |
| Personal info > Email address | Yes | Optional | Account management, Developer communications | No |
| Personal info > User IDs | Yes | Required | App functionality, Account management, Fraud prevention and security | No |
| Personal info > Phone number | Yes | Required | Account management, Fraud prevention and security | No |
| Personal info > Other info (date of birth, city, state, languages, interests) | Yes | Required (interests optional) | App functionality, Account management, Fraud prevention and security (age check) | No |
| Financial info > Purchase history | Yes | Required for purchases | App functionality, Account management | No |
| Financial info > Other financial info (listeners only: UPI ID, name on account, PAN, earnings and payouts) | Yes | Required only to withdraw earnings | App functionality, Account management, Fraud prevention and security | No |
| Photos and videos > Photos (profile photo, verification selfie, ID image) | Yes | Optional | App functionality, Fraud prevention and security | No |
| Audio > Voice or sound recordings (live call audio) | Yes | Required for calls | App functionality | Yes: streamed in real time, never stored |
| Messages > Other in-app messages (report details) | Yes | Optional | Fraud prevention and security | No |
| App activity > Other user-generated content (About me) | Yes | Optional | App functionality | No |
| App activity > App interactions (calls made, favourites, blocks) | Yes | Required | App functionality, Fraud prevention and security | No |
| Device or other IDs > Firebase Cloud Messaging token (push) | Yes | Required for incoming-call push | App functionality | No |
| App info and performance > Diagnostics (server error logs, app version, device model) | Yes | Required | App functionality, Fraud prevention and security | No |

## Not collected
Location (precise or approximate from the device), contacts, calendar, SMS or call logs, files and docs, health and fitness, web browsing, installed apps, advertising ID, race, religion, sexual orientation, political beliefs.

## Notes
- Payment card and UPI details are collected by Google Play (or the approved alternative billing provider), not by VoiceConnect, so they are not declared as collected by you.
- Firebase Cloud Messaging (v1.4.0) is used only to ring the phone for calls and send account notifications; Analytics is not included.
- PAN and UPI ID are visible only to admins handling payouts and are kept as long as tax law requires after the last payout.
- If you add Firebase Crashlytics or analytics, add "Crash logs" and "App interactions/Analytics" accordingly.
- Keep the in-app privacy policy, the public privacy policy and this form consistent; reviewers compare them.
