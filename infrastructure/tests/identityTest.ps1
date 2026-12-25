# Use only a fresh test project. The child generates disposable realm fixtures.
$line = java -XshowSettings:properties -version 2>&1 | Select-String '^\s*java.home = '
if ($LASTEXITCODE -or !$line) { throw 'Cannot locate Java runtime' }
$env:NB_TEST_JAVA = Join-Path ($line.ToString() -split ' = ',2)[1] 'bin/java.exe'
$ErrorActionPreference = 'Stop'
$infra = Split-Path $PSScriptRoot -Parent
& "$infra/with-test-database.ps1" {
    param($project)
    node "$infra/tests/identityTest.mjs" $project
    if ($LASTEXITCODE) { throw 'Identity integration failed' }
}
