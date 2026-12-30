package fr.kado.anniversaires

import java.time.LocalDate
import java.time.MonthDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnniversairesTest {
    private fun p(nom: String, date: String) = Personne(nom, Anniversaires.lire(date)!!)
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun `lit les formats des applis de contacts`() {
        val attendu = Naissance(MonthDay.of(5, 14), 1990)
        listOf("1990-05-14", "19900514", " 1990-05-14 ", "1990-05-14T00:00:00Z").forEach {
            assertEquals(it, attendu, Anniversaires.lire(it))
        }
        listOf("--05-14", "--0514", "1604-05-14", "0000-05-14").forEach {
            assertEquals(it, attendu.copy(annee = null), Anniversaires.lire(it))
        }
    }

    @Test fun `refuse les dates illisibles`() {
        listOf(null, "", "14/05/1990", "1990-13-01", "1990-02-30", "2023-02-29", "mai").forEach {
            assertNull(it, Anniversaires.lire(it))
        }
    }

    @Test fun `accepte le 29 fevrier sans annee`() =
        assertEquals(Naissance(MonthDay.of(2, 29), null), Anniversaires.lire("--02-29"))

    @Test fun `le 29 fevrier se fete le 28 hors annee bissextile`() {
        val n = Anniversaires.lire("2000-02-29")!!
        assertEquals(d("2027-02-28"), n.prochaine(d("2027-01-01")))
        assertEquals(d("2028-02-29"), n.prochaine(d("2028-02-28")))
    }

    @Test fun `passe a l'annee suivante et calcule l'age fete`() {
        val e = Anniversaires.planning(listOf(p("A", "1990-01-03")), d("2026-12-27"))!!.vedettes.single()
        assertEquals(7, e.jours)
        assertEquals(37, e.age)
    }

    @Test fun `pas d'age sans annee ni le jour de la naissance`() {
        assertNull(Anniversaires.lire("--05-14")!!.ageLe(d("2026-05-14")))
        assertNull(Anniversaires.lire("2026-05-14")!!.ageLe(d("2026-05-14")))
    }

    @Test fun `humeur selon les jours restants`() {
        val n = listOf(p("A", "1990-06-30"))
        mapOf(
            "2026-05-30" to Humeur.ENDORMI, "2026-05-31" to Humeur.JUGE, "2026-06-22" to Humeur.JUGE,
            "2026-06-23" to Humeur.EMERVEILLE, "2026-06-28" to Humeur.EMERVEILLE, "2026-06-29" to Humeur.PANIQUE,
            "2026-06-30" to Humeur.FETE, "2026-07-01" to Humeur.TRISTE, "2026-07-02" to Humeur.ENDORMI,
        ).forEach { (jour, h) -> assertEquals(jour, h, Anniversaires.planning(n, d(jour))!!.humeur) }
    }

    @Test fun `hier s'efface devant aujourd'hui et demain`() {
        val l = listOf(p("Hier", "1990-12-31"), p("Demain", "1990-01-02"))
        assertEquals(Humeur.PANIQUE, Anniversaires.planning(l, d("2027-01-01"))!!.humeur)
        val seul = Anniversaires.planning(l.take(1), d("2027-01-01"))!!
        assertEquals(Humeur.TRISTE, seul.humeur)
        assertEquals(36, seul.vedettes.single().age)
    }

    @Test fun `regroupe les anniversaires du meme jour`() {
        val pl = Anniversaires.planning(
            listOf(p("B", "1990-06-10"), p("A", "--06-10"), p("C", "1990-06-11")), d("2026-06-01"),
        )!!
        assertEquals(listOf("A", "B"), pl.vedettes.map { it.personne.nom })
        assertEquals(listOf("C"), pl.suite.map { it.personne.nom })
    }

    @Test fun `fusionne les doublons en gardant l'annee`() {
        val r = Anniversaires.sansDoublons(listOf(p("Ana", "--06-10"), p("ana ", "1990-06-10"), p("Ana", "1990-07-10")))
        assertEquals(listOf(1990, 1990), r.map { it.naissance.annee })
    }

    @Test fun `un doublon fusionne garde ses groupes`() {
        val r = Anniversaires.sansDoublons(listOf(p("Ana", "--06-10").copy(groupes = setOf("Famille")), p("Ana", "1990-06-10").copy(groupes = setOf("Travail"))))
        assertEquals(setOf("Famille", "Travail"), r.single().groupes)
    }

    @Test fun `reunit les groupes de meme nom de plusieurs comptes`() {
        val r = Anniversaires.parGroupe(listOf(
            p("Zoé", "--01-02").copy(contact = "z", groupes = setOf("Travail", "Famille")),
            p("Ana", "--06-10").copy(contact = "a", groupes = setOf("famille ")),
            p("Léo", "--07-10").copy(contact = "l"),
            p("Sam", "--08-10").copy(groupes = setOf("Sport")),
        ))
        assertEquals(listOf("Famille", "Travail"), r.keys.toList())
        assertEquals(setOf("z", "a"), r["Famille"])
    }

    @Test fun `ecrit une date que l'on sait relire`() {
        val j = d("2026-12-27")
        assertEquals("1990-05-04", Anniversaires.ecrire(4, 5, 1990, j))
        assertEquals("--02-29", Anniversaires.ecrire(29, 2, null, j))
        assertEquals("2026-12-27", Anniversaires.ecrire(27, 12, 2026, j))
        assertNull(Anniversaires.ecrire(28, 12, 2026, j))
        assertNull(Anniversaires.ecrire(31, 4, 1990, j))
        assertNull(Anniversaires.ecrire(29, 2, 2023, j))
        assertNull(Anniversaires.ecrire(4, 5, 90, j))
        assertNull(Anniversaires.ecrire(4, 5, 1604, j))
    }

    @Test fun `la fiche partagee echappe le nom`() {
        assertEquals(
            "BEGIN:VCARD\r\nVERSION:3.0\r\nN:;A\\, B\\;C D;;;\r\nFN:A\\, B\\;C D\r\nBDAY:--05-04\r\nEND:VCARD\r\n",
            Anniversaires.vcard(p("A, B;C\nD", "--05-04")),
        )
    }

    @Test fun `une page par date a venir`() {
        val l = listOf(p("A", "--06-10"), p("B", "--06-20"), p("C", "--06-20"), p("D", "--07-01"))
        val pages = Anniversaires.pages(l, d("2026-06-01"))
        assertEquals(listOf(listOf("A"), listOf("B", "C"), listOf("D")), pages.map { g -> g.vedettes.map { it.personne.nom } })
        assertEquals(listOf(3, 1, 0), pages.map { it.suite.size })
        assertEquals(0, Anniversaires.pages(emptyList(), d("2026-06-01")).size)
    }

    @Test fun `aucun contact`() = assertNull(Anniversaires.planning(emptyList(), d("2026-01-01")))

    @Test fun `mon anniversaire laisse passer les proches la veille seulement`() {
        val jour = LocalDate.of(2026, 5, 13)
        fun pages(vararg dates: String) = Anniversaires.pages(dates.map { Personne(it, Anniversaires.lire(it)!!) }, jour)
        assertEquals(0, Anniversaires.placeDeMoi(emptyList(), 0))
        assertEquals(0, Anniversaires.placeDeMoi(pages("--05-13"), 0))
        assertEquals(0, Anniversaires.placeDeMoi(emptyList(), 1))
        assertEquals(0, Anniversaires.placeDeMoi(pages("--05-15"), 1))
        for (proche in listOf("--05-12", "--05-13", "--05-14")) assertEquals(1, Anniversaires.placeDeMoi(pages(proche, "--08-01"), 1))
        assertEquals(null, Anniversaires.placeDeMoi(pages("--05-13"), 2))
        assertEquals(null, Anniversaires.placeDeMoi(pages("--05-13"), 364))
    }

    @Test fun `un anniversaire deja souhaite ne rend plus Kado triste`() {
        val jour = LocalDate.of(2026, 5, 13)
        fun p(nom: String, date: String) = Personne(nom, Anniversaires.lire(date)!!)
        val marco = p("Marco", "--05-12")
        val ada = p("Ada", "1990-05-12")
        val jeanne = p("Jeanne", "--06-01")
        val tous = listOf(marco, ada, jeanne)
        val hier = jour.minusDays(1)
        assertEquals(Humeur.TRISTE, Anniversaires.planning(tous, jour)!!.humeur)
        val un = setOf(Anniversaires.cleSouhait(marco, hier))
        assertEquals(listOf(ada), Anniversaires.planning(tous, jour, un)!!.vedettes.map { it.personne })
        val deux = un + Anniversaires.cleSouhait(ada, hier)
        assertEquals(listOf(jeanne), Anniversaires.planning(tous, jour, deux)!!.vedettes.map { it.personne })
        // Le souhait de l'an dernier ne compte plus.
        assertEquals(Humeur.TRISTE, Anniversaires.planning(listOf(marco), jour, setOf(Anniversaires.cleSouhait(marco, hier.minusYears(1))))!!.humeur)
    }

    @Test fun `le 29 fevrier se souhaite le 28 les annees non bissextiles`() {
        val p = Personne("Zoé", Anniversaires.lire("--02-29")!!)
        assertEquals(listOf(p), Anniversaires.fetes(listOf(p), LocalDate.of(2027, 2, 28)))
        assertEquals(emptyList<Personne>(), Anniversaires.fetes(listOf(p), LocalDate.of(2028, 2, 28)))
    }
}
