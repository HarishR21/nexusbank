# Fast selection checks. A local function records Compose calls without running Docker.
$ErrorActionPreference = 'Stop'
$helper = Join-Path $PSScriptRoot '../local.ps1'
$commands = [Collections.Generic.List[string]]::new()
function docker {
    $global:LASTEXITCODE = 0
    $commands.Add($args -join ' ')
}

function Assert-Targets([string]$Expected, [int]$Timeout = 180) {
    if ($commands.Count -ne 2 -or !$commands[0].EndsWith(" up -d --wait --wait-timeout $Timeout $Expected") -or
            !$commands[1].EndsWith(' ps --services --status running')) {
        throw "Unexpected startup sequence for $Expected"
    }
    $commands.Clear()
}

& $helper
Assert-Targets 'frontend customer-service api-gateway employee-gateway keycloak' 600
& $helper -Profile minimal
Assert-Targets 'frontend'
& $helper -Profile infra
Assert-Targets 'postgres'
& $helper -Profile payments
Assert-Targets 'payment-simulator'
& $helper -Profile banking,communications
Assert-Targets 'backend customer-service api-gateway notification-service'
& $helper -Profile full,frontend
Assert-Targets 'frontend customer-service api-gateway employee-gateway payment-simulator notification-service keycloak' 600
& $helper -Profile identity
Assert-Targets 'keycloak' 600
& $helper -Service redis,mailpit
Assert-Targets 'redis mailpit'
& $helper -Service api-gateway -Build
Assert-Targets '--build api-gateway'
& $helper -Service customer-service,backend
Assert-Targets 'customer-service backend'

# The host Gateway should need no database. A failed launcher must restore the shell.
$previous = $env:SPRING_PROFILES_ACTIVE
try {
    & $helper -IdeService api-gateway -Run {
        param($module)
        if ($module -ne 'api-gateway' -or $env:SPRING_PROFILES_ACTIVE -ne 'dev') { throw 'Bad host settings' }
        throw 'Simulated launch failure'
    }
    throw 'Missing launch failure'
} catch {
    if ($_.Exception.Message -ne 'Simulated launch failure') { throw }
}
if ($commands.Count -ne 1 -or !$commands[0].EndsWith(' ps --services --status running') -or
        $env:SPRING_PROFILES_ACTIVE -ne $previous) { throw 'Unexpected Gateway side effects' }

$commands.Clear()
& $helper -Down
if ($commands.Count -ne 1 -or !$commands[0].EndsWith(' down')) { throw 'Expected volume-preserving shutdown' }
Write-Host 'Local selection checks passed'
