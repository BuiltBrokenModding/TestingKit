# getScreen

Reports the current client screen and its inspectable child elements. Back to the [harness overview](../README.md).

## Signature

```thrift
ScreenInfo getScreen() throws (1: HarnessFailure failure)
```

Takes no arguments and is available only in a physical `CLIENT` environment. A client hosting an integrated server is also a `CLIENT`, so the endpoint remains available while a world is open. It is refused on a dedicated server with `error.endpoint.unsupported_environment`; see [getEndpoints](get-endpoints.md) and [Harness errors](../errors.md).

## ScreenInfo fields

Source: [`harness.thrift`](../../../protocol/harness.thrift).

| Field | Type | Meaning |
| --- | --- | --- |
| `screen` | `string` | Simple class name of the active screen, such as `MainMenuScreen`; empty when there is no screen |
| `elements` | `list<ScreenElement>` | Every child of the active screen, in screen order; empty when there are no children or no screen |

### ScreenElement

| Field | Type | Meaning |
| --- | --- | --- |
| `className` | `string` | Fully qualified Java class name |
| `type` | `ScreenElementType` | `WIDGET` for a Minecraft `Widget`, otherwise `COMPONENT` |
| `enabled` | `optional bool` | Present for widgets; reflects their `active` state |
| `visible` | `optional bool` | Present for widgets; reflects their `visible` state |
| `clickable` | `optional bool` | Present for widgets; true when active and visible, indicating eligibility for mouse interaction |
| `bounds` | `optional ScreenBounds` | Present for widgets; position and extent in Minecraft GUI-scaled screen coordinates |
| `properties` | `map<string, string>` | Additional component-specific values; currently empty |
| `content` | `optional ScreenElementContent` | Current content of a [supported element](#element-content) |

### ScreenElementType

| Value | Meaning |
| --- | --- |
| `COMPONENT` | Screen child that is not a Minecraft `Widget` |
| `WIDGET` | Minecraft `Widget` screen child |

Non-widget children do not expose enabled state, visibility, clickability, or bounds through `Screen.children()`, so those optional fields are unset instead of guessed. `clickable` describes active/visible eligibility; a widget's own click handler may still reject an interaction.

### ScreenBounds

| Field | Type | Meaning |
| --- | --- | --- |
| `startX` | `i32` | Left edge in GUI-scaled screen coordinates |
| `startY` | `i32` | Top edge in GUI-scaled screen coordinates |
| `endX` | `i32` | Right edge, exclusive |
| `endY` | `i32` | Bottom edge, exclusive |

Position is (`startX`, `startY`); width is `endX - startX` and height is `endY - startY`. These are Minecraft's scaled GUI coordinates, not physical framebuffer pixels.

## Element content

| `ScreenElementContent` field | Type | Meaning |
| --- | --- | --- |
| `text` | `optional string` | Text field input, button label or slider message |
| `entries` | `optional list<ScreenElementEntry>` | List entries in list order |
| `sliderValue` | `optional double` | Slider position normalized to the range `[0, 1]`; this may not be the underlying game setting |

| `ScreenElementEntry` field | Type | Meaning |
| --- | --- | --- |
| `id` | `string` | Save folder name, never a filesystem path |
| `label` | `string` | Display name, or the folder name when the display name is blank |
| `selected` | `optional bool` | True for the highlighted entry |

| Element | Content |
| --- | --- |
| `TextFieldWidget` and subclasses | `text`: the whole input, when its formatter does not mask it |
| Buttons (`AbstractButton`) | `text`: the label, empty for icon-only buttons |
| Sliders (`AbstractSlider`) | `text`: the displayed message; `sliderValue`: the normalized position in `[0, 1]` |
| World selection list (`WorldSelectionList`) | `entries`: every save matching the search box, including entries scrolled out of view |

Unset `content` means the element is unsupported, its text is withheld, or reading it failed (logged by the harness). Supported but empty content is set, with an empty `text` or `entries`. Other lists and custom mod widgets that do not extend a supported Minecraft widget are not supported.

### Text field privacy

A text field reports its text when its formatter leaves plain text unchanged apart from color. A masking formatter withholds the text, including for subclasses. Custom masking performed outside the formatter cannot be detected, so a subclass that renders masked text itself may still expose its raw input. The harness does not inspect what was typed; do not use this endpoint to inspect sensitive fields.

## What is not covered

[`ClientLoadCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientLoadCheck.java) reads the active screen's `children()`. Each child appears once, and `type` distinguishes widgets from other components. This does not enumerate every rendered element or other UI layers such as the HUD; Minecraft 1.14.4 does not expose a generic visible-layer list through the screen API.

`getScreen()` reports screen UI children, not inventory contents. Use [`getContainerSlots()`](get-container-slots.md) to inspect every slot in the active container screen's menu.

## Example

```java
ScreenInfo screen = client.getScreen();
System.out.println("Screen: " + screen.getScreen());
for (ScreenElement element : screen.getElements())
{
	System.out.println(element.getType() + " " + element.getClassName());
	if (element.isSetContent())
	{
		System.out.println(element.getContent());
	}
}
```

## Source and tests

- Handler and environment checks: [`HarnessServiceHandler`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/HarnessServiceHandler.java), [`EndpointRegistry`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/EndpointRegistry.java)
- Client extraction: [`ClientLoadCheck`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ClientLoadCheck.java), [`ScreenElementContentFactory`](../../../harness/src/main/java/com/builtbroken/mc/testing/harness/ScreenElementContentFactory.java)
- Tests: [`HarnessScreenTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessScreenTest.java), [`ClientLoadCheckTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ClientLoadCheckTest.java), [`ScreenElementContentFactoryTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/ScreenElementContentFactoryTest.java), [`HarnessEndpointsTest`](../../../harness/src/test/java/com/builtbroken/mc/testing/harness/HarnessEndpointsTest.java)