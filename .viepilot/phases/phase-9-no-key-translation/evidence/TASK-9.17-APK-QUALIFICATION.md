# Task 9.17 — APK qualification evidence

**Date**: 2026-09-30
**Result**: Local automated API 36 gate PASS; PM review and remote Git persistence pending. This is not physical Bluetooth/SCO or release approval.

## Artifacts

| Artifact | Source | Size / SHA-256 |
|---|---|---|
| Pre-Task-9.13 baseline debug APK | `92ad375f171d209711003dcf99839c64c81e17a5` | `2DF29D15487D3EEE730B5EA0678AB0D9131436265913DFD4F0FD331F6C35E619` |
| Qualified candidate debug APK | Task 9.17 working tree above local `eb2fc74` | 79,314,650 bytes / `A9BC3BFF07F64B16A8F0F3DFCA25C73FD6F5DA695583A6C4357DFD9C362A2F41` |

The baseline APK was rebuilt from the captured commit after `gradlew clean` and matched its previously recorded SHA-256. The candidate APK hash was checked again after qualification. Generated APKs, full instrumentation output, logcat, service dumps, exit-info dumps, and JSON summary remain under ignored `app/build/qualification/`.

## Automated gate

`powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\qa\voice-service-qualification.ps1 -Api 36 -RequireApi36` passed 29/29 named packaged-APK cases on the Pixel 7a API 36 emulator (`sdk_gphone16k_x86_64`). All 29 cases reported normal `USER REQUESTED` instrumentation exit reasons. No fatal exception, foreground-start deadline, ANR, or orphan Conversation/Walkie service was found by the gate.

Coverage includes fresh Pairing/Conversation/Walkie launches with denied/granted prerequisites, permanent denial, microphone revoke/regrant, force-stop/relaunch, 11-second foreground holds, Walkie background/return, direct Conversation foreground start, cancellation before bind, permission-result Activity recreation, slow/failing service initialization, repeated service start/stop, early/late UI callbacks, 10,000-final bounded history, and near-limit Parcel restore. Both persisted modes were seeded on the baseline APK and tested after `adb install -r` without clearing data, each with denied and granted permissions.

The first production cancel-before-bind case exposed `ForegroundServiceDidNotStartInTimeException`: Activity stopped a newly requested service before its first promotion. Task 9.17 now defers orphan/explicit stop until the service is observed foreground; the reproducer, immediate return to Pairing, and the full gate pass. No test-only branch was added to main source.

Clean `testDebugUnitTest lintDebug assembleDebug assembleRelease assembleDebugAndroidTest verifyReleasePrivacy` passed: 225/225 JVM tests, lint 0 errors/121 warnings, debug/release packaging and R8 privacy gate. `git diff --check` passed.

## API and release boundary

| API | Result | Reason |
|---|---|---|
| 23 | BLOCKED | No runnable image or connected device |
| 31 | BLOCKED | No runnable image or connected device |
| 34 | BLOCKED | SDK directory contains only an incomplete `.installer` placeholder; no runnable image or connected device |
| 36 | Local automated PASS | 29/29 packaged-APK cases |

No SDK image was downloaded. The same-two-phone Conversation/Bluetooth/SCO retest, speech quality, accessibility, signing, legal identity, version assignment, and release decision remain Task 9.7 gates. No physical APK handoff is claimed while PM/Git persistence remains pending.

## Task 9.7 Gate A follow-up — 2026-09-30

The first full `connectedDebugAndroidTest` run after this task exposed a qualification-harness conflict: 5/48 methods failed because the generic runner invoked APK-specific cases without the script's permission and persisted-state setup. The failures were setup assertions, not a demonstrated production crash. `VoiceServiceQualificationInstrumentedTest` now requires an explicit `qualification_orchestrated=true` argument, supplied by `voice-service-qualification.ps1`; the generic suite reports those 11 methods as intentional skips.

After the harness correction, the packaged-APK gate passed 29/29 API 36 cases with 29 normal instrumentation exit reasons and no skipped named case. The full connected suite passed with XML totals of 48 tests, 0 failures/errors, 11 intentional skips (37 executed). JVM tests passed 225/225, lint had 0 errors/121 warnings, and unsigned release assembly/R8 privacy checks passed. The debug APK remained 79,314,650 bytes with SHA-256 `A9BC3BFF07F64B16A8F0F3DFCA25C73FD6F5DA695583A6C4357DFD9C362A2F41`. This corrects the test invocation boundary only; production code and APK bytes did not change.
