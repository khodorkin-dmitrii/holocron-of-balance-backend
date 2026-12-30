# MVP architecture

The repository contains the first favorites API implementation. On 2026-12-30 the full Windows build passed with six configuration/HTTP tests and one real PostgreSQL integration test, with no failures or skips. Docker image/Compose startup, volume persistence through container recreation, DB outage/recovery and Windows HTTP to the configured LAN IPv4 also passed. The user separately confirmed both endpoints from a phone browser on the same home LAN over HTTP. Delivery criteria are in the [roadmap](roadmap.md).

## Runtime and ownership

The implementation is a standalone Kotlin/JVM Ktor CIO service with PostgreSQL, HikariCP, JDBC and Flyway. Docker Compose defines a Windows local stack independent of either client. PostgreSQL is the source of truth; the in-memory store exists only in HTTP tests. Versions and configuration are documented in [README](../README.md).

| Data | Owner in the MVP |
| --- | --- |
| Demo profile and favorite membership | Backend / PostgreSQL |
| Entity names and local search reference data | Existing bundled client reference catalog and SQLDelight import |
| Dossiers and relationships | Existing SWAPI sources and client SQLDelight cache-on-read |
| Artwork and its addressing | Existing client integration and asset sources |
| Last saved favorites copy | Client persistence, introduced during integration |
| Navigation, UI state, device settings | Client |

No server catalog, dossier proxy, relationship graph, or image service is required for favorites. Keeping existing image sources does not constitute a licensing review or a promise of offline artwork availability.

## Profile and persistence

One persistent demo profile is shared by Android and Desktop. For every `/v1/me/favorites` call the server determines this profile; the client does not choose an owner through a profile parameter. `/me` is a future-compatible resource boundary, not evidence that login exists.

The favorite identity is `(profile_id, entity_type, entity_id)`. Migration `V1__demo_profile_and_favorites.sql` creates `profiles(id UUID PRIMARY KEY)` and `favorites` with that composite primary key, a profile FK, a type check allowing only `film`/`person`, and `entity_id BIGINT CHECK (entity_id > 0)`. Both supported strings match the explicit client encoding; the other four types are deferred. Presence means favorite, absence means not favorite.

The migration inserts the fixed public demo UUID `00000000-0000-0000-0000-000000000001` with `ON CONFLICT DO NOTHING`. Flyway's version history prevents rerunning the applied migration; startup calls `migrate()` without cleaning or resetting data. HTTP opens only after migrations succeed. The passing real-DB test checks stable seed and favorites through repeated migrations and pool/application recreation. The passing Compose smoke confirms `film/999` survives full container recreation with the same named volume.

`JdbcFavoritesStore` uses prepared statements and `Dispatchers.IO` (injectable for tests), five pooled connections and bounded acquisition/connect/socket/statement/lock waits. PUT uses `INSERT ... ON CONFLICT DO NOTHING`, so duplicate concurrent additions rely on the database's atomic unique constraint. DELETE succeeds regardless of row count. List reads use C-collation type ordering and numeric BIGINT ordering. Database resources use scoped `use` blocks; the application owns pool lifetime. No global coroutine scope or DI framework is needed for this object graph.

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

The audit and inspected code agree on the API-relevant data boundary: a bundled names catalog, persisted Film/Person dossiers and relations, and no favorites or account implementation. The local source/schema search found no favorites table, repository, action, or profile infrastructure. Integration therefore introduces a new feature, not migration of existing bookmarks. No API-critical code discrepancy was found beyond clarifying the shorthand string above.

The audit's proposals are not all accepted behavior. It suggests client-side demo profile selection and possible refresh-on-open/manual refresh rules. This task instead fixes server-side profile selection and offline reading with online writes; refresh triggers and detailed reconciliation remain open. The client's AGENTS still describes a generated starter, although README and code show a working Film/Person slice. Its placeholder-only artwork direction also lags the actual GitHub Pages artwork integration. These client documentation differences are recorded here without changing client files or moving assets into this backend.

## HTTP API

| Method and resource | Behavior |
| --- | --- |
| `GET /health` | `200` after migrations and a live DB query; `503` during DB failure |
| `GET /v1/me/favorites` | `200` array of explicit `(type, id)` objects; empty `[]`, sorted by type then numeric ID |
| `PUT /v1/me/favorites/{type}/{id}` | `204`, ensure membership exists |
| `DELETE /v1/me/favorites/{type}/{id}` | `204`, ensure membership is absent |

PUT and DELETE set the desired state. Repeated PUT must not duplicate membership; repeated DELETE of an absent key must remain successful. Do not implement a toggle endpoint. Repetition preserves the intended state, but concurrent opposite operations still require documented behavior; these methods alone do not define cross-device ordering or resolve ambiguous network outcomes.

Only lowercase `film` and `person` and positive signed 64-bit IDs are accepted. The path ID must contain decimal digits (leading zeroes normalize); unsupported types, nonpositive/nonnumeric IDs and overflow produce controlled `400` JSON `{"error":"..."}`. Missing path segments do not match a route (`404`). IDs are JSON numbers, not strings; consumers must preserve 64-bit precision. Database failures return a generic `503` JSON error; unexpected exceptions return generic `500`. SQL/pool/migration logging is suppressed to avoid connection diagnostics revealing secrets. No request-body/profile parameter is required or used.

The current GET returns the full small demo set without pagination. Individual statements commit before acknowledging success. Concurrent opposite operations follow PostgreSQL statement/lock serialization; there is no cross-device version, last-client-timestamp ordering, or delivery guarantee after a lost HTTP response. These client reconciliation choices remain deferred.

## LAN access and configuration

Any client that can reach the unauthenticated demo API on the home LAN can modify the shared favorites set. The demo profile is not an access-control boundary. Authentication and profile ownership are required before public deployment; no login scheme is selected in this step.

The API listens on `0.0.0.0` with environment `PORT` (default 8080). Compose publishes `${API_BIND_ADDRESS:-127.0.0.1}:${API_PUBLISHED_PORT:-8080}` to the API port. For trusted LAN use, set the publication address to the active Windows adapter's IPv4 in ignored `.env`. PostgreSQL has no published port; it uses a project-scoped named volume. Compose waits for its health check; Flyway then runs within the API before the listener starts. Bind/credentials remain runtime settings with safe examples. Plain HTTP is limited to the trusted LAN demo. Exact commands, optional Private/LocalSubnet TCP 8080 firewall rule, and phone URLs are in README. Windows HTTP to its LAN IP passed, and the user separately confirmed both endpoints from a phone on the home LAN. Firewall and network profile were not modified. A device's `localhost` is not the server machine.

## Planned client integration

The server owns the confirmed favorites set. Android and Desktop will persist a last saved copy for offline reading. Writes require a reachable server; offline queues, optimistic offline writes, and background synchronization are outside this MVP plan. Existing catalog and dossier cache-on-read behavior remains independent.

Define refresh triggers, successful write acknowledgement, uncertain outcomes after a lost response, concurrent GET/write ordering, and user-visible errors in the client integration task. Failed refreshes must preserve the last saved copy. There are no current local favorites to import; do not derive favorites from cached or visited dossiers. If a separate local-only favorites feature appears first, revisit migration explicitly.

## Verification strategy and remaining choices

- `test` runs configuration/HTTP checks using the Ktor test host; it does not prove a host TCP connection or PostgreSQL semantics.
- `integrationTest` runs real PostgreSQL in an isolated Testcontainers container. It checks repeat migration, seed, constraints, concurrent duplicate PUT, Long range, both types, reopening the application/pool and controlled DB outage. It fails when Docker is missing, and is part of `check`/`build`.
- `scripts/smoke.ps1` uses a unique Compose project/volume and loopback port 18080, tests actual HTTP, recreates the stack without deleting the volume, verifies `film/999` survived, removes it idempotently, then checks DB outage/recovery. It stops its own stack and retains the named test volume; it does not touch the main demo list.
- Real PostgreSQL, Docker image/Compose runtime, volume persistence and host HTTP checks passed on Windows. The user separately confirmed both endpoints from a phone browser on the home LAN. Tests do not represent an upgrade from a previous schema: this is the first migration.
- Guarding published catalog key semantics across client releases remains open.
- Client refresh/reconciliation and Android debug transport; future public authentication and Cloud Run deployment architecture.

Select these in focused implementation tasks. Do not install host infrastructure or add speculative abstractions merely to close the list in documentation.
