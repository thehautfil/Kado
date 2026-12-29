package fr.kado.anniversaires

import android.app.AlertDialog
import android.os.Bundle
import kotlin.concurrent.thread

/** L'anniversaire de l'utilisateur, gardé dans l'app sans passer par les contacts. */
class MoiActivity : Saisie() {
    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        val actuelle = Moi.naissance(this)
        page.addView(ligne(getString(R.string.moi_titre), 28f, 900, texte).apply { isAccessibilityHeading = true })
        page.addView(ligne(getString(R.string.moi_explication), 16f, 600, doux), marge(8))
        champsDate()
        if (etat == null) actuelle?.let(::remplir)
        page.addView(bouton(getString(R.string.enregistrer)) { enregistrer() }, marge(28))
        if (actuelle != null) page.addView(lien(R.string.moi_retirer) { Moi.retirer(this); terminer(R.string.moi_retire) }, marge(4))
    }

    private fun enregistrer() {
        val date = dateSaisie() ?: return signalerDate()
        val moi = Anniversaires.lire(date) ?: return signalerDate()
        thread {
            // L'utilisateur a parfois sa propre fiche : la reconnaître évite de le fêter deux fois.
            val memes = if (!Contacts.autorise(this)) emptyList() else Contacts.lire(this).personnes
                .filter { it.naissance.jour == moi.jour && (moi.annee == null || it.naissance.annee == null || it.naissance.annee == moi.annee) }
                .map { it.nom }.distinct()
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (memes.isEmpty()) return@runOnUiThread noter(date, null)
                AlertDialog.Builder(this).setTitle(R.string.moi_fiche)
                    .setItems((memes + getString(R.string.moi_aucun)).toTypedArray()) { _, i -> noter(date, memes.getOrNull(i)) }
                    .show()
            }
        }
    }

    private fun noter(date: String, fiche: String?) {
        Moi.enregistrer(this, date, fiche)
        terminer(R.string.moi_note)
    }

    private fun terminer(texte: Int) { message(getString(texte)); finish() }
}
