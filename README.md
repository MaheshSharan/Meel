# Meel

Free run, walk and step tracker for Android. No ads, no server. Data is encrypted and stays on the phone.

## Build

Needs JDK 21 and Android SDK 37.2.

```
./gradlew test lintDebug assembleDebug
./gradlew installDebug
```

The version lives in `gradle.properties` (`meel.version`).

## Layout

| Module | Holds |
|---|---|
| `app` | entry point, navigation, injection |
| `core/model` | plain types |
| `core/tracking` | step and run maths, no Android |
| `core/sensors` | step sensor, location, recording service |
| `core/data` | encrypted database, run journal |
| `core/security` | database key |
| `core/map` | map view |
| `build-logic` | shared Gradle setup |

Dependencies point one way: app, feature, core. Features never depend on each other.

## Credits

Maps: OpenFreeMap, © OpenMapTiles, data © OpenStreetMap contributors. Database encryption: SQLCipher, © ZETETIC LLC.
