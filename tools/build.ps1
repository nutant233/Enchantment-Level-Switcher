[CmdletBinding()]
param(
    [string]$Target = 'common',
    [switch]$Offline,
    [string]$Proxy
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$projectRoot = Split-Path $PSScriptRoot -Parent
$statusFile = Join-Path $PSScriptRoot 'build-status.json'
$versions = Get-Content (Join-Path $projectRoot 'versions.json') -Raw | ConvertFrom-Json
$matrix = @(@{ Name='common'; Directory='common'; Java=17; Gradle=$null; Minecraft=$null; Libs=$null })
foreach ($version in $versions.forgeTargets.PSObject.Properties.Name) {
    $mc = [version]$version
    if ($mc -lt [version]'1.20') {
        $directory = 'forge-legacy'; $java = 17; $libs = "build\$version\libs"
    } elseif ($mc -le [version]'1.20.4') {
        $directory = 'forge'; $java = 17
        $libs = if ($version -eq '1.20.1') { 'build\libs' } else { "build-$version\libs" }
    } elseif ($version -eq '1.20.6') {
        $directory = 'forge-components'; $java = 21; $libs = 'build\libs'
    } else { throw "No Forge build mapping for versions.json entry $version" }
    $gradleVersion = if ($directory -eq 'forge-components') { '9.6.0' } else { '8.14.5' }
    $matrix += @{ Name="forge-$version"; Directory=$directory; Java=$java; Gradle=$gradleVersion; Minecraft=$version; Libs=$libs }
}
foreach ($version in $versions.neoForgeTargets.PSObject.Properties.Name) {
    $mc = [version]$version
    if ($mc -ge [version]'26.1') {
        $directory = 'neoforge-modern'; $java = 25; $gradleVersion = '9.9.2'
    } elseif ($mc -ge [version]'1.21.5') {
        $directory = 'neoforge-middle'; $java = 21; $gradleVersion = '8.14.5'
    } elseif ($mc -ge [version]'1.21') {
        $directory = 'neoforge'; $java = 21; $gradleVersion = '8.14.5'
    } else { throw "No NeoForge build mapping for versions.json entry $version" }
    $matrix += @{ Name="neoforge-$version"; Directory=$directory; Java=$java; Gradle=$gradleVersion; Minecraft=$version; Libs="build\$version\libs" }
}
if ($Target -ne 'all' -and $Target -notin @($matrix.Name)) {
    throw "Unknown target '$Target'. Allowed targets from versions.json: $($matrix.Name -join ', '), all"
}
if ($Proxy) {
    $proxyUri = [uri]$Proxy
    if (!$proxyUri.IsAbsoluteUri -or $proxyUri.Scheme -notin @('http','https') -or !$proxyUri.Host -or $proxyUri.UserInfo -or ($proxyUri.AbsolutePath -ne '/') -or $proxyUri.Query -or $proxyUri.Fragment) {
        throw 'Proxy must be an HTTP(S) host:port URL without credentials, path, query or fragment.'
    }
}
function Find-JavaHome([int]$Major) {
    $candidates = @()
    $specific = [Environment]::GetEnvironmentVariable("JAVA_HOME_$Major")
    if ($specific) { $candidates += $specific }
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }
    $candidates += "C:\Program Files\Zulu\zulu-$Major"
    foreach ($candidate in $candidates) {
        $release = Join-Path $candidate 'release'
        if ((Test-Path (Join-Path $candidate 'bin\javac.exe')) -and (Test-Path $release)) {
            $releaseText = Get-Content $release -Raw
            if ($releaseText -match ('JAVA_VERSION="' + $Major + '(\.|\+|"|-)')) { return $candidate }
        }
    }
    throw "JDK $Major unavailable. Set JAVA_HOME_$Major to its installation directory."
}
function Find-Gradle([string]$Version) {
    $gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $env:USERPROFILE '.gradle' }
    $cache = Join-Path $gradleHome "wrapper\dists\gradle-$Version-bin"
    $matches = @(Get-ChildItem $cache -Filter 'gradle.bat' -File -Recurse -ErrorAction SilentlyContinue | Where-Object { $_.FullName -like "*\gradle-$Version\bin\gradle.bat" })
    if ($matches.Count -eq 0) { throw "Cached Gradle $Version not found at $cache. No global Gradle settings are changed." }
    return $matches[0].FullName
}
function Save-Status($Records) {
    $payload = [ordered]@{ schemaVersion=1; generatedAt=[DateTimeOffset]::Now.ToString('o'); note='Only successful actual builds are verified. versions.json metadata is not a compatibility claim.'; builds=@($Records) }
    $payload | ConvertTo-Json -Depth 8 | Set-Content $statusFile -Encoding UTF8
}
$records = @()
if (Test-Path $statusFile) {
    $previous = Get-Content $statusFile -Raw | ConvertFrom-Json
    $records = @($previous.builds)
}
$targets = if ($Target -eq 'all') { $matrix } else { @($matrix | Where-Object { $_.Name -eq $Target }) }
$failures = @()
foreach ($entry in $targets) {
    $started = [DateTimeOffset]::Now.ToString('o')
    $oldJavaHome = $env:JAVA_HOME
    $oldPath = $env:PATH
    $copied = @()
    try {
        $directory = Join-Path $projectRoot $entry.Directory
        if (!(Test-Path $directory -PathType Container)) { throw "Target directory unavailable: $directory" }
        $env:JAVA_HOME = Find-JavaHome $entry.Java
        $env:PATH = (Join-Path $env:JAVA_HOME 'bin') + ';' + $oldPath
        Write-Host "=== $($entry.Name): JDK $($entry.Java), offline=$Offline ==="
        if ($entry.Name -eq 'common') {
            & (Join-Path $directory 'test.ps1') -JavaHome $env:JAVA_HOME
            if ($LASTEXITCODE -ne 0) { throw "common tests failed with exit $LASTEXITCODE" }
        } else {
            $buildFile = Join-Path $directory 'build.gradle'
            if (!(Test-Path $buildFile)) { throw "Target build.gradle unavailable: $buildFile" }
            $buildText = Get-Content $buildFile -Raw
            if ($entry.Directory -ne 'forge-components' -and $buildText -notmatch 'minecraftVersion') {
                throw "Target build.gradle has not implemented -PminecraftVersion; refusing to build another version's default."
            }
            $gradle = Find-Gradle $entry.Gradle
            $arguments = @('--no-daemon','--console=plain','-p',$directory)
            if ($Offline) { $arguments += '--offline' }
            if ($Proxy) {
                foreach ($protocol in @('http','https')) {
                    $arguments += "-D$protocol.proxyHost=$($proxyUri.Host)"
                    $arguments += "-D$protocol.proxyPort=$($proxyUri.Port)"
                }
            }
            if ($entry.Minecraft) { $arguments += "-PminecraftVersion=$($entry.Minecraft)" }
            $arguments += 'build'
            $buildText = Get-Content $buildFile -Raw
            foreach ($task in @('coreTest','dataTest')) {
                $taskPattern = 'tasks\.register\(\s*[''"]' + $task + '[''"]'
                if ($buildText -match $taskPattern) { $arguments += $task }
            }
            & $gradle @arguments
            if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit $LASTEXITCODE" }
            $libs = Join-Path $directory $entry.Libs
            $jars = @(Get-ChildItem $libs -File -Filter '*.jar' -ErrorAction SilentlyContinue | Where-Object {
                $_.Name -eq "EnchantmentLevelSwitcher-$(($entry.Name -split '-',2)[1])-26.12.1-$( ($entry.Name -split '-',2)[0]).jar"
            })
            if ($jars.Count -ne 1) { throw "Expected exactly one production JAR EnchantmentLevelSwitcher-$(($entry.Name -split '-',2)[1])-26.12.1-$( ($entry.Name -split '-',2)[0]).jar in $libs; found $($jars.Count). Nothing copied." }
            $dist = Join-Path $projectRoot 'dist'
            New-Item -ItemType Directory $dist -Force | Out-Null
            foreach ($jar in $jars) {
                $destination = Join-Path $dist $jar.Name
                Copy-Item $jar.FullName $destination -Force
                $copied += @{ file=$jar.Name; sha256=(Get-FileHash $destination -Algorithm SHA256).Hash }
            }
        }
        $record = [ordered]@{ target=$entry.Name; status='passed'; startedAt=$started; javaHome=$env:JAVA_HOME; gradle=$entry.Gradle; offline=[bool]$Offline; artifacts=$copied }
    } catch {
        $message = $_.Exception.Message
        Write-Warning "$($entry.Name) FAILED: $message"
        $failures += "$($entry.Name): $message"
        $record = [ordered]@{ target=$entry.Name; status='failed'; startedAt=$started; error=$message; artifacts=@() }
    } finally {
        $env:JAVA_HOME = $oldJavaHome
        $env:PATH = $oldPath
    }
    $records = @($records | Where-Object { $_.target -ne $entry.Name }) + @($record)
    Save-Status $records
}
if ($failures.Count -gt 0) { throw ("Build failures:`n" + ($failures -join "`n")) }
Write-Host "All requested targets passed. Status: $statusFile"
