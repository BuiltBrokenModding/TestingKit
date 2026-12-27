/**
 * Apache Thrift API exposed by the live-game test harness mod.
 *
 * The Java sources are generated, never hand-edited. They are checked in under
 * src/generated/java/com/builtbroken/mc/testing/harness/thrift.
 *
 * The Gradle task `generateThrift` (a dependency of compileJava) regenerates them whenever this file changes, provided
 * the Thrift 0.19.0 compiler is available (`thrift` on the PATH, the THRIFT_COMPILER environment variable, or
 * -PthriftCompiler=<path>). Commit the regenerated output together with the change to this file. Without a compiler the
 * task is skipped and the checked-in sources are used. The equivalent manual command, from the repository root, is:
 *
 *   thrift --gen java:generated_annotations=suppress -out src/generated/java src/main/thrift/harness.thrift
 */
namespace java com.builtbroken.mc.testing.harness.thrift

service HarnessService {

    /**
     * Reports whether the game is fully loaded.
     *
     * Returns false while Forge is still loading mods (and, on the client, while the loading
     * overlay is still shown) and true once loading has completed.
     */
    bool isReady()
}
