# Payment compliance checklist

## What Google Play requires (checked 11 Dec 2026)
- Chips are digital goods consumed in the app, so they must be sold through **Google Play Billing**. A Razorpay-only or UPI-only checkout for chips is not allowed in a Play-distributed app.
- In **India**, Google offers **alternative billing (user choice billing)** for mobile and tablet users: Play Billing must stay available alongside the alternative, the developer enrols in Play Console, accepts the terms, certifies PCI DSS compliance, gives users a way to report fraudulent transactions, integrates the alternative billing APIs, and **reports each transaction to Google within 24 hours** through the API. The service fee on alternative-billing transactions is 4 percentage points lower than the Play Billing fee. ([Play Console Help: India billing](https://support.google.com/googleplay/android-developer/answer/13306652?hl=en), [Understanding user choice billing](https://support.google.com/googleplay/android-developer/answer/13821247?hl=en))
- Play Billing Library **8 or later** is required for new apps and updates since 31 Aug 2026; this app uses **9.2.1** ([deprecation FAQ](https://developer.android.com/google/play/billing/deprecation-faq)). `enableUserChoiceBilling()` and `UserChoiceBillingListener` remain supported ([release notes](https://developer.android.com/google/play/billing/release-notes)).
- UPI is already available inside Google Play's own checkout in India, so users can pay by UPI through Play Billing from day one, without the alternative billing programme.

## How the app is built
| Item | Implementation | Status |
|---|---|---|
| Play Billing for chip packs | `BillingManager`: consumable INAPP products `chips_100` … `chips_5000`, obfuscated account ID, pending purchase support | Built |
| Server verification | App sends purchase token; server calls Play Developer API `purchases.products.get`, checks state, product and account, then credits once per token | Server: to build |
| Consume after credit | App consumes only after the server confirms; unconsumed purchases are re-sent on next launch | Built |
| Idempotent crediting | `ChipLedger.creditPurchase` rejects duplicate references (unit tested) | Built (logic) |
| Refunds and voided purchases | Server polls Voided Purchases API daily and calls `reversePurchase`; balance may go negative and blocks calls | Logic built and tested; server job to build |
| User choice billing (UPI via alternative PSP) | `USER_CHOICE_BILLING_ENABLED` flag; listener sends external transaction token to server, which creates the PSP order and reports to Google within 24h | Built behind flag, **off** |
| Reconciliation | `Reconciliation.reconcile` finds missing credits, unknown credits, amount mismatches and unreversed refunds (unit tested) | Built (logic); server job to build |
| Transaction reporting to user | Wallet > Transactions shows purchases, call charges and refunds with order reference | Built |
| Price display | Play's localised price is shown when available; catalogue price as fallback | Built |
| Promotions | Only real, dated promotions are shown; the extra chips are added; claims validated in tests | Built |

## Before turning on UPI through alternative billing
- [ ] Confirm the app is eligible and enrol in Play Console > Alternative billing for India.
- [ ] Sign the alternative billing terms; choose PSP (e.g. Razorpay) and confirm it supports external transaction reporting fields you need.
- [ ] PCI DSS attestation from the PSP, and a fraud-report channel for users.
- [ ] Server reports every transaction (and refunds) with the external transaction token within 24 hours; alert on failures.
- [ ] Upload payment method logos in Play Console.
- [ ] Test in internal testing with licence testers; verify Play's choice screen appears and both paths credit chips once.
- [ ] Set `USER_CHOICE_BILLING_ENABLED = true` only in the release that ships after approval.

## Never
- Link out to a web checkout for chips outside the approved programme.
- Show a rupee balance or allow cash-out of chips.
- Show "% OFF" without a genuine prior price.
