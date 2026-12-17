param([string[]]$Versions = @('1.18','1.18.1','1.19','1.19.1','1.19.3','1.19.4'))
$ErrorActionPreference='Stop'
$env:JAVA_HOME='C:\Program Files\Zulu\zulu-17'
$gradle = Get-ChildItem "$env:USERPROFILE\.gradle\wrapper\dists\gradle-8.14.5-bin\*\gradle-8.14.5\bin\gradle.bat" | Select-Object -First 1 -ExpandProperty FullName
$failed = @()
foreach($mc in $Versions) {
 Write-Output "Building Minecraft $mc"
 & $gradle '-Dhttps.proxyHost=127.0.0.1' '-Dhttps.proxyPort=8080' build "-PminecraftVersion=$mc" --max-workers=2 '-Dorg.gradle.jvmargs=-Xmx2G' --console=plain
 if($LASTEXITCODE -ne 0) { $failed += $mc; Write-Warning "Minecraft $mc build failed: $LASTEXITCODE" }
}
if($failed.Count -gt 0) { Write-Error "Builds failed: $($failed -join ', ')"; exit 1 }
