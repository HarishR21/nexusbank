# Local simulation only. The operator must independently verify the subject in person.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][guid] $CustomerSubject,
    [Parameter(Mandatory)][guid] $BranchReference,
    [Parameter(Mandatory)][switch] $IdentityVerified
)
$ErrorActionPreference = 'Stop'
if (!$IdentityVerified -or $CustomerSubject -eq [guid]::Empty -or $BranchReference -eq [guid]::Empty) {
    throw 'Verified identity, Keycloak subject and live sign-in reference required.'
}
$compose = Join-Path $PSScriptRoot '../../infrastructure/compose.yml'
$key = "branch:customers:${CustomerSubject}:$BranchReference"
$reply = docker compose -f $compose --profile identity exec -T redis redis-cli SET $key approved NX EX 300
if ($LASTEXITCODE -ne 0 -or $reply -ne 'OK') {
    throw 'Approval unavailable or already pending.'
}
Write-Output 'Approved for this sign-in only. Expires in five minutes.'
