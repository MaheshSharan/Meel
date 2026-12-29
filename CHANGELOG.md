# Changelog

All notable changes to Meel. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.4.0] - 2026-12-29

New backups cannot be restored by earlier versions of Meel. Backups made before still open.

### Added

- A redesigned Home screen with a new greeting, today's steps, this week, your streak and your latest activity.
- Profile pictures: choose one of 20 when you set up, and change it under Account. It shows on the Account tab.
- Your streak card shows how far the next streak is and your best so far.
- Trim the start or end of an activity, cut a stretch out of the middle, or split it into two.
- Import TCX and FIT files besides GPX, and open activity files from other apps. Meel asks before saving.
- Export all activities at once as a zip of GPX files.
- Heart rate zones from a maximum heart rate you set, live and on each activity.
- Shoes: note which pair you wore and see how far each has gone.
- Search the log by title or note.
- A recovery screen when the phone has lost the key to Meel's data.
- A privacy policy.
- Builds for Google Play, without the self updater, and for free software stores, without Google libraries.

### Changed

- A new tab bar, screen transitions and selectors, and no grey wash on press.
- Activity, Progress and Account have a cleaner layout, with new run and walk icons.
- The route on Home is coloured by pace, as on the map.
- Steps and effort share a row on an activity.
- Days of the week show whether they counted, were missed or are today.
- Text boxes show an example of what to type.
- Finishing takes a hold, and the notification offers it only after a pause.
- Restoring a backup shows what it holds and asks first. It works on large histories and shows its progress.
- Deleting a saved route asks first.
- With app lock on, Meel also locks during a recording and blocks screenshots. Android 13 and newer never show Meel in the recent apps list.
- A long pause asks for fewer positions, to save battery.
- Running periods are compared with the same part of the one before, and the week starts on your region's first day.

### Fixed

- Distance, climb, time and steps after jumps in position, lost signal, mixed altitude sources, clock changes and drops in the step counter.
- Walking while the step counter stays still, as with a stroller, now measures distance.
- Recording is harder to lose: starting just before locking the phone, starting while the last run is still saving, and a sleeping phone.
- A warning when the GPS signal is lost, and clearer voice cues.
- Updating Meel no longer overwrites a distance or time you typed, heights from a file or your auto-pause choice.
- Recovery codes are offered again until you confirm you saved them.
- Importing no longer duplicates or shortens an activity, leaves out other sports and rides, and keeps pauses as breaks in exported files.
- Maps appear without waiting for Google or Esri, keep their credits visible, and offline downloads carry on and can be resumed.
- App lock keeps your screen and unsaved edits, and can always be passed or turned off.
- The share picture says truthfully what your privacy zones hide, and draws no line across them.
- Charts, large text, TalkBack and right-to-left layouts.
- Many smaller crashes, including ones from missing system screens and Health Connect.

### Security

- The login wait can no longer be skipped by changing the phone's clock.
- Adding a password or linking Google asks you to confirm it is you.
- Passwords and map keys are not kept in saved screen state, and cached map pictures and shared files are cleared.
- Releases are built from pinned actions and verified dependencies, and signed in a protected environment.

## [0.3.0] - 2026-12-27

### Added

- Screens for This week and for your streak, with a calendar and milestones.
- Charts you can touch or slide across to read any hour or day.
- One permissions step at setup, and a Permissions page under Account.
- Building shapes on the open maps, where OpenStreetMap has few.
- Sharp satellite pictures with your own free ArcGIS key.
- The running lap and how each lap compared, the voice saying when a run pauses, and a warning when location settings are weak.
- An open source licenses screen, and Meel's own license, GPL 3.0.
- In-app updates: Meel finds a new release, shows what changed and installs it over the app, keeping your data.

### Changed

- New design for Home, Steps, Activity, activity details, Progress and Account.
- Run and Walk are the only two ways to start from Home.
- Each tab keeps its place when you switch between them.
- Laps are listed newest first, without fractions of a second.
- Run numbers are grouped into summary, steps and effort.
- Route lines sit under street names and grow as you zoom in.

### Fixed

- Saving a backup asks for the password twice.
- Editing an activity no longer rounds values you did not change, and saving twice no longer adds it twice.
- Opening Goals no longer changes the saved weight.
- The Health Connect privacy page opens without signing in.
- Intro pages no longer advance on their own.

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
