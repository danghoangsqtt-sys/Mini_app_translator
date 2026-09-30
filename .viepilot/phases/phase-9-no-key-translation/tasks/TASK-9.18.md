# Task 9.18 — Reconcile project state and prevent documentation drift

**Status**: in_progress — local state reconciliation and read-only guard passed; PM review/persistence pending
**Request**: `BUG-027`
**Depends on**: Task 9.17 for final evidence; must pass before Phase 9 closes

## Objective

Make the release decision readable and consistent across ViePilot state, requests, and project documentation. Add a small repeatable check so a task or release cannot be reported complete while its summaries still describe an older state.

## Paths

- `.viepilot/ROADMAP.md`
- `.viepilot/TRACKER.md`
- `.viepilot/HANDOFF.json`
- `.viepilot/phases/phase-9-no-key-translation/SPEC.md`
- `.viepilot/phases/phase-9-no-key-translation/PHASE-STATE.md`
- `.viepilot/phases/phase-9-no-key-translation/tasks/TASK-9.7.md`
- `.viepilot/phases/phase-9-no-key-translation/evidence/TASK-9.7-QA.md`
- `.viepilot/phases/phase-5-mini-conversation-ui/PHASE-STATE.md`
- `.viepilot/requests/BUG-015.md`
- `.viepilot/requests/BUG-027.md`
- `.viepilot/requests/BUG-032.md`
- `scripts/qa/check-viepilot-state.ps1` (new)
- `README.md` and `CHANGELOG.md` only if their current release claims disagree with the verified state

## Plan

### File-level implementation plan — 2026-09-30

- Reconcile only current-state headers/tables in ROADMAP, TRACKER, HANDOFF, Phase 9/5 state, Task 9.7 continuation, and active BUG-015/027/032 summaries. Preserve historical decision logs and the 13/18 persisted completion count.
- Add `scripts/qa/check-viepilot-state.ps1` as a read-only checker with explicit file/field errors for active task, Phase 9 count/table, version/target, release NO-GO, and every tracked BUG/ENH request status.
- Run the checker on the reconciled tree, then inject stale fixture values in temporary text inputs to prove each mismatch exits nonzero without editing project files.

1. Use the Phase 9 task table and actual verification evidence as the source for task status. Reconcile the ROADMAP progress table and prose, TRACKER, HANDOFF, and request summaries without changing historical decision-log entries.
2. Correct the Phase 5 statement that no emulator exists. Keep its physical-device, accessibility, and signing gates open; record the API 36 emulator evidence separately.
3. Set `BUG-015` and `BUG-032` to code/API 36 verified with same-two-phone confirmation pending. Do not mark either physically resolved before Task 9.7 Gate C passes.
4. Add a read-only state check that compares current phase/task/version, Phase 9 done/total counts, active release NO-GO, and tracked request statuses. It exits nonzero with file/field context on a mismatch.
5. Run the checker after each remaining task closeout and before any Phase 9 release decision. Record the final output in Task 9.7 evidence.

## Acceptance criteria

- [x] ROADMAP, TRACKER, HANDOFF, Phase 9 state, and active request summaries agree on the current task, 13/18 persisted completion, app `1.2.0`/15, target `1.3.0`, and release NO-GO.
- [x] Phase 5 distinguishes API 36 emulator evidence from outstanding physical, accessibility, visual, and signing evidence.
- [x] `BUG-015`/`BUG-032` distinguish code/API 36 verification from pending same-two-phone and optional API confirmation.
- [x] Deliberately stale count, task, version, release, or active-request status makes the read-only check exit nonzero; a consistent state exits zero.
- [x] Task 9.7 remains blocked until PM persistence, API matrix, physical-device, and release approval gates pass.

## Local verification — 2026-09-30

- `scripts/qa/check-viepilot-state.ps1` passed on the current workspace: task 9.18, Phase 9 13/18, app 1.2.0/15, target 1.3.0, release NO-GO.
- An ignored temporary copy passed unchanged, then five independent stale fixtures each exited 1 with file/field context: Phase 9 count, HANDOFF task, Gradle versionCode, HANDOFF release status, and BUG-015 request status. No project file was modified by the checker.
- A focused report-only Tier 1/2 recheck found current ViePilot summaries aligned, completed-phase tags present for Phases 1/2/6/7, Phase 7 acceptance checked, `BUG-026.md` present, all tracked request statuses aligned, and no current README/CHANGELOG version or placeholder drift. The old no-emulator wording remains only in an unmodified historical TRACKER decision entry.
- Task 9.18 remains `in_progress` pending PM review and remote Git persistence; no physical-device or release PASS is claimed.

## Verification

```powershell
.\scripts\qa\check-viepilot-state.ps1
git diff --check
```

## Forbidden changes

- No shipping-code or dependency changes, fabricated device evidence, version bump, tag, push, or release approval.
- Do not rewrite historical decision-log entries or touch `.viepilot/debug/`.
