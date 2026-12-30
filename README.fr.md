# Kado

<img src="fastlane/metadata/android/fr-FR/images/icon.png" width="112" alt="Kado, une boîte cadeau violette au nœud jaune">

[![Dernière version](https://gitlab.com/thehautfil/kado/-/badges/release.svg)](https://gitlab.com/thehautfil/kado/-/releases)

[English](README.md)

Widgets Android qui affichent les prochains anniversaires de tes contacts, présentés par Kado, une boîte cadeau dont l'humeur change à l'approche du jour J.

<p>
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/1.png" width="24%" alt="Écran d’accueil avec les widgets large et petit">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/2.png" width="24%" alt="Écran d’accueil avec le grand widget">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/3.png" width="24%" alt="Écran principal de l’app">
  <img src="fastlane/metadata/android/fr-FR/images/phoneScreenshots/4.png" width="24%" alt="Les humeurs de Kado">
</p>

- Les dates viennent du répertoire du téléphone, quel que soit le compte (Google, CardDAV via DAVx⁵…).
- Tu peux ajouter, modifier ou retirer un anniversaire depuis l'app : tout est enregistré dans tes contacts.
- L'export concerne tout le monde, un groupe ou quelques personnes : fiches complètes, ou noms et dates seulement.
- L'app n'a pas la permission Internet : rien ne quitte le téléphone.
- Android 12 minimum.

## Télécharger

L'app signée est sur la [page des versions](https://gitlab.com/thehautfil/kado/-/releases). Il faut Android 12 ou plus récent. Kado ne se met pas à jour tout seul : installe les nouvelles versions par-dessus l'ancienne.

## Compiler

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew testDebugUnitTest assembleDebug
```

L'APK se trouve ensuite dans `app/build/outputs/apk/debug/`.

## Organisation

| Fichier | Rôle |
|---|---|
| `Anniversaires.kt` | lecture des dates, âge, tri, humeur (testé, sans dépendance Android) |
| `Contacts.kt` | lecture du répertoire |
| `Carnet.kt` | ajout d'une date dans les contacts, sur le compte choisi |
| `Export.kt` | sauvegarde et partage au format vCard |
| `Dessin.kt` | dessin des widgets, selon leur taille |
| `Widgets.kt` | les trois widgets et leur mise à jour |
| `Moi.kt` | l'anniversaire de l'utilisateur, gardé dans l'app |
| `Souhaits.kt` | les anniversaires déjà souhaités |
| `FeteActivity.kt` | la fête en plein écran |
| `MainActivity.kt`, `AjoutActivity.kt` | l'écran principal et la saisie d'un anniversaire |
| `Ecran.kt` | mise en page commune aux écrans |

Les dessins sont dans `app/src/main/res/drawable-nodpi`. Les scripts du dossier `outils` les exportent depuis des maquettes qui ne font pas partie de ce dépôt.

## Licence

Copyright (C) 2026 theophile

Kado, code et dessins compris, est un logiciel libre distribué selon les termes de la [GNU GPL version 3](LICENSE) (`GPL-3.0-only`). Il est fourni sans aucune garantie.

La police Nunito garde sa propre licence, la SIL OFL (`app/LICENCE-NUNITO.txt`).
