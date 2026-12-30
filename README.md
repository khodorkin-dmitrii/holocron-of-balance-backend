# Holocron of Balance Backend

Standalone favorites API for [Holocron of Balance](https://github.com/khodorkin-dmitrii/holocron-of-balance). The server always selects one persistent demo profile; clients send no profile ID, password or token. **Anyone on the home LAN who can reach the API can read and change this shared list.** Authentication is required before public deployment.

## Implementation and verification status

Implemented: Ktor routes, validation, PostgreSQL schema, non-destructive Flyway startup migrations, JDBC persistence, Dockerfile/Compose, HTTP tests, real PostgreSQL integration coverage and an isolated restart smoke script. Client integration, dashboard, Cloud Run, registration and CI are deferred.

Verified on Windows on 2026-12-30: full Gradle build with seven passing tests (including real PostgreSQL integration), Docker image build, Compose startup, Windows HTTP requests to the configured LAN IPv4, and the isolated volume-recreation/outage smoke. `film/999` survived container recreation with the same named volume. The primary stack remains running with PostgreSQL private to Compose. The user also confirmed that both endpoints opened in a phone browser on the same home LAN; this is recorded separately from Windows requests to its own LAN IP.

## Stack

Pinned versions are in [the version catalog](gradle/libs.versions.toml): Kotlin 2.4.10, Ktor CIO 3.5.1, kotlinx.serialization 1.11.0, Coroutines 1.11.0, PostgreSQL JDBC 42.7.8, HikariCP 6.3.0, Flyway 11.14.1, Logback 1.5.20, JUnit 5.13.4 and Testcontainers 1.21.4. Gradle Wrapper 9.1.0 includes a distribution SHA-256; JDK 21 is required for host builds. Containers use Temurin 21.0.9_10 and PostgreSQL 17.7-alpine. Tags pin versions, not immutable image digests.

Compatibility references: [Kotlin/Gradle](https://kotlinlang.org/docs/gradle-configure-project.html), [Gradle/Java](https://docs.gradle.org/current/userguide/compatibility.html), [Ktor 3.5.1](https://github.com/ktorio/ktor/releases/tag/3.5.1), [HikariCP Java requirements](https://github.com/brettwooldridge/HikariCP), [Flyway Java API](https://documentation.red-gate.com/flyway/reference/usage/api-java), [Flyway PostgreSQL module](https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database), [Testcontainers 1.21.4 Docker compatibility](https://github.com/testcontainers/testcontainers-java/releases/tag/1.21.4).

## Windows startup

Prerequisite: Docker Desktop running **Linux containers** with Docker Compose v2 or later. A host JDK is needed only for Gradle development/tests. From this repository in PowerShell:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Edit .env: replace the example DB_PASSWORD before first startup.
docker compose config --quiet
docker compose up --build --detach
curl.exe --fail-with-body --retry 20 --retry-connrefused --retry-delay 1 http://127.0.0.1:8080/health
```

The API listens on `0.0.0.0` inside the container. Compose waits for PostgreSQL readiness; the API applies migrations before opening its HTTP listener. Startup fails if configuration/migrations fail. `up --detach` can return before the API is ready: poll `/health` as shown. PostgreSQL has no host port. Its data is in the project-scoped named `postgres_data` volume. The runtime image runs the API as a non-root user.

| Variable | Default / meaning |
| --- | --- |
| `API_BIND_ADDRESS` | `127.0.0.1`: Windows publication address |
| `API_PUBLISHED_PORT` | `8080`: Windows publication port |
| `PORT` | `8080`: API listener/container target port; integer 1..65535 |
| `DB_NAME` / `DB_USER` | `holocron` / `holocron` in Compose |
| `DB_PASSWORD` | Required through ignored `.env` or process environment |
| `DB_URL` | Set by Compose to `jdbc:postgresql://db:5432/<DB_NAME>`; required for host startup |

`.env` is read by Compose, not automatically by the JVM application. For a host JVM run, set `DB_URL`, `DB_USER`, `DB_PASSWORD` and optionally `PORT` as process environment variables for an independently reachable PostgreSQL instance, then `./gradlew.bat run`. The provided Compose database remains private. Changing PostgreSQL environment credentials after a volume is initialized does not change existing database credentials; do not delete data to work around this.

Normal stop and restart retain data:

```powershell
docker compose down
docker compose up --detach
```

No reset is part of normal startup. Do not use `down --volumes` to restart: it deletes persistent data.

## HTTP contract and manual smoke

| Request | Response |
| --- | --- |
| `GET /health` | `200 {"status":"ready"}` after migrations and a successful live DB query; `503` if DB unavailable |
| `GET /v1/me/favorites` | `200` JSON array, initially `[]`; sorted by lowercase type, then numeric ID |
| `PUT /v1/me/favorites/{type}/{id}` | `204` with no body, including an existing key |
| `DELETE /v1/me/favorites/{type}/{id}` | `204` with no body, including an absent key |

Only lowercase `film` and `person` are supported. IDs contain decimal digits and must fit positive signed `Long` (`1..9223372036854775807`). Leading zeroes normalize to the same numeric ID. A formally valid unknown key such as `film/999` is accepted. No catalog/network lookup occurs. JSON uses explicit `type` and numeric `id`, e.g. `[{"type":"film","id":1}]`; clients must preserve signed 64-bit integers (JavaScript consumers must avoid lossy Number parsing for large IDs).

Invalid types/IDs return `400 {"error":"Type must be film or person (lowercase)."}` or `400 {"error":"ID must be a positive signed 64-bit integer."}`. Missing path segments are unmatched routes (`404`). Database errors return `503 {"error":"Database is temporarily unavailable."}`; unexpected errors return a generic `500`. Responses contain no connection parameters or raw exception messages.

PowerShell commands for a running stack. This mutation/restart sequence is verified by the isolated smoke below; use it to preserve an existing demo list. The base URL here assumes the default loopback publication:

```powershell
$baseUrl = 'http://127.0.0.1:8080'
curl.exe --fail-with-body "$baseUrl/health"
curl.exe --fail-with-body "$baseUrl/v1/me/favorites"
curl.exe --fail-with-body -i -X PUT "$baseUrl/v1/me/favorites/film/999"
curl.exe --fail-with-body -i -X PUT "$baseUrl/v1/me/favorites/film/999"
curl.exe --fail-with-body "$baseUrl/v1/me/favorites"
# Expect exactly one film/999 if the list was initially empty.
docker compose down
docker compose up --detach
curl.exe --fail-with-body --retry 20 --retry-connrefused --retry-delay 1 "$baseUrl/health"
curl.exe --fail-with-body "$baseUrl/v1/me/favorites"
# film/999 must still exist after container recreation.
curl.exe --fail-with-body -i -X DELETE "$baseUrl/v1/me/favorites/film/999"
curl.exe --fail-with-body -i -X DELETE "$baseUrl/v1/me/favorites/film/999"
curl.exe --fail-with-body "$baseUrl/v1/me/favorites"
```

Use the isolated automated smoke instead when an existing demo list must be preserved:

```powershell
./scripts/smoke.ps1
# Alternative host port if 18080 is occupied:
./scripts/smoke.ps1 -PublishedPort 18081
```

The script creates a unique Compose project/database/volume with transient credentials, publishes only loopback, asserts empty -> duplicate PUT -> one `film/999` -> `down`/`up` without volume deletion -> key persists -> duplicate DELETE -> empty. It also stops/starts PostgreSQL and asserts HTTP 503/recovery. It stops its containers in `finally`, restores process environment and prints the retained test volume name. It never operates on the normal Compose project or deletes volumes. Testcontainers integration uses its own disposable database independently.

## Home LAN access

Run `ipconfig` on Windows and find the active adapter's local IPv4 address. Set `API_BIND_ADDRESS` in ignored `.env` to **that address**, keep `API_PUBLISHED_PORT=8080`, and run `docker compose up --detach` to recreate the API publication. On Windows and the phone use `http://<Windows-IPv4>:8080`; `127.0.0.1` on a phone refers to the phone. With publication bound only to the LAN IP, loopback is not the chosen host endpoint.

On another device connected to the same trusted home LAN, open these URLs in a browser, replacing the placeholder with the Windows IPv4:

```text
http://<Windows-IPv4>:8080/health
http://<Windows-IPv4>:8080/v1/me/favorites
```

Or, in that device's terminal:

```sh
curl --fail-with-body http://<Windows-IPv4>:8080/health
curl --fail-with-body http://<Windows-IPv4>:8080/v1/me/favorites
```

Record device, URL and result separately. A Windows request to its own LAN IP is not a second-device check. Guest Wi-Fi/client isolation may prevent device-to-host access. Do not add router port forwarding or expose this unauthenticated API publicly.

If Windows Firewall blocks access on a trusted **Private** network, an administrator may explicitly authorize the following rule. It was **not executed** during implementation. TCP port **8080**, profile **Private**, source scope **LocalSubnet**; change the port if `API_PUBLISHED_PORT` differs:

```powershell
New-NetFirewallRule -DisplayName 'Holocron demo API 8080' -Direction Inbound -Action Allow -Protocol TCP -LocalPort 8080 -Profile Private -RemoteAddress LocalSubnet
```

See [Microsoft's firewall command reference](https://learn.microsoft.com/en-us/powershell/module/netsecurity/new-netfirewallrule?view=windowsserver2025-ps). No firewall settings were changed here.

Check the active profile with `Get-NetConnectionProfile`. A rule scoped to Private will not apply while that interface is Public. Only classify a network as Private if it is a trusted home network; the verification task did not change the network category or add firewall rules.

## Development checks

With `JAVA_HOME` pointing to a working JDK 21:

```powershell
./gradlew.bat compileKotlin
./gradlew.bat test installDist
./gradlew.bat build
# Explicit database-only suite (requires Docker):
./gradlew.bat integrationTest
```

`test` runs six configuration/HTTP tests without Docker. `build` includes `integrationTest` via `check`; missing Docker fails rather than silently skipping database coverage. The integration test checks real migrations, stable seed, FK/check/unique constraints, both types, Long.MAX_VALUE, concurrent PUT, deterministic reads, pool/application recreation, repeat migrations, repeated DELETE and DB outage. The separate smoke script checks actual TCP HTTP and Compose volume persistence across container recreation.

Actual runtime verification on 2026-12-30:

- Environment: WSL 3.0.5.0 with WSL2 selected, Docker Desktop 4.103.0, Linux Engine 29.10.2 and Compose 5.8.1. Docker Desktop was downloaded from the official Docker source and its Docker Inc Authenticode signature verified. The host component-store repair and enabling VirtualMachinePlatform required administrator action and a reboot before this verification.
- `./gradlew.bat build --rerun-tasks --console=plain`: passed, all nine actionable tasks executed. JUnit XML confirms 2 configuration tests, 4 HTTP tests and 1 real PostgreSQL integration test; 0 failures, 0 skipped. Testcontainers actually started PostgreSQL and exercised the migration/constraint/persistence/outage checks.
- `docker compose config --quiet` and `docker compose up --build --detach`: passed, including multi-stage image build. `docker compose ps` shows the API running on its configured LAN IPv4/8080 and PostgreSQL healthy with no host port.
- Windows `curl.exe --noproxy '*' --fail-with-body` requests to `http://<Windows-IPv4>:8080/health` and `/v1/me/favorites`: HTTP 200 with `{"status":"ready"}` and `[]`. The actual LAN address is kept only in ignored `.env`, not committed here.
- `./scripts/smoke.ps1`: passed over `http://127.0.0.1:18080`, including duplicate PUT, one `film/999`, container recreation against the same named volume, persisted key, duplicate DELETE, empty list, DB outage HTTP 503 and recovery. The isolated test stack was stopped and its named volume retained; the primary stack/data were preserved.
- The user confirmed that both `/health` and `/v1/me/favorites` opened in a phone browser on the same home LAN over HTTP. This is a manual user-confirmed second-device result, separate from the automated Windows requests; the phone model/OS was not recorded. No firewall/network-profile change was needed or made.

Earlier compilation/distribution checks and the packaged launcher's generic exit-1 behavior against an unavailable database also passed. See [roadmap](docs/roadmap.md) for remaining acceptance checks.

## Documentation

- [Architecture and schema](docs/architecture.md)
- [Roadmap and readiness criteria](docs/roadmap.md)
- [Agent instructions](AGENTS.md)
- [Skill preparation record](docs/codex-skills.md)

## Disclaimer

Holocron of Balance is a non-commercial, unofficial fan and educational project. It is not affiliated with or endorsed by Lucasfilm or Disney.
