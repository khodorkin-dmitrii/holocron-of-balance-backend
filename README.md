# Holocron of Balance Backend

A planned standalone Kotlin/JVM backend for sharing favorites between the Android and Desktop clients of [Holocron of Balance](https://github.com/khodorkin-dmitrii/holocron-of-balance).

## Current status

This repository is in preparation for implementation. It contains documentation and repository ignore rules, but no server code, Gradle project, Docker Compose stack, migrations, tests, or CI. There are no verified build or run commands yet.

The first planned MVP milestone is an independently runnable Ktor server on Windows, PostgreSQL with migrations and persistent storage, and HTTP smoke tests from the developer machine and another device in the same LAN. Android and Desktop integration follows in a separate milestone.

The MVP plan uses one persistent demo profile and a small favorites API. Catalog names, dossiers, relationships, and images remain in their existing client-side and external sources. These are design decisions for implementation, not available features. Authentication is required before public deployment; Cloud Run, a dashboard, and statistics are later work.

## Project documentation

- [Roadmap and observable readiness criteria](docs/roadmap.md)
- [MVP architecture, client evidence, and open decisions](docs/architecture.md)
- [Working instructions for agents](AGENTS.md)
- [Codex skill review and installation record](docs/codex-skills.md)

Runtime settings and secrets will stay outside version control. Safe configuration examples and verified Windows commands will be added with the implementation.

## Disclaimer

Holocron of Balance is a non-commercial, unofficial fan and educational project. It is not affiliated with or endorsed by Lucasfilm or Disney.
