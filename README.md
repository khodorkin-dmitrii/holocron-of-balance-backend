# Holocron of Balance Backend — MongoDB experiment

Standalone favorites API for Holocron of Balance. This branch replaces PostgreSQL storage with MongoDB while preserving the Android/Desktop HTTP contract. Catalogs, dossiers, artwork and client code remain outside this backend.

The API always selects the same public demo profile ID, `00000000-0000-0000-0000-000000000001`. Clients send no profile ID, password or token. Anyone who can reach this trusted-LAN demo API can modify the shared favorites list.

## Stack and storage

Kotlin 2.4.10, JDK 21, Gradle Wrapper 9.1.0, Ktor CIO 3.5.1, Coroutines/serialization 1.11.0 and the **official MongoDB Kotlin Coroutine Driver 5.6.4**, aligned by its BOM. Server image: `mongo:8.0.17`. Testcontainers remains 1.21.4. Versions are pinned in [the version catalog](gradle/libs.versions.toml); this task does not upgrade unrelated dependencies.

Compatibility and API references: [official Kotlin driver setup/BOM](https://www.mongodb.com/docs/drivers/kotlin/coroutine/current/getting-started/), [driver/server compatibility](https://www.mongodb.com/docs/drivers/compatibility/), [unique indexes](https://www.mongodb.com/docs/manual/core/index-unique/), [concurrent upserts](https://www.mongodb.com/docs/manual/reference/command/update/), [official Mongo image](https://hub.docker.com/_/mongo), [Testcontainers MongoDB](https://java.testcontainers.org/modules/databases/mongodb/). Compilation and real-server integration checks verify the selected versions on this project's JDK/Kotlin stack; no Kotlin-object BSON serializer is needed because persistence uses explicit BSON Documents.

`profiles` contains the stable demo `_id`. Each document in `favorites` contains `profileId` (string), `entityType` (string), `entityId` (**BSON Int64**), plus MongoDB's generated `_id`. Initialization upserts the demo profile and creates the unique `(profileId, entityType, entityId)` index **before HTTP starts**. PUT uses an atomic upsert; a racing duplicate-key result is acknowledged only after the exact key is found. DELETE is idempotent. Reads filter by the demo profile and use simple collation, type ordering and numeric ID ordering.

The existing `FavoritesStore` boundary remains. JDBC, HikariCP, Flyway, SQL migrations and SQL runtime settings are removed from the MongoDB application. The PostgreSQL source is preserved at commit `fa542a8` on `main`; [the rollback Compose file](compose.postgres.yaml) runs its separately preserved image rather than building this branch as PostgreSQL.

## Windows startup and parallel staging

Prerequisites: Docker Desktop Linux Engine/Compose and, for host builds, JDK 21. The API container runs as a non-root user. MongoDB has no published host port and has its own project-scoped named `mongodb_data` volume.

Preserve the existing PostgreSQL `.env`. Use a separate ignored MongoDB file:

```powershell
if (-not (Test-Path .env.mongodb)) { Copy-Item .env.example .env.mongodb }
# Set a new MONGO_PASSWORD in .env.mongodb; keep credentials private.
# For parallel staging set API_BIND_ADDRESS=127.0.0.1 and API_PUBLISHED_PORT=18081.
docker compose --env-file .env.mongodb -p holocron-mongodb config --quiet
docker compose --env-file .env.mongodb -p holocron-mongodb up --build --detach
curl.exe --noproxy '*' --fail-with-body --retry 20 --retry-connrefused --retry-delay 1 http://127.0.0.1:18081/health
```

| Variable | Meaning |
| --- | --- |
| `PORT` | Internal API port, default 8080 |
| `API_BIND_ADDRESS` | Host publication address, default 127.0.0.1 |
| `API_PUBLISHED_PORT` | Host publication port, default 8080; staging uses 18081 |
| `MONGO_DATABASE` | Application database, default `holocron` in Compose |
| `MONGO_USER` / `MONGO_PASSWORD` | MongoDB credentials; Compose initializes its private database user on an empty volume |
| `MONGO_URI` | Set by Compose to `mongodb://mongo:27017`; required for a host JVM launch |

Credentials are supplied separately from the URI and are never logged. For the local Compose demo the MongoDB user is initialized in `admin`; API authentication remains outside this task. Changing initialization credentials does not change users in an existing volume. `.env` files are read by Compose, not automatically by the JVM. A host launch requires the MongoDB variables in process environment, then `./gradlew.bat run`.

Use the same project name for normal restarts:

```powershell
docker compose --env-file .env.mongodb -p holocron-mongodb down
docker compose --env-file .env.mongodb -p holocron-mongodb up --detach
```

Do not add `--volumes` to a restart. Do not run the PostgreSQL rollback manifest under the MongoDB project name, or vice versa.

## Unchanged HTTP contract

| Request | Response |
| --- | --- |
| `GET /health` | `200 {"status":"ready"}` after initialization and a live MongoDB ping; `503` while DB is unavailable |
| `GET /v1/me/favorites` | `200` JSON array, empty `[]`, ordered by type then numeric ID |
| `PUT /v1/me/favorites/{type}/{id}` | `204`, including an existing key |
| `DELETE /v1/me/favorites/{type}/{id}` | `204`, including an absent key |

Only lowercase `film` and `person`, with positive signed Long IDs (`1..9223372036854775807`), are accepted. IDs contain decimal digits; leading zeroes normalize. Unknown formal keys such as `film/999` remain valid. JSON still uses explicit numeric `id`, e.g. `[{"type":"film","id":2}]`; consumers must preserve 64-bit precision. No catalog lookup or provider URL is involved.

Invalid inputs return the same `400 {"error":"..."}` validation messages. Missing path segments remain `404`. Database failures return `503 {"error":"Database is temporarily unavailable."}`; unexpected failures return generic `500`. Cancellation is preserved. Failed/ambiguous network writes are not a new synchronization policy or an offline queue.

## Transfer and controlled LAN switch

The retained PostgreSQL baseline uses the original Compose project `holocronofbalancebackend`, its original named `postgres_data` volume and ignored `.env.postgres`. The existing `.env` is not overwritten. Before changing the backend branch, preserve its image/configuration:

```powershell
if (-not (Test-Path .env.postgres)) { Copy-Item .env .env.postgres }
docker image tag holocronofbalancebackend-api:latest holocron-postgres-api:rollback-fa542a8
```

Keep PostgreSQL on the original LAN endpoint while the new target passes its build, tests and smoke. The migration target is the dedicated `holocron-mongodb` project, not the disposable smoke project.

Preliminary transfer, requiring a clean target:

```powershell
./scripts/transfer-favorites.ps1 -SourceBaseUrl 'http://<Windows-IPv4>:8080' -TargetBaseUrl 'http://127.0.0.1:18081' -RequireEmptyTarget
```

The script only uses GET/PUT/DELETE through the existing API. It validates 64-bit identities, compares sets rather than order and refuses a changing source or unequal result. It prints counts, not user favorites or secrets. A preliminary copy is not the final source of truth.

**Agree a short write-free window on both clients before switching.** Do not add/remove favorites until the switch result is reported:

```powershell
./scripts/switch-to-mongodb.ps1 -ConfirmWritePause
```

This script reads the original endpoint from `.env.postgres`, performs a final transfer with `-Reconcile` (including deletion of target-only records), saves the final source JSON in ignored `.env.migration-snapshot.json`, and rechecks source/target against that snapshot. Only then does it stop PostgreSQL **without deleting its volume**, update the MongoDB publication in `.env.mongodb` to the original LAN address/port and recreate the MongoDB API publication. Health and favorite-set equality are checked over the original URL. Failure before switching leaves PostgreSQL on LAN; failure after stopping it triggers a PostgreSQL restart with health/data comparison. A nonzero result means the operator must inspect the printed outcome before resuming writes.

Android/Desktop Server URL does not change. A successful host request does not replace a physical-client test. Per this task's follow-up, full Android add -> Desktop Refresh -> Desktop delete -> Android Refresh testing is deferred: use a test film absent from the user's list, leave Server URL unchanged, remove only that test key and confirm all original favorites remain.

## Rollback

Preserved image: `holocron-postgres-api:rollback-fa542a8`. Preserved source: Git commit `fa542a8`. Preserved configuration: ignored `.env.postgres`. Preserved data: the original PostgreSQL named volume. The rollback manifest has no `build` instruction, so it cannot accidentally build MongoDB as PostgreSQL.

**MongoDB writes made after cutover are not present in the old PostgreSQL snapshot.** Before a later rollback, agree another write-free window and transfer/reconcile the latest MongoDB set through HTTP into PostgreSQL running temporarily on a separate loopback port. Verify equality before publishing PostgreSQL on LAN. Do not blindly roll back if that reverse transfer has not been performed and newer changes matter.

For a rollback where the retained PostgreSQL data has already been verified current:

```powershell
docker compose --env-file .env.mongodb -p holocron-mongodb stop api
docker compose --env-file .env.postgres -p holocronofbalancebackend -f compose.postgres.yaml up --detach --no-build
# Check /health and GET favorites at the original LAN URL before resuming writes.
```

The MongoDB volume remains intact as well. If the local rollback image was removed, rebuild the **old source**, not this branch:

```powershell
git worktree add --detach .gradle/postgres-baseline fa542a8
docker build -t holocron-postgres-api:rollback-fa542a8 .gradle/postgres-baseline
```

## Verification

```powershell
./gradlew.bat clean build --console=plain
./scripts/smoke.ps1
```

HTTP/config tests preserve the old contract. The MongoDB integration test uses a real MongoDB container, verifies unique index/seed, BSON Int64, values above Int.MAX_VALUE and Long.MAX_VALUE, 80 parallel PUTs, repeated DELETE, reopen persistence and unavailable/recovered database behavior with the same API client. It pauses/unpauses the test server to keep Docker's random host endpoint stable. The separate authenticated Compose smoke uses actual stop/start and full container recreation with the same named volume, verifies persisted `film/999`, duplicate PUT/DELETE and 503/recovery. Smoke data never enters the migration target; test volumes are retained, not pruned.

Execution record on 2026-12-31:

- `./gradlew.bat clean build --console=plain` passed: six configuration/HTTP tests and one real MongoDB integration test; zero failures and zero skipped. Runtime ZIP/JAR inspection confirmed no PostgreSQL JDBC, HikariCP, Flyway or SQL migration files.
- Staging image/Compose startup passed with authenticated MongoDB, a dedicated named volume, and API publication on loopback port 18081. PostgreSQL remained on its original LAN endpoint throughout checks.
- MongoDB HTTP smoke passed under PowerShell 7 and Windows PowerShell 5.1, including persisted `film/999` after full container recreation, duplicate mutations, actual database stop/start and 503/recovery.
- `python scripts/test-transfer.py` passed using synthetic loopback HTTP fixtures: nonempty-target guard, exact Long.MAX_VALUE and values above Int.MAX_VALUE, removal of target-only keys, deletion since a preliminary copy, and an empty final set. This optional operator-script check needs Python 3 and Windows PowerShell; Python is not an application/runtime dependency.
- Preliminary production transfer used only GET from PostgreSQL and PUT to the clean dedicated MongoDB target: **4 records copied and both sets equal**. MongoDB inspection confirmed four documents, a unique identity index and BSON `long` IDs. Smoke data is in separate retained volumes.
- Final write-free-window confirmation is still pending. **PostgreSQL still serves LAN; MongoDB remains on staging.** No final cutover or physical-client validation is claimed. Full multi-client testing is deferred per the follow-up instruction.

Secrets, local snapshots and LAN addresses stay in ignored runtime files. No production volume was removed. Source is prepared for review/push only on `experiment/mongodb-storage`; `main` remains the PostgreSQL baseline.

## Documentation and disclaimer

[Architecture](docs/architecture.md) · [Roadmap](docs/roadmap.md) · [Agent instructions](AGENTS.md) · [Historical skill preparation](docs/codex-skills.md).

Unofficial, non-commercial fan and educational project; not affiliated with or endorsed by Lucasfilm or Disney.
