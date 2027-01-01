# getRegisteredEntity

Reads a registered entity type's registry and localized properties by registry name. This looks up the entity type, not a loaded entity instance; it does not need a world. Back to the [harness overview](../README.md).

## Signature

```thrift
EntityTypeInfo getRegisteredEntity(1: string key)
    throws (1: HarnessFailure failure)
```

Pass the full registry name, for example `minecraft:zombie`. On a client, the display name uses the client's active language; on a dedicated server, it uses the language available to the server.

## Result

The result is an `EntityTypeInfo` record containing:

- `key`: normalized registry name
- `name`: localized entity type name
- `translationKey`: localization key for the entity type

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.request.invalid`: the key is missing or malformed
- `error.entity_type.unknown`: no entity type is registered under the key; `details` contains `entityType`
- `error.server.not_running` or `error.server.stopping` on a dedicated server without an available server
- `error.game.stopping`

## Example

```python
zombie = harness.getRegisteredEntity("minecraft:zombie")
assert zombie.translationKey == "entity.minecraft.zombie"
```

## Source and tests

- Registry lookup and entity type fields: [`EntityTypeInfoInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EntityTypeInfoInspector.java)
- Handler and environment routing: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java), [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Tests: [`EntityTypeInfoInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/EntityTypeInfoInspectorTest.java) and [`HarnessEntityRegistryTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEntityRegistryTest.java)