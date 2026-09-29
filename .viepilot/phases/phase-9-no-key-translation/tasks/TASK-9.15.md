# Task 9.15 — Generation-safe voice UI snapshot and callbacks

**Status**: in_progress — implementation and local automated verification complete; PM review/persistence pending
**Request**: `BUG-034`
**Depends on**: Task 9.14

## Objective

Remove message-before-attributes and callback-after-view races by giving each bound UI instance one generation-scoped snapshot/event gate with explicit listener cancellation and deterministic message ordering.

## Paths

- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationService.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationFragment.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/_conversation/main/ConversationMainFragment.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_walkie_talkie_mode/_walkie_talkie/WalkieTalkieFragment.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/_conversation/ConversationService.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_walkie_talkie_mode/_walkie_talkie/WalkieTalkieService.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceMessageSnapshotGate.java` (new)
- `app/src/test/java/nie/translator/rtranslatordevedition/voice_translation/VoiceMessageSnapshotGateTest.java` (new)
- `app/src/androidTest/java/nie/translator/rtranslatordevedition/voice_translation/VoiceUiSnapshotInstrumentedTest.java` (new)

## File-Level Plan

- `VoiceTranslationService.java`: atomically store final messages and assign a revision before dispatch; return a snapshot with its revision; make attribute requests cancellable and clear them on disconnect.
- `ConversationService.java` and `WalkieTalkieService.java`: remove the now-redundant separate history write after publishing a final message.
- `VoiceMessageSnapshotGate.java`: hold a connection-scoped snapshot/event stream, sort and deduplicate revisions, and suppress events after close.
- `VoiceTranslationFragment.java`: initialize the adapter with the view, render only for the active connection and STARTED view, cancel the snapshot request, and release view references at teardown.
- `ConversationMainFragment.java` and `WalkieTalkieFragment.java`: create a new callback per connection and guard mode-specific asynchronous UI replies with that connection generation; Walkie also gives each language dialog a dismissal token.
- `CustomServiceConnection.java` and `ServiceCommunicator.java` were inspected: the existing disconnect path already invokes the communicator's overridable `stopCommunication()`. The voice communicator override now clears its listeners and queued replies, so no change to those shared files was needed.
- Focused JVM and API 36 tests: prove message-before-attributes, late attributes, duplicate/out-of-order callbacks, recreate, reconnect, and both mode views.

## Plan

1. Create the empty `MessagesAdapter` synchronously in `onViewCreated()` so rendering never depends on a later Binder reply.
2. Add a monotonically increasing service message revision. `GET_ATTRIBUTES` returns a bounded snapshot plus its revision; live message callbacks carry their revision.
3. Buffer live events until the snapshot is installed, then apply only events newer than the snapshot revision in order. Suppress duplicates, old-generation events, and late partial/final callbacks.
4. Return cancellable attribute requests. Disconnect and `onDestroyView()` clear attribute listeners, close the view generation, remove queued callbacks where possible, detach adapters/listeners, and null view references.
5. Render only when the matching view lifecycle is at least STARTED. Recovery paths may update state, but never a detached RecyclerView, Activity, dialog, or control.
6. Add deterministic tests for message-before-attributes, final/partial ordering, duplicate revision, attributes-after-stop, old generation after recreate, rapid enter/leave, and normal reconnect in both modes.

## Acceptance criteria

- [x] `mAdapter` exists with the view; callback rendering checks the active generation and STARTED lifecycle, and teardown detaches the adapter and clears view references.
- [x] Service history publication and revision assignment are atomic; the gate buffers, orders, and deduplicates callbacks around a snapshot. Final-message recovery uses the bounded 200-message snapshot; overload recovery may omit transient partial previews.
- [x] Disconnect/onDestroyView cancels attribute listeners and suppresses queued callbacks from the old connection.
- [x] Recreate/reconnect cannot render an old mode/service generation into the new Fragment.
- [x] Focused JVM and API 36 instrumentation tests pass for Conversation and WalkieTalkie.

## Verification

```powershell
.\gradlew.bat testDebugUnitTest --console=plain --no-daemon
.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug --console=plain --no-daemon
.\gradlew.bat connectedDebugAndroidTest --console=plain --no-daemon
git diff --check
```

## Local implementation evidence — 2026-09-29

- Clean `testDebugUnitTest lintDebug assembleDebug` build passed: 217 JVM tests, 0 failures/skips; lint 0 errors/121 warnings; debug APK 79,314,659 bytes, SHA-256 `A05D743607816A502AC484C31C75DA27080B05564747BAB3CDDABCA93BA104F8`.
- Full Pixel 7a API 36 instrumentation passed 33/33 with no failures/skips. The focused Task 9.15 class then passed 3/3 after adding same-Fragment reconnect coverage for both modes.
- `git diff --check` passed. The implementation is local and awaits PM diff review; the ViePilot strict Git persistence gate remains unmet because the upstream branch is three commits behind local `HEAD`, task/PM rules forbid push, and PM-owned changes remain in the working tree. No release or physical-device PASS is claimed.

## Forbidden changes

- No protocol framing change, message-content logging, UI redesign, dependency upgrade, version bump, tag, push, or physical-device PASS.
- Do not retain Fragment/View/Activity references beyond the matching view generation.
- Do not touch `.viepilot/debug/`.
