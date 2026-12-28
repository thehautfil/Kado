package fr.kado.anniversaires

import android.accounts.AccountManager
import android.content.ContentProviderOperation
import android.content.ContentProviderOperation.newDelete
import android.content.ContentProviderOperation.newInsert
import android.content.ContentProviderOperation.newUpdate
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Contacts as Fiches
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import android.provider.ContactsContract.RawContacts.DefaultAccount.DefaultAccountAndState

/** Écrit les anniversaires dans le répertoire du téléphone ; DAVx⁵, Google… se chargent de synchroniser. */
class Carnet(private val c: Context) {
    data class Compte(val nom: String?, val type: String?)
    data class Fiche(val id: Long, val nom: String)

    private val r: ContentResolver = c.contentResolver
    private val local = Compte(RawContacts.getLocalAccountName(c), RawContacts.getLocalAccountType(c))

    /** Types de comptes dont l'appli de synchronisation renvoie les modifications au serveur. */
    private val synchronises = ContentResolver.getSyncAdapterTypes()
        .filter { it.authority == ContactsContract.AUTHORITY && it.supportsUploading() }.map { it.accountType }.toSet()

    fun estLocal(compte: Compte) = compte.type == null || compte.type == local.type || compte.type == "vnd.sec.contact.phone"
    /** « Google : adresse » ; deux services peuvent porter la même adresse. */
    fun libelle(compte: Compte): String {
        val service = AccountManager.get(c).authenticatorTypes.firstOrNull { it.type == compte.type }?.let {
            runCatching { c.packageManager.getResourcesForApplication(it.packageName).getString(it.labelId) }.getOrNull()
        }
        return if (service == null) compte.nom.orEmpty() else c.getString(R.string.compte, service, compte.nom.orEmpty())
    }

    private fun modifiable(compte: Compte) = estLocal(compte) || compte.type in synchronises

    /** Comptes où créer une fiche, le plus probable en tête. */
    fun comptes(): List<Compte> {
        val vus = mutableMapOf<Compte, Int>()
        r.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE), "${RawContacts.DELETED} = 0", null, null)?.use {
            while (it.moveToNext()) vus.merge(Compte(it.getString(0), it.getString(1)), 1, Int::plus)
        }
        // Un carnet encore vide n'apparaît que dans les réglages.
        r.query(ContactsContract.Settings.CONTENT_URI, arrayOf(ContactsContract.Settings.ACCOUNT_NAME, ContactsContract.Settings.ACCOUNT_TYPE), null, null, null)?.use {
            while (it.moveToNext()) vus.merge(Compte(it.getString(0), it.getString(1)), 0, Int::plus)
        }
        val liste = vus.filterKeys(::modifiable).entries.sortedByDescending { it.value }.map { it.key }
        val avecLocal = if (liste.any(::estLocal)) liste else liste + local
        if (Build.VERSION.SDK_INT < 36) return avecLocal

        // Depuis Android 16, un compte en ligne choisi par défaut interdit les nouvelles fiches locales.
        val defaut = runCatching { RawContacts.DefaultAccount.getDefaultAccountForNewContacts(r) }.getOrNull()
        val compte = defaut?.account?.let { Compte(it.name, it.type) } ?: return avecLocal
        val enLigne = defaut.state == DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_CLOUD
        return listOf(compte) + avecLocal.filter { it != compte && !(enLigne && estLocal(it)) }
    }

    fun fiches(): List<Fiche> = buildList {
        r.query(Fiches.CONTENT_URI, arrayOf(Fiches._ID, Fiches.DISPLAY_NAME_PRIMARY), null, null, Fiches.SORT_KEY_PRIMARY)?.use {
            while (it.moveToNext()) it.getString(1)?.trim()?.ifEmpty { null }?.let { nom -> add(Fiche(it.getLong(0), nom)) }
        }
    }

    /** Une fiche réunit parfois plusieurs sources : une par compte où la personne figure. */
    private fun sources(f: Fiche): Map<Long, Compte> = buildMap {
        r.query(
            RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
            "${RawContacts.CONTACT_ID} = ? AND ${RawContacts.DELETED} = 0", arrayOf(f.id.toString()), null,
        )?.use { while (it.moveToNext()) put(it.getLong(0), Compte(it.getString(1), it.getString(2))) }
    }

    private class Date(val ligne: Long, val source: Long, val texte: String?)

    private fun dates(f: Fiche): List<Date> = buildList {
        r.query(
            Data.CONTENT_URI, arrayOf(Data._ID, Data.RAW_CONTACT_ID, Event.START_DATE),
            "${Data.CONTACT_ID} = ? AND ${Data.MIMETYPE} = ? AND ${Event.TYPE} = ${Event.TYPE_BIRTHDAY}",
            arrayOf(f.id.toString(), Event.CONTENT_ITEM_TYPE), null,
        )?.use { while (it.moveToNext()) add(Date(it.getLong(0), it.getLong(1), it.getString(2))) }
    }

    fun dateActuelle(f: Fiche): String? = dates(f).firstOrNull()?.texte

    /** La fiche touchée dans la liste, même si une synchronisation l'a déplacée entre-temps. */
    fun fiche(contact: Uri): Fiche? = Fiches.lookupContact(r, contact)?.let { uri ->
        r.query(uri, arrayOf(Fiches._ID, Fiches.DISPLAY_NAME_PRIMARY), null, null, null)?.use { if (it.moveToFirst()) Fiche(it.getLong(0), it.getString(1).orEmpty()) else null }
    }

    private fun datesModifiables(f: Fiche): List<Date> {
        val modifiables = sources(f).filterValues(::modifiable).keys
        return dates(f).filter { it.source in modifiables }
    }

    /** Faux quand la date vient seulement d'une app en lecture seule. */
    fun peutModifier(f: Fiche) = datesModifiables(f).isNotEmpty()

    fun modifier(f: Fiche, date: String) =
        appliquer(datesModifiables(f).map { newUpdate(ContentUris.withAppendedId(Data.CONTENT_URI, it.ligne)).withValue(Event.START_DATE, date).build() })

    /** Retire la date et garde le contact. */
    fun retirer(f: Fiche) = appliquer(datesModifiables(f).map { newDelete(ContentUris.withAppendedId(Data.CONTENT_URI, it.ligne)).build() })

    fun creer(nom: String, date: String, compte: Compte) = appliquer(nouvelle(nom, date, compte))

    /** Complète une fiche, ou remplace sa date. [secours] ne sert que si elle est en lecture seule (WhatsApp…). */
    fun completer(f: Fiche, date: String, secours: Compte) {
        val sources = sources(f)
        val modifiables = sources.filterValues(::modifiable).keys
        if (peutModifier(f)) return modifier(f, date)
        modifiables.firstOrNull()?.let { return appliquer(listOf(evenement(date).withValue(Data.RAW_CONTACT_ID, it).build())) }

        appliquer(nouvelle(f.nom, date, secours) + sources.keys.map { id ->
            newUpdate(ContactsContract.AggregationExceptions.CONTENT_URI)
                .withValue(ContactsContract.AggregationExceptions.TYPE, ContactsContract.AggregationExceptions.TYPE_KEEP_TOGETHER)
                .withValueBackReference(ContactsContract.AggregationExceptions.RAW_CONTACT_ID1, 0)
                .withValue(ContactsContract.AggregationExceptions.RAW_CONTACT_ID2, id).build()
        })
    }

    private fun evenement(date: String) = newInsert(Data.CONTENT_URI).withValue(Data.MIMETYPE, Event.CONTENT_ITEM_TYPE)
        .withValue(Event.TYPE, Event.TYPE_BIRTHDAY).withValue(Event.START_DATE, date)

    private fun nouvelle(nom: String, date: String, compte: Compte) = listOf(
        newInsert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_NAME, compte.nom).withValue(RawContacts.ACCOUNT_TYPE, compte.type).build(),
        newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
            .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, nom).build(),
        evenement(date).withValueBackReference(Data.RAW_CONTACT_ID, 0).build(),
    )

    private fun appliquer(ops: List<ContentProviderOperation>) {
        r.applyBatch(ContactsContract.AUTHORITY, ArrayList(ops))
    }
}
