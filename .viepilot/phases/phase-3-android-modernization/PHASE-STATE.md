# Phase State — Phase 3: Android Modernization

- **Status**: in progress (Task 3.1 compatibility spike only)
- **Sequenced after**: Phase 2 — Correctness & Robustness
- **Created**: 2026-09-19 via `/vp-evolve BUG-013 ENH-012` (user chose to bundle `ENH-011` in, since `BUG-013` is meaningless without it)
- **Tasks**: 0/6 complete

| Task | Request | Status |
|---|---|---|
| 3.1 — Toolchain / targetSdk upgrade | `ENH-011` | in progress: compatibility spike |
| 3.2 — Bluetooth runtime permissions (must ship with 3.1) | `BUG-013` | not started |
| 3.3 — Dependency refresh (Room, Nearby, gRPC, OAuth2, JWT) | `ENH-012` | not started |
| 3.4 — Android 12+ exported component declarations | `BUG-014` | not started |
| 3.5 — Foreground service types and permissions | `BUG-015` | not started |
| 3.6 — Blocking lint and release quality gate | 2026-09-20 `vp-audit` | not started |

## Notes

- No app version bump applied at planning time — `SYSTEM-RULES.md` versioning convention bumps `versionCode`/`versionName` on release builds, not on phase planning. Bump when task 3.1–3.3 actually land.
- The 2026-09-20 audit set the platform target to API 36 because that is the Google Play submission requirement from 31 August 2026 for ordinary Android apps.
- Tasks 3.1, 3.2, 3.4, and 3.5 must ship together; separating them creates install/runtime failures on current Android versions.
- Run `/vp-audit --tier3` after these land to confirm the findings are resolved.
- `testDebugUnitTest`, `lintDebug`, `assembleDebug`, and `assembleRelease` passed on the legacy toolchain on 2026-09-20, but lint had 5 errors/119 warnings with `abortOnError=false`; there was no connected device and the release APK was unsigned. These are not phase-exit evidence.
- The PM-confirmed entry lint baseline is 5 errors/121 warnings. The 5 errors are three `ResourceType` findings in `GridLabelRenderer` and two `InvalidPackage` findings from `grpc-core:1.11.0`; Task 3.6 must compare lint by ID, source, and count rather than Gradle exit code. The 119-warning figure is historical 2026-09-20 provenance only. No lint error or warning may be mass-suppressed.
- Task 3.1 is authorized only for a compatibility spike: AGP 8.13.2, Gradle 8.13, JDK 17, `compileSdk 36`, and protobuf generation while `targetSdk` remains 29 and `minSdk` remains 23. This checkpoint does not authorize target-SDK behavior migration, Bluetooth permissions, exported components, foreground-service types, dependency refresh, or Phase 5 work.

## Compatibility spike evidence — 2026-09-21

- Baseline wrapper was Gradle 5.6.4 on JDK 11. The spike runs Gradle 8.13 on externally provisioned JDK 17, retains Java 8 source/target compatibility, raises only `compileSdk` to 36, and retains `targetSdk` 29 and `minSdk` 23.
- AGP 8.13.2 selected Build Tools 35.0.0 after installing SDK Platform 36; no Build Tools version is pinned. The wrapper scripts, wrapper JAR, distribution URL, and official SHA-256 were upgraded together. `android.nonFinalResIds=false` is a source-compatibility bridge for existing `switch (R.id...)` code; no runtime source was changed.
- Protobuf Gradle plugin 0.10.0 completed `generateDebugProto`; its 570 generated Java files compiled in `testDebugUnitTest`. That task passed 39 tests; `assembleDebug`, `assembleRelease` (including R8), and 7/7 API 36 emulator instrumentation tests also passed.
- `lintDebug` reported 26 errors and 169 warnings, not the historical 5/121 baseline. Error IDs were `MissingPermission` (11), `UseAppTint` (9), `RestrictedApi` (2), `MissingSuperCall` (2), `NewApi` (1), and `WrongThread` (1). No lint finding was suppressed; remediation remains owned by the integrated Tasks 3.2-3.6.
- Debug and release manifest merge succeeded. AGP warned that the source manifest `package` attributes are ignored now that `namespace` is declared; component/export policy remains untouched for Task 3.4. The refreshed `debugRuntimeClasspath` report resolved with `google()`, `mavenCentral()`, and JitPack after removal of `jcenter()`; no application dependency version was changed.
