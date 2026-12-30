package fr.kado.anniversaires

import java.time.DateTimeException
import java.time.LocalDate
import java.time.MonthDay
import java.time.Year
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Date de naissance ; [annee] est nulle quand le contact ne l'indique pas. */
data class Naissance(val jour: MonthDay, val annee: Int?) {
    /** Le 29 février se fête le 28 les années non bissextiles. */
    fun dansAnnee(a: Int): LocalDate = jour.atYear(a)

    fun prochaine(depuis: LocalDate): LocalDate =
        dansAnnee(depuis.year).takeIf { it >= depuis } ?: dansAnnee(depuis.year + 1)

    fun ageLe(date: LocalDate): Int? = annee?.let { date.year - it }?.takeIf { it > 0 }
}

data class Personne(
    val nom: String,
    val naissance: Naissance,
    val contact: String? = null,
    val photo: String? = null,
    val groupes: Set<String> = emptySet(),
)

/** [jours] vaut -1 pour un anniversaire fêté hier. */
data class Echeance(val personne: Personne, val date: LocalDate, val jours: Int) {
    val age: Int? get() = personne.naissance.ageLe(date)
}

enum class Humeur { ENDORMI, JUGE, EMERVEILLE, PANIQUE, FETE, TRISTE }

data class Planning(val vedettes: List<Echeance>, val suite: List<Echeance>) {
    val jours get() = vedettes.first().jours
    val humeur
        get() = when {
            jours < 0 -> Humeur.TRISTE
            jours == 0 -> Humeur.FETE
            jours == 1 -> Humeur.PANIQUE
            jours <= 7 -> Humeur.EMERVEILLE
            jours <= 30 -> Humeur.JUGE
            else -> Humeur.ENDORMI
        }
}

object Anniversaires {
    private val FORMAT = Regex("""^(?:(\d{4})-?|--)(\d{2})-?(\d{2})(?:[T ].*)?$""")

    /**
     * Lit les formats qu'écrivent les applis de contacts : 1990-05-14, 19900514, --05-14, --0514,
     * avec une heure éventuelle. 1604 et 0000 servent d'« année inconnue » à certaines d'entre elles.
     * Renvoie null si la date est illisible.
     */
    fun lire(texte: String?): Naissance? {
        val (a, m, j) = FORMAT.find(texte?.trim() ?: return null)?.destructured ?: return null
        return try {
            val annee = a.toIntOrNull()?.takeIf { it != 1604 && it != 0 }
            val jour = MonthDay.of(m.toInt(), j.toInt())
            if (annee != null && jour == MonthDay.of(2, 29) && !Year.isLeap(annee.toLong())) null
            else Naissance(jour, annee)
        } catch (_: DateTimeException) {
            null
        }
    }

    /** Format des contacts Android : 1990-05-14, ou --05-14 sans l'année. Null si la date n'existe pas ou est à venir. */
    fun ecrire(jour: Int, mois: Int, annee: Int?, aujourdhui: LocalDate): String? {
        val texte = (annee?.let { "%04d-".format(Locale.ROOT, it) } ?: "--") + "%02d-%02d".format(Locale.ROOT, mois, jour)
        val n = lire(texte)?.takeIf { it.annee == annee } ?: return null
        return texte.takeIf { annee == null || (annee >= 1850 && n.dansAnnee(annee) <= aujourdhui) }
    }

    /** Fiche réduite au nom et à la date, pour un partage sans numéro ni adresse. */
    fun vcard(p: Personne): String {
        val nom = p.nom.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(Regex("\\s+"), " ")
        val date = p.naissance.run { (annee?.let { "%04d-".format(Locale.ROOT, it) } ?: "--") + "%02d-%02d".format(Locale.ROOT, jour.monthValue, jour.dayOfMonth) }
        return "BEGIN:VCARD\r\nVERSION:3.0\r\nN:;$nom;;;\r\nFN:$nom\r\nBDAY:$date\r\nEND:VCARD\r\n"
    }

    /** Une page de widget par date à venir ; la première est celle qu'on affiche d'office. */
    fun pages(personnes: List<Personne>, aujourdhui: LocalDate, souhaites: Set<String> = emptySet()): List<Planning> {
        val premiere = planning(personnes, aujourdhui, souhaites) ?: return emptyList()
        val dates = premiere.suite.groupBy { it.jours }.toSortedMap()
        return listOf(premiere) + dates.map { (j, groupe) -> Planning(groupe, premiere.suite.filter { it.jours > j }) }
    }

    /**
     * Rang de l'anniversaire de l'utilisateur parmi les pages, [jours] avant celui-ci : premier le jour même ;
     * la veille, il laisse passer un proche à fêter hier, aujourd'hui ou demain. Null les autres jours.
     */
    fun placeDeMoi(pages: List<Planning>, jours: Int): Int? = when (jours) {
        0 -> 0
        1 -> if (pages.isNotEmpty() && pages.first().jours <= 1) 1 else 0
        else -> null
    }

    /** Un même contact présent dans deux comptes n'apparaît qu'une fois ; la fiche avec l'année gagne. */
    fun sansDoublons(personnes: List<Personne>): List<Personne> =
        personnes.groupBy { it.nom.trim().lowercase() to it.naissance.jour }.values.flatMap { fiches ->
            val datees = fiches.filter { it.naissance.annee != null }.distinctBy { it.naissance.annee }
            datees.ifEmpty { listOf(fiches.first()) }.map { p ->
                p.copy(groupes = fiches.filter { it.naissance.annee == null || it.naissance.annee == p.naissance.annee }.flatMap { it.groupes }.toSet())
            }
        }

    /** Contacts de chaque groupe, par ordre alphabétique ; deux comptes peuvent avoir chacun leur « Famille ». */
    fun parGroupe(personnes: List<Personne>): Map<String, Set<String>> {
        val groupes = sortedMapOf<String, Pair<String, MutableSet<String>>>()
        personnes.forEach { p ->
            p.groupes.forEach { g -> groupes.getOrPut(g.trim().lowercase()) { g.trim() to mutableSetOf() }.second.addAll(listOfNotNull(p.contact)) }
        }
        return groupes.values.filter { it.second.isNotEmpty() }.associate { it }
    }

    /** Ce qui retient qu'un anniversaire a été souhaité, sans dépendre de la fiche du contact. */
    fun cleSouhait(p: Personne, date: LocalDate) = "$date|${p.nom.trim().lowercase()}"

    fun fetes(personnes: List<Personne>, date: LocalDate) = personnes.filter { it.naissance.dansAnnee(date.year) == date }.sortedBy { it.nom }

    /** « Hier » ne passe devant que si rien n'est prévu aujourd'hui ni demain, et si on ne l'a pas déjà souhaité. */
    fun planning(personnes: List<Personne>, aujourdhui: LocalDate, souhaites: Set<String> = emptySet()): Planning? {
        if (personnes.isEmpty()) return null
        val aVenir = personnes.map {
            val date = it.naissance.prochaine(aujourdhui)
            Echeance(it, date, ChronoUnit.DAYS.between(aujourdhui, date).toInt())
        }.sortedWith(compareBy({ it.jours }, { it.personne.nom }))

        val proche = aVenir.first().jours
        if (proche >= 2) {
            val hier = aujourdhui.minusDays(1)
            val rates = fetes(personnes, hier).filter { cleSouhait(it, hier) !in souhaites }
            if (rates.isNotEmpty()) return Planning(rates.map { Echeance(it, hier, -1) }, aVenir)
        }
        return Planning(aVenir.filter { it.jours == proche }, aVenir.filter { it.jours > proche })
    }
}
