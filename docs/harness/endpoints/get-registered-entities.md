# getRegisteredEntities

Lists every entity type in the global entity registry with its localized properties. This lookup does not need a world or any loaded entity. Back to the [harness overview](../README.md).

## Signature

```thrift
list<EntityTypeInfo> getRegisteredEntities()
    throws (1: HarnessFailure failure)
```

The list is ordered by registry key. On a client, names use the client's active language; on a dedicated server, they use the language available to the server.

## Result

Each list element is the same [`EntityTypeInfo`](get-registered-entity.md#result) record returned by [`getRegisteredEntity(key)`](get-registered-entity.md), containing the normalized `key`, localized `name`, and `translationKey`. The returned registry reflects the entries available to the current environment.

## Errors

The call throws `HarnessFailure`, see [Harness errors](../errors.md):

- `error.server.not_running` or `error.server.stopping` on a dedicated server without an available server
- `error.game.stopping`

## Example

```python
entities = harness.getRegisteredEntities()
zombie = next(entity for entity in entities if entity.key == "minecraft:zombie")
assert zombie.translationKey == "entity.minecraft.zombie"
```

## Source and tests

- Registry enumeration: [`EntityTypeCatalogInspector`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EntityTypeCatalogInspector.java)
- Handler and environment routing: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`ForgeEnvironmentProbe`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ForgeEnvironmentProbe.java), [`ClientEntityAccess`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientEntityAccess.java)
- Tests: [`EntityTypeCatalogInspectorTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/EntityTypeCatalogInspectorTest.java), [`HarnessEntityRegistryTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEntityRegistryTest.java), and [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)