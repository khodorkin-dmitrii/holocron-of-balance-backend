# Holocron of Balance Backend

A Kotlin/Ktor HTTP API that syncs favorites between the Android and Windows Desktop clients of Holocron of Balance. Favorites are stored in MongoDB, and Docker Compose runs the API and database locally.

**Companion app: [Holocron of Balance — Kotlin Multiplatform client](https://github.com/khodorkin-dmitrii/holocron-of-balance).** The API accepts film and person favorites as entity keys; catalogs, dossiers and artwork stay with the client. Clients fetch the shared favorites list through an explicit **Refresh** action.

**Verified client flow:** a film added on a physical Android device appeared on Windows Desktop after Refresh. After it was removed on Desktop, the next Refresh on Android showed it as no longer favorited. This recorded journey used a **film**; see the [client smoke record](docs/mongodb-client-smoke.md).

## Quick Start

Use Docker Desktop running **Linux containers** with Docker Compose. Run these commands from the repository root in PowerShell.

### Local verification

Prepare the local configuration without overwriting an existing file:

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
notepad.exe .env
```

Set `MONGO_PASSWORD` to a local password **before the first MongoDB startup**, then save the file. For this loopback setup, keep `API_BIND_ADDRESS=127.0.0.1` and `API_PUBLISHED_PORT=8080` from the example.

```powershell
docker compose config --quiet
docker compose up --build --detach
$baseUrl = 'http://127.0.0.1:8080'
curl.exe --noproxy '*' --fail-with-body --retry 20 --retry-all-errors --retry-delay 1 --max-time 5 "$baseUrl/health"
```

Expect HTTP `200` and a `ready` status once the API and database are ready. Compose publishes only the API port and preserves MongoDB data in a named volume.

### Connect Android and Desktop over LAN

Find the Windows host's home-network IPv4 with `ipconfig`. In `.env`, replace `<Windows-IPv4>` with that address:

```dotenv
API_BIND_ADDRESS=<Windows-IPv4>
API_PUBLISHED_PORT=8080
```

Apply the publication change and check the **LAN URL from Windows**:

```powershell
docker compose up --detach
$baseUrl = 'http://<Windows-IPv4>:8080'
curl.exe --noproxy '*' --fail-with-body --retry 20 --retry-all-errors --retry-delay 1 --max-time 5 "$baseUrl/health"
```

In both clients, open **Favorites**, set **Server URL** to `http://<Windows-IPv4>:8080`, select **Save server**, then **Refresh**. When the API is published only on the LAN address, use that address for host checks too. On Android, `127.0.0.1` refers to the phone itself.

**Shared demo profile, no API authentication:** any client with access to the API can read and change the same favorites. Use a trusted home network. See [runtime and LAN operations](docs/architecture.md#runtime-operations) for configuration, shutdown and firewall diagnostics.

## HTTP API

| Method and route | Result |
| --- | --- |
| `GET /health` | `200` when ready and the database responds; `503` when unavailable |
| `GET /v1/me/favorites` | `200` JSON array, sorted by type and numeric ID; empty list is `[]` |
| `PUT /v1/me/favorites/{type}/{id}` | `204`, whether the favorite is new or already present |
| `DELETE /v1/me/favorites/{type}/{id}` | `204`, whether the favorite existed or was already absent |

Supported types are lowercase `film` and `person`. IDs are positive signed 64-bit integers. Formally valid unknown keys, such as `film/999`, are accepted without a catalog lookup. Invalid types or IDs return `400`; database failures return a controlled `503` response.

Example favorites response:

```json
[{"type":"film","id":2}]
```

Read the current list using `$baseUrl` from the Quick Start you followed:

```powershell
curl.exe --noproxy '*' --fail-with-body "$baseUrl/v1/me/favorites"
```

For a write/delete check, use the isolated smoke instead of choosing a key in a user's list:

```powershell
.\scripts\smoke.ps1
```

It creates a fresh Compose project and volume on loopback port 18080, verifies repeated PUT/DELETE and persistence, then stops its own stack. Existing application favorites are preserved.

## Design

MongoDB stores one document per favorite. A compound unique index on profile, entity type and entity ID is created before the API starts accepting requests. It prevents duplicate membership, including concurrent additions. PUT ensures a favorite exists; DELETE ensures it is absent. Repeating either operation gives the same desired result.

The service moved from PostgreSQL to MongoDB while preserving the HTTP contract used by both clients. Storage remains behind `FavoritesStore`; the API exposes explicit type/ID pairs independently of provider URLs or Kotlin debug strings.

See the [architecture](docs/architecture.md) for the schema, profile identity, upsert behavior and recovery history. Dependency versions live in the [version catalog](gradle/libs.versions.toml); container image versions are defined in [Compose](compose.yaml) and the [Dockerfile](Dockerfile).

## Verification

With JDK 21 and Docker Desktop Linux Engine available:

```powershell
.\gradlew.bat build --console=plain
.\scripts\smoke.ps1
```

Previously recorded results are summarized in the [roadmap](docs/roadmap.md#current-delivered-backend) and [physical-client smoke record](docs/mongodb-client-smoke.md):

- Seven tests passed, including real MongoDB through Testcontainers, BSON Int64 IDs, repeated operations and 80 parallel PUTs.
- The Compose smoke preserved a favorite through container recreation with the same volume and verified database outage responses and recovery.
- The physical Android ↔ Windows Desktop film journey passed with explicit Refresh actions. The test favorite was removed and all four original favorites were preserved.

These records describe completed checks, not real-time synchronization or a full client regression suite. Optional HTTP-transfer helper checks are described in [runtime operations](docs/architecture.md#runtime-operations).

## Documentation

- [Architecture and runtime operations](docs/architecture.md)
- [Roadmap](docs/roadmap.md)
- [Android and Windows Desktop smoke record](docs/mongodb-client-smoke.md)

## Disclaimer

Unofficial, non-commercial fan and educational project; not affiliated with or endorsed by Lucasfilm or Disney.
