# Smoke-test locally built images one at a time on the 8 GB development host.
param(
    [ValidatePattern('^[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,127}$')]
    [string]$Tag = 'local',
    [switch]$SkipBuild
)

$ErrorActionPreference = 'Stop'
$backend = Join-Path $PSScriptRoot '../backend'
$services = [ordered]@{
    'api-gateway'          = 8080
    'core-banking-service' = 8081
    'customer-service'     = 8082
    'notification-service' = 8083
    'payment-simulator'    = 8084
}

function Invoke-ImageCheckDocker {
    & docker @args
    if ($LASTEXITCODE -ne 0) { throw "Docker $($args[0]) failed ($LASTEXITCODE)" }
}

if (!$SkipBuild) {
    foreach ($service in $services.Keys) {
        Invoke-ImageCheckDocker build --build-arg "SERVICE=$service" -t "nexusbank/${service}:$Tag" $backend
    }
}

& "$PSScriptRoot/with-test-database.ps1" {
    param($project)
    $owners = @{
        'core-banking-service' = 'CORE'
        'customer-service' = 'CUSTOMER'
        'notification-service' = 'NOTIFICATION'
        'payment-simulator' = 'PAYMENT'
    }
    foreach ($service in $services.Keys) {
        $port = $services[$service]
        $options = @('run', '--pull=never', '--rm', '-d', '-p', "127.0.0.1::$port", '-e', 'SPRING_PROFILES_ACTIVE=prod')
        if ($owners.ContainsKey($service)) {
            $owner = $owners[$service]
            $options += @('--network', "${project}_default", '-e', 'DB_ENDPOINT=postgres:5432',
                '-e', "${owner}_USER_PASSWORD", '-e', "${owner}_MIGRATOR_PASSWORD")
        }
        $container = Invoke-ImageCheckDocker @options "nexusbank/${service}:$Tag"
        try {
            $address = Invoke-ImageCheckDocker port $container "$port/tcp"
            $deadline = [DateTime]::UtcNow.AddSeconds(90)
            do {
                try {
                    $health = Invoke-RestMethod -Uri "http://$address/actuator/health" -TimeoutSec 3
                    if ($health.status -eq 'UP') { break }
                } catch {
                    # The published port can exist before the application is ready.
                }
                if ([DateTime]::UtcNow -ge $deadline) { throw "$service failed its health check" }
                Start-Sleep -Seconds 2
            } while ($true)
            Write-Output "$service ($port) UP"
        } finally {
            Invoke-ImageCheckDocker stop $container | Out-Null
        }
    }
}
