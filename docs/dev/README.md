# Developer Guide

This index is for human contributors and coding agents working on the TestKit library itself. It is not documentation for using the library; for that, see the [documentation guide map](../index.md). It records what is specific to this project and does not repeat values that live elsewhere.

## Read first

| Document                                | Read it when                                                          |
|-----------------------------------------|-----------------------------------------------------------------------|
| [AGENTS.md](../../AGENTS.md)            | Always, for agents: which shared rules apply to which files, and logs |
| [Getting started](../getting-started.md) | Setting up a consumer project or publishing locally                  |
| [Design a harness endpoint](harness-endpoints.md) | Adding or changing a harness endpoint                       |

## Shared guidelines

Project-independent guidance is kept in the shared [Minecraft-Modding-Guidance](https://github.com/DarkGuardsman/Minecraft-Modding-Guidance) repository so several projects can use the same rules. Clone it once per machine at the location named by the `GUIDANCE_DIR` [context variable](../../AGENTS.md#context-variable-guidance_dir).

The repository is required for this project. If it is not cloned, agents must stop and tell the user instead of guessing the rules; see [AGENTS.md](../../AGENTS.md#shared-guidance-rules) for the check and the clone command.

| Path in the guidance repository    | Covers                                                                      |
|------------------------------------|-----------------------------------------------------------------------------|
| `development/java`                 | K.I.S.S., focused classes, Lombok, one type per file, static analysis       |
| `development/testing`              | Test levels, test-first, focus, Arrange-Act-Assert, fixtures, playbooks     |
| `development/junit5`               | Test naming, organization, `@Nested`, `@DisplayName`, `@Tag`                |
| `development/conventional-commits` | Commit message format, types, scopes, and breaking-change markers           |
| `development/git-hooks`            | Storing and enabling Git hooks, and staged-only checks                      |
| `development/markdown`             | Writing rules (facts with sources, small files) and Markdown linting        |
| `development/agent-workflow`       | Which pages apply to which files, work logs, and local notes                |
| `minecraft/mcp-ui-testing.md`      | Driving a development client through Minecraft Mod MCP                      |
| `minecraft/forge`                  | Forge `build.gradle` setup                                                  |
| `minecraft/forge/1.14`             | Forge 1.14 testing, containers, and Java 8 Gradle notes                     |

Treat the guidance repository as read-only: propose changes to a human instead of editing it. When this project's docs and a shared page disagree, this project's docs win.

## Project facts live in a few files

Versions and identifiers are intentionally not repeated in the docs. Read them from the source of truth:

| Fact                                   | Where                                                  |
|----------------------------------------|--------------------------------------------------------|
| Project name                           | `settings.gradle`                                      |
| Version, artifact metadata             | `gradle.properties`, each module's `build.gradle`      |
| Minecraft, Forge, and Java settings    | `gradle/forge-library.gradle`                          |
| Test working directory and run configs | each module's `build.gradle` (`test` and `minecraft.runs`) |
| Spotless and PMD configuration         | `gradle/forge-library.gradle`, `spotless.eclipseformat.xml`, `config/pmd` |
| CI                                     | `.github/workflows`                                    |

## Layout

| Path                    | Holds                                                                          |
|-------------------------|--------------------------------------------------------------------------------|
| `junit/`                | Java module: `TestManager`, helpers, fake server and world, and their tests    |
| `harness/`              | Java module: the live-game harness mod, its tests and generated Thrift code    |
| `protocol/`             | `harness.thrift`, shared by the Java harness and the Python client             |
| `python/client`         | Thrift client and action log; its generated bindings are in `generated/`       |
| `python/helpers`        | Driver, steps and runners, packaged with the client in the wheel and zip       |
| `python/tools`          | Container and recording tools used from a checkout; not packaged               |
| `examples/python`       | Python harness check and capture scripts                                       |
| `docs/`                 | Documentation for library users, plus this developer folder                    |
| `config/pmd`            | PMD rulesets, including the custom Lombok rules                                |
| `.githooks/`            | The Spotless pre-commit hook                                                   |
| `.tests/`               | Gradle working directories and timestamped Python harness-check outputs (ignored by Git) |
| `.scratch/`             | Local-only notes and work log (ignored by Git)                                 |

## Java 8 and Gradle

The wrapper requires a Java 8 JDK to run Gradle. [AGENTS.md](../../AGENTS.md#common-commands) records the `JAVA8_HOME` behavior of `gradlew.bat`. The shared page `minecraft/forge/1.14/java-gradle.md` explains why the JVM that runs Gradle matters.

## Publishing locally and updating downstream checkouts

Publish the library artifacts to Maven Local and update any known downstream checkout found directly beside this repository with one Gradle invocation:

```powershell
.\gradlew.bat publishAllToMavenLocal updateDownstreamProjects
```

The update task currently recognizes the sibling `ICBM-Classic` checkout and skips it when it is absent. It updates the TestKit dependency versions in that checkout's `build.gradle` to the version configured by this build, including the generated version when `-Psnapshot=true` is used. Add `-PdownstreamUpdateDryRun=true` to preview the update without writing the downstream build file.

## IntelliJ IDEA

Import the project as a Gradle project and use the Gradle wrapper. Set IntelliJ's Gradle JVM and Project SDK to Java 8, and delegate build, run, and test actions to Gradle; this preserves the configured Forge tasks and test working directories. ForgeGradle controls the compiled output directories (`inheritOutputDirs` is enabled). The `idea` block in `gradle/forge-library.gradle` supplies the Java version name to generated IDEA metadata, but does not select the JVM that runs Gradle. These IDE selections are per-user; do not commit a machine-specific JDK path.

Gradle import creates a module for each of `junit` and `harness`, with `main` and `test` modules below them. The Python code has no module of its own: the `idea` block in the root [`build.gradle`](../../build.gradle) marks its folders as source and test roots of the root module, so add new Python folders there and reload the Gradle project. Gradle only marks the folders. Python highlighting and import resolution also need the IntelliJ Python plugin and a Python interpreter.

## Adjusting the client window size

Pass the desired dimensions as Gradle project properties when starting the client:

```powershell
.\gradlew.bat runClient -PmcWidth=1280 -PmcHeight=720
```

The client run in [`harness/build.gradle`](../../harness/build.gradle) forwards these properties as Minecraft's `--width` and `--height` arguments. Either property can be set independently; leaving one unset leaves that dimension to Minecraft's normal startup default.

Minecraft 1.14.4's `GameSettings` startup logic applies `overrideWidth` and `overrideHeight` from `options.txt` when both values are nonzero, replacing the requested dimensions. Check `options.txt` in the active game directory if the requested size is not applied.

## Formatting, analysis, and the commit hook

- Run `.\gradlew.bat spotlessApply` before committing Java changes, and `.\gradlew.bat spotlessCheck` to check the whole tree.
- Run `.\gradlew.bat pmdMain pmdTest` (or `check`) when changing Java code. The `pmd` block in `gradle/forge-library.gradle` applies the `errorprone` and `bestpractices` rulesets plus the custom Lombok rules in `config/pmd/lombok-rules.xml`. Follow the shared static-analysis rules in `development/java/static-analysis.md`.
- Run `spotbugsMain` and `spotbugsTest` to analyze compiled Java with SpotBugs and Find Security Bugs; both tasks are included in `check` and write reports under each module's `build/reports/spotbugs` directory. The compatible versions are pinned in root `build.gradle` and `gradle/forge-library.gradle`.
- Both Java modules apply `config/spotbugs-exclude.xml` for generated code and narrowly reviewed false positives, with rationale comments beside each rule. Fake server/world factories keep storage names under `FakeWorldServer.baseFolder`; the direct `FakeDedicatedServer(File)` constructor still accepts an explicitly selected directory. SpotBugs remains strict for findings not covered by a reviewed exclusion.
- The pre-commit hook in `.githooks/pre-commit` checks only staged Java files. Enable it once per clone:

  ```powershell
  git config core.hooksPath .githooks
  ```

- The hook refuses a commit when a staged Java file also has unstaged edits. If it reports a formatting violation, run `.\gradlew.bat spotlessApply -PspotlessFiles=path/to/File.java` and stage the file again. The `spotlessFiles` property is deprecated in Spotless 4.5.1, so revisit the targeting when the plugin is upgraded.
- On platforms that need the executable bit, run `chmod +x .githooks/pre-commit` from Git Bash.
- This project has no `commit-msg` hook. Follow the shared Conventional Commits page by hand.

## Testing

Tests use JUnit 5 and run with `.tests/junit` or `.tests/harness` as the working directory, depending on the module. The client run uses `.tests/client` and the server run uses `.tests/server`, so runtime files stay out of the project root. Library tests create a `TestManager` and clean it up between tests and after the class; see the existing tests such as `TestCrafting` for the lifecycle.

The Python tests of every folder run as part of Gradle's `check` task, or directly with `python scripts/run_python_tests.py`. Install the client's dependency before running `check` or `testPythonExamples` with `python -m pip install -r python/requirements.txt`; override the interpreter with `-PpythonExecutable=<command>` if needed.

The client-recording tools in `python/tools` ([guide](../harness/recording.md)) are covered by the same tests. One test renders a real video and runs only when `ffmpeg` is on the `PATH`; without it that test is skipped and the rest still run.

Existing test classes use the prefix form `Test<Target>` (for example `TestFurnace`), while the shared JUnit 5 page recommends the `<Target>Test` suffix. Do not rename existing tests only to make them uniform. Pick the shared suffix convention for new test classes unless the maintainers decide otherwise.

Existing tests do not use `@DisplayName`, `@Tag`, or `@Nested`. Apply the shared conventions to new and changed tests rather than rewriting old ones.

## Minecraft Mod MCP

Minecraft Mod MCP can optionally help compare behavior exercised by mocked tests with the real Minecraft client. The general rules are in `minecraft/mcp-ui-testing.md` of the guidance repository. The project-specific setup:

- `.junie/mcp/mcp.json` starts the pinned `minecraft-mod-mcp@0.4.40` bridge.
- For the Forge 1.14.4 development client, install the matching [v0.4.40 Forge mod JAR](https://github.com/langyo/minecraft-mod-mcp/releases/download/v0.4.40/minecraft-mcp-1.14.4-forge-v0.4.40.jar) in the ignored `.tests/client/mods` directory. Its SHA-256 is `d7f44c8f14e66b5e316429c273a426f4ddb300957b6492dd93cfd53bf9b43ec0`.
- Launch the client with remote control enabled for that run only:

  ```powershell
  .\gradlew.bat runClient -PmcpRemoteControl=true
  ```

- After configuring the MCP server, reload or restart the agent session so its tools become available, then connect to the running game. Keep in-game observations distinct from mock-test results.

## Containerized virtual-display client

For running the Forge development client in Docker under `Xvfb` with software rendering, see the [container setup guide](docker-client.md). The scripts that drive it (main menu, navigation, input, OS input blocking, screen sizes, video and the world flow) are in [Container checks](container-checks.md).

## Verify every change

Run the check that matches what you changed, and record what you ran in the work log described in [AGENTS.md](../../AGENTS.md).

| Change                           | Check                                                                              |
|----------------------------------|------------------------------------------------------------------------------------|
| Behavior or bug fix              | Write a failing test first, then make it pass (shared `development/testing`)       |
| Any Java change                  | Run `.\gradlew.bat spotlessCheck`, then `.\gradlew.bat test`                       |
| Before finishing a code change   | Run `.\gradlew.bat pmdMain pmdTest`, then the full `.\gradlew.bat test`            |
| Build or dependency change       | Run `.\gradlew.bat build`                                                          |
| Markdown or documentation change | Re-read it and check relative links by hand; there is no lint task in this project |
| Commit                           | Follow the shared Conventional Commits page                                        |

If a command cannot be run in your environment, say so explicitly instead of reporting the result as passing.

## Working conventions at a glance

- When changing executable code, follow the test-driven workflow in `development/testing` of the shared guidance repo. It does not apply to Markdown-only changes.
- Keep classes and methods focused and simple; see `development/java`.
- Use Lombok constructor annotations rather than hand-written empty constructors; see `development/java`.
- Make the smallest change that solves the task, and keep unrelated cleanups in separate changes.
- Do not commit `.scratch/`, `.tests/`, or build output. They are ignored by `.gitignore`.
