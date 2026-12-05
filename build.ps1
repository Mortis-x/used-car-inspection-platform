param([switch]$Offline)
$ErrorActionPreference='Stop'
Push-Location "$PSScriptRoot/frontend"
try {
 if(!$Offline){npm.cmd ci; if($LASTEXITCODE){throw 'npm ci failed'}}
 node --test tests/inspectionDrafts.test.mjs tests/reportNumber.test.mjs
 if($LASTEXITCODE){throw 'Browser unit tests failed'}
 npm.cmd run build
 if($LASTEXITCODE){throw 'Vite failed'}
 Set-Location "$PSScriptRoot/backend"
 New-Item -Type Directory -Force ../.local | Out-Null
 if(Test-Path target){Move-Item -LiteralPath target -Destination (Join-Path $PSScriptRoot ('.local/build-'+[guid]::NewGuid()))}
 $opts=@('-Pweb','package')
 if($Offline){$opts+='-o'}
 mvn.cmd @opts
 if($LASTEXITCODE){throw 'Backend package failed'}
 Copy-Item target/car-verify-backend-1.0.0.jar "$PSScriptRoot/platform.jar"
} finally {Pop-Location}

