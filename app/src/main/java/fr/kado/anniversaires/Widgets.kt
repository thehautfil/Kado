package fr.kado.anniversaires

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDate
import java.time.ZoneId
import kotlin.concurrent.thread
import kotlin.math.sqrt

class PetitWidget : KadoWidget()
class LargeWidget : KadoWidget()
class GrandWidget : KadoWidget()

abstract class KadoWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = enFond { Widgets.rafraichir(c) }
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, o: Bundle) = enFond { Widgets.rafraichir(c) }
}

/** Minuit, redémarrage, changement d'heure ou de fuseau. */
class ReveilReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = enFond { Widgets.rafraichir(c) }
}

class FlecheReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = enFond { Widgets.suivant(c, i.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)) }
}

/** Réveillé par Android quand le répertoire change. */
class ContactsJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        thread {
            try { Widgets.rafraichir(this) } finally { jobFinished(p, false) }
        }
        return true
    }

    override fun onStopJob(p: JobParameters) = true
}

private fun BroadcastReceiver.enFond(action: () -> Unit) {
    val attente = goAsync()
    thread { try { action() } finally { attente.finish() } }
}

object Widgets {
    private const val PAGES = "pages"
    private val IMAGES = listOf(R.id.k0, R.id.k1, R.id.k2, R.id.k3, R.id.k4, R.id.k5, R.id.k6, R.id.k7)
    val TOUS = listOf(
        PetitWidget::class.java to SizeF(160f, 160f),
        LargeWidget::class.java to SizeF(340f, 160f),
        GrandWidget::class.java to SizeF(340f, 340f),
    )

    @Synchronized
    fun rafraichir(c: Context) {
        val m = AppWidgetManager.getInstance(c)
        val ids = TOUS.flatMap { (classe, taille) -> m.getAppWidgetIds(ComponentName(c, classe)).map { it to taille } }
        if (ids.isEmpty()) return
        val etats = etats(c)
        val dessin = Dessin(c, etats[0], fleche = etats.size > 1)
        ids.forEach { (id, defaut) -> m.updateAppWidget(id, vue(c, dessin, etats[0], tailles(m, id, defaut), if (etats.size > 1) id else null)) }
        c.getSharedPreferences(PAGES, Context.MODE_PRIVATE).edit().clear().apply()
        programmer(c)
    }

    private fun etats(c: Context): List<Etat> = Etat.pages(c, if (Contacts.autorise(c)) Contacts.lire(c).personnes else null)

    /** Fait glisser un widget vers l'anniversaire suivant ; il revient au premier après la dernière page ou quelques minutes. */
    @Synchronized
    fun suivant(c: Context, id: Int) {
        val m = AppWidgetManager.getInstance(c)
        val defaut = TOUS.firstOrNull { (classe, _) -> id in m.getAppWidgetIds(ComponentName(c, classe)) }?.second ?: return
        val etats = etats(c)
        val prefs = c.getSharedPreferences(PAGES, Context.MODE_PRIVATE)
        val tour = prefs.getInt("$id", 0) + 1
        val etat = etats[tour % etats.size]
        val vue = vue(c, Dessin(c, etat, fleche = etats.size > 1), etat, tailles(m, id, defaut), if (etats.size > 1) id else null, tour % 2)
        m.updateAppWidget(id, vue)
        prefs.edit().putInt("$id", tour).apply()
        val retour = PendingIntent.getBroadcast(c, 2, Intent(c, ReveilReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // « AllowWhileIdle » : sinon, l'économie d'énergie bloque ce retour tant qu'elle est active.
        c.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + 5 * 60_000, retour)
    }

    /** [face] : laquelle des deux images superposées reçoit le dessin ; en changer déclenche le glissement. */
    fun vue(c: Context, dessin: Dessin, etat: Etat, tailles: List<SizeF>, idFleche: Int? = null, face: Int = 0): RemoteViews {
        // Android refuse un widget dont les images dépassent 1,5 fois l'écran : on reste sous une fois.
        val ecran = c.resources.displayMetrics
        val surface = tailles.sumOf { it.width.toDouble() * it.height }
        val densite = minOf(ecran.density, sqrt(ecran.widthPixels.toDouble() * ecran.heightPixels / surface).toFloat())
        return RemoteViews(tailles.associateWith { t ->
            val anime = dessin.animation.isNotEmpty()
            RemoteViews(c.packageName, if (anime) R.layout.widget_moi else R.layout.widget).apply {
                val image = if (anime || face == 0) R.id.image else R.id.image2
                setImageViewBitmap(image, dessin.image(t.width, t.height, densite, anime))
                setContentDescription(image, dessin.description)
                if (anime) animer(c, dessin, etat, t) else setDisplayedChild(R.id.pages, face)
                setViewVisibility(R.id.fleche, if (idFleche == null) View.GONE else View.VISIBLE)
                if (idFleche != null) {
                    setViewLayoutMargin(R.id.fleche, RemoteViews.MARGIN_BOTTOM, dessin.basFleche(t.width, t.height), TypedValue.COMPLEX_UNIT_DIP)
                    val clic = Intent(c, FlecheReceiver::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, idFleche)
                    setOnClickPendingIntent(R.id.fleche, PendingIntent.getBroadcast(c, idFleche, clic, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                }
                setOnClickPendingIntent(android.R.id.background, clic(c, etat, dessin.estGrand(t.width, t.height)))
            }
        })
    }

    /** Kado tourne en boucle sur huit images ; il reste immobile si les animations sont coupées dans les réglages. */
    private fun RemoteViews.animer(c: Context, dessin: Dessin, etat: Etat, t: SizeF) {
        val place = dessin.cadre(t.width, t.height)
        val dp = TypedValue.COMPLEX_UNIT_DIP
        setViewLayoutWidth(R.id.animation, place.width(), dp)
        setViewLayoutHeight(R.id.animation, place.height(), dp)
        setViewLayoutMargin(R.id.animation, RemoteViews.MARGIN_RIGHT, t.width - place.right, dp)
        setViewLayoutMargin(R.id.animation, RemoteViews.MARGIN_BOTTOM, t.height - place.bottom, dp)
        dessin.animation.zip(IMAGES).forEach { (dessinee, vue) -> setImageViewResource(vue, dessinee) }
        val calme = Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setInt(R.id.animation, "setFlipInterval", if (calme) Int.MAX_VALUE else if ((etat as Etat.Moi).fete) 170 else 340)
    }

    /** Tous les lanceurs n'annoncent pas les tailles exactes ; à défaut, on les déduit des bornes portrait et paysage. */
    @Suppress("DEPRECATION")
    private fun tailles(m: AppWidgetManager, id: Int, defaut: SizeF): List<SizeF> {
        val o = m.getAppWidgetOptions(id)
        fun dp(cle: String) = o.getInt(cle).toFloat()
        val exactes = o.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
        val bornes = listOf(
            SizeF(dp(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), dp(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)),
            SizeF(dp(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), dp(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)),
        )
        return listOf(exactes, bornes).map { l -> l.filter { it.width > 0 && it.height > 0 }.distinct().take(4) }
            .firstOrNull { it.isNotEmpty() } ?: listOf(defaut)
    }

    /**
     * Le jour J et le lendemain, toucher Kado ouvre la fiche de la personne, sauf si le widget en montre plusieurs ; sinon, l'app.
     * Le jour de son propre anniversaire, l'utilisateur ouvre sa fête.
     */
    private fun clic(c: Context, etat: Etat, liste: Boolean): PendingIntent {
        val fiche = (etat as? Etat.Pret)?.planning?.takeIf { !liste && it.jours <= 0 && it.vedettes.size == 1 }?.vedettes?.first()?.personne?.contact
        val intent = if (fiche != null) Intent(Intent.ACTION_VIEW, Uri.parse(fiche)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        else Intent(c, if (etat is Etat.Moi && etat.fete) FeteActivity::class.java else MainActivity::class.java)
        return PendingIntent.getActivity(c, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun programmer(c: Context) {
        val minuit = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1_000
        val reveil = PendingIntent.getBroadcast(c, 1, Intent(c, ReveilReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val alarmes = c.getSystemService(AlarmManager::class.java)
        // Une alarme ordinaire peut avoir une heure de retard : le widget afficherait encore la veille.
        if (alarmes.canScheduleExactAlarms()) alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, minuit, reveil)
        else alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, minuit, reveil)
        if (Contacts.autorise(c)) {
            c.getSystemService(JobScheduler::class.java).schedule(
                JobInfo.Builder(1, ComponentName(c, ContactsJob::class.java))
                    .addTriggerContentUri(JobInfo.TriggerContentUri(ContactsContract.AUTHORITY_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                    .setTriggerContentUpdateDelay(2_000).setTriggerContentMaxDelay(30_000).build(),
            )
        }
    }
}
