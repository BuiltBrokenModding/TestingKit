# Harness errors

A `HarnessError` says why something could not be done. It reaches a script in one of two ways:

| What happened | How it arrives |
|---|---|
| The call was refused, or a read failed | The call throws `HarnessFailure`, which names the `endpoint` and carries the `error` |
| An accepted action failed | The call returns an [`OperationResult`](endpoints/wait-for-operation.md#operation-results) with `state` `FAILED` and the `error`. Nothing is thrown |

Catching the exception alone misses the second case. Check every action result; see [Recommended usage](usage.md). A `HarnessError` has:

- `key` is a stable identifier. Match on it in scripts.
- `message` is an English sentence for people. Its wording may change.
- `details` holds values such as `ruleName` or `dimensionId`.

A read, which only fails by throwing:

```python
from harness_client import HarnessFailure, error_keys

try:
    harness.getPlayer("Steve")
except HarnessFailure as failure:
    if failure.error.key != error_keys.ERROR_PLAYER_NOT_FOUND:
        raise
```

## Keys

| Key | Meaning |
|---|---|
| `error.game.not_ready` | A state-changing call was made before the game finished loading |
| `error.game.loading_failed` | A state-changing call was made after mod loading failed |
| `error.game.stopping` | The game is shutting down |
| `error.server.not_running` | The call needs a server and none is running |
| `error.server.stopping` | The server is stopping, for example while leaving a world |
| `error.world.not_loaded` | No world is loaded for the local player |
| `error.dimension.unknown` | The dimension is not registered |
| `error.dimension.not_loaded` | The dimension is registered but not loaded |
| `error.player.not_found` | No online player matches |
| `error.entity.not_found` | No loaded entity or online player matches |
| `error.tile_entity.save_failed` | A tile entity threw while saving its NBT |
| `error.tile_entity.not_found` | There is no tile entity at the position |
| `error.chunk.not_loaded` | The chunk at the position is not loaded |
| `error.item.not_found` | The slot holds no item stack |
| `error.item.unknown` | No item is registered under the requested registry name |
| `error.block.unknown` | No block is registered under the requested registry name |
| `error.entity_type.unknown` | No entity type is registered under the requested registry name |
| `error.item.save_failed` | An item stack threw while saving its NBT |
| `error.screen.no_container` | No container screen is open |
| `error.screen.not_creative` | The active screen is not a creative screen |
| `error.screen.creative_tabs_unavailable` | Forge's selected tab/page could not be read, or its group identities are invalid |
| `error.gamerule.unknown` | The game rule is not registered |
| `error.gamerule.invalid_value` | The game rule does not accept the value |
| `error.input.no_target` | Nothing is accepting the input |
| `error.input.position_mismatch` | The cursor was not at the expected position, so nothing was pressed |
| `error.input.invalid_key` | The key, key action or modifiers are not valid |
| `error.input.invalid_button` | The mouse button is not valid |
| `error.input.invalid_scroll` | The scroll offsets are not finite |
| `error.window.unavailable` | The game window is not available |
| `error.request.invalid` | An argument is missing or out of range |
| `error.endpoint.unsupported_environment` | The endpoint does not work on this side of the game |
| `error.operation.timeout` | The game did not respond in time |
| `error.operation.cancelled` | The operation was cancelled or replaced |
| `error.operation.unknown` | The operation id is not known or has expired |
| `error.operation.capacity` | Too many operations are in progress |
| `error.internal` | Unexpected harness error; see the game log |

The keys are `ERROR_` constants in [`protocol/harness.thrift`](../../protocol/harness.thrift).
