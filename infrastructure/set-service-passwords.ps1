# Populate missing service passwords only. Leave the PostgreSQL administrator unchanged.
param([Parameter(Mandatory)][string]$Path)
$ErrorActionPreference = 'Stop'
$file = Get-Item -LiteralPath $Path
if ($file.Name -notin '.env', '.env.dev', '.env.prod') {
    throw 'Select a private .env, .env.dev or .env.prod file.'
}
$utf8 = [Text.UTF8Encoding]::new($false, $true)
$content = [IO.File]::ReadAllText($file.FullName, $utf8)
$random = [Security.Cryptography.RandomNumberGenerator]::Create()
$count = 0
try {
    foreach ($line in Get-Content "$PSScriptRoot/.env.example") {
        if ($line -notmatch '^([A-Z]+_(USER|MIGRATOR)_PASSWORD|(?:CUSTOMER|EMPLOYEE)_CLIENT_SECRET)=') { continue }
        if ($Matches[1].EndsWith('_CLIENT_SECRET') -and $file.Name -ne '.env') { continue }
        $key = $Matches[1]
        $entries = [regex]::Matches($content, "(?m)^[ \t]*(?:export[ \t]+)?$key[ \t]*=[^\r\n]*")
        if ($entries.Count -gt 1) { throw "Duplicate entry for $key" }
        if ($entries.Count -and ($entries[0].Value -split '=', 2)[1].Trim().Length -gt 0) { continue }
        $bytes = [byte[]]::new(32)
        $random.GetBytes($bytes)
        $entry = "$key=" + [Convert]::ToBase64String($bytes)
        if ($entries.Count) {
            $match = $entries[0]
            $content = $content.Remove($match.Index, $match.Length).Insert($match.Index, $entry)
        } else {
            if (!$content.EndsWith([Environment]::NewLine)) { $content += [Environment]::NewLine }
            $content += $entry + [Environment]::NewLine
        }
        $count++
    }
} finally {
    $random.Dispose()
}
if ($count) { [IO.File]::WriteAllText($file.FullName, $content, $utf8) }
Write-Output "Generated $count service passwords in $($file.Name)."
