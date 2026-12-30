# Harness Gradle setup

Add the [live-game harness](README.md) to the client run of a Forge 1.14.4 mod that uses ForgeGradle 3. First make the artifacts available, see [Getting the artifacts](../getting-started.md#getting-the-artifacts).

## Dependencies

```groovy
repositories {
    mavenLocal() // For a locally published build
    mavenCentral()
}

dependencies {
    runtimeOnly fg.deobf('com.builtbroken.modding.mc:testkit-harness-forge:<version>')
    runtimeOnly 'org.apache.thrift:libthrift:0.19.0'
}
```

* Declare `libthrift` yourself. The harness POM lists it, but in a scratch project that used `fg.deobf` it did not reach the run classpath, and the client crashed with `NoClassDefFoundError: org/apache/thrift/transport/TTransportException`.
* Use the `libthrift` version in `thriftVersion` in [`gradle.properties`](../../gradle.properties).
* The harness does not need the `testkit-forge` JUnit library.

## Client run

Add the properties to the `client` run you already have, and keep its `mods` block:

```groovy
minecraft {
    runs {
        client {
            workingDirectory project.file('.tests/client')
            property 'testkit.harness.thrift.port', project.findProperty('testkitHarnessPort') ?: '9090'
            property 'testkit.harness.block.os.input', project.findProperty('testkitBlockOsInput') ?: 'false'
            if (project.hasProperty('mcWidth')) {
                args '--width', project.property('mcWidth').toString()
            }
            if (project.hasProperty('mcHeight')) {
                args '--height', project.property('mcHeight').toString()
            }
        }
    }
}
```

| Gradle property | Passed by the Python `start_client` | Effect |
| --- | --- | --- |
| `testkitHarnessPort` | Always | Port of the harness server |
| `testkitBlockOsInput` | `true`, unless you override it | [Blocks the real mouse and keyboard](README.md#blocking-operating-system-input) |
| `mcWidth`, `mcHeight` | When the display size can be read | Game window size |

The Python helpers expect the game folder `.tests/client`. For another folder, pass `--game-directory` (or `game_directory=`). Add `.tests/` to your `.gitignore`.

## Start the game

The server starts only when the `TESTKIT_HARNESS_TOKEN` environment variable is set. The Python `start_client` sets a fresh token for you; see [Python setup](python-helpers.md#add-to-a-mod-project). To run `runClient` by hand, follow [Starting the harness](README.md#starting-the-harness).

## How this was checked

On 2026-12-30, a scratch project with ForgeGradle 3.0.197, Forge 28.2.26 and Java 8 on Windows used this dependency and these properties with a locally published snapshot. Its client reached the main menu and answered `isReady()` and `getScreen()`. The project had no mod of its own. Dedicated server runs were not checked.
