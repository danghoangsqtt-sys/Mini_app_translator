# Task 9.14 — Promotion-first voice services and recreation-safe permissions

**Status**: done — automated/API 36/release PASS
**Requests**: `BUG-015`, `BUG-032`
**Depends on**: Task 9.13

## Objective

Make both voice-service boot paths promotion-first and deterministic, move permission-result ownership out of transient Fragment booleans, and guarantee that failure, denial, recreation, cancellation, and teardown return to a safe state without an orphan service, wake-lock reacquisition, or persisted crash route.

## Paths

- `app/src/main/AndroidManifest.xml` only if the existing declarations need a verified correction
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationActivity.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationFragment.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationService.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/_conversation/ConversationService.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/_conversation/main/ConversationMainFragment.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_walkie_talkie_mode/_walkie_talkie/WalkieTalkieService.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_walkie_talkie_mode/_walkie_talkie/WalkieTalkieFragment.java`
- New narrowly scoped launch/permission state-machine classes under `voice_translation/`
- Focused tests under `app/src/test/` and `app/src/androidTest/`

## Plan

1. Make base/subclass `Service.onCreate()` minimal: no TTS, engine, model, wake-lock, Bluetooth helper, controller, or listener initialization before the start intent is validated and foreground promotion succeeds.
2. Introduce one explicit service bootstrap state machine (`NEW → PROMOTED → INITIALIZING → READY → STOPPING → CLOSED`). Promote once with `ServiceCompat.startForeground()` and the minimum declared types before expensive work; rollback partial initialization in reverse order.
3. Move permission requests to an Activity-owned Activity Result flow with a saved pending-mode/token. A recreated Activity restores enough state to interpret grant/deny exactly once; Fragments never own a transient `waitingForServicePermission` flag.
4. Re-check prerequisites at caller and service boundaries, normalize launch/promotion exceptions to sanitized diagnostic categories, clear the persisted mode on terminal failure, and show one actionable recovery result even before service binding completes.
5. Make wake-lock/timer ownership generation-guarded. `onDestroy()` closes the generation before cancelling callbacks, and no late timer/helper callback may reacquire resources.
6. Add deterministic delay/failure seams and runtime tests for denied, granted, permanently denied, Activity recreation during the prompt, launch cancellation, slow initialization beyond five seconds, promotion failure, null restart, and repeated start/stop.

## Implementation notes

- `VoiceTranslationService.java`: keep `onCreate()` allocation-free apart from framework/base state; validate the start intent and required permissions, promote to foreground, then initialize TTS/output and invoke the mode hook. Centralize exact-once rollback/teardown and reject binding/commands until `READY`.
- `VoiceServiceBootstrapState.java`: add a synchronized, runtime-neutral state machine for `NEW -> PROMOTED -> INITIALIZING -> READY -> STOPPING -> CLOSED`; illegal and duplicate transitions must be harmless and testable without Android.
- `ConversationService.java`: move controller, handlers, SCO helper/callback, communicator callback, and wake-lock setup behind the post-promotion hook. Close the lifecycle generation before teardown and guard every posted/timer callback so it cannot restart SCO or reacquire a wake lock after closure.
- `WalkieTalkieService.java`: move language restore, controller, and Messenger handler behind the post-promotion hook; apply start-intent languages only after promotion and make partial-init cleanup null-safe.
- `VoiceServicePermissionState.java`: add a runtime-neutral request/token state machine that survives Activity recreation, permits only one pending launch/result, and consumes a granted continuation exactly once.
- `VoiceTranslationActivity.java`: own the microphone Activity Result launcher, save/restore permission state, deliver a grant only to the active matching mode, and return denial/cancellation to Pairing while clearing the persisted crash route and stopping both voice services.
- `VoiceTranslationFragment.java`: remove Fragment request-code/boolean ownership, delegate permission preparation to the Activity, and make all input actions no-op/deactivate safely while no live communicator exists.
- `ServiceConnectionHandle.java`: distinguish framework binding from the first READY attribute snapshot so cancellation during asynchronous bootstrap stops an otherwise orphan started service while an established background mode keeps its existing behavior.
- `ConversationMainFragment.java` and `WalkieTalkieFragment.java`: declare their permission mode and keep delayed connection attempts cancellable across stop/recreation; guard mode-specific communicator actions.
- JVM tests: cover every bootstrap transition, permission grant/deny/recreation/cancel path, promotion-before-heavy-init source ordering, and late wake-lock callback suppression.
- API 36 instrumentation: execute the production services through granted start/bind/stop/repeat/null-restart paths, keep them alive beyond the foreground deadline, and exercise Activity recreation around the permission flow without claiming physical-device PASS.

## Acceptance criteria

- [x] Both services promote before any TTS/engine/wake-lock/Bluetooth/controller initialization.
- [x] Grant resumes one intended mode exactly once after Activity/Fragment recreation; denial/permanent denial returns to Pairing and clears the persisted voice mode exactly once.
- [x] No UI action can call a null/stale communicator while permission or service connection is pending.
- [x] Slow/failing initialization cannot trigger `ForegroundServiceDidNotStartInTimeException`, ANR, orphan notification/service, or crash-loop persistence.
- [x] Start, promotion, partial initialization, cancellation, and teardown are idempotent; late wake-lock/helper callbacks are suppressed.
- [x] API 36 runtime tests wait beyond the foreground deadline and assert process survival, correct service type, and no fatal/ANR.

## Verification

```powershell
.\gradlew.bat testDebugUnitTest --console=plain --no-daemon
.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug --console=plain --no-daemon
.\gradlew.bat connectedDebugAndroidTest --console=plain --no-daemon
git diff --check
```

## Forbidden changes

- No weaker/false foreground-service type, background-start exemption claim, automatic permission grant, hidden Cloud fallback, dependency upgrade, version bump, tag, push, or physical-device PASS.
- Do not treat `stopSelf()` after failed promotion as sufficient without a runtime test proving the process stays alive beyond the platform deadline.
- Do not touch `.viepilot/debug/`.

## Evidence

- Planning / implementation: `bbcdce7` / `a961e31`; no push, tag, version, signing, dependency, manifest, or physical-device claim.
- Bootstrap: both services synchronously promote with their exact typed platform overload, then initialize behind `NEW -> PROMOTED -> INITIALIZING -> READY`. A bounded 32-message transport bridges early bind traffic; debug-only delay/failure seams prove six-second initialization, rollback, stop/start, and cancellation paths.
- Compatibility decision: the resolved `androidx.core:core:1.9.0` exposes only `ServiceCompat.stopForeground`, not `ServiceCompat.startForeground`; the existing typed platform `startForeground` overload is therefore retained instead of violating the no-dependency-upgrade rule.
- Permission ownership: Activity Result plus a saved mode/token survives real `Activity.recreate()` on API 36; the new Activity consumes one grant exactly once. Denial/failure clears the persisted route to Pairing; Fragments contain no request-code boolean.
- Lifecycle: mode resources are created only after promotion; teardown closes generation state before controllers, SCO helper, timers, and wake locks. Cancellation before the first READY snapshot stops an otherwise orphan service.
- Verification: 213 JVM tests and 30 Pixel 7a API 36 instrumentation tests passed with zero failures/errors/skips; the production tests hold both Walkie and Conversation initialization for six seconds, verify exact foreground types, force initialization failure, restart Walkie, and recreate the Activity during a pending permission continuation.
- Clean/release gates: lint `0 errors / 122 warnings`; debug and unsigned R8 release assembly PASS; release DEX privacy gate PASS; `git diff --check` clean; API 36 logcat contained no FATAL, ANR, `ForegroundServiceDidNotStartInTimeException`, or `RemoteServiceException` match.
- Debug APK: 79,298,281 bytes; SHA-256 `0AE132A36023EB5D0A0471C57E528944F936C88AECE231C8C46D5D3796E09B3F`.
- Unsigned release APK: 71,006,077 bytes; SHA-256 `B9A9C698BA118142E9C2981C33792F6B09F6C83E799E23EA31EF838D11BCD364`.
