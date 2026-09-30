param([string]$Root)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
if (-not $Root) { $Root = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path }
$issues = [System.Collections.Generic.List[string]]::new()

function Read-State([string]$RelativePath) {
    $path = Join-Path $Root $RelativePath
    if (-not (Test-Path -LiteralPath $path -PathType Leaf)) {
        $issues.Add("$RelativePath : missing file")
        return ''
    }
    return Get-Content -LiteralPath $path -Raw -Encoding UTF8
}

function Check([string]$RelativePath, [string]$Field, [bool]$Valid) {
    if (-not $Valid) { $issues.Add("$RelativePath : $Field mismatch") }
}

function Task-Rows([string]$Text, [int]$StatusColumn) {
    $rows = @{}
    foreach ($line in ($Text -split "`n")) {
        if ($line -match '^\|\s*9\.(\d+)\b') {
            $id = [int]$Matches[1]
            $columns = $line.Split('|')
            if ($columns.Count -le $StatusColumn) { continue }
            $status = $columns[$StatusColumn].Trim()
            if ($rows.ContainsKey($id)) {
                $issues.Add("Phase 9 task table : duplicate 9.$id")
            } else {
                $rows[$id] = $status
            }
        }
    }
    return $rows
}

function Status-Kind([string]$Value) {
    $normalized = $Value.Trim().ToLowerInvariant()
    foreach ($kind in @('code/emulator resolved','in_progress','resolved','planned',
            'proposed','closed','new')) {
        if ($normalized.StartsWith($kind)) { return $kind }
    }
    return ''
}

$phasePath = '.viepilot/phases/phase-9-no-key-translation/PHASE-STATE.md'
$task97Path = '.viepilot/phases/phase-9-no-key-translation/tasks/TASK-9.7.md'
$roadmapPath = '.viepilot/ROADMAP.md'
$trackerPath = '.viepilot/TRACKER.md'
$handoffPath = '.viepilot/HANDOFF.json'
$phase = Read-State $phasePath
$roadmap = Read-State $roadmapPath
$tracker = Read-State $trackerPath
$handoffText = Read-State $handoffPath
$spec = Read-State '.viepilot/phases/phase-9-no-key-translation/SPEC.md'
$task97 = Read-State $task97Path
$task97Evidence = Read-State '.viepilot/phases/phase-9-no-key-translation/evidence/TASK-9.7-QA.md'
$phase5 = Read-State '.viepilot/phases/phase-5-mini-conversation-ui/PHASE-STATE.md'
$gradle = Read-State 'app/build.gradle'
$changelog = Read-State 'CHANGELOG.md'
$qualification = Read-State '.viepilot/phases/phase-9-no-key-translation/evidence/TASK-9.17-APK-QUALIFICATION.md'

$handoff = $null
try { $handoff = $handoffText | ConvertFrom-Json }
catch { $issues.Add("$handoffPath : invalid JSON") }

$phaseRows = Task-Rows $phase 2
$roadmapRows = Task-Rows $roadmap 3
$total = $phaseRows.Count
$done = @($phaseRows.Values | Where-Object { $_ -match '^done\b' }).Count
Check $phasePath 'task row total' ($total -eq 18)
Check $roadmapPath 'task row total' ($roadmapRows.Count -eq $total)
foreach ($id in $phaseRows.Keys) {
    if (-not $roadmapRows.ContainsKey($id)) {
        $issues.Add("$roadmapPath : missing task 9.$id")
        continue
    }
    $left = [regex]::Match($phaseRows[$id], '^(done|in_progress|planned|blocked)')
    $right = [regex]::Match($roadmapRows[$id], '^(done|in_progress|planned|blocked)')
    Check $roadmapPath "task 9.$id status" ($left.Success -and $right.Success -and $left.Value -eq $right.Value)
}

$countPattern = [regex]::Escape("$done/$total")
Check $phasePath 'done/total header' ($phase -match "(?m)^- \*\*Tasks\*\*: $countPattern complete")
Check $roadmapPath 'done/total heading' ($roadmap -match "(?m)^## Phase 9[^\r\n]*$countPattern tasks complete")
Check $trackerPath 'done/total table' ($tracker -match "(?m)^\| 9 [^\r\n]*\| in_progress \| $countPattern tasks")
Check $roadmapPath 'done/total progress row' ($roadmap -match "(?m)^\| 9 [^\r\n]*\| in_progress \| $done \| $total \|")
if ($null -ne $handoff) {
    Check $handoffPath 'done/total resume hint' ($handoff.resume_hint -match "$countPattern complete")
}

$active = [regex]::Match($phase, '(?m)^- \*\*Current task\*\*: (9\.\d+)\b')
Check $phasePath 'current task' $active.Success
if ($active.Success) {
    $task = $active.Groups[1].Value
    Check $trackerPath 'current task' ($tracker -match "(?m)^- \*\*Current task\*\*: $([regex]::Escape($task))\b")
    if ($null -ne $handoff) {
        Check $handoffPath 'current_task' ($handoff.current_task -match "^$([regex]::Escape($task))\b")
    }
    $number = [int]($task.Split('.')[1])
    Check $phasePath 'active row status' ($phaseRows.ContainsKey($number) -and $phaseRows[$number] -match '^in_progress\b')
    Check $roadmapPath 'active row status' ($roadmapRows.ContainsKey($number) -and $roadmapRows[$number] -match '^in_progress\b')
    $taskPath = ".viepilot/phases/phase-9-no-key-translation/tasks/TASK-$task.md"
    $taskText = Read-State $taskPath
    Check $taskPath 'status' ($taskText -match '(?m)^\*\*Status\*\*: in_progress\b')
}

$versionName = [regex]::Match($gradle, "(?m)^\s*versionName '([^']+)'")
$versionCode = [regex]::Match($gradle, '(?m)^\s*versionCode (\d+)')
Check 'app/build.gradle' 'versionName' ($versionName.Success -and $versionName.Groups[1].Value -eq '1.2.0')
Check 'app/build.gradle' 'versionCode' ($versionCode.Success -and $versionCode.Groups[1].Value -eq '15')
if ($null -ne $handoff) {
    Check $handoffPath 'app_version' ($handoff.app_version.versionName -eq '1.2.0' -and $handoff.app_version.versionCode -eq 15)
    Check $handoffPath 'release NO-GO' ($handoff.multi_phase_active.phase_8.status -eq 'blocked_no_go' -and $handoff.resume_hint -match 'release NO-GO')
}
Check $trackerPath 'app version' ($tracker -match 'Current app version in source: `1\.2\.0` \(versionCode 15\)')
Check $roadmapPath 'release NO-GO' ($roadmap -match '\*\*Release rule\*\*: `1\.2\.0` must not be published')
Check $phasePath 'release NO-GO' ($phase -match '(?m)^\| 9\.7 [^\r\n]*release NO-GO')
Check $task97Path 'release NO-GO' ($task97 -match '(?m)^\*\*Status\*\*: blocked[^\r\n]*NO-GO')
Check 'CHANGELOG.md' 'release NO-GO' ($changelog -match '1\.2\.0` candidate; it is a release NO-GO')
Check $phasePath 'target 1.3.0' ($phase -match '\*\*Target\*\*: `1\.3\.0`')
Check $roadmapPath 'target 1.3.0' ($roadmap -match '\*\*Target\*\*: `1\.3\.0`')
Check '.viepilot/phases/phase-9-no-key-translation/SPEC.md' 'target 1.3.0' ($spec -match '\*\*Target\*\*:[^\r\n]*`1\.3\.0`')

Check '.viepilot/phases/phase-5-mini-conversation-ui/PHASE-STATE.md' 'API 36 emulator evidence' ($phase5 -match 'API 36 emulator' -and $phase5 -notmatch 'no Android device/emulator')
Check '.viepilot/phases/phase-5-mini-conversation-ui/PHASE-STATE.md' 'human gates' ($phase5 -match 'TalkBack' -and $phase5 -match 'signing' -and $phase5 -match 'physical')
Check '.viepilot/phases/phase-9-no-key-translation/evidence/TASK-9.17-APK-QUALIFICATION.md' 'local APK evidence' ($qualification -match '29/29' -and $qualification -match 'API 36')
Check '.viepilot/phases/phase-9-no-key-translation/evidence/TASK-9.7-QA.md' 'current continuation' ($task97Evidence -match '2026-09-30 current state' -and $task97Evidence -match 'PM/Git persistence')

foreach ($line in ($tracker -split "`n")) {
    if ($line -notmatch '^\| ((?:BUG|ENH)-\d{3}) \|') { continue }
    $id = $Matches[1]
    $requestPath = ".viepilot/requests/$id.md"
    $request = Read-State $requestPath
    $columns = $line.Split('|')
    $trackerKind = Status-Kind $columns[$columns.Length - 2]
    $meta = [regex]::Match($request, '(?m)^- \*\*Status\*\*: ([^\r\n]+)')
    if (-not $meta.Success) { $meta = [regex]::Match($request, '(?m)^status: ([^\r\n]+)') }
    $requestKind = if ($meta.Success) { Status-Kind $meta.Groups[1].Value } else { '' }
    Check $trackerPath "$id request status" ($trackerKind -ne '' -and $trackerKind -eq $requestKind)
}

foreach ($id in @('BUG-015','BUG-027','BUG-032','BUG-034','BUG-035','ENH-013')) {
    $requestPath = ".viepilot/requests/$id.md"
    $request = Read-State $requestPath
    Check $requestPath 'current status' ($request -match '(?m)^- \*\*Status\*\*: in_progress\b')
    Check $trackerPath "$id backlog status" ($tracker -match "(?m)^\| $id \|[^\r\n]*\| in_progress\b")
}
foreach ($id in @('BUG-015','BUG-032')) {
    $requestPath = ".viepilot/requests/$id.md"
    $request = Read-State $requestPath
    Check $requestPath 'emulator vs physical status' ($request -match 'code/API 36 verified; same-two-phone')
}

if ($issues.Count -gt 0) {
    foreach ($issue in $issues) { Write-Host "FAIL $issue" }
    exit 1
}
Write-Host "PASS ViePilot state: task $task, Phase 9 $done/$total, app 1.2.0/15, target 1.3.0, release NO-GO"
