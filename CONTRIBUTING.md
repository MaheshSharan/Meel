# Contributing

Bug reports, ideas and pull requests are welcome. For anything large, open an issue first. Report security problems [privately](SECURITY.md). Everyone taking part follows the [code of conduct](CODE_OF_CONDUCT.md).

## Build

Needs JDK 21 and Android SDK 37.2.

```
./gradlew test lintDebug assembleDebug
./gradlew installDebug
```

Google sign-in stays hidden until `meel.googleClientId` holds an OAuth web client id.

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

## Release

For maintainers. Versions are `x.y.z`: patch for fixes, minor for features, major for breaking changes. `meel.version` in `gradle.properties` is the only place it is written.

1. Set `meel.version` and rename `Unreleased` to `[x.y.z] - date`, with a new empty `Unreleased` above it.
2. Commit to `main`. CI fails when the version has no notes.
3. `git tag -a vx.y.z -m "Meel x.y.z"`, then `git push origin vx.y.z`.

The tag builds a signed APK and AAB and publishes them with the changelog notes, the R8 mapping and checksums. It needs two secrets, set once with `scripts/set-release-secrets.ps1`.

A local build is `./gradlew assembleRelease bundleRelease`, signed when `keystore.properties` exists (`file`, `alias`, `password`).
