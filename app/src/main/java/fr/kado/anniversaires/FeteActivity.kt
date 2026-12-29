package fr.kado.anniversaires

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageButton
import fr.kado.anniversaires.Dessin.Companion.rayons
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.concurrent.thread

/** La fête en plein écran, ouverte le jour de l'anniversaire de l'utilisateur. */
class FeteActivity : Activity() {
    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        if (Build.VERSION.SDK_INT < 35) {
            window.setDecorFitsSystemWindows(false)
            @Suppress("DEPRECATION")
            window.statusBarColor = 0
            @Suppress("DEPRECATION")
            window.navigationBarColor = 0
        }
        val vue = FeteView(this)
        vue.surOuverture = {
            if (!Moi.feteVue(this)) {
                Moi.noterFete(this)
                thread { Widgets.rafraichir(applicationContext) }
            }
        }
        vue.surSortie = ::ouvrirApp
        val croix = ImageButton(this).apply {
            setImageResource(R.drawable.ic_fermer)
            background = null
            contentDescription = getString(R.string.fermer_fete)
            setOnClickListener { ouvrirApp() }
            setOnApplyWindowInsetsListener { v, i ->
                val bords = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                v.translationY = bords.top.toFloat()
                v.translationX = -bords.right.toFloat()
                i
            }
        }
        val taille = (56 * resources.displayMetrics.density).toInt()
        setContentView(FrameLayout(this).apply {
            addView(vue)
            addView(croix, FrameLayout.LayoutParams(taille, taille, Gravity.TOP or Gravity.END))
        })
        window.isNavigationBarContrastEnforced = false // après setContentView, qui relit le thème
        val clair = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(clair, clair)
        thread {
            val moi = Etat.pages(this, if (Contacts.autorise(this)) Contacts.lire(this).personnes else null).filterIsInstance<Etat.Moi>().firstOrNull { it.fete }
            // Le widget peut dater de la veille : sans fête aujourd'hui, l'app s'ouvre normalement.
            runOnUiThread { when {
                isDestroyed -> Unit
                moi == null -> ouvrirApp()
                else -> vue.texte = Dessin(this, moi).details
            } }
        }
    }

    /** Venue du widget, la fête n'a pas l'app derrière elle : il faut l'ouvrir. */
    private fun ouvrirApp() {
        if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}

/** Kado, animé pièce par pièce. Mesures dans le repère de la maquette : 324 de large, le bas de l'écran à 684. */
class FeteView(c: Context) : View(c) {
    private class Piece(c: Context, image: Int, private val x: Float, private val y: Float, private val l: Float, private val h: Float) {
        private val b = BitmapFactory.decodeResource(c.resources, image, BitmapFactory.Options().apply { inScaled = false })
        fun dessine(k: Canvas, p: Paint) = k.drawBitmap(b, null, RectF(x, y, x + l, y + h), p)
    }

    private val joie = Piece(c, R.drawable.piece_corps_joie, 40f, 110f, 220f, 220f)
    private val surpris = Piece(c, R.drawable.piece_corps_oh, 40f, 110f, 220f, 220f)
    private val secret = Piece(c, R.drawable.piece_corps_secret, 40f, 110f, 220f, 220f)
    private val couvercle = Piece(c, R.drawable.piece_couvercle, 20f, 10f, 300f, 130f)
    private val gateau = Piece(c, R.drawable.piece_gateau, 46f, 120f, 208f, 134f)
    private val brasGauche = Piece(c, R.drawable.piece_bras_gauche, -12f, 140f, 100f, 112f)
    private val brasDroit = Piece(c, R.drawable.piece_bras_droit, 214f, 132f, 98f, 120f)

    private class Confetti(val x: Float, val y: Float, val r: Float, val couleur: Int)
    private val confettis = List(40) { i ->
        fun hasard(k: Double) = (sin((i + 1) * k) * 43758.5).let { (it - floor(it)).toFloat() }
        Confetti(hasard(12.98), hasard(78.23), hasard(37.7), COULEURS[i % COULEURS.size])
    }

    private val lisse = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val aplat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trait = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val lettres = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply { textAlign = Paint.Align.CENTER; color = Dessin.ENCRE }
    private val flamme = Path().apply { moveTo(0f, -32f); cubicTo(14f, -14f, 13f, 2f, 0f, 2f); cubicTo(-13f, 2f, -14f, -14f, 0f, -32f); close() }
    private val coeur = Path().apply { moveTo(0f, -17f); cubicTo(7f, -8f, 6f, 0f, 0f, 0f); cubicTo(-6f, 0f, -7f, -8f, 0f, -17f); close() }

    private val calme = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    private val naissance = SystemClock.uptimeMillis()
    private var ouvert = 0L
    private var haut = 0

    /** Premier appui : la boîte s'ouvre ; le suivant quitte la fête. */
    var surOuverture = {}
    var surSortie = {}

    /** L'âge et les proches nés le même jour. */
    var texte = ""
        set(v) { field = v; decrire(); invalidate() }

    init {
        decrire()
        setOnClickListener {
            val present = SystemClock.uptimeMillis()
            if (ouvert == 0L) { ouvert = present; decrire(); invalidate(); surOuverture() }
            else if (present - ouvert > 2000) surSortie() // un double appui ne doit pas sauter la fête
        }
        setOnApplyWindowInsetsListener { _, i ->
            haut = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).top
            invalidate()
            i
        }
    }

    private fun decrire() {
        contentDescription = if (ouvert == 0L) "${context.getString(R.string.chut)} ${context.getString(R.string.touche_doucement)}"
        else "${context.getString(R.string.bon_anniversaire)} $texte".replace('\n', ' ')
    }

    override fun onDraw(k: Canvas) {
        val present = SystemClock.uptimeMillis()
        val t = if (ouvert == 0L) -1f else if (calme) 3f else (present - ouvert) / 1000f
        val e = minOf(width / 324f, height / 560f)
        val h = height / e
        k.save()
        k.translate((width - 324 * e) / 2, 0f)
        k.scale(e, e)
        val marge = (width / e - 324) / 2
        if (t < OUVERTURE) attente(k, t, if (calme) 0f else (present - naissance) / 1000f, h) else fete(k, t - OUVERTURE, h, marge)
        k.restore()
        if (!calme) postInvalidateOnAnimation()
    }

    private fun attente(k: Canvas, t: Float, s: Float, h: Float) {
        k.drawColor(Dessin.FOND_SECRET)
        val q = (s / 2.6f) % 1
        val attend = t < 0
        if (attend) {
            note(k, 64 + sin(q * TOUR) * 5, h - 244 - q * 110, 1f, q)
            val r = (q + .5f) % 1
            note(k, 120 - sin(q * TOUR) * 5, h - 284 - r * 110, .8f, r)
        }
        val secousse = if (attend) 0f else sin(t * 46) * (3 + t * 7)
        val agite = if (attend && q > .55f && q < .8f) sin((q - .55f) * 8 * TOUR) * 2.2f else 0f
        kado(
            k, h, if (attend) secret else surpris, rotation = if (attend) -2 + sin(q * TOUR) * 1.2f else secousse,
            leve = -13 + agite - abs(secousse) * 1.6f, penche = 5 + agite * .5f + secousse * .6f,
        )
        ecrire(k, context.getString(if (attend) R.string.chut else R.string.oh_oh), if (attend) context.getString(R.string.touche_doucement) else "", 1f)
    }

    private fun fete(k: Canvas, u: Float, h: Float, marge: Float) {
        val rayon = minOf(1f, u / .35f)
        k.drawColor(if (rayon < 1) Dessin.FOND_SECRET else Dessin.FOND_FETE)
        if (rayon < 1) k.drawCircle(162f, h - 144, rayon * (h + marge), aplat.apply { color = Dessin.FOND_FETE })
        else k.rayons(162f, h - 144, h + 2 * marge, u * 9)
        confettis.forEachIndexed { i, q -> confetti(k, q, i, u, h, marge) }

        val s = sin((u / 1.5f) % 1 * TOUR)
        val lance = minOf(1f, u)
        val chute = (1 - minOf(1f, u * 3)) * 70
        kado(
            k, h, joie, rotation = s * 3.5f * lance, leve = -13 - 49 * rebond(u / .55f) - abs(s) * 10 * lance, penche = 5 - 10 * rebond(u / .55f) + s * 4,
            bras = (-8 + s * 14 + chute) to (8 + s * 14 - chute), bougies = ((u - .35f) / .3f).coerceIn(0f, 1f), vacille = u * 9,
        )
        if (u > .1f) ecrire(k, context.getString(R.string.bon_anniversaire), texte, rebond((u - .1f) / .4f))
    }

    private fun confetti(k: Canvas, q: Confetti, i: Int, u: Float, h: Float, marge: Float) {
        val a = -PI.toFloat() * (.12f + .76f * q.x)
        val v = 520 + q.y * 520
        var x = 162 + cos(a) * v * .62f * (1 - exp(-u * 1.6f))
        var y = h - 264 + sin(a) * v * u + 310 * u * u
        if (y > h + 20) {
            y = (u * (70 + q.r * 60) + q.y * (h + 40)) % (h + 40) - 20
            x = -marge + q.x * (324 + 2 * marge) + sin(u * 2 + i) * 10
        }
        // Les confettis s'effacent en passant derrière le texte.
        val bas = haut / minOf(width / 324f, height / 560f) + 36 + 86 + (if (texte.isEmpty()) 0 else texte.lines().size * 26) + 14
        val hors = maxOf(y - bas, abs(x - 162) - 160)
        val visible = if (u > .1f) (hors / 14).coerceIn(0f, 1f) else 1f
        if (visible == 0f) return
        k.save(); k.translate(x, y); k.scale(visible, visible); k.rotate(q.r * 360 + u * (if (q.r > .5f) 200 else -200))
        k.drawRoundRect(-8f, -5f, 8f, 5f, 3f, 3f, aplat.apply { color = q.couleur })
        k.restore()
    }

    private fun kado(
        k: Canvas, h: Float, corps: Piece, rotation: Float, leve: Float, penche: Float,
        bras: Pair<Float, Float>? = null, bougies: Float = 0f, vacille: Float = 0f,
    ) {
        k.save()
        k.translate(16f, h - 280); k.scale(.98f, .98f); k.rotate(rotation, 150f, 260f)
        bras?.let { (g, d) ->
            k.save(); k.rotate(g, 60f, 226f); brasGauche.dessine(k, lisse); k.restore()
            k.save(); k.rotate(d, 240f, 226f); brasDroit.dessine(k, lisse); k.restore()
        }
        k.drawRoundRect(56f, 94f, 244f, 140f, 16f, 16f, aplat.apply { color = Dessin.ENCRE })
        k.save(); k.translate(0f, if (bras == null) -12f else leve); gateau.dessine(k, lisse); k.restore()
        if (bras == null) {
            k.save(); k.translate(48f, 116f); k.rotate(-62f)
            bougie(k, 0f, -46f, 60f, TURQUOISE, BLANC)
            k.drawLine(0f, -47f, 0f, -55f, trait.apply { color = Dessin.ENCRE; strokeWidth = 4f })
            k.restore()
        }
        corps.dessine(k, lisse)
        k.save(); k.translate(if (bras == null) 0f else -2f, leve); k.rotate(penche, 150f, 110f)
        if (bougies > 0) listOf(Triple(54f, 44, TURQUOISE), Triple(90f, 54, BLANC), Triple(126f, 44, TURQUOISE)).forEachIndexed { i, (x, taille, couleur) ->
            val y = 88 - taille * bougies
            bougie(k, x, y, taille * bougies + 6, couleur, if (couleur == BLANC) ROSE else BLANC)
            if (bougies > .9f) flamme(k, x, y - 3, sin(vacille + i * 2.1f))
        }
        couvercle.dessine(k, lisse)
        k.restore()
        k.restore()
    }

    private fun bougie(k: Canvas, x: Float, y: Float, taille: Float, couleur: Int, rayure: Int) {
        k.drawRoundRect(x - 8, y, x + 8, y + taille, 4f, 4f, aplat.apply { color = couleur })
        trait.color = rayure; trait.strokeWidth = 4f
        for (d in listOf(16, 32)) if (taille > d + 4) k.drawLine(x - 5, y + d, x + 5, y + d - 6, trait)
    }

    private fun flamme(k: Canvas, x: Float, y: Float, s: Float) {
        k.save(); k.translate(x, y); k.rotate(s * 9); k.scale(1f, 1 + s * .1f)
        k.drawPath(flamme, aplat.apply { color = ORANGE })
        k.drawPath(coeur, aplat.apply { color = 0xFFFFF3B0.toInt() })
        k.restore()
    }

    /** Une note de musique qui monte, puis s'efface en fin de course. */
    private fun note(k: Canvas, x: Float, y: Float, taille: Float, course: Float) {
        val a = ((1 - course) / .15f).coerceIn(0f, 1f).let { (it * 255).toInt() }
        k.save(); k.translate(x, y); k.scale(taille, taille)
        trait.color = Dessin.ENCRE; trait.strokeWidth = 7f; trait.alpha = a
        k.drawLines(floatArrayOf(0f, 0f, 0f, -32f, 0f, -32f, 20f, -38f, 20f, -38f, 20f, -6f), trait)
        aplat.color = Dessin.ENCRE; aplat.alpha = a
        k.drawOval(-15f, -6f, 3f, 8f, aplat); k.drawOval(5f, -12f, 23f, 2f, aplat)
        k.restore()
    }

    private fun ecrire(k: Canvas, titre: String, detail: String, echelle: Float) {
        val e = minOf(width / 324f, height / 560f)
        val y0 = haut / e + 36
        val lignes = titre.lines()
        lettres.typeface = Dessin.police(context, 900)
        lettres.textSize = 42f
        val large = lignes.maxOf { lettres.measureText(it) }
        if (large > 290) lettres.textSize = 42 * 290 / large
        k.save(); k.scale(echelle, echelle, 162f, y0 + 30)
        lignes.forEachIndexed { i, l -> k.drawText(l, 162f, y0 + 34 + i * 43, lettres) }
        k.restore()
        lettres.typeface = Dessin.police(context, 800)
        detail.lines().forEachIndexed { i, l ->
            lettres.textSize = 20f
            val w = lettres.measureText(l)
            if (w > 296) lettres.textSize = 20 * 296 / w
            k.drawText(l, 162f, y0 + 34 + lignes.size * 43 + i * 26, lettres)
        }
    }

    /** Arrive un peu trop loin, puis revient à 1. */
    private fun rebond(x: Float) = x.coerceIn(0f, 1f).let { 1 + 2.2f * (it - 1).pow(3) + 1.2f * (it - 1).pow(2) }

    private companion object {
        const val OUVERTURE = .75f
        const val TOUR = (2 * PI).toFloat()
        const val BLANC = Dessin.BLANC
        const val TURQUOISE = 0xFF5CE0C4.toInt()
        const val ROSE = 0xFFFF8FB4.toInt()
        const val ORANGE = 0xFFFF9D00.toInt()
        val COULEURS = listOf(0xFFFFC800, 0xFFFFFFFF, 0xFF5CE0C4, 0xFF8A4DFF).map { it.toInt() }
    }
}
