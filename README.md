# Kado

<img src="fastlane/metadata/android/en-US/images/icon.png" width="112" alt="Kado, a purple gift box with a yellow bow">

[![Latest release](https://gitlab.com/thehautfil/kado/-/badges/release.svg)](https://gitlab.com/thehautfil/kado/-/releases)

[Français](README.fr.md)

Android widgets that show the next birthdays in your contacts, presented by Kado, a gift box whose mood changes as the day gets closer.

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="24%" alt="Home screen with the wide and small widgets">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="24%" alt="Home screen with the large widget">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="24%" alt="Main screen of the app">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="24%" alt="Kado’s moods">
</p>

- Dates come from the phone’s contacts, whichever account they belong to (Google, CardDAV through DAVx⁵…).
- Birthdays you add are saved to your contacts, so they sync like everything else.
- Edit or remove a birthday from the app.
- Export everyone, a contact group or a few people, as a full backup or as names and dates only.
- The app has no Internet permission: it cannot send your contacts anywhere.
- English and French. Android 12 or later.

## Download

Get the signed APK from the [releases page](https://gitlab.com/thehautfil/kado/-/releases). Requires Android 12 or later. Kado does not update itself: install new versions over the old one.

## Build

You need a JDK (17 or later) and the Android SDK (platform 37).

```sh
./gradlew testDebugUnitTest assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`.

## Code layout

Names and comments are in French.

| File | Role |
|---|---|
| `Anniversaires.kt` | parsing dates, ages, sorting, moods (unit tested, no Android dependency) |
| `Contacts.kt` | reading the contacts |
| `Carnet.kt` | adding a date to the contacts, in the chosen account |
| `Export.kt` | vCard backup and sharing |
| `Dessin.kt` | drawing the widgets, depending on their size |
| `Widgets.kt` | the three widgets and their updates |
| `Moi.kt` | the user's own birthday, kept in the app |
| `Souhaits.kt` | birthdays already wished |
| `FeteActivity.kt` | the full-screen party |
| `MainActivity.kt`, `AjoutActivity.kt`, `ExportActivity.kt` | main screen, birthday form, export |
| `Ecran.kt` | layout shared by the screens |

English texts are in `app/src/main/res/values/strings.xml`, French ones in `values-fr`. Translations are welcome.

The drawings are in `app/src/main/res/drawable-nodpi`. The scripts in `outils` export them from mockups that are not part of this repository.

## License

Copyright (C) 2026 theophile

Kado, code and artwork, is free software released under the [GNU GPL version 3](LICENSE) (`GPL-3.0-only`). It comes with no warranty.

The Nunito font keeps its own license, the SIL OFL (`app/LICENCE-NUNITO.txt`).
