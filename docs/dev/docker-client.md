# Containerized virtual-display client and harness

This optional Docker setup launches the regular Forge development client under `Xvfb` with Mesa software rendering. Minecraft still renders frames, but no physical display is required. The container uses this project's own `testkit_harness` mod and Apache Thrift server; it does not install or rely on Minecraft Mod MCP. This is separate from the fast JUnit fake-world tests and does not replace them.

## Requirements

- Docker Engine or Docker Desktop with the Compose plugin (Podman also works; see the note at the end)
- At least 6 GiB of memory available to the container engine. The client used about 3.2 GB while idle at the main menu, and Gradle's first-run setup was killed by the out-of-memory killer on a 3.7 GiB Podman VM
- Outbound network access for the initial image build and first Gradle/game launch
- A free host port `9090`

## Build and launch

In PowerShell, start the client:

```powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
try {
    $rng.GetBytes($bytes)
    $env:TESTKIT_HARNESS_TOKEN = [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
} finally {
    $rng.Dispose()
    [Array]::Clear($bytes, 0, $bytes.Length)
}
docker compose up --build
```

This creates a fresh 256-bit token outside the server and exports it only to the current PowerShell process tree. Compose requires and passes `TESTKIT_HARNESS_TOKEN` to the game container; a host-side client must receive the same value through its environment. To run that client from this PowerShell session, add `--detach` to the Compose command so the shell remains available. Do not print the token or run commands that display resolved Compose configuration; anyone with access to the Docker daemon can inspect container environment variables. The first run downloads ForgeGradle dependencies and Minecraft assets and may take several minutes. Compose keeps the Gradle cache in a named volume and mounts three host folders (see [Volumes](#volumes)). Without `--detach`, the client runs in the foreground; press `Ctrl+C` to stop it.

The harness Thrift server is available from the host at `127.0.0.1:9090`. In the container it binds to all interfaces so Docker's port forwarding can reach it; Compose publishes it only on host loopback. The server does not create or persist the token. The token is sent in cleartext over plain TCP and does not encrypt traffic, so keep the published port on host loopback and do not expose it on a public interface.

Connect with a Thrift client generated from [`harness.thrift`](../../src/main/thrift/harness.thrift). The [harness guide](../harness/README.md#making-calls) includes Java and Python client examples and describes every endpoint. The harness in the container supports the same calls as on a desktop: reading readiness, status and the screen tree, moving the cursor, clicking, key presses, typed text, window focus and screenshots.

Treat this as a real-client cross-check, not as an automated replacement for the JUnit suite. Use a disposable test instance rather than a valuable world save. The ready-made scripts that drive the container are described in [Container checks](container-checks.md).

## Environment variables

Set these with `--env` on `podman run` or `docker run`. They only affect the container's start command.

| Variable | Default | Effect |
| --- | --- | --- |
| `TESTKIT_HARNESS_TOKEN` | none, required | Launch token that clients must send first |
| `TESTKIT_SCREEN_WIDTH`, `TESTKIT_SCREEN_HEIGHT` | `1280`, `720` | Size of the virtual display |
| `TESTKIT_WINDOW_WIDTH`, `TESTKIT_WINDOW_HEIGHT` | the display size | Size of the game window, passed to `runClient` as `-PmcWidth` and `-PmcHeight` |
| `TESTKIT_BLOCK_OS_INPUT` | `false` | Passed as `-PtestkitBlockOsInput`; see [Blocking operating system input](../harness/README.md#blocking-operating-system-input) |

Xvfb runs on display `:99` with access control off, so `xdotool` and `ffmpeg -f x11grab -i :99` work inside the container through `exec` (set `DISPLAY=:99`). At start, `scripts/container-entrypoint.sh` applies the overrides folder (see below) and then, when `.tests/client/options.txt` still does not exist, writes `tutorialStep:none` and `pauseOnLostFocus:false` to it.

## Volumes

Everything the container writes lives inside the container unless it is mounted, and `rm` deletes it. A mounted host folder is written as the data is produced, so it survives a crashed, killed or out-of-memory container. All of these mounts are optional.

| Container path | Purpose | Notes |
| --- | --- | --- |
| `/artifacts` | Outputs of the run: video, and the folder the check scripts save screenshots, reports and the container log to | `ffmpeg` writes the video straight here as a fragmented MP4 with a keyframe each second, so a recording cut short by a crash is readable up to the last second |
| `/workspace/.tests/client` | The game's own folder: `logs/latest.log`, `logs/debug.log`, `crash-reports/`, `saves/`, `options.txt`, `config/`, `mods/` | The check scripts mount `<output>/game` here. Without this mount the game's logs and crash reports are deleted with the container |
| `/overrides` | Input files copied over the game folder before the game starts: `options.txt`, `config/`, `mods/`, `saves/`, `servers.dat` | Mount it read-only (`:ro`, or `:ro,z` on SELinux hosts). It is copied, not linked, so the game cannot change your source files. Starting from prepared settings and worlds removes setup clicks from a test |
| `/home/minecraft/.gradle` | Gradle and Minecraft downloads | A named volume, `testkit-gradle-cache`, shared by every container |

The check scripts set the first three up through `start_container(overrides=...)` or `--overrides FOLDER`; see [Container checks](container-checks.md#volumes-and-overrides). With plain `podman run`:

```powershell
podman run --detach --init --publish 127.0.0.1:9090:9090 --env TESTKIT_HARNESS_TOKEN `
    --volume "$PWD\.tests\run1:/artifacts:z" `
    --volume "$PWD\.tests\run1\game:/workspace/.tests/client:z" `
    --volume "$PWD\my-overrides:/overrides:ro,z" `
    testkit-harness
```

The game user inside the image is uid 10001, not you. On Windows and macOS engines the mounted folders are writable as they are. On Linux:

- Create the host folders and make them writable by that user before the run, for example `mkdir -p .tests/run1/game && chmod 777 .tests/run1 .tests/run1/game`. `start_container()` does this itself.
- Files and folders the container creates are owned by that uid (a subordinate uid under rootless Podman), but the entrypoint sets `umask 0000` and opens what is already there, so folders are `777` and files `666`. You can read, change, rename and delete them without `sudo`. Changing their owner or mode still needs `sudo`.
- This also lets every other local user change them. Keep the output folders under a directory only you can enter if the machine is shared.
- A command you run through `exec` does not inherit that umask. To write into a mounted folder, start it with `sh -c 'umask 0; ...'`, as the video recording does.
- SELinux hosts such as Fedora also need each host folder labelled for containers, or the game cannot read or write it even when it is `777`. `start_container()` (`:z`) and `compose.yaml` (`selinux: z`) do this; add `:z` yourself to your own `--volume` options. Other hosts ignore it.
- The label is written onto the host folder and everything in it, including the overrides folder, and stays after the run. Mount only folders made for the container, never your home or a system folder. `z` is the label every container may share; `Z` would limit a folder to one container.

## Implementation notes

- `Dockerfile` installs `Xvfb`, `xauth`, Mesa, and the Linux libraries used by the Minecraft client, plus `xdotool` (operating system level input), `ffmpeg` (video and display capture) and `x11-utils`. `llvmpipe` forces CPU-based software rendering.
- `.dockerignore` leaves local run data (including `.tests`), Gradle caches, IDE configuration, and scratch files out of the build context, so local desktop runs cannot leak settings or worlds into the image.
- `compose.yaml` requires the launcher-supplied token environment variable, keeps the Gradle cache in a named volume, mounts the game, artifact and overrides folders from `.tests/container` (change the locations with `TESTKIT_GAME_DIR`, `TESTKIT_ARTIFACTS_DIR` and `TESTKIT_OVERRIDES_DIR`), and binds the Thrift port to host loopback only. The three folders use the long `type: bind` syntax because podman-compose splits the short `host:container` form at every colon and fails on Windows paths such as `C:\...`. Create those three folders before the first run; on a Linux host Docker would otherwise create them owned by root, which the game cannot write to. Make the game and artifact folders writable as described in [Volumes](#volumes).
- The client run configuration sets `testkit.harness.thrift.bind` to `0.0.0.0` only for this container; ordinary project launches bind to loopback by default.

The image was built and tested with Podman 6.2.0 (Hyper-V machine with 8 CPUs and 10 GiB of memory) using `podman build` and `podman run` with the same `Dockerfile` and a published loopback port; the full check suite is described in [Container checks](container-checks.md). `compose.yaml` was also run with podman-compose 1.6.0 (`podman compose up --build --detach`) with the three folder variables pointing at a fresh folder under `.tests`: the main menu, navigation, input, video and world checks passed against that container ([how](container-checks.md#checks-against-a-compose-container)), and the screenshots, video, `container.log` and game folder were on the host, and still there after `podman compose down`. A second run with `TESTKIT_OVERRIDES_DIR` set delivered `options.txt` and a config file into the game. Docker and Docker Compose were not installed on that machine, so they are untested; the default folders under `.tests/container` were not exercised either. Bind mounts of Windows folders, the overrides copy, and recovery of a video and logs after a force-removed container were also tested with `podman run`. A connection with a wrong token is closed with no response. The log shows a harmless OpenAL/ALSA error because the container has no audio device; Minecraft turns sound off and continues.

On a Podman machine, raise the VM memory first, for example `podman machine set --memory 10240` while the machine is stopped. Run `podman compose` in place of `docker compose`; it needs a compose provider, for example `python -m pip install --user podman-compose`. Confirm the setup on your CI engine before relying on it there.