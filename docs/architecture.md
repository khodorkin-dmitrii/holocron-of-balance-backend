# Planned MVP architecture

This document records the agreed direction for the first MVP, not implemented capabilities. The repository has no backend application or database schema yet. Delivery criteria are in the [roadmap](roadmap.md).

## Runtime and ownership

The plan is a separate Kotlin/JVM Ktor service, PostgreSQL, and a reproducible local Docker Compose stack runnable on Windows. The server must start and be testable independently of Android and Desktop. PostgreSQL migrations and persistent storage are required; an in-memory collection or container-local file is not the planned source of truth.

| Data | Owner in the MVP plan |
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

The planned logical favorite identity is `(profile_id, entity_type, entity_id)`, unique in PostgreSQL. The type corresponds to the six explicit client type strings; the ID is a positive signed 64-bit resource ID. Presence means favorite, absence means not favorite. Profile representation, table names, seed mechanism, SQL access library, and migration tool remain open. Normal startup and repeatable migration/seed execution must preserve the same demo profile and its data.

## Entity identity and client evidence

The local client was inspected at revision [`9348f7061a7ccf873852fb683cabf0cdab1674fb`](https://github.com/khodorkin-dmitrii/holocron-of-balance/tree/9348f7061a7ccf873852fb683cabf0cdab1674fb). Its existing, untracked `docs/backend-data-audit.md` was used as context without modification; it may not be available in the public client repository. The following source links are the durable evidence for API-relevant findings:

- [`EntityKey.kt`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/kotlin/com/yavin/holocronofbalance/core/entity/EntityKey.kt) defines `EntityKey(type: EntityType, id: Long)` and requires `id > 0`.
- [`EntityTypeEncoding.kt`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/kotlin/com/yavin/holocronofbalance/core/entity/EntityTypeEncoding.kt) explicitly encodes `person`, `planet`, `film`, `species`, `starship`, and `vehicle`. These are case-sensitive wire candidates, not enum ordinals or plural SWAPI collection names.
- [`SwapiEntityUrlParser.kt`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/kotlin/com/yavin/holocronofbalance/core/entity/SwapiEntityUrlParser.kt) converts supported resource URLs into keys, tolerates different hosts and an optional trailing slash, and rejects malformed/unsupported inputs. Backend favorites use the resulting pair rather than full URLs.
- [`FilmDetails.sq`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/sqldelight/com/yavin/holocronofbalance/database/FilmDetails.sq) stores `resource_id` separately from `episode_id`. A film key uses the resource ID, never the episode number.
- [`ReferenceCatalogCodec.kt`](https://github.com/khodorkin-dmitrii/holocron-of-balance/blob/9348f7061a7ccf873852fb683cabf0cdab1674fb/sharedLogic/src/commonMain/kotlin/com/yavin/holocronofbalance/core/catalog/ReferenceCatalogCodec.kt) already persists explicit `type` and numeric `id` fields in the bundled catalog format.

In the API plan, `film/1` is shorthand for `(type = "film", id = 1)`, and can be used as path segments. It is **not** the client's current `EntityKey.toString()`: the Kotlin data class has no override, so its generated form is `EntityKey(type=FILM, id=1)`. There is no existing `film/1` string codec to reuse. JSON/body representation still needs an explicit contract; never serialize the Kotlin debug string as identity.

A published `(type, id)` key must never be reassigned to another entity. Renaming an entity or changing a provider host must not change its favorites identity. The current catalog generator does not prove semantic identity across releases; the process/check for guarding published keys remains to be selected. Without a server catalog, referential validation against every known entity must not be assumed. Policy for well-formed but locally unknown IDs is still open.

### Audit reconciliation

The audit and inspected code agree on the API-relevant data boundary: a bundled names catalog, persisted Film/Person dossiers and relations, and no favorites or account implementation. The local source/schema search found no favorites table, repository, action, or profile infrastructure. Integration therefore introduces a new feature, not migration of existing bookmarks. No API-critical code discrepancy was found beyond clarifying the shorthand string above.

The audit's proposals are not all accepted behavior. It suggests client-side demo profile selection and possible refresh-on-open/manual refresh rules. This task instead fixes server-side profile selection and offline reading with online writes; refresh triggers and detailed reconciliation remain open. The client's AGENTS still describes a generated starter, although README and code show a working Film/Person slice. Its placeholder-only artwork direction also lags the actual GitHub Pages artwork integration. These client documentation differences are recorded here without changing client files or moving assets into this backend.

## Planned HTTP API

| Method and resource | Intended behavior |
| --- | --- |
| `GET /v1/me/favorites` | Read the demo profile's favorite `(type, id)` pairs |
| `PUT /v1/me/favorites/{type}/{id}` | Ensure that membership exists |
| `DELETE /v1/me/favorites/{type}/{id}` | Ensure that membership is absent |

PUT and DELETE set the desired state. Repeated PUT must not duplicate membership; repeated DELETE of an absent key must remain successful. Do not implement a toggle endpoint. Repetition preserves the intended state, but concurrent opposite operations still require documented behavior; these methods alone do not define cross-device ordering or resolve ambiguous network outcomes.

Exact response envelopes, JSON numeric representation, status codes, errors, list ordering/limits, and concurrency rules are not yet specified. Define and test them before implementing the routes and before client integration. Request validation must cover unsupported types, nonpositive IDs, malformed values, and overflow. Do not expose raw exceptions or credentials in responses.

## LAN access and configuration

Any client that can reach the unauthenticated demo API on the home LAN can modify the shared favorites set. The demo profile is not an access-control boundary. Authentication and profile ownership are required before public deployment; no login scheme is selected in this step.

Bind address/port, database credentials, connection details, and client base URLs are runtime settings, not checked-in developer values. Use environment variables or ignored local configuration with safe examples. The API must be deliberately reachable for LAN smoke testing; do not expose PostgreSQL to the LAN as a side effect. Exact ports, transport, published interfaces, and firewall instructions will be chosen and verified during implementation. Do not treat a client device's `localhost` as the server machine.

## Planned client integration

The server owns the confirmed favorites set. Android and Desktop will persist a last saved copy for offline reading. Writes require a reachable server; offline queues, optimistic offline writes, and background synchronization are outside this MVP plan. Existing catalog and dossier cache-on-read behavior remains independent.

Define refresh triggers, successful write acknowledgement, uncertain outcomes after a lost response, concurrent GET/write ordering, and user-visible errors in the client integration task. Failed refreshes must preserve the last saved copy. There are no current local favorites to import; do not derive favorites from cached or visited dossiers. If a separate local-only favorites feature appears first, revisit migration explicitly.

## Open implementation choices

- Compatible JDK, Kotlin, Gradle, Ktor, PostgreSQL, and image versions; Ktor engine and packaging details.
- SQL access and connection pooling, migration tool/execution lifecycle, profile ID representation and non-destructive seed.
- Exact HTTP payloads/status/errors, JSON ID precision/interoperability, ordering/limits, unknown-key policy, and concurrent mutation semantics.
- Health versus readiness checks, runtime variable names, local ports/transport, LAN exposure and Windows firewall instructions.
- Integration-test tooling and database isolation/cleanup strategy, including reproducible empty-database and restart checks.
- Client refresh/reconciliation and Android debug transport; future public authentication and Cloud Run deployment architecture.

Select these in focused implementation tasks. Do not install host infrastructure or add speculative abstractions merely to close the list in documentation.
