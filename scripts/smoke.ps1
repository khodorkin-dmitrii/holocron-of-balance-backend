param([ValidateRange(1024, 65535)][int]$PublishedPort = 18080)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) { throw 'Docker Desktop with Linux containers is required.' }
$project = 'holocron-smoke-' + [Guid]::NewGuid().ToString('N').Substring(0, 12)
$root = Split-Path -Parent $PSScriptRoot
$compose = Join-Path $root 'compose.yaml'
$baseUrl = "http://127.0.0.1:$PublishedPort"
$names = @('API_BIND_ADDRESS', 'API_PUBLISHED_PORT', 'PORT', 'MONGO_DATABASE', 'MONGO_USER', 'MONGO_PASSWORD')
$saved = @{}
foreach ($name in $names) { $saved[$name] = [Environment]::GetEnvironmentVariable($name, 'Process') }
function Invoke-Compose {
    & docker compose --project-name $project --file $compose @args
    if ($LASTEXITCODE -ne 0) { throw 'Compose command failed.' }
}
function Wait-Ready {
    $deadline = [DateTime]::UtcNow.AddSeconds(120)
    do {
        try {
            $response = Invoke-WebRequest "$baseUrl/health" -UseBasicParsing -TimeoutSec 5
            if ($response.StatusCode -eq 200) { return }
        } catch { }
        Start-Sleep -Seconds 1
    } while ([DateTime]::UtcNow -lt $deadline)
    throw 'API did not become ready within 120 seconds.'
}
function Assert-List([int]$Count) {
    $response = Invoke-WebRequest "$baseUrl/v1/me/favorites" -UseBasicParsing -TimeoutSec 10
    if ($response.StatusCode -ne 200) { throw 'Expected 200.' }
    $items = @($response.Content | ConvertFrom-Json | ForEach-Object { $_ })
    if ($items.Count -ne $Count) { throw "Expected $Count favorites." }
    if ($Count -eq 1 -and ($items[0].type -ne 'film' -or $items[0].id -ne 999)) {
        throw 'Unexpected persisted key.'
    }
}
function Invoke-Mutation([string]$Method) {
    $response = Invoke-WebRequest "$baseUrl/v1/me/favorites/film/999" -Method $Method -UseBasicParsing -TimeoutSec 10
    if ($response.StatusCode -ne 204) { throw 'Expected 204.' }
}
try {
    $env:API_BIND_ADDRESS = '127.0.0.1'
    $env:API_PUBLISHED_PORT = "$PublishedPort"
    $env:PORT = '8080'
    $env:MONGO_DATABASE = 'holocron_smoke'
    $env:MONGO_USER = 'holocron_smoke'
    $env:MONGO_PASSWORD = [Guid]::NewGuid().ToString('N')
    Invoke-Compose config --quiet
    Invoke-Compose up --build --detach
    Wait-Ready
    Assert-List 0
    Invoke-Mutation PUT
    Invoke-Mutation PUT
    Assert-List 1
    Invoke-Compose down
    Invoke-Compose up --detach
    Wait-Ready
    Assert-List 1
    Invoke-Mutation DELETE
    Invoke-Mutation DELETE
    Assert-List 0
    Invoke-Compose stop mongo
    foreach ($path in @('/health', '/v1/me/favorites')) {
        $status = & curl.exe --silent --output NUL --write-out '%{http_code}' --max-time 15 "$baseUrl$path"
        if ($LASTEXITCODE -ne 0 -or $status -ne '503') { throw "Expected 503 for $path during DB outage." }
    }
    Invoke-Compose start mongo
    Wait-Ready
    Assert-List 0
    Write-Output "PASS: $baseUrl; duplicate PUT, volume persistence of film/999, duplicate DELETE, DB outage and recovery."
} finally {
    try { Invoke-Compose down } finally {
        foreach ($name in $names) { [Environment]::SetEnvironmentVariable($name, $saved[$name], 'Process') }
        Write-Output "Isolated project: $project. Named volume ${project}_mongodb_data retained; no volume deletion was performed."
    }
}
