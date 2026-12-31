# AGENTS.md

This file provides guidance for AI coding agents working in this repository.

## Project Info

* **Project**: BuiltBroken MC Mod TestKit, a Java library of test utilities for writing JUnit tests in Minecraft mod workspaces (see `README.md`).
* **Build system**: Gradle with ForgeGradle; use the repository's `gradlew` or `gradlew.bat` wrapper.
* **Minecraft/Forge dependencies and Java compatibility**: declared in `build.gradle`; consult it rather than duplicating version values in documentation.
* **Project name**: declared in `settings.gradle`.
* **Version and artifact metadata**: see `gradle.properties` and the Gradle configuration in `build.gradle`.
* **Source layout**: two Gradle modules, `junit` (JUnit helpers) and `harness` (live-game harness mod), each with code in `src/main/java` and tests in `src/test/java`. The Thrift definition is in `protocol/`, and the Python code is in `python/` (`client`, `helpers`, `tools`) with its example scripts in `examples/python/`.

`ide-plugin/` is an IntelliJ plugin with its own standalone Gradle build; see [its README](ide-plugin/README.md).

This is a library, not a mod. It has no registration classes or container menus of its own, so the mod-specific shared pages do not apply to it unless a task touches them.

## Common Commands

Minecraft 1.14.4 uses ForgeGradle 3 with Gradle 4.10.3; run Gradle itself with a Java 8 JDK. Setting `sourceCompatibility` and `targetCompatibility` in `build.gradle` controls compiled bytecode and does not select Gradle's runtime JVM. On Windows, `gradlew.bat` validates `JAVA8_HOME` and `JAVA_HOME`, then searches common JDK installation locations for Java 8, so new PowerShell sessions do not depend on session-only configuration.

If Java 8 is installed in a non-standard location, set `JAVA8_HOME` to its JDK directory (or set `JAVA_HOME` to Java 8) before running Gradle:

```powershell
$env:JAVA8_HOME = '<path-to-jdk-8>'
```

Verify the wrapper is using Java 8 with `.\gradlew.bat --version`; the `JVM` line should report `1.8`. Then run these commands from the repository root in that same PowerShell session:

* Build: `.\gradlew.bat build`
* Run tests: `.\gradlew.bat test`
* Format Java: `.\gradlew.bat spotlessApply` (check with `.\gradlew.bat spotlessCheck`)
* Static analysis: `.\gradlew.bat pmdMain pmdTest`

Gradle's test tasks use JUnit Platform and run with `.tests/junit` and `.tests/harness` as their working directories; this is configured in each module's `build.gradle`. ForgeGradle client and server runs are configured in `harness/build.gradle` (working directories `.tests/client` and `.tests/server`) for manual runtime verification when needed. Shared module setup is in `gradle/forge-library.gradle`.

* Static security analysis: run `spotbugsMain spotbugsTest`; reports are written under each module's `build/reports/spotbugs`. See the [developer guide](docs/dev/README.md#formatting-analysis-and-the-commit-hook) for the plugin configuration and baseline behavior.

## Shared Guidance Rules

Project-independent rules live in the shared [Minecraft-Modding-Guidance](https://github.com/DarkGuardsman/Minecraft-Modding-Guidance) repository (see [the developer guide](docs/dev/README.md#shared-guidelines)). Treat it as read-only.

### Context variable: GUIDANCE_DIR

```text
GUIDANCE_DIR = ../../Minecraft-Modding-Guidance
```

`GUIDANCE_DIR` is a name used by these instructions, not an operating system environment variable. Its value is relative to the repository root (the folder holding this file), and `<GUIDANCE_DIR>` means that folder.

Do not work out the absolute path by hand. Run this from the repository root and use the result:

```powershell
(Resolve-Path '..\..\Minecraft-Modding-Guidance').Path
```

The two `..` steps leave both the project folder and its parent: for a project at `<dev>/minecraft/1.14/MinecraftJUnit`, the result is `<dev>/minecraft/Minecraft-Modding-Guidance`, not `<dev>/minecraft/1.14/Minecraft-Modding-Guidance`.

If the folder does not exist, clone it from the repository root with `git clone https://github.com/DarkGuardsman/Minecraft-Modding-Guidance.git ../../Minecraft-Modding-Guidance`.

### Required check

**Before doing anything else, confirm the repository exists by opening `<GUIDANCE_DIR>/development/agent-workflow/README.md`. If it is missing, stop.** Do not edit files, run builds or tests, or create commits, and do not guess the rules from memory. Tell the user the shared guidance repository was not found, give the absolute path you checked and the clone command above, and wait for them to confirm it is cloned (or to give another location). Do not clone it unless the user asks. If you can only answer a read-only question, say that the shared rules were not checked.

The rules are not all loaded for every task. Read only the pages that match the files you will edit, using the [rules index](https://github.com/DarkGuardsman/Minecraft-Modding-Guidance/tree/main/development/agent-workflow#which-pages-apply) (`development/agent-workflow/README.md`). In this project:

* Library code in `src/main/java`: read `development/java` (including Lombok and `development/java/static-analysis.md`), the matching `minecraft/forge` page, and the test-driven workflow in `development/testing`.
* Tests in `src/test/java`: read `development/testing`, `development/junit5`, and `minecraft/forge/1.14/testing.md`.
* `build.gradle` and `gradle.properties`: read `minecraft/forge/build-gradle.md` and `minecraft/forge/1.14/java-gradle.md`.
* Markdown only (`docs/`, `README.md`, `AGENTS.md`): no code rules and no test-driven workflow. Read `development/markdown`, which links the [writing guidance](https://github.com/DarkGuardsman/Minecraft-Modding-Guidance/blob/main/AGENTS.md#writing-style-facts-with-sources) (facts with sources, small focused files, reference documents). This project has no Markdown lint task.
* Git hook scripts in `.githooks/`: read `development/git-hooks`.
* In-game checks with Minecraft Mod MCP: read `minecraft/mcp-ui-testing.md`, and see the project-specific setup in [Developer Guide](docs/dev/README.md#minecraft-mod-mcp).
* Creating a commit: read `development/conventional-commits`.

The test-driven workflow (write a failing test first, confirm it fails, then implement) is defined in `development/testing` and applies to every row that changes executable behavior.

## Project Docs

Start at the [developer guide index](docs/dev/README.md) for the project layout, the facts that are specific to this project (Java 8 wrapper, Spotless, PMD, SpotBugs with Find Security Bugs, the pre-commit hook, MCP setup), and the verification checklist.

## Harness Endpoints

Any new or changed harness endpoint must follow [Design a harness endpoint](docs/dev/harness-endpoints.md): return detailed, awaitable results instead of `void`, `true`/`false`, or a lone value, and report every refusal with a stable error key and a readable message.

## Changelog and Documentation

After completing a task or a coherent scope of work, update the relevant project documentation to reflect added or changed behavior and features. Update `CHANGELOG.md` only for user-facing library changes, including features and API surfaces; documentation, agent-guidance, and AI-only changes do not need changelog entries. Make applicable updates before considering that task or scope complete rather than deferring them to unrelated work.

## User-Specific / Local Instructions

Check `.scratch/USER_NOTES.md` (if present) at the start of a session for user-specific, local-only instructions that should not be committed. See `development/agent-workflow/work-log.md` in the guidance repo for how local notes are used.

## Work Logging: `.scratch/ai-work-log`

`.scratch/` is a local-only working directory. It is **not** committed to the project history and is listed in `.gitignore`. Every discrete work task gets its own file in `.scratch/ai-work-log/`. The naming, append-only rule, and what to record are in `development/agent-workflow/work-log.md` of the guidance repo.
