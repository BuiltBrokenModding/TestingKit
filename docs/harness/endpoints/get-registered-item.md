# getRegisteredItem

Reads a registered item's localized and stack properties by registry name. Back to the [harness overview](../README.md).

## Signature

```thrift
Item getRegisteredItem(1: string key)
    throws (1: HarnessFailure failure)
```

Pass the full registry name, for example `minecraft:diamond`. The lookup uses the global item registry and does not need a loaded world. On a client, the display name uses the client's active language; on a dedicated server, it uses the language available to the server.

## Result

The result is an [`Item`](get-container-slots.md#item) record. This endpoint sets `translationKey` and `maxStackSize` for every successful lookup; these fields are optional in the shared record so older or partial payloads remain readable. It contains:

- `key`: normalized registry name
- `name`: localized display name, excluding stack-specific custom names
- `translationKey`: localization key for the item type
- `maxStackSize`: largest stack the item type permits
- `maxDamage`: maximum durability, set only for damageable items

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.request.invalid`: the key is missing or malformed
- `error.item.unknown`: no item is registered under the key; `details` contains `item`
- `error.server.not_running` or `error.server.stopping` on a dedicated server without an available server
- `error.game.stopping`

## Example

```python
item = harness.getRegisteredItem("minecraft:diamond_pickaxe")
assert item.maxStackSize == 1
assert item.translationKey == "item.minecraft.diamond_pickaxe"
assert item.maxDamage == 1561
```

## Source and tests

- Registry lookup and item fields: [`ItemInfoInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ItemInfoInspector.java)
- Handler and environment routing: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java), [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Tests: [`ItemInfoInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ItemInfoInspectorTest.java) and [`HarnessItemTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessItemTest.java)