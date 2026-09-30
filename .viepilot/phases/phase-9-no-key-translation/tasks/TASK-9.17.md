# Task 9.17 — Executable APK crash-regression qualification gate

**Status**: in_progress — local API 36 APK gate passed; PM review and remote Git persistence pending
**Request**: `ENH-013`
**Depends on**: Tasks 9.13–9.16

## Objective

Turn the repeated manual failure routes into one reproducible APK-level gate that builds, installs, upgrades, drives real permission/service lifecycles, waits beyond platform deadlines, inspects process/service state, and refuses to hand off an APK if any fatal, ANR, unexpected exit, or orphan service is observed.

## Paths

- `scripts/qa/voice-service-qualification.ps1` (new)
- `app/src/androidTest/java/nie/translator/rtranslatordevedition/voice_translation/VoiceServiceQualificationInstrumentedTest.java` (new)
- `app/src/androidTest/java/nie/translator/rtranslatordevedition/voice_translation/QualificationSeedInstrumentedTest.java` (new; baseline-compatible framework-only fixture)
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationActivity.java` (narrow foreground cancellation race fix found by the executable gate)
- `app/build.gradle` only for deterministic QA tasks/test options
- `.gitignore` only for generated qualification reports/baseline APKs
- `.viepilot/phases/phase-9-no-key-translation/evidence/TASK-9.17-APK-QUALIFICATION.md` (summary evidence only)
- `.viepilot/phases/phase-9-no-key-translation/evidence/TASK-9.7-QA.md` (Gate A follow-up evidence)
- `.viepilot/TRACKER.md` and `.viepilot/HANDOFF.json` (current gate summary)
- Focused JVM source/contract tests under `app/src/test/`

## Required matrix

1. Fresh install: persisted Pairing, denied microphone, denied Nearby where applicable, grant, permanent denial, revoke/regrant, force-stop/relaunch.
2. Persisted modes: Conversation and Walkie cold launch with denied/granted prerequisites; hold each run beyond the foreground-service deadline.
3. Real services: start, bind, cancel-before-bind, recreate during permission, background/foreground, stop, repeated start/stop, and process relaunch.
4. Upgrade: install a captured pre-Task-9.13 baseline APK, seed Conversation/Walkie persisted state through test instrumentation, install the candidate with `-r`, and verify safe migration/recovery without clearing app data.
5. Stress: message-before-snapshot, stalled translation/output queues, bounded history restore, and service teardown while work is pending.

## Plan

### File-level implementation plan — 2026-09-30

- `QualificationSeedInstrumentedTest.java`: seed only the persisted fragment integer in the pre-9.13 debug APK using Android framework APIs; verify the value before replacing the APK.
- `VoiceServiceQualificationInstrumentedTest.java`: run real Activity/Service fresh and upgrade scenarios with denied/granted runtime permissions, foreground holds beyond ten seconds, service type, process/cleanup assertions, and mode-specific persistence checks.
- `VoiceTranslationActivity.java`: after a foreground-service launch is accepted, wait for real promotion before stopping an orphan cancelled launch so Android cannot time out a start that was stopped before `onStartCommand`.
- `voice-service-qualification.ps1`: resolve the local SDK, build and hash the candidate and baseline, select a connected API device, install/reinstall without clearing upgrade state, invoke named instrumentation, check logcat/process/service state, and emit a sanitized summary with nonzero failure on mandatory API 36.
- `TASK-9.17-APK-QUALIFICATION.md`: record only verified test counts, APK hashes, API availability, and remaining physical/human gates.

The first production-class cancel-before-bind case exposed `ForegroundServiceDidNotStartInTimeException` after `startForegroundService()` was cancelled before the service's first `onStartCommand`. The foreground-safe orphan stop fix and full gate passed on API 36.

### Gate A follow-up — 2026-09-30

The first full `connectedDebugAndroidTest` run after Task 9.17 executed qualification-only methods without the APK install, permission, and persisted-state setup supplied by the orchestrator; 5 of 48 tests failed on unmet setup assertions. Before changing the harness, keep this task `in_progress` and repair its two existing paths: `VoiceServiceQualificationInstrumentedTest.java` requires an explicit orchestration argument, and `voice-service-qualification.ps1` supplies that argument and rejects skipped instrumentation for named cases. The broad connected suite should report those cases as intentionally skipped; the APK qualification command must still execute them with no skips. Re-run both suites and record the result in the qualification and Task 9.7 evidence. No production behavior changes are planned for this follow-up.

1. Capture and hash the baseline debug APK before shipping-code implementation begins; keep generated baseline/candidate APKs and raw reports under ignored `app/build/` paths.
2. Add instrumentation hooks that exercise production Activity/Service classes and persist only test-owned state. No test-only component or bypass may ship in the main manifest/source set.
3. Add a PowerShell orchestrator using the configured Android SDK `adb`: build APKs, install/uninstall/upgrade, grant/revoke permissions, run named instrumentation cases, wait at least 10 seconds for foreground-start cases, inspect `dumpsys activity services`, and capture bounded logcat/process-exit evidence.
4. Fail on `FATAL EXCEPTION`, `ForegroundServiceDidNotStartInTimeException`, foreground-service ANR, instrumentation crash, unexpected PID death, orphan Conversation/Walkie service, nonzero test failure, or missing expected foreground type.
5. Sanitize reports: include commit/APK hash/device/API/test/state counters only; exclude speech/translation text, peer identity/address, credentials, audio, raw stack traces, and stable device identifiers.
6. Require API 36 to pass before producing the user handoff APK. Run API 23/31/34 when a runnable image/device exists and record unavailable lanes as BLOCKED, never PASS. Physical Bluetooth/SCO still belongs to Task 9.7.

## Acceptance criteria

- [x] One documented command runs the complete available-device gate from build through report and returns nonzero on blocked mandatory API 36 or any failed condition.
- [x] Fresh-install and upgrade-with-state paths cover both Conversation and Walkie permission/service lifecycles.
- [x] Foreground starts are held beyond 10 seconds with process survival, expected service type, and no fatal/ANR/orphan service.
- [x] The gate proves Task 9.14–9.16 regression scenarios against production classes, including the newly found cancellation race.
- [x] Generated evidence is privacy-safe, reproducible, ignored where raw, and summarized with APK SHA-256.
- [ ] Task 9.7 physical handoff remains under PM/Git persistence control despite the local API 36 PASS.

**Evidence**: `evidence/TASK-9.17-APK-QUALIFICATION.md` records 29/29 API 36 cases, 29 normal instrumentation exits, clean build/JVM/lint/R8 results, candidate/baseline hashes, and unavailable API lanes.

## Verification

```powershell
.\scripts\qa\voice-service-qualification.ps1 -Api 36 -RequireApi36
.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug assembleRelease verifyReleasePrivacy --console=plain --no-daemon
git diff --check
```

## Forbidden changes

- No claim that emulator automation replaces physical Bluetooth/SCO, no test-only bypass in `main`, no raw unsanitized log attachment in Git, no automatic SDK/system-image download without approval, and no version bump/tag/push/release claim.
- Do not touch `.viepilot/debug/`.
