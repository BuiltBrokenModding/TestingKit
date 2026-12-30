# TestKit Game View (experimental)

An IntelliJ plugin that runs a Minecraft development client inside a tool window. It moves the game's own window into the IDE, so no frames are copied or replayed. It does not use the harness mod.

Windows only. Needs IntelliJ 2026.3 or newer.

## Build and install

This is a standalone Gradle build, separate from the root project. Run Gradle with a JDK 25 runtime, such as the IDE's `jbr` folder, from `ide-plugin`:

```powershell
$env:JAVA_HOME = '<IDE install folder>\jbr'
.\gradlew.bat spotlessCheck test buildPlugin '-PideaPath=<IDE install folder>'
```

Without `ideaPath`, Gradle downloads the IDE to build against.

Install the zip from `build\distributions` with **Settings | Plugins | Install Plugin from Disk**, or start a sandbox IDE with `.\gradlew.bat runIde`.

## Use

Open a Forge mod project, then open the **Minecraft** tool window.

| Control        | Does                                                                                    |
|----------------|-----------------------------------------------------------------------------------------|
| Gradle task    | The task that starts the client, `runClient` by default. It is remembered per project.  |
| Launch         | Runs the project's `gradlew.bat`, shows its output, and embeds the game window.         |
| Stop           | Ends the launched process and the game.                                                 |
| Attach running | Embeds a game that was started elsewhere.                                               |
| Pop out        | Returns the game to a normal desktop window.                                            |

The game window is recognised by its GLFW window class and a title starting with `Minecraft`.

## How it works

The game window is made a child of an AWT canvas with the Win32 `SetParent` function, called through Java's foreign function API. Hiding the tool window moves the game out and hides it, because destroying the canvas would otherwise destroy the game window too.

## Verification status

Checked with the preview window below and this repository's client: the game window is embedded without decorations, follows resizes, stays responsive, and returns to a normal window when the host closes.

Not yet checked, and needing someone at the screen:

- The game drawing correctly while embedded.
- Mouse and keyboard input, especially the cursor capture used for looking around. GLFW decides whether to capture the cursor from the active top-level window, which is the IDE while the game is embedded, so capture may need a click away and back, or a fix.
- The tool window inside an IDE: launch, console, hiding, and docking modes.
- Fullscreen (F11) while embedded, and monitors with different scaling.

## Preview without an IDE

Start a client, then run:

```powershell
.\gradlew.bat preview '-PideaPath=<IDE install folder>'
```
