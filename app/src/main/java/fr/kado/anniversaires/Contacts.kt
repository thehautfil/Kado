package fr.kado.anniversaires

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.Contacts as Fiches
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.Groups

object Contacts {
    /** [illisibles] : « Nom : date » des anniversaires dont le format n'est pas reconnu. */
    class Lecture(val personnes: List<Personne>, val illisibles: List<String>)

    fun autorise(c: Context) =
        c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun lire(c: Context, avecGroupes: Boolean = false): Lecture {
        val groupes = if (avecGroupes) groupes(c) else emptyMap()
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
                    personnes += Personne(nom, date, Fiches.getLookupUri(it.getLong(0), it.getString(1))?.toString(), it.getString(4), groupes[it.getLong(0)].orEmpty())
                } else if (!brut.isNullOrBlank()) {
                    illisibles += "$nom : $brut"
                }
            }
        }
        return Lecture(Anniversaires.sansDoublons(personnes), illisibles.distinct())
    }

    /** Noms des groupes de chaque contact, tous comptes confondus : DAVx⁵ et Google les rangent au même endroit. */
    private fun groupes(c: Context): Map<Long, Set<String>> {
        val titres = mutableMapOf<Long, String>()
        c.contentResolver.query(
            Groups.CONTENT_URI, arrayOf(Groups._ID, Groups.TITLE),
            // Ni les favoris ni le groupe « Mes contacts », où chaque fiche entre d'office.
            "${Groups.DELETED} = 0 AND ${Groups.AUTO_ADD} = 0 AND ${Groups.FAVORITES} = 0", null, null,
        )?.use { while (it.moveToNext()) it.getString(1)?.removePrefix("System Group: ")?.trim()?.ifEmpty { null }?.let { t -> titres[it.getLong(0)] = t } }
        val membres = mutableMapOf<Long, MutableSet<String>>()
        c.contentResolver.query(
            Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, GroupMembership.GROUP_ROW_ID),
            "${Data.MIMETYPE} = ?", arrayOf(GroupMembership.CONTENT_ITEM_TYPE), null,
        )?.use { while (it.moveToNext()) titres[it.getLong(1)]?.let { t -> membres.getOrPut(it.getLong(0)) { mutableSetOf() } += t } }
        return membres
    }
}
