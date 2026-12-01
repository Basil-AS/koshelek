# Koshelek Integration-First Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Deliver an offline-capable native Android loyalty wallet whose alpha proves one authorized multi-user retailer integration and whose first full public release includes at least five fully working retailer integrations.

**Architecture:** Keep local wallet, account/session vault, issuer adapters, data snapshots, scanner, and UI behind typed domain contracts in one Android app module initially. Use direct HTTPS to issuer/provider systems and ship only issuer-authorized, reviewed capabilities. Release through GitHub PR/CI and tagged CI-produced artifacts.

**Tech Stack (verified 2026-12-01):** Kotlin/KGP 2.4.21, AGP 9.3.1, Gradle 9.6.0, JDK 17; Compose UI 1.11.4 + Material 3 1.4.0 via stable BOM 2026.06.01; Room 2.8.5; Android Keystore; CameraX 1.7.0; Navigation Compose 2.9.8; WorkManager 2.12.0; ZXing Core 3.5.4 renderer. Android minSdk 29, compileSdk/targetSdk 36. API 37 remains Android 17 Beta; Material 3 1.5.0 has minCompileSdk 37 and Compose UI 1.13.0 has minCompileSdk 37.1, so the app will use stable M3 1.4 plus Calm Ledger design tokens/custom components until the platform and compatible release toolchain are stable. Verify the complete dependency graph against the clean Gradle build before implementation.

**Spec:** `docs/superpowers/specs/2026-12-01-koshelek-architecture-proposal.md`; capability evidence: `research/integration-opportunities.md` and `research/verification-2026-12-01.md`.

## Global Constraints

- Use the full light/dark Calm Ledger mockups as the current design baseline. The user's later autonomous-delivery instruction authorizes implementation without another visual approval gate; review rendered app screens against the mockups and refine as needed.
- No Koshelek backend, cloud sync, mandatory profile, ads, or analytics.
- No private endpoint implementation without issuer/provider permission for a multi-user client.
- No bypass of pinning, device binding, integrity, anti-abuse, signature, consent, or cashier confirmation.
- Never embed a shared client secret; use issuer-approved auth and minimum scopes.
- Keep APKs, decompiled source, credentials, real card payloads, and temporary artifacts out of Git.
- Static cards work offline and without GMS; cached dynamic data is usable offline only under verified issuer policy and validity.
- Display only real adapter capabilities; a missing feature has no fake button or placeholder implementation.
- Session and payload secrets are encrypted with an Android Keystore-protected key and excluded from Android Auto Backup.
- Use Gitflow short-lived branches and GitHub PRs; no work directly on `main`/`develop`. Require applicable CI before merge, use CI for release builds, and add `Co-authored-by: Codex <codex@openai.com>` to authored commits.
- Before each commit/PR, inspect exact diff and run the plan’s checks for the changed layer; merge only via approved PR flow.

## Review Focus

1. Rotating refresh token used concurrently by multiple requests — session task asserts single-flight and atomic credential replacement. Process death after issuer rotation but before local commit cannot be made distributed-atomic; fault-inject this boundary and transition safely to recovery/reauth without blindly replaying the old token.
2. Process death / Keystore invalidation — persistence task verifies restore or safe reauthentication without plaintext fallback.
3. Expired or unknown dynamic-code validity while offline — snapshot task ensures stale/unknown data is never labeled current.
4. Malformed, unrelated, oversized, or unrecognized QR input — scanner task ensures bounded parsing and no network call before confirmation.
5. Account/session or backup archive crossing users/devices — security/archive tasks verify account-bound encryption and atomic, validated import.

---

## Repository map and proposed boundaries

The repository currently has no Android app source or build configuration. Build the following structure in Phase 1:

```text
app/src/main/java/app/koshelek/
  app/                 # entry point, navigation, app shell
  design/              # M3 Expressive tokens, shared components
  wallet/              # card list/detail/add and local card use cases
  scanner/             # camera lifecycle, decoding, QR parsing/routing
  issuer/              # adapter API, capabilities, typed errors, registry
  sessions/            # session vault and lifecycle
  snapshot/            # code/balance/benefit freshness models and persistence
  security/            # AEAD/Keystore boundaries, redaction
  backup/              # encrypted archive and atomic restore
  integration/<id>/    # each separately permissioned issuer adapter
app/src/main/res/xml/backup_rules.xml
app/src/test/java/app/koshelek/...
app/src/androidTest/java/app/koshelek/...
.github/workflows/android-ci.yml
.github/workflows/android-release.yml
```

Database migrations live alongside Room schema exports in `app/schemas/`. All store adapters use `issuer/<id>` package boundary and shared typed contracts. Keep UI copy/design in design resources; no UI-specific HTTP.

## Phases and tasks

### Phase 0 — parallel preparation before implementation

Store authorization discovery is a continuing per-adapter workstream and does not block the offline app foundation. No partner message may be sent without explicit authorization. A particular adapter cannot be implemented without its own confirmed permission, client model, scopes and test path.

#### Task 1: Continue evidence-based retailer access discovery

**Files:**
- Modify: `research/integration-opportunities.md`
- Modify: `docs/superpowers/specs/2026-12-01-koshelek-architecture-proposal.md`

**Interfaces:**
- Consumes: current 13-retailer matrix and chosen visual/release acceptance decisions.
- Produces: a dated per-store evidence record in `research/integration-opportunities.md` separating technical feasibility, interface/onboarding, Koshelek permission, and public open-source credential/distribution fit; includes supported multi-user sign-in, scopes, token lifecycle, storage/export limits, test path and cashier QR semantics.

- [ ] Continue APK/official-document/vendor research for all 13 retailers; clearly label confirmed, inferred and unanswered findings.
- [ ] Record access, permission, public-client credentials, scopes, refresh/revoke and test-environment evidence separately per store. Never infer permission from APK calls or a vendor case study.
- [ ] Do not embed a shared secret or bypass device binding, signatures, integrity, rate limits, CAPTCHA or consent.
- [ ] Run this discovery in parallel with local app foundation; block only the adapter whose access path remains unconfirmed.

### Phase 1 — foundation and design system (independent of retailer access)

#### Task 2: Establish Android build and CI baseline

**Files:**
- Create: `settings.gradle.kts`, root `build.gradle.kts`, `gradle/libs.versions.toml`, `gradle/wrapper/gradle-wrapper.properties`
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`
- Create: `.github/workflows/android-ci.yml`

**Interfaces:**
- Consumes: `minSdk 29`, `compileSdk/targetSdk 36`, GitHub Releases first/RuStore later, stable dependency pins, and repository signing policy.
- Produces: reproducible debug build and CI jobs `:app:assembleDebug`, `:app:lintDebug`, `:app:testDebugUnitTest`.

- [ ] Add Gradle wrapper with pinned Gradle/JDK/AGP versions selected for the stable Compose release.
- [ ] Add minimal single-module Android app configured for Compose and explicit INTERNET/camera permissions; camera remains runtime request-on-use. The launchable Compose shell and no-GMS emulator checks belong to Task 3.
- [ ] PR CI runs reproducible debug build, lint, unit tests, dependency/license checks and secret scanning. Add AOSP/no-GMS emulator checks at API 29 and API 36 with the first launchable app shell in Task 3; never require Play Services. Adapter contract suites run with deterministic fixtures; no production accounts or credentials in CI.
- [ ] Verify `./gradlew :app:assembleDebug :app:lintDebug :app:testDebugUnitTest` exits 0 on clean checkout. Release workflow is a separate protected-tag job: sign APK using protected CI secrets, emit SHA-256, SBOM/license inventory and provenance, and publish GitHub Release only. Keep RuStore for a later workflow with distinct credentials.
- [ ] Commit `build: establish Android app and CI baseline` with Codex coauthor trailer.

#### Task 3: Implement approved visual shell and core navigation

**Files:**
- Modify: `app/src/main/java/app/koshelek/app/MainActivity.kt`
- Create: `app/src/main/java/app/koshelek/app/AppNavHost.kt`
- Create: `app/src/main/java/app/koshelek/design/KoshelekTheme.kt`
- Create: `app/src/main/java/app/koshelek/design/ColorTokens.kt`
- Create: `app/src/main/java/app/koshelek/design/WalletComponents.kt`
- Create: `app/src/test/java/app/koshelek/design/ThemeContractTest.kt`

**Interfaces:**
- Consumes: Calm Ledger concept board/navigation and Task 2 app target.
- Produces: `KoshelekTheme(darkTheme, dynamicColor, content)` and shell routes `Cards`, `AddCard`, `CardDetail(cardId)`, `StoreConnection(issuerId)`, `Settings`.

- [ ] Add theme contract tests for light/dark palettes, semantic freshness roles, and minimum 48dp interactive targets.
- [ ] Implement shell against the approved concept; avoid fake integration controls or fabricated sample retailer data in release UI.
- [ ] Implement optional app lock with BiometricPrompt/device-credential fallback; gate private foreground UI after configured idle/background interval without gating background refresh. Test timeout, process restart, cancellation and credential fallback.
- [ ] Add AOSP/no-GMS launch smoke checks on API 29 and API 36; verify the app opens with no Google Play services installed.
- [ ] Verify `./gradlew :app:testDebugUnitTest :app:lintDebug` and render at font scale 1.0/1.3, TalkBack, reduced motion, light/dark.
- [ ] Commit `feat(ui): add approved wallet shell` with Codex coauthor trailer.

### Phase 2 — offline wallet and scanner

#### Task 4: Add exact local card persistence

**Files:**
- Create: `app/src/main/java/app/koshelek/wallet/data/WalletDatabase.kt`
- Create: `app/src/main/java/app/koshelek/wallet/data/LoyaltyCardEntity.kt`
- Create: `app/src/main/java/app/koshelek/wallet/data/RoomCardRepository.kt`
- Create: `app/src/main/java/app/koshelek/wallet/domain/LoyaltyCard.kt`
- Create: `app/src/main/java/app/koshelek/wallet/domain/CardRepository.kt`
- Create: `app/src/test/java/app/koshelek/wallet/RoomCardRepositoryTest.kt`

**Interfaces:**
- Produces: `CardRepository.upsert(card)`, `observeCards(query, favoriteOnly)`, `getCard(id)`, `delete(id)`. Card payload is preserved byte-for-byte/string-for-string with symbology metadata.

- [ ] Write tests for leading zeroes, case-sensitive content, duplicate barcode values, query/favorite/archive ordering, and migration from the initial schema.
- [ ] Implement Room repository and export schema to `app/schemas/`.
- [ ] Verify `./gradlew :app:testDebugUnitTest :app:lintDebug` and a migration test from each released schema.
- [ ] Commit `feat(wallet): persist offline loyalty cards` with Codex coauthor trailer.

#### Task 5: Build add-card and code-display flows

**Files:**
- Create: `app/src/main/java/app/koshelek/wallet/ui/CardListScreen.kt`
- Create: `app/src/main/java/app/koshelek/wallet/ui/AddCardScreen.kt`
- Create: `app/src/main/java/app/koshelek/wallet/ui/CardDetailScreen.kt`
- Create: `app/src/main/java/app/koshelek/wallet/ui/BarcodeRenderer.kt`
- Create: `app/src/test/java/app/koshelek/wallet/BarcodeRendererTest.kt`
- Create: `app/src/androidTest/java/app/koshelek/wallet/CheckoutDisplayTest.kt`

**Interfaces:**
- Consumes: `CardRepository`.
- Produces: manual entry, scan-result review, edit/search/favorite, and fullscreen rendering via `BarcodeRenderer.render(payload, symbology, width, height): Bitmap?`.

- [ ] Test representative UPC-A, EAN-13, Code 128, QR, PDF417 and invalid values; assert exact decoded payload when re-decoded.
- [ ] Implement manual add/edit and stable fixed code frame. Mask number until user requests reveal. Apply `FLAG_SECURE` to dynamic-code display (screenshots/non-secure displays), hide sensitive Recents preview, and verify those states. Increase brightness only while display screen is resumed and restore original value on every exit path.
- [ ] Verify offline behavior with network disabled and screen rotation/process recreation; verify printed/screen scanner readability on real checkout equipment before release.
- [ ] Commit `feat(wallet): add and present static cards` with Codex coauthor trailer.

#### Task 6: Add offline camera scanning

**Files:**
- Create: `app/src/main/java/app/koshelek/scanner/CameraScanner.kt`
- Create: `app/src/main/java/app/koshelek/scanner/BarcodeDecoder.kt`
- Create: `app/src/main/java/app/koshelek/scanner/ScannedPayload.kt`
- Create: `app/src/test/java/app/koshelek/scanner/ScanInputValidationTest.kt`
- Create: `app/src/androidTest/java/app/koshelek/scanner/CameraScannerTest.kt`

**Interfaces:**
- Produces: `BarcodeDecoder.decode(frame): List<ScannedPayload>` and bounded `ScanInputValidator.validate(payload): ValidationResult`.

- [ ] Benchmark ZXing JVM and bundled ML Kit against the same QR/1D/PDF417/Data Matrix device matrix; choose the smallest offline scanner meeting usability criteria, with no GMS dependency.
- [ ] Test denied/revoked camera permission, malformed and oversized values, duplicate frames, and cancellation; denial preserves manual-entry route.
- [ ] Implement CameraX lifecycle with one accepted result and handoff to user review before saving.
- [ ] Verify `./gradlew :app:testDebugUnitTest :app:connectedDebugAndroidTest :app:lintDebug` on supported physical devices.
- [ ] Commit `feat(scanner): scan cards offline with CameraX` with Codex coauthor trailer.

### Phase 3 — encryption and session lifecycle

#### Task 7: Add Keystore-backed sensitive-record encryption

**Files:**
- Create: `app/src/main/java/app/koshelek/security/KeyProvider.kt`
- Create: `app/src/main/java/app/koshelek/security/RecordCipher.kt`
- Create: `app/src/test/java/app/koshelek/security/RecordCipherTest.kt`
- Modify: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/xml/backup_rules.xml` (Android 12+ extraction rules)
- Create: `app/src/main/res/xml/backup_legacy_rules.xml` (Android 11 and older)

**Interfaces:**
- Produces: `RecordCipher.encrypt(plaintext, associatedData): Ciphertext` and `decrypt(ciphertext, associatedData): Plaintext`; AEAD with unique nonce; platform implementation uses Keystore-wrapped data key and maintained crypto dependency if selected.

- [ ] Use versioned AES/GCM/NoPadding envelope with 128-bit tag and provider-generated fresh IV stored beside ciphertext; test IV presence/length, reject caller-supplied IV on encrypt, smoke-check distinct IVs across encryptions, reject malformed/truncated IV or tag, wrong associated data, ciphertext bit flip, alias invalidation, key unavailable, and secret redaction. Nonce uniqueness is enforced by the provider-generated random-IV path, not inferred from a local reuse detector.
- [ ] Wire both `android:dataExtractionRules` and `android:fullBackupContent`; explicitly exclude app data from cloud backup and device-to-device transfer on Android 12+, and from legacy backup on Android 11 and older.
- [ ] Store a versioned wrapped data key under a per-install Keystore wrapping alias. If ciphertext exists but alias is missing/invalid, never recreate the key silently; distinguish transient Keystore unavailability from irrecoverable key loss/corruption and never fall back to plaintext.
- [ ] Verify `./gradlew :app:testDebugUnitTest :app:lintDebug` and inspect both backup-rule formats; check behavior across API 29–30 and 31+ (including cloud backup and device transfer).
- [ ] Commit `feat(security): protect local sensitive records` with Codex coauthor trailer.

#### Task 8: Persist isolated accounts and recoverable sessions

**Files:**
- Create: `app/src/main/java/app/koshelek/issuer/IssuerAdapter.kt`
- Create: `app/src/main/java/app/koshelek/issuer/IssuerCapabilities.kt`
- Create: `app/src/main/java/app/koshelek/issuer/IssuerError.kt`
- Create: `app/src/main/java/app/koshelek/sessions/SessionVault.kt`
- Create: `app/src/main/java/app/koshelek/sessions/SessionCoordinator.kt`
- Create: `app/src/main/java/app/koshelek/sessions/SessionEntity.kt`
- Create: `app/src/test/java/app/koshelek/sessions/SessionCoordinatorTest.kt`

**Interfaces:**
- `IssuerAdapter`: `capabilities`, `connect(context)`, `refresh(session)`, `fetchCards(session)`, `fetchCode(session, cardId)`, `fetchLoyaltySnapshot(session)`, `scanCashierQr(session, request)`, `logout(session)`; unsupported operation returns typed `UnsupportedCapability` and is not exposed by UI.
- `SessionVault`: `load(issuerId, accountId)`, `saveAtomically(session)`, `delete(issuerId, accountId)`.
- `SessionCoordinator`: `withValidSession(issuerId, accountId, operation)` serializes refresh and retries only safe reads once.

- [ ] Test concurrent refresh, rotated refresh token persisted before success, process death between remote rotation and local commit, 401 once for idempotent read, no retry for mutation, invalid_grant→reauth-required, process restart, reinstall/restore and key invalidation/unavailability states, and same-issuer two-account isolation.
- [ ] Implement Room metadata plus encrypted credentials and account-bound associated data.
- [ ] Verify `./gradlew :app:testDebugUnitTest :app:lintDebug` and instrumented Keystore tests on Android API floor/current.
- [ ] Commit `feat(sessions): persist and refresh isolated issuer sessions` with Codex coauthor trailer.

### Phase 4 — first real retailer adapter and alpha

#### Task 9: Implement the approved issuer login and capabilities

**Files:**
- Create: `app/src/main/java/app/koshelek/integration/<issuer>/IssuerAuth.kt`
- Create: `app/src/main/java/app/koshelek/integration/<issuer>/<Issuer>Adapter.kt`
- Create: `app/src/main/java/app/koshelek/integration/<issuer>/<Issuer>Api.kt`
- Create: `app/src/test/java/app/koshelek/integration/<issuer>/<Issuer>AdapterContractTest.kt`
- Create: `app/src/androidTest/java/app/koshelek/integration/<issuer>/<Issuer>AuthTest.kt`

**Interfaces:**
- Consumes: Task 8 typed interfaces and Task 1 approved auth/endpoint/sandbox.
- Produces: one adapter whose `IssuerCapabilities` exactly match the permission record; it must support the approved automatic renew/refresh lifecycle to count toward the five-store release goal. Each operation has typed response/error, per-field freshness and minimal requested scopes.

- [ ] Write adapter contract tests for login/consent cancellation, card fetch, code freshness/expiry, balance freshness, 429/5xx/network, token expiry/rotation, revoke and server schema change.
- [ ] Implement only those calls and data fields in approved contract; never derive payload or signature from the store APK.
- [ ] Verify tests against deterministic mock fixtures plus issuer-approved sandbox/test identity; no production user account in CI.
- [ ] Commit `feat(integration): connect <issuer> loyalty account` with Codex coauthor trailer.

#### Task 10: Add truthful integrated-store screens and sync behavior

**Files:**
- Create: `app/src/main/java/app/koshelek/issuer/AdapterRegistry.kt`
- Create: `app/src/main/java/app/koshelek/integration/ui/StoreConnectionScreen.kt`
- Create: `app/src/main/java/app/koshelek/integration/ui/AccountStatus.kt`
- Create: `app/src/main/java/app/koshelek/snapshot/SnapshotRepository.kt`
- Create: `app/src/main/java/app/koshelek/snapshot/FreshnessState.kt`
- Create: `app/src/main/java/app/koshelek/snapshot/SyncWorker.kt`
- Create: `app/src/test/java/app/koshelek/snapshot/FreshnessStateTest.kt`

**Interfaces:**
- `FreshnessState` variants: `Current(expiresAt?)`, `Unknown`, `Stale(lastUpdated)`, `Expired`, `OfflineIneligible`, `Refreshing`, `Failed(retryable)`.
- `AdapterRegistry.availableCapabilities(issuerId)` returns shipped capabilities only.

- [ ] Test code expiry boundary, clock changes, server timestamp handling, unknown expiry, network loss and user-visible retry; polling interval cannot produce `Current`.
- [ ] Implement capability-driven UI, account session state, foreground refresh for short-lived code, WorkManager only for deferrable sync.
- [ ] Verify no unsupported action is present in UI and fresh/stale states are announced accessibly.
- [ ] Commit `feat(integration): show verified account and code status` with Codex coauthor trailer.

### Phase 5 — inbound cashier QR (only if approved adapter supports it)

#### Task 11: Safely route cashier QR from store card and general scanner

**Files:**
- Create: `app/src/main/java/app/koshelek/scanner/CashierQrParser.kt`
- Create: `app/src/main/java/app/koshelek/scanner/CashierQrRouter.kt`
- Create: `app/src/main/java/app/koshelek/scanner/ui/CashierQrConfirmSheet.kt`
- Create: `app/src/test/java/app/koshelek/scanner/CashierQrParserTest.kt`
- Create: `app/src/androidTest/java/app/koshelek/scanner/CashierQrConfirmationTest.kt`

**Interfaces:**
- `CashierQrParser.parse(bytes): ParsedCashierQr?` uses bounded input and only issuer-approved formats.
- `CashierQrRouter.route(parsed): CandidateRoute` selects issuer/action only; it performs no network request until `confirm()`.

- [ ] Test unsupported scheme, malformed/oversized payload, wrong issuer, duplicate QR, timeout/unknown result, user cancellation, and assert no HTTP before confirmation.
- [ ] Add card-context entry only for the supported issuer; expose global scanner only when at least one route exists.
- [ ] Send at most one confirmed mutation. Show issuer result semantics accurately; don't claim order/payment completion absent explicit result.
- [ ] Verify on approved cashier test system and store integration contract before release.
- [ ] Commit `feat(scanner): scan supported cashier QR with confirmation` with Codex coauthor trailer.

### Phase 6 — portability, security and additional adapters

#### Task 12: Add optional encrypted export/import

**Files:**
- Create: `app/src/main/java/app/koshelek/backup/ArchiveFormat.kt`
- Create: `app/src/main/java/app/koshelek/backup/ArchiveCrypto.kt`
- Create: `app/src/main/java/app/koshelek/backup/ArchiveImporter.kt`
- Create: `app/src/test/java/app/koshelek/backup/ArchiveCryptoTest.kt`
- Create: `app/src/test/java/app/koshelek/backup/ArchiveImporterTest.kt`

**Interfaces:**
- `ArchiveExporter.export(options, passphrase): ByteArray`; `ArchiveImporter.preview(archive, passphrase): ImportPreview`; `commit(preview): ImportResult` uses one DB transaction.

- [ ] Freeze versioned archive schema and KDF/library parameters in security review before writing implementation.
- [ ] Test wrong password, damaged/truncated archive, oversized archive, unsupported version, malicious KDF parameters, key/token opt-in filtering, duplicate card conflict and rollback with no partial writes.
- [ ] Implement encrypted default archive without sessions; session export is separate opt-in only after issuer permission.
- [ ] Verify `./gradlew :app:testDebugUnitTest :app:lintDebug` plus import/export on API floor/current.
- [ ] Commit `feat(backup): add encrypted wallet archive` with Codex coauthor trailer.

#### Task 13: Integrate stores until five meet the release contract

**Files:**
- Create per integration: `app/src/main/java/app/koshelek/integration/<issuer>/...`
- Create per integration: `app/src/test/java/app/koshelek/integration/<issuer>/<Issuer>AdapterContractTest.kt`
- Modify: `research/integration-opportunities.md`

**Interfaces:**
- Each adapter implements the Task 8 `IssuerAdapter` contract and exposes only its own verified `IssuerCapabilities`.

- [ ] Select the next store by confirmed access, multi-user credentials, automatic refresh lifecycle, sandbox, available loyalty data, cashier verification and support risk; record rationale. Repeat until five adapters meet the release contract; an adapter without automatic refresh does not count.
- [ ] Repeat Task 9–10 contract, session, freshness, privacy, and user-flow gates for one store per PR.
- [ ] Add reverse cashier QR only after the issuer gives an approved test flow; store-level capability never inherits from brand sibling.
- [ ] Commit each adapter separately as `feat(integration): add <issuer>` with Codex coauthor trailer.

### Phase 7 — release readiness and GitHub CI/CD

#### Task 14: Complete security, UX, device and release verification

**Files:**
- Create: `app/src/androidTest/java/app/koshelek/release/OfflineWalletAcceptanceTest.kt`
- Create: `app/src/androidTest/java/app/koshelek/release/SessionRecoveryAcceptanceTest.kt`
- Create: `docs/release/security-review.md`
- Create: `.github/workflows/android-release.yml`
- Modify: `.github/workflows/android-ci.yml`

**Interfaces:**
- Release workflow consumes a protected release tag and CI-managed signing secret; emits a signed artifact and checksums, publishes GitHub Release only through approved release flow.

- [ ] Verify offline manual cards, each real adapter, process death, token expiry/revoke, accessibility/font scale, low-memory/background recovery, scanner symbologies and target retail checkout device.
- [ ] Review TLS system trust/hostname verification, no cleartext/trust-all override, scopes/minimal collection, backup exclusion, log/crash/diagnostic/WorkManager/Intent redaction, notification privacy, dynamic-code screenshot policy, dependency licenses/SBOM, Keystore invalidation and archive threat model.
- [ ] Require PR checks `assembleDebug`, `lintDebug`, `testDebugUnitTest`, connected tests where configured, adapter contract suites and dependency/security checks before merge.
- [ ] Create `release/*` from `develop`, review release PR, tag only after approved CI; CI builds/signs/publishes. No manual APK distribution that skips project CI.
- [ ] Commit `ci: add verified Android release workflow` with Codex coauthor trailer.

## Release acceptance

An integration alpha is ready when one authorized multi-user issuer integration works end to end. The first full public release requires at least five retailer integrations, each with in-app authorization, durable session recovery, automatic token refresh/renew through the issuer-supported lifecycle, a current loyalty card/code and all loyalty data available under the approved issuer scopes. It also requires: (1) static cards remain fully offline; (2) sessions survive process restart and refresh safely; (3) visible capabilities match issuer contracts; (4) code expiry and offline eligibility are truthful; (5) cashier QR, if advertised, is confirmed end to end before checkout action; (6) backup, privacy, security, and accessibility review passes; and (7) PR/tag pipelines produce the reviewed release artifact. If partner onboarding blocks this criterion, continue research/negotiation and internal technical work without declaring the app’s integration goal complete or shipping a placeholder.

## Execution note

Continue the local app foundation on short-lived `feature/*` branches and deliver through reviewed PRs; no changes directly to protected branches. Retailer access discovery runs alongside foundation; only a specific adapter depends on its own permission record. Ship first through CI-produced GitHub Releases, then add RuStore as a later channel. Each task is a separate reviewable PR/commit slice, and application tests run during implementation. The user has requested autonomous delivery, so do not stop for another approval of the already chosen design direction or ordinary technical decisions.
