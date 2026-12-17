param([string]$JavaHome = 'C:\Program Files\Zulu\zulu-17')
$ErrorActionPreference = 'Stop'
$compiler = Join-Path $JavaHome 'bin\javac.exe'
$runtime = Join-Path $JavaHome 'bin\java.exe'
& $runtime -version
if ($LASTEXITCODE -ne 0) { throw 'Cannot run Java' }
$outputDirectory = Join-Path $PSScriptRoot 'build\test-classes'
New-Item -ItemType Directory -Path $outputDirectory -Force | Out-Null
$sources = @(Get-ChildItem (Join-Path $PSScriptRoot 'src\main\java'),(Join-Path $PSScriptRoot 'src\test\java') -Recurse -Filter '*.java' | ForEach-Object FullName)
& $compiler --release 17 -encoding UTF-8 -d $outputDirectory @sources
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed' }
& $runtime -cp $outputDirectory io.github.nutant.enchantmentlevelswitcher.core.CoreTest
if ($LASTEXITCODE -ne 0) { throw 'Tests failed' }
