<h1 align="center">Contributing</h1>

<div align="center">
  <b><a href="#-development">Development</a></b> •
  <b><a href="#-building">Building</a></b> •
  <b><a href="#-branches-and-releases">Branches and Releases</a></b> •
  <b><a href="#-reproducible-builds">Reproducible Builds</a></b>
</div>

<br>

## ![Icon](https://api.iconify.design/material-symbols/code.svg?color=%23607D8B&width=24&height=24) Development

You can quickly set up the development environment using the provided Dockerfile:

```bash
docker build --platform linux/amd64 -t stario-dev .

docker run --platform linux/amd64 --rm -it \
  -v </path/to/output>:/usr/local/stario/build \
  stario-dev
```

> [!TIP]
> Use `--rm` to automatically remove the container after use.

### Dev Container

If you use VS Code, you can open the project in a dev container for a fully configured environment (JDK 17, Android SDK, extensions) with zero manual setup:

1. Install the [Dev Containers](https://marketplace.visualstudio.com/items?itemName=ms-vscode-remote.remote-containers) extension.
2. Open the project folder in VS Code.
3. Click **Reopen in Container** (or use the command palette: `Dev Containers: Reopen in Container`).

The container will build automatically with all required tools and extensions pre-installed.

## ![Icon](https://api.iconify.design/material-symbols/build-outline.svg?color=%23EF6C00&width=24&height=24) Building

Should you wish to build the application yourself, run the build script from within the development environment:

```bash
# Optionally, checkout to the tagged commit
git checkout v2.9

./build.sh
```

Alternatively, to also build a signed copy (APK and AAB), pass a keystore to the build script:

```bash
docker run --platform linux/amd64 --rm -it \
  -v </path/to/output>:/usr/local/stario/build \
  -v </path/to/keystore>:/usr/local/stario/keystore \
  stario-dev

# Optionally, checkout to the tagged commit
git checkout v2.9
  
./build.sh \
  -K /usr/local/stario/keystore/keystore.jks \
  -P keystore_password \
  -a key_alias \
  -p key_password
```

## ![Icon](https://api.iconify.design/mdi/source-branch.svg?color=%237E57C2&width=24&height=24) Branches and Releases

Two branches are permanent and only change through pull requests:

| Branch | Role | What CI publishes |
| --- | --- | --- |
| `develop` | Integration branch. Every change starts here. | A canary pre-release `c<commit time>` (debug build, installs next to the stable app). The five most recent are kept. |
| `main` | Production. Always the latest released code. | A signed release `v<versionName>` with `stario.apk`, `stario.aab` and their checksums. |

Work happens on short-lived branches created from `develop` and named after their purpose: `feature/<topic>`, `fix/<topic>` or `chore/<topic>`. An urgent production fix can branch from `main` as `hotfix/<topic>`; merge it back into `develop` afterwards.

Every pull request runs the same checks (build and lint, Detekt, Trivy, Gitleaks, SBOM), summarised by the `CI passed` status.

### Versioning

`versionName` and `versionCode` in `app/build.gradle` are the single source of truth. `versionName` follows `MAJOR.MINOR.PATCH`:

- `MAJOR` for a redesign or a change that drops user data or settings,
- `MINOR` for new features,
- `PATCH` for fixes only.

`versionCode` increases by one with every release. Bump both with the script:

```bash
./bump-version.sh minor   # or major, patch
```

### Publishing a release

1. On a branch from `develop`, run `./bump-version.sh` and merge the result into `develop`.
2. Open a pull request from `develop` into `main`. CI refuses it if that version has already been released.
3. Merge it with a merge commit, the only method allowed on `main`, so both branches keep a common history. CI builds, signs and publishes the release, and creates the `v<versionName>` tag.

Releases are signed with the keystore stored in the repository secrets `SIGNING_KEYSTORE_BASE64` (the `.jks` file encoded with `base64`), `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`. The release job runs in the `production` environment, where a required reviewer can be added to approve each release.

## ![Icon](https://api.iconify.design/material-symbols/verified-outline.svg?color=%23009688&width=24&height=24) Reproducible Builds

Check for RBs with the locally built unsigned APK and [apksigcopier](https://github.com/obfusk/apksigcopier). 

Firstly, copy the signature from the signed APK onto your built unsigned APK:

```bash
apksigcopier copy signed-from-source.apk unsigned-built-locally.apk out.apk
```

Then compare the two APKs:

```bash
apksigcopier compare stario-from-source.apk stario-built-locally.apk
```

> [!NOTE]
> `apksigcopier compare` requires [apksigner](https://developer.android.com/tools/apksigner).
