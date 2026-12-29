---
title: Meel privacy policy
---

# Meel privacy policy

Last updated: 28 December 2026

Meel is a free, open source app for runs, walks and steps. It has no server, no ads, no analytics and no tracking. The developers receive none of your data.

## What stays on your phone

- Your account, activities, routes, steps, shoes, privacy zones and settings, in an encrypted database.
- Your password is never stored, only a hash of it. Recovery codes are stored the same way.
- Heart rate readings, if you pair a sensor.

Two things are kept without encryption: map pictures you have looked at or saved, and files you share until Meel clears them.

Android's own cloud backup is switched off for Meel. Backups, GPX files and pictures go only where you save or send them. A backup is encrypted with your password; GPX files and pictures are not.

## What leaves your phone

Each service below sees your internet address and what is asked for. None of them is given your name or your account.

| When | Service | What it can learn |
|---|---|---|
| A map is shown | [OpenFreeMap](https://openfreemap.org), [Source Cooperative](https://source.coop) (buildings), [EOX](https://cloudless.eox.at) (satellite) | The area you look at, which is where you are when the map follows you |
| An activity with a route is opened | [Mapterhorn](https://mapterhorn.com) (ground heights) | The area of the route |
| You add an ArcGIS key | [Esri](https://www.esri.com) | Your key and the area you look at |
| You turn on Google Maps with your own key | [Google](https://policies.google.com/privacy) | Your key and the area you look at |
| You sign in with Google, in builds that offer it | Google | That you use Meel |
| Meel looks for a new version, in the build from GitHub | [GitHub](https://docs.github.com/site-policy/privacy-policies/github-privacy-statement) | That this app asked. You can switch the check off under Account, Updates |

## Location and steps

Location is used to measure distance, pace and route while you record, and to show where you are on the map before you start. Recording carries on with the screen off and shows a notification.

In the builds from GitHub and Google Play, your position comes from Google Play services. If Google Location Accuracy is on in your Android settings, Google may receive your location and details of nearby networks. Steps while Meel is closed are counted by Google Play services on your phone. The build without Google libraries uses the phone's own GPS and step counter.

## Health data

If you allow it, Meel reads your step count from Health Connect, only to show your own history. It never writes to Health Connect and never passes the data on. A heart rate sensor is used only after you pick one. Backups keep each activity's average, highest and time in each zone, not every reading.

Health and location data is never sold, shared for advertising or used for anything but the features above.

## Permissions

- **Location:** recording and the map.
- **Physical activity and Health Connect:** counting steps.
- **Bluetooth:** a heart rate sensor.
- **Notifications and background services:** the live recording and long backups.
- **Internet:** maps, ground heights and update checks.
- **Biometrics:** the app lock. Meel never sees your fingerprint.
- **Installing packages:** only in the build from GitHub, to install an update you chose.

## Keeping and deleting

Data stays until you delete it. Removing the app or clearing its storage deletes everything on the phone. Files you saved elsewhere stay where you put them.

## Children

Meel is not made for children under 13 and collects nothing from anyone.

## Changes and contact

Changes to this policy are published here, with a new date. Questions go to the [issue tracker](https://github.com/MaheshSharan/Meel/issues). Report security problems [privately](https://github.com/MaheshSharan/Meel/security/advisories/new).
