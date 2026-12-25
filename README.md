# Meel

Free run, walk and step tracker for Android. No ads, no account server, no subscription. Everything is encrypted and stays on the phone.

- Stopwatch with laps, distance, steps, pace, climb, splits, voice coach, live map
- Targets by distance or time, intervals, saved routes to follow, Bluetooth heart rate
- Finished routes in pace colours, heatmap, comparison on the same route
- Recording survives a locked screen and a killed app
- Streets, satellite and terrain from open maps, offline areas, or Google Maps with your own key
- Step history from the phone's own counter and Health Connect
- Steps by hour, day, week, month and year, goals, streaks, weekly to yearly progress, personal bests, training load
- Local account with password, recovery codes, fingerprint lock
- Privacy zones, share pictures, GPX in and out, encrypted backup file
- Widget, quick settings tile, launcher shortcuts, light and dark theme

## Build

Needs JDK 21 and Android SDK 37.2.

```
./gradlew test lintDebug assembleDebug
./gradlew installDebug
```

## Release

Versions are `x.y.z`: patch for fixes, minor for features, major for breaking changes. `meel.version` in `gradle.properties` is the only place it is written; the app's version name and code come from it.

Every change worth telling goes under `Unreleased` in [CHANGELOG.md](CHANGELOG.md). To release:

1. Set `meel.version` and rename `Unreleased` to `[x.y.z] - date`, with a new empty `Unreleased` above it.
2. Commit to `main`. CI fails when the version has no notes.
3. `git tag -a vx.y.z -m "Meel x.y.z"`, then `git push origin vx.y.z`.

The tag builds a signed APK and AAB and publishes them with the changelog notes, the R8 mapping and checksums. It needs two secrets, set once with `scripts/set-release-secrets.ps1`.

A local build is `./gradlew assembleRelease bundleRelease`, signed when `keystore.properties` exists (`file`, `alias`, `password`).

Google sign-in is hidden until `meel.googleClientId` holds an OAuth web client id.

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

## Credits

Maps: OpenFreeMap, © OpenMapTiles, data © OpenStreetMap contributors, drawn by MapLibre. Heights: © Mapterhorn. Satellite: Sentinel-2 cloudless 2016 by EOX (CC BY 4.0), contains modified Copernicus Sentinel data 2016. Database encryption: SQLCipher, © ZETETIC LLC. Icons: Phosphor (MIT). Type: Mona Sans (SIL OFL).
