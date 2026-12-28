#requires -Version 7.3
# Explicit live check only. CI and the automated tests never need a TMDB token.
param([Parameter(Mandatory)][securestring] $Token)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$project = 'ct-live-' + [guid]::NewGuid().ToString('N')
$previousPort = $env:API_PORT
$previousMode = $env:CINETRACK_MODE
$previousToken = $env:TMDB_READ_ACCESS_TOKEN

function Invoke-LiveCompose {
    docker compose -p $project --env-file .env.example -f compose.yaml -f compose.tmdb.yaml @args
}

function Get-LiveApi([string] $Path) {
    Invoke-RestMethod "$api/$Path" -TimeoutSec 15
}

Push-Location (Join-Path $PSScriptRoot '..')
try {
    $env:API_PORT = '0'
    $env:CINETRACK_MODE = 'real'
    $env:TMDB_READ_ACCESS_TOKEN = $null
    $config = Invoke-LiveCompose config --format json | ConvertFrom-Json
    if ($config.volumes.data.name -ne "${project}_real_data" -or
        $config.volumes.credentials.name -ne "${project}_real_credentials") {
        throw 'Expected isolated real-mode volumes'
    }

    try {
        Invoke-LiveCompose build db api
        try {
            $env:TMDB_READ_ACCESS_TOKEN = ConvertFrom-SecureString $Token -AsPlainText
            Invoke-LiveCompose up --no-build --wait --wait-timeout 120 api
        } finally {
            $env:TMDB_READ_ACCESS_TOKEN = $null
        }

        $address = Invoke-LiveCompose port api 8080
        if ($address -notmatch '^127\.0\.0\.1:[1-9][0-9]*$') { throw 'Unexpected API binding' }
        $api = "http://$address/api/v1"
        $mode = Get-LiveApi 'config'
        if ($mode.mode -ne 'REAL' -or $mode.catalog -ne 'CONFIGURED') { throw 'Expected a configured real catalog' }

        $page = Get-LiveApi 'catalog/search?q=Inception&page=1'
        $movie = $page.results.media | Where-Object { $_.mediaType -eq 'MOVIE' -and $_.externalId -eq '27205' }
        if ($movie.source -ne 'TMDB' -or $movie.releaseYear -ne 2010 -or $movie.title -ne 'Inception') {
            throw 'The movie search did not return the expected title'
        }
        if ((Get-LiveApi 'library').items.Count -ne 0) { throw 'Search changed the library' }

        $detail = Get-LiveApi 'catalog/TMDB/MOVIE/27205'
        if ($detail.media.posterUrl -notlike 'https://image.tmdb.org/*' -or
            $detail.media.runtimeMinutes -le 0 -or !$detail.media.genres) {
            throw 'Expected a movie poster reference, duration and genres'
        }
        $fargoSearch = Get-LiveApi 'catalog/search?q=Fargo'
        $types = ($fargoSearch.results.media | Where-Object title -eq 'Fargo').mediaType
        if ($types -notcontains 'MOVIE' -or $types -notcontains 'SERIES') { throw 'Expected both Fargo titles' }
        $series = Get-LiveApi 'catalog/TMDB/SERIES/60622'
        if ($series.media.title -ne 'Fargo' -or $series.media.mediaType -ne 'SERIES') {
            throw 'Expected the series details'
        }

        $saved = Invoke-RestMethod -Uri "$api/library" -Method Post -ContentType 'application/json' -TimeoutSec 15 `
            -Body '{"source":"TMDB","mediaType":"MOVIE","externalId":"27205"}' -StatusCodeVariable status
        $after = Get-LiveApi 'catalog/TMDB/MOVIE/27205'
        if ($status -ne 201 -or !$saved.id -or $after.libraryItemId -ne $saved.id -or
            (Get-LiveApi 'library').items[0].media.posterUrl -ne $detail.media.posterUrl) {
            throw 'Expected the saved movie and poster URL in the library'
        }
        Write-Output 'Verified live TMDB search, movie and series details, homonyms, poster URL and library membership.'
    } finally {
        Invoke-LiveCompose down --volumes --rmi local
    }
} finally {
    $env:TMDB_READ_ACCESS_TOKEN = $previousToken
    $env:CINETRACK_MODE = $previousMode
    $env:API_PORT = $previousPort
    Pop-Location
}
