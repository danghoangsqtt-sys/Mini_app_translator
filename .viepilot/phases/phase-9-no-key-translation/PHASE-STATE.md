# Phase State — Phase 9: No-Key On-Device Translation

- **Status**: in_progress
- **Tasks**: 13/18 complete
- **Current task**: 9.18 — Reconcile state and documentation drift (`in_progress`, local guard passed); 9.15–9.18 remote Git persistence pending
- **Created**: 2026-09-23 via `/vp-brainstorm` → `/vp-crystallize` → `/vp-evolve`
- **Target**: `1.3.0`; no versionCode change until a release candidate is approved
- **PM**: current task owner
- **Coder**: Codex (`vp-auto` inline execution)

| Task | Status | Control point |
|---|---|---|
| 9.1 — Launch/onboarding/Bluetooth stabilization | done — PM automated/emulator PASS | Physical-phone confirmation consolidated into 9.7 |
| 9.2 — Engine contracts and capability model | done — PM PASS | `87e9875`; 66 JVM tests; lint 0/136; explicit factories, session isolation, no runtime switch |
| 9.3 — ML Kit translation/model management | done — PM PASS | `384b114`; 99 JVM tests; 10 API 36 tests; lint 0/136; genuine post-relaunch offline translation proof |
| 9.4 — Android SpeechRecognizer engine | done — PM PASS | `83fdeb2`; 122 JVM tests; 16 API 36 tests; lint 0/136; bounded lifecycle and exact-once cleanup |
| 9.5 — Conversation/WalkieTalkie integration | done — PM automated/emulator PASS | `ab6094c`; 137 JVM tests; 19 API 36 tests; lint 0/136; ON_DEVICE default with explicit Walkie source direction |
| 9.6 — Legacy Cloud opt-in and migration UX | done — PM automated/emulator PASS | `8a8882b`; 143 JVM, 19 API 36 tests, lint 0/136; `BUG-024`/`BUG-025` resolved |
| 9.7 — Full QA and release-candidate gate | blocked by PM persistence of local 9.15–9.17 gates; release NO-GO | API 23/31/34, two-phone Bluetooth/SCO, accessibility, signing, and human release approval remain open; 9.18 is required before phase closeout |
| 9.8 — Audit stabilization hotfixes | done — PM automated/API 36 PASS | `ce265bd`; 154 JVM, 21 API 36 instrumentation, lint 0/136; persisted at `origin/master` through `5c9c70e`; 9.7 physical gate resumed |
| 9.9 — Production privacy and bounded Bluetooth ingress | done — automated/API 36/release PASS | `6ff92b8`; 163 JVM, 23 instrumentation, lint 0/119; R8 DEX privacy gate PASS; physical interoperability remains 9.7 |
| 9.10 — Permission and foreground-service lifecycle correction | done — automated/API 36 PASS | `cc08c4f`; 166 JVM, 23 instrumentation, lint 0/122; physical API/device matrix remains 9.7 |
| 9.11 — Cancellable asynchronous service binding | done — automated/API 36 PASS | `066002c`; 174 JVM, 24 instrumentation, lint 0/122; exact pending/active ownership |
| 9.12 — Bounded recent-peer persistence | done — automated/API 36/release PASS | `484e67f`; 184 JVM, 24 instrumentation, lint 0/122, R8 privacy PASS |
| 9.13 — Privacy-safe crash diagnostics and error visibility | done — automated/API 36/release PASS | `489e569`; 201 JVM, 26 API 36 instrumentation, lint 0/122, debug/release/R8 privacy PASS; persisted through `7b876e2` |
| 9.14 — Promotion-first services and recreation-safe permissions | done — automated/API 36/release PASS | `a961e31`; 213 JVM, 30 instrumentation, lint 0/122; six-second production service/recreation gates |
| 9.15 — Generation-safe voice UI snapshot/callbacks | in_progress — local automated gate passed, PM review pending | `BUG-034`; depends on completed 9.14 |
| 9.16 — Bounded session queues and Binder-safe history | in_progress — local gate passed, PM review/persistence pending | `BUG-035`; implementation `eb2fc74` |
| 9.17 — Executable APK crash-regression qualification | in_progress — local API 36 gate passed, PM review/persistence pending | `ENH-013`; implementation `9b23e35`; 29/29 APK cases |
| 9.18 — State and documentation drift guard | in_progress — local read-only guard passed, PM persistence pending | `BUG-027`; follows local 9.17 evidence |

## PM control rules

- Terra may implement only the currently assigned task.
- No push, merge, release tag, phase-complete tag, worktree deletion, or version bump without explicit PM instruction.
- Commit only files belonging to the task; pre-existing `.viepilot/debug/` and brainstorm changes are PM-owned.
- A task is not PASS merely because Gradle succeeds; PM must review the diff and evidence.
- Do not ask the user to install another physical APK until the local Task 9.17 API 36 qualification is reviewed and persisted at the PM control point.

## Task 9.1 evidence

- **Implementation commit**: `8a0a97a8627f2839487cf56a3cfba8f63f781092`
- **JVM tests**: 54 passed, 0 failures/errors.
- **Lint**: 0 errors, 136 warnings; no new suppression and below the 139-warning pre-task baseline.
- **Instrumentation**: 7/7 tests passed on Pixel 7a API 36 emulator.
- **Runtime smoke**: fresh install; keyless Notice/Profile; Nearby Devices deny path; grant/relaunch path; pairing search; no crash/ANR/FATAL.
- **APK**: `app/build/outputs/apk/debug/app-debug.apk` produced successfully.
- **Deferred manual gate**: physical phone and two-phone Bluetooth/SCO evidence remains mandatory in Task 9.7.

## Task 9.2 evidence

- **Implementation commit**: `87e9875b7d5469f59340f654f0e682c09aff114b`, persisted to `origin/master`.
- **Scope proof**: exactly 18 new files under the engine boundary and its JVM tests; existing consumers and credential/build/resource files untouched.
- **PM review**: required session-bound recognizer callbacks, cancel/close cleanup, explicit PCM versus engine-capture semantics, and thread-safe output close before PASS.
- **Verification**: 66 JVM tests passed; lint 0 errors/136 warnings; debug APK 11,183,277 bytes.
- **Behavior**: no runtime selection change; legacy translation cancellation remains callback-only because the existing HTTP request is not abortable.

## Task 9.3 evidence

- **Implementation commit**: `384b114ec22ed8a5137072d501676dd4c032fa46`.
- **Dependencies**: official `com.google.mlkit:translate:17.0.3` and bundled `com.google.mlkit:language-id:17.0.6`; no API key, Google Services plugin, Firebase, or Cloud fallback.
- **Verification**: 99 JVM tests passed; 10 Pixel 7a API 36 instrumentation tests passed; lint 0 errors/136 warnings; debug APK 79,095,051 bytes, SHA-256 `E3CDB5263CC0D84914F11D644D81300D8F3384788C6FE45FD758FBC11002DEA7`.
- **Offline proof**: app/test APKs were installed once; Italian was prepared online; app and test packages were force-stopped; airplane mode was enabled and Wi-Fi/mobile data disabled until no route existed and ping returned `Network is unreachable`; the separate translate-without-download test passed in 0.632 seconds. Network was restored and both cellular and Wi-Fi networks returned `VALIDATED`.
- **Scope**: Settings-only model management; Conversation, WalkieTalkie, runtime selection, credentials, application ID, and version remain unchanged.

## Task 9.4 evidence

- **Implementation commit**: `83fdeb250445a0a316cbb45a61c3f5aef15d027d`.
- **Verification**: 122 JVM tests passed; 16 Pixel 7a API 36 instrumentation tests passed with no skips; lint 0 errors/136 warnings; `git diff --check` clean.
- **APK**: 79,095,115 bytes, SHA-256 `E62AA75200F83C024F125AC753F2121AA133E00F2944701990363F7345EF37A8`.
- **Lifecycle proof**: main-thread platform calls, one recognizer per session, stale/late callback suppression, 30-second watchdog removal, close/cancel race coverage, no retry after listening starts, and exact-once cleanup including teardown exceptions.
- **Scope**: exactly 12 locked files changed; no Gradle, resource, UI/service, credential, ML Kit, contract, version, or runtime-selection change.
- **Limitations**: the system recognizer may use network and may ignore the offline preference; truthful synchronous language enumeration is unavailable; runtime integration remains Task 9.5.

## Task 9.5 evidence

- **Implementation commit**: `ab6094c71e8b6f4415185fedbb741bdbb77e2b0d`, persisted to `origin/master`; parent/planning baseline `faf12f1c06c6c8b07cec9c0314e264caef72ebfa`.
- **Scope**: exactly 25 locked application/resource/test files; 1,122 insertions and 601 deletions; no Gradle, manifest, credentials, legacy Cloud adapter, Bluetooth transport, core engine contract, app identity/version, or implementation-time ViePilot state change.
- **Verification**: 137 JVM tests and 19 Pixel 7a API 36 instrumentation tests passed with no failures/errors/skips; lint 0 errors/136 warnings; `git diff --check` clean.
- **APK**: 79,115,541 bytes, SHA-256 `0439A7DED87D7AE7F9C33E97AD8E6E604207C0C277B82EA5C71DDF0168FD83B9`.
- **Behavior**: Conversation and WalkieTalkie now explicitly compose ON_DEVICE engines; each tap owns one bounded recognition turn; Walkie uses a persistent explicit source direction; incoming Conversation translation is FIFO-isolated; payload framing remains compatible; terminal/generation guards suppress duplicate, stale, and post-close work; one service TTS instance remains shared.
- **Persistence gate**: remote `refs/heads/master`, `origin/master`, upstream, and `HEAD` all resolve to `ab6094c`; ahead/behind `0/0`. PM-owned untracked `.viepilot/debug/` remains untouched.
- **Deferred**: legacy Cloud opt-in/migration is Task 9.6; physical speech/offline quality and two-phone Bluetooth/SCO evidence remain Task 9.7.

## Task 9.6 evidence

- **Planning baseline / implementation**: `fb18fec` / `8a8882b`, persisted to `origin/master`.
- **Scope**: 18 files; narrow Settings/service fixes, EN/IT migration copy/privacy, current architecture docs, and two focused source-contract test classes. No engine/controller/Bluetooth/Gradle/version/signing change.
- **Behavior**: ordinary Settings no longer constructs the legacy Cloud translator; legacy credential management is visibly optional/advanced and cannot select runtime automatically; null service restarts stop non-sticky before reading extras; missing-TTS dispatch uses the correct key and no longer falls through.
- **Verification**: 143 JVM tests and 19 Pixel 7a API 36 instrumentation tests passed; lint 0 errors/136 warnings; `git diff --check` clean.
- **APK**: 79,115,707 bytes; SHA-256 `BD98BB5C24BA08DE8287A899449C0C084457058A681E6ADCC2AF9F0A7F5BFD2A`.
- **Release boundary**: technical privacy disclosure is current, but publisher/controller identity and legal approval remain human gates. Task 9.7 still owns physical API/device, two-phone Bluetooth/SCO, TalkBack, signing, version/tag, and release approval.

## Task 9.7 partial evidence

- **Planning baseline / QA fix**: `3db5ec1` / `3b16037`; the only fix removes the stale README claim that Bluetooth Low Energy is required and adds a focused regression guard.
- **Physical finding / hotfix**: both real phones connected then entered a reproducible Android 12+ crash loop because the service notification `PendingIntent` lacked a mutability flag. `BUG-026` is fixed in code at `24ee245` with `FLAG_IMMUTABLE` and focused instrumentation; same-device retest is pending.
- **Gate A**: 143 JVM tests and 20 Pixel 7a API 36 instrumentation tests passed; lint 0 errors/136 warnings; persisted-Conversation relaunch with denied/granted permissions no longer produced FATAL.
- **APK**: 79,115,725 bytes; SHA-256 `D80109A70D47DF99B35D94CBB20C9A37ACF5DD1603F3D8876B8DB4CA83AC560D`.
- **Release NO-GO**: API 23/31/34 lack runnable devices/images; two-phone hotfix/Conversation/Bluetooth-SCO, physical speech, complete TalkBack/visual QA, controller identity/legal approval, release signing, version assignment, signed artifact, tag, and publication remain incomplete.
- **Canonical evidence**: `evidence/TASK-9.7-QA.md`.
- **2026-09-29 physical retest**: the current hardened APK still terminated after two-phone connection and when WalkieTalkie was activated after reinstall; WalkieTalkie then replayed on every launch. API 36 reproduced `ForegroundServiceDidNotStartInTimeException` with `RECORD_AUDIO` denied (`BUG-032`). The existing Walkie action asset is an opaque white rectangle; the supplied transparent `images/call_icon.png` is approved for `BUG-033`. Task 9.7 remains `in_progress` and release NO-GO while the focused repair is implemented and retested.
- **2026-09-29 deep-audit gate**: fresh host evidence remains 189 JVM tests and lint 0 errors/122 warnings, but the suite does not execute the installed APK through real permission-result recreation and foreground-service deadlines. `BUG-015` and `BUG-032` were re-opened on residual criteria; `BUG-034` (UI callback/restore lifecycle race) and `BUG-035` (unbounded runtime queues/Binder history) were added; `ENH-006` and `ENH-013` now own privacy-safe crash evidence and executable APK qualification. Do not consume another two-phone installation cycle until these items pass `/vp-evolve`/implementation/review.
- **2026-09-29 remediation plan**: `/vp-evolve BUG-015 BUG-032 BUG-034 BUG-035 ENH-006 ENH-013` added Tasks 9.13–9.17 in dependency order: diagnostics → promotion/permission lifecycle → UI callback ownership → bounded session/Binder state → executable APK qualification. Application version remains `1.2.0`/15 and Phase 9 target remains `1.3.0`; no shipping code, tag, push, signing, or release action belongs to planning.
- **2026-09-29 recovery**: `a9d04d7` prevents both mode services from starting before required foreground-type permissions exist, requests microphone permission before connect, makes denial/relaunch safe, and replaces the blank Walkie action with the supplied transparent icon. Pixel 7a API 36 denied/granted/relaunch smokes passed; granted Walkie ran foreground type `0x80`. Clean gate: 189 JVM, 24 instrumentation, lint 0 errors/122 warnings, debug/unsigned release assembly, R8 privacy PASS, and clean diff check. Debug APK 79,279,141 bytes, SHA-256 `2DF29D15487D3EEE730B5EA0678AB0D9131436265913DFD4F0FD331F6C35E619`. Physical same-two-phone confirmation remains mandatory.

## Task 9.8 implementation evidence

- **Planning / implementation**: `c2bc8fe` / `ce265bd`; verification state `5c9c70e`; fast-forward persisted to `origin/master`. No tag/version/signing change.
- **Requests**: `BUG-027` state drift resolved; `BUG-028` stale mode restore, `BUG-029` binding ownership, and `BUG-030` recent-peer ordering are code/emulator resolved pending physical Task 9.7 regression.
- **Verification**: 154 JVM tests and 21 Pixel 7a API 36 instrumentation tests passed; lint 0 errors/136 warnings; `git diff --check` clean.
- **APK**: 79,115,713 bytes; SHA-256 `0842D8B157148801110D3AACEEC1B1CFAADA3B9896C8015CB5551F32064E42C7`.
- **Persistence gate**: implementation/evidence is persisted through `5c9c70e`; the final closeout state is also pushed with `HEAD == origin/master`, ahead/behind `0/0`. Task 9.8 is done and control returns to 9.7. Physical two-phone confirmation remains mandatory for release.

## Task 9.10 implementation evidence

- **Planning / implementation**: local task baseline tag `mini-app-translator-vp-p9-t10`; implementation `cc08c4f`. No push, release tag, version, signing, or physical-device claim.
- **Permissions**: API 31+ requests exactly Bluetooth scan/connect/advertise; API 29–30 retains fine location; API 23–28 retains coarse location. Unused Wi-Fi, Nearby Wi-Fi, and background-location declarations were removed.
- **Foreground lifecycle**: both modes launch with `ContextCompat.startForegroundService`; the base service promotes in `onStartCommand`, contains start failures, stays foreground across bind/rebind, and removes its notification on teardown. Conversation uses microphone plus connected-device types; Walkie uses microphone only.
- **Verification**: 166 JVM tests and 23 Pixel 7a API 36 instrumentation tests passed; lint 0 errors/122 warnings; `git diff --check` clean; debug APK assembled. API 23/31/34 and two-phone permission/Bluetooth confirmation remain Task 9.7.

## Task 9.11 implementation evidence

- **Planning / implementation**: local baseline tag `mini-app-translator-vp-p9-t11`; implementation `066002c`. No push, version, signing, or release action.
- **Ownership**: each Fragment receives an immediate idempotent handle instead of a communicator ID `0`; cancellation clears Fragment callbacks and covers pending language lookup, foreground start, framework bind, registered connection, and late framework delivery.
- **Cleanup**: bind and registration are atomic against cancellation; only registered work is unbound; false/null/dead binding and canceled pre-connect starts release exact ownership and stop an otherwise orphan foreground service.
- **Verification**: 174 JVM tests, 24 Pixel 7a API 36 instrumentation tests, lint 0 errors/122 warnings, debug assembly PASS, and clean `git diff --check`. The new device test proves exact-once unbind and suppression of a late `onServiceConnected` callback.

## Task 9.12 implementation evidence

- **Planning / implementation**: local baseline tag `mini-app-translator-vp-p9-t12`; implementation `484e67f`. No push, version, signing, release tag, or publication.
- **Bounds/order**: at most 32 pending repository tasks plus one running task; the backing worker queue is also fixed at one. Same-key state coalesces in place, so identity remains before image and the newest same-peer image survives bursts.
- **Failures/ownership**: queue-full, closed, and Room/runtime failures become sanitized operation/reason enums on the callback executor and propagate through the Conversation callback boundary; observer failures cannot kill the serial worker. Inputs and returned lists remain defensive; shutdown rejects new writes and clears pending work.
- **Final automated gate**: clean build passed with 184 JVM tests, 24 Pixel 7a API 36 instrumentation tests, lint 0 errors/122 warnings, debug and unsigned R8 release assembly, release DEX privacy verification, and clean `git diff --check`.
- **Artifacts**: debug APK 79,131,957 bytes, SHA-256 `8A84332BB1341B20EF2992CCD09002C69D8E5989C216F6A684336EB61682CC42`; unsigned release APK 70,877,265 bytes, SHA-256 `5B42E8698E365820C7751F484EE186082358FE9B3D2F1E358D3B113C393232E9`.

## Task 9.13 local implementation evidence

- **Planning / implementation**: local checkpoint `mini-app-translator-vp-p9-t13`; implementation `489e569`. No push, done/release tag, version, signing, telemetry, backend, or permission change.
- **Diagnostics/privacy**: a 16-event enum-only ring and ≤128-byte process summary preserve sanitized lifecycle/error categories; API 30+ maps the latest platform exit without reading descriptions, traces, process names, memory samples, or identifiers. Settings exports a fixed-schema ≤8 KiB report through SAF only.
- **Visibility**: scoped Messenger/Handler, service-start/bind, permission, and foreground-promotion failures now produce bounded categories instead of raw `printStackTrace()` output or invisible generic failure only.
- **Final automated gate**: 201 JVM tests, 26 Pixel 7a API 36 instrumentation tests, lint 0 errors/122 warnings, debug and unsigned release assembly, R8 DEX privacy verification, and clean `git diff --check`.
- **Artifacts**: debug APK 79,370,448 bytes, SHA-256 `497EF8EF079F7044FBA9B50087855BCE9F58CBC136E5C497A46386E3F50F271C`; unsigned release APK 71,006,077 bytes, SHA-256 `A47DC92E8D7A9781224F6D8723ACBFB79754649E5D5874281A40ADB4A31DCE5C`.
- **Persistence**: PM authorized a fast-forward of the accumulated local chain; `HEAD == origin/master == 7b876e2`, ahead/behind `0/0`, before this closeout state. The pre-existing `.viepilot/debug/` remains untracked and untouched.

## Task 9.14 local implementation evidence

- **Planning / implementation**: `bbcdce7` / `a961e31`; local only. No push, tag, version, dependency, manifest, signing, or physical-device claim.
- **Promotion/bootstrap**: both services promote with exact microphone / connected-device types before TTS, engines, controller, wake lock, SCO helper, or mode listeners. The explicit bootstrap state machine and bounded early-bind transport make partial init and cancellation reversible.
- **Permissions**: Activity Result owns a saved request mode/token; API 36 `Activity.recreate()` proved that the new instance consumes one grant exactly once. Denial and failed bootstrap clear the persisted route to Pairing.
- **Verification**: 213 JVM tests, 30 Pixel 7a API 36 instrumentation tests, lint 0 errors/122 warnings, debug/unsigned release/R8 privacy PASS, clean diff, and no fatal/ANR/foreground-deadline logcat match.
- **Artifacts**: debug APK 79,298,281 bytes, SHA-256 `0AE132A36023EB5D0A0471C57E528944F936C88AECE231C8C46D5D3796E09B3F`; unsigned release APK 71,006,077 bytes, SHA-256 `B9A9C698BA118142E9C2981C33792F6B09F6C83E799E23EA31EF838D11BCD364`.
- **Boundary**: Task 9.15 still owns generation-safe view/snapshot callback delivery; Task 9.17 still blocks physical APK handoff.

## Task 9.15 local implementation evidence

- **Local implementation commit**: `455360f` (task-specific code, tests, Task 9.15, and BUG-034 only); no push or tag.
- **Behavior**: Both mode views create an empty adapter before binding. Service final-message storage and revision dispatch share one lock; bounded attributes snapshots carry that revision. A generation-scoped gate buffers, orders, and deduplicates live callbacks, while cancellable attribute requests and communicator teardown suppress old replies. Walkie language-dialog callbacks also carry a dismissal token.
- **Verification**: clean build passed 217 JVM tests, lint 0 errors/121 warnings, and debug assembly. Full Pixel 7a API 36 instrumentation passed 33/33; the focused updated UI suite passed 3/3 for both modes, including same-Fragment reconnect. `git diff --check` passed.
- **Artifact**: debug APK 79,314,659 bytes, SHA-256 `A05D743607816A502AC484C31C75DA27080B05564747BAB3CDDABCA93BA104F8`.
- **Control point**: implementation remains `in_progress` until PM diff review and Git persistence. Local `HEAD` was three commits ahead of `origin/master` before this task, PM-owned changes remain dirty, and this task forbids push. Phase progress stays 13/18; no physical-device or release PASS is claimed.

## Tasks 9.16–9.18 local evidence — 2026-09-30

- **9.16**: local `eb2fc74` bounded translation/Bluetooth queues and final UI history; 225/225 JVM tests, 35/35 API 36 instrumentation tests, lint 0 errors/121 warnings, debug/release/R8 privacy PASS. `largeHeap` removed. Request `BUG-035` remains in progress until PM persistence.
- **9.17**: local `9b23e35` added the reproducible APK qualification gate and fixed a real cancel-before-bind foreground deadline. Baseline pre-9.13 APK SHA-256 `2DF29D15487D3EEE730B5EA0678AB0D9131436265913DFD4F0FD331F6C35E619`; candidate SHA-256 `A9BC3BFF07F64B16A8F0F3DFCA25C73FD6F5DA695583A6C4357DFD9C362A2F41`. The API 36 fresh/upgrade gate passed 29/29 cases and 29 normal exit reasons. API 23/31/34 remain BLOCKED without runnable devices/images; see `evidence/TASK-9.17-APK-QUALIFICATION.md`.
- **9.18**: current state was reconciled across ROADMAP, TRACKER, HANDOFF, Phase 9/5, Task 9.7 continuation, and active request summaries. The read-only guard passes on the current tree and fails five deliberately stale fixtures with field-specific errors. Phase 9 remains 13/18 complete because PM review and remote Git persistence have not passed. Task 9.7 remains release NO-GO; no physical handoff, tag, push, signing, or version change is claimed.
