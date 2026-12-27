#requires -Version 7.3
# Use a disposable project so the test never writes to a developer's library.
$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $true
$project = 'ct-test-' + [guid]::NewGuid().ToString('N')
$previousPort = $env:API_PORT
$previousMode = $env:CINETRACK_MODE

function Invoke-TestCompose {
    docker compose -p $project --env-file .env.example -f compose.yaml @args
}

function Invoke-TestQuery([string] $Sql) {
    Invoke-TestCompose exec -T db psql -X -v ON_ERROR_STOP=1 -Atq -U cinetrack -d cinetrack_demo -c $Sql
}

function Get-TestApiUrl {
    $address = Invoke-TestCompose port api 8080
    if ($address -notmatch '^127\.0\.0\.1:[1-9][0-9]*$') { throw "Unexpected binding: $address" }
    return "http://$address"
}

function Assert-ApiReady {
    $health = Invoke-RestMethod "$(Get-TestApiUrl)/actuator/health" -TimeoutSec 10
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
        if ($before.Count -ne 1 -or $before[0] -notmatch '^1\|') { throw 'Expected one successful migration' }

        [guid] $id = Invoke-TestQuery @'
WITH saved AS (
    INSERT INTO media (source, media_type, external_id, title)
    VALUES ('DEMO', 'SERIES', '919116', 'Persistence check') RETURNING id
)
INSERT INTO library_items (media_id) SELECT id FROM saved RETURNING id;
'@

        # Only the initial membership needs a fixture while the catalog is unavailable.
        $library = "$(Get-TestApiUrl)/api/v1/library"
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
        $library = "$(Get-TestApiUrl)/api/v1/library"
        $view = Invoke-RestMethod -Uri $library -TimeoutSec 10
        $saved = Invoke-RestMethod -Uri $library -Method Post -ContentType 'application/json' -TimeoutSec 10 `
            -Body '{"source":"DEMO","mediaType":"SERIES","externalId":"919116"}' -StatusCodeVariable status
        if ($view.featuredItemId -ne $id -or $status -ne 200 -or $saved.id -ne $id -or
            $saved.progress.updatedAt -ne $corrected.progress.updatedAt -or $saved.progress.episode -ne 3) {
            throw 'The library lost its highlight or checkpoint after recreation or a repeated save'
        }
        Write-Output 'Verified JDBC, health, migration history, HTTP correction, restart and repeated save.'
    } finally {
        Invoke-TestCompose down --volumes
    }
} finally {
    $env:API_PORT = $previousPort
    $env:CINETRACK_MODE = $previousMode
    Pop-Location
}
