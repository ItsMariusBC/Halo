---
description: "Ressources Android : racines multiples déclarées dans app/build.gradle, chaînes et locales, thèmes. À lire avant d'ajouter une ressource ou une chaîne."
---

# Resources — règles

`app/src/main/res/` is not a single resource root: each sub-directory (`common`, `drawer`, `settings_dialogs`, `weather`...) is its own root, listed in `sourceSets.main.res.srcDirs` in `app/build.gradle`. A new feature directory must be added to that list or its resources will not be compiled.

- All strings live in `res/strings/values*/`; locale folders use the `values-b+<tag>` form and locales are declared in `res/strings/xml/locales_config.xml`.
- Themes live in `res/themes`, shared assets in `res/common`.
- `app/src/debug/res` only overrides the launcher icon for the debug variant.
