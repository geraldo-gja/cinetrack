#requires -Version 7.3
# Personal, local cache only. See README for TMDB attribution and terms.
$ErrorActionPreference = 'Stop'
$root = Join-Path $PSScriptRoot '../.cinetrack-cache/demo/posters'
$entries = Import-Csv -LiteralPath (Join-Path $PSScriptRoot 'demo-posters.csv')
if ($entries.Count -ne 10) { throw 'Expected ten poster references' }
[IO.Directory]::CreateDirectory($root) | Out-Null
$stage = Join-Path $root ([guid]::NewGuid().ToString('N'))
[IO.Directory]::CreateDirectory($stage) | Out-Null
try {
    foreach ($entry in $entries) {
        if ($entry.type -cnotmatch '^(MOVIE|SERIES)$' -or $entry.demoId -notmatch '^[1-9][0-9]*$' -or
            $entry.poster -cnotmatch '^[a-zA-Z0-9_-]+\.jpg$') {
            throw 'Invalid poster reference'
        }
        $name = "$($entry.type.ToLowerInvariant())-$($entry.demoId).jpg"
        $path = Join-Path $stage $name
        $url = "https://image.tmdb.org/t/p/w500/$($entry.poster)"
        Invoke-WebRequest -Uri $url -OutFile $path -TimeoutSec 30 -MaximumRedirection 0 -MaximumRetryCount 2
        $bytes = [IO.File]::ReadAllBytes($path)
        if ($bytes.Length -lt 1024 -or $bytes[0] -ne 255 -or $bytes[1] -ne 216 -or
            $bytes[-2] -ne 255 -or $bytes[-1] -ne 217) {
            throw "Expected a complete JPEG for $name"
        }
    }

    $files = @(Get-ChildItem -LiteralPath $stage -File)
    if ($files.Count -ne 10) { throw 'Expected ten distinct poster files' }
    foreach ($file in $files) {
        [IO.File]::Move($file.FullName, (Join-Path $root $file.Name), $true)
    }
    Write-Output 'Cached ten TMDB posters. Start or restart the demo API to load them.'
} finally {
    Get-ChildItem -LiteralPath $stage -File | Remove-Item
    Remove-Item -LiteralPath $stage
}
