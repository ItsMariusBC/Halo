---
description: "Préférences de Halo : fichiers Entry, clés, et migration des anciens noms Stario. À lire avant d'ajouter un réglage ou de toucher à la migration."
---

# Preferences — règles

Every `SharedPreferences` file is named by the `preferences/Entry.java` enum. Use `halo.getSharedPreferences(Entry.X)` or `(Entry.X, subName)`; `getSettings()` is `Entry.HALO`. `Halo.getSharedPreferences(String, int)` logs a warning for names that are not an `Entry`, so a new store means a new enum value. Preference keys are `public static final String "com.clyse.halo...."` constants on the class that owns the setting.
