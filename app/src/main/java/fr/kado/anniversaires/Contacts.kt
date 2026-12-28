package fr.kado.anniversaires

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.Contacts as Fiches
import android.provider.ContactsContract.Data

object Contacts {
    /** [illisibles] : « Nom : date » des anniversaires dont le format n'est pas reconnu. */
    class Lecture(val personnes: List<Personne>, val illisibles: List<String>)

    fun autorise(c: Context) =
        c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun lire(c: Context): Lecture {
        val personnes = mutableListOf<Personne>()
        val illisibles = mutableListOf<String>()
        c.contentResolver.query(
            Data.CONTENT_URI,
            arrayOf(Data.CONTACT_ID, Data.LOOKUP_KEY, Data.DISPLAY_NAME_PRIMARY, Event.START_DATE, Data.PHOTO_THUMBNAIL_URI),
            "${Data.MIMETYPE} = ? AND ${Event.TYPE} = ${Event.TYPE_BIRTHDAY}",
            arrayOf(Event.CONTENT_ITEM_TYPE),
            null,
        )?.use {
            while (it.moveToNext()) {
                val nom = it.getString(2)?.trim()?.ifEmpty { null } ?: continue
                val brut = it.getString(3)
                val date = Anniversaires.lire(brut)
                if (date != null) {
                    personnes += Personne(nom, date, Fiches.getLookupUri(it.getLong(0), it.getString(1))?.toString(), it.getString(4))
                } else if (!brut.isNullOrBlank()) {
                    illisibles += "$nom : $brut"
                }
            }
        }
        return Lecture(Anniversaires.sansDoublons(personnes), illisibles.distinct())
    }
}
