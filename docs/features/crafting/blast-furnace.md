# Blast furnace

Use `BlastFurnaceHelper` to assert that a blast-furnace input produces the expected item.

```java
BlastFurnaceHelper.assertBlasts(world, new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.GOLD_ORE));
```

- Helper source: [`BlastFurnaceHelper`](../../../junit/src/main/java/com/builtbroken/mc/testing/junit/helpers/BlastFurnaceHelper.java)
- Example test: [`TestBlastFurnaceHelper`](../../../junit/src/test/java/com/builtbroken/tests/example/TestBlastFurnaceHelper.java)
- [Recipe loading overview](recipes.md)