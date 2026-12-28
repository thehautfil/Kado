package fr.kado.anniversaires

import android.app.Activity
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Mise en page et composants communs aux écrans de l'app. */
abstract class Ecran : Activity() {
    protected lateinit var page: LinearLayout
    /** Zone fixe sous la page, pour les actions toujours visibles. */
    protected lateinit var pied: LinearLayout
    private val nuit get() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    protected val texte get() = getColor(if (nuit) android.R.color.system_neutral1_50 else android.R.color.system_neutral1_900)
    protected val doux get() = getColor(if (nuit) android.R.color.system_neutral2_200 else android.R.color.system_neutral2_700)

    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        page = colonne().apply { setPadding(dp(20), dp(16), dp(20), dp(40)) }
        pied = colonne().apply { setPadding(dp(20), 0, dp(20), 0) }
        setContentView(colonne().apply {
            setBackgroundColor(getColor(if (nuit) android.R.color.system_neutral1_900 else android.R.color.system_neutral1_10))
            addView(ScrollView(context).apply { addView(page) }, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(pied)
            setOnApplyWindowInsetsListener { v, i ->
                val b = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout() or WindowInsets.Type.ime())
                v.setPadding(b.left, b.top, b.right, b.bottom)
                WindowInsets.CONSUMED
            }
        })
        val clair = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
        window.insetsController?.setSystemBarsAppearance(if (nuit) 0 else clair, clair)
    }

    protected fun section(titre: Int) = page.addView(ligne(getString(titre), 22f, 900, texte).apply { isAccessibilityHeading = true }, marge(32))

    protected fun bouton(t: String, action: () -> Unit) = ligne(
        t, 16f, 800, getColor(android.R.color.system_accent1_0),
    ).apply {
        gravity = Gravity.CENTER
        minHeight = dp(52)
        val fond = GradientDrawable().apply {
            cornerRadius = dp(26).toFloat()
            setColor(getColor(android.R.color.system_accent1_600))
        }
        background = RippleDrawable(ColorStateList.valueOf(0x33000000), fond, null)
        accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(v: View, i: android.view.accessibility.AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(v, i); i.className = "android.widget.Button"
            }
        }
        setOnClickListener { action() }
    }

    protected fun ligne(t: String, taille: Float, gras: Int, couleur: Int) = TextView(this).apply {
        text = t; textSize = taille; typeface = Dessin.police(context, gras); setTextColor(couleur)
    }

    protected fun message(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    protected fun colonne() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    protected fun marge(haut: Int) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(haut) }
    protected fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
