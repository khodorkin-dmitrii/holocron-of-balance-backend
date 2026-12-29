# Codex skill preparation record

This is a preparation record, not an application dependency manifest. Installed skills and personal Codex configuration are outside this repository. No JDK, Docker, PostgreSQL, backend dependencies, or services were installed or started in this task.

## Existing environment

The session's available-skill catalog and local skill directories were inspected. These were already available before installation:

| Distribution / source | Skills and applicability |
| --- | --- |
| Codex system skills | `skill-installer` (listing/installing skills), `skill-creator` (authoring), `openai-docs` (OpenAI documentation), `imagegen` (image generation). None is a Kotlin server implementation skill. |
| Google-authored user skill | `android-cli`: Android device/emulator, build inspection, documentation, SDK/tool workflows. Potentially useful for later Android integration; not backend infrastructure. Its metadata identifies Google LLC and its installation instructions point to Google's Android CLI distribution. |
| Bundled computer-use plugin | `computer-use`: UI interaction; not HTTP or database integration testing. |
| OpenAI primary runtime packages | Documents, PDF, presentations, spreadsheets, live Excel control, template creation: office artifacts rather than server implementation. |
| Cloud environment plugin | Cloud desktop/runtime and iPhone/iPad workflows: hosted execution and device work, not the planned local Windows stack. |
| Google Drive plugin | Drive, Docs, Sheets, Slides, comments: connected document workflows. |
| Pages plugin | Write/organize/maintain pages, comments, schedules: workspace documentation workflows. |
| Sites plugin | Site creation and remix: site authoring, not Ktor backend scaffolding. |
| Upwork plugin | Hiring, workflows, job posts, proposals: marketplace work. |
| Other installed plugin packages | Plugin management, audio generation, video understanding, visualization, and Work Pets creation/management/update: discovery or media/visual workflows. |

Plugin skills come from the environment's installed bundled/curated/primary-runtime plugin packages, not either project repository. Their host-managed package locations and versions are not copied into project configuration. Additional system skill files (`create-statusline`, `review-agent`, `match-settings-to-the-task`) were found on disk but were not in the session's supplied available-skill list; disk presence is not proof of active availability.

No existing technology-specific backend skill was eligible for an update. The Android CLI skill has no recorded upstream skill revision or standalone skill update command in its instructions; CLI/SDK update commands update tools, and were not run. System and plugin-managed packages were not manually overwritten. This does not assert that every host package is at its latest version.

## Newly installed skills

Each selected skill's `SKILL.md`, file inventory, declared dependencies, and relevant scripts/metadata were reviewed before installation. Codex's built-in `skill-installer` installed complete folders from pinned author-repository commits into its default **user** scope (`$CODEX_HOME/skills`, normally `~/.codex/skills`). No project-scoped copies, whole plugin bundles, MCP connections, or extra agent configurations were installed.

| Skill | Primary source / reviewed commit | Intended use and requirements |
| --- | --- | --- |
| `modern-kotlin` | [Heapy/kortex](https://github.com/Heapy/kortex/tree/1dbaaf7ea10d5c5eb660e1325ff80e7b59844b6e/plugins/kortex/skills/modern-kotlin) | Kotlin idioms and JVM/compiler-version considerations; Markdown/reference files, no installation script or tool dependency. Its release snapshot must be checked against the actual chosen compiler. |
| `ktor` | [Heapy/kortex](https://github.com/Heapy/kortex/tree/1dbaaf7ea10d5c5eb660e1325ff80e7b59844b6e/plugins/kortex/skills/ktor) | HTTP routes, serialization, request lifecycle, and Ktor test host guidance. Author-maintained, not an official Ktor skill; references a pinned official documentation snapshot for Ktor 3.5.x. No install hook or mandatory external tool. Standalone invocation is `$ktor`; the upstream display prompt retains its plugin-qualified example. |
| `gradle-best-practices` | [gradle/gradle-skills](https://github.com/gradle/gradle-skills/tree/02d98d4ed55c422fd718aa909aa0c2fab3519c83/skills/gradle-best-practices) | Official Gradle build audit, dependency/task configuration, Kotlin DSL and wrapper hygiene. Reads bundled references; no network or tools required for audit. Use after a Gradle project exists. Its nightly catalog snapshot does not select the project's Gradle version or justify speculative modularization. |
| `supabase-postgres-best-practices` | [supabase/agent-skills](https://github.com/supabase/agent-skills/tree/c9be0e931b7930f7d02126d04774d904c381e7d7/skills/supabase-postgres-best-practices) | PostgreSQL schema, constraints, indexes, upsert, locking and connection management, including ordinary PostgreSQL outside Supabase. Reference-only; no Supabase service, CLI, account, or RLS requirement for this MVP. Does not choose a migration tool. |
| `docker-project-foundations` | [docker/skills](https://github.com/docker/skills/tree/80c327c9d2303393b0604aa04a61bfe84bb0e739/skills/docker-project-foundations) | Official initial container setup. Runtime guidance requires Docker 20.10+ and Compose v2; optional verifier also needs Bash. Installing the skill requires neither. |
| `docker-compose-patterns` | [docker/skills](https://github.com/docker/skills/tree/80c327c9d2303393b0604aa04a61bfe84bb0e739/skills/docker-compose-patterns) | Official service wiring, health/dependency checks, volumes, networks and configuration. Requires Compose v2 to execute; its Bash verifier can be replaced by `docker compose config --quiet` on Windows. |

Docker scripts were inspected: they check expected files and/or invoke `docker compose config --quiet`; neither was executed because no stack exists. Avoid rendering resolved Compose configuration into logs. Installed skills do not override task scope, project instructions, version compatibility checks, or permission boundaries.

## Search coverage and gaps

- The official [OpenAI curated catalog](https://github.com/openai/skills/tree/main/skills/.curated) had no dedicated Kotlin/JVM, Ktor, PostgreSQL, Compose, or JVM database-testing skill in the inspected listing. General cloud providers in the plugin directory did not fit the local stack and were not installed.
- The official [Kotlin skill collection](https://github.com/Kotlin/kotlin-agent-skills/tree/698af2dc51df8052a29284f14e6494805c23989d) covered JPA and specific tooling/native migrations. None justified adding JPA, changing build systems, or installing unrelated migration skills here.
- The official [Testcontainers skill collection](https://github.com/testcontainers/claude-skills/tree/5263fe47160c3ef187b93de4b21d2d7380bce12e) contained Go and .NET skills, not Java/Kotlin integration testing. They were not installed as substitutes. Ktor testing is partially covered by `ktor`; real PostgreSQL test lifecycle/tooling still needs official JVM documentation during implementation.
- No suitable dedicated Flyway/Liquibase migration skill was identified in the reviewed sources/search. The database migration tool remains open; generic SQL guidance is not a migration runner.
- Gradle's wrapper-upgrade skill exists, but the backend has no wrapper to upgrade. It was not installed for this preparation step.

## Verification and future updates

The installer's `list-skills.py` queried each selected repository/path and reported `installed: true` for all six skills. On the following turn, the Codex host added all six to the session's available-skill catalog, including both Docker skills. This confirms host discovery without requiring a new session; their implementation workflows have not been executed yet.

All 128 installed files were compared byte-for-byte with the pinned source archives. YAML required-field/name/length checks passed against the [Agent Skills specification](https://agentskills.io/specification). The bundled `quick_validate.py` passed Kotlin, Ktor, PostgreSQL, and Gradle; it rejected both Docker skills because its older allowlist omits the optional `compatibility` field permitted by that specification. The upstream files were preserved, and subsequent host discovery confirmed that this validator limitation did not prevent either Docker skill from appearing in the session catalog.

For updates, inspect changes in these primary repositories, review the new instructions/dependencies, and replace complete skill folders using a supported Codex/author installation workflow. The built-in installer refuses an existing destination; it is not an in-place updater. These installs are pinned snapshots without a managed update lock, so do not assume `npx skills update` tracks them. No existing skills were updated or removed in this task.
