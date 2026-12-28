package fr.kado.anniversaires

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.CheckBox
import java.time.LocalDate
import kotlin.concurrent.thread

/** Choix des personnes à exporter, une par une ou par groupe de contacts. */
class ExportActivity : Ecran() {
    /** Fiches cochées, repérées par leur adresse : deux homonymes restent distincts. */
    private val choisis = mutableSetOf<String>()
    private val cases = mutableListOf<Pair<CheckBox, Set<String>>>()
    private var personnes: List<Personne> = emptyList()
    private var calcul = false

    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        if (!Contacts.autorise(this)) return finish()
        etat?.getStringArrayList(CHOISIS)?.let(choisis::addAll)
        thread {
            val lues = Contacts.lire(this, avecGroupes = true).personnes.filter { it.contact != null }.sortedBy { it.nom.lowercase() }
            runOnUiThread { if (!isDestroyed) afficher(lues) }
        }
    }

    override fun onSaveInstanceState(etat: Bundle) {
        super.onSaveInstanceState(etat)
        etat.putStringArrayList(CHOISIS, ArrayList(choisis))
    }

    private fun afficher(lues: List<Personne>) {
        personnes = lues
        val tous = lues.mapNotNull { it.contact }.toSet()
        choisis.retainAll(tous)
        page.addView(ligne(getString(R.string.exporter_titre), 28f, 900, texte).apply { isAccessibilityHeading = true })
        case(getString(R.string.tous, tous.size), tous, 800, 16)
        val groupes = Anniversaires.parGroupe(lues)
        if (groupes.isNotEmpty()) {
            section(R.string.groupes)
            groupes.forEach { (nom, membres) -> case(getString(R.string.groupe, nom, membres.size), membres, 800, 4) }
        }
        section(R.string.personnes)
        lues.forEach { p -> case("${p.nom}, ${Dessin.date(this, p.naissance.dansAnnee(2000))}", setOf(p.contact!!), 600, 0) }

        pied.addView(bouton(getString(R.string.partager)) { siChoix { Export.partager(this, selection(personnes)) } }, marge(12))
        pied.addView(ligne(getString(R.string.partager_aide), 13f, 600, doux).apply { gravity = Gravity.CENTER }, marge(4))
        pied.addView(bouton(getString(R.string.sauvegarder)) { siChoix(::choisirFichier) }, marge(12))
        pied.addView(ligne(getString(R.string.sauvegarder_aide), 13f, 600, doux).apply { gravity = Gravity.CENTER }, marge(4).apply { bottomMargin = dp(12) })
        actualiser()
    }

    private fun case(titre: String, fiches: Set<String>, gras: Int, haut: Int) {
        val case = CheckBox(this).apply {
            text = titre; textSize = 17f; typeface = Dessin.police(context, gras); setTextColor(this@ExportActivity.texte)
            minHeight = dp(48); setPadding(dp(8), 0, 0, 0)
            isSaveEnabled = false
            setOnCheckedChangeListener { _, coche ->
                if (calcul) return@setOnCheckedChangeListener
                if (coche) choisis += fiches else choisis -= fiches
                actualiser()
            }
        }
        cases += case to fiches
        page.addView(case, marge(haut))
    }

    /** Un groupe est coché quand toutes ses personnes le sont. */
    private fun actualiser() {
        calcul = true
        cases.forEach { (case, fiches) -> case.isChecked = fiches.isNotEmpty() && choisis.containsAll(fiches) }
        calcul = false
    }

    private fun selection(parmi: List<Personne>) = parmi.filter { it.contact in choisis }
    private fun siChoix(action: () -> Unit) = if (choisis.isEmpty()) message(getString(R.string.personne_choisie)) else action()

    private fun choisirFichier() = startActivityForResult(
        Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(Export.TYPE)
            .putExtra(Intent.EXTRA_TITLE, "kado-${LocalDate.now()}.vcf"),
        SAUVEGARDE,
    )

    @Deprecated("L'équivalent récent demande AndroidX")
    override fun onActivityResult(code: Int, resultat: Int, data: Intent?) {
        val cible: Uri = data?.data ?: return
        if (code != SAUVEGARDE || resultat != RESULT_OK) return
        thread {
            // Relu ici : l'écran a pu être recréé pendant le choix du fichier.
            val n = runCatching { Export.sauvegarder(this, selection(Contacts.lire(this).personnes), cible) }.getOrNull()?.takeIf { it > 0 }
            runOnUiThread { message(if (n == null) getString(R.string.sauvegarde_ratee) else resources.getQuantityString(R.plurals.sauvegarde_ok, n, n)) }
        }
    }

    private companion object { const val SAUVEGARDE = 2; const val CHOISIS = "choisis" }
}
