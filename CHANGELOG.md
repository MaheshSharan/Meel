# Changelog

All notable changes to Meel. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/).

## [0.2.2] - 2026-12-25

### Added

- Map type button on every map: streets, satellite or terrain, free and without a key.
- Finished routes open on a full-screen map with pace colours and distance markers.
- Steps screen with day, week, month and year, hourly bars, your usual day and comparisons. Opens from Home, Progress and the widget.
- Targets by distance or time, and intervals with warm-up, repeats and rest, spoken by the voice coach.
- Save a route and follow it, with a warning when you leave it.
- Heatmap of everywhere you have been, and a comparison with earlier times on the same route.
- Offline street maps for areas you pick.
- Bluetooth heart rate sensors. Off until you pick one.
- Distance, time and pace on the lock screen while recording. Android 17 shows them as live numbers.

### Changed

- New look: slate dark theme, soft gradients and a redrawn Meelo who runs, walks and celebrates.
- The live screen is a full map with the main numbers below. Pull up for all of them.
- The dark map is lighter, so roads and names are easier to read.
- Meel targets Android 17.

### Fixed

- Steps start from zero each morning on vivo and iQOO phones. Meel no longer reads their own counter, which could still hold an earlier day, and wrong totals it left are removed where they are clear.
- The Steps screen shows every card from the first day, with a line until there is data.
- An interrupted activity can be saved without location permission, and carrying on asks for it first.
- Starting a new activity no longer continues an interrupted one. The old one is saved.
- Finishing right after the start no longer crashes.
- Importing a GPX file again keeps the title, note and effort you set.
- Loading terrain heights no longer undoes an edit made meanwhile.
- With no signal and no saved map, the route is drawn on a plain background.
- Gaps in a GPX file, such as a bus ride, no longer count as distance.
- Recomputed activities keep their time zone and drop bests they no longer reach.
- New recovery codes ask for your password.
- An activity added by hand just after midnight gets yesterday's date.
- Recording works on phones without Google Play services.

## [0.2.1] - 2026-12-24

### Fixed

- A restore that fails or is interrupted now leaves the data on the phone untouched.
- The app lock is no longer skipped after a theme or screen size change.
- Carrying on an interrupted run no longer counts the time when nothing was recorded.
- Progress no longer crashes after picking a bar and switching between week, month and year.
- With step permission permanently denied, Start no longer opens system settings behind the countdown.
- An activity without distance can be edited without making one up.

## [0.2.0] - 2026-12-23

### Added

- Manual laps, with automatic laps as a setting.
- Stopwatch-first live screen with a touch lock.
- Google Maps tiles with your own key. Open maps stay the default.
- Step history from Health Connect, the vivo step counter and Google's on-device log.
- Card layout for the home screen, praise and empty states.

### Changed

- Auto-pause is off for everyone after the update.

### Fixed

- GPS drift while standing still no longer adds distance.
- Goals stay round when units change.
- Day names follow a change of language.

## [0.1.0] - 2026-12-23

### Added

- Run and walk recording with distance, pace, climb, splits, voice coach and target distance.
- Daily steps, goals, streaks, progress charts, personal bests and training load.
- Activity log with editing, share pictures and GPX import and export.
- Local account with password, recovery codes and fingerprint lock.
- Encrypted database and encrypted backup file.
- Widget, quick settings tile and launcher shortcuts.
