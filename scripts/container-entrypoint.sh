#!/bin/sh
# Container start-up: apply the overrides folder, seed default options, then run the Forge client on a virtual display.
#
# /overrides (optional, mount it read-only) is copied over the game folder before the game starts, so a test can bring
# its own options.txt, config/, mods/, saves/, servers.dat and so on. When no options.txt exists after that, one is
# seeded that hides the tutorial hints and keeps the game running when its window has no focus.
#
# The game runs as a different user than the host's, so every folder and file is left open to all users: the host can
# then change and delete what appears in the mounted folders.
set -eu

umask 0000
client=.tests/client
mkdir -p "$client"

if [ -d /overrides ] && [ -n "$(ls -A /overrides)" ]; then
	echo "[testkit] applying overrides from /overrides"
	cp -R /overrides/. "$client"/
fi

# Copied overrides keep their source permissions, and an earlier run may have left closed files behind. Files owned by
# someone else and some mounts (Windows) refuse chmod, which is fine.
chmod -R a+rwX "$client" /artifacts 2>/dev/null || true

if [ ! -f "$client/options.txt" ]; then
	printf 'tutorialStep:none\npauseOnLostFocus:false\n' > "$client/options.txt"
fi

exec xvfb-run -n 99 -s "-screen 0 ${TESTKIT_SCREEN_WIDTH}x${TESTKIT_SCREEN_HEIGHT}x24 -ac" \
	java -classpath gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain runClient \
	-PtestkitHarnessBind=0.0.0.0 \
	-PmcWidth="${TESTKIT_WINDOW_WIDTH:-$TESTKIT_SCREEN_WIDTH}" \
	-PmcHeight="${TESTKIT_WINDOW_HEIGHT:-$TESTKIT_SCREEN_HEIGHT}" \
	-PtestkitBlockOsInput="${TESTKIT_BLOCK_OS_INPUT}"
