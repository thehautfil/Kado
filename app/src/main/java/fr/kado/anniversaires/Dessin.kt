package fr.kado.anniversaires

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Ce que le widget doit montrer. */
sealed interface Etat {
    data object SansPermission : Etat
    data object Vide : Etat
    data class Pret(val planning: Planning) : Etat

    /** L'anniversaire de l'utilisateur : le jour même si [fete], sinon la veille. */
    data class Moi(val fete: Boolean, val age: Int?, val aussi: List<String>, val proches: List<Echeance>) : Etat

    /** Anniversaires listés sous Kado dans le grand widget. */
    val suite: List<Echeance>
        get() = when (this) {
            is Pret -> planning.suite
            is Moi -> proches
            else -> emptyList()
        }

    companion object {
        /** Une page par anniversaire ; la première est celle qu'on affiche d'office. */
        fun pages(c: Context, personnes: List<Personne>?, jour: LocalDate = LocalDate.now()): List<Etat> {
            val moi = fr.kado.anniversaires.Moi
            val pages = moi.ajouter(c, Anniversaires.pages(moi.sansMoi(c, personnes.orEmpty()), jour, Souhaits.lire(c)), jour)
            return when {
                personnes == null -> pages.filter { it is Moi && it.fete } + SansPermission
                else -> pages.ifEmpty { listOf(Vide) }
            }
        }
    }
}

/** Dessine un widget complet ; toutes les mesures sont en dp. La taille choisit la mise en page. */
class Dessin(private val c: Context, private val etat: Etat, private val jour: LocalDate = LocalDate.now(), private val fleche: Boolean = false) {
    private class Contenu(val fond: Int, val encre: Int, val kado: Int, val nombre: Int?, val titre: String, val message: String, val court: String, val long: String)

    private val contenu = contenu()

    /** Les chapeaux dépassent du cadre habituel : Kado rapetisse un peu pour les garder entiers. */
    private val chapeau = when (contenu.kado) {
        R.drawable.kado_noel -> .87f
        R.drawable.kado_couronne -> .95f
        else -> 1f
    }

    /** Bord gauche de Kado, dans son repère : les bras levés prennent plus de place. */
    private val bord = if (contenu.kado in listOf(R.drawable.kado_fete, R.drawable.kado_couronne)) -14 else 14

    val description: String
        get() = with(contenu) { listOfNotNull(nombre?.let { "$it ${c.getString(R.string.jours)}" } ?: titre, long.ifEmpty { null }, message.ifEmpty { null }).joinToString(". ").replace('\n', ' ') }

    /** Le texte sous le titre, une information par ligne pour l'anniversaire de l'utilisateur. */
    val details get() = contenu.long

    /**
     * Le widget est découpé en couches que l'écran d'accueil place sans les déformer, même si ses cases n'ont pas
     * exactement la taille annoncée : le fond remplit la place, le texte tient en haut à gauche, Kado en bas à droite.
     */
    enum class Couche { FOND, KADO, TEXTE, LISTE }

    /** Le widget complet, d'un seul bloc. */
    fun image(l: Float, h: Float, densite: Float) = dessiner(l, h, densite, Couche.entries.toSet())

    /** Une seule couche ; la liste est recadrée sur la partie blanche, les autres sur la partie colorée. */
    fun couche(quoi: Couche, l: Float, h: Float, densite: Float): Bitmap {
        val haut = if (estGrand(l, h)) hautListe(h) else h
        return if (quoi == Couche.LISTE) dessiner(l, h - haut, densite, setOf(quoi), l, h, haut) else dessiner(l, haut, densite, setOf(quoi), l, h)
    }

    private fun dessiner(l: Float, h: Float, densite: Float, quoi: Set<Couche>, entiereL: Float = l, entiereH: Float = h, depuis: Float = 0f): Bitmap {
        val b = Bitmap.createBitmap((l * densite).toInt().coerceAtLeast(1), (h * densite).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(b).apply {
            scale(densite, densite)
            translate(0f, -depuis)
            if (Couche.FOND in quoi) drawColor(contenu.fond)
            when {
                etat is Etat.Moi -> moi(etat, entiereL, entiereH, quoi)
                estGrand(entiereL, entiereH) -> grand(entiereL, entiereH, etat.suite, quoi)
                entiereL >= 240 -> large(entiereL, entiereH, quoi)
                else -> petit(entiereL, entiereH, quoi)
            }
        }
        return b
    }

    /** Vrai quand la liste des anniversaires suivants est affichée. */
    fun estGrand(l: Float, h: Float) = l >= 240 && h >= 240 && etat.suite.isNotEmpty()

    /** Même partage que les poids de widget_face.xml. */
    private fun hautListe(h: Float) = h * .54f

    private fun Canvas.petit(l: Float, h: Float, quoi: Set<Couche>) {
        val u = minOf(l, h) * .0028f
        if (Couche.KADO in quoi) kado(l + l * .12f - 300 * u, h, u)
        if (Couche.TEXTE !in quoi) return
        var y = 12f
        y += titre(15f, y, l - 28, minOf(l, h) * .3f)
        texte(contenu.court, 15f, y, l - 30, 16f, 800, contenu.encre)
    }

    private fun Canvas.large(l: Float, h: Float, quoi: Set<Couche>) {
        val u = minOf(h * .00405f, l * .00195f) * chapeau
        val x = l - 300 * u + 10
        if (Couche.KADO in quoi) kado(x, h, u)
        if (Couche.TEXTE !in quoi) return
        val large = x + bord * u - 24
        var y = 16f
        y += titre(20f, y, x + 25 * u - 20, if (fleche) (h - 84).coerceIn(28f, 50f) else 50f)
        y += details(y, large, h)
        val place = ((h - y - 4 - (if (fleche) 50 else 12)) / 19).toInt()
        phrase(20f, y + 4, large, minOf(place, 3))
    }

    private fun Canvas.grand(l: Float, h: Float, suite: List<Echeance>, quoi: Set<Couche>) {
        val haut = hautListe(h)
        val u = minOf(haut * .0040f, l * .0022f) * chapeau
        val x = l - 300 * u + 10
        if (Couche.KADO in quoi) kado(x, haut + 1, u)
        if (Couche.LISTE in quoi) liste(l, h, haut, suite)
        if (Couche.TEXTE !in quoi) return
        val large = x + bord * u - 24
        var y = 18f
        y += titre(20f, y, x + 25 * u - 20, 50f)
        y += details(y, large, haut)
        val place = ((haut - y - 4 - (if (fleche) 50 else 6)) / 19).toInt()
        phrase(20f, y + 4, large, minOf(place, 3))
    }

    /** Le nom et la date ; sur un petit écran, une seule ligne, sinon la flèche la recouvrirait. */
    private fun Canvas.details(y: Float, large: Float, bas: Float): Float {
        val lignes = if (fleche && bas - y < 90) 1 else 2
        val entier = mesure(contenu.long, large, 16f, 800, lignes).let { it.lineCount == 0 || it.getEllipsisCount(it.lineCount - 1) == 0 }
        return texte(if (entier || lignes == 2) contenu.long else contenu.court, 20f, y, large, 16f, 800, contenu.encre, lignes)
    }

    private fun Canvas.liste(l: Float, h: Float, haut: Float, suite: List<Echeance>) {
        drawRoundRect(RectF(0f, haut, l, h + 40), 26f, 26f, Paint(1).apply { color = BLANC })
        val lignes = minOf(((h - haut - 8) / 50).toInt().coerceAtLeast(1), suite.size)
        val pas = minOf((h - haut - 8) / lignes, 62f)
        suite.take(lignes).forEachIndexed { i, e -> ligne(e, haut + 4 + pas * i, pas, l, PASTELS[i % PASTELS.size]) }
    }

    /** Place de l'animation : les images couvrent x -50..345 et y -90..258 dans le repère de Kado. */
    fun cadre(l: Float, h: Float): RectF {
        val moi = etat as Etat.Moi
        val bas = if (estGrand(l, h)) hautListe(h) else h
        val petit = l < 240
        val u = when {
            petit -> minOf((bas - (if (!moi.fete) 28 else if (moi.aussi.isEmpty()) 52 else 72)) / (if (moi.fete) 340 else 285), l * .0029f)
            moi.fete -> minOf(bas / 342, l * .00165f)
            else -> minOf(bas * .00365f, l * .00185f)
        }
        val x = l - 300 * u + (if (moi.fete) -8 else 10)
        return RectF(x - 50 * u, bas - 258 * u - 90 * u, x + 345 * u, bas)
    }

    private fun Canvas.moi(moi: Etat.Moi, l: Float, h: Float, quoi: Set<Couche>) {
        val petit = l < 240
        val place = cadre(l, h)
        val u = place.width() / 395
        if (moi.fete && Couche.FOND in quoi) rayons(place.left + 200 * u, place.bottom - 100 * u, l + h, 0f)
        if (Couche.KADO in quoi) {
            val b = BitmapFactory.decodeResource(c.resources, if (moi.fete) R.drawable.moi_fete else R.drawable.moi_secret, BitmapFactory.Options().apply { inScaled = false })
            drawBitmap(b, null, place, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        if (estGrand(l, h) && Couche.LISTE in quoi) liste(l, h, hautListe(h), moi.proches)
        if (Couche.TEXTE !in quoi) return
        val gauche = if (petit) 15f else 20f
        val large = if (petit) l - 26 else place.left + (if (moi.fete) 92 else 60) * u - gauche
        var y = if (petit) 11f else 15f
        val taille = contenu.titre.lines().minOf { reduit(it, large, if (petit) 18f else 24f) }
        y += texte(contenu.titre, gauche, y, large, taille, 900, contenu.encre, 2) + 4
        if (moi.fete) {
            val details = if (petit) contenu.court else contenu.long
            texte(details, gauche, y, large, 16f, 800, contenu.encre, 2)
        } else if (!petit) phrase(gauche, y, large, 3)
    }

    private fun Canvas.ligne(e: Echeance, y: Float, pas: Float, l: Float, couleur: Int) {
        val cy = y + pas / 2
        val photo = e.personne.photo?.let(::photo)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (photo != null) {
            p.shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                val k = 38f / minOf(photo.width, photo.height)
                setLocalMatrix(Matrix().apply { setScale(k, k); postTranslate(37 - photo.width * k / 2, cy - photo.height * k / 2) })
            }
        } else p.color = couleur
        drawCircle(37f, cy, 19f, p)
        if (photo == null) {
            val t = pinceau(17f, 900, ENCRE).apply { textAlign = Paint.Align.CENTER }
            drawText(e.personne.nom.take(1).uppercase(), 37f, cy + 6, t)
        }
        val nombre = e.jours.toString()
        val gros = pinceau(22f, 900, ENCRE)
        val unite = pinceau(13f, 800, ENCRE)
        val j = " " + c.getString(R.string.j_court)
        val lu = unite.measureText(j)
        val ln = gros.measureText(nombre)
        drawText(nombre, l - 18 - lu - ln, cy + 7, gros)
        drawText(j, l - 18 - lu, cy + 7, unite)
        val large = l - 18 - lu - ln - 10 - 68
        val nom = mesure(e.personne.nom, large, 16f, 800, 1)
        val detail = mesure(listOfNotNull(age(e), date(c, e.date)).joinToString(", "), large, 13f, 700, 1, ENCRE_DOUCE)
        val top = cy - (nom.height + detail.height) / 2f
        dessine(nom, 68f, top)
        dessine(detail, 68f, top + nom.height)
    }

    /** Les images de Kado couvrent x -20..320 et y -40..258 dans son repère de dessin. */
    private fun Canvas.kado(x: Float, bas: Float, u: Float) {
        val b = BitmapFactory.decodeResource(c.resources, contenu.kado, BitmapFactory.Options().apply { inScaled = false })
        drawBitmap(b, null, RectF(x - 20 * u, bas - 298 * u, x + 320 * u, bas), Paint(Paint.FILTER_BITMAP_FLAG))
    }

    private fun Canvas.titre(x: Float, y: Float, large: Float, taille: Float): Float {
        val n = contenu.nombre?.toString()
        if (n == null) return texte(contenu.titre, x, y + 2, large, reduit(contenu.titre, large, 28f), 900, contenu.encre) + 2
        val gros = pinceau(taille, 900, contenu.encre).apply { letterSpacing = -.02f }
        val petit = pinceau(17f, 900, contenu.encre)
        val base = y + taille * .8f
        drawText(n, x, base, gros)
        drawText(c.getString(R.string.jours), x + gros.measureText(n) + 4, base, petit)
        return taille * .98f
    }

    private fun reduit(t: String, large: Float, taille: Float): Float =
        minOf(taille, taille * (large.toInt() - 2) / pinceau(taille, 900, 0).measureText(t)).coerceAtLeast(16f)

    /** La phrase de Kado, seulement si elle tient en entier. */
    private fun Canvas.phrase(x: Float, y: Float, large: Float, lignes: Int) {
        if (lignes < 1) return
        val m = mesure(contenu.message, large, 15f, 700, lignes, contenu.encre)
        if (m.getEllipsisCount(m.lineCount - 1) == 0) dessine(m, x, y)
    }

    private fun Canvas.texte(t: String, x: Float, y: Float, large: Float, taille: Float, gras: Int, couleur: Int, lignes: Int = 1): Float {
        if (t.isEmpty()) return 0f
        return mesure(t, large, taille, gras, lignes, couleur).also { dessine(it, x, y) }.height.toFloat()
    }

    private fun Canvas.dessine(m: Layout, x: Float, y: Float) {
        save(); translate(x, y); m.draw(this); restore()
    }

    private fun mesure(t: String, large: Float, taille: Float, gras: Int, lignes: Int, couleur: Int = ENCRE): StaticLayout =
        StaticLayout.Builder.obtain(t, 0, t.length, pinceau(taille, gras, couleur), large.toInt().coerceAtLeast(1))
            .setMaxLines(lignes).setEllipsize(TextUtils.TruncateAt.END).setIncludePad(false).setLineSpacing(0f, .95f).build()

    private fun pinceau(taille: Float, gras: Int, couleur: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        textSize = taille; color = couleur; typeface = police(c, gras); isLinearText = true
    }

    private fun photo(uri: String): Bitmap? = try {
        c.contentResolver.openInputStream(Uri.parse(uri))?.use(BitmapFactory::decodeStream)
    } catch (_: Exception) { null }

    private fun age(e: Echeance) = e.age?.let { if (it == 1) c.getString(R.string.un_an) else c.getString(R.string.ans, it) }

    private fun contenu(): Contenu {
        if (etat is Etat.Moi) {
            if (!etat.fete) return Contenu(FOND_SECRET, ENCRE, 0, null, c.getString(R.string.chut), c.getString(R.string.chut_message), "", "")
            val aussi = etat.aussi.takeIf { it.isNotEmpty() }?.let { c.getString(R.string.et_aussi, liste(it.map(::prenom))) }
            val age = etat.age?.let { if (it == 1) c.getString(R.string.un_an) else c.getString(R.string.ans, it) }
            return Contenu(FOND_FETE, ENCRE, 0, null, c.getString(R.string.bon_anniversaire), "", aussi.orEmpty(), listOfNotNull(age, aussi).joinToString("\n"))
        }
        if (etat !is Etat.Pret) {
            val permission = etat == Etat.SansPermission
            return Contenu(
                0xFF9FB6D9.toInt(), ENCRE, if (permission) R.drawable.kado_normal else R.drawable.kado_detective, null,
                c.getString(if (permission) R.string.permission_titre else R.string.vide_titre),
                c.getString(if (permission) R.string.permission_message else R.string.vide_message), c.getString(R.string.touche_moi), "",
            )
        }
        val p = etat.planning
        val tete = p.vedettes.first()
        val age = age(tete).takeIf { p.vedettes.size == 1 }
        val noms = p.vedettes.map { it.personne.nom }
        val prenoms = noms.map(::prenom)
        val (fond, kado, messages) = when (p.humeur) {
            Humeur.ENDORMI -> Triple(0xFF2A1F6B, R.drawable.kado_endormi, R.array.messages_endormi)
            Humeur.JUGE -> Triple(0xFF74E0C4, costume(), R.array.messages_juge)
            Humeur.EMERVEILLE -> Triple(0xFF5CC8FF, R.drawable.kado_emerveille, R.array.messages_emerveille)
            Humeur.PANIQUE -> Triple(0xFFFF7A45, R.drawable.kado_panique, R.array.messages_panique)
            Humeur.FETE -> Triple(0xFFFF7FB2, if (p.vedettes.any { (it.age ?: 1) % 10 == 0 }) R.drawable.kado_couronne else R.drawable.kado_fete, R.array.messages_fete)
            Humeur.TRISTE -> Triple(0xFFA9BEDB, R.drawable.kado_triste, R.array.messages_triste)
        }
        val titre = when (p.humeur) {
            Humeur.TRISTE -> c.getString(R.string.hier)
            Humeur.FETE -> when (tete.age.takeIf { age != null }) {
                null -> c.getString(R.string.aujourdhui)
                1 -> c.getString(R.string.un_an_fete)
                else -> c.getString(R.string.ans_fete, tete.age)
            }
            Humeur.PANIQUE -> c.getString(R.string.demain)
            else -> ""
        }
        val detail = when {
            p.humeur == Humeur.FETE -> null
            age != null -> age
            p.jours > 1 -> date(c, tete.date)
            else -> null
        }
        return Contenu(
            fond.toInt(), if (p.humeur == Humeur.ENDORMI) BLANC else ENCRE, kado, p.jours.takeIf { it > 1 }, titre,
            c.resources.getStringArray(messages).let { it[jour.dayOfYear % it.size] },
            liste(prenoms), listOfNotNull(liste(if (noms.size == 1) noms else prenoms), detail).joinToString(", "),
        )
    }

    private fun prenom(nom: String) = nom.substringBefore(' ')

    private fun liste(l: List<String>) = when (l.size) {
        1 -> l[0]
        2 -> c.getString(R.string.et, l[0], l[1])
        else -> c.getString(R.string.et_autres, l[0], l[1], l.size - 2)
    }

    /** Entre 8 et 30 jours avant, Kado s'habille selon la saison. */
    private fun costume() = when {
        jour.monthValue == 12 -> R.drawable.kado_noel
        jour.monthValue == 10 && jour.dayOfMonth >= 15 -> R.drawable.kado_halloween
        jour.monthValue in 7..8 -> R.drawable.kado_ete
        else -> R.drawable.kado_juge
    }

    companion object {
        const val BLANC = -1
        val ENCRE = 0xFF2B1650.toInt()
        const val FOND_SECRET = 0xFFFFC7A8.toInt()
        const val FOND_FETE = 0xFFFF6F86.toInt()

        /** Rayons plats autour d'un point, tournés de [angle] degrés. */
        fun Canvas.rayons(x: Float, y: Float, longueur: Float, angle: Float) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF8A9B.toInt() }
            val rayon = Path().apply { lineTo(longueur, -longueur * .13f); lineTo(longueur, longueur * .13f); close() }
            save(); translate(x, y); rotate(angle)
            repeat(12) { drawPath(rayon, p); rotate(30f) }
            restore()
        }

        private val ENCRE_DOUCE = 0xFF6B5C85.toInt()
        private val PASTELS = listOf(0xFF74E0C4, 0xFFC9B0FF, 0xFFFFB3CF, 0xFFFFD27A, 0xFF9ADCFF).map { it.toInt() }
        private val polices = java.util.concurrent.ConcurrentHashMap<Int, Typeface>()

        fun police(c: Context, gras: Int): Typeface = polices.getOrPut(gras) {
            val police = android.graphics.fonts.Font.Builder(c.resources, R.font.nunito)
                .setFontVariationSettings("'wght' $gras").setWeight(gras).build()
            Typeface.CustomFallbackBuilder(android.graphics.fonts.FontFamily.Builder(police).build()).setSystemFallback("sans-serif").build()
        }

        fun langue(c: Context): Locale = Locale.forLanguageTag(c.getString(R.string.langue))

        fun date(c: Context, d: LocalDate): String =
            DateTimeFormatter.ofPattern(c.getString(if (d.dayOfMonth == 1) R.string.format_premier else R.string.format_date), langue(c)).format(d)
    }
}
