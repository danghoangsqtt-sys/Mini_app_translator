# Task 9.16 — Bounded session queues and Binder-safe history

**Status**: in_progress — local automated gate passed; PM review and remote Git persistence pending
**Request**: `BUG-035`
**Depends on**: Task 9.15

## Objective

Bound every release-reachable voice/Bluetooth session queue by count and retained bytes, define recoverable backpressure, and keep every Messenger/Binder snapshot far below the process-wide transaction limit without changing the Bluetooth wire protocol.

## Paths

- `app/src/main/AndroidManifest.xml` only to remove `android:largeHeap` if the bounded implementation passes without it
- `app/src/main/java/com/bluetooth/communicator/BluetoothCommunicator.java`
- `app/src/main/java/com/bluetooth/communicator/Message.java`
- `app/src/main/java/com/bluetooth/communicator/OutboundMessageQueue.java` (new)
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationService.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceTranslationFragment.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/_conversation/ConversationService.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/_conversation/ConversationOnDeviceController.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/communication/ConversationBluetoothCommunicator.java`
- `app/src/main/java/nie/translator/rtranslatordevedition/tools/collections/BoundedByteQueue.java` (new)
- `app/src/main/java/nie/translator/rtranslatordevedition/voice_translation/VoiceMessageHistory.java` (new)
- `app/src/test/java/nie/translator/rtranslatordevedition/tools/collections/BoundedByteQueueTest.java` (new)
- `app/src/test/java/com/bluetooth/communicator/OutboundMessageQueueTest.java` (new)
- `app/src/test/java/nie/translator/rtranslatordevedition/voice_translation/_conversation_mode/_conversation/ConversationOnDeviceControllerTest.java`
- `app/src/androidTest/java/nie/translator/rtranslatordevedition/voice_translation/VoiceMessageHistoryInstrumentedTest.java` (new)
- `app/src/androidTest/java/nie/translator/rtranslatordevedition/voice_translation/VoiceUiSnapshotInstrumentedTest.java`

## File-Level Plan

- `BoundedByteQueue.java`: own count/byte admission, FIFO removal, exact release, close/reset, and overflow-safe arithmetic for both incoming and outbound work.
- `ConversationOnDeviceController.java` and its JVM test: bound accepted translation work to 16 entries/256 KiB, reject newest on overload with a coalesced BUSY result, and preserve accepted FIFO and generation cleanup.
- `Message.java`, `OutboundMessageQueue.java`, `BluetoothCommunicator.java`, `ConversationBluetoothCommunicator.java`, and `ConversationService.java`: copy outbound bytes at admission; bound text/control and data to their locked budgets before posting to the main thread; expose a coalesced sanitized rejection callback and reserve room for control traffic without changing wire framing.
- `VoiceMessageHistory.java`, `VoiceTranslationService.java`, `VoiceTranslationFragment.java`, and the Android tests: retain at most 200 final messages/256 KiB; measure complete attributes Bundles with `Parcel` and return newest entries under 128 KiB with truncation metadata.
- `AndroidManifest.xml`: remove `largeHeap` only after the clean build, stress, and runtime gates pass.

## Locked initial budgets

- Incoming translation lane: at most 16 queued payloads and 256 KiB retained UTF-8 payload bytes.
- Pending Bluetooth text/control: at most 32 entries and 256 KiB retained payload bytes.
- Pending Bluetooth data: at most 4 entries and 1 MiB retained payload bytes; each item must still satisfy the existing 256 KiB channel limit.
- Service/UI history: at most 200 final messages and 256 KiB retained text; partial previews are never retained as history.
- One attributes reply: most-recent messages only, measured serialized `Parcel` size at or below 128 KiB.

## Plan

1. Centralize overflow-safe byte accounting with defensive copies; reject negative/overflowed sizes and release counters exactly once on success, failure, cancellation, disconnect, and teardown.
2. Preserve FIFO for accepted Conversation translation work. On overflow, reject newest peer work, continue the existing queue, and emit one coalesced sanitized busy/overflow signal without including payload or identity.
3. Bound vendored transport output queues without altering headers/fragments. Never silently drop disconnect/control semantics; apply explicit rejection/callback behavior before allocation where possible.
4. Retain only final bounded UI history. Build a measured recent snapshot for `GET_ATTRIBUTES`; if the byte ceiling is reached, stop before adding the next message and return truncation metadata.
5. Remove `android:largeHeap="true"` if the full stress/runtime gate passes; otherwise document the unrelated measured requirement instead of using it as queue protection.
6. Stress with at least 10,000 offered translations/messages, stalled callbacks, reconnect/teardown, near-limit UTF-8, counter overflow attempts, and repeated attribute restores.

## Acceptance criteria

- [x] All four queues/histories remain within both count and byte budgets under stalled or hostile input.
- [x] Overflow is recoverable, sanitized, observable, and preserves accepted FIFO work and Bluetooth framing.
- [x] Every attributes reply is measured at or below 128 KiB and reports truncation; repeated parcel restores passed on API 36.
- [x] Disconnect/close releases retained bytes and rejects new work; generation and head checks suppress late callbacks.
- [x] Stress tests and normal Conversation/Walkie behavior pass without a larger heap.

## Local implementation evidence — 2026-09-30

- 225/225 JVM tests passed, including 10,000-offer translation, outbound text/data, and overflow/close stress. The API 36 emulator passed 35/35 instrumentation tests, including 10,000-final history retention and 20 repeated measured parcel restores.
- Clean `testDebugUnitTest lintDebug assembleDebug assembleRelease verifyReleasePrivacy` passed. Lint: 0 errors/121 warnings. A final callback-order/queue-label adjustment passed focused `testDebugUnitTest assembleDebug`; resulting debug APK: 79,440,385 bytes, SHA-256 `A800BFDEB8BDE5EC22F965A34D31C86F7BEBE6548DDF01269F288A8E7160B6C9`. `git diff --check` passed.
- Bluetooth rejects new outbound work while disconnected or reconnecting, preserves the in-flight channel callback across reconnect, and invalidates late callbacks after teardown. The existing public send methods and wire frames are unchanged. `android:largeHeap` was removed after the bounded implementation passed.
- Task 9.17 must still verify fresh/upgrade service lifecycles. Task 9.16 remains `in_progress` because this local result has not passed the PM/Git persistence gate; no physical-device or release PASS is claimed.

## Verification

```powershell
.\gradlew.bat testDebugUnitTest --console=plain --no-daemon
.\gradlew.bat clean testDebugUnitTest lintDebug assembleDebug assembleRelease verifyReleasePrivacy --console=plain --no-daemon
.\gradlew.bat connectedDebugAndroidTest --console=plain --no-daemon
git diff --check
```

## Forbidden changes

- No Bluetooth wire-format/API break, silent control-frame loss, payload logging, unbounded retry queue, dependency upgrade, version bump, tag, push, or physical-device PASS.
- Do not use `largeHeap`, GC calls, or swallowed `OutOfMemoryError` as the bounding mechanism.
- Do not touch `.viepilot/debug/`.
