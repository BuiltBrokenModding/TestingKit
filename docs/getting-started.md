# Getting started

Built Broken Modding TestKit is a Java test utility library for Minecraft Forge 1.14.4 mod workspaces. The project version is the `version` value in [`gradle.properties`](../gradle.properties); see the [change log](../CHANGELOG.md) for what each version added.

| Part | What it is for | How a mod workspace gets it | Setup |
| --- | --- | --- | --- |
| `testkit-forge` | JUnit helpers | Gradle dependency | This page |
| `testkit-harness-forge` | Mod that lets scripts drive a running game | Gradle dependency | [Harness Gradle setup](harness/gradle-setup.md) |
| Python client and helpers | Scripts that talk to the harness | Gradle-unpacked zip or `pip` | [Python setup](harness/python-helpers.md#add-to-a-mod-project) |

The Maven group is `com.builtbroken.modding.mc`.

The published POM intentionally omits ForgeGradle's workspace-mapped Forge dependency; consuming projects must provide a compatible Forge 1.14.4 development environment.

## Requirements

* Java 8. Minecraft 1.14.4 with ForgeGradle 3 requires Gradle 4.10.3 to run on a Java 8 JDK.
* A Forge 1.14.4 mod workspace that uses ForgeGradle (`fg.deobf` is used to remap the dependency).
* JUnit 5. The library does not bring a test framework with it, and its error handler is designed for `Assertions::fail`.
* Mockito is optional. It is only needed if you want to wrap worlds or players in spies with `TestManager.withWorldWrapper` or `withPlayerWrapper`.

You do not need your own access transformer for the library. The jar declares its access transformer (`MJU_at.cfg`) in its manifest through the `FMLAT` attribute, and Forge applies it when the jar is on the classpath.

## Getting the artifacts

As of 2026-12-30, Maven Central has no `testkit-forge` or `testkit-harness-forge` artifacts. Until a release is published there, build them from a checkout of this repository with a Java 8 JDK. For a downstream check, publish a uniquely versioned local snapshot:

```powershell
git clone https://github.com/BuiltBrokenModding/TestingKit.git
cd TestingKit
.\gradlew.bat publishAllLocalArtifacts -Psnapshot=true
```

Copy the `Snapshot version` printed by Gradle into the consumer project's dependencies. This publishes both Java artifacts and the harness Python ZIP to your local Maven cache, which the consumer reads through `mavenLocal()`. The same command builds and smoke-tests the Python wheel under `build/distributions`; the wheel is not published to Maven Local. See [Publish locally](#publish-locally) for the downstream verification steps.

## Adding the JUnit library

Add this to the `build.gradle` of your mod:

```groovy
repositories {
    // Keep your existing repositories here.

    mavenLocal() // For a locally published build
    mavenCentral()
}

dependencies {
    testImplementation fg.deobf('com.builtbroken.modding.mc:testkit-forge:<version>')

    testImplementation 'org.junit.jupiter:junit-jupiter-api:5.8.2'
    testImplementation 'org.junit.jupiter:junit-jupiter-params:5.8.2'
    testRuntimeOnly 'org.junit.jupiter:junit-jupiter-engine:5.8.2'
}

test {
    useJUnitPlatform()
    workingDir = project.file('.tests/junit') // The fake server writes files here
    doFirst { workingDir.mkdirs() }
}
```

Replace `<version>` with the version you published, for example the one shown in `gradle.properties`.

The [live-game harness](harness/README.md) is a separate artifact and is not needed for JUnit tests. See [Harness Gradle setup](harness/gradle-setup.md).

## Your first test

Each test class normally owns one `TestManager`. It creates the fake server, worlds, and players the first time a test asks for them, and cleans them up afterwards:

```java
class TestMyFeature
{
    private static final TestManager testManager = new TestManager("my-feature", Assertions::fail);

    private ServerWorld world;
    private TestPlayer player;

    @BeforeEach
    void setUp()
    {
        world = testManager.getWorld(0);
        player = testManager.getPlayer(0, null);
    }

    @AfterEach
    void cleanup()
    {
        testManager.cleanupBetweenTests();
    }

    @AfterAll
    static void tearDown()
    {
        testManager.tearDownTest();
    }
}
```

* `cleanupBetweenTests()` resets players and discards worlds after each test while keeping the server running.
* `tearDownTest()` additionally disposes the server and should be called once after the last test.
* `Assertions::fail` is passed as the error handler so that failures inside the fake server fail the test instead of being swallowed.

The [test environment guide](features/test-environment.md) explains the lifecycle, the fake world and player, and the stubbed behavior in detail. For complete working tests, see [`TestCrafting`](../junit/src/test/java/com/builtbroken/tests/example/TestCrafting.java) and the [recipe testing guide](features/crafting/recipes.md).

## Running tests

Gradle's `test` task runs the JUnit Platform. The fake server and worlds write files relative to the test working directory, which the `test` block above sets to `.tests/junit`. Add `.tests/` to your `.gitignore`.

Run the tests with the Java 8 JDK:

```powershell
.\gradlew.bat test
```

## Publish locally

For downstream development, publish a unique snapshot to the local Maven cache from this repository's root, using the Java 8 JDK required by the wrapper:

```powershell
.\gradlew.bat publishAllLocalArtifacts -Psnapshot=true
```

Each invocation creates a distinct, sortable UTC-timestamped SemVer prerelease version and prints it as `Snapshot version`. Use that exact value in the downstream project; this avoids confusing the new build with a previously cached artifact. The root `publishAllLocalArtifacts` task publishes both module publications to Maven Local and builds and smoke-tests the Python wheel:

* `com.builtbroken.modding.mc:testkit-forge`: the JUnit library, sources, and Javadoc.
* `com.builtbroken.modding.mc:testkit-harness-forge`: the harness JAR, sources, Javadoc, and Python helpers ZIP with the `python` classifier.

The wheel is written to `build/distributions` and is not published to Maven Local. Its version comes from `gradle.properties`; `-Psnapshot=true` only changes the Maven publication versions.

[`build-local.bat`](../build-local.bat) also publishes a snapshot: it runs a clean build, then `publishToMavenLocal` with `-Psnapshot=true`.

In the downstream ForgeGradle project, make the local Maven cache available and use the printed version for the module being tested:

```groovy
repositories {
    mavenLocal()
    mavenCentral()
}

dependencies {
    testImplementation fg.deobf('com.builtbroken.modding.mc:testkit-forge:<snapshot-version>')
    // Include when testing the live-game harness:
    runtimeOnly fg.deobf('com.builtbroken.modding.mc:testkit-harness-forge:<snapshot-version>')
}
```

Run the relevant test or client task from the downstream project to check that Gradle resolves and uses the local publication. The harness requires an explicit Thrift runtime dependency in ForgeGradle consumers; see [Harness Gradle setup](harness/gradle-setup.md) for its version and client configuration.

The Python ZIP is included in the harness Maven publication, so there is no separate Maven upload step. To use it from the downstream project, request the `python` classifier and unpack it as described in [Python helpers for client checks](harness/python-helpers.md#pull-in-with-gradle). The aggregate task runs the wheel smoke check. To run that check by itself:

```powershell
python scripts\smoke_python_package.py --wheel-dir build\distributions
```

For a non-snapshot local publication, omit `-Psnapshot=true` to use the version from `gradle.properties`; pass `-Psnapshot=false` to explicitly disable snapshot mode.

## Publish to a hosted Maven repository

```powershell
$env:MAVEN_REPOSITORY_URL = 'https://your-maven-repository/repository/releases'
$env:MAVEN_USERNAME = 'your-username'
$env:MAVEN_PASSWORD = 'your-password'
.\gradlew.bat publish
```

Release versions are signed when published; see [signing and verification](developer-signing.md). Snapshot versions are not signed.

Each module publishes its main jar, sources jar, and Javadoc jar; the harness publication also includes the Python helpers ZIP with the `python` classifier.
