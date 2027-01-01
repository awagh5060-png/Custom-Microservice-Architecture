# Starts everything for a local run, without Docker. Each part gets its own window.
# PostgreSQL and MongoDB must already be running as Windows services. Redis runs in WSL.
# Set DB_PASSWORD, JWT_SECRET and GATEKEEPER_GATEWAY_PASSWORD first (see TEST_CASES.md).
param(
    [string]$KafkaHome = 'C:\kafka_2.13-4.4.0',
    [string]$Distro = 'Ubuntu'
)

$ErrorActionPreference = 'Stop'

$missing = 'DB_PASSWORD', 'JWT_SECRET', 'GATEKEEPER_GATEWAY_PASSWORD' |
    Where-Object { -not [Environment]::GetEnvironmentVariable($_) }
if ($missing) { throw "Set these environment variables first: $($missing -join ', ')" }
if ($env:JWT_SECRET.Length -lt 32) { throw 'JWT_SECRET must be at least 32 characters.' }

Get-Service 'postgresql*', 'MongoDB' | Where-Object Status -ne 'Running' |
    ForEach-Object { throw "Start the Windows service $($_.Name) first." }

function Start-Window($title, $directory, $command) {
    Start-Process powershell -WorkingDirectory $directory -ArgumentList '-NoExit', '-Command',
        "`$Host.UI.RawUI.WindowTitle = '$title'; $command"
}

function Wait-Port($port, $name) {
    Write-Host "Waiting for $name on port $port"
    foreach ($attempt in 1..120) {
        $client = New-Object Net.Sockets.TcpClient
        try { $client.Connect('localhost', $port); return }
        catch { Start-Sleep -Seconds 1 }
        finally { $client.Dispose() }
    }
    throw "$name did not start. Look at its window."
}

# keeps WSL alive, whether or not Redis already runs as a service there
Start-Window 'redis' $PSScriptRoot "wsl -d $Distro -- sh -c 'redis-cli ping >/dev/null 2>&1 && exec sleep infinity || exec redis-server'"
Start-Window 'kafka' $KafkaHome '.\bin\windows\kafka-server-start.bat .\config\server.properties'
Wait-Port 6379 'Redis'
Wait-Port 9092 'Kafka'

Start-Window 'api-management' "$PSScriptRoot\api-management-service" '.\mvnw.cmd spring-boot:run'
Wait-Port 8082 'API management'
Start-Window 'analytics' "$PSScriptRoot\analyatic-service" '.\mvnw.cmd spring-boot:run'
Start-Window 'gateway' "$PSScriptRoot\smart-gateway-service" '.\mvnw.cmd spring-boot:run'
Start-Window 'sample-target' "$PSScriptRoot\sample-target" 'node server.js'
Start-Window 'frontend' "$PSScriptRoot\frontend" 'if (-not (Test-Path node_modules)) { npm install }; npm run dev'

Write-Host 'Open http://localhost:5173 once the windows have finished starting.'
