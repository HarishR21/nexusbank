$ErrorActionPreference = 'Stop'
if ($env:TARGET_ENV -notin 'prod', 'dev' -or $env:IMAGE_TAG -notmatch '^[a-f0-9]{12}$') {
    throw 'Expected a deployment environment and a 12-character Git revision'
}

$env:APP_PROFILE = $env:TARGET_ENV
$env:CUSTOMER_PORT = if ($env:TARGET_ENV -eq 'prod') { '4300' } else { '4400' }
$env:EMPLOYEE_PORT = [string]([int]$env:CUSTOMER_PORT + 1)
$config = if ($env:NEXUSBANK_CONFIG_DIR) { $env:NEXUSBANK_CONFIG_DIR } else { 'C:\All\Projects\nexusbank\infrastructure' }
$composeArgs = @('compose', '-p', "nexusbank-$env:TARGET_ENV",
    '--env-file', (Join-Path $config ".env.$env:TARGET_ENV"), '-f', "$PSScriptRoot/compose.prod.yml")

function Invoke-NexusCompose {
    docker @composeArgs @args
    if ($LASTEXITCODE) { throw "Compose failed: $args" }
}

function Test-NexusDeployment {
    foreach ($portal in @{CustomerPortal=$env:CUSTOMER_PORT; EmployeePortal=$env:EMPLOYEE_PORT}.GetEnumerator()) {
        $page = Invoke-WebRequest -UseBasicParsing -TimeoutSec 10 -Uri "http://127.0.0.1:$($portal.Value)/"
        if ($page.StatusCode -ne 200 -or !$page.Content.Contains("<title>$($portal.Key)</title>")) {
            throw "Unexpected response for $($portal.Key)"
        }
    }
    $health = Invoke-NexusCompose exec -T frontend wget -qO- http://backend:8080/actuator/health
    if (($health | ConvertFrom-Json).status -ne 'UP') { throw 'Backend is unhealthy' }
}

# Only restore a matching pair of running application images.
$previous = foreach ($service in 'backend', 'frontend') {
    $id = Invoke-NexusCompose ps -q $service
    if ($id) {
        $image = docker inspect --format '{{.Config.Image}}' $id
        if ($LASTEXITCODE -or $image -notmatch "^harishr21/nexusbank-${service}:([a-f0-9]{12})$") {
            throw "Cannot identify current $service revision"
        }
        $Matches[1]
    }
}
if ($previous -and (@($previous).Count -ne 2 -or $previous[0] -ne $previous[1])) {
    throw 'Existing deployment is incomplete or mismatched. Check running containers.'
}

Invoke-NexusCompose pull backend frontend
try {
    Invoke-NexusCompose up -d --no-build --wait --wait-timeout 180
    Test-NexusDeployment
    Invoke-NexusCompose ps
} catch {
    $failure = $_
    if ($previous -and $previous[0] -ne $env:IMAGE_TAG) {
        $env:IMAGE_TAG = $previous[0]
        Write-Warning "Restoring application images $env:IMAGE_TAG after $failure"
        Invoke-NexusCompose up -d --no-build --wait --wait-timeout 180
        Test-NexusDeployment
    } else {
        Write-Warning 'No different previous revision available for rollback'
    }
    throw $failure
}
