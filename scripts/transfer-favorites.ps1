param(
    [Parameter(Mandatory)][string]$SourceBaseUrl,
    [Parameter(Mandatory)][string]$TargetBaseUrl,
    [switch]$RequireEmptyTarget,
    [switch]$Reconcile,
    [switch]$SaveSnapshot
)
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
foreach ($base in @($SourceBaseUrl, $TargetBaseUrl)) {
    $uri = [uri]$base
    if ($uri.Scheme -notin @('http', 'https') -or $uri.UserInfo -or $uri.Query -or $uri.Fragment -or $uri.AbsolutePath -ne '/') {
        throw 'Use an HTTP(S) origin without credentials, path, query or fragment.'
    }
}
if ($SourceBaseUrl.TrimEnd('/') -eq $TargetBaseUrl.TrimEnd('/')) { throw 'Source and target must differ.' }
function Invoke-Api([string]$Base, [string]$Method, [string]$Path) {
    $body = & curl.exe --silent --show-error --noproxy '*' --fail-with-body --max-time 15 --request $Method ($Base.TrimEnd('/') + $Path)
    if ($LASTEXITCODE -ne 0) { throw "Favorites API $Method failed; source stack has not been stopped." }
    return $body
}
function Read-Favorites([string]$Base) {
    $json = Invoke-Api $Base GET '/v1/me/favorites'
    if (-not $json.TrimStart().StartsWith('[')) { throw 'Expected a JSON array.' }
    # Windows PowerShell 5.1 emits a JSON array as one pipeline object; PS7 enumerates it.
    $items = @($json | ConvertFrom-Json | ForEach-Object { $_ })
    $keys = [Collections.Generic.HashSet[string]]::new([StringComparer]::Ordinal)
    foreach ($item in $items) {
        if ($item.type -cnotin @('film', 'person') -or
            ($item.id -isnot [long] -and $item.id -isnot [int]) -or $item.id -le 0) {
            throw 'Invalid favorite identity in API response.'
        }
        if (-not $keys.Add($item.type + '/' + ([long]$item.id).ToString([Globalization.CultureInfo]::InvariantCulture))) {
            throw 'Duplicate favorite identity in API response.'
        }
    }
    return [pscustomobject]@{ Json = $json; Items = $items; Keys = $keys }
}
$source = Read-Favorites $SourceBaseUrl
$target = Read-Favorites $TargetBaseUrl
if ($RequireEmptyTarget -and $target.Keys.Count -ne 0) { throw 'Migration requires an empty dedicated target.' }
if ($SaveSnapshot) {
    $snapshot = Join-Path (Split-Path -Parent $PSScriptRoot) '.env.migration-snapshot.json'
    [IO.File]::WriteAllText($snapshot, $source.Json, [Text.UTF8Encoding]::new($false))
}
foreach ($key in $source.Keys) { $null = Invoke-Api $TargetBaseUrl PUT ("/v1/me/favorites/$key") }
$removed = 0
if ($Reconcile) {
    foreach ($key in $target.Keys) {
        if (-not $source.Keys.Contains($key)) {
            $null = Invoke-Api $TargetBaseUrl DELETE ("/v1/me/favorites/$key")
            $removed++
        }
    }
}
$finalSource = Read-Favorites $SourceBaseUrl
$finalTarget = Read-Favorites $TargetBaseUrl
if (-not $source.Keys.SetEquals($finalSource.Keys)) { throw 'Source changed during transfer; repeat in a confirmed write-free window.' }
if (-not $finalSource.Keys.SetEquals($finalTarget.Keys)) { throw 'Source and target sets differ; keep PostgreSQL on the LAN endpoint.' }
Write-Output "Verified equal favorite sets: $($finalSource.Keys.Count) records; removed $removed target-only records."
