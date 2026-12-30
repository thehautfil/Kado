package fr.kado.anniversaires

import android.content.Context
import java.time.LocalDate

/** Les anniversaires déjà souhaités, pour que Kado ne boude pas le lendemain. */
object Souhaits {
    private const val SOUHAITES = "souhaites"

    private fun prefs(c: Context) = c.getSharedPreferences("kado", Context.MODE_PRIVATE)

    fun lire(c: Context): Set<String> = prefs(c).getStringSet(SOUHAITES, null).orEmpty()

    /** Seuls hier et aujourd'hui servent : le reste est oublié au passage. */
    fun noter(c: Context, p: Personne, date: LocalDate, fait: Boolean) {
        val cle = Anniversaires.cleSouhait(p, date)
        val recents = lire(c).filter { it.substringBefore('|') >= LocalDate.now().minusDays(1).toString() }.toSet()
        prefs(c).edit().putStringSet(SOUHAITES, if (fait) recents + cle else recents - cle).apply()
    }
}
