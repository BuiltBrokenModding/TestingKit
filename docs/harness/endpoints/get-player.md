# getPlayer

Reads one player: everything [getEntity](get-entity.md) returns, plus player-only details. Back to the [harness overview](../README.md).

## Signature

```thrift
PlayerInfo getPlayer(1: string player)
    throws (1: EndpointUnavailable unavailable, 2: InvalidWorldRequest invalidRequest)
```

`player` is a name or UUID and is resolved as in [getEntity](get-entity.md#choosing-the-entity): empty means the local client player, anything else is read from the server. Only online players match.

## PlayerInfo fields

| Field | Type | Meaning |
| --- | --- | --- |
| `entity` | `EntityInfo` | [Basic entity state](get-entity.md#entityinfo-fields), including `position` |
| `name` | `string` | Account name |
| `gameMode` | `string` | `survival`, `creative`, `adventure` or `spectator` |
| `foodLevel` | `i32` | Food points |
| `saturation` | `double` | Food saturation |
| `experienceLevel` | `i32` | Experience level |
| `selectedSlot` | `i32` | Selected hotbar slot, `0` to `8` |
| `flying` | `bool` | Whether the player is flying |

## Example

```python
local = harness.getPlayer("")
same_player = harness.getPlayer(local.name)
print(local.gameMode, local.entity.position)
```

## Source and tests

See [getEntity](get-entity.md#source-and-tests). Player fields are copied in [`EntityInfoFactory`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EntityInfoFactory.java).
