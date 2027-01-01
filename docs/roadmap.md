# Backend roadmap

## Current delivered backend

MongoDB is the sole implementation. Ktor/JSON routes remain compatible with the Android and Desktop clients. Startup initializes a stable demo profile and unique identity index; IDs are BSON Int64. MongoDB is private to Compose and its named volume persists through container recreation. JDBC/HikariCP/Flyway and SQL migration resources are absent from the application.

Verification includes the full seven-test build, authenticated Compose image/startup and HTTP persistence/outage smoke. On 2027-01-01 a physical Android client and running Windows client passed add -> Desktop Refresh -> Desktop delete -> Android Refresh against MongoDB. Test key film/3 was removed and the four original favorites were preserved. Both clients subsequently loaded the primary LAN port 8080 backed by the same MongoDB volume. See the [client smoke record](mongodb-client-smoke.md).

The old PostgreSQL containers, network, tagged images, rollback manifest and one-time switch script were removed after successful promotion. PostgreSQL source remains in Git at fa542a8; its old named volume is retained only as an offline data backup. Compose's stable project name prevents accidentally starting another production volume from ordinary commands.

## Client work

The separate KMP client already has favorites integration. Its source was not modified by the storage change. The minimal physical-client sync smoke is complete; broader offline, uncertain-write, lifecycle and concurrent-client regression checks belong to separately scoped client tasks when behavior changes. Existing catalog/dossier/artwork ownership stays with the client and its sources.

## Authenticated public deployment

Authentication and profile ownership must be designed before public mutation access. Cloud Run, managed persistence, TLS, secret management, backup/restore and operational rollout remain separate work. The current unauthenticated shared demo is intended for a trusted home LAN.

## Later product work

Dashboard/statistics, notes, multiple profiles and more sophisticated synchronization require separate requirements and data-scope decisions. They are not prerequisites for the delivered standalone backend and initial favorites integration.
