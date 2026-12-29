# Anvil

Anvil operations are not recipe-driven. `AnvilHelper` checks item mutations for repairs and renames; it is grouped with crafting guides for convenience.

```java
AnvilHelper.assertRepairs(player, expectedOutput, damagedItem, repairMaterial);
AnvilHelper.assertRenames(player, namedItem, inputItem, "My Item");
```

- Helper source: [`AnvilHelper`](../../../junit/src/main/java/com/builtbroken/mc/testing/junit/helpers/AnvilHelper.java)
- Example test: [`TestAnvilHelper`](../../../junit/src/test/java/com/builtbroken/tests/example/TestAnvilHelper.java)