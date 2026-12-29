# Builds the production app: tests, signed release build, signature check, then ..\RideEarn.apk
# Needs ..\signing (key and password). Keep a backup of that folder: updates are impossible without it.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (-not (Test-Path '..\signing\keystore.properties')) { throw 'The signing folder is missing' }

& .\gradlew.bat :app:testDebugUnitTest :app:assembleRelease -q
$failed = $LASTEXITCODE
& .\gradlew.bat --stop | Out-Null
if ($failed) { throw 'Build or tests failed' }

$apk = 'app\build\outputs\apk\release\app-release.apk'
$tools = (Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\build-tools" -Directory | Sort-Object { [version]($_.Name -replace '-.*') } | Select-Object -Last 1).FullName
$certs = & "$tools\apksigner.bat" verify --print-certs $apk
if ($LASTEXITCODE) { throw 'Signature check failed' }
if ($certs -match 'Android Debug') { throw 'Signed with the debug key' }
$certs | Select-String 'DN:|SHA-256'
Copy-Item $apk '..\RideEarn.apk' -Force
Write-Output 'Done: RideEarn.apk. Install with: adb install -r --user 0 RideEarn.apk'
