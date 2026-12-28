#requires -Version 7.3
# Use a disposable project so the test never writes to a developer's library.
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$project = 'ct-test-' + [guid]::NewGuid().ToString('N')
$previousPort = $env:API_PORT
$previousWebPort = $env:WEB_PORT
$previousOrigin = $env:API_ORIGIN
$previousMode = $env:CINETRACK_MODE

function Invoke-TestCompose {
    docker compose -p $project --env-file .env.example -f compose.yaml @args
}

function Invoke-TestQuery([string] $Sql) {
    Invoke-TestCompose exec -T db psql -X -v ON_ERROR_STOP=1 -Atq -U cinetrack -d cinetrack_demo -c $Sql
}

function Get-TestUrl([string] $Service) {
    $address = Invoke-TestCompose port $Service 8080
    if ($address -notmatch '^127\.0\.0\.1:[1-9][0-9]*$') { throw "Unexpected binding: $address" }
    return "http://$address"
}

function Assert-ApiReady {
    $health = Invoke-RestMethod "$(Get-TestUrl api)/actuator/health" -TimeoutSec 10
    if ($health.status -ne 'UP') { throw 'API health check failed' }
    $connected = Invoke-TestQuery @'
SELECT EXISTS (
    SELECT FROM pg_stat_activity
    WHERE datname = current_database() AND usename = current_user
      AND application_name = 'PostgreSQL JDBC Driver' AND client_addr IS NOT NULL
);
'@
    if ($connected -ne 't') { throw 'No PostgreSQL connection from the API' }
}

Push-Location (Join-Path $PSScriptRoot '..')
try {
    $env:API_PORT = '0'
    $env:WEB_PORT = '0'
    $env:API_ORIGIN = 'http://api:8080'
    $env:CINETRACK_MODE = 'demo'
    $config = Invoke-TestCompose config --format json | ConvertFrom-Json
    if ($config.volumes.data.name -ne "${project}_demo_data" -or
        $config.volumes.credentials.name -ne "${project}_demo_credentials") {
        throw 'Expected isolated test volumes'
    }

    try {
        Invoke-TestCompose up --build --wait --wait-timeout 120
        Assert-ApiReady
        $history = 'SELECT version, checksum, installed_on FROM flyway_schema_history WHERE success ORDER BY installed_rank'
        $before = @(Invoke-TestQuery $history)
        if ($before.Count -ne 4 -or $before[0] -notmatch '^1\|' -or $before[1] -notmatch '^2\|' -or
            $before[2] -notmatch '^3\|' -or $before[3] -notmatch '^4\|') {
            throw 'Expected migrations V1 through V4 in demo mode'
        }
        $web = Get-TestUrl web
        $page = Invoke-WebRequest "$web/" -TimeoutSec 10
        if ($page.Content -notmatch '<html lang="en"' -or $page.Content -notmatch '<app-root') {
            throw 'Expected the Angular entry point in English'
        }
        $api = "$web/api/v1"
        $library = "$api/library"
        $mode = Invoke-RestMethod "$api/config" -TimeoutSec 10
        $initial = Invoke-RestMethod $library -TimeoutSec 10
        $statuses = $initial.items.status
        if ($mode.mode -ne 'DEMO' -or $mode.catalog -ne 'CONFIGURED' -or
            $statuses -notcontains 'WATCHLIST' -or $statuses -notcontains 'WATCHED' -or
            $statuses -notcontains 'IN_PROGRESS' -or -not $initial.featuredItemId) {
            throw 'Expected a populated demo library'
        }
        $search = Invoke-RestMethod "$api/catalog/search?q=Eshref" -TimeoutSec 10
        if ($search.results.Count -ne 1 -or $search.results[0].media.title -ne 'Eshref Tek') {
            throw 'Expected the demo series'
        }
        $count = Invoke-TestQuery "SELECT count(*) FROM media WHERE source = 'DEMO'"
        if ($count -ne '10') { throw 'Expected ten demo titles' }
        $posters = 0
        foreach ($entry in Import-Csv -LiteralPath (Join-Path $PSScriptRoot 'demo-posters.csv')) {
            $details = Invoke-RestMethod "$api/catalog/DEMO/$($entry.type)/$($entry.demoId)" -TimeoutSec 10
            $file = "$($entry.type.ToLowerInvariant())-$($entry.demoId).jpg"
            $local = Join-Path '.cinetrack-cache/demo/posters' $file
            if (Test-Path -LiteralPath $local) {
                if ($details.media.posterUrl -ne "/demo/posters/$file") { throw "Missing local URL for $file" }
                $image = Invoke-WebRequest "$web/demo/posters/$file" -TimeoutSec 10
                $hash = [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData([byte[]]$image.Content))
                if ($image.Headers['Content-Type'] -notcontains 'image/jpeg' -or
                    $hash -ne (Get-FileHash -LiteralPath $local).Hash) { throw "Wrong poster for $file" }
                $posters++
            } elseif ($null -ne $details.media.posterUrl) {
                throw "Unexpected URL for absent poster $file"
            }
        }
        Write-Output "Verified ten titles and $posters local posters."
        $key = '{"source":"DEMO","mediaType":"SERIES","externalId":"42"}'
        $item = Invoke-RestMethod -Uri $library -Method Post -ContentType 'application/json' -TimeoutSec 10 `
            -Body $key -StatusCodeVariable status
        if ($status -ne 201) { throw 'Expected a new series on the Watchlist' }
        [guid] $id = $item.id
        $progress = @{ Uri = "$library/$id/progress"; Method = 'Put'; ContentType = 'application/json'; TimeoutSec = 10 }
        $first = Invoke-RestMethod @progress -Body '{"season":1,"episode":5}'
        $corrected = Invoke-RestMethod @progress -Body '{"season":1,"episode":3}'
        if ($first.progress.episode -ne 5 -or $corrected.progress.episode -ne 3 -or
            -not $corrected.progress.updatedAt -or $corrected.progress.updatedAt -eq $first.progress.updatedAt) {
            throw 'The episode correction did not update the checkpoint'
        }

        Invoke-TestCompose up --force-recreate --no-build --wait --wait-timeout 120
        Assert-ApiReady
        $after = @(Invoke-TestQuery $history)
        if (Compare-Object $before $after) { throw 'Migration history changed' }
        $row = Invoke-TestQuery "SELECT id, status, season, episode FROM library_items WHERE id = '$id'"
        if ($row -ne "$id|IN_PROGRESS|1|3") { throw 'Saved progress did not survive recreation' }
        $library = "$(Get-TestUrl web)/api/v1/library"
        $view = Invoke-RestMethod -Uri $library -TimeoutSec 10
        $saved = Invoke-RestMethod -Uri $library -Method Post -ContentType 'application/json' -TimeoutSec 10 `
            -Body $key -StatusCodeVariable status
        if ($view.featuredItemId -ne $id -or $status -ne 200 -or $saved.id -ne $id -or
            $saved.progress.updatedAt -ne $corrected.progress.updatedAt -or $saved.progress.episode -ne 3) {
            throw 'The library lost its highlight or checkpoint after recreation or a repeated save'
        }
        foreach ($entry in $view.items) {
            Invoke-RestMethod -Uri "$library/$($entry.id)" -Method Delete -TimeoutSec 10 | Out-Null
        }
        Invoke-TestCompose up --force-recreate --no-build --wait --wait-timeout 120
        $empty = Invoke-RestMethod "$(Get-TestUrl web)/api/v1/library" -TimeoutSec 10
        if ($null -eq $empty.items -or $empty.items.Count -ne 0 -or $empty.featuredItemId) {
            throw 'The demo library was repopulated after deletion'
        }
        if (Compare-Object $before @(Invoke-TestQuery $history)) { throw 'Demo migration history changed' }
        Write-Output 'Verified demo search, save, correction, persistent progress and empty library after restart.'
    } finally {
        Invoke-TestCompose down --volumes --rmi local
    }
} finally {
    $env:API_PORT = $previousPort
    $env:WEB_PORT = $previousWebPort
    $env:API_ORIGIN = $previousOrigin
    $env:CINETRACK_MODE = $previousMode
    Pop-Location
}
