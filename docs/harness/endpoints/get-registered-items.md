# getRegisteredItems

Lists every item in the global item registry with its localized and stack properties. Back to the [harness overview](../README.md).

## Signature

```thrift
list<Item> getRegisteredItems()
    throws (1: HarnessFailure failure)
```

The list is ordered by registry key. The lookup needs no loaded world. On a client, names use the client's active language; on a dedicated server, they use the language available to the server.

## Result

Each list element is the same [`Item`](get-container-slots.md#item) record returned by [`getRegisteredItem(key)`](get-registered-item.md), including the normalized `key`, localized `name`, `translationKey`, `maxStackSize`, and `maxDamage` when the item is damageable. The returned registry reflects the entries available to the current environment.

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.server.not_running` or `error.server.stopping` on a dedicated server without an available server
- `error.game.stopping`

## Example

```python
items = harness.getRegisteredItems()
diamond = next(item for item in items if item.key == "minecraft:diamond")
assert diamond.maxStackSize == 64
```

## Source and tests

- Registry enumeration: [`ItemCatalogInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ItemCatalogInspector.java)
- Handler and environment routing: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java), [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Tests: [`ItemCatalogInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ItemCatalogInspectorTest.java) and [`HarnessItemTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessItemTest.java)