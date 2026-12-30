package fr.kado.anniversaires

import android.Manifest
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Intent
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.MonthDay
import kotlin.concurrent.thread

class MainActivity : Ecran() {
    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        if (Build.VERSION.SDK_INT >= 35) thread { apercus() }
    }

    override fun onResume() {
        super.onResume()
        charger()
    }

    private fun charger() {
        thread {
            val lecture = if (Contacts.autorise(this)) Contacts.lire(this) else null
            val etats = Etat.pages(this, lecture?.personnes)
            val planning = lecture?.let { Anniversaires.planning(Moi.sansMoi(this, it.personnes), LocalDate.now(), Souhaits.lire(this)) }
            runOnUiThread { if (!isDestroyed) afficher(etats.first(), planning, lecture) }
            Widgets.rafraichir(applicationContext)
        }
    }

    override fun onRequestPermissionsResult(code: Int, noms: Array<out String>, r: IntArray) {
        super.onRequestPermissionsResult(code, noms, r)
        // Refus définitif : Android n'affiche plus la demande, on ouvre donc les réglages de l'app.
        if (!Contacts.autorise(this) && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS) && r.isNotEmpty()) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        }
    }

    private fun afficher(etat: Etat, planning: Planning?, lecture: Contacts.Lecture?) {
        page.removeAllViews()
        page.addView(apercu(Dessin(this, etat)).apply {
            if (etat == Etat.SansPermission) setOnClickListener { requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 1) }
            if (etat is Etat.Moi && etat.fete) setOnClickListener { startActivity(Intent(context, FeteActivity::class.java)) }
        })
        lecture?.let { souhaits(Moi.sansMoi(this, it.personnes)) }
        if (lecture == null) {
            page.addView(ligne(getString(R.string.permission_explication), 16f, 600, doux), marge(16))
            page.addView(bouton(getString(R.string.autoriser)) { requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 1) }, marge(12))
        }
        if (lecture != null && planning == null) page.addView(ligne(getString(R.string.aucun), 16f, 600, doux), marge(16))

        if (lecture != null) {
            page.addView(bouton(getString(R.string.ajouter)) { startActivity(Intent(this, AjoutActivity::class.java)) }, marge(16))
        }

        section(R.string.ajouter_widget)
        page.addView(ligne(getString(R.string.ajouter_widget_aide), 16f, 600, doux), marge(8))

        lecture?.illisibles?.takeIf { it.isNotEmpty() }?.let {
            section(R.string.illisibles)
            page.addView(ligne(it.joinToString("\n"), 16f, 600, doux), marge(8))
        }
        planning?.let { p ->
            section(R.string.prochains)
            page.addView(ligne(getString(R.string.prochains_aide), 16f, 600, doux), marge(8))
            (p.vedettes.filter { it.jours >= 0 } + p.suite).forEach { page.addView(personne(it), marge(4)) }
        }
        section(R.string.moi_section)
        val moi = Moi.naissance(this)
        page.addView(ligne(if (moi == null) getString(R.string.moi_aide) else Dessin.date(this, moi.prochaine(LocalDate.now())), 16f, 600, doux), marge(8))
        page.addView(bouton(getString(if (moi == null) R.string.moi_ajouter else R.string.moi_modifier)) { startActivity(Intent(this, MoiActivity::class.java)) }, marge(12))

        if (lecture?.personnes?.isNotEmpty() == true) {
            section(R.string.exporter)
            page.addView(ligne(getString(R.string.exporter_aide), 16f, 600, doux), marge(8))
            page.addView(bouton(getString(R.string.exporter_choisir)) { startActivity(Intent(this, ExportActivity::class.java)) }, marge(12))
        }
        section(R.string.humeurs)
        exemples().forEach { page.addView(apercu(it), marge(12)) }
    }

    /** Aujourd'hui et hier : dire qu'on a déjà souhaité un anniversaire évite un Kado triste le lendemain. */
    private fun souhaits(personnes: List<Personne>) {
        val jour = LocalDate.now()
        val faits = Souhaits.lire(this)
        val aCocher = listOf(jour.minusDays(1), jour).flatMap { d -> Anniversaires.fetes(personnes, d).map { it to d } }
        if (aCocher.isEmpty()) return
        page.addView(colonne().apply {
            setPadding(dp(16), dp(14), dp(16), dp(10))
            background = GradientDrawable().apply { cornerRadius = dp(24).toFloat(); setStroke(dp(2), doux) }
            addView(ligne(getString(R.string.souhait_titre), 18f, 900, texte).apply { isAccessibilityHeading = true })
            aCocher.forEach { (p, d) ->
                val fait = Anniversaires.cleSouhait(p, d) in faits
                addView(CheckBox(context).apply {
                    text = getString(if (d == jour) R.string.souhait_jour else R.string.souhait_hier, p.nom)
                    textSize = 16f
                    typeface = Dessin.police(context, 700)
                    setTextColor(texte)
                    minHeight = dp(48)
                    isChecked = fait
                    setOnCheckedChangeListener { _, oui -> Souhaits.noter(context, p, d, oui); charger() }
                })
                if (!fait) p.contact?.let { uri ->
                    addView(ligne(getString(R.string.souhait_fiche), 15f, 800, doux).apply {
                        gravity = Gravity.CENTER_VERTICAL
                        minHeight = dp(48)
                        setPadding(dp(32), 0, 0, 0)
                        setOnClickListener { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) } }
                    })
                }
            }
        }, marge(16))
    }

    private fun personne(e: Echeance) = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(56)
        val detail = listOfNotNull(e.age?.let { getString(if (it == 1) R.string.un_an else R.string.ans, it) }, Dessin.date(context, e.date)).joinToString(", ")
        addView(colonne().apply {
            addView(ligne(e.personne.nom, 17f, 800, texte))
            addView(ligne(detail, 14f, 600, doux))
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(ligne(if (e.jours == 0) getString(R.string.jour_j) else "${e.jours} ${getString(R.string.j_court)}", 20f, 900, texte))
        e.personne.contact?.let { uri ->
            setOnClickListener { startActivity(Intent(context, AjoutActivity::class.java).setData(Uri.parse(uri))) }
        }
    }

    private fun apercu(d: Dessin): View {
        val l = minOf((resources.displayMetrics.widthPixels / resources.displayMetrics.density) - 40, 420f)
        return ImageView(this).apply {
            setImageBitmap(d.image(l, 168f, resources.displayMetrics.density))
            contentDescription = d.description
            adjustViewBounds = true
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(28).toFloat())
            }
        }
    }

    /** Des prénoms inventés, un exemple par humeur. */
    private fun exemples(): List<Dessin> {
        val j = LocalDate.now()
        return listOf(43L, 12L, 4L, 1L, 0L, -1L).map { Dessin(this, exemple(j, it)) }
    }

    private fun exemple(j: LocalDate, dans: Long): Etat.Pret {
        fun p(nom: String, d: Long, age: Int) = j.plusDays(d).let { Echeance(Personne(nom, Naissance(MonthDay.from(it), it.year - age)), it, d.toInt()) }
        return Etat.Pret(Planning(listOf(p("Inès", dans, 29)), listOf(p("Marco Petit", dans + 8, 34), p("Jeanne Roux", dans + 39, 41), p("Noé Garnier", dans + 85, 26))))
    }

    /** Aperçus du sélecteur de widgets ; Android limite le nombre d'appels, d'où l'enregistrement. */
    private fun apercus() {
        if (Build.VERSION.SDK_INT < 35) return
        val prefs = getSharedPreferences("kado", MODE_PRIVATE)
        val version = packageManager.getPackageInfo(packageName, 0).lastUpdateTime
        if (prefs.getLong("apercus", 0) == version) return
        val etat = exemple(LocalDate.now(), 4)
        val m = getSystemService(AppWidgetManager::class.java)
        val ok = runCatching {
            Widgets.TOUS.all { (classe, taille) ->
                m.setWidgetPreview(ComponentName(this, classe), AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, Widgets.vue(this, Dessin(this, etat), etat, listOf(taille)))
            }
        }.getOrDefault(false)
        if (ok) prefs.edit().putLong("apercus", version).apply()
    }
}
