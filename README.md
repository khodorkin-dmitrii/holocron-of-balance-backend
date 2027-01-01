# Holocron of Balance Backend

Standalone MongoDB-backed favorites API for Holocron of Balance. Android and Windows Desktop share the same HTTP contract and server-selected demo profile. Catalogs, dossiers, artwork and client source code remain outside this backend.

The demo profile ID is `00000000-0000-0000-0000-000000000001`. Clients send no profile ID, password or token. Anyone who can reach this trusted-LAN demo API can modify its shared favorites. Public deployment requires a separate authentication decision.

## Current status

MongoDB is the sole application storage and Compose implementation. The Android -> Windows Refresh -> Windows delete -> Android Refresh journey passed on a physical Android device and the running Windows client. The test favorite was removed and all four original favorites were preserved. See the [client smoke record](docs/mongodb-client-smoke.md).

The existing MongoDB volume now serves the original LAN API port 8080. Both clients are configured to that endpoint and have loaded Favorites. PostgreSQL containers, network and tagged images were removed; the old PostgreSQL named volume remains only as an offline data backup. Historical PostgreSQL source is preserved in Git at `fa542a8`.

## Stack and storage

Pinned versions: Kotlin 2.4.10, JDK 21, Gradle Wrapper 9.1.0, Ktor CIO 3.5.1, Coroutines/serialization 1.11.0, official MongoDB Kotlin Coroutine Driver 5.6.4 (BOM), MongoDB server `8.0.17`, Testcontainers 1.21.4. See [the version catalog](gradle/libs.versions.toml).

References: [official driver setup/BOM](https://www.mongodb.com/docs/drivers/kotlin/coroutine/current/getting-started/), [compatibility tables](https://www.mongodb.com/docs/drivers/compatibility/), [unique indexes](https://www.mongodb.com/docs/manual/core/index-unique/), [concurrent upserts](https://www.mongodb.com/docs/manual/reference/command/update/), [official image](https://hub.docker.com/_/mongo), [Testcontainers](https://java.testcontainers.org/modules/databases/mongodb/).

Each favorite document contains string `profileId`, string `entityType`, **BSON Int64** `entityId`, and MongoDB's generated `_id`. Startup upserts the permanent demo profile and creates the compound unique index before HTTP opens. PUT uses an atomic upsert; a duplicate-key race is accepted only after the exact key is found. DELETE is idempotent. Reads filter by profile and sort by type and numeric ID with simple collation.

The application uses the official coroutine driver behind `FavoritesStore`; cancellation is preserved. No JDBC, HikariCP, Flyway, SQL migrations or PostgreSQL runtime settings are used. Driver diagnostics and connection secrets are not returned by HTTP or logged.

## Windows startup

Prerequisites: Docker Desktop Linux Engine with Compose. JDK 21 is needed only for host Gradle builds/tests.

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
# Set MONGO_PASSWORD before initializing a fresh MongoDB volume.
docker compose config --quiet
docker compose up --build --detach
curl.exe --noproxy '*' --fail-with-body --retry 20 --retry-connrefused --retry-delay 1 http://127.0.0.1:8080/health
```

Compose has a stable default project name, `holocron-mongodb`, so these commands reuse the existing project and its `mongodb_data` volume. Tests override the project name explicitly to stay isolated. The API image runs as a non-root user. Only the API port is published; MongoDB is private to the Compose network. Startup waits for MongoDB liveness, then authenticates and initializes the profile/index before serving HTTP.

| Variable | Meaning |
| --- | --- |
| `PORT` | Internal API listener port, default 8080 |
| `API_BIND_ADDRESS` | Host publication address, default 127.0.0.1 |
| `API_PUBLISHED_PORT` | Host publication port, default 8080 |
| `MONGO_DATABASE` | Application database, default `holocron` in Compose |
| `MONGO_USER` / `MONGO_PASSWORD` | Private MongoDB credentials initialized in `admin` on an empty volume |
| `MONGO_URI` | Compose sets `mongodb://mongo:27017`; set separately for a host JVM run |

For the current LAN setup `.env` contains the host's actual LAN IPv4, so use that address instead of loopback. Credentials are supplied separately from the URI. Changing initialization credentials does not alter users in an existing volume. The JVM does not automatically read `.env`; `./gradlew.bat run` requires the MongoDB variables in process environment.

Normal shutdown/restart retains data:

```powershell
docker compose down
docker compose up --detach
```

Do not add `--volumes` when restarting. The old `.env.postgres` is an ignored historical backup, not the current application configuration. Existing local secrets were preserved when `.env` was switched to MongoDB.

## HTTP contract

| Request | Response |
| --- | --- |
| `GET /health` | `200 {"status":"ready"}` after initialization and a live DB ping; `503` when unavailable |
| `GET /v1/me/favorites` | `200` JSON array, empty `[]`, sorted by type then numeric ID |
| `PUT /v1/me/favorites/{type}/{id}` | `204`, including an existing key |
| `DELETE /v1/me/favorites/{type}/{id}` | `204`, including a missing key |

Only lowercase `film` and `person` and positive signed Long IDs (`1..9223372036854775807`) are accepted. Path IDs contain decimal digits; leading zeroes normalize. Unknown formal keys such as `film/999` remain valid. JSON has explicit `type` and numeric `id`, e.g. `[{"type":"film","id":2}]`; clients must preserve 64-bit precision.

Invalid inputs return the existing `400 {"error":"..."}` validation messages. Missing route segments return `404`. Database failures return `503 {"error":"Database is temporarily unavailable."}`; unexpected failures return generic `500`. No client refresh/offline-write policy or outcome guarantee after a lost response is introduced by storage selection.

Manual smoke for a deliberately selected test key (do not remove an existing user favorite):

```powershell
$baseUrl = 'http://<Windows-IPv4>:8080'
curl.exe --noproxy '*' --fail-with-body "$baseUrl/health"
curl.exe --noproxy '*' --fail-with-body "$baseUrl/v1/me/favorites"
curl.exe --noproxy '*' --fail-with-body -i -X PUT "$baseUrl/v1/me/favorites/film/999"
curl.exe --noproxy '*' --fail-with-body -i -X PUT "$baseUrl/v1/me/favorites/film/999"
curl.exe --noproxy '*' --fail-with-body "$baseUrl/v1/me/favorites"
curl.exe --noproxy '*' --fail-with-body -i -X DELETE "$baseUrl/v1/me/favorites/film/999"
curl.exe --noproxy '*' --fail-with-body -i -X DELETE "$baseUrl/v1/me/favorites/film/999"
```

## Home LAN and Docker Desktop

Set `API_BIND_ADDRESS` in ignored `.env` to the Windows adapter's current home-LAN IPv4. Both clients use `http://<Windows-IPv4>:8080`. Android's `127.0.0.1` refers to the phone, not the Windows host. The current physical-client smoke passed without a firewall or network-category change.

Docker Desktop shows a single `holocron-mongodb` application with `api` and `mongo`. For data inspection use the API GET route, or the MongoDB container's Shell/Exec tab; PostgreSQL/psql is no longer part of the running stack. Inspect database metadata without printing credentials:

```javascript
// In mongosh inside the MongoDB container:
db.getSiblingDB('admin').auth(process.env.MONGO_INITDB_ROOT_USERNAME, process.env.MONGO_INITDB_ROOT_PASSWORD)
db.getSiblingDB('holocron').favorites.countDocuments({})
```

If another trusted home network blocks TCP 8080, a Private-profile inbound rule scoped to LocalSubnet can be explicitly authorized by an administrator. A Private rule does not apply to a Public network category. No firewall rule was added by this task; do not expose the unauthenticated demo through router port forwarding.

## Verification

```powershell
./gradlew.bat build --console=plain
./scripts/smoke.ps1
# Optional Windows operator-script checks (Python is not an application dependency):
python scripts/test-transfer.py
```

Six config/HTTP tests and one real MongoDB Testcontainers test cover validation/status/JSON, unique index/seed, BSON Int64, large IDs, 80 parallel PUTs, repeated DELETE, client reopening and database outage/recovery. The test pauses/unpauses MongoDB while retaining the same client/endpoint. The authenticated Compose smoke separately performs real database stop/start and full container recreation against the same named volume. It verifies persisted `film/999`, duplicate mutations and HTTP 503/recovery; its data and retained volume are isolated from the main application.

The optional HTTP transfer utility remains provider-independent. Its fixture test covers exact Long limits, target-only deletions, changes since an initial copy and an empty source. It is not a second database implementation.

## Historical data and recovery

The obsolete PostgreSQL Compose manifest and one-time switch script have been removed. Old PostgreSQL code remains in Git at `fa542a8`, and its named data volume is retained offline. Recovery to PostgreSQL would be a separate operation requiring the historical source/image to be rebuilt and, if newer MongoDB writes exist, an explicitly verified reverse HTTP transfer. The old snapshot is not automatically synchronized. No application volume was deleted during promotion.

## Documentation and disclaimer

[Architecture](docs/architecture.md) · [Roadmap](docs/roadmap.md) · [Client smoke](docs/mongodb-client-smoke.md) · [Agent instructions](AGENTS.md).

Unofficial, non-commercial fan and educational project; not affiliated with or endorsed by Lucasfilm or Disney.
