# Changelog

All notable changes to this fork will be documented in this file.

## [1.2.0] - 2026-09-23

### Changed

- Renamed product from Mini Translator to Mini Conversation across all user-facing strings, docs, and notifications (`ENH-018`).
- Replaced launcher icons with a clean circular legacy/round set and an adaptive icon (background/foreground/monochrome layers) derived from `images/icon.png` (`ENH-018`).
- Switched `Theme.Speech` from `Theme.AppCompat.Light.DarkActionBar` to `Theme.MaterialComponents.DayNight.NoActionBar` with semantic color tokens and a `values-night/colors.xml` dark palette (`ENH-019`).
- Refreshed onboarding, pairing, conversation, WalkieTalkie, API management, and settings screens with Material components (MaterialButton/MaterialCheckBox/MaterialCardView), theme-token colors, a clearer pairing empty state, larger WalkieTalkie language labels, and consolidated settings categories (`ENH-019`).

### Fixed

- Added real contentDescription strings for 28 interactive icon controls that were missing one or reusing the generic app-name placeholder (`ENH-019`).
- Enlarged 15 sub-48dp interactive icon controls to a 48x48dp minimum touch target (`ENH-019`).

## [Unreleased]

### Planned — 1.3.0

- Replace key-required Google Cloud onboarding with an on-device-first engine architecture (`ENH-021`).
- Correct the false Bluetooth Low Energy capability gate and make unsupported states recoverable (`BUG-023`).
- Remove obsolete `$300`/one-year Cloud messaging and legacy RTranslator active branding (`BUG-021`, `BUG-022`).
- Keep legacy Cloud configuration optional; do not use undocumented Google Translate web scraping.
- Make voice services reject null restart intents safely and correct the Settings missing-TTS event dispatch (`BUG-024`, `BUG-025`).
- Do not publish or tag the current `1.2.0` candidate; it is a release NO-GO pending Phase 9.
- Stabilize cold-start mode restore, service binding ownership, and recent-peer persistence before resuming the physical release gate (`BUG-028`–`BUG-030`).
- Remove production Conversation payload/peer logging, bound Bluetooth ingress and image decode, correct Android 12+ permissions/foreground launch, cancel late service binding, and bound recent-peer persistence before Task 9.7 resumes (`ENH-007`, `BUG-013`, `BUG-015`, `BUG-029`–`BUG-031`).
- Add local privacy-safe process-exit diagnostics and a user-exportable report before the next physical APK handoff (`ENH-006`).
- Make voice-service promotion/permission results recreation-safe, make UI snapshot/callback delivery generation-safe, and bound all remaining session/Binder state (`BUG-015`, `BUG-032`, `BUG-034`, `BUG-035`).
- Reconcile project/request status and add a read-only Phase 9 drift check before release closeout (`BUG-027`).
- Add a packaged-APK fresh-install/upgrade qualification command that fails on fatal, ANR, foreground deadline, unexpected process death, or orphan voice services (`ENH-013`).

### Fixed

- Reconciled active ViePilot task/request/release summaries and added a read-only drift checker for task count, task identity, version, NO-GO, and active request status (`BUG-027`; local PM review pending).
- Bound remaining translation/Bluetooth queues and UI history, measured Binder snapshots below 128 KiB, and removed the large-heap manifest flag (`BUG-035`; local PM review pending).
- Added packaged-APK fresh/upgrade qualification across real voice-service permissions and lifecycle; fixed cancellation before first foreground promotion (`ENH-013`, `BUG-015`, `BUG-032`; local API 36 gate passed, PM review pending).
- Initialize both voice-mode message adapters before service callbacks, order snapshot and live messages by revision, and cancel stale attribute/UI callbacks across stop, recreation, and reconnect (`BUG-034`; local PM review pending).
- Promote Conversation and WalkieTalkie before creating TTS/engine/Bluetooth/wake-lock resources, make partial initialization and late callbacks reversible, and preserve one microphone-permission continuation across Activity recreation (`BUG-015`, `BUG-032`).
- Prevent Conversation and WalkieTalkie from starting a microphone foreground service before runtime permission is granted; denial now returns safely to Pairing instead of entering a process-crash/relaunch loop (`BUG-032`).
- Replace the blank opaque WalkieTalkie action placeholder with the supplied transparent call icon and an accurate localized accessibility label (`BUG-033`).
- Corrected the Android Bluetooth permission matrix and foreground voice-service launch/promotion lifecycle (`BUG-013`, `BUG-015`).
- Made Conversation/Walkie asynchronous service binding cancellable from initiation through late framework callbacks, eliminating placeholder ownership and orphan pre-connect services (`BUG-029`).
- Removed release-reachable Conversation payload/peer-address logs, bounded Bluetooth fragment reassembly before full allocation, and validated/downsampled peer images on a bounded worker (`ENH-007`, `BUG-031`).
- Prevent stale persisted Conversation state from replaying a failed session on every cold launch; terminal disconnect/service teardown now downgrades safely to Pairing (`BUG-028`).
- Make Conversation/Walkie service registration success-gated and teardown idempotent across false bind, null binding, binding death, and already-unregistered races (`BUG-029`).
- Serialize recent-peer identity/image persistence on a fixed-capacity keyed/coalescing queue, update the addressed peer directly, and surface sanitized overflow/Room failures without killing later work (`BUG-030`).
- Prevent Android 12+ from crashing when Conversation starts by making the foreground-notification `PendingIntent` explicitly immutable (`BUG-026`).
- Reject null voice-service restart intents with explicit non-sticky shutdown instead of dereferencing missing notification/language extras (`BUG-024`).
- Route the Settings missing-TTS event through the correct message key without falling through to the generic error callback (`BUG-025`).
- Made first-run onboarding reach the main UI without a Google Cloud credential and removed obsolete Cloud/RTranslator promotional assets (`BUG-021`, `BUG-022`).
- Reclassified legacy Bluetooth multiple-advertisement failures as a recoverable discovery limitation instead of falsely claiming the device has no BLE (`BUG-023`).

### Changed

- Added local-only, privacy-safe process-exit diagnostics with bounded enum events, sanitized foreground/IPC failure categories, and a user-triggered SAF report export (`ENH-006`).
- Made legacy Cloud credential management explicitly optional/advanced, removed hidden token access from ordinary Settings, and synchronized README/privacy/architecture with the on-device default (`ENH-021`).
- Added runtime-neutral speech-recognition, text-translation, and speech-output contracts with explicit engine selection and isolated legacy adapters (`ENH-021`).
- Added official on-device ML Kit language identification and translation with explicit Wi-Fi-first model download/delete management, English built-in handling, localized Google attribution/privacy disclosures, lifecycle-safe callbacks, and verified offline translation (`ENH-021`).
- Added a bounded Android `SpeechRecognizer` engine with API 31+ on-device preference, truthful pre-listening system fallback, main-thread lifecycle dispatch, stale-session isolation, a 30-second watchdog, sanitized recoverable errors, and exact-once recognizer cleanup (`ENH-021`).
- Switched default Conversation and WalkieTalkie operation to explicit ON_DEVICE engine composition: one bounded recognition turn per tap, persistent Walkie source direction, serialized translation, unchanged Bluetooth payload framing, shared TTS ownership, and stale/late callback suppression without hidden Cloud fallback (`ENH-021`).

### Fixed

- Encrypt the Google Cloud service-account credential at rest with an Android Keystore-backed AES-GCM key, including safe migration from the former plaintext file.
- Exclude encrypted and legacy credential files plus identifying preference metadata from Android Auto Backup.
- Fix `Tools.merge()` so byte arrays are concatenated in order instead of repeatedly overwriting the first output byte.
- Serialize recorder shutdown and make the capture thread release `AudioRecord` only after its blocking read has stopped.
- Propagate gRPC speech-stream failures through the service/UI error path with status mapping and stale-stream isolation.
- Replace the recursive Downloads credential scan with a Storage Access Framework JSON picker, validate service-account content before encrypted persistence, and remove legacy external-storage access.
- Share a single application-context Room database instance between consumption and recent-peer managers, preserving the existing database file and schema.
- Remove unreachable, unauthenticated AES/CTR helpers so no application path can use malleable ciphertext.
- Prevent a queued access-token callback from delivering a token for a replaced or deleted credential after reset.
- Track each WalkieTalkie recognizer bind attempt so teardown releases the matching registrations
  without unconditional unbinds, including false-return and partial-bind cases.
- Avoid duplicate active WalkieTalkie recognizer registrations, validated against API 36 binding
  lifecycle behavior.
- Prevent stale Conversation SCO reconnect callbacks from restarting Bluetooth after service
  teardown or from an old service instance.
- Synchronize project handoff/closeout records, current-state documentation, and portable JDK 17 build setup (`BUG-017` through `BUG-020`); no application release version change was made by this metadata-only phase.
- Accept the sanitized canonical Phase 7 baseline at `dffa145` / `mini-app-translator-vp-p7-complete` for Phase 8 release readiness; this does not certify device QA or a signed release.
- Establish sanitized `master`/`origin/master` as the single source of truth, removing unrelated `.agents` payloads from history, limiting shared IDE configuration, and persisting mapped Phase 5–8.1 tags.

### Planned

- Complete the remaining `1.2.0` release-readiness gates: capture real-device baselines, refresh dependencies incrementally, finish Bluetooth/SCO and accessibility QA, enable blocking lint/release checks, and verify a signed artifact.
- Defer Wi-Fi Hotspot transport (`ENH-020`) to Phase 10 / `1.4.0`, after Phase 9 no-key migration.

- Security and stability hardening for credentials, storage, audio capture, and cloud streaming.
- Correctness fixes for Room instance ownership, token/service lifecycles, and any reachable unauthenticated crypto or GraphView path (reachability checks come first).
- Android toolchain modernization targeting API 36, including Bluetooth permissions, component exports, and foreground service types.
- Resolve lint errors, make quality checks blocking, and collect real-device plus signed-release evidence before public distribution.
