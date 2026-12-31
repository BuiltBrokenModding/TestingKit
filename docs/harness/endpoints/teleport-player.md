# teleportPlayer

Moves a player to a position in their current dimension, keeping their look angles. Back to the [harness overview](../README.md).

## Signature

```thrift
OperationResult teleportPlayer(1: Vec3d position, 2: string player, 3: i32 waitMillis)
    throws (1: HarnessFailure failure)
```

## Arguments

- `position` is where the player's feet go. All values must be finite, with `x` and `z` within 30,000,000 blocks of the origin.
- `player` is a name or UUID of an online player. Empty means the local player of a client hosting an integrated server.
- `waitMillis` is described in [operation results](wait-for-operation.md#operation-results).

The server does the move, so the call needs `LAN_SERVER` or `DEDICATED_SERVER`. A client connected to someone else's server cannot teleport through its own harness.

## Behavior

- The player is woken and dismounted, and their momentum and fall distance are cleared.
- The destination is not checked for blocks.
- The payload is `player`, the player as the server sees them after the move, as a [PlayerInfo](get-player.md#playerinfo-fields).
- For the local player the operation succeeds only once the client has moved too. For a named player, their client may move slightly after the operation succeeds.
- Teleporting between dimensions is not supported.

## Errors

Besides the [common keys](wait-for-operation.md#errors), the call throws `HarnessFailure` with:

- `error.request.invalid`: the position is not valid
- `error.world.not_loaded`: `player` is empty and there is no local player
- `error.server.not_running` or `error.server.stopping`

A `FAILED` result has one of:

- `error.player.not_found`: no online player matches (`details.player`); nothing is moved
- `error.operation.timeout`: the client did not follow within 5 seconds. **The server has moved the player.**

## Example

```python
from harness_client import ACTION_WAIT_MILLIS, require_success
from testkit_harness.ttypes import Vec3d

result = harness.teleportPlayer(Vec3d(10.5, 4.0, -3.5), "", ACTION_WAIT_MILLIS)
moved = require_success(result, "teleportPlayer").player
print(moved.entity.position)
```

With the Python wheel, import from `builtbroken_testkit.client.harness_client` and `builtbroken_testkit.client.testkit_harness.ttypes`.

## Source and tests

- Server move: [`ServerEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ServerEntityAccess.java)
- Waiting for the client: [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Endpoint and Thrift tests: [`HarnessPlayerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessPlayerTest.java)
- Live integrated-server check: [`check_container_world.py`](../../../examples/python/check_container_world.py). A dedicated server has not been checked live.
