# Meel

Free run, walk and step tracker for Android. No ads, no account server, no subscription. Everything is encrypted and stays on the phone.

- Stopwatch with laps, distance, steps, pace, climb, splits, voice coach, target distance, live map
- Recording survives a locked screen and a killed app
- Open maps, or Google Maps with your own key
- Step history from the phone's own counter and Health Connect
- Daily steps, goals, streaks, weekly to yearly progress, personal bests, training load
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

1. Set `meel.version` in `gradle.properties`.
2. `./gradlew assembleRelease bundleRelease` builds locally, signed when `keystore.properties` exists (`file`, `alias`, `password`).
3. Pushing the tag `v<version>` does the same on GitHub. It needs the secrets `KEYSTORE_BASE64` and `KEYSTORE_PROPERTIES`.

Google sign-in is hidden until `meel.googleClientId` holds an OAuth web client id.

## Layout

| Module | Holds |
|---|---|
| `app` | navigation, app gate, widget, tile |
| `feature/*` | screens: today, record, activities, progress, account |
| `core/design` | theme, components, charts, the panda |
| `core/model` | plain types and all number formats |
| `core/tracking` | run engine and step maths, no Android |
| `core/sensors` | recording service, location, steps, voice |
| `core/data` | encrypted database, account, GPX, backup |
| `core/security` | database key, passwords, backup sealing |
| `core/map` | map view, terrain heights |
| `build-logic` | shared Gradle setup |

Dependencies point one way: app, feature, core. Features never depend on each other.

## Credits

Maps: OpenFreeMap, © OpenMapTiles, data © OpenStreetMap contributors, drawn by MapLibre. Heights: © Mapterhorn. Database encryption: SQLCipher, © ZETETIC LLC. Icons: Phosphor (MIT). Type: Mona Sans (SIL OFL).
