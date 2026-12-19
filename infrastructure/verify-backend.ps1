$ErrorActionPreference = 'Stop'
& "$PSScriptRoot/with-test-database.ps1" {
    Push-Location "$PSScriptRoot/../backend"
    try {
        & ./mvnw.cmd -B "-Dmaven.repo.local=$env:USERPROFILE/.m2/repository" clean verify
        if ($LASTEXITCODE) { throw 'Maven verification failed' }
    } finally {
        Pop-Location
    }

    Invoke-TestCompose restart postgres
    Invoke-TestCompose up -d --wait --wait-timeout 90 postgres
    Invoke-TestCompose run --rm --no-deps provision
    Invoke-TestCompose run --rm --no-deps provision -f /setup/verify.sql
}
