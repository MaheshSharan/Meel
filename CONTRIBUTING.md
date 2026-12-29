# Contributing

Bug reports, ideas and pull requests are welcome. For anything large, open an issue first. Report security problems [privately](SECURITY.md). Everyone taking part follows the [code of conduct](CODE_OF_CONDUCT.md).

## Build

Needs JDK 21 and Android SDK 37.2.

```
./gradlew test lintDebug lintGithubDebug assembleDebug
./gradlew installGithubDebug
```

The app is built once for each place it is handed out. `assembleDebug` and `assembleRelease` build them all.

| Variant | For | Differs |
|---|---|---|
| `github` | the APK on GitHub, the default | updates itself (`core/selfupdate`) |
| `play` | Google Play | no updater and no permission to install apps |
| `foss` | F-Droid | no Google libraries (GPS and step counter straight from Android, no Google sign-in) and no updater |

CI also builds the release of each variant, so a change that breaks only the R8-shrunk build shows up before a tag.

Google sign-in and its libraries are left out until `meel.googleClientId` holds an OAuth web client id.

## Layout

| Module | Holds |
|---|---|
| `app` | navigation, app gate, widget, tile |
| `feature/*` | screens: today, record, activities, progress, account |
| `core/design` | theme, components, charts, the panda |
| `core/model` | plain types and all number formats |
| `core/tracking` | run engine, intervals, route and step maths, no Android |
| `core/sensors` | recording service, location, steps, heart rate, voice |
| `core/data` | encrypted database, account, routes, GPX, backup |
| `core/security` | database key, passwords, backup sealing |
| `core/map` | map view and styles, offline areas, terrain heights |
| `core/update` | what the screens know about updates |
| `core/selfupdate` | finding, downloading and installing releases |
| `core/googlesignin` | Google sign-in, only in builds with a client id |
| `core/playservices` | fused location and the step log of Google Play services |
| `build-logic` | shared Gradle setup |

Dependencies point one way: app, feature, core. Features never depend on each other.

## Changes

- Branch from `main`, named `type/short-description`, for example `fix/lap-order`.
- Write commits as [Conventional Commits](https://www.conventionalcommits.org/): `type(scope): summary`, one logical change each.
- Keep the change small and add tests for logic. Build, lint and tests must pass.
- Add anything users will notice under `Unreleased` in [CHANGELOG.md](CHANGELOG.md).
- Never commit keys, `.env` files, or real tracks and backups.
- Pull requests are merged with a merge commit.

Contributions are accepted under the project's [license](LICENSE), including its [additional permission](LICENSE-EXCEPTION.md).

## Dependencies

Gradle checks every dependency against `gradle/verification-metadata.xml` and stops on one that is missing or differs. After adding or updating one, regenerate the file and review the diff:

```
./gradlew --no-configuration-cache --write-verification-metadata sha256 test lintDebug lintGithubDebug assembleDebug assembleRelease bundlePlayRelease
```

This records only the build tools of the computer it runs on. CI runs on Linux, so after updating the Android Gradle plugin, also set the `aapt2-*-linux.jar` entry to the checksum Google publishes next to the file (the same address with `.sha256` added).

## Release

For maintainers. Versions are `x.y`, or `x.y.z` for a release of fixes only: patch for fixes, minor for features, major for breaking changes. `meel.version` in `gradle.properties` is the only place it is written.

1. Set `meel.version` and rename `Unreleased` to `[x.y] - date` (the version as written there), with a new empty `Unreleased` above it.
2. Commit to `main`. CI fails when the version has no notes.
3. `git tag -a vx.y.z -m "Meel x.y.z"`, then `git push origin vx.y.z`.

The tag builds a signed APK (`github`) and AAB (`play`) and publishes them with the changelog notes, the R8 mapping and checksums. The build job has no secret; a second job signs, only that one can write to the repository, and it waits for approval in the `release` environment.

### Setting up releases

Once, by the repository owner, in this order. A tagged commit carries its own workflow, so these settings, not the workflow, are what protect the key.

1. **Settings, Environments, New environment** `release`.
2. In it, turn on **Required reviewers** and add the maintainers. Leave **Prevent self-review** off if there is only one, or nobody can approve.
3. Turn off **Allow administrators to bypass configured protection rules**.
4. Under **Deployment branches and tags**, choose **Selected branches and tags** and add a tag rule `v*`.
5. Run `scripts/set-release-secrets.ps1`. It stores `KEYSTORE_BASE64` and `KEYSTORE_PROPERTIES` in the environment.
6. **Settings, Secrets and variables, Actions**: delete both from **Repository secrets** if they are there. While they are, any workflow can read them without approval.
7. **Settings, Rules, Rulesets, New tag ruleset**: target `v*`, enforcement **Active**, with **Restrict creations**, **Restrict updates** and **Restrict deletions**; put only the maintainers on the bypass list.

Before approving a release, check that the tag points at the commit you meant and that it has not changed `.github/workflows`.

A local build is `./gradlew assembleRelease bundlePlayRelease`, signed when `keystore.properties` exists (`file`, `alias`, `password`).
