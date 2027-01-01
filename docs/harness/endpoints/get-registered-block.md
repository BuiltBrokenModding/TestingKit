# getRegisteredBlock

Reads a registered block type's localized properties by registry name. Unlike [getBlock](get-block.md), this lookup does not need a world position or a loaded world. Back to the [harness overview](../README.md).

## Signature

```thrift
BlockTypeInfo getRegisteredBlock(1: string key)
    throws (1: HarnessFailure failure)
```

Pass the full registry name, for example `minecraft:stone`. On a client, the display name uses the client's active language; on a dedicated server, it uses the language available to the server.

## Result

The result is a `BlockTypeInfo` record containing:

- `key`: normalized registry name
- `name`: localized block name
- `translationKey`: localization key for the block type

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.request.invalid`: the key is missing or malformed
- `error.block.unknown`: no block is registered under the key; `details` contains `block`
- `error.server.not_running` or `error.server.stopping` on a dedicated server without an available server
- `error.game.stopping`

## Example

```python
block = harness.getRegisteredBlock("minecraft:stone")
assert block.translationKey == "block.minecraft.stone"
```

## Source and tests

- Registry lookup and block fields: [`BlockTypeInfoInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/BlockTypeInfoInspector.java)
- Handler and environment routing: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java), [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Tests: [`BlockTypeInfoInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/BlockTypeInfoInspectorTest.java), [`HarnessBlockInfoTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessBlockInfoTest.java), and [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)