# getCreativeTabs

`getCreativeTabs()` returns the active creative screen's selected tab, all registered tab identities, their Forge page numbers, and clickable bounds when they are visible. It is client-only.

## Snapshot fields

| Field | Meaning |
| --- | --- |
| `screen` | Active creative screen's simple class name (`CreativeScreen`) |
| `tabs` | Registered `ItemGroup`s in the live collection; null entries are omitted |
| `tabs[].id` | Stable `ItemGroup` translation key, for example `itemGroup.search` |
| `tabs[].name` | Localized label displayed in the tab strip |
| `tabs[].page` | Zero-based Forge page assigned to that tab |
| `tabs[].bounds` | Optional clickable rectangle in GUI-scaled coordinates; unset when the tab is not visible on the current page |
| `selectedTabId` | Stable ID of the selected tab |
| `currentPage` | Zero-based page currently displayed |
| `pageCount` | Total page count, including page zero |

The search and survival-inventory tabs remain visible on every page, so their `bounds` can be set even when `tabs[].page` differs from `currentPage`. Bounds use exclusive end coordinates, matching `ScreenBounds` elsewhere in the harness.

## Python navigation

`HarnessSteps.select_creative_tab(name)` accepts an exact stable ID or a localized name. Names are matched case-insensitively; duplicate names are ambiguous and raise `ValueError`, so use the ID in that case. The helper uses current bounds when available and clicks the live `<` or `>` page control until an off-page tab is visible; it confirms the resulting `selectedTabId` before returning.

```python
steps.select_creative_tab("itemGroup.search")
steps.select_creative_tab("Building Blocks")

snapshot = harness.getCreativeTabs()
for tab in snapshot.tabs:
    if tab.bounds is not None:
        print(tab.id, tab.name, tab.bounds)
```

The helper does not infer a tab's identity from its position in the strip. Page numbers and bounds come from the current endpoint snapshot, which also accommodates mod tabs and Forge's paged tab strip.

## Errors and limits

| Error key | Meaning |
| --- | --- |
| `error.screen.not_creative` | The active screen is not a creative screen |
| `error.screen.creative_tabs_unavailable` | Forge's selected tab/page could not be read, or its group identities are invalid |

Forge 1.14.4 keeps the selected index and active page in private screen state. If that state cannot be read, the endpoint fails with a stable error instead of guessing. The extraction is specific to the targeted 1.14.4 Forge implementation.