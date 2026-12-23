# Read Maven metadata once on Windows. Docker reads one archive instead of thousands of POMs.
param([Parameter(Mandatory)][string]$Archive)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$repository = (Resolve-Path -LiteralPath "$env:USERPROFILE/.m2/repository").Path
$output = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Archive)
$zip = [IO.Compression.ZipFile]::Open($output, [IO.Compression.ZipArchiveMode]::Create)
$count = 0
try {
    foreach ($path in [IO.Directory]::EnumerateFiles($repository, '*', [IO.SearchOption]::AllDirectories)) {
        $extension = [IO.Path]::GetExtension($path)
        if ($extension -notin '.pom', '.xml') { continue }
        $relative = $path.Substring($repository.Length + 1).Replace('\', '/')
        [void][IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
            $zip, $path, $relative, [IO.Compression.CompressionLevel]::Fastest)
        if ($extension -eq '.pom') { $count++ }
    }
    if (!$count) { throw 'No cached POMs found after Maven verification.' }
} finally {
    $zip.Dispose()
}
Write-Output "Prepared $count Maven POMs for offline analysis."
