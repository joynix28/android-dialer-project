---
name: france-carrier-ux
description: French numbering, prices, emergency and help lines, cold-call ranges, dual SIM labels and operator menus in the Téléphone app. Use when touching core/PhoneNumbers.kt, core/FrenchNumbers.kt, core/Countries.kt, spam/SpamPacks.kt, spam/Sources.kt, data/Sims.kt or system/Device.kt.
---

# France, numbers and operators

## Numbers

- `+33 6 12…`, `0033 6 12…` and `06 12…` are one number: compare with `PhoneNumbers.same`, store with `PhoneNumbers.key`, show with `Labels.number`. The country is that of the SIM, not of the network, so it still works abroad.
- French numbers are shown in pairs. The user may prefer the international form, or the number as saved.
- Overseas departments have their own prefixes and share the French cold-call rules.

## Prices and services (`core/FrenchNumbers.kt`)

- 0800 to 0805 free, 0806 to 0809 ordinary price, 081, 082, 089 and 118 xyz surcharged, 3xyz unknown: say "may be". Prices are the regulator's maximum, VAT included.
- Only numbers that can cost three euros or more ask a question before calling. Never frighten anybody about their bank.
- 15, 17, 18, 112, 114, 115, 119, 196, 3114, 3919 and the others show their name while they are typed. They are never confirmed, blocked, recorded or given to the assistant.

## Cold calls

- Ranges come from the Arcep numbering plan. `Sources.arcep()` refreshes them every day from open data and refuses a file that no longer looks like a list of prefixes.
- Saracroche's community lists are reserved for its own app. Never copy them or go around its key. The app detects Saracroche and explains how to run both.
- Reporting: 33700, by a text message the user reads and sends.

## SIM cards

- Name and colour of each SIM are the ones chosen in Android. A badge carries the number of the slot, not only a colour.
- With one SIM, nothing mentions SIM cards.

## Operator and manufacturer pages (`system/Device.kt`)

- No page exists everywhere. Give a list of candidates to `Device.openFirst`, ending with a page that always exists, and tell the user what to look for when only that one opened.
- Trying to open is the only reliable question: some systems hide pages from the package manager, others list pages that refuse to open.
- Calling over Wi-Fi and 4G can be switched in the app only through Shizuku (`system/Ims.kt`). The phone may still refuse: read the value back.
