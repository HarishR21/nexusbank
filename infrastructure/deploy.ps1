$ErrorActionPreference = 'Stop'
if ($env:TARGET_ENV -notin 'prod', 'dev' -or $env:IMAGE_TAG -notmatch '^[a-f0-9]{12}$') {
    throw 'Expected a deployment environment and a 12-character Git revision'
}

$env:APP_PROFILE = $env:TARGET_ENV
$env:CORE_IMAGE_REPOSITORY = 'harishr21/nexusbank-core-banking-service'
$env:CUSTOMER_PORT = if ($env:TARGET_ENV -eq 'prod') { '4300' } else { '4400' }
$env:EMPLOYEE_PORT = [string]([int]$env:CUSTOMER_PORT + 1)
$config = if ($env:NEXUSBANK_CONFIG_DIR) { $env:NEXUSBANK_CONFIG_DIR } else { 'C:\All\Projects\nexusbank\infrastructure' }
$composeArgs = @('compose', '-p', "nexusbank-$env:TARGET_ENV",
    '--env-file', (Join-Path $config ".env.$env:TARGET_ENV"), '-f', "$PSScriptRoot/compose.prod.yml")

function Invoke-NexusCompose {
    docker @composeArgs @args
    if ($LASTEXITCODE) { throw "Compose failed: $args" }
}

$mode = if ($env:DEPLOY_MODE) { $env:DEPLOY_MODE } else { 'full' }
if ($mode -cnotin 'full', 'minimal') { throw 'DEPLOY_MODE must be full or minimal' }
$env:CORE_PORT = '8081'
$extra = [ordered]@{
    'customer-service' = 8082
    'notification-service' = 8083
    'payment-simulator' = 8084
    'api-gateway' = 8080
}
$base = @('backend', 'frontend')
$optional = @($extra.Keys)
$all = $base + $optional

function Test-NexusDeployment([string]$DeploymentMode) {
    foreach ($portal in @{CustomerPortal=$env:CUSTOMER_PORT; EmployeePortal=$env:EMPLOYEE_PORT}.GetEnumerator()) {
        $page = Invoke-WebRequest -UseBasicParsing -TimeoutSec 10 -Uri "http://127.0.0.1:$($portal.Value)/"
        if ($page.StatusCode -ne 200 -or !$page.Content.Contains("<title>$($portal.Key)</title>")) {
            throw "Unexpected response for $($portal.Key)"
        }
    }
    $ports = @{backend = $env:CORE_PORT}
    if ($DeploymentMode -eq 'full') {
        foreach ($service in $optional) { $ports[$service] = $extra[$service] }
    }
    foreach ($service in $ports.Keys) {
        $url = "http://${service}:$($ports[$service])/actuator/health"
        $health = Invoke-NexusCompose exec -T frontend wget -T 10 -qO- $url
        if (($health | ConvertFrom-Json).status -ne 'UP') { throw "$service is unhealthy" }
        Write-Host "$service UP"
    }
}

function Start-NexusDeployment([string]$DeploymentMode) {
    Write-Host "Starting $DeploymentMode deployment of $env:IMAGE_TAG"
    if ($DeploymentMode -eq 'minimal') {
        # Disabling a profile alone leaves its previous containers running.
        Invoke-NexusCompose --profile full rm --stop --force @optional
        Invoke-NexusCompose up -d --no-build --wait --wait-timeout 300 @base
    } else {
        Invoke-NexusCompose --profile full up -d --no-build --wait --wait-timeout 900
    }
    Test-NexusDeployment $DeploymentMode
    Invoke-NexusCompose --profile full ps
}

# Inspect both profiles even when switching to minimal. Never mix revisions.
$previousCoreRepository = $env:CORE_IMAGE_REPOSITORY
$previousPort = $env:CORE_PORT
$previous = @{}
foreach ($service in $all) {
    $id = Invoke-NexusCompose --profile full ps -q $service
    if (!$id) { continue }
    $image = docker inspect --format '{{.Config.Image}}' $id
    $repository = if ($service -eq 'backend') { 'backend|core-banking-service' } else { $service }
    if ($LASTEXITCODE -or $image -cnotmatch "^(harishr21/nexusbank-($repository)):([a-f0-9]{12})$") {
        throw "Cannot identify current $service revision"
    }
    $previous[$service] = $Matches[3]
    if ($service -eq 'backend') {
        $previousCoreRepository = $Matches[1]
        # Earlier frontend images proxy to backend:8080.
        $port = docker inspect --format '{{range .Config.Env}}{{println .}}{{end}}' $id |
            Where-Object { $_ -cmatch '^SERVER_PORT=808[01]$' }
        if ($LASTEXITCODE -or !$port) { throw 'Cannot identify previous Core Banking port' }
        $previousPort = $port.Split('=')[1]
    }
}
$previousMode = if ($previous.Count -eq $all.Count) { 'full' } else { 'minimal' }
if ($previous.Count -and (!$previous.backend -or !$previous.frontend -or
        $previous.Count -notin $base.Count, $all.Count -or
        @($previous.Values | Select-Object -Unique).Count -ne 1)) {
    throw 'Existing deployment is incomplete or mismatched. Check running containers.'
}

if ($mode -eq 'full') {
    Invoke-NexusCompose --profile full pull @all
} else {
    Invoke-NexusCompose pull @base
}
try {
    Start-NexusDeployment $mode
} catch {
    $failure = $_
    if ($previous.Count -and ($previous.backend -ne $env:IMAGE_TAG -or $mode -ne $previousMode -or
            $previousCoreRepository -ne $env:CORE_IMAGE_REPOSITORY -or $previousPort -ne $env:CORE_PORT)) {
        $env:IMAGE_TAG = $previous.backend
        $env:CORE_IMAGE_REPOSITORY = $previousCoreRepository
        $env:CORE_PORT = $previousPort
        Write-Warning "Restoring $previousMode deployment $env:IMAGE_TAG after $failure"
        Start-NexusDeployment $previousMode
    } else {
        Write-Warning 'No different previous deployment available for rollback'
    }
    throw $failure
}
