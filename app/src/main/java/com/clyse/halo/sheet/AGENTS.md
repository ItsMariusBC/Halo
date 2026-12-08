---
description: "Les quatre pages des bords (tiroir d'apps, flux, widgets, notes) : création par réflexion, gestes, R8. À lire avant de toucher une page ou ses gestes."
---

# Sheets (the four edge pages) — règles

The drawer, feed, widgets and notes are `SheetDialogFragment`s that slide in from a screen edge:

| Fragment | Default edge |
| --- | --- |
| `sheet/drawer/dialog/ApplicationsDialog.java` | bottom |
| `sheet/briefing/dialog/BriefingDialog.java` (RSS) | left |
| `sheet/widgets/dialog/WidgetsDialog.java` | right |
| `sheet/notes/dialog/NotesDialog.java` | top |

- `SheetsFocusController` owns the home-screen touch stream. It resolves the swipe direction to a `SheetType` and forwards the `MotionEvent`s to the fragment registered for that edge. The fragment's dialog comes from `SheetDialogFactory` (`sheet/behavior/{top,bottom,left,right}`), each with its own `SheetBehavior`.
- The edge-to-fragment mapping is stored in `Entry.SHEET`, keyed by the fragment's **class name**, with defaults in `SheetType`. `PageManager` lets the user add, move and remove pages and tells the launcher through `LocalBroadcastManager` (`LauncherSheets.ACTION_{ADD,MOVE,REMOVE}_SHEET`).
- Fragments are created reflectively through a public `(SheetType)` constructor. This is why `proguard-rules.txt` keeps the sheet classes and sets `-dontobfuscate`. Release builds run R8 with resource shrinking, so reflective or class-name-based code can work in debug and break in release: check `assembleRelease` when touching it.
- A new sheet has to be added to `SheetDialogFragment.IMPLEMENTATIONS`, given a default edge in `SheetType`, and kept in `proguard-rules.txt`.
- The application page has two views of the categories, chosen by the "Category bar" setting (`CategoryBarPage.ENABLED` in `Entry.DRAWER`): the grid of folders (`Categories`, the default), or `sheet/drawer/category/bar/CategoryBarPage.kt`. That page has a fixed header (category name with the wave, search button), a pager with one `CategoryGridPage` per category (a `Folder` without its own title; pages are built ahead of time when the main thread is idle, so nothing is inflated on a tap), and a bar docked at the bottom. The list sits between the header and the bar and never goes behind them. Header and bar are Compose, drawn in the `category_bar` view of `drawer.xml`, outside the dialog's `FadingEdgeLayout`, whose fades `ApplicationsDialog` turns off on this page. Swiping sideways changes category and continues to the alphabetical list past the last one. Changing the setting rebuilds the page with `LauncherSheets.ACTION_MOVE_SHEET`.
- Any clickable view that can sit inside the `SheetsFocusController` should use `SheetsFocusController.createClickTouchListener(...)` instead of `setOnClickListener`, so clicks and long presses coexist with the sheet gestures.
