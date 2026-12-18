# Run a check against an isolated cluster and restore the caller's environment.
param([Parameter(Mandatory)][scriptblock]$Check)
$ErrorActionPreference = 'Stop'
$project = 'nb-test-' + [guid]::NewGuid().ToString('N')
$compose = @('compose','-p',$project,'-f',"$PSScriptRoot/compose.test.yml")
$settings = @{
    POSTGRES_USER = 'nexusbank'
    POSTGRES_DB = 'nexusbank_test'
    DB_ENDPOINT = ''
    SPRING_PROFILES_ACTIVE = 'test'
    JAVA_TOOL_OPTIONS = "$env:JAVA_TOOL_OPTIONS -Duser.timezone=UTC".Trim()
}
foreach ($line in Get-Content "$PSScriptRoot/.env.example") {
    if ($line -match '^([A-Z_]+_PASSWORD)=') {
        $settings[$Matches[1]] = [guid]::NewGuid().ToString('N')
    }
}
$before = @{}
foreach ($name in $settings.Keys) {
    $before[$name] = [Environment]::GetEnvironmentVariable($name)
    [Environment]::SetEnvironmentVariable($name, $settings[$name])
}

function Invoke-TestCompose {
    docker @compose @args
    if ($LASTEXITCODE) { throw "Test Compose failed ($LASTEXITCODE)" }
}
try {
    Invoke-TestCompose up -d --wait --wait-timeout 90 postgres
    Invoke-TestCompose run --rm --no-deps provision
    $env:DB_ENDPOINT = Invoke-TestCompose port postgres 5432
    if (!$env:DB_ENDPOINT) { throw 'Missing PostgreSQL endpoint' }
    & $Check $project
} finally {
    try { Invoke-TestCompose down -v }
    finally {
        foreach ($name in $before.Keys) {
            [Environment]::SetEnvironmentVariable($name, $before[$name])
        }
    }
}
