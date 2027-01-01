# getItemStack

Reads the item stack in one slot of the menu a player has open, including its NBT. Back to the [harness overview](../README.md).

## Signature

```thrift
ItemStack getItemStack(1: ItemQuery query)
    throws (1: HarnessFailure failure)
```

## ItemQuery fields

| Field | Type | Meaning |
| --- | --- | --- |
| `slot` | `i32` | Zero-based position in the menu, the same as `ContainerSlot.index` of [getContainerSlots](get-container-slots.md) |
| `player` | `string`, optional | Player name or UUID; reads the server's copy. Unset or empty reads the local client player's copy |

The menu is the player's open container. With no screen open it is the player's inventory: `0` crafting result, `1`-`4` crafting grid, `5`-`8` armor, `9`-`35` main inventory, `36`-`44` hotbar and `45` offhand.

Reading without a player needs `CLIENT`. Reading with a player needs `LAN_SERVER` or `DEDICATED_SERVER`.

## Client and server

Use both reads to check that a stack was synced. A client only holds what the server sent it, and the server does not have to send everything it saves, such as capability data (`ForgeCaps`).

The two sides read their own open menu. The creative inventory screen uses a menu that exists only on the client, so the same `slot` can name a different stack on each side while it is open. Close the screen before comparing.

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.item.not_found`: the slot is empty. `details` holds `slot`
- `error.item.save_failed`: the stack threw while saving. `details` holds `item` and `slot`; the stack trace is in the game log
- `error.request.invalid`: the query is missing, or the menu has no such slot. For a slot past the end, `details` holds `slot` and `slotCount`
- `error.world.not_loaded`: the local player is read and there is none
- `error.player.not_found`
- `error.endpoint.unsupported_environment`, `error.server.not_running`, `error.server.stopping` or `error.game.stopping`

## Result

The result has the [ItemStack fields](get-container-slots.md#itemstack), with `nbt` set.

`nbt` is the result of calling the stack's save method, `ItemStack.write`, as [NbtTag values](get-tile-entity.md#nbt). It holds `id`, `Count`, the stack's own data under `tag` when it has any, and `ForgeCaps` when capabilities save data.

## Example

```python
from testkit_harness.ttypes import ItemQuery

# The first hotbar slot, as the server and then the client have it
server = harness.getItemStack(ItemQuery(slot=36, player="Dev"))
client = harness.getItemStack(ItemQuery(slot=36))
assert server.nbt.get("tag") == client.nbt.get("tag")
```

## Source and tests

- Stacks are read by [`ItemStackInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ItemStackInspector.java) and their NBT by [`NbtConverter`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/NbtConverter.java).
- Tests: [`ItemStackInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ItemStackInspectorTest.java) and [`HarnessItemStackTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessItemStackTest.java).
- Live check: [`check_block_interaction.py`](../../../examples/python/check_block_interaction.py).
