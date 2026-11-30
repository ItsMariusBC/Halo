<div align="center">
  <img src="docs/logo.svg" width="112" alt="Halo logo">

  # Halo

  A minimalist Android launcher that keeps your apps organised and out of the way.

  [![CI](https://github.com/ItsMariusBC/Halo/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/ItsMariusBC/Halo/actions/workflows/ci.yml)
  [![Release](https://img.shields.io/github/v/release/ItsMariusBC/Halo?include_prereleases&label=release)](https://github.com/ItsMariusBC/Halo/releases)
  [![Android 10+](https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white)](#compatibility)
  [![License: GPLv3](https://img.shields.io/badge/license-GPLv3-blue)](LICENSE.md)

  [Features](#features) · [Download](#download) · [Build from source](#build-from-source) · [Contributing](CONTRIBUTING.md)

  <img src="docs/representative.png" width="640" alt="Halo app drawer, search, folders, media controls and weather forecast">
</div>

## About

Halo is an independent fork of [Stario](https://github.com/yutila-org/stario) that goes its own way, with its own look, animations and code base:

- **Its own identity.** Halo uses the application ID `com.clyse.halo`, so it installs next to Stario instead of replacing it.
- **A modern code base.** The app is being rewritten from Java and Android Views to Kotlin and Jetpack Compose, one screen at a time.
- **An up-to-date toolchain.** Gradle, the Android Gradle Plugin, Kotlin and every library are kept on their latest stable versions.
- **Automated releases.** Every build published here is produced and signed by the [CI pipeline](.github/workflows/ci.yml).

## Features

- **A living clock.** Seven styles for the seconds (liquid, wave, hourglass, sand, marbles, bubbles, dots) that follow how the phone is held and react to a shake; each minute, the seconds morph into the new minute in their own matter. The clock can also show the date, the weather and the coming events.
- **Blocks for the home screen.** Music with a background coloured by the cover, battery, rotating widgets and a pinned category, each with its own background opacity. Long-press a block for its menu, or the home screen to add blocks and rearrange them.
- **Four pages, one swipe away.** The app drawer, an RSS/Atom feed reader, your widgets and a notes page each sit behind a screen edge of your choice.
- **An organised app drawer.** Apps are sorted into families (communication, internet, games, media, finance, smart home, utilities). Create, rename and delete categories, give them an icon and move any app between them. Hide the apps you do not need, rename the others and give them a custom icon.
- **Search that goes further.** Find apps as you type, get web suggestions and send the query to one of ten search engines. Kagi results can be shown in the launcher with your own API key.
- **Material You theming.** Dynamic colours from your wallpaper, or one of eleven fixed palettes, in light and dark.
- **Icon packs and shapes.** Apply an icon pack and adjust the shape of adaptive icons.
- **Notification dots.** Unread counters on app icons, in a colour you choose.
- **Work profile support.** Personal and work apps live side by side.
- **20 languages.**

## Download

Builds are published on the [Releases](https://github.com/ItsMariusBC/Halo/releases) page, in two channels:

| Channel | Release name | Installed as | For |
| --- | --- | --- | --- |
| Stable | `v<version>` | `com.clyse.halo` | Everyday use |
| Canary | `c<timestamp>`, marked as pre-release | `com.clyse.halo.debug` | Trying the latest changes; installs next to the stable app |

Each release contains `halo.apk`. Stable releases also provide `halo.aab` and a `SHA256SUMS` file to verify the downloads.

### With Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) installs Halo and keeps it updated straight from GitHub:

1. In Obtainium, select **Add App**.
2. Enter `https://github.com/ItsMariusBC/Halo` as the source URL.
3. Set **Filter APKs by name** to `halo.apk`. To follow the canary channel, also enable **Include prereleases**.
4. Select **Add**.

### Manually

1. Download `halo.apk` from the [Releases](https://github.com/ItsMariusBC/Halo/releases) page.
2. Open it on your device and allow your browser or file manager to install unknown apps when asked.

Or from a computer, with USB debugging enabled on the device:

```bash
adb install halo.apk
```

## Compatibility

Halo requires Android 10 (API 29) or later.

## Build from source

You need JDK 17 or later and the Android SDK (set `ANDROID_HOME`, or create a `local.properties` file containing `sdk.dir=<path>`).

```bash
git clone https://github.com/ItsMariusBC/Halo.git
cd Halo
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. [CONTRIBUTING.md](CONTRIBUTING.md) covers the Docker environment, signed builds and how to verify that a release is reproducible.

## Contributing

Changes go through pull requests into `develop`; `main` only receives releases. The branch model, versioning rules and release procedure are described in [CONTRIBUTING.md](CONTRIBUTING.md).

## License and credits

Halo is free software, released under the [GNU General Public License v3.0](LICENSE.md).

Stario was created by [Răzvan Albu](https://github.com/albu-razvan) and is maintained by [Yutila](https://github.com/yutila-org). Halo is not affiliated with or endorsed by them.
