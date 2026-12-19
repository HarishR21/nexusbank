# Run from Windows PowerShell with Docker Engine, Compose, curl.exe and Java 25.
$ErrorActionPreference = 'Stop'
$project = 'nb-test-' + [guid]::NewGuid().ToString('N')
$root = Split-Path $PSScriptRoot -Parent
$local = Join-Path $root 'local.ps1'
$example = Join-Path $root '.env.example'
$compose = @('compose','-p',$project,'--env-file',$example,'-f',"$root/compose.yml",'--profile','full')
$jar = Join-Path ([IO.Path]::GetTempPath()) "$project.jar"
$before = @{}

# The Windows java.exe on PATH can be a launcher that spawns a separate JVM.
# Resolve the runtime first so the process handle owns the actual server.
function Get-TestJavaPath {
    $ErrorActionPreference = 'Continue'
    $line = java -XshowSettings:properties -version 2>&1 | Select-String '^\s*java.home = '
    if ($LASTEXITCODE -or !$line) { throw 'Cannot locate the Java runtime' }
    return Join-Path ($line.ToString() -split ' = ',2)[1] 'bin/java.exe'
}

$javaPath = Get-TestJavaPath

function Invoke-SmokeCompose {
    & docker @compose @args
    if ($LASTEXITCODE) { throw "Smoke test Compose $($args[0]) failed" }
}

function Assert-RunningServices([string[]]$Expected) {
    $actual = @(Invoke-SmokeCompose ps --services --status running | Where-Object { $_.Trim() })
    if (Compare-Object $Expected $actual) { throw "Expected $Expected, found $actual" }
}

function Invoke-ProbeSql([string]$Query) {
    Invoke-SmokeCompose exec -T postgres psql -X -At -v ON_ERROR_STOP=1 -U postgres -d nexusbank -c $Query
}

function Test-PortalRoutes {
    foreach ($port in 4200,4201) {
        $title = if ($port -eq 4200) { 'CustomerPortal' } else { 'EmployeePortal' }
        $address = Invoke-SmokeCompose port frontend $port
        $page = Invoke-WebRequest "http://$address/" -UseBasicParsing -TimeoutSec 10
        if (!$page.Content.Contains("<title>$title</title>")) { throw "Wrong portal on $port" }
        # The skeleton has no banking routes. A correlated Core 404 proves that Nginx forwarded /api/.
        $id = [guid]::NewGuid().ToString()
        $body = curl.exe -sS --max-time 10 -H "X-Correlation-ID: $id" "http://$address/api/v1/missing"
        if ($LASTEXITCODE) { throw "Probe failed on $port" }
        $problem = $body | ConvertFrom-Json
        if ($problem.status -ne 404 -or $problem.code -ne 'API_NOT_FOUND' -or $problem.correlationId -ne $id) {
            throw "Unexpected API response through $title"
        }
        Write-Host "$title and API route OK"
    }
}

try {
    $settings = @{ POSTGRES_USER='postgres'; POSTGRES_DB='nexusbank' }
    foreach ($line in Get-Content $example) {
        if ($line -match '^([A-Z_]+_PASSWORD)=') { $settings[$Matches[1]] = [guid]::NewGuid().ToString('N') }
        if ($line -match '^(LOCAL_[A-Z_]+_PORT)=') { $settings[$Matches[1]] = '0' }
    }
    foreach ($key in $settings.Keys) {
        $before[$key] = [Environment]::GetEnvironmentVariable($key)
        [Environment]::SetEnvironmentVariable($key, $settings[$key])
    }

    & $local -TestProject $project -Profile minimal -Build
    Assert-RunningServices @('postgres','backend','frontend')
    Test-PortalRoutes
    Invoke-ProbeSql "CREATE TABLE restart_probe (marker text); INSERT INTO restart_probe VALUES ('$project');"
    Invoke-SmokeCompose cp backend:/app/app.jar $jar
    try {
        & $local -TestProject $project -IdeService backend -Run { throw 'Duplicate host launch' }
        throw 'Missing duplicate check'
    } catch {
        if ($_.Exception.Message -notlike 'backend is running in Docker*') { throw }
    }

    & $local -TestProject $project -Down
    & $local -TestProject $project -Service frontend
    Assert-RunningServices @('postgres','backend','frontend')
    if ((Invoke-ProbeSql 'SELECT marker FROM restart_probe') -ne $project) { throw 'Lost volume data' }
    Test-PortalRoutes
    & $local -TestProject $project -Down

    # Reuse the exact built JAR on the host, independently of the local Maven cache.
    & $local -TestProject $project -IdeService backend -Run {
        param($module)
        if ($module -ne 'core-banking-service') { throw 'Wrong host module' }
        Assert-RunningServices @('postgres')
        $listener = [Net.Sockets.TcpListener]::new([Net.IPAddress]::Loopback,0)
        $listener.Start()
        $port = $listener.LocalEndpoint.Port
        $listener.Stop()
        $process = Start-Process -FilePath $javaPath -WindowStyle Hidden -PassThru -ArgumentList @(
            '-Xmx192m','-XX:ActiveProcessorCount=2','-XX:+UseSerialGC','-jar',('"' + $jar + '"'),"--server.port=$port")
        try {
            $deadline = [DateTime]::UtcNow.AddSeconds(120)
            do {
                if ($process.HasExited) { throw 'Host Core exited before becoming healthy' }
                try {
                    $health = Invoke-RestMethod "http://127.0.0.1:$port/actuator/health" -TimeoutSec 3
                    if ($health.status -eq 'UP') { break }
                } catch { # The JVM may still be starting.
                }
                if ([DateTime]::UtcNow -gt $deadline) { throw 'Host Core health timed out' }
                Start-Sleep -Seconds 2
            } while ($true)
        } finally {
            if (!$process.HasExited) {
                $process.Kill()
                $process.WaitForExit()
            }
        }
    }
    if ((Invoke-ProbeSql 'SELECT marker FROM restart_probe') -ne $project) { throw 'IDE volume changed' }
    Write-Host 'Local routing, persistence and host Core checks passed'
} finally {
    try {
        Invoke-SmokeCompose down -v --rmi local
    } finally {
        foreach ($key in $before.Keys) {
            [Environment]::SetEnvironmentVariable($key, $before[$key])
        }
        if (Test-Path -LiteralPath $jar) { Remove-Item -LiteralPath $jar }
    }
}
