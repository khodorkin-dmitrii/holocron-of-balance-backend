# MVP architecture

MongoDB is the sole current backend storage implementation. The existing FavoritesStore and Android/Desktop HTTP contracts remain unchanged. A real Android -> Windows -> Android synchronization journey passed and preserved all four original favorites; see the [smoke record](mongodb-client-smoke.md). The same MongoDB volume now serves the original LAN port 8080 and both clients have successfully loaded it. Historical PostgreSQL source remains at Git commit `fa542a8`; its running stack, tagged images and active Compose/switch configuration have been removed, with the old data volume retained offline.

## Runtime and ownership

The implementation is a standalone Kotlin/JVM Ktor CIO service with the official MongoDB Kotlin Coroutine Driver. MongoDB is the source of truth in the current application; JDBC, HikariCP, Flyway and SQL resources are removed from its runtime. Compose runs MongoDB privately on its internal network with a dedicated named volume. The in-memory store exists only in HTTP tests. Application dependency versions are pinned in the [version catalog](../gradle/libs.versions.toml), container versions in [Compose](../compose.yaml) and the [Dockerfile](../Dockerfile). Runtime configuration is documented below; the [README](../README.md) contains the quick start.

| Data | Owner in the MVP |
| --- | --- |
| Demo profile and favorite membership | Backend / MongoDB |
| Entity names and local search reference data | Existing bundled client reference catalog and SQLDelight import |
| Dossiers and relationships | Existing SWAPI sources and client SQLDelight cache-on-read |
| Artwork and its addressing | Existing client integration and asset sources |
| Last saved favorites copy | Client persistence, introduced during integration |
| Navigation, UI state, device settings | Client |

No server catalog, dossier proxy, relationship graph, or image service is required for favorites. Keeping existing image sources does not constitute a licensing review or a promise of offline artwork availability.

## Profile and persistence

One persistent demo profile is shared by Android and Desktop. For every `/v1/me/favorites` call the server determines this profile; the client does not choose an owner through a profile parameter. `/me` is a future-compatible resource boundary, not evidence that login exists.

The logical favorite identity remains `(profile, type, id)`. MongoDB stores one document per favorite with `profileId` and `entityType` strings and `entityId` as BSON Int64. MongoDB also assigns `_id`. The public demo profile ID is still `00000000-0000-0000-0000-000000000001`; it is stored as `profiles._id` and selected by the server for every call.

Before opening HTTP, the application upserts the demo profile and awaits creation of a unique ascending `(profileId, entityType, entityId)` index with simple collation. Initialization is non-destructive and can be repeated. A failure prevents HTTP startup rather than serving without uniqueness. Favorites are formally validated by the application; no server catalog or per-document foreign-key mechanism is introduced.

`MongoFavoritesStore` implements the existing suspending boundary with the official coroutine driver. PUT is an atomic equality-key upsert with `$setOnInsert`; a duplicate-key race is accepted only if the exact key already exists. DELETE uses the same profile/type/Long filter and succeeds on a missing key. Reads use a profile filter, simple collation and type/numeric-ID sorting. The explicit Document codec writes Kotlin Long as BSON Int64, including values above Int.MAX_VALUE and Long.MAX_VALUE; integration tests inspect the actual BSON type.

The application owns and closes MongoClient. Server selection/connect/read waits are bounded. MongoException is translated into a storage-boundary exception with no driver diagnostics; HTTP keeps its existing controlled 503 response. Cancellation is not swallowed. `/health` performs a live ping after startup initialization. The same running client must recover when the database becomes available again. No scheduler, new DI framework or universal platform abstraction is introduced.

## Entity identity and client evidence

The local client was inspected at revision [`9348f7061a7ccf873852fb683cabf0cdab1674fb`](https://github.com/khodorkin-dmitrii/holocron-of-balance/tree/9348f7061a7ccf873852fb683cabf0cdab1674fb). Its existing, untracked `docs/backend-data-audit.md` was used as context without modification; it may not be available in the public client repository. The following source links are the durable evidence for API-relevant findings:

- [`EntityKey.kt`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/kotlin/com/yavin/holocronofbalance/core/entity/EntityKey.kt) defines `EntityKey(type: EntityType, id: Long)` and requires `id > 0`.
- [`EntityTypeEncoding.kt`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/kotlin/com/yavin/holocronofbalance/core/entity/EntityTypeEncoding.kt) explicitly encodes `person`, `planet`, `film`, `species`, `starship`, and `vehicle`. These are case-sensitive wire candidates, not enum ordinals or plural SWAPI collection names.
- [`SwapiEntityUrlParser.kt`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/kotlin/com/yavin/holocronofbalance/core/entity/SwapiEntityUrlParser.kt) converts supported resource URLs into keys, tolerates different hosts and an optional trailing slash, and rejects malformed/unsupported inputs. Backend favorites use the resulting pair rather than full URLs.
- [`FilmDetails.sq`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/sqldelight/com/yavin/holocronofbalance/database/FilmDetails.sq) stores `resource_id` separately from `episode_id`. A film key uses the resource ID, never the episode number.
- [`ReferenceCatalogCodec.kt`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/kotlin/com/yavin/holocronofbalance/core/catalog/ReferenceCatalogCodec.kt) already persists explicit `type` and numeric `id` fields in the bundled catalog format.

In the API, `film/1` is shorthand for `(type = "film", id = 1)` and is used as path segments. It is **not** the client's current `EntityKey.toString()`: the Kotlin data class has no override, so its generated form is `EntityKey(type=FILM, id=1)`. There is no existing `film/1` string codec to reuse. JSON explicitly uses `{"type":"film","id":1}`; the Kotlin debug string is never wire identity.

A published `(type, id)` key must never be reassigned to another entity. Renaming an entity or changing a provider host must not change its favorites identity. The current catalog generator does not prove semantic identity across releases; the process/check for guarding published keys remains to be selected. This server accepts all formally valid supported keys, including unknown `film/999`, without consulting a catalog.

### Audit reconciliation

At the historical audited revision, the client had a bundled names catalog, persisted Film/Person dossiers and relations, but no favorites/account implementation. That audit describes the PostgreSQL MVP baseline, not the current client checkout: FavoritesApi and client favorites are now implemented. For this migration the current FavoritesApi source was also read and its explicit type/Long and HTTP status contract remains unchanged. No client files are modified.

The audit's proposals are not all accepted behavior. It suggests client-side demo profile selection and possible refresh-on-open/manual refresh rules. This task instead fixes server-side profile selection and offline reading with online writes; refresh triggers and detailed reconciliation remain open. The client's AGENTS still describes a generated starter, although README and code show a working Film/Person slice. Its placeholder-only artwork direction also lags the actual GitHub Pages artwork integration. These client documentation differences are recorded here without changing client files or moving assets into this backend.

## HTTP API

| Method and resource | Behavior |
| --- | --- |
| `GET /health` | `200` after profile/index initialization and a live MongoDB ping; `503` during DB failure |
| `GET /v1/me/favorites` | `200` array of explicit `(type, id)` objects; empty `[]`, sorted by type then numeric ID |
| `PUT /v1/me/favorites/{type}/{id}` | `204`, ensure membership exists |
| `DELETE /v1/me/favorites/{type}/{id}` | `204`, ensure membership is absent |

PUT and DELETE set the desired state. Repeated PUT must not duplicate membership; repeated DELETE of an absent key must remain successful. Do not implement a toggle endpoint. Repetition preserves the intended state, but concurrent opposite operations still require documented behavior; these methods alone do not define cross-device ordering or resolve ambiguous network outcomes.

Only lowercase `film` and `person` and positive signed 64-bit IDs are accepted. The path ID must contain decimal digits (leading zeroes normalize); unsupported types, nonpositive/nonnumeric IDs and overflow produce controlled `400` JSON `{"error":"..."}`. Missing path segments do not match a route (`404`). IDs are JSON numbers, not strings; consumers must preserve 64-bit precision. Database failures return a generic `503` JSON error; unexpected exceptions return generic `500`. MongoDB driver logging is suppressed to avoid connection diagnostics revealing secrets. No request-body/profile parameter is required or used.

The current GET returns the full small demo set without pagination. Individual writes are acknowledged before HTTP success. Concurrent opposite operations follow MongoDB single-document atomic write ordering; there is no cross-device version, last-client-timestamp ordering, or delivery guarantee after a lost HTTP response. These client reconciliation choices remain deferred.

## LAN access and configuration

Any client that can reach the unauthenticated demo API on the home LAN can modify the shared favorites set. The demo profile is not an access-control boundary. Authentication and profile ownership are required before public deployment; no login scheme is selected in this step.

The API still listens on `0.0.0.0` with environment `PORT` (default 8080). Compose publishes only its configured host address/port; MongoDB has no host port and uses a project-scoped `mongodb_data` volume. Credentials and LAN addresses remain in ignored runtime files. MongoDB username/password are supplied separately from the URI. Compose waits for MongoDB liveness, then the application authenticates and creates the profile/index before HTTP startup. This trusted-LAN demo still has no API authentication.

## Runtime operations

### Environment and host JVM execution

The ignored `.env` is the current Compose configuration. Start from [.env.example](../.env.example) only when creating a new file; do not overwrite existing settings or secrets. Set `MONGO_PASSWORD` before initializing an empty MongoDB volume.

| Variable | Meaning |
| --- | --- |
| `PORT` | API listener inside the container, default 8080 |
| `API_BIND_ADDRESS` | Host publication address, default 127.0.0.1 |
| `API_PUBLISHED_PORT` | Host publication port, default 8080 |
| `MONGO_DATABASE` | Application database, default `holocron` in Compose |
| `MONGO_USER` / `MONGO_PASSWORD` | Private MongoDB credentials initialized in `admin` on an empty volume |
| `MONGO_URI` | Compose sets `mongodb://mongo:27017`; set separately for a host JVM run |

MongoDB credentials are supplied separately from the URI. Changing initialization environment variables does not alter users in an existing volume. The JVM does not automatically read `.env`: for `./gradlew.bat run`, supply the MongoDB variables in process environment and use a reachable database. The provided Compose database remains private to its network. API authentication is independent of database credentials and is not implemented for this shared demo.

### Shutdown and data preservation

The stable Compose project name is `holocron-mongodb`. Normal shutdown and restart retain its named `mongodb_data` volume:

```powershell
docker compose down
docker compose up --detach
```

Do not add `--volumes` when restarting or troubleshooting. The API image runs as a non-root user. Initialization waits for MongoDB liveness, authenticates and awaits profile/index setup before opening HTTP.

### LAN and firewall diagnostics

When `API_BIND_ADDRESS` is a Windows LAN IPv4, use `http://<Windows-IPv4>:8080` for both Windows checks and client Server URL. A request from Windows to its own LAN IP does not prove physical-device access. On a phone, loopback refers to the phone. Check the active adapter's IPv4 with `ipconfig`; guest Wi-Fi/client isolation can also prevent reaching the Windows host.

The recorded physical-client check needed no firewall or network-category change. If a different trusted home network blocks TCP 8080, inspect its profile with `Get-NetConnectionProfile`. An administrator can explicitly authorize a Private-profile inbound rule scoped to LocalSubnet. A Private rule will not apply while the interface is Public. Do not widen access or configure router port forwarding for the unauthenticated demo as a troubleshooting shortcut.

### Inspecting MongoDB in Docker Desktop

Docker Desktop shows the `holocron-mongodb` project with `api` and `mongo`. Open the MongoDB container's Shell/Exec tab, run `mongosh`, and authenticate without printing credentials:

```javascript
db.getSiblingDB('admin').auth(process.env.MONGO_INITDB_ROOT_USERNAME, process.env.MONGO_INITDB_ROOT_PASSWORD)
db.getSiblingDB('holocron').favorites.countDocuments({})
```

Replace `holocron` with the configured database name if it differs. PostgreSQL/psql is no longer part of the running stack.

### Optional transfer-helper verification

The provider-independent HTTP utility has an isolated synthetic fixture check:

```powershell
python scripts/test-transfer.py
```

It requires Python 3 and Windows PowerShell, neither of which is an additional application runtime dependency. It checks exact Long limits, target-only deletions, changes since an initial copy and an empty source. The main application database is not used by these fixtures.

## Deployment lifecycle and historical migration

Compose has a stable default project name, `holocron-mongodb`, so ordinary `docker compose up` reads the current ignored `.env` and reuses the existing `mongodb_data` volume. Only the API port is published. Tests override the project name explicitly to isolate data. The actual host IPv4 and MongoDB credentials remain local configuration; no host-specific addresses are committed.

The earlier experiment copied four favorites through the same HTTP GET/PUT contract into an independent clean MongoDB target. The user later made further SQL migration optional and requested direct physical-client testing and complete promotion after success. No new SQL-to-Mongo transfer was necessary for promotion: the tested MongoDB volume itself moved from the test LAN port to the primary port 8080. Its before/after identity sets were compared and matched.

After both clients reloaded the primary URL, the old PostgreSQL containers, network and tagged images were removed. The obsolete PostgreSQL manifest and one-time switch script were removed from the working source. Git retains the historical implementation and the original SQL named volume remains an offline backup, not a second runtime. Returning to that implementation would require an explicit recovery operation, rebuilding historical source and transferring any newer MongoDB writes; the old snapshot is not synchronized automatically. The ignored `.env.postgres` is a historical credential/configuration backup, not the current application configuration; it must not replace the active MongoDB `.env`. Before any recovery, identify the actual retained PostgreSQL volume and compare the restored set with the current MongoDB set. Reusing the old snapshot alone would omit changes made after promotion. Existing local secrets were preserved when `.env` was switched to MongoDB, and no application volume was deleted.

The remaining HTTP transfer helper is provider-independent and is tested with synthetic HTTP fixtures including Long.MAX_VALUE and source-side deletions. It does not introduce another storage provider into the application.

## Client compatibility and physical verification

The current client FavoritesApi was read without modification: GET decodes explicit type/id (Long), and PUT/DELETE require 204 at the same routes. Those contracts remain unchanged. The installed physical Android client and running Windows client passed add -> Desktop Refresh -> Desktop delete -> Android Refresh against MongoDB. Only absent test key film/3 was created and removed, and both original four-record sets were verified unchanged. After promotion both clients were saved back to the original primary Server URL and reloaded Favorites. Existing catalog/dossier cache-on-read remains independent.

Storage selection does not change client refresh, offline-write or reconciliation policy. A lost response can leave a write outcome uncertain, including during database recovery; no new cross-device ordering guarantee is implied. User favorites are imported only from the old HTTP API, never inferred from cached or visited dossiers.

## Verification strategy and remaining choices

- Six configuration/HTTP tests preserve the contract without a real DB.
- One real MongoDB integration test verifies stable profile/index, unique-key enforcement, BSON Int64, Long range, numeric order, 80 parallel PUTs, repeated DELETE, client reopening and outage/recovery. It pauses/unpauses the server to retain Testcontainers' ephemeral host endpoint while the same application client remains alive.
- The authenticated Compose HTTP smoke runs independently of migration data, recreates containers against the same named MongoDB volume, checks persisted `film/999`, repeated mutations, actual database stop/start and HTTP 503/recovery. It retains its volume and stops only its own stack.
- The physical-client smoke is recorded separately from server tests. It validates minimal real synchronization, not the entire offline/conflict/lifecycle regression matrix. Promotion reused the same MongoDB volume and compared its before/after favorite sets.
- Published catalog key semantics across releases and future public authentication/deployment remain separate decisions.
