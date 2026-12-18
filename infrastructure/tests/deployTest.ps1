# Exercise the deployment script without starting Docker or contacting the registry.
$ErrorActionPreference = 'Stop'
$script:deploy = Join-Path $PSScriptRoot '../deploy.ps1'
$script:optional = @('customer-service','notification-service','payment-simulator','api-gateway')
$script:base = @('backend','frontend')
$state = @{current = @{}}
$state.events = [Collections.Generic.List[string]]::new()

function docker {
    $global:LASTEXITCODE = 0
    $command = $args -join ' '
    if ($command -match ' ps -q (\S+)$') {
        if ($state.current.ContainsKey($Matches[1])) { return $Matches[1] }
        return
    }
    if ($args[0] -eq 'inspect') {
        if ($command -match 'Config.Env') { return "SERVER_PORT=$($state.oldPort)" }
        return $state.current[$args[-1]]
    }
    if ($command -match ' pull (.+)$') { $state.events.Add("pull $($Matches[1])"); return }
    if ($command -match ' rm --stop --force (.+)$') { $state.events.Add("remove $($Matches[1])"); return }
    if ($command -match ' up -d ') {
        $profile = if ($command -match '--profile full') { 'full' } else { 'minimal' }
        $state.events.Add("up $profile $env:IMAGE_TAG $env:CORE_PORT")
        return
    }
    if ($command -match 'http://([^:]+):([0-9]+)/actuator/health') {
        $state.events.Add("health $($Matches[1]) $($Matches[2])")
        if ($state.failOnce) { $state.failOnce = $false; return '{"status":"DOWN"}' }
        return '{"status":"UP"}'
    }
    if ($args[-1] -ne 'ps') { throw "Unexpected call $command" }
}
function Invoke-WebRequest {
    return @{StatusCode=200; Content='<title>CustomerPortal</title><title>EmployeePortal</title>'}
}
function Assert-Event([string]$Expected) {
    if ($state.events -notcontains $Expected) { throw "Missing $Expected in $($state.events)" }
}
function Test-Rollback {
    $state.events.Clear()
    $state.failOnce = $true
    try { & $script:deploy; throw 'Expected deployment failure' }
    catch { if ($_.Exception.Message -notmatch 'is unhealthy') { throw } }
}

$before = @{}
foreach ($key in 'TARGET_ENV','IMAGE_TAG','DEPLOY_MODE','CORE_PORT','CORE_IMAGE_REPOSITORY','APP_PROFILE','CUSTOMER_PORT','EMPLOYEE_PORT') {
    $before[$key] = [Environment]::GetEnvironmentVariable($key)
}
try {
    $env:TARGET_ENV = 'dev'
    $env:IMAGE_TAG = '111111111111'
    $env:DEPLOY_MODE = $null
    & $script:deploy
    Assert-Event "pull $base $optional"
    Assert-Event 'up full 111111111111 8081'
    foreach ($service in 'backend 8081','customer-service 8082','notification-service 8083','payment-simulator 8084','api-gateway 8080') {
        Assert-Event "health $service"
    }

    $state.oldPort = 8080
    $state.current.backend = 'harishr21/nexusbank-backend:222222222222'
    $state.current.frontend = 'harishr21/nexusbank-frontend:222222222222'
    Test-Rollback
    Assert-Event "remove $optional"
    Assert-Event 'up minimal 222222222222 8080'
    Assert-Event 'health backend 8080'

    $env:TARGET_ENV = 'prod'
    $env:DEPLOY_MODE = 'minimal'
    $state.oldPort = 8081
    foreach ($service in $optional) { $state.current[$service] = "harishr21/nexusbank-${service}:222222222222" }
    Test-Rollback
    Assert-Event "pull $base"
    Assert-Event 'up minimal 222222222222 8081'
    Assert-Event 'up full 222222222222 8081'
    Assert-Event 'health api-gateway 8080'

    $state.current.Remove('api-gateway')
    $state.events.Clear()
    try { & $script:deploy; throw 'Expected incomplete deployment failure' }
    catch { if ($_.Exception.Message -notmatch 'incomplete or mismatched') { throw } }
    if ($state.events.Count) { throw 'Incomplete deployment should stop before pull' }
    Write-Host 'Deployment tests passed'
} finally {
    foreach ($key in $before.Keys) { [Environment]::SetEnvironmentVariable($key, $before[$key]) }
}
