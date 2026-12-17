# Forward arguments to the maintained build entry point.
& (Join-Path $PSScriptRoot 'tools\build.ps1') @args
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
