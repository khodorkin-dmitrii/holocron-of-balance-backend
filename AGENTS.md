# Agent instructions

## Purpose and scope

This is the independent Kotlin/JVM backend repository for Holocron of Balance, an unofficial, non-commercial portfolio project. MongoDB is the sole current storage implementation behind the Ktor favorites API. Compose uses the stable project name holocron-mongodb with api/mongo services and a retained named data volume. Historical PostgreSQL source is in Git; its containers/images and active configuration have been removed, while its old volume remains an offline backup. Read the [architecture](docs/architecture.md), [roadmap](docs/roadmap.md) and [physical-client smoke record](docs/mongodb-client-smoke.md) before changes.

The implemented feature is persistent favorites for one server-selected demo profile, shared by Android and Desktop. The [KMP client](https://github.com/khodorkin-dmitrii/holocron-of-balance) is a separate repository and the reference for entity identity. Do not change client files as a side effect of backend work. Catalogs, dossiers, relationships, and artwork remain outside this server's ownership.

## Working rules

- Inspect the Git root, status, diff, nearby instructions, and existing code before editing. Preserve user changes and inspect new untracked files as well as tracked diffs.
- Make small, reviewable changes. Do not introduce modules, generic infrastructure, dependencies, or client behavior without a current need.
- Keep the API's `(type, id)` identity aligned with the client's explicit type encoding and positive resource ID. Never use Kotlin `toString()`, enum ordinals, provider URLs, names, or film episode numbers as wire identity. Published keys must never be reassigned to different entities.
- Keep HTTP handling, persistence, and configuration boundaries clear. Preserve coroutine cancellation and avoid unmanaged scopes or blocking database work on request execution threads without an explicit execution strategy.
- Verify Kotlin/JDK/Gradle/Ktor and database-driver/server/tool compatibility against official sources when choosing versions. Use the checked-in build configuration once it exists; skill snapshots are guidance, not version requirements.
- Update the API documentation when the contract changes, architecture/schema documentation when persistence changes, and README/run instructions when startup or runtime settings change. Update roadmap status only with evidence.
- Leave unresolved choices explicit. Do not silently add authentication, offline writes, refresh-on-open, polling, background sync, or a content/image API to the MVP.
- Do not commit, push, or rewrite Git history unless explicitly requested.

## Runtime configuration and data

Plan for environment-driven bind address/port and database connection settings. Actual passwords, tokens, connection strings, developer LAN addresses, and machine-specific paths belong in environment variables or ignored local configuration. Commit only safe examples with placeholders; the existing ignore rules allow `.env.example` while ignoring real `.env` variants.

Do not commit local databases, dumps, volume contents, generated build/IDE output, installed skill copies, or personal Codex configuration. Do not log secrets or raw user data. Demo profile identity is not authentication. Keep database access private; the unauthenticated demo API is intended for a trusted home LAN only, and public deployment requires authentication. Never reset persistent demo data during normal startup or migration; data deletion requires a separate explicit request.

## Verification

The full MongoDB build has six config/HTTP tests and one real MongoDB integration test. The authenticated Compose smoke verifies preserved data through container recreation and database outage/recovery. A physical Android/Windows UI journey passed: add on Android, Refresh on Windows, remove the test key on Windows, Refresh on Android. Original favorites were compared as sets and preserved. Both clients have been returned to the primary LAN port 8080 backed by the same MongoDB volume.

Use the default ignored `.env` and `docker compose` (stable name `holocron-mongodb`). Never accidentally create a second production project/empty volume. Smoke must use its explicit isolated project name and preserve the main favorites. Do not reintroduce PostgreSQL runtime dependencies, a second active storage implementation or obsolete migration/cutover configuration. Historical recovery from Git would require an explicit separate task and reconciliation of any newer MongoDB changes.

Test identity validation, JSON/status behavior, unique index/seed initialization, BSON Int64, parallel PUTs, repeated DELETE, persistence and unavailable/recovered MongoDB using real integration coverage. Do not reset user favorites or delete volumes as a test cleanup. Keep source checks, actual UI checks and automatic server checks distinct.

For documentation changes, check Markdown, relative links, tracked and untracked contents, and `git diff --check`. Report actual checks and blockers, never assumed passes. End completed tasks with a concise report in Russian: what changed, files, checks, rationale, and any real remaining work.
