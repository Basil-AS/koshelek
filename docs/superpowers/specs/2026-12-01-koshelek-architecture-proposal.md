# Koshelek: architecture and UX proposal

**Status: review draft — not approved for implementation.** This proposal follows the current repo requirements and the static APK/analogue research. It assumes option 2: local-first wallet with isolated integrations only where the issuer exposes an authorized, supportable interface. No app implementation is included.

## Decision summary

Build one native Android app with a reliable offline card wallet as its complete baseline. Keep card data, retailer accounts, code snapshots, and checkout actions as distinct domain concepts. Add retailer integrations through a narrow capability contract, one at a time, only after an official API/SDK or explicit permission is established. Unsupported merchants remain useful as manually added cards and can link to their official app.

Do not implement private endpoints discovered in APKs as an integration strategy. Client call paths prove what a particular app version attempts; they do not prove an external contract, permission, or cashier acceptance. Static research found several dynamic code paths, but only the VkusVill APK gave a distinct call path resembling scanning a cashier QR (`qr/getQRMobile/`, response model `CashBox`). Even that does not establish a public contract or full transaction semantics. See [static verification](../../../research/verification-2026-12-01.md).

## Product boundary

### First usable release

- Add any store card by camera scan or manual entry.
- Preserve the exact barcode payload and selected symbology; card number and display code may differ.
- Search, favorite, archive, edit, and display a card quickly at checkout.
- Work offline for all manually stored static cards.
- Offer encrypted export/import with atomic restore; never export retailer sessions by default.
- Make dynamic-code and cashier-scan capabilities visible only when an authorized adapter provides them.

### Explicitly outside the baseline

- No account or service operated by Koshelek, cloud sync, ads, analytics, payment processing, or bonus redemption.
- No generic “login to every store” feature and no plugin downloaded at runtime.
- No attempt to recreate proprietary signatures, TOTP secrets, device identity, anti-abuse flows, purchase confirmation, or cashier responses.
- No promise that a cached dynamic code is accepted offline. Show its source and validity state; suppress it when known expired or explicitly offline-ineligible.

## Architecture

```text
Compose UI
  ├─ Wallet / Add / Card detail / Checkout scan / Settings
  └─ ViewModels → use cases → domain contracts
                         ├─ CardRepository → Room (local wallet)
                         ├─ CodeSnapshotRepository → encrypted local values + validity metadata
                         ├─ SessionRepository → Keystore-wrapped secrets, per issuer
                         └─ IssuerAdapterRegistry → explicitly registered adapters
                                  ├─ documented API/official SDK adapters only
                                  └─ unavailable capability → open official issuer app

CameraX → barcode decoder → Add-card scan OR separate cashier-QR intake flow
ZXing encoder → render stored static payload as the selected symbology
```

Use a single Android application module initially, with clear package boundaries (`wallet`, `scanner`, `codes`, `issuer`, `backup`, `security`). This keeps the build and release surface small. Extract a module only when a second independent implementation or build boundary justifies it.

### Domain model

- **LoyaltyCard:** stable local ID, merchant label/brand, exact payload reference, symbology, display name, optional card number, notes, favorite/order/archive state, created/updated timestamps. The payload is opaque; do not normalize away leading zeroes, case, or format-specific data.
- **RetailerAccount:** issuer identity, signed-in/out/reauth-required state, and secret references. Account identity is not the card number.
- **CodeSnapshot:** opaque code value, issuer/source, retrieved time, optional server-provided expiry, declared offline eligibility, and state. A refresh cadence is not expiry. A code without verified expiry is “expiry unknown”, not “always valid”.
- **CheckoutScan:** input QR bytes, scanner time, detected format, and selected issuer context. It is an inbound request, not a payment, loyalty-card display, product lookup, receipt, or order QR. It can be submitted only through a matching authorized adapter and only after a clear user confirmation step.
- **IssuerCapabilities:** explicit booleans/operations such as `getDynamicCode`, `refreshSession`, `scanCashierCode`, and `openOfficialApp`. Do not infer one capability from another.

An issuer adapter should expose typed operations and typed errors (network unavailable, sign-in required, issuer unavailable, unsupported QR, expired request, user cancelled). It must not expose arbitrary HTTP calls to UI code. The app registers only adapters shipped in the reviewed build; no remote code execution or arbitrary URL/API configuration.

### Data and storage

- Room/SQLite for structured cards, ordering, merchant metadata, and snapshots. Keep database schema migrations explicit. Avoid storing rendered barcode images; generate them from the exact payload.
- Encrypt sensitive values at rest with a data key protected by Android Keystore. Keep secrets and sensitive payloads out of logs, crash reports, clipboard, and Android backups. Use Android backup/data-extraction rules to exclude app-private wallet/session data unless the user performs explicit export.
- Store token/session material separately from ordinary card fields, partitioned by issuer. Delete it on logout/revoke; losing or invalidating one issuer session must not block local cards or other integrations.
- Export a versioned archive encrypted with authenticated encryption and a password-based KDF. The exact KDF/library and parameters are a pre-release security decision based on an actively supported implementation, Android compatibility, and documented resource limits. Import validates format/size/KDF bounds and decrypts into temporary state, then commits atomically. No passwords, sessions, or device-bound tokens in archive v1.
- Never log code values, card numbers, tokens, cookies, QR contents, or decrypted archive data.

## Security and privacy controls

- Request camera permission only when scanning; manual entry remains available after denial.
- Do not request contacts, location, phone state, NFC, or broad media permissions for baseline card storage/scanning.
- Keep network access in the app only if an enabled, reviewed issuer adapter needs it. Static wallet and scanner remain usable without connectivity or GMS.
- Use HTTPS for authorized issuer integrations and the issuer's supported login/session mechanism; do not inject certificates, bypass pinning, impersonate clients, or scrape private endpoints.
- Treat QR input as untrusted. Bound length and parsing work; show recognized issuer/action before submission; reject unsupported schemes and malformed payloads. Do not auto-submit a cashier QR.
- On leaving the code-display screen, restore brightness/keep-screen-on state. Prevent accidental screenshot/recents exposure only where it does not break normal checkout; do not promise DRM-like protection for a barcode visible to a cashier.

## UX proposal

Navigation: **Cards** and **Settings**; global add action on Cards. Search and favorites live on the card list, not in a separate complicated hierarchy.

```text
Cards                         [Search]
┌────────────────────────────────────┐
│ ★ Magnit             • Offline card │
│   **** 4821                         │
├────────────────────────────────────┤
│   Any store           Barcode       │
│   **** 0927                         │
└────────────────────────────────────┘
                         [ + Add card ]
Cards                                      Settings
```

```text
Add a card
[ Scan a plastic card ]
[ Enter code manually ]
────────────────────────
Connected stores (only supported issuers)
[Store name]  Sign in / Open official app
```

```text
Magnit · Loyalty card           [⋮]
                 [large code]
             **** 4821  [show]
Static card · saved on this device
Brightness increased while this screen is open
```

Dynamic cards add an explicit freshness panel above the code: `Updated 14:32 · valid until 14:34`, `Offline · cached code is issuer-approved for offline use`, or `Code unavailable offline · open issuer app`. An expired code is hidden and offers `Refresh` / `Open issuer app`. Unknown expiry alone is not proof of offline eligibility. Never leave a stale QR visually indistinguishable from a usable current code.

Reverse scan starts from a separate **Scan cashier QR** action, ideally available from a supported issuer card or Add/Actions menu. Show a short explanation, camera preview, recognized store/action, and a confirmation sheet before any adapter request. A successful response must identify what the issuer says happened; do not imply purchase completion from merely scanning or sending a QR. If no adapter is authorized, explain the limitation and offer opening the official app; do not silently treat the QR as a product barcode.

Accessibility: large touch targets, TalkBack labels that identify code type without reading the full secret payload, dynamic text sizing, high contrast, dark/light themes, landscape code mode where the symbology benefits (e.g. PDF417), haptics only as a user setting, and reduced-motion-safe transitions. Do not depend on color alone for freshness/errors.

## Library candidates and selection criteria

- Kotlin, Jetpack Compose and Material 3 for native UI.
- CameraX for camera lifecycle/preview. Compare ZXing Java decoding with bundled ML Kit on target devices using printed and screen-displayed QR, PDF417, Data Matrix, and common 1D test cards. Prefer the smallest dependable offline option; do not require GMS for scanner availability.
- ZXing Java core for code rendering initially (Apache-2.0, broad formats); retain an encoder boundary so a format-specific library can replace it if real scanner readability tests fail.
- Room for local structured storage and migrations.
- Android Keystore for non-exportable key protection. Use a maintained, audited AEAD library where it reduces cryptographic footguns; do not write an encryption format from primitives by hand. Verify its current Android support before dependency lock.
- Do not reuse GPL app code as a library without a separate license decision. Compare behavior and import formats, not copy implementation.

## Quality attributes and acceptance gates

- Static-card add, search, edit, and display are fully offline and do not require sign-in or GMS.
- A scan preserves the decoded value exactly and lets the user correct symbology/value before saving.
- Dynamic snapshot states distinguish current, stale/unknown, expired, offline-ineligible, refreshing, and error.
- Inbound cashier QR cannot invoke network or account actions until the user sees the selected issuer/action and confirms; unsupported requests are rejected safely.
- Sensitive data is excluded from logs and automatic backup; export requires an explicit passphrase and import has no partial-write state.
- Camera permission is request-on-use; denying it does not block manual entry.
- Themes, font scaling, TalkBack and landscape code display are reviewed on real Android devices before release.
- Every issuer capability has evidence of authorized access, documented behavior, test credentials/sandbox where available, and a contract test before it is advertised as supported.

## Open decisions for review

1. Approve or change the local-first + authorized-adapter direction.
2. Confirm first-release scope: manual/scanned static cards and encrypted transfer as baseline; integrations stay hidden until independently approved.
3. Review the navigation and checkout-scan flows above, especially whether cashier QR scan should be surfaced in the first release as an unavailable-but-explained entry point or added only with its first supported issuer.
4. Approve the storage/security direction (Room plus Keystore-protected sensitive values; archive KDF implementation selected after a focused compatibility/security review).

After architecture and UX approval, create the staged implementation plan. Do not start application code until the plan and acceptance criteria are also approved.
