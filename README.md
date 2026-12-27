![Meel: run, walk and step tracking for Android](docs/banner.png)

Meel is a free, open source run, walk and step tracker for Android. No ads, no account server, no subscription. Your history is encrypted and stays on the phone.

## Features

- Live recording with laps, splits, pace, climb, intervals, targets, voice coach and Bluetooth heart rate, safe through a locked screen or a killed app
- Open street, satellite and terrain maps, offline areas, or Google Maps and sharp satellite with your own key
- Saved routes, pace colours, heatmap and comparisons on the same route
- Step history from the phone and Health Connect, with screens for your day, week and streak
- Weekly to yearly progress, goals, personal bests and training load
- Local account with fingerprint lock, privacy zones, share pictures, GPX in and out, encrypted backup
- Widget, quick settings tile, shortcuts, light and dark theme
- Updates from GitHub releases with their notes, installed over the app. The automatic check can be switched off

## Build

Needs JDK 21 and Android SDK 37.2.

```
./gradlew assembleDebug
```

## Credits

- Maps drawn by [MapLibre](https://maplibre.org/), tiles by [OpenFreeMap](https://openfreemap.org/), © [OpenMapTiles](https://openmaptiles.org/), data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors
- Terrain heights © [Mapterhorn](https://mapterhorn.com/)
- Building footprints by Google Open Buildings and Microsoft, combined by [VIDA](https://source.coop/vida/google-microsoft-open-buildings) (ODbL 1.0), served by Source Cooperative
- Optional sharp satellite, with your own ArcGIS key: Powered by Esri (Esri, Vantor, Earthstar Geographics and the GIS User Community)
- [Sentinel-2 cloudless 2016](https://s2maps.eu/) by EOX (CC BY 4.0), contains modified Copernicus Sentinel data 2016
- [SQLCipher](https://www.zetetic.net/sqlcipher/) © Zetetic LLC
- [Phosphor Icons](https://phosphoricons.com/) (MIT) and [Mona Sans](https://github.com/github/mona-sans) (SIL OFL), see [notices](licenses/README.md)

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md), the [code of conduct](CODE_OF_CONDUCT.md) and the [security policy](SECURITY.md).

## License

Copyright (C) 2026 MaheshSharan. [GPL-3.0-only](LICENSE) with an [additional permission](LICENSE-EXCEPTION.md) for Google libraries.
