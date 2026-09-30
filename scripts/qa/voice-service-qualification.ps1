param(
    [int]$Api = 36,
    [switch]$RequireApi36
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$package = 'nie.translator.rtranslatordevedition'
$runner = "$package.test/androidx.test.runner.AndroidJUnitRunner"
$baselineCommit = '92ad375f171d209711003dcf99839c64c81e17a5'
$expectedBaselineSha = '2DF29D15487D3EEE730B5EA0678AB0D9131436265913DFD4F0FD331F6C35E619'
$outputRoot = Join-Path $projectRoot 'app\build\qualification'
$summaryPath = Join-Path $outputRoot 'summary.json'
$script:passedCases = [System.Collections.Generic.List[string]]::new()
$script:exitReasons = [System.Collections.Generic.List[string]]::new()
$script:failedReason = $null
$script:serial = $null
$script:adb = $null
$candidateSha = $null
$baselineSha = $null
$deviceModel = $null

New-Item -ItemType Directory -Path $outputRoot -Force | Out-Null

function Invoke-Local([string]$File, [string[]]$Arguments, [string]$Label) {
    $logPath = Join-Path $outputRoot ($Label + '.log')
    $ErrorActionPreference = 'Continue'
    & $File @Arguments 2>&1 | Out-File -LiteralPath $logPath -Encoding UTF8
    if ($LASTEXITCODE -ne 0) {
        throw "$Label failed; inspect the ignored build log"
    }
}

function Invoke-Adb([string[]]$AdbArguments, [string]$Label) {
    $result = & $script:adb -s $script:serial @AdbArguments 2>&1
    if ($LASTEXITCODE -ne 0) {
        throw "$Label failed (adb exit $LASTEXITCODE)"
    }
    return ($result -join "`n")
}

function Set-Microphone([bool]$Granted) {
    if ($Granted) {
        Invoke-Adb @('shell','pm','clear-permission-flags',$package,
                'android.permission.RECORD_AUDIO','user-set','user-fixed') 'clear microphone flags' | Out-Null
        Invoke-Adb @('shell','pm','grant',$package,'android.permission.RECORD_AUDIO') 'grant microphone' | Out-Null
    } else {
        Invoke-Adb @('shell','pm','revoke',$package,'android.permission.RECORD_AUDIO') 'revoke microphone' | Out-Null
    }
}

function Set-Nearby([bool]$Granted) {
    if ($Api -lt 31) { return }
    foreach ($permission in @('BLUETOOTH_SCAN','BLUETOOTH_CONNECT','BLUETOOTH_ADVERTISE')) {
        $name = 'android.permission.' + $permission
        $action = if ($Granted) { 'grant' } else { 'revoke' }
        Invoke-Adb @('shell','pm',$action,$package,$name) "$action Nearby" | Out-Null
    }
}

function Install-App([string]$Apk, [bool]$Replace) {
    $arguments = @('install')
    if ($Replace) { $arguments += '-r' }
    $arguments += $Apk
    $response = Invoke-Adb $arguments 'install APK'
    if ($response -notmatch 'Success') { throw 'APK install did not report Success' }
}

function Run-Case([string]$Name, [string]$Class, [string]$Method) {
    Write-Host "CASE $Name"
    Invoke-Adb @('shell','am','force-stop','com.google.android.permissioncontroller') 'close prior permission UI' | Out-Null
    Invoke-Adb @('shell','am','force-stop',$package) 'reset prior app process' | Out-Null
    Invoke-Adb @('logcat','-c') 'clear logcat' | Out-Null
    $testName = "$Class#$Method"
    $result = Invoke-Adb @('shell','am','instrument','-w','-r','-e','class',
            $testName,'-e','qualification_orchestrated','true',$runner) "instrumentation $Name"
    $rawPath = Join-Path $outputRoot ($Name + '-instrumentation.log')
    [System.IO.File]::WriteAllText($rawPath, $result)
    $logcat = $null
    for ($attempt = 1; $attempt -le 3; $attempt++) {
        try {
            $logcat = Invoke-Adb @('logcat','-d','-v','brief','-t','6000') "logcat $Name"
            break
        } catch {
            if ($attempt -eq 3) { throw }
            Start-Sleep -Milliseconds 500
        }
    }
    [System.IO.File]::WriteAllText((Join-Path $outputRoot ($Name + '-logcat.log')), $logcat)
    if ($result -notmatch 'OK \(1 test\)' -or $result -match 'FAILURES!!!|INSTRUMENTATION_FAILED|shortMsg|AssumptionViolatedException|INSTRUMENTATION_STATUS_CODE: -4') {
        throw "instrumentation $Name failed"
    }
    Start-Sleep -Milliseconds 800
    if ($logcat -match 'ForegroundServiceDidNotStartInTimeException|ForegroundServiceStartNotAllowedException|ANR in nie\.translator\.rtranslatordevedition|FATAL EXCEPTION') {
        throw "fatal, ANR, or foreground deadline in $Name"
    }
    $services = Invoke-Adb @('shell','dumpsys','activity','services',$package) "service state $Name"
    [System.IO.File]::WriteAllText((Join-Path $outputRoot ($Name + '-services.log')), $services)
    if ($services -match 'ServiceRecord\{[^\r\n]+(ConversationService|WalkieTalkieService)') {
        throw "orphan voice service after $Name"
    }
    if ($Api -ge 30) {
        $exitInfo = Invoke-Adb @('shell','dumpsys','activity','exit-info',$package) "process exit $Name"
        [System.IO.File]::WriteAllText((Join-Path $outputRoot ($Name + '-exit-info.log')), $exitInfo)
        $recent = [regex]::Match($exitInfo,
                'ApplicationExitInfo #0:[\s\S]*?reason=\d+ \(([^)]+)\)')
        if (-not $recent.Success) { throw "missing process-exit reason after $Name" }
        $reason = $recent.Groups[1].Value
        if ($reason -ne 'USER REQUESTED') {
            throw "unexpected process-exit reason after $Name"
        }
        $script:exitReasons.Add($reason)
    }
    $script:passedCases.Add($Name)
}

function Install-Fresh([string]$Apk, [string]$TestApk) {
    & $script:adb -s $script:serial uninstall $package 2>&1 | Out-Null
    Install-App $Apk $false
    Install-App $TestApk $true
}

function Capture-Baseline([string]$BaselineApk) {
    if (Test-Path -LiteralPath $BaselineApk) {
        $actual = (Get-FileHash -LiteralPath $BaselineApk -Algorithm SHA256).Hash
        if ($actual -eq $expectedBaselineSha) { return }
        throw 'Existing baseline APK hash differs from the captured pre-9.13 APK'
    }
    $archive = Join-Path $outputRoot 'baseline-source.tar'
    $source = Join-Path $outputRoot 'baseline-src-92ad375'
    New-Item -ItemType Directory -Path $source -Force | Out-Null
    Invoke-Local 'git' @('-C',$projectRoot,'archive','--format=tar',
            $baselineCommit,'-o',$archive) 'baseline-archive'
    Invoke-Local 'tar' @('-xf',$archive,'-C',$source) 'baseline-extract'
    Copy-Item -LiteralPath (Join-Path $projectRoot 'local.properties') -Destination (Join-Path $source 'local.properties')
    Push-Location $source
    try {
        Invoke-Local (Join-Path $source 'gradlew.bat') @('assembleDebug','--offline',
                '--console=plain','--no-daemon') 'baseline-build'
    } finally { Pop-Location }
    Copy-Item -LiteralPath (Join-Path $source 'app\build\outputs\apk\debug\app-debug.apk') -Destination $BaselineApk
    $actual = (Get-FileHash -LiteralPath $BaselineApk -Algorithm SHA256).Hash
    if ($actual -ne $expectedBaselineSha) {
        throw 'Built baseline APK does not match the captured pre-9.13 hash'
    }
}

try {
    if ($RequireApi36 -and $Api -ne 36) { throw 'Mandatory API 36 was not selected' }
    $properties = Get-Content -LiteralPath (Join-Path $projectRoot 'local.properties') -Raw
    if ($properties -notmatch '(?m)^sdk\.dir=(.+)$') { throw 'local.properties has no sdk.dir' }
    $sdkDirectory = $Matches[1].Trim().Replace('\:',':').Replace('\\','\')
    $script:adb = Join-Path $sdkDirectory 'platform-tools\adb.exe'
    if (-not (Test-Path -LiteralPath $script:adb)) { throw 'Configured Android SDK has no adb.exe' }
    $deviceLines = & $script:adb devices
    foreach ($line in $deviceLines) {
        if ($line -match '^(\S+)\s+device\s*$') {
            $candidateSerial = $Matches[1]
            $reportedApi = (& $script:adb -s $candidateSerial shell getprop ro.build.version.sdk).Trim()
            if ($reportedApi -eq [string]$Api) {
                $script:serial = $candidateSerial
                break
            }
        }
    }
    if (-not $script:serial) { throw "No runnable API $Api device is connected" }
    $deviceModel = (Invoke-Adb @('shell','getprop','ro.product.model') 'read device model').Trim()
    Write-Host "QUALIFICATION API $Api ($deviceModel)"

    $gradle = Join-Path $projectRoot 'gradlew.bat'
    Push-Location $projectRoot
    try {
        Invoke-Local $gradle @('testDebugUnitTest','assembleDebug','assembleDebugAndroidTest',
                '--offline','--console=plain','--no-daemon') 'candidate-build'
    } finally { Pop-Location }
    $candidateApk = Join-Path $projectRoot 'app\build\outputs\apk\debug\app-debug.apk'
    $testApk = Join-Path $projectRoot 'app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk'
    $baselineApk = Join-Path $outputRoot 'baseline.apk'
    Capture-Baseline $baselineApk
    $candidateSha = (Get-FileHash -LiteralPath $candidateApk -Algorithm SHA256).Hash
    $baselineSha = (Get-FileHash -LiteralPath $baselineApk -Algorithm SHA256).Hash
    $q = 'nie.translator.rtranslatordevedition.voice_translation.VoiceServiceQualificationInstrumentedTest'
    $seed = 'nie.translator.rtranslatordevedition.voice_translation.QualificationSeedInstrumentedTest'

    Install-Fresh $candidateApk $testApk
    Set-Microphone $false
    Set-Nearby $false
    Run-Case 'fresh-pairing-denied' $q 'freshPairingDenied'
    Run-Case 'fresh-walkie-denied' $q 'freshWalkieDenied'
    Run-Case 'fresh-conversation-denied' $q 'freshConversationDenied'
    Invoke-Adb @('shell','pm','set-permission-flags',$package,
            'android.permission.RECORD_AUDIO','user-fixed') 'set permanent denial' | Out-Null
    Run-Case 'walkie-permanently-denied' $q 'freshWalkieDenied'
    Set-Microphone $true
    Set-Nearby $true
    Run-Case 'fresh-walkie-granted' $q 'freshWalkieGranted'
    Run-Case 'fresh-conversation-granted' $q 'freshConversationGranted'
    Run-Case 'walkie-background-return' $q 'walkieSurvivesBackgroundAndReturn'
    Run-Case 'conversation-foreground' $q 'conversationServiceSurvivesForegroundDeadline'
    Run-Case 'cancel-before-bind' $q 'cancelBeforeBindLeavesNoWalkieService'
    Set-Microphone $false
    Run-Case 'walkie-revoked' $q 'freshWalkieDenied'
    Set-Microphone $true
    Run-Case 'walkie-regranted' $q 'freshWalkieGranted'
    Invoke-Adb @('shell','am','force-stop',$package) 'force-stop app' | Out-Null
    Run-Case 'walkie-force-stop-relaunch' $q 'freshWalkieGranted'

    Install-Fresh $baselineApk $testApk
    Run-Case 'seed-upgrade-walkie' $seed 'seedWalkie'
    Install-App $candidateApk $true
    Set-Microphone $true
    Set-Nearby $true
    Run-Case 'upgrade-walkie' $q 'upgradeWalkieGranted'

    Install-Fresh $baselineApk $testApk
    Run-Case 'seed-upgrade-walkie-denied' $seed 'seedWalkie'
    Install-App $candidateApk $true
    Set-Microphone $false
    Set-Nearby $false
    Run-Case 'upgrade-walkie-denied' $q 'upgradeWalkieDenied'

    Install-Fresh $baselineApk $testApk
    Run-Case 'seed-upgrade-conversation' $seed 'seedConversation'
    Install-App $candidateApk $true
    Set-Microphone $false
    Set-Nearby $false
    Run-Case 'upgrade-conversation' $q 'upgradeConversationRecoversToPairing'

    Install-Fresh $baselineApk $testApk
    Run-Case 'seed-upgrade-conversation-granted' $seed 'seedConversation'
    Install-App $candidateApk $true
    Set-Microphone $true
    Set-Nearby $true
    Run-Case 'upgrade-conversation-granted' $q 'upgradeConversationRecoversToPairing'

    Install-Fresh $candidateApk $testApk
    Set-Microphone $true
    Set-Nearby $true
    Run-Case 'permission-recreation' 'nie.translator.rtranslatordevedition.voice_translation.VoiceServiceLifecycleInstrumentedTest' 'pendingPermissionSurvivesActivityRecreationAndGrantIsConsumedOnce'
    Run-Case 'walkie-start-stop' 'nie.translator.rtranslatordevedition.voice_translation.VoiceServiceLifecycleInstrumentedTest' 'walkieSurvivesForegroundDeadlineAndCanRestartCleanly'
    Run-Case 'conversation-slow-init' 'nie.translator.rtranslatordevedition.voice_translation.VoiceServiceLifecycleInstrumentedTest' 'conversationSurvivesSlowInitializationWithItsExactForegroundTypes'
    Run-Case 'failed-init-rollback' 'nie.translator.rtranslatordevedition.voice_translation.VoiceServiceLifecycleInstrumentedTest' 'initializationFailureRollsBackWithoutCrashLoop'
    Run-Case 'ui-conversation-early-message' 'nie.translator.rtranslatordevedition.voice_translation.VoiceUiSnapshotInstrumentedTest' 'conversationViewBuffersEarlyMessageAndRejectsOldCallbacks'
    Run-Case 'ui-walkie-early-message' 'nie.translator.rtranslatordevedition.voice_translation.VoiceUiSnapshotInstrumentedTest' 'walkieViewBuffersEarlyMessageAndRejectsOldCallbacks'
    Run-Case 'ui-cancelled-snapshot' 'nie.translator.rtranslatordevedition.voice_translation.VoiceUiSnapshotInstrumentedTest' 'cancelledAttributesAndDisconnectedCommunicatorIgnoreQueuedReply'
    Run-Case 'bounded-history-restore' 'nie.translator.rtranslatordevedition.voice_translation.VoiceMessageHistoryInstrumentedTest' 'tenThousandFinalsAndRepeatedRestoresStayUnderBothBudgets'
    Run-Case 'near-limit-snapshot' 'nie.translator.rtranslatordevedition.voice_translation.VoiceMessageHistoryInstrumentedTest' 'singleNearLimitMessageIsOmittedFromParcelWithTruncationSignal'
    Write-Host "PASS: $($script:passedCases.Count) APK qualification cases"
} catch {
    $script:failedReason = $_.Exception.Message
    Write-Host "FAIL: $script:failedReason"
} finally {
    $head = (& git -C $projectRoot rev-parse HEAD).Trim()
    $lanes = [ordered]@{}
    foreach ($lane in @(23,31,34,36)) {
        $lanes[[string]$lane] = if ($lane -eq $Api -and -not $script:failedReason) {
            'PASS'
        } elseif ($lane -eq $Api) { 'FAILED_OR_BLOCKED' } else { 'BLOCKED_NO_CONNECTED_DEVICE' }
    }
    $summary = [ordered]@{
        status = if ($script:failedReason) { 'FAILED' } else { 'PASS' }
        commit = $head
        baselineCommit = $baselineCommit
        baselineApkSha256 = $baselineSha
        candidateApkSha256 = $candidateSha
        api = $Api
        deviceModel = $deviceModel
        passedCaseCount = $script:passedCases.Count
        passedCases = @($script:passedCases)
        expectedInstrumentationExitCount = $script:exitReasons.Count
        observedExitReason = if ($Api -ge 30) { 'USER REQUESTED' } else { 'UNAVAILABLE_BELOW_API_30' }
        apiLanes = $lanes
        failure = $script:failedReason
    }
    $summary | ConvertTo-Json -Depth 5 | Set-Content -LiteralPath $summaryPath -Encoding UTF8
    Write-Host "Sanitized summary: $summaryPath"
}
if ($script:failedReason) { exit 1 }
