package fr.kado.anniversaires

import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.ContactsContract.Contacts as Fiches
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException

/** Deux sorties au format vCard, que toute app Contacts sait importer. */
object Export {
    const val TYPE = "text/x-vcard"
    const val NOM = "anniversaires.vcf"

    fun fichier(c: Context) = File(c.cacheDir, NOM)

    /** Fiches complètes (numéros, photos…) des personnes choisies. Renvoie leur nombre. */
    fun sauvegarder(c: Context, personnes: List<Personne>, cible: Uri): Int {
        // Tout est lu avant d'ouvrir la cible : un échec ne laisse pas un fichier tronqué.
        val fiches = personnes.mapNotNull { it.contact }.distinct().map { contact ->
            val cle = Uri.parse(contact).pathSegments[2]
            c.contentResolver.openInputStream(Uri.withAppendedPath(Fiches.CONTENT_VCARD_URI, Uri.encode(cle)))!!.use { it.readBytes() }
        }
        c.contentResolver.openOutputStream(cible, "wt")!!.use { sortie -> fiches.forEach(sortie::write) }
        return fiches.size
    }

    /** Noms et dates seulement. */
    fun partager(c: Context, personnes: List<Personne>) {
        val uri = fichierPartage(c, personnes)
        val envoi = Intent(Intent.ACTION_SEND).setType(TYPE).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        envoi.clipData = ClipData.newRawUri("", uri)
        c.startActivity(Intent.createChooser(envoi, null))
    }

    private fun fichierPartage(c: Context, personnes: List<Personne>): Uri {
        fichier(c).writeText(personnes.sortedBy { it.nom }.joinToString("", transform = Anniversaires::vcard))
        return Uri.parse("content://${c.packageName}.partage/$NOM")
    }
}

/** Donne accès au seul fichier partagé, en lecture, à l'app que l'utilisateur a choisie. */
class PartageProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri) = Export.TYPE

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r" || uri.path != "/${Export.NOM}") throw FileNotFoundException()
        return ParcelFileDescriptor.open(Export.fichier(context!!), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, colonnes: Array<String>?, s: String?, a: Array<String>?, t: String?): Cursor {
        val noms = colonnes ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        return MatrixCursor(noms).apply {
            addRow(noms.map { if (it == OpenableColumns.DISPLAY_NAME) Export.NOM else if (it == OpenableColumns.SIZE) Export.fichier(context!!).length() else null })
        }
    }

    override fun insert(uri: Uri, v: ContentValues?) = null
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
}
