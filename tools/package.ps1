[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$projectRoot = Split-Path $PSScriptRoot -Parent
$statusPath = Join-Path $PSScriptRoot 'build-status.json'
$distPath = Join-Path $projectRoot 'dist'
$releasePath = Join-Path $projectRoot 'release'
$archivePath = Join-Path $releasePath 'enchantmentlevelswitcher-verified.zip'
if (!(Test-Path $statusPath -PathType Leaf)) { throw 'Missing tools/build-status.json. Run builds before packaging.' }
$status = Get-Content $statusPath -Raw | ConvertFrom-Json
if ($status.schemaVersion -ne 1) { throw "Unsupported build status schema: $($status.schemaVersion)" }
$verified = @()
$seen = @{}
foreach ($build in @($status.builds)) {
    if ($build.status -ne 'passed') { continue }
    foreach ($artifact in @($build.artifacts)) {
        $name = [string]$artifact.file
        $expected = "EnchantmentLevelSwitcher-$(($build.target -split '-',2)[1])-26.12.1-$( ($build.target -split '-',2)[0]).jar"
        if ($name -cne $expected -or $name -match '[/\\:]' -or $name -notmatch '^EnchantmentLevelSwitcher-[0-9]+\.[0-9]+(?:\.[0-9]+)?-26\.12\.1-(forge|neoforge)\.jar$') {
            throw "Refusing unexpected artifact '$name' for target '$($build.target)'."
        }
        if ($seen.ContainsKey($name)) { throw "Duplicate artifact in build status: $name" }
        $seen[$name] = $true
        $source = Join-Path $distPath $name
        if (!(Test-Path $source -PathType Leaf)) { throw "Verified artifact is missing from dist: $name" }
        $expectedHash = [string]$artifact.sha256
        if ($expectedHash -notmatch '^[0-9A-Fa-f]{64}$') { throw "Invalid SHA256 in build status: $name" }
        $actualHash = (Get-FileHash $source -Algorithm SHA256).Hash
        if ($actualHash -ine $expectedHash) { throw "SHA256 mismatch: $name. Rebuild and update status; packaging aborted." }
        $verified += [pscustomobject]@{ name=$name; target=$build.target; sha256=$actualHash; source=$source; buildStartedAt=$build.startedAt }
    }
}
if ($verified.Count -eq 0) { throw 'No passed platform JARs with recorded SHA256. Nothing packaged.' }
$documents = @('README.md','README.zh-CN.md','versions.json')
foreach ($document in $documents) {
    if (!(Test-Path (Join-Path $projectRoot $document) -PathType Leaf)) { throw "Required release document missing: $document" }
}
$manifest = [ordered]@{
    schemaVersion=1
    generatedAt=[DateTimeOffset]::Now.ToString('o')
    buildStatusGeneratedAt=$status.generatedAt
    verification=[ordered]@{
        scope='Successful recorded builds and configured executable data/core tests only; verify individual build logs for the tasks actually run.'
        inGameVerified=$false
        dedicatedServerVerified=$false
        guiScreenshotVerified=$false
        warning='Build/data test success is not Minecraft in-game, GUI, multiplayer or dedicated-server validation. versions.json is target metadata, not a compatibility claim.'
    }
    artifacts=@($verified | ForEach-Object { [ordered]@{ file=('jars/' + $_.name); target=$_.target; sha256=$_.sha256; buildStartedAt=$_.buildStartedAt } })
    documents=$documents
}
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
New-Item -ItemType Directory $releasePath -Force | Out-Null
# Build a new temporary archive. Existing final ZIP remains untouched on failure.
$temporaryArchive = Join-Path $releasePath ('enchantmentlevelswitcher-' + [guid]::NewGuid().ToString('N') + '.tmp.zip')
try {
    $archive = [IO.Compression.ZipFile]::Open($temporaryArchive,[IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach ($artifact in $verified) {
            # Copy from the same read handle we hash, preventing a changed file entering the archive.
            $stream = [IO.File]::Open($artifact.source,[IO.FileMode]::Open,[IO.FileAccess]::Read,[IO.FileShare]::Read)
            try {
                $hasher = [Security.Cryptography.SHA256]::Create()
                try { $hashBytes = $hasher.ComputeHash($stream) } finally { $hasher.Dispose() }
                $hash = [BitConverter]::ToString($hashBytes).Replace('-','')
                if ($hash -ine $artifact.sha256) { throw "Artifact changed during packaging: $($artifact.name)" }
                $stream.Position = 0
                $entry = $archive.CreateEntry(('jars/' + $artifact.name),[IO.Compression.CompressionLevel]::Optimal)
                $output = $entry.Open()
                try { $stream.CopyTo($output) } finally { $output.Dispose() }
            } finally { $stream.Dispose() }
        }
        foreach ($document in $documents) {
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,(Join-Path $projectRoot $document),$document,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
        }
        $manifestEntry = $archive.CreateEntry('manifest.json')
        $manifestStream = $manifestEntry.Open()
        $writer = New-Object IO.StreamWriter($manifestStream,(New-Object Text.UTF8Encoding($false)))
        try { $writer.Write(($manifest | ConvertTo-Json -Depth 10)) } finally { $writer.Dispose() }
    } finally { $archive.Dispose() }
    # Both paths are direct children of the known root release directory.
    Move-Item -LiteralPath $temporaryArchive -Destination $archivePath -Force
} catch {
    # The checked temporary path was created here; never delete the final release on failure.
    if (Test-Path -LiteralPath $temporaryArchive) { Remove-Item -LiteralPath $temporaryArchive -Force }
    throw
}
Write-Host "Packaged $($verified.Count) verified build artifacts: $archivePath"
Write-Host 'This archive does not claim in-game or dedicated-server validation.'
