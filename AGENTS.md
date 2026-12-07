# Halo — règles du projet

Halo est un lanceur Android libre (GPLv3), fork indépendant de Stario, pour qui veut un écran d'accueil calme, animé
et bien rangé. La référence fonctionnelle est `README.md` : elle fait foi. Si elle est ambiguë ou contradictoire,
s'arrêter et demander. Ce fichier tient les règles transverses ; celles d'une zone sont dans l'`AGENTS.md` de son
dossier (liste : `INDEX.md`, voir « Index des dossiers »). Le suivi des tâches est le projet GitHub
https://github.com/users/ItsMariusBC/projects/1 (forge github, dépôt `ItsMariusBC/Halo`) : voir « Tâches et pull
requests ».

## Stack et structure

Halo is an Android launcher (application ID and code namespace `com.clyse.halo`, minSdk 29, target SDK 36, compile SDK 37.1), an independent fork of Stario (by Yutila). It is GPLv3; Java/Kotlin sources (and most resource XML) start with a GPL header: files inherited from Stario keep `Copyright (C) 2026 Yutila` and add `Copyright (C) 2026 Halo contributors`; new files carry only the Halo line. Stario-era preference files and keys (`com.stario.*`) are renamed once at start-up by `preferences/PreferenceMigration`.

The code is mostly Java 11 on the classic View system and is being migrated to Kotlin + Jetpack Compose, screen by screen (see "Kotlin + Compose migration" below). The fork is allowed to diverge from upstream. Migrated so far: the Settings screen (`activities/settings/Settings.kt`, `SettingsScreen.kt`); its dialogs are still Java.

```
app/                    le lanceur (module :app) : code sous `app/src/main/java/com/clyse/halo/`, ressources sous `app/src/main/res/`, tests JVM sous `app/src/test/`
hidden/                 module :hidden, souches des classes cachées du framework (Rikka Refine)
docs/                   logo et capture du README
fonts/                  sources modifiables de la police de l'horloge
.github/                CI (workflows/ci.yml), dependabot, modèles d'issues et de PR
.agents/                configuration du cadrage (project.conf) et skills du dépôt
.githooks/pre-commit    régénère INDEX.md quand un AGENTS.md entre dans le commit
scripts/                agents_index.py (index des AGENTS.md) et ses tests
INDEX.md                liste générée des AGENTS.md de dossier (ne pas éditer)
```

### Architecture

Paths below are relative to `app/src/main/java/com/clyse/halo/`.

#### Modules and hidden APIs

- `:app` is the launcher. `:hidden` holds compile-only stubs of hidden framework classes annotated with Rikka Refine's `@RefineAs` (`WallpaperManagerHidden`, `LayoutTransitionHidden`); the app reaches the real objects with `Refine.unsafeCast(...)`.
- `Halo.onCreate` calls `Unseal.unseal()` (RestrictionBypass) to lift the hidden-API restrictions for the process.

### Process start and singletons

`Halo` (the `Application`) boots the long-lived singletons. The convention is `X.from(halo)` to create and `X.getInstance()` to fetch afterwards.

- `ProfileManager` owns one `ProfileApplicationManager` per user profile (owner, work profile...), each loading its apps off the main thread and listening to `LauncherApps` callbacks. It also creates `IconPackManager` and `CategoryManager` (drawer categories and app-to-category mapping).
- Every app is sorted into one of seven families (`apps/families/AppFamily`: communication, internet, games, media, finance, smart home, utilities) by `AppClassifier`, a pure Kotlin object covered by `AppClassifierTest`. It tries, in order: the `KnownApps` table, the game flag, the system roles the app fills, a precise declared category, then keywords in the label and package name; unknown apps fall back to utilities. `CategoryManager.getCategoryIdentifier` is the only caller; an app the user moved by hand keeps its place, and work-profile apps go to a separate category.
- UI code observes these through the listener interfaces in `apps/interfaces/` rather than querying `PackageManager` directly.
- `Utils.submitTask` is the shared executor for background work.

Preferences: see `app/src/main/java/com/clyse/halo/preferences/AGENTS.md`.

#### Activities

`Launcher` (home), `Settings` and `PageManager` all extend `themes/ThemedActivity`, which:

- applies the theme from `Entry.THEME` (the `Theme` enum maps each identifier to a light and a dark style in `res/themes`);
- implements the predictive-back animation, driven by the `isOpaque()` and `isAffectedByBackGesture()` hooks, and publishes progress on `ui/back/BackGestureEventBus` so the activity underneath can animate along;
- offers callback-style helpers for activity results and permission requests.

`ui/Measurements` is a static holder for screen metrics and system-bar insets (exposed as `ObservableObject` listeners). `Launcher.onCreate` is the only caller of `Measurements.measure(getRoot(), ...)`, and `Halo` throws when the process comes to the foreground without measurements having been taken, so the other activities rely on the launcher having run first.

#### Home screen

`R.layout.launcher` is a `sheet/SheetsFocusController` wrapping a `ui/common/grid/DynamicGridLayout` (concretely its subclass `ui/common/lock/LockDetector`). `Launcher.onCreate` attaches the home items to that grid, each as a `DraggableGridItem` with an `attach(container)` method: `PinnedCategory`, `SearchWidget`, `ClockWidget`, then the `blocks/HomeBlock`s placed by `HomeBlocks`. Item positions are persisted by `GridTemplateManager`; "rearrange" mode makes the grid draggable and disables the sheet controller. Each row is split into `DynamicGridLayout.ROW_STEPS` (4): callers give sizes in whole rows and `addItem` scales them; fine layouts are saved under their own key (`GridTemplateManager.getFineLayout`), falling back to the whole-row layout stretched.

A block with a long-press menu uses `ui/common/frame/FramedMenu`: a `MenuFrame` is traced around the block while it is held (its shape comes from an `Outline`, drawn on the overlay of a host view), an arrow grows out of it and the `PopupMenu` opens where it points, on the side of the block where it covers the least of the other blocks (`FramedMenu.place`). `touchListener(...)` is for views inside the `SheetsFocusController` (clock, search button, blocks); `open(menu)` is for views that detect the long press themselves (widgets of the widgets page).

A long press on an empty part of the home screen opens `activities/launcher/LauncherMenuDialog`, a bottom sheet whose entries lead to Settings, to rearrange mode and to the pages of `activities/customize/Customize` (one activity, the `CustomizePage` to show comes in an extra): wallpapers, themes and blocks. Wallpapers and themes are placeholders for now. The blocks page lists `blocks/Block`, the catalogue of home screen blocks: the existing ones (still built by their classes in `activities/launcher/widgets`) and the planned ones.

The clock, its seconds and what it shows: see `app/src/main/java/com/clyse/halo/ui/common/clock/AGENTS.md`.

Sheets (the four edge pages): see `app/src/main/java/com/clyse/halo/sheet/AGENTS.md`.

#### Cross-component messaging

Settings dialogs, services and the launcher talk through `LocalBroadcastManager` with `com.clyse.halo.*` action constants defined on the sending class. `services/NotificationService` feeds notification counts to `ProfileManager` this way for notification dots.

Resources: see `app/src/main/res/AGENTS.md`.

## Règles du projet

1. **Règles de Halo** : les sous-sections ci-dessous (« Kotlin + Compose migration », « Dependencies », « Coding
   standards ») sont non négociables. Elles sont en anglais, comme le code.
2. **Qualité** : tout ajout de code est accompagné de tests pertinents dans le même changement (comportement, cas
   limites, erreurs). Exécuter les tests concernés et donner leur résultat avant livraison :
   `./gradlew :app:testDebugUnitTest` (une classe : `--tests '*AppClassifierTest*'`), plus la vérification sur le
   téléphone pour tout ce qui se voit.
3. **Système et données** : ne rien modifier hors du dépôt (système, configuration de la machine, données de
   production) sans accord explicite de l'humain. Préparer la commande et attendre.

#### Kotlin + Compose migration

The hard constraint is that a migrated screen looks exactly like the View version. Each screen is rewritten directly in Kotlin + Compose (no intermediate Java-to-Kotlin conversion), hosted in a `ComposeView` inside the existing `ThemedActivity`, and its old Java class and layouts are deleted in the same change. Verify by capturing the screen on an emulator before and after and diffing the screenshots (ImageMagick `compare -metric AE`); `uiautomator dump` gives the exact bounds of the View version to match.

What makes Compose match the Views pixel for pixel:

- Wrap content in `HaloTheme(activity)` (`themes/HaloTheme.kt`): it builds the Compose `ColorScheme` from the activity's XML theme attributes, so the 12 themes stay defined in `res/themes` only.
- Build text with `viewTextStyle(...)` and `BasicText`, not Material `Text`: it rounds the font size to whole pixels as XML `textSize` does, keeps font padding, and avoids Material's default line height and letter spacing.
- Center with an integer division (`(space - size) / 2`), as Views do; Compose's `Alignment.Center*` rounds half pixels up and shifts content by 1 px.
- `Modifier.fadingEdges(...)` (`ui/common/FadingEdges.kt`) replaces `FadingEdgeLayout`.
- Custom views that are not migrated yet (for example the OpenGL `GradientView`) are embedded with `AndroidView`.

Known remaining differences, both below what the eye can see: Material 3 `Switch` edges are anti-aliased slightly differently from `MaterialSwitch`, and a drag scrolls a few pixels less than in the View version.

#### Dependencies

`app/build.gradle` declares transitive AndroidX artifacts explicitly (the "Transitive dependencies" block) to satisfy the dependency-analysis plugin; `./gradlew buildHealth` reports what to add or remove after changing imports.

### Coding standards

Summary of the Android and Kotlin guidance that applies here ([architecture recommendations](https://developer.android.com/topic/architecture/recommendations), [Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html), [Compose performance](https://developer.android.com/develop/ui/compose/performance/bestpractices), [custom views](https://developer.android.com/develop/ui/views/layout/custom-views/optimizing-view)), plus the habits this codebase has taught.

#### Reuse before writing

- Look for an existing piece before writing a new one. Settings-style screens are built from `Section`, `SectionTitle`, `ActionRow`, `DetailRow`, `SwitchRow`, `rowBackground`, `Label`, `RowIcon` (`activities/settings/SettingsScreen.kt`), `OpacityRow`, and `ActionDialog` for sheets; the Halo look is `LocalHaloStyle` + `HaloDesign.kt`. A screen-specific look is a flag or a `CompositionLocal` on the shared piece, not a copy.
- Extract a component the second time a piece is needed, not the first, and give it a narrow, documented API. One component, one job; pass behaviour in as lambdas or `fun interface`s (callable from Java).
- Shared geometry and physics live in plain Kotlin (`ClockGravity`, `SandGrid`, `SecondsPhysics`, `MorphMotion`): no `Context`, no `View`, unit-tested on the JVM. Rendering classes only draw what they compute.

#### Kotlin

- `val` over `var`, read-only collections in APIs, `data class` for values, `object` for stateless helpers. Expressions (`when`, `if`, `?.let`, `takeIf`) over statement chains; one `return` path where it reads better (Detekt caps returns at 2).
- Null safety through the type system; no `!!`. Nullable returns or a sealed result instead of error codes.
- No magic numbers: a named `const val` per tuned value, with a comment saying what it means and in which unit (Detekt `MagicNumber`). Pure shape formulas may carry `@Suppress("MagicNumber")` with a comment.
- Small functions (Detekt `LongMethod` 60 lines, `NestedBlockDepth` 4, `LongParameterList` 6 for functions, 7 for constructors): split by purpose, or group parameters into a small class. Suppress only with a reason.
- Members Java calls: `@JvmStatic`, `@JvmField`, `@JvmOverloads`, `fun interface`. New code is Kotlin; Java is touched only where a screen is not migrated yet.
- Comments say why, never what; KDoc on every non-obvious public member. Code and comments in English; commit messages follow « Commits » below.

#### Android and Compose

- State flows down, events flow up (unidirectional data flow); a composable takes its state and callbacks as parameters, with state hoisted only as high as its readers. Settings stay in their `Entry` preferences file, read through one owner.
- `remember` expensive work, `derivedStateOf` for values derived from fast-changing state (never pass the read state as a `remember` key), stable keys in lazy lists, read fast-changing state as late as possible (in a lambda modifier or the draw phase).
- Custom views: no allocation in `onDraw`/`draw` (no `Path`, `Paint`, `RectF`, strings, iterators or lists per frame); allocate in `init` or when the size changes, reuse buffers. `withSave`/`withClip` around canvas transforms. `invalidate` only while something moves.
- Many small shapes of one size and color are one `drawPoints` call (square or round cap, stroke width = size), gathered in a reused `FloatArray`, not one `drawRect`/`drawCircle` each; build a shape directly rather than with `Path.op` every frame; settings are read once and followed through a preference listener, never looked up per frame; sensors run only while the window is visible (`onWindowVisibilityChanged`).
- Measure before and after: `dumpsys gfxinfo <package> framestats` gives the UI thread, render thread and GPU time of each frame. The phone throttles when warm (`dumpsys thermalservice`), so compare medians of repeated runs, not one run.
- Work off the main thread through `Utils.submitTask`; UI updates back through `UiUtils.post`.
- Every user-visible string in `res/strings` (English and French at least), with plurals where counts appear; respect the CRLF line endings of the files that have them.
- Animations respect the system animator scale and low performance mode (`rememberMotionEnabled`, `lowSpec`).

#### Before saying it is done

- Write the test first for pure logic (physics, geometry, sorting, formatting), then the code.
- Run Detekt early, not only at the end, then `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`.
- Anything visual is checked on the device (screenshots or `screenrecord`) before it is called finished; say plainly what was not seen.
- Device scripts are `bash` (zsh does not split `$var` into words); every gesture goes through the `onhalo` guard, and the phone is used only with the user's go-ahead.
- Commits are GPG-signed, outside the sandbox, with no AI attribution (see « Commits »).

## Méthode

Un chantier à la fois. En fin de chantier : tous les tests, compte rendu court (ce qui marche, ce qui reste, comment
tester en trois commandes), puis arrêt et attente de validation.

**Toute tâche a son ticket, avant de commencer** : chantier, lot confié à un agent, étape d'un plan, suivi, point
différé, décision attendue ou constat hors périmètre. Le ticket existe avant le premier geste, pas dans le compte rendu
final ; un travail plus large en porte les sous-tickets. Un ticket, un commentaire ou une PR/MR ne cite jamais un
chemin local (répertoire personnel, `/tmp/…`, dossier de travail temporaire, worktree) ni un secret : le contenu y
figure, ou le document va dans le dépôt.

**Tout changement arrive sur `develop` par une pull request**, jamais par un push direct. Un agent ne pousse ni
n'ouvre de pull request sans le feu vert de l'humain : il prépare, montre les commandes, l'humain décide.

## Tâches et pull requests

Avant de créer, reprendre, faire avancer ou clore une tâche, charger le skill `project-tasks`
(`.agents/skills/project-tasks/SKILL.md`, lié dans `.claude/skills/`) ; avant de pousser une branche ou d'ouvrir une
pull request, le skill `project-pr`. La forge (github) est la seule source de vérité du suivi : aucun carnet ni
fichier de suivi en parallèle. Configuration : `.agents/project.conf` (valeurs permises des champs : statuts,
priorités, catégories, domaines). Points d'étape en commentaire du ticket : `checkpoint: <ce qui a changé> · next:
<prochaine action>`.

## Index des dossiers

`INDEX.md` liste les `AGENTS.md` de dossier ; il est généré par `.githooks/pre-commit` (ou
`python3 -I -B scripts/agents_index.py`) depuis le champ `description` du frontmatter de chacun. Ne pas l'éditer à la
main. Installer le hook avant le premier commit : si `git config core.hooksPath` ne renvoie pas `.githooks`, lancer
`git config core.hooksPath .githooks`.

Avant d'éditer sous un dossier indexé, lire son `AGENTS.md` (Claude le charge par le `CLAUDE.md` du dossier). Quand un
changement modifie l'organisation, les contrats ou les tests d'une zone, mettre à jour son `AGENTS.md` dans le même
commit. Une règle transverse reste ici ; une règle d'une zone va dans le sien.

Nouvel index : un `AGENTS.md` qui commence par un frontmatter `description: "…"` (une ligne), un `CLAUDE.md` contenant
`@AGENTS.md`, puis `python3 -I -B scripts/agents_index.py`. `python3 -I -B scripts/agents_index.py --check` vérifie
description, pointeur, fraîcheur d'`INDEX.md` et chemins cités entre accents graves (relatifs au dossier de l'index, à
l'un de ses parents ou à la racine). La CI le lance (job « Agents Index »), avec les tests du cadrage.

## Commits

- Petits et atomiques, messages en français au format Conventional Commits (`feat(zone): …`, `fix(zone): …`,
  `docs: …`, `chore: …`).
- Aucune mention d'IA ni trailer d'attribution (`Co-Authored-By`, « Generated with … ») dans un commit ou une
  description de pull request.
- Signés GPG, hors du bac à sable.
- Avant chaque commit : Detekt (ligne `detekt-cli` de « Commandes »),
  `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` et `python3 -I -B scripts/agents_index.py --check`.

## Commandes

`build.sh` is committed without the executable bit (the Dockerfile `chmod`s it), so call it through `bash`. The Android SDK is found through `ANDROID_HOME` or a git-ignored `local.properties` (`sdk.dir=...`); AGP downloads a missing platform (compile SDK is 37.1) when the SDK licenses are accepted. CI and the Docker image use JDK 17.

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # installs as com.clyse.halo.debug, next to a release install
./gradlew assembleRelease        # R8-minified; signed with the debug key unless the four signing properties are passed
./gradlew build                  # what CI runs: both variants + lint + unit test tasks
./gradlew :app:lintDebug         # Android lint (MissingTranslation is disabled)
./gradlew :app:spotbugsDebug     # SpotBugs + FindSecBugs, ignoreFailures = true
./gradlew buildHealth            # dependency-analysis advice (the plugin is applied to :app too, or it reports nothing)
bash ./build.sh                  # clean + debug + release builds, artifacts copied to build/v<versionName>/
detekt-cli --input app/src,hidden/src --config detekt.yml --build-upon-default-config   # Detekt, as CI runs it
python3 -I -B scripts/agents_index.py --check   # index des AGENTS.md à jour
python3 -I -B scripts/tests/test_agents_index.py && python3 -I -B scripts/tests/test_task.py   # tests du cadrage
```

- Unit tests live in `app/src/test` (JUnit 4, plain JVM): `./gradlew :app:testDebugUnitTest`, or one class with `--tests '*AppClassifierTest*'`. There are no instrumented tests.
- `gradle.properties` turns off the daemon, build cache and parallelism for reproducible builds, so every invocation is a cold start.
- CI (`.github/workflows/ci.yml`) also runs the Detekt CLI over `app/src` and `hidden/src` with `detekt.yml` (Compose-aware overrides on top of the default config), Trivy (fails on CRITICAL/HIGH), Gitleaks and a Syft SBOM. None of these are Gradle tasks; Detekt fails on Kotlin code that Gradle and lint accept, so run it before pushing Kotlin changes: the `detekt-cli` line of the block above.
- Branches: `develop` is the integration branch (each push publishes a canary pre-release `c<commit time>`), `main` is production (each merge with a new `versionName` publishes a signed `v<versionName>` release). Work goes through `feature/*`, `fix/*` or `chore/*` branches and pull requests; `CI passed` is the status to require. `./bump-version.sh <major|minor|patch>` bumps `versionName` and `versionCode`. `CONTRIBUTING.md` has the full release procedure and the signing secrets.
- `build.sh -K <keystore> -P <store pw> -a <alias> -p <key pw>` additionally produces a signed APK and AAB. It exports `SOURCE_DATE_EPOCH` from the last commit; `CONTRIBUTING.md` covers the Docker environment and the `apksigcopier` reproducibility check.
- `versionCode` / `versionName` live in `app/build.gradle`. Debug builds get a canary version `c<epoch>` (from `-PcanaryTime`, `CANARY_TIME` or `SOURCE_DATE_EPOCH`), exposed as `BuildConfig.DISPLAY_VERSION`.
