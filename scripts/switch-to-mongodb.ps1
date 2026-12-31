param(
    [switch]$ConfirmWritePause,
    [string]$MongoProject = 'holocron-mongodb',
    [string]$PostgresProject = 'holocronofbalancebackend'
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
if (-not $ConfirmWritePause) { throw 'Confirm a short write-free window on Android and Desktop before switching.' }
if ($MongoProject -eq $PostgresProject) { throw 'Separate Compose projects are required.' }
$root = Split-Path -Parent $PSScriptRoot
$mongoEnv = Join-Path $root '.env.mongodb'
$postgresEnv = Join-Path $root '.env.postgres'
$mongoCompose = Join-Path $root 'compose.yaml'
$postgresCompose = Join-Path $root 'compose.postgres.yaml'
function Read-EnvValue([string]$Text, [string]$Name) {
    $match = [regex]::Match($Text, '(?m)^' + [regex]::Escape($Name) + '=([^\r\n]*)')
    if (-not $match.Success) { throw "Missing $Name in local env file." }
    return $match.Groups[1].Value.Trim()
}
function Run-Compose([string]$Project, [string]$EnvFile, [string]$File, [string[]]$Arguments) {
    & docker compose --project-name $Project --env-file $EnvFile --file $File @Arguments
    if ($LASTEXITCODE -ne 0) { throw 'Compose command failed.' }
}
function Get-Keys([string]$Base) {
    $json = & curl.exe --silent --show-error --noproxy '*' --fail-with-body --max-time 15 ($Base + '/v1/me/favorites')
    if ($LASTEXITCODE -ne 0) { throw 'Favorites read failed.' }
    return @($json | ConvertFrom-Json | ForEach-Object { $_ } | ForEach-Object { $_.type + '/' + ([long]$_.id).ToString([Globalization.CultureInfo]::InvariantCulture) })
}
function Wait-Healthy([string]$Base) {
    $deadline = [DateTime]::UtcNow.AddSeconds(90)
    do {
        $code = & curl.exe --silent --noproxy '*' --output NUL --write-out '%{http_code}' --max-time 5 ($Base + '/health')
        if ($LASTEXITCODE -eq 0 -and $code -eq '200') { return }
        Start-Sleep -Seconds 1
    } while ([DateTime]::UtcNow -lt $deadline)
    throw 'API health check timed out.'
}
$oldMongoText = [IO.File]::ReadAllText($mongoEnv)
$postgresText = [IO.File]::ReadAllText($postgresEnv)
$lanBind = Read-EnvValue $postgresText 'API_BIND_ADDRESS'
$lanPort = Read-EnvValue $postgresText 'API_PUBLISHED_PORT'
$lan = 'http://' + $lanBind + ':' + $lanPort
$staging = 'http://' + (Read-EnvValue $oldMongoText 'API_BIND_ADDRESS') + ':' + (Read-EnvValue $oldMongoText 'API_PUBLISHED_PORT')
if ($lan -eq $staging) { throw 'MongoDB must still be on its separate staging endpoint.' }
Run-Compose $PostgresProject $postgresEnv $postgresCompose @('config', '--quiet')
Run-Compose $MongoProject $mongoEnv $mongoCompose @('config', '--quiet')
& (Join-Path $PSScriptRoot 'transfer-favorites.ps1') -SourceBaseUrl $lan -TargetBaseUrl $staging -Reconcile -SaveSnapshot
$expected = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
foreach ($key in @(Get-Keys $lan)) { $null = $expected.Add($key) }
$snapshotJson = [IO.File]::ReadAllText((Join-Path $root '.env.migration-snapshot.json'))
$snapshotKeys = @($snapshotJson | ConvertFrom-Json | ForEach-Object { $_ } | ForEach-Object { $_.type + '/' + ([long]$_.id).ToString([Globalization.CultureInfo]::InvariantCulture) })
if (-not $expected.SetEquals($snapshotKeys) -or -not $expected.SetEquals(@(Get-Keys $staging))) {
    throw 'Final snapshot changed before switch; PostgreSQL remains on LAN.'
}
$mongoText = [regex]::Replace($oldMongoText, '(?m)^API_BIND_ADDRESS=[^\r\n]*', 'API_BIND_ADDRESS=' + $lanBind)
$mongoText = [regex]::Replace($mongoText, '(?m)^API_PUBLISHED_PORT=[^\r\n]*', 'API_PUBLISHED_PORT=' + $lanPort)
try {
    Run-Compose $PostgresProject $postgresEnv $postgresCompose @('stop')
    [IO.File]::WriteAllText($mongoEnv, $mongoText, [Text.UTF8Encoding]::new($false))
    Run-Compose $MongoProject $mongoEnv $mongoCompose @('up', '--detach', '--no-build')
    Wait-Healthy $lan
    if (-not $expected.SetEquals(@(Get-Keys $lan))) { throw 'Post-switch favorite set differs.' }
    Write-Output "LAN switched to MongoDB; $($expected.Count) records match the final PostgreSQL snapshot. PostgreSQL volume retained."
} catch {
    Write-Warning 'Switch failed; restoring PostgreSQL on its original endpoint.'
    Run-Compose $MongoProject $mongoEnv $mongoCompose @('stop', 'api')
    [IO.File]::WriteAllText($mongoEnv, $oldMongoText, [Text.UTF8Encoding]::new($false))
    Run-Compose $PostgresProject $postgresEnv $postgresCompose @('up', '--detach', '--no-build')
    Wait-Healthy $lan
    if (-not $expected.SetEquals(@(Get-Keys $lan))) { throw 'Rollback endpoint is healthy but favorite comparison failed; inspect manually.' }
    throw 'MongoDB switch failed; PostgreSQL restored with matching data. Keep clients on their existing URL.'
}
