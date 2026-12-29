package fr.kado.anniversaires

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** L'anniversaire de l'utilisateur, gardé dans l'app et jamais dans les contacts. */
object Moi {
    private const val DATE = "moi"
    private const val FICHE = "moi_fiche"
    private const val VUE = "moi_fete_vue"

    private fun prefs(c: Context) = c.getSharedPreferences("kado", Context.MODE_PRIVATE)

    fun naissance(c: Context): Naissance? = Anniversaires.lire(prefs(c).getString(DATE, null))

    /** [fiche] : nom du contact qui est l'utilisateur lui-même, pour ne pas le fêter deux fois. */
    fun enregistrer(c: Context, date: String, fiche: String?) =
        prefs(c).edit().putString(DATE, date).putString(FICHE, fiche).remove(VUE).apply()

    fun retirer(c: Context) = prefs(c).edit().remove(DATE).remove(FICHE).remove(VUE).apply()

    /** La fête a-t-elle déjà été jouée aujourd'hui ? Le widget ouvre alors l'app. */
    fun feteVue(c: Context) = prefs(c).getString(VUE, null) == LocalDate.now().toString()

    fun noterFete(c: Context) = prefs(c).edit().putString(VUE, LocalDate.now().toString()).apply()

    fun sansMoi(c: Context, personnes: List<Personne>): List<Personne> {
        val moi = naissance(c) ?: return personnes
        val fiche = prefs(c).getString(FICHE, null) ?: return personnes
        return personnes.filterNot { it.nom == fiche && it.naissance.jour == moi.jour }
    }

    /** Ajoute l'anniversaire de l'utilisateur aux pages du widget, la veille et le jour même. */
    fun ajouter(c: Context, pages: List<Planning>, jour: LocalDate): List<Etat> {
        val etats = pages.map(Etat::Pret)
        val moi = naissance(c) ?: return etats
        val date = moi.prochaine(jour)
        val place = Anniversaires.placeDeMoi(pages, ChronoUnit.DAYS.between(jour, date).toInt()) ?: return etats
        val proches = pages.firstOrNull()?.let { it.vedettes + it.suite }.orEmpty()
        val fete = date == jour
        val page = Etat.Moi(fete, moi.ageLe(date).takeIf { fete }, proches.filter { fete && it.jours == 0 }.map { it.personne.nom }, proches.filter { it.jours > 0 })
        return etats.toMutableList<Etat>().apply { add(place, page) }
    }
}
