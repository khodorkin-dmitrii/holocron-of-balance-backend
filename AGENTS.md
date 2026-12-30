# Agent instructions

## Purpose and scope

This is the independent Kotlin/JVM backend repository for Holocron of Balance, an unofficial, non-commercial portfolio project. It contains a Ktor favorites API, PostgreSQL migrations, tests and a Docker Compose stack. Read the [architecture](docs/architecture.md) and [roadmap](docs/roadmap.md) before implementation; distinguish automated runtime checks from the manually user-confirmed second-device LAN result.

The first planned feature is persistent favorites for one server-selected demo profile, shared by Android and Desktop. The [KMP client](https://github.com/khodorkin-dmitrii/holocron-of-balance) is a separate repository and the reference for entity identity. Do not change client files as a side effect of backend work. Catalogs, dossiers, relationships, and artwork remain outside this server's ownership.

## Working rules

- Inspect the Git root, status, diff, nearby instructions, and existing code before editing. Preserve user changes and inspect new untracked files as well as tracked diffs.
- Make small, reviewable changes. Do not introduce modules, generic infrastructure, dependencies, or client behavior without a current need.
- Keep the API's `(type, id)` identity aligned with the client's explicit type encoding and positive resource ID. Never use Kotlin `toString()`, enum ordinals, provider URLs, names, or film episode numbers as wire identity. Published keys must never be reassigned to different entities.
- Keep HTTP handling, persistence, and configuration boundaries clear. Preserve coroutine cancellation and avoid unmanaged scopes or blocking database work on request execution threads without an explicit execution strategy.
- Verify Kotlin/JDK/Gradle/Ktor and PostgreSQL/tool compatibility against official sources when choosing versions. Use the checked-in build configuration once it exists; skill snapshots are guidance, not version requirements.
- Update the API documentation when the contract changes, architecture/schema documentation when persistence changes, and README/run instructions when startup or runtime settings change. Update roadmap status only with evidence.
- Leave unresolved choices explicit. Do not silently add authentication, offline writes, refresh-on-open, polling, background sync, or a content/image API to the MVP.
- Do not commit, push, or rewrite Git history unless explicitly requested.

## Runtime configuration and data

Plan for environment-driven bind address/port and database connection settings. Actual passwords, tokens, connection strings, developer LAN addresses, and machine-specific paths belong in environment variables or ignored local configuration. Commit only safe examples with placeholders; the existing ignore rules allow `.env.example` while ignoring real `.env` variants.

Do not commit local databases, dumps, volume contents, generated build/IDE output, installed skill copies, or personal Codex configuration. Do not log secrets or raw user data. Demo profile identity is not authentication. Keep database access private; the unauthenticated demo API is intended for a trusted home LAN only, and public deployment requires authentication. Never reset persistent demo data during normal startup or migration; data deletion requires a separate explicit request.

## Verification

With JDK 21 and Docker Desktop Linux Engine on Windows, `./gradlew.bat build --rerun-tasks --console=plain` passed on 2026-12-30: six configuration/HTTP tests plus one real PostgreSQL integration test, no failures or skips. `docker compose config --quiet`, `docker compose up --build --detach` and `./scripts/smoke.ps1` passed, including volume persistence through container recreation and DB outage/recovery. Windows HTTP to the configured LAN IP passed, and the user separately confirmed both endpoints from a phone on the home LAN. See README for exact commands and verification limits; do not copy client Gradle task names.

With implementation, test identity validation, HTTP behavior, repeated PUT/DELETE, uniqueness, migrations, and persistence across restarts using real PostgreSQL integration coverage where database behavior matters. Verify standalone startup before changing either client. Record HTTP smoke results separately for the developer machine and another LAN device; an in-process Ktor test does not prove LAN reachability.

For documentation changes, check Markdown, relative links, tracked and untracked contents, and `git diff --check`. Report actual checks and blockers, never assumed passes. End completed tasks with a concise report in Russian: what changed, files, checks, rationale, and any real remaining work.
