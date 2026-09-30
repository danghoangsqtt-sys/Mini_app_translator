# Task 9.7 — Full regression and release-candidate gate

**Status**: blocked / release NO-GO — Tasks 9.15–9.17 passed local automated gates, but PM/Git persistence and API/physical/human gates remain open; no physical APK handoff yet
**Depends on**: Tasks 9.1–9.6 and 9.8–9.17; Task 9.18 must pass before phase closeout; the historical `a9d04d7` recovery remains evidence, not final approval
**Owner split**: PM owns the gate, evidence, release decision, state, version/signing/tag/push; implementation changes are allowed only for defects proven during this task

## Objective

Prove the no-key flow across the supported Android range and two physical phones, record a reproducible release-candidate evidence package, and refuse release approval until every mandatory human/device/signing gate is satisfied.

## Locked release decision

- A passing API 36 emulator run is automated evidence, not a substitute for API 23/31/34 or physical-device validation.
- Two physical Android phones are mandatory for Bluetooth discovery/connection, SCO/audio routing, Conversation exchange, and alternating WalkieTalkie turns.
- Publisher/controller identity, privacy contact, legal approval, release keystore access, version assignment, signed artifact, release tag, and publication require explicit maintainer input.
- Do not invent legal identity, generate or replace a production signing key, bump the version, create a release tag, or publish an unsigned/debug artifact.
- Any shipping-code defect found here must receive a focused regression test and a separately reviewable fix before the affected gate can pass.
- The 2026-09-29 crash-prevention findings must pass Tasks 9.13–9.17, including the executable API 36 fresh/upgrade qualification gate, before Gate C resumes.
- Task 9.18 must reconcile current state and pass its drift check before Phase 9 closeout; it does not waive any Gate B/C/D requirement.

## Locked paths

- `.viepilot/phases/phase-9-no-key-translation/tasks/TASK-9.7.md`
- `.viepilot/phases/phase-9-no-key-translation/PHASE-STATE.md`
- `.viepilot/phases/phase-9-no-key-translation/evidence/TASK-9.7-QA.md`
- `.viepilot/TRACKER.md`
- `.viepilot/HANDOFF.json`
- `.viepilot/requests/BUG-032.md`
- `.viepilot/requests/BUG-033.md`
- `images/call_icon.png`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationActivity.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationFragment.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/_conversation/main/ConversationMainFragment.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_walkie_talkie_mode/_walkie_talkie/WalkieTalkieFragment.java`
- `app/src/main/res/layout/fragment_pairing.xml`
- `app/src/main/res/drawable-nodpi/call_icon.png`
- `app/src/main/res/drawable/walkie_talkie_white_icon.png` (remove blank placeholder)
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-it/strings.xml`
- `app/src/test/java/nie/translator/rtranslatordevedition/voice_translation/VoiceServiceLaunchPolicyTest.java`
- `app/src/test/java/nie/translator/rtranslatordevedition/voice_translation/WalkieTalkieIconContractTest.java`
- `CHANGELOG.md`
- `app/build/outputs/apk/debug/app-debug.apk` (generated evidence only; never commit)
- `app/build/reports/tests/testDebugUnitTest/` (generated evidence only; never commit)
- `app/build/reports/lint-results-debug.html` and `app/build/reports/lint-results-debug.xml` (generated evidence only; never commit)
- `app/build/outputs/androidTest-results/connected/` (generated evidence only; never commit)

No application source, resource, Gradle, README, privacy, or CHANGELOG path is in scope unless a reproduced defect or separately approved release action makes that edit necessary.

## File-Level Plan

- `TASK-9.7.md`: lock the gate boundary, exact evidence, blocked conditions, and forbidden release actions.
- `PHASE-STATE.md`: move 9.7 to `in_progress`, then record automated results without incrementing 6/7 until every mandatory gate passes.
- `evidence/TASK-9.7-QA.md`: record environment inventory, exact commands, test/lint counts, APK size/hash/install result, runtime smokes, matrix status, defects, and blockers.
- `TRACKER.md`: keep the project-level phase/task status and decision log synchronized with the evidence.
- `HANDOFF.json`: expose the exact resume point and the human inputs still required.
- `BUG-032.md`: preserve the physical report, deterministic API 36 stack trace, permission precondition, and physical retest requirement.
- `VoiceTranslationActivity.java`: refuse to call `startForegroundService()` until the runtime permissions required by the declared foreground-service types are present, returning a recoverable reason instead.
- `VoiceTranslationFragment.java`, `ConversationMainFragment.java`, and `WalkieTalkieFragment.java`: request microphone permission before service launch, resume binding only after grant, and leave the persisted mode safely after denial.
- `images/call_icon.png`, `drawable-nodpi/call_icon.png`, `fragment_pairing.xml`, and localized strings: retain the supplied source asset and use it as the visible WalkieTalkie action icon with an accurate accessibility label.
- Focused JVM contracts: cover the launch-permission truth table, enforce guard-before-start ordering, and reject a blank/opaque replacement icon.
- `CHANGELOG.md`: record both reproduced customer-visible fixes under Unreleased without changing the application version.

## 2026-09-29 physical incident recovery plan

- Reproduction: on API 36, revoke `RECORD_AUDIO`, persist/open WalkieTalkie, and wait past the foreground-service deadline. Baseline terminates with `RemoteServiceException$ForegroundServiceDidNotStartInTimeException` from `VoiceTranslationActivity.startWalkieTalkieService()`.
- Root cause: both modes call `ContextCompat.startForegroundService()` before microphone permission is guaranteed. `VoiceTranslationService.promoteToForeground()` then returns without calling `startForeground()`, which leaves Android's mandatory foreground-start deadline armed and kills the process. Persisted WalkieTalkie state replays the crash after relaunch.
- Repair: perform a caller-side permission preflight before every foreground-service start and make the fragments own the permission-request/retry lifecycle. The service retains its defensive permission check but is never deliberately launched into an impossible promotion state.
- UI repair: replace the existing opaque white `walkie_talkie_white_icon.png` affordance with the user-supplied transparent `call_icon.png`; do not redraw or reinterpret the supplied artwork.
- Verification: focused JVM tests, full JVM/lint/debug build, API 36 instrumentation, deterministic denied-permission cold/relaunch smoke held beyond the service deadline, granted-permission Walkie service smoke, icon resource inspection, and `git diff --check`.

## Best practices

- Preserve evidence provenance: include UTC/local timestamps, Git SHA, device serial/model/API, exact command, result, and artifact hash.
- Treat skipped, unavailable, or unobserved behavior as BLOCKED/NOT RUN, never PASS.
- Use a fresh app-data/install path for onboarding and credential-free smoke; restore any emulator network, permission, font-scale, and accessibility setting changed during testing.
- Keep generated reports/APKs out of Git and leave pre-existing `.viepilot/debug/` untouched.
- Re-run the narrowest relevant test after a defect fix, then repeat the complete blocking gate.
- Keep Java 8/minSdk 23 compatibility and never weaken current secret/privacy safeguards to make a test pass.

## Gate A — Automated repository and API 36 emulator evidence (must be rerun after Task 9.17)

1. Confirm clean canonical `master`, `HEAD == origin/master` at the planning start point, and only the pre-existing `.viepilot/debug/` untracked state.
2. Run:

```powershell
.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug --console=plain --no-daemon
.\gradlew.bat connectedDebugAndroidTest --console=plain --no-daemon
git diff --check
```

3. Record JVM/instrumentation counts, lint errors/warnings, debug APK byte size and SHA-256.
4. Fresh-install the debug APK on the API 36 emulator without any credential, cold-launch it, relaunch it, force-stop/relaunch it, and check for FATAL/ANR.
5. Exercise microphone/Nearby deny, grant, revoke, and re-grant paths where the emulator/runtime exposes them; record unsupported paths as NOT RUN.
6. Record the already implemented no-key/on-device source guards and scan active UI/docs for obsolete RTranslator, `$300`, or false BLE-required claims.

## Gate B — Supported Android version matrix

- API 23, 31, 34, and 36: fresh launch, onboarding/relaunch, process recreation, permissions appropriate to that SDK, and a bounded Conversation/Walkie lifecycle smoke.
- A platform directory alone is insufficient; each row requires an attached device or runnable emulator system image and recorded serial/model/API.
- Installing large SDK system images requires separate maintainer approval. Missing images/devices remain BLOCKED.

## Gate C — Mandatory physical-device and product QA

- Two physical phones: discovery, permission denial/recovery, connect/disconnect/reconnect, background/foreground, Bluetooth Conversation exchange, SCO/audio routing, and alternating WalkieTalkie source directions.
- Speech recognizer present/absent and truthful system-fallback disclosure.
- Model download success/failure/cancel/delete, low-storage behavior, and airplane-mode translation with a previously downloaded model.
- Light/dark, adaptive icon/splash, TalkBack navigation/labels/focus order, and 200% font without clipped critical controls.
- No active RTranslator branding, obsolete `$300` claim, false BLE gate, hidden Cloud fallback, or credential requirement.

## Gate D — Legal, signing, and release approval

- Maintainer supplies/approves publisher/data-controller identity, privacy contact, applicable jurisdiction copy, and legal sign-off.
- Maintainer supplies/authorizes the production release signing configuration; no key material is committed or printed in evidence.
- PM reviews all diffs/evidence and confirms zero unresolved Critical/High defects.
- Only after explicit approval: assign the next `versionCode` and target `versionName 1.3.0`, build/verify the signed artifact, record certificate/artifact fingerprints, update release notes/state, create the release tag, and push/publish as separately authorized.

## Acceptance criteria

- [ ] Gate A is rerun after Tasks 9.13–9.17 with zero test failures, zero lint errors, exact artifact/install evidence, and no unresolved Critical/High defect in the exercised scope.
- [ ] Gate B passes on API 23, 31, 34, and 36 with per-device evidence.
- [ ] Gate C passes on two physical phones, including Bluetooth/SCO, no-key speech/translation, offline-model, accessibility, and visual checks.
- [ ] Gate D has approved legal identity/privacy copy, authorized signing, reviewed version assignment, signed artifact evidence, and explicit release approval.
- [ ] PM reviews the final diff, state files, evidence, and Git/remote/tag state.

## Forbidden changes

- No release PASS, phase completion, version bump, signed-release claim, release tag, or publication while any Gate B/C/D row is BLOCKED or NOT RUN.
- No production keystore generation/replacement, secret material in Git/logs, force push, rebase, history rewrite, or deletion of `.viepilot/debug/`.
- No broad refactor, dependency upgrade, Wi-Fi Hotspot work, Cloud runtime selector/fallback, or unrelated backlog cleanup.

## Completion evidence

The 2026-09-29 recovery implementation is `a9d04d73621276f7d5390d25e9e2ec49f21e136e`. Both mode callers now prevent an impossible foreground-service start while microphone permission is absent, the fragments own the grant/denial retry safely, and the supplied transparent Walkie icon replaces the blank placeholder. Deterministic API 36 deny/grant/relaunch smokes passed, including a microphone foreground-service type check. The clean gate passed 189 JVM tests, 24 API 36 instrumentation tests, lint 0 errors/122 warnings, debug/unsigned release assembly, R8 privacy verification, and clean diff checks. Debug APK: 79,279,141 bytes, SHA-256 `2DF29D15487D3EEE730B5EA0678AB0D9131436265913DFD4F0FD331F6C35E619`.

The subsequent audit proved this evidence does not cover permission-result recreation, promotion-before-heavy-initialization, message-before-snapshot, callback-after-view teardown, or unbounded runtime/Binder state. Tasks 9.13–9.17 now block Gate C. Only after Task 9.17 passes may the same two phones retest Conversation and WalkieTalkie, then complete connect/relaunch/disconnect/reconnect, peer-image, speech, Bluetooth/SCO, and offline-model QA. Gates B/D and the human accessibility/product review remain blocked. Canonical detail is in `evidence/TASK-9.7-QA.md`; Task 9.7 remains release NO-GO until all four gates pass.
