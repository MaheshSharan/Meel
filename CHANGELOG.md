# Changelog

All notable changes to Meel. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Fixed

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
