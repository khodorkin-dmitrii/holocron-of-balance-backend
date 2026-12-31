# MVP architecture

This experiment replaces PostgreSQL storage with MongoDB behind the existing FavoritesStore contract. The original PostgreSQL implementation remains at Git commit `fa542a8` on `main`, with a separately tagged rollback image and retained volume. MongoDB compilation, seven tests (including a real MongoDB integration test), authenticated Compose startup and HTTP volume-recreation/outage smoke have passed. Four demo favorites have been copied through HTTP to a separate staging endpoint and compared as a set. Final LAN cutover requires an explicitly confirmed write-free window; see README for the actual execution record.

## Runtime and ownership

The implementation is a standalone Kotlin/JVM Ktor CIO service with the official MongoDB Kotlin Coroutine Driver. MongoDB is the source of truth in this branch; JDBC, HikariCP, Flyway and SQL resources are removed from its runtime. Compose runs MongoDB privately on its internal network with a dedicated named volume. The in-memory store exists only in HTTP tests. Versions and configuration are documented in [README](../README.md).

| Data | Owner in the MVP |
| --- | --- |
| Demo profile and favorite membership | Backend / MongoDB in this experiment |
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

The current GET returns the full small demo set without pagination. Individual statements commit before acknowledging success. Concurrent opposite operations follow MongoDB single-document atomic write ordering; there is no cross-device version, last-client-timestamp ordering, or delivery guarantee after a lost HTTP response. These client reconciliation choices remain deferred.

## LAN access and configuration

Any client that can reach the unauthenticated demo API on the home LAN can modify the shared favorites set. The demo profile is not an access-control boundary. Authentication and profile ownership are required before public deployment; no login scheme is selected in this step.

The API still listens on `0.0.0.0` with environment `PORT` (default 8080). Compose publishes only its configured host address/port; MongoDB has no host port and uses a project-scoped `mongodb_data` volume. Credentials and LAN addresses remain in ignored runtime files. MongoDB username/password are supplied separately from the URI. Compose waits for MongoDB liveness, then the application authenticates and creates the profile/index before HTTP startup. This trusted-LAN demo still has no API authentication.

## Transfer, cutover and rollback

The baseline PostgreSQL project/image/volume remain intact while `holocron-mongodb` runs on a separate loopback port. Migration and smoke use separate Compose projects/volumes. `transfer-favorites.ps1` reads the complete source through GET, upserts pairs through PUT, optionally removes target-only pairs through DELETE, and compares source/target sets. The target must be empty for the preliminary copy. Counts are printed; favorites snapshots and credentials are not logged or committed.

`switch-to-mongodb.ps1` refuses to run without confirmation of a write-free client window. It reconciles against a fresh PostgreSQL list, saves an ignored final snapshot and rechecks both sets immediately before stopping PostgreSQL. It retains the old volume, publishes MongoDB on the original LAN endpoint, and verifies health and exact set equality. Failure before stopping leaves PostgreSQL serving; failure after stopping restores the retained PostgreSQL image/configuration and checks its data. The only publication settings changed are in ignored `.env.mongodb`.

The rollback Compose manifest never builds the experiment as PostgreSQL; it references the preserved baseline image and original project-scoped volume. The PostgreSQL source is still available in Git. A later rollback after new MongoDB writes requires a **separate reverse HTTP transfer/reconciliation under another write pause**; the retained PostgreSQL snapshot is not automatically synchronized. Both databases' volumes must be preserved. Exact preparation, switching and rollback commands are in README.

## Client compatibility and deferred end-to-end checks

The current client FavoritesApi was read without modification: GET decodes explicit type/id (Long), and PUT/DELETE require 204 at the same routes. This branch preserves those contracts and the existing Server URL. The user reports Android/Desktop integration already works with PostgreSQL. Full Android add -> Desktop Refresh -> Desktop delete -> Android Refresh on MongoDB is deferred by the follow-up instruction; it must preserve the original user favorites and remove only a deliberately chosen test film. Existing catalog/dossier cache-on-read remains independent.

This storage migration does not change client refresh, offline-write or reconciliation policy. A lost response can leave a write outcome uncertain, including during database recovery; no new cross-device ordering guarantee is implied. User favorites are imported only from the old HTTP API, never inferred from cached or visited dossiers.

## Verification strategy and remaining choices

- Six configuration/HTTP tests preserve the contract without a real DB.
- One real MongoDB integration test verifies stable profile/index, unique-key enforcement, BSON Int64, Long range, numeric order, 80 parallel PUTs, repeated DELETE, client reopening and outage/recovery. It pauses/unpauses the server to retain Testcontainers' ephemeral host endpoint while the same application client remains alive.
- The authenticated Compose HTTP smoke runs independently of migration data, recreates containers against the same named MongoDB volume, checks persisted `film/999`, repeated mutations, actual database stop/start and HTTP 503/recovery. It retains its volume and stops only its own stack.
- The primary transfer/cutover is accepted only after final source/target set comparison during the agreed pause. Full physical-client testing is explicitly deferred; source compatibility and server HTTP checks do not substitute for it.
- Published catalog key semantics across releases and future public authentication/deployment remain separate decisions.
