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

$env:NEXUSBANK_CONFIG_DIR = $config
$env:LOCAL_CUSTOMER_PORT = $env:CUSTOMER_PORT
$env:LOCAL_EMPLOYEE_PORT = $env:EMPLOYEE_PORT
$env:LOCAL_KEYCLOAK_PORT = if ($env:TARGET_ENV -eq 'dev') { '8490' } else { '8390' }
$env:LOCAL_MAILPIT_PORT = if ($env:TARGET_ENV -eq 'dev') { '8425' } else { '8325' }
$previewArgs = $composeArgs
$hostedArgs = $composeArgs + @('-f', "$PSScriptRoot/compose.override.yml", '-f', "$PSScriptRoot/compose.hosted.yml")
$identity = @('employee-gateway','keycloak','mailpit','redis')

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
        if ($DeploymentMode -eq 'full') {
            $realm = if ($portal.Key -eq 'CustomerPortal') { 'customers' } else { 'employees' }
            $expected = "http://127.0.0.1:$env:LOCAL_KEYCLOAK_PORT/realms/$realm/protocol/openid-connect/auth"
            if ($page.BaseResponse.ResponseUri.GetLeftPart([UriPartial]::Path) -ne $expected -or
                !$page.Content.Contains('name="username"') -or !$page.Content.Contains('name="password"')) {
                throw "Hosted login unavailable for $($portal.Key)"
            }
            continue
        }
        if ($page.StatusCode -ne 200 -or !$page.Content.Contains("<title>$($portal.Key)</title>")) {
            throw "Unexpected response for $($portal.Key)"
        }
    }
    $ports = @{backend = $env:CORE_PORT}
    if ($DeploymentMode -ne 'minimal') {
        foreach ($service in $optional) { $ports[$service] = $extra[$service] }
    }
    if ($DeploymentMode -eq 'full') {
        $ports.Remove('api-gateway')
        foreach ($port in 8180,8181) {
            $health = Invoke-NexusCompose exec -T frontend wget -T 10 -qO- "http://127.0.0.1:$port/actuator/health"
            if (($health | ConvertFrom-Json).status -ne 'UP') { throw "Gateway $port is unhealthy" }
        }
    }
    foreach ($service in $ports.Keys) {
        $url = "http://${service}:$($ports[$service])/actuator/health"
        $health = Invoke-NexusCompose exec -T frontend wget -T 10 -qO- $url
        if (($health | ConvertFrom-Json).status -ne 'UP') { throw "$service is unhealthy" }
        Write-Host "$service UP"
    }
}

function Start-NexusDeployment([string]$DeploymentMode) {
    if ($DeploymentMode -ne 'full') {
        if ($script:hostedActive) {
            $composeArgs = $hostedArgs
            Invoke-NexusCompose --profile full rm --stop --force @identity
            $script:hostedActive = $false
        }
        $composeArgs = $previewArgs
    } else {
        $composeArgs = $hostedArgs
        $script:hostedActive = $true
    }
    Write-Host "Starting $DeploymentMode deployment of $env:IMAGE_TAG"
    if ($DeploymentMode -eq 'minimal') {
        # Disabling a profile alone leaves its previous containers running.
        Invoke-NexusCompose --profile full rm --stop --force @optional
        Invoke-NexusCompose up -d --no-build --wait --wait-timeout 300 @base
    } else {
        Invoke-NexusCompose --profile full up -d --no-build --wait --wait-timeout 900
    }
    Test-NexusDeployment $DeploymentMode
    if ($DeploymentMode -eq 'full' -and $env:TARGET_ENV -eq 'dev' -and !$script:restoring) {
        & node "$PSScriptRoot/bootstrap-local.mjs" --deployment-dev --manager --staff
        if ($LASTEXITCODE) { throw 'Development identity setup failed' }
    }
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

$hostedActive = $false
$restoring = $false
foreach ($service in 'keycloak','employee-gateway') {
    $image = docker ps --filter "label=com.docker.compose.project=nexusbank-$env:TARGET_ENV" --filter "label=com.docker.compose.service=$service" --format '{{.Image}}'
    if ($LASTEXITCODE) { throw 'Unable to inspect identity services' }
    if ($image) {
        $repo = if ($service -eq 'employee-gateway') { 'api-gateway' } else { 'keycloak' }
        if ($previousMode -ne 'full' -or $image -cne "harishr21/nexusbank-$($repo):$($previous.backend)") {
            throw "Unexpected current $service revision"
        }
        $hostedActive = $true
    }
}
if ($previousMode -eq 'full' -and !$hostedActive) { $previousMode = 'legacy' }
if ($mode -eq 'full') {
    $composeArgs = $hostedArgs
    Invoke-NexusCompose --profile full pull @all @identity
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
        $script:restoring = $true
        Start-NexusDeployment $previousMode
    } else {
        Write-Warning 'No different previous deployment available for rollback'
    }
    throw $failure
}
