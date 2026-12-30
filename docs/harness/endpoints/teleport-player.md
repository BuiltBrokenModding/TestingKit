# teleportPlayer

Moves a player to a position in their current dimension, keeping their look angles. Back to the [harness overview](../README.md).

## Signature

```thrift
PlayerInfo teleportPlayer(1: Vec3d position, 2: string player)
    throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)
```

## Arguments

- `position` is where the player's feet go. All values must be finite, with `x` and `z` within 30,000,000 blocks of the origin.
- `player` is a name or UUID of an online player. Empty means the local player of a client hosting an integrated server.

The server does the move, so the call needs `LAN_SERVER` or `DEDICATED_SERVER`. A client connected to someone else's server cannot teleport through its own harness.

## Behavior

- The player is woken and dismounted, and their momentum and fall distance are cleared.
- The destination is not checked for blocks.
- The result is the player as the server sees them after the move, as a [PlayerInfo](get-player.md#playerinfo-fields).
- For the local player the call also waits, for up to 5 seconds, until the client has moved. For a named player, their client may move slightly after the call returns.
- Teleporting between dimensions is not supported.

`InvalidWorldRequest` means the position is not valid or no online player matches; nothing is moved.

## Example

```python
from testkit_harness.ttypes import Vec3d

moved = harness.teleportPlayer(Vec3d(10.5, 4.0, -3.5), "")
print(moved.entity.position)
```

With the Python wheel, import `Vec3d` from `builtbroken_testkit.client.testkit_harness.ttypes`.

## Source and tests

- Server move: [`ServerEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ServerEntityAccess.java)
- Waiting for the client: [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Endpoint and Thrift tests: [`HarnessPlayerTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessPlayerTest.java)
- Live integrated-server check: [`check_container_world.py`](../../../examples/python/check_container_world.py). A dedicated server has not been checked live.
