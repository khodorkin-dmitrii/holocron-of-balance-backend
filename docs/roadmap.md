# Backend roadmap

## MongoDB storage experiment

Branch: `experiment/mongodb-storage`. The stable PostgreSQL implementation remains at `fa542a8` on `main`. MongoDB storage, Int64/unique-index startup, unchanged HTTP behavior, a separate Compose volume, real MongoDB integration tests, HTTP transfer/reconciliation and guarded cutover/rollback are implemented. Full clean build passed (7 tests, 0 failures/skips); authenticated Compose smoke passed, including container recreation with retained MongoDB data and outage/recovery. Four source records were copied through HTTP to a clean dedicated staging target, with equal sets.

PostgreSQL still serves the original LAN endpoint until the user confirms a short write-free client window. Final reconciliation must include removals since the preliminary copy. Full Android/Desktop end-to-end testing is deferred by the follow-up instruction. The original milestones below record the PostgreSQL baseline and later product scope; MongoDB execution status is recorded in README.

## PostgreSQL baseline and product milestones

Milestone 1 is implemented and its Windows runtime checks passed on 2026-12-30: full Gradle build, seven tests including real PostgreSQL (no failures or skips), Docker image build/Compose startup, volume preservation through container recreation, DB outage/recovery and Windows HTTP to the configured LAN IP. The user separately confirmed both endpoints from a phone browser on the home LAN over HTTP, completing the standalone Windows/LAN acceptance checks. Milestones 2–4 remain plans. The [architecture](architecture.md) defines boundaries and deferred choices.

## 1. Standalone Windows and LAN MVP

Implement and verify the server independently of the KMP client:

Implementation delivered: pinned Kotlin/JVM/Gradle/Ktor project; JDBC/HikariCP/Flyway persistence; stable UUID demo seed; BIGINT and composite unique/FK/check constraints; validated Film/Person HTTP API; loopback-default Compose publication, private PostgreSQL and named volume; HTTP/config tests; Docker-required PostgreSQL integration test; isolated PowerShell restart/outage smoke. README contains run commands and exact verification limits. No client, cloud, dashboard, registration or CI changes were made.

Verified: `./gradlew.bat build --rerun-tasks --console=plain`, `docker compose config --quiet`, `docker compose up --build --detach`, Windows HTTP 200 for health/favorites, and `./scripts/smoke.ps1`. The isolated smoke proves `film/999` persisted through `down`/`up` with the same named volume; duplicate PUT/DELETE and DB outage/recovery passed. The primary stack remains running and the isolated smoke volume was retained. No existing volume was deleted and no firewall rule/network-profile change was made.

Manual LAN acceptance: the user confirmed that both `/health` and `/v1/me/favorites` opened in a phone browser on the same home LAN over HTTP. The phone model/OS was not recorded; this is user-confirmed evidence, separate from the Windows host check. No firewall/profile change was necessary. See README for the optional Private/LocalSubnet rule if a future network setup blocks access.

- Create a Kotlin/JVM Ktor application with a Gradle Wrapper and compatible, pinned dependencies.
- Provide a reproducible Docker Compose local stack for the application and PostgreSQL, versioned migrations, and persistent database storage.
- Define runtime configuration and safe examples without developer paths, real credentials, or fixed LAN addresses.
- Persist one stable demo profile and favorites keyed by `(profile_id, entity_type, entity_id)`.
- Implement the documented GET, PUT, and DELETE contract under `/v1/me/favorites`, with server-side demo profile selection and controlled validation/errors.
- Add focused application tests and integration tests against PostgreSQL, including migration and persistence checks.
- Document actual PowerShell build, test, startup, migration, shutdown, and HTTP smoke commands after verifying them. Clearly separate any optional destructive reset procedure from normal startup/shutdown.

Observable exit criteria:

1. A fresh checkout can be configured and started on Windows using the documented prerequisites and commands, without client files or a running client.
2. Migrations initialize an empty database; an already migrated database starts again without resetting data or creating another demo profile. Upgrade migration checks preserve existing favorites when later migrations exist.
3. HTTP calls from the developer machine can read, add, and remove a favorite. Repeated PUT creates one membership; repeated DELETE of an absent membership succeeds. Invalid types and invalid/out-of-range IDs return documented controlled responses.
4. The same HTTP sequence works from another physical device in the home LAN against the configured host address. Record the device, transport, and result; bind/published-port and Windows firewall instructions must match the actual setup. Keep PostgreSQL private to the stack unless host tooling explicitly needs loopback access.
5. Added favorites survive application restarts and Compose container recreation with persistent storage retained. Normal startup, migration, and seed steps do not erase the set.
6. Build/tests pass and actual commands/results are recorded. HTTP health/readiness semantics and the API contract are documented. No public deployment is needed for this milestone.

## 2. Android and Desktop integration

Work in the separate client repository under an explicitly scoped integration task after milestone 1:

- Add a favorites API client, local persistence, and presentation/UI without moving catalog, dossier, or artwork ownership to the server.
- Configure server addresses at runtime for each platform; verify Android debug transport and Windows Desktop connectivity.
- Read the last successfully saved favorites copy without a network connection. Submit writes only when the server is reachable; surface failures without claiming success.
- Decide refresh triggers, acknowledgement/reconciliation, concurrent request ordering, and unknown-key presentation before implementing them. Do not infer an offline queue or automatic sync policy.

Observable exit criteria:

1. Adding a key on Android appears on Desktop after the agreed successful refresh, and deletion works in the opposite direction. Both clients address the same server-selected demo profile.
2. Both clients retain the last saved copy after restart without the server. Failed reads preserve it; failed writes and ambiguous responses have explicit UI behavior. Offline writes are unavailable.
3. Catalog updates and different available dossier coverage do not erase favorites or reinterpret published keys. Unknown local labels have a controlled presentation.
4. Client tests, Android build, Desktop compilation, and manual smoke checks pass with actual results recorded. Client integration does not change existing dossier cache-on-read behavior.

## 3. Authenticated public deployment

Plan authentication and profile ownership before exposing mutations publicly. Evaluate Cloud Run, managed PostgreSQL, deployment migrations, TLS, secret management, backup/restore, and operational checks as a separate stage.

Exit criteria: authenticated profile isolation is tested; deployment and rollback are documented and verified; data survives instance replacement; health/readiness and recovery are checked. The LAN demo's shared access model must not become public access by accident.

## 4. Later product and operations work

A dashboard, statistics, and any expansion to notes, multiple profiles, or more sophisticated synchronization require separate requirements. Statistics must have an explicit purpose and data scope before collection is implemented. These features are not prerequisites for the Windows/LAN demo or initial Android/Desktop connection.
