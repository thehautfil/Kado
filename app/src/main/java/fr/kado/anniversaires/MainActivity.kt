package fr.kado.anniversaires

import android.Manifest
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ClipData
import android.content.ComponentName
import android.content.Intent
import android.graphics.Outline
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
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
        thread {
            val lecture = if (Contacts.autorise(this)) Contacts.lire(this) else null
            val planning = lecture?.let { Anniversaires.planning(it.personnes, LocalDate.now()) }
            val etat = if (lecture == null) Etat.SansPermission else planning?.let(Etat::Pret) ?: Etat.Vide
            runOnUiThread { if (!isDestroyed) afficher(etat, lecture) }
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

    private fun afficher(etat: Etat, lecture: Contacts.Lecture?) {
        page.removeAllViews()
        page.addView(apercu(Dessin(this, etat)).apply {
            if (etat == Etat.SansPermission) setOnClickListener { requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 1) }
        })
        if (etat == Etat.SansPermission) {
            page.addView(ligne(getString(R.string.permission_explication), 16f, 600, doux), marge(16))
            page.addView(bouton(getString(R.string.autoriser)) { requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 1) }, marge(12))
        }
        if (etat == Etat.Vide) page.addView(ligne(getString(R.string.aucun), 16f, 600, doux), marge(16))

        if (etat != Etat.SansPermission) {
            page.addView(bouton(getString(R.string.ajouter)) { startActivity(Intent(this, AjoutActivity::class.java)) }, marge(16))
        }

        section(R.string.ajouter_widget)
        page.addView(ligne(getString(R.string.ajouter_widget_aide), 16f, 600, doux), marge(8))

        lecture?.illisibles?.takeIf { it.isNotEmpty() }?.let {
            section(R.string.illisibles)
            page.addView(ligne(it.joinToString("\n"), 16f, 600, doux), marge(8))
        }
        (etat as? Etat.Pret)?.planning?.let { p ->
            section(R.string.prochains)
            (p.vedettes.filter { it.jours >= 0 } + p.suite).forEach { page.addView(personne(it), marge(4)) }
        }
        lecture?.personnes?.takeIf { it.isNotEmpty() }?.let { personnes ->
            section(R.string.exporter)
            page.addView(ligne(getString(R.string.exporter_aide), 16f, 600, doux), marge(8))
            page.addView(bouton(getString(R.string.sauvegarder)) { choisirFichier() }, marge(12))
            page.addView(ligne(getString(R.string.partager_aide), 16f, 600, doux), marge(20))
            page.addView(bouton(getString(R.string.partager)) { partager(personnes) }, marge(12))
        }
        section(R.string.humeurs)
        exemples().forEach { page.addView(apercu(it), marge(12)) }
    }

    private fun choisirFichier() = startActivityForResult(
        Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(Export.TYPE)
            .putExtra(Intent.EXTRA_TITLE, "kado-${LocalDate.now()}.vcf"),
        SAUVEGARDE,
    )

    @Deprecated("L'équivalent récent demande AndroidX")
    override fun onActivityResult(code: Int, resultat: Int, data: Intent?) {
        val cible = data?.data ?: return
        if (code != SAUVEGARDE || resultat != RESULT_OK) return
        thread {
            val n = runCatching { Export.sauvegarder(this, Contacts.lire(this).personnes, cible) }.getOrNull()
            runOnUiThread { message(if (n == null) getString(R.string.sauvegarde_ratee) else resources.getQuantityString(R.plurals.sauvegarde_ok, n, n)) }
        }
    }

    private fun partager(personnes: List<Personne>) {
        val uri = Export.fichierPartage(this, personnes)
        val envoi = Intent(Intent.ACTION_SEND).setType(Export.TYPE).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        envoi.clipData = ClipData.newRawUri("", uri)
        startActivity(Intent.createChooser(envoi, null))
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
            setOnClickListener { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri))) } }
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

    private companion object { const val SAUVEGARDE = 2 }
}
