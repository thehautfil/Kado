package fr.kado.anniversaires

import android.text.InputType
import android.text.TextUtils
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle

/** Écran qui demande un jour, un mois et une année facultative. */
abstract class Saisie : Ecran() {
    protected lateinit var jour: EditText
    protected lateinit var mois: Spinner
    private lateinit var annee: EditText

    protected fun champsDate() {
        jour = nombre()
        mois = Spinner(this).apply { adapter = liste(Month.entries.map { it.getDisplayName(TextStyle.FULL, Dessin.langue(context)) }); setSelection(LocalDate.now().monthValue - 1) }
        annee = nombre().apply { hint = getString(R.string.facultatif) }
        page.addView(LinearLayout(this).apply {
            listOf(Triple(R.string.jour, jour, 1f), Triple(R.string.mois, mois, 2f), Triple(R.string.annee, annee, 1.6f)).forEach { (titre, vue, poids) ->
                addView(colonne().apply { etiquette(this, titre, vue) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, poids).apply { marginEnd = dp(8) })
            }
        }, marge(20))
    }

    protected fun remplir(n: Naissance) {
        jour.setText(n.jour.dayOfMonth.toString())
        mois.setSelection(n.jour.monthValue - 1)
        annee.setText(n.annee?.toString().orEmpty())
    }

    /** La date saisie au format des contacts, ou null si elle est impossible ou à venir. */
    protected fun dateSaisie(): String? = annee.text.toString().let { a ->
        if (a.isNotEmpty() && a.toIntOrNull() == null) null
        else jour.text.toString().toIntOrNull()?.let { Anniversaires.ecrire(it, mois.selectedItemPosition + 1, a.toIntOrNull(), LocalDate.now()) }
    }

    protected fun signalerDate() { jour.error = getString(R.string.date_invalide); jour.requestFocus() }

    protected fun lien(titre: Int, action: () -> Unit) = bouton(getString(titre), action).apply { background = null; setTextColor(texte) }

    /** Le texte de la liste fermée est dessiné ici : celui du modèle système est invisible chez Samsung. */
    protected fun liste(l: List<String>) = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, l) {
        override fun getView(position: Int, vue: View?, parent: ViewGroup): View =
            ligne(getItem(position).orEmpty(), 18f, 600, texte).apply { setPadding(dp(4), dp(12), 0, dp(12)); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
    }

    private fun nombre() = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER }

    protected fun etiquette(dans: LinearLayout, titre: Int, vue: View) {
        vue.id = View.generateViewId()
        vue.minimumHeight = dp(52)
        dans.addView(ligne(getString(titre), 14f, 800, doux).apply { labelFor = vue.id })
        dans.addView(vue, marge(0))
    }
}
