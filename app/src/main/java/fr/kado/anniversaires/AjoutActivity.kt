package fr.kado.anniversaires

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import kotlin.concurrent.thread

/**
 * Ajoute un anniversaire aux contacts : complète la fiche si la personne existe déjà, sinon en crée une.
 * Avec l'adresse d'un contact, modifie, partage ou retire sa date.
 */
class AjoutActivity : Ecran() {
    private lateinit var nom: AutoCompleteTextView
    private lateinit var jour: EditText
    private lateinit var mois: Spinner
    private lateinit var annee: EditText
    private lateinit var compte: Spinner
    private var fiches: Map<String, List<Carnet.Fiche>> = emptyMap()
    private var comptes: List<Carnet.Compte> = emptyList()
    private var modifiee: Carnet.Fiche? = null
    private var apresAccord: () -> Unit = {}
    private val prefs by lazy { getSharedPreferences("kado", MODE_PRIVATE) }

    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        if (!Contacts.autorise(this)) return finish()

        page.addView(ligne(getString(if (intent.data == null) R.string.ajouter else R.string.modifier), 28f, 900, texte).apply { isAccessibilityHeading = true })
        nom = AutoCompleteTextView(this).apply {
            threshold = 2
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME or InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        val aide = ligne("", 15f, 600, doux)
        val titre = ligne("", 20f, 800, texte)
        if (intent.data == null) {
            champ(R.string.nom, nom)
            page.addView(aide, marge(4))
        } else page.addView(titre, marge(12))

        jour = nombre()
        mois = Spinner(this).apply { adapter = liste(Month.entries.map { it.getDisplayName(TextStyle.FULL, Dessin.langue(context)) }); setSelection(LocalDate.now().monthValue - 1) }
        annee = nombre().apply { hint = getString(R.string.facultatif) }
        page.addView(LinearLayout(this).apply {
            listOf(Triple(R.string.jour, jour, 1f), Triple(R.string.mois, mois, 2f), Triple(R.string.annee, annee, 1.6f)).forEach { (titre, vue, poids) ->
                addView(colonne().apply { etiquette(this, titre, vue) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, poids).apply { marginEnd = dp(8) })
            }
        }, marge(20))

        compte = Spinner(this)
        val zoneCompte = colonne().apply { etiquette(this, R.string.enregistrer_dans, compte); visibility = View.GONE }
        page.addView(zoneCompte, marge(20))
        page.addView(bouton(getString(R.string.enregistrer)) { enregistrer() }, marge(28))
        intent.data?.let { return modifier(it, titre, etat == null) }

        fun actualiser() {
            val trouvees = trouvees()
            aide.text = when (trouvees.size) {
                0 -> if (nom.text.isBlank()) "" else getString(R.string.fiche_nouvelle)
                1 -> getString(R.string.fiche_existante)
                else -> getString(R.string.fiche_homonymes)
            }
            zoneCompte.visibility = if (trouvees.isEmpty() && comptes.size > 1) View.VISIBLE else View.GONE
        }
        nom.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) = Unit
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, n: Int) = Unit
            override fun afterTextChanged(s: Editable?) = actualiser()
        })
        thread {
            val carnet = Carnet(this)
            val f = carnet.fiches()
            val c = carnet.comptes()
            runOnUiThread {
                fiches = f.groupBy { cle(it.nom) }
                comptes = c
                nom.setAdapter(choix(f.map { it.nom }.distinct()))
                compte.adapter = liste(c.map { if (carnet.estLocal(it)) getString(R.string.ce_telephone) else carnet.libelle(it) })
                val dernier = prefs.getString("compte", null)
                compte.setSelection(c.indexOfFirst { "${it.type}/${it.nom}" == dernier }.coerceAtLeast(0))
                actualiser()
            }
        }
    }

    private fun modifier(contact: Uri, titre: TextView, remplir: Boolean) = thread {
        val carnet = Carnet(this)
        val fiche = carnet.fiche(contact)
        val date = fiche?.let(carnet::dateActuelle)?.let(Anniversaires::lire)
        val permis = fiche != null && carnet.peutModifier(fiche)
        runOnUiThread {
            if (isDestroyed) return@runOnUiThread
            if (fiche == null || date == null) return@runOnUiThread finish()
            modifiee = fiche
            titre.text = fiche.nom
            if (remplir) {
                jour.setText(date.jour.dayOfMonth.toString())
                mois.setSelection(date.jour.monthValue - 1)
                annee.setText(date.annee?.toString().orEmpty())
            }
            if (!permis) page.addView(ligne(getString(R.string.lecture_seule), 15f, 600, doux), marge(12))
            page.addView(lien(R.string.partager_date) { Export.partager(this, listOf(Personne(fiche.nom, date))) }, marge(20))
            page.addView(lien(R.string.voir_fiche) { runCatching { startActivity(Intent(Intent.ACTION_VIEW, contact)) } }, marge(4))
            if (permis) page.addView(lien(R.string.retirer) { confirmerRetrait(carnet, fiche) }, marge(4))
        }
    }.let { }

    private fun lien(titre: Int, action: () -> Unit) = bouton(getString(titre), action).apply { background = null; setTextColor(texte) }

    private fun confirmerRetrait(carnet: Carnet, fiche: Carnet.Fiche): Unit = avecAccord {
        android.app.AlertDialog.Builder(this).setTitle(R.string.retirer_titre).setMessage(getString(R.string.retirer_message, fiche.nom))
            .setPositiveButton(R.string.retirer_oui) { _, _ ->
                thread { terminer(runCatching { carnet.retirer(fiche) }.isSuccess, getString(R.string.retire, fiche.nom)) }
            }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    /** Demande l'écriture dans les contacts si besoin, puis poursuit. */
    private fun avecAccord(action: () -> Unit) {
        if (checkSelfPermission(Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED) return action()
        apresAccord = action
        requestPermissions(arrayOf(Manifest.permission.WRITE_CONTACTS), 1)
    }

    private fun terminer(reussi: Boolean, succes: String) = runOnUiThread {
        message(if (reussi) succes else getString(R.string.enregistrement_rate))
        if (reussi) finish()
    }

    private fun cle(nom: String) = nom.trim().lowercase()
    private fun trouvees() = fiches[cle(nom.text.toString())].orEmpty()
    private fun choix(l: List<String>) = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, l)

    /** Le texte de la liste fermée est dessiné ici : celui du modèle système est invisible chez Samsung. */
    private fun liste(l: List<String>) = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, l) {
        override fun getView(position: Int, vue: View?, parent: ViewGroup): View =
            ligne(getItem(position).orEmpty(), 18f, 600, texte).apply { setPadding(dp(4), dp(12), 0, dp(12)); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    }

    private fun nombre() = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER }

    private fun champ(titre: Int, vue: View) = page.addView(colonne().apply { etiquette(this, titre, vue) }, marge(20))

    private fun etiquette(dans: LinearLayout, titre: Int, vue: View) {
        vue.id = View.generateViewId()
        vue.minimumHeight = dp(52)
        dans.addView(ligne(getString(titre), 14f, 800, doux).apply { labelFor = vue.id })
        dans.addView(vue, marge(0))
    }

    override fun onRequestPermissionsResult(code: Int, noms: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, noms, r)
        if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) apresAccord() else message(getString(R.string.ecriture_refusee))
    }

    private fun enregistrer() {
        val fixe = modifiee
        if (intent.data != null && fixe == null) return
        val qui = fixe?.nom ?: nom.text.toString().trim()
        val trouvees = if (fixe != null) listOf(fixe) else trouvees()
        val texteAnnee = annee.text.toString()
        val date = jour.text.toString().toIntOrNull()?.let { Anniversaires.ecrire(it, mois.selectedItemPosition + 1, texteAnnee.toIntOrNull(), LocalDate.now()) }
        if (qui.isEmpty()) { nom.error = getString(R.string.nom_manquant); nom.requestFocus(); return }
        if (trouvees.size > 1) return message(getString(R.string.fiche_homonymes))
        if (date == null) { jour.error = getString(R.string.date_invalide); jour.requestFocus(); return }
        if (checkSelfPermission(Manifest.permission.WRITE_CONTACTS) != PackageManager.PERMISSION_GRANTED) return avecAccord(::enregistrer)
        if (fixe != null) {
            thread {
                val carnet = Carnet(this)
                if (carnet.peutModifier(fixe)) terminer(runCatching { carnet.modifier(fixe, date) }.isSuccess, getString(R.string.enregistre, qui))
                else runOnUiThread { message(getString(R.string.lecture_seule)) }
            }
            return
        }
        val cible = comptes.getOrNull(compte.selectedItemPosition) ?: return
        val fiche = trouvees.firstOrNull()
        thread {
            val carnet = Carnet(this)
            val ancienne = fiche?.let(carnet::dateActuelle)?.takeIf { it != date }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                if (ancienne == null) ecrire(carnet, qui, fiche, date, cible)
                else android.app.AlertDialog.Builder(this).setTitle(R.string.remplacer_titre)
                    .setMessage(getString(R.string.remplacer_message, fiche.nom, lisible(ancienne)))
                    .setPositiveButton(R.string.remplacer) { _, _ -> ecrire(carnet, qui, fiche, date, cible) }
                    .setNegativeButton(android.R.string.cancel, null).show()
            }
        }
    }

    private fun lisible(date: String) = Anniversaires.lire(date)?.let { n ->
        listOfNotNull(Dessin.date(this, n.jour.atYear(2000)), n.annee?.toString()).joinToString(" ")
    } ?: date

    private fun ecrire(carnet: Carnet, qui: String, fiche: Carnet.Fiche?, date: String, cible: Carnet.Compte) = thread {
        val erreur = runCatching { if (fiche != null) carnet.completer(fiche, date, cible) else carnet.creer(qui, date, cible) }.exceptionOrNull()
        if (erreur == null && fiche == null) prefs.edit().putString("compte", "${cible.type}/${cible.nom}").apply()
        terminer(erreur == null, getString(R.string.enregistre, qui))
    }
}
