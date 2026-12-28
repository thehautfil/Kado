# Kado

Widgets Android qui affichent les prochains anniversaires de tes contacts, présentés par Kado, une boîte cadeau dont l'humeur change à l'approche du jour J.

- Les dates viennent du répertoire du téléphone, quel que soit le compte (Google, CardDAV via DAVx⁵…).
- L'app n'a pas la permission Internet : rien ne quitte le téléphone.
- Android 13 minimum.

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
| `MainActivity.kt`, `AjoutActivity.kt` | l'écran principal et la saisie d'un anniversaire |
| `Ecran.kt` | mise en page commune aux écrans |

Les dessins viennent de `maquettes/kado-v4.html`. Après une retouche : `node outils/export-kado.mjs`.

La police Nunito est sous licence SIL OFL (`app/LICENCE-NUNITO.txt`).
