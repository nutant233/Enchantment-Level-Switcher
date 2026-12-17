[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][string]$Target,
    [Parameter(Mandatory=$true)][string]$LogPath,
    [Parameter(Mandatory=$true)][string]$JarPath,
    [Parameter(Mandatory=$true)][string]$ConfirmedBy,
    [Parameter(Mandatory=$true)][string]$SourceRevision,
    [string[]]$Tests = @(),
    [switch]$SourceAndJarConfirmed
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if (!$SourceAndJarConfirmed) { throw 'Explicit confirmation required: the named reviewer must verify that this successful build JAR matches the latest source. Pass -SourceAndJarConfirmed only after that confirmation.' }
if ([string]::IsNullOrWhiteSpace($ConfirmedBy) -or [string]::IsNullOrWhiteSpace($SourceRevision)) { throw 'ConfirmedBy and SourceRevision must identify the reviewer and verified source revision/snapshot.' }
$projectRoot = Split-Path $PSScriptRoot -Parent
$versions = Get-Content (Join-Path $projectRoot 'versions.json') -Raw | ConvertFrom-Json
$allowed = @($versions.forgeTargets.PSObject.Properties.Name | ForEach-Object { "forge-$_" }) + @($versions.neoForgeTargets.PSObject.Properties.Name | ForEach-Object { "neoforge-$_" })
if ($Target -notin $allowed) { throw "Unknown platform target: $Target" }
$logFile = Get-Item -LiteralPath $LogPath
$jarFile = Get-Item -LiteralPath $JarPath
if ($logFile.PSIsContainer -or $jarFile.PSIsContainer) { throw 'LogPath and JarPath must be files.' }
$expectedName = "EnchantmentLevelSwitcher-$(($Target -split '-',2)[1])-26.12.1-$( ($Target -split '-',2)[0]).jar"
if ($jarFile.Name -cne $expectedName) { throw "Expected explicitly named production artifact: $expectedName" }
$log = Get-Content -LiteralPath $logFile.FullName -Raw
if ($log -notmatch '(?m)^\s*BUILD SUCCESSFUL\b') { throw 'Build log has no BUILD SUCCESSFUL marker.' }
if ($log -match '(?m)^\s*BUILD FAILED\b|FAILURE: Build failed|Execution failed for task') { throw 'Build log contains a failure marker; do not combine successful and failed build logs.' }
$verifiedTests = @()
foreach ($test in $Tests) {
    if ($test -notmatch '^(?:[A-Za-z0-9_-]+:)*[A-Za-z][A-Za-z0-9_-]*$') { throw "Invalid test task name: $test (omit a leading colon)" }
    $task = [regex]::Escape(':' + $test)
    # UP-TO-DATE, SKIPPED, FROM-CACHE and NO-SOURCE are not actual execution evidence.
    if ($log -notmatch ('(?m)^> Task ' + $task + '\s*\r?$')) { throw "No actual executed task line for $test in this log." }
    if ($test -notin $verifiedTests) { $verifiedTests += $test }
}
$hash = (Get-FileHash -LiteralPath $jarFile.FullName -Algorithm SHA256).Hash
$logHash = (Get-FileHash -LiteralPath $logFile.FullName -Algorithm SHA256).Hash
$statusPath = Join-Path $PSScriptRoot 'build-status.json'
$records = @()
if (Test-Path $statusPath) {
    $oldStatus = Get-Content $statusPath -Raw | ConvertFrom-Json
    if ($oldStatus.schemaVersion -ne 1) { throw 'Unsupported status schema.' }
    $records = @($oldStatus.builds)
}
$dist = Join-Path $projectRoot 'dist'
New-Item -ItemType Directory -Path $dist -Force | Out-Null
$destination = Join-Path $dist $expectedName
if ($jarFile.FullName -ine $destination) { Copy-Item -LiteralPath $jarFile.FullName -Destination $destination -Force }
if ((Get-FileHash -LiteralPath $destination -Algorithm SHA256).Hash -ine $hash) { throw 'JAR changed during copy; status not recorded.' }
$now = [DateTimeOffset]::Now.ToString('o')
$dataTests = @($verifiedTests | Where-Object { ($_ -split ':')[-1] -in @('dataTest','coreTest') })
$record = [ordered]@{
    target=$Target
    status='passed'
    startedAt=$logFile.LastWriteTime.ToString('o')
    recordedAt=$now
    evidence=[ordered]@{ log=$logFile.FullName; logSha256=$logHash; sourceJar=$jarFile.FullName; confirmedBy=$ConfirmedBy; sourceRevision=$SourceRevision; sourceAndJarConfirmed=$true; successfulGradleLog=$true }
    tests=$verifiedTests
    dataTestsExecuted=($dataTests.Count -gt 0)
    dataTestTasks=$dataTests
    inGameVerified=$false
    artifacts=@([ordered]@{ file=$expectedName; sha256=$hash })
}
$records = @($records | Where-Object { $_.target -ne $Target }) + @($record)
$payload = [ordered]@{ schemaVersion=1; generatedAt=$now; note='Recorded successful build logs plus explicit source/JAR confirmation. Tests list only supplied tasks with actual execution lines. No in-game verification claim.'; builds=$records }
$payload | ConvertTo-Json -Depth 12 | Set-Content -LiteralPath $statusPath -Encoding UTF8
Write-Host "Recorded $Target passed: $expectedName SHA256=$hash"
Write-Host "Actual declared test tasks: $($verifiedTests -join ', '); data/core tests executed=$($dataTests.Count -gt 0)"
