# TestKit Game View (experimental)

An IntelliJ plugin that runs a Minecraft development client inside a tool window or editor tab. It moves the game's own window into the IDE, so no frames are copied or replayed. It does not use the harness mod.

Windows only. Needs IntelliJ 2026.3 or newer.

## Build

This is a standalone Gradle build, separate from the root project. Run Gradle with a JDK 25 runtime, such as the IDE's `jbr` folder, from `ide-plugin`:

```powershell
$env:JAVA_HOME = '<IDE install folder>\jbr'
.\gradlew.bat spotlessCheck test buildPlugin '-PideaPath=<IDE install folder>'
```

Without `ideaPath`, Gradle downloads the IDE to build against.

The build writes the plugin to `build\distributions\testkit-game-view-<version>.zip`. To try it without installing it, start a sandbox IDE with `.\gradlew.bat runIde`.

Each build is a snapshot by default: `<version>` is the `version` in [`build.gradle`](build.gradle) followed by `-SNAPSHOT.` and the UTC build time, such as `0.1.0-SNAPSHOT.20261230T175100123`. Gradle prints it as `Snapshot version`. Add `'-Psnapshot=false'` to build the plain `version`.

## Install from disk

The IDE must be build 263 (2026.3) or newer; **Help | About** shows the build number.

1. [Build](#build) the plugin.
2. In the IDE, open **Settings | Plugins**.
3. Click the gear icon and choose **Install Plugin from Disk**.
4. Select the zip in `ide-plugin\build\distributions`. Do not unzip it. Earlier builds stay in that folder until you run `clean`, so pick the newest timestamp.
5. Apply the change, and restart the IDE if it asks.
6. Open a Forge mod project. The **Minecraft** tool window is on the right side.

To update the plugin, build it again, repeat steps 2 to 5 with the new zip, and restart the IDE. To remove it, select **TestKit Game View** on the **Installed** tab of **Settings | Plugins** and uninstall it.

Source for the IDE menus: [Install plugin from disk](https://www.jetbrains.com/help/idea/managing-plugins.html#install_plugin_from_disk) in the IntelliJ IDEA help.

## Use

Open a Forge mod project, then open the **Minecraft** tool window.

| Control        | Does                                                                                        |
|----------------|---------------------------------------------------------------------------------------------|
| Run            | The IntelliJ run configuration that starts the client. It is remembered per project.        |
| Launch         | Runs that configuration, shows its output, and embeds the game window.                      |
| Stop           | Asks the game to close, as described in [Stopping the game](#stopping-the-game).            |
| Size           | The game's resolution, described in [Screen size](#screen-size). Remembered per project.    |
| Open in        | Shows the view in the tool window or in an editor tab in the centre. Remembered per project. |
| ⋮ (More)       | A menu with the two actions below.                                                          |
| Attach running | Embeds a game that was started elsewhere.                                                   |
| Pop out        | Returns the game to a normal desktop window.                                                |
| Dock back      | Replaces **Pop out** while a popped out game is running, and embeds it again.               |

The game area is black while no game is embedded.

The controls wrap onto more rows when the view is narrow.

Until you choose a run configuration, the view picks one named `runClient`, then one with `client` in its name, then the one selected in the IDE. Running or debugging the chosen configuration with the IDE's own buttons also embeds the game, if the view is on screen at that time.

With **Open in** set to **Editor tab**, the **Minecraft** tool window has buttons to show the tab or move the view back. Closing the tab, or switching to another one, hides the game without stopping it.

The game window is recognised by its GLFW window class and a title starting with `Minecraft`.

### Screen size

**Auto**, the default, makes the game fill the view. The other choices give the game a fixed resolution in physical pixels, whatever the display scaling is: 854 × 480, 1280 × 720, 1280 × 800, 1366 × 768, 1440 × 900, 1600 × 900, 1920 × 1080, 2560 × 1440 and 3840 × 2160.

A size smaller than the view is centred on black. A size larger than the view gets scrollbars. A popped out game keeps the chosen size.

There is no zoom. The view holds the game's real window, and changing that window's size changes the resolution the game renders at instead of scaling its picture. Zooming out would need code inside the game that renders at one size and draws at another, and translates the mouse position to match.

### Stopping the game

**Stop** sends the game window the same close request as its close button, so the game saves and exits by itself and a Gradle run finishes without an error. Press **Stop** again to kill the process, for example when the game hangs. It is also killed straight away if the game has no window yet.

The IDE's own stop button, in the **Run** tool window, does not ask the game to close first. It ends the process, and Gradle can then report the run task as failed with `finished with non-zero exit value 1`.

## How it works

The game window is made a child of an AWT canvas with the Win32 `SetParent` function, called through Java's foreign function API. Hiding the view moves the game out and hides it, because destroying the canvas would otherwise destroy the game window too.

## Verification status

Checked with the preview window below and this repository's client: the game window is embedded without decorations, follows resizes, stays responsive, and returns to a normal window when the host closes.

Checked by hand in the IDE tool window: the game draws, menu buttons work, a world loads, and resizing works but is choppy.

Not yet checked, and needing someone at the screen:

- Keyboard input and mouse-look, especially the cursor capture used for looking around. GLFW decides whether to capture the cursor from the active top-level window, which is the IDE while the game is embedded, so capture may need a click away and back, or a fix.
- Launching from a run configuration and its console output, especially for Gradle run configurations.
- That **Stop** saves the world and the run finishes without an error, and that a second press kills a hung game.
- The editor tab: moving between it and the tool window, switching tabs, and closing it.
- **Pop out** and **Dock back**, and that the game area turns black before launch and after **Stop**.
- Whether resizing is smoother now that the game follows each resize event.
- Fixed screen sizes: the centring, the black margins, scrolling and clicking in a scrolled game, including with display scaling.
- Fullscreen (F11) while embedded, and monitors with different scaling.

## Preview without an IDE

Start a client, then run:

```powershell
.\gradlew.bat preview '-PideaPath=<IDE install folder>'
```
