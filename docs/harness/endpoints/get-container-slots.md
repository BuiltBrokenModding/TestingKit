# getContainerSlots

Reports every slot in the active container screen's menu. Back to the [harness overview](../README.md).

## Signature

```thrift
ContainerSlots getContainerSlots()
    throws (1: HarnessFailure failure)
```

Takes no arguments and targets the active client screen. It is available only in a physical `CLIENT` environment, including a client hosting an integrated server. On a dedicated server, the call is refused with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md) and [Harness errors](../errors.md).

## Target and slot indexes

The endpoint reads the container returned by the active `ContainerScreen.getContainer()`. It returns every entry in that container's ordered `inventorySlots` list, so a screen with a machine inventory and player inventory has one combined slot list. Each `index` is the zero-based global menu position, not an index into a backing inventory; this is verified with a dispenser menu containing both inventories in [`HarnessContainerSlotsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessContainerSlotsTest.java).

Each slot includes `bounds`, the slot's 16-by-16 interaction area in GUI-scaled screen coordinates. The top-left uses the slot's menu-relative position offset by the container screen's GUI origin; right and bottom edges are exclusive. Bounds are present for empty slots too.

If no container screen is active, the call throws `HarnessFailure` with `error.screen.no_container` instead of returning an empty slot list. Screen and container access is performed on the client thread.

The returned contents are the client's synchronized view. They are not an authoritative server-side inventory snapshot, including in remote multiplayer or integrated-server play.

## Response fields

Source: [`harness.thrift`](../../../protocol/harness.thrift).

### ContainerSlots

| Field | Type | Meaning |
| --- | --- | --- |
| `screen` | `string` | Simple class name of the screen whose container is being reported |
| `slots` | `list<ContainerSlot>` | Every menu slot in global order, including player-inventory slots |

### ContainerSlot

| Field | Type | Meaning |
| --- | --- | --- |
| `index` | `i32` | Zero-based position in the menu's ordered slot list |
| `stack` | `optional ItemStack` | Item data when occupied; unset when the slot is empty |
| `bounds` | `optional ScreenBounds` | The slot's GUI-scaled screen rectangle; present for empty and occupied slots |

### ItemStack

| Field | Type | Meaning |
| --- | --- | --- |
| `item` | `Item` | Item type's registry, localization and stack properties |
| `count` | `i32` | Number of items in the stack |
| `damage` | `optional i32` | Current damage; set together with `maxDamage` for damageable items |
| `maxDamage` | `optional i32` | Maximum damage; set together with `damage` for damageable items |
| `nbt` | `optional map<string, NbtTag>` | Never set by `getContainerSlots`; see [getItemStack](get-item-stack.md) |

### Item

| Field | Type | Meaning |
| --- | --- | --- |
| `key` | `string` | Registry name, such as `minecraft:iron_ingot` |
| `name` | `string` | Localized name of the item type, excluding stack-specific custom names |
| `translationKey` | `optional string` | Translation key used to localize the item type |
| `maxStackSize` | `optional i32` | Largest stack the item type permits |
| `maxDamage` | `optional i32` | Maximum durability; unset when the item is not damageable |

Stack NBT is not included; read one slot with [getItemStack](get-item-stack.md) to get it.

## Example

```java
ContainerSlots snapshot = client.getContainerSlots();
for (ContainerSlot slot : snapshot.getSlots())
{
	if (slot.isSetStack())
	{
		System.out.println(slot.getIndex() + ": " + slot.getStack().getItem().getKey()
				+ " x" + slot.getStack().getCount());
	}
}
```

## Source and tests

- Schema: [`harness.thrift`](../../../protocol/harness.thrift)
- Client extraction: [`ClientContainerSlotCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientContainerSlotCheck.java)
- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Tests: [`HarnessContainerSlotsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessContainerSlotsTest.java), [`HarnessContainerSlotsEndpointTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessContainerSlotsEndpointTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)