---
description: "Horloge de l'accueil : styles des secondes, morphing, date, événements et météo. À lire avant de toucher l'horloge ou ses rendus."
---

# Clock — règles

The seconds of the clock (`ui/common/StylizedClockView.java`, 24-hour mode only) are drawn by a `SecondsRenderer` from `ui/common/clock`, chosen by `SecondsStyle` (`SecondsStyle.PREFERENCE` in `Entry.CLOCK`): liquid, wave, hourglass, sand, marbles, bubbles, dots. A new style is an enum value plus a renderer; the geometry of the sand (`SandPile`) and the balls (`BallSimulation`) are plain Kotlin with unit tests. A long press on the clock opens a menu leading to `ClockDialog` (Compose inside an `ActionDialog`), which previews every style with the same renderers.

The clock also shows, each behind a switch of `ClockDialog`, the date under the time (`DateLabels`, as in "Dimanche, 29 Nov."), the coming events of the next two days under it (`ui/common/clock/ClockEvents.kt`, needs `READ_CALENDAR`) and the weather on its right. A tap opens what it lands on (`StylizedClockView.targetAt`): alarms for the time, the calendar for the date or an event, the weather panel for the weather. The weather comes from `activities/launcher/widgets/glance/extensions/weather/Weather.java`, a `GlanceDialogExtension` that `Launcher` attaches to the clock as its anchor: it fetches the forecast, tells the clock through `setOnUpdate`, and expands out of the clock when opened. The Glance block itself is gone.
