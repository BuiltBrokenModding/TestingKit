# getRegisteredBlocks

Lists every registered block type in the global block registry with its localized properties. This lookup does not need a world position or a loaded world. Back to the [harness overview](../README.md).

## Signature

```thrift
list<BlockTypeInfo> getRegisteredBlocks()
    throws (1: HarnessFailure failure)
```

The list is ordered by registry key. On a client, names use the client's active language; on a dedicated server, they use the language available to the server.

## Result

Each list element is the same [`BlockTypeInfo`](get-registered-block.md#result) record returned by [`getRegisteredBlock(key)`](get-registered-block.md), containing the normalized `key`, localized `name`, and `translationKey`. The returned registry reflects the entries available to the current environment.

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.server.not_running` or `error.server.stopping` on a dedicated server without an available server
- `error.game.stopping`

## Example

```python
blocks = harness.getRegisteredBlocks()
stone = next(block for block in blocks if block.key == "minecraft:stone")
assert stone.translationKey == "block.minecraft.stone"
```

## Source and tests

- Registry enumeration: [`BlockCatalogInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/BlockCatalogInspector.java)
- Handler and environment routing: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java), [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Tests: [`BlockCatalogInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/BlockCatalogInspectorTest.java), [`HarnessBlockInfoTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessBlockInfoTest.java), and [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)