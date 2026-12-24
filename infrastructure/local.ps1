# Manage only the local development stack. Jenkins uses compose.prod.yml.
[CmdletBinding(DefaultParameterSetName='Profiles')]
param(
    [Parameter(ParameterSetName='Profiles')]
    [ValidateSet('minimal','infra','banking','payments','communications','frontend','identity','portals','full')]
    [string[]]$Profile = @('portals'),

    [Parameter(Mandatory, ParameterSetName='Services')]
    [ValidateSet('postgres','backend','customer-service','api-gateway','payment-simulator','notification-service','frontend','keycloak','redis','mailpit')]
    [string[]]$Service,

    [Parameter(ParameterSetName='Profiles')]
    [Parameter(ParameterSetName='Services')]
    [switch]$Build,

    [Parameter(Mandatory, ParameterSetName='IDE')]
    [ValidateSet('backend','customer-service','api-gateway','payment-simulator','notification-service')]
    [string]$IdeService,
    [Parameter(ParameterSetName='IDE')]
    [scriptblock]$Run,

    [Parameter(Mandatory, ParameterSetName='Down')]
    [switch]$Down,

    # Isolated smoke tests use generated environment values and the example file.
    [ValidatePattern('^nb-test-[a-f0-9]{32}$')]
    [string]$TestProject
)

$ErrorActionPreference = 'Stop'
$project = 'infrastructure'
$settings = '.env'
if ($TestProject) {
    $project = $TestProject
    $settings = '.env.example'
}
$compose = @('compose','--parallel','1','-p',$project,'--env-file',"$PSScriptRoot/$settings",
    '-f',"$PSScriptRoot/compose.yml",'--profile','full')

function Invoke-LocalCompose {
    & docker @compose @args
    if ($LASTEXITCODE) { throw "Compose $($args[0]) failed for $project" }
}

if ($Down -or ($PSCmdlet.ParameterSetName -eq 'Profiles' -and ($Profile -contains 'full' -or $Profile -contains 'portals'))) {
    $compose += @('-f',"$PSScriptRoot/compose.override.yml")
}
if ($Down) {
    Invoke-LocalCompose down
    return
}

$groups = @{
    minimal = @('frontend')
    infra = @('postgres')
    banking = @('backend','customer-service','api-gateway')
    payments = @('payment-simulator')
    communications = @('notification-service')
    frontend = @('frontend')
    identity = @('keycloak')
    portals = @('frontend','customer-service','api-gateway','employee-gateway','keycloak')
    full = @('frontend','customer-service','api-gateway','employee-gateway','payment-simulator','notification-service','keycloak')
}
$waitOptions = @('-d','--wait','--wait-timeout','180')
if (!$IdeService) {
    $selected = $Service
    if (!$Service) {
        $selected = $Profile | ForEach-Object { $groups[$_] } | Select-Object -Unique
    }
    $targets = @($selected | ForEach-Object { $_.ToLowerInvariant() })
    if ($targets -contains 'keycloak') { $waitOptions[-1] = '600' }
    if ($Build) { $waitOptions += '--build' }
    Write-Host "Starting $project containers and their dependencies: $targets"
    Invoke-LocalCompose up @waitOptions @targets
    Invoke-LocalCompose ps --services --status running
    return
}

$IdeService = $IdeService.ToLowerInvariant()
$module = if ($IdeService -eq 'backend') { 'core-banking-service' } else { $IdeService }
$running = @(Invoke-LocalCompose ps --services --status running | Where-Object { $_.Trim() })
if ($running -contains $IdeService) {
    throw "$IdeService is running in Docker. Stop it before launching the same service on the host."
}

$launch = @{ SPRING_PROFILES_ACTIVE = 'dev'; SERVER_ADDRESS = '127.0.0.1' }
if ($IdeService -ne 'api-gateway') {
    # Use the same PostgreSQL-compatible JVM zone as with-test-database.ps1.
    $launch.JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -Duser.timezone=UTC".Trim()
    # Changing the port mapping recreates PostgreSQL. Avoid disrupting other local applications.
    if ($running.Count -and $running -notcontains 'postgres') {
        throw 'Use -Down before switching to IDE mode.'
    }
    $compose += @('-f',"$PSScriptRoot/compose.ide.yml")
    if ($running -contains 'postgres') {
        $published = Invoke-LocalCompose ps --format json postgres | ConvertFrom-Json
        if (!($published.Publishers | Where-Object { $_.TargetPort -eq 5432 -and $_.PublishedPort })) {
            throw 'Use -Down before switching to IDE mode to preserve the volume and change the port mapping.'
        }
    }
    Write-Host "Starting PostgreSQL for $module on the host"
    Invoke-LocalCompose up @waitOptions postgres
    Invoke-LocalCompose run --rm --no-deps provision
    $launch.DB_ENDPOINT = Invoke-LocalCompose port postgres 5432
    if ($launch.DB_ENDPOINT -notmatch '^127\.0\.0\.1:\d+$') { throw 'Expected a loopback database endpoint' }
    # Let Compose parse quoting and interpolation. Never print the resolved configuration.
    $config = Invoke-LocalCompose config --format json | ConvertFrom-Json
    foreach ($entry in $config.services.$IdeService.environment.psobject.Properties) {
        if ($entry.Name -like '*_PASSWORD') { $launch[$entry.Name] = $entry.Value }
    }
    $config = $null
}

Write-Host "Launching $module on the host with the dev profile"
$before = @{}
try {
    foreach ($name in $launch.Keys) {
        $before[$name] = [Environment]::GetEnvironmentVariable($name)
        [Environment]::SetEnvironmentVariable($name, $launch[$name])
    }
    if ($Run) {
        & $Run $module
    } else {
        $backend = Join-Path $PSScriptRoot '../backend'
        & "$backend/mvnw.cmd" -f "$backend/pom.xml" -pl $module -am package -DskipTests
        if ($LASTEXITCODE) { throw "Failed to package $module" }
        $jar = Get-Item "$backend/$module/target/$module-*.jar"
        & java '-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:5005' -jar $jar.FullName
        if ($LASTEXITCODE) { throw "Failed to run $module" }
    }
} finally {
    foreach ($name in $before.Keys) {
        [Environment]::SetEnvironmentVariable($name, $before[$name])
    }
}
