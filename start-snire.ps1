# SNIRE — Smart Network for Indian Railway Experience
# Windows Desktop Startup Script (loads .env and starts backend microservices + Angular UI)

$ErrorActionPreference = "Stop"

$repoRoot = $PSScriptRoot
$backendRoot = Join-Path $repoRoot "RailwayBookingApplication\RailwayBookingApplication"
$uiRoot = Join-Path $repoRoot "railway-booking-ui"
$envFile = Join-Path $repoRoot ".env"

function Import-DotEnv([string]$Path) {
    if (-not (Test-Path $Path)) {
        Write-Host "ERROR: Missing .env file at $Path" -ForegroundColor Red
        Write-Host "Copy .env.example to .env and fill in DB_PASSWORD, JWT_SECRET, etc." -ForegroundColor Yellow
        exit 1
    }
    Get-Content $Path | ForEach-Object {
        $line = $_.Trim()
        if (-not $line -or $line.StartsWith("#")) { return }
        $idx = $line.IndexOf("=")
        if ($idx -lt 1) { return }
        $key = $line.Substring(0, $idx).Trim()
        $value = $line.Substring($idx + 1).Trim()
        if (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'"))) {
            $value = $value.Substring(1, $value.Length - 2)
        }
        [Environment]::SetEnvironmentVariable($key, $value, "Process")
    }
    Write-Host "Loaded environment variables from .env" -ForegroundColor Green
}

function Ensure-Java17 {
    $javaCmd = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCmd) { return $true }

    $candidates = @(
        "C:\Program Files\Eclipse Adoptium",
        "C:\Program Files\Java",
        "C:\Program Files\Microsoft",
        (Join-Path $env:USERPROFILE ".jdks")
    )
    foreach ($base in $candidates) {
        if (-not (Test-Path $base)) { continue }
        $jdk = Get-ChildItem $base -Directory -ErrorAction SilentlyContinue |
            Where-Object { Test-Path (Join-Path $_.FullName "bin\java.exe") } |
            Sort-Object Name -Descending |
            Select-Object -First 1
        if ($jdk) {
            $env:JAVA_HOME = $jdk.FullName
            $env:Path = (Join-Path $jdk.FullName "bin") + ";" + $env:Path
            Write-Host "Detected JDK at $($jdk.FullName)" -ForegroundColor Green
            return $true
        }
    }

    Write-Host "ERROR: Java JDK 17+ was not found on this PC." -ForegroundColor Red
    Write-Host "Install it in PowerShell with:" -ForegroundColor Yellow
    Write-Host "  winget install EclipseAdoptium.Temurin.17.JDK" -ForegroundColor Cyan
    Write-Host "Then close and reopen PowerShell, and re-run .\start-snire.ps1" -ForegroundColor Yellow
    return $false
}

function Test-PortListening([int]$Port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $async = $client.BeginConnect("127.0.0.1", $Port, $null, $null)
        $wait = $async.AsyncWaitHandle.WaitOne(350, $false)
        if ($wait -and $client.Connected) {
            $client.EndConnect($async)
            return $true
        }
        return $false
    } catch {
        return $false
    } finally {
        $client.Close()
    }
}

function Start-ServiceWindow([string]$Name, [string]$Dir, [int]$Port) {
    if (Test-PortListening $Port) {
        Write-Host "$Name is already running on port $Port." -ForegroundColor DarkGray
        return
    }
    $wrapper = Join-Path $Dir "mvnw.cmd"
    $runner = if (Test-Path $wrapper) { ".\mvnw.cmd" } else { "mvn" }
    Write-Host "Launching $Name on port $Port..." -ForegroundColor Yellow
    $cmd = "Set-Location '$Dir'; `$host.UI.RawUI.WindowTitle = 'SNIRE - $Name ($Port)'; $runner spring-boot:run"
    Start-Process powershell -ArgumentList "-NoExit", "-Command", $cmd -WindowStyle Normal
}

Import-DotEnv $envFile

if (-not $env:DB_PASSWORD -or -not $env:JWT_SECRET) {
    Write-Host "ERROR: DB_PASSWORD and JWT_SECRET must be set in .env" -ForegroundColor Red
    exit 1
}

if (-not (Ensure-Java17)) {
    exit 1
}

Write-Host "Checking infrastructure..." -ForegroundColor Cyan
$dbPort = if ($env:DB_PORT) { [int]$env:DB_PORT } else { 3306 }
if (Test-PortListening $dbPort) {
    Write-Host "MySQL ($dbPort) is running." -ForegroundColor Green
} else {
    Write-Host "WARNING: MySQL ($dbPort) is not listening! Start MySQL80 service before logging in." -ForegroundColor Red
}

$rmqPort = if ($env:RABBITMQ_PORT) { [int]$env:RABBITMQ_PORT } else { 5672 }
if (Test-PortListening $rmqPort) {
    Write-Host "RabbitMQ AMQP ($rmqPort) is running." -ForegroundColor Green
} else {
    $rmqSvc = Get-Service -Name RabbitMQ -ErrorAction SilentlyContinue
    if ($rmqSvc) {
        Start-Service RabbitMQ -ErrorAction SilentlyContinue
    } else {
        Write-Host "INFO: RabbitMQ ($rmqPort) is not running (optional for basic local use; sync Feign fallback stays active)." -ForegroundColor DarkYellow
    }
}

Start-ServiceWindow "Eureka" (Join-Path $backendRoot "Eureka") 8761
Write-Host "Waiting for Eureka Registry (8761)..." -ForegroundColor Cyan
for ($i = 0; $i -lt 60; $i++) {
    if (Test-PortListening 8761) { break }
    Start-Sleep -Seconds 1
}

$services = @(
    @{ Name = "UserService"; Port = 8081 },
    @{ Name = "TrainService"; Port = 8083 },
    @{ Name = "ReservationService"; Port = 8084 },
    @{ Name = "PaymentService"; Port = 8085 },
    @{ Name = "TatkalService"; Port = 8086 },
    @{ Name = "ServiceApiGateway"; Port = 8080 }
)

foreach ($svc in $services) {
    Start-ServiceWindow $svc.Name (Join-Path $backendRoot $svc.Name) $svc.Port
    Start-Sleep -Seconds 2
}

if (Test-PortListening 4200) {
    Write-Host "SNIRE Angular UI is already running on http://localhost:4200." -ForegroundColor DarkGray
} else {
    $nodeVer = (node -v 2>$null)
    if ($nodeVer) {
        $verObj = [version]($nodeVer.TrimStart('v'))
        $nodeOk = ($verObj.Major -ge 24) -or ($verObj.Major -eq 22 -and ($verObj.Minor -gt 22 -or ($verObj.Minor -eq 22 -and $verObj.Build -ge 3)))
        if (-not $nodeOk) {
            Write-Host "WARNING: Detected Node.js $nodeVer, but Angular CLI 22 requires >= v22.22.3 (or 24 LTS)." -ForegroundColor Red
            Write-Host "Upgrade with: winget install OpenJS.NodeJS.LTS" -ForegroundColor Yellow
        }
    }
    $npmBin = if (Get-Command npm.cmd -ErrorAction SilentlyContinue) { "npm.cmd" } else { "npm" }
    $nodeModules = Join-Path $uiRoot "node_modules"
    if (-not (Test-Path $nodeModules)) {
        Write-Host "Installing Angular UI dependencies (first run)..." -ForegroundColor Cyan
        Push-Location $uiRoot
        & $npmBin install
        Pop-Location
    }
    Write-Host "Starting SNIRE Angular UI on http://localhost:4200..." -ForegroundColor Green
    Start-Process powershell -ArgumentList "-NoExit", "-Command", "Set-Location '$uiRoot'; `$host.UI.RawUI.WindowTitle = 'SNIRE - Angular UI (4200)'; $npmBin start" -WindowStyle Normal
}

Write-Host ""
Write-Host "All services launched!" -ForegroundColor Green
Write-Host "  App UI:          http://localhost:4200"
Write-Host "  API Gateway:     http://localhost:8080"
Write-Host "  Eureka Registry: http://localhost:8761"
Write-Host "  Swagger UI:      http://localhost:8080/swagger-ui.html"
