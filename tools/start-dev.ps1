[CmdletBinding()]
param(
    [switch]$BuildBackend,
    [switch]$NoBrowser,
    [switch]$Demo
)

$ErrorActionPreference = 'Stop'
$project = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$local = Join-Path $project '.local'
$backend = Join-Path $project 'backend'
$frontend = Join-Path $project 'frontend'
$webPort = if ($Demo) { 5175 } else { 5174 }
$apiPort = if ($Demo) { 8083 } else { 8082 }
$database = if ($Demo) { 'car_inspection_defense_demo' } else { 'car_inspection_ydsj_v2' }
$bucket = if ($Demo) { 'car-evidence-defense-demo' } else { 'car-evidence-ydsj-v2' }
$redisDatabase = if ($Demo) { '3' } else { '1' }
$instance = if ($Demo) { 'defense' } else { 'dev' }
$site = "http://127.0.0.1:$webPort"
$api = "http://127.0.0.1:$apiPort"
$curl = (Get-Command curl.exe).Source

function Test-TcpPort([int]$Port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $connection = $client.ConnectAsync('127.0.0.1', $Port)
        return ($connection.Wait(350) -and $client.Connected)
    } catch {
        return $false
    } finally {
        $client.Dispose()
    }
}

function Get-HttpStatus([string]$Url) {
    return (& $curl --silent --max-time 2 --output NUL --write-out '%{http_code}' $Url)
}

function Wait-Ready([string]$Name, [scriptblock]$Probe, [int]$Seconds, $Process) {
    $deadline = (Get-Date).AddSeconds($Seconds)
    do {
        if (& $Probe) { return }
        if ($Process -and $Process.HasExited) {
            throw "$Name exited. See the logs in $local"
        }
        Start-Sleep -Seconds 1
    } while ((Get-Date) -lt $deadline)
    throw "$Name did not become ready within $Seconds seconds. Check $local and Docker Desktop."
}

function Test-Docker {
    $ErrorActionPreference = 'Continue'
    & $script:docker info --format '{{.ServerVersion}}' *> $null
    return ($LASTEXITCODE -eq 0)
}

function Start-DockerService([string]$Service, [string]$Container) {
    $ErrorActionPreference = 'Continue'
    $running = & $script:docker inspect --format '{{.State.Running}}' $Container 2>$null
    if ($LASTEXITCODE -eq 0) {
        if ($running -ne 'true') {
            & $script:docker start $Container
        }
    } else {
        & $script:docker compose --profile minio up -d $Service
    }
    if ($LASTEXITCODE -ne 0) { throw "Could not start $Service with Docker." }
}

function Start-LoggedProcess([string]$Name, [string]$File, [string]$Directory, [string[]]$Arguments) {
    Start-Process -FilePath $File -WorkingDirectory $Directory -ArgumentList $Arguments -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $local "start-$Name.log") `
        -RedirectStandardError (Join-Path $local "start-$Name-error.log") -PassThru
}

New-Item -ItemType Directory -Path $local -Force | Out-Null
Push-Location -LiteralPath $project
try {
    $minioHome = Join-Path $PSScriptRoot 'minio'
    $minioConfig = Join-Path $local 'minio-home.txt'
    if (Test-Path -LiteralPath $minioConfig) {
        $minioHome = (Get-Content -LiteralPath $minioConfig -Raw).Trim()
    }
    $nativeMinio = Join-Path $minioHome 'minio.exe'
    if (!(Test-TcpPort 3307) -or !(Test-TcpPort 6380) -or
        ((Get-HttpStatus 'http://127.0.0.1:9000/minio/health/ready') -ne '200' -and
        !(Test-TcpPort 9000) -and !(Test-Path -LiteralPath $nativeMinio))) {
        $script:docker = (Get-Command docker.exe).Source
        if (!(Test-Docker)) {
            $desktop = Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'
            if (!(Test-Path -LiteralPath $desktop)) { throw 'Start Docker Desktop and then run this script again.' }
            if (!(Get-Process -Name 'Docker Desktop' -ErrorAction SilentlyContinue)) {
                Write-Host 'Starting Docker Desktop...'
                Start-Process -FilePath $desktop -WindowStyle Hidden
            }
            Wait-Ready 'Docker Desktop' { Test-Docker } 120
        }
    }

    if (!(Test-TcpPort 3307)) { Start-DockerService 'mysql' 'car-mysql' }
    if (!(Test-TcpPort 6380)) { Start-DockerService 'redis' 'car-redis' }
    $minioProcess = $null
    if (!(Test-TcpPort 9000)) {
        if (Test-Path -LiteralPath $nativeMinio) {
            if (!$env:MINIO_ROOT_USER) { $env:MINIO_ROOT_USER = 'minioadmin' }
            if (!$env:MINIO_ROOT_PASSWORD) { $env:MINIO_ROOT_PASSWORD = 'minioadmin' }
            $minioProcess = Start-LoggedProcess 'minio' $nativeMinio $minioHome `
                @('server', 'data', '--address', ':9000', '--console-address', ':9001')
        } else {
            Start-DockerService 'minio' 'car-minio'
        }
    }
    Wait-Ready 'MySQL on port 3307' { Test-TcpPort 3307 } 90
    Wait-Ready 'Redis on port 6380' { Test-TcpPort 6380 } 45
    Wait-Ready 'MinIO on port 9000' { (Get-HttpStatus 'http://127.0.0.1:9000/minio/health/ready') -eq '200' } 90 $minioProcess

    if (Test-TcpPort $apiPort) {
        if ((Get-HttpStatus "$api/api/auth/me") -ne '401' -or $BuildBackend) {
            throw "Port $apiPort is already in use. Stop the existing process before starting or rebuilding the backend."
        }
    } else {
        $jar = Join-Path $backend 'target\car-verify-backend-1.0.0.jar'
        if ($BuildBackend -or !(Test-Path -LiteralPath $jar)) {
            $maven = (Get-Command mvn.cmd).Source
            Push-Location -LiteralPath $backend
            try {
                & $maven '-Dmaven.repo.local=../.local/maven-repo' package
                if ($LASTEXITCODE -ne 0) { throw 'Backend build failed.' }
            } finally {
                Pop-Location
            }
        }
        $runtimeJar = ".local/start-$instance-backend.jar"
        Copy-Item -LiteralPath $jar -Destination (Join-Path $project $runtimeJar) -Force
        $env:SERVER_ADDRESS = '127.0.0.1'
        $env:SERVER_PORT = "$apiPort"
        $env:DB_HOST = '127.0.0.1'
        $env:DB_PORT = '3307'
        $env:DB_NAME = $database
        $env:REDIS_HOST = '127.0.0.1'
        $env:REDIS_PORT = '6380'
        $env:SPRING_DATA_REDIS_DATABASE = $redisDatabase
        $env:MINIO_ENDPOINT = 'http://127.0.0.1:9000'
        $env:MINIO_BUCKET = $bucket
        $env:VERIFY_URL = "$site/verify"
        if ($Demo) { $env:APP_WORKFLOW_EXPIRE_ENABLED = 'false' }
        Write-Host 'Starting the backend...'
        $java = Start-LoggedProcess "$instance-backend" (Get-Command java.exe).Source $project `
            @('-Dfile.encoding=UTF-8', '-jar', $runtimeJar)
        Wait-Ready 'Backend' { (Get-HttpStatus "$api/api/auth/me") -eq '401' } 75 $java
    }

    if (!(Test-TcpPort $webPort)) {
        if (!(Test-Path -LiteralPath (Join-Path $frontend 'node_modules\vite\bin\vite.js'))) {
            Push-Location -LiteralPath $frontend
            try {
                & (Get-Command npm.cmd).Source ci --cache '..\.local\npm-cache' --no-audit --no-fund
                if ($LASTEXITCODE -ne 0) { throw 'Frontend dependency installation failed.' }
            } finally {
                Pop-Location
            }
        }
        $env:VITE_API_TARGET = $api
        Write-Host 'Starting the frontend...'
        $vite = Start-LoggedProcess "$instance-frontend" (Get-Command node.exe).Source $frontend `
            @('node_modules/vite/bin/vite.js', '--host', '127.0.0.1', '--port', "$webPort", '--strictPort')
        Wait-Ready 'Frontend' { (Get-HttpStatus "$site/@vite/client") -eq '200' } 45 $vite
    }
    if ((Get-HttpStatus "$site/@vite/client") -ne '200' -or
        (Get-HttpStatus "$site/api/auth/me") -ne '401') {
        throw "Port $webPort is not serving the project Vite app with a working backend proxy."
    }

    Write-Host "Project ready at $site" -ForegroundColor Green
    Write-Host "Logs: $local"
    if (!$NoBrowser) { Start-Process $site }
} finally {
    Pop-Location
}
