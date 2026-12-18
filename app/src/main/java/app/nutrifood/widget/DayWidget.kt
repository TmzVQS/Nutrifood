package app.nutrifood.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import app.nutrifood.MainActivity
import app.nutrifood.NutrifoodApp
import app.nutrifood.R
import app.nutrifood.data.Meals
import app.nutrifood.data.Nutrients
import app.nutrifood.data.Water
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Widget « Mon jour » : calories restantes (anneau), protéines / glucides / lipides, eau, et boutons « Repas »,
 * « Scanner », « +1 verre ».
 *
 * Batterie : aucune mise à jour périodique (updatePeriodMillis = 0). Il est redessiné seulement quand le journal,
 * l'eau ou les objectifs changent ([refresh], appelé par l'appli), et une fois après minuit par une alarme
 * non réveillante (elle part au prochain réveil du téléphone, avec les autres). Une mise à jour = une requête
 * SQLite sur le jour, rien d'autre (ni recettes, ni table Ciqual, ni réseau).
 */
class DayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = DayWidgets.draw(context, manager, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        DayWidgets.draw(context, manager, intArrayOf(id))

    override fun onEnabled(context: Context) = DayWidgets.scheduleMidnight(context)
    override fun onDisabled(context: Context) = DayWidgets.cancelMidnight(context)

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            DayWidgets.ACTION_WATER -> {
                val app = context.applicationContext as NutrifoodApp
                val pending = goAsync()
                Thread {
                    try {
                        val today = LocalDate.now()
                        app.db.setWater(today, app.db.water(today) + 1)
                        app.sync.markDirty()   // envoyé au compte à la prochaine ouverture de l'appli
                        DayWidgets.refreshNow(context)
                    } finally { pending.finish() }
                }.start()
            }
            DayWidgets.ACTION_MIDNIGHT, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> { DayWidgets.refresh(context); DayWidgets.scheduleMidnight(context) }
            else -> super.onReceive(context, intent)
        }
    }
}

object DayWidgets {
    const val ACTION_WATER = "app.nutrifood.widget.EAU"
    const val ACTION_MIDNIGHT = "app.nutrifood.widget.MINUIT"
    /** Ce que l'appli doit ouvrir (extra de MainActivity) : « scanner » ou « repas ». */
    const val EXTRA_OPEN = "ouvrir"

    private fun ids(context: Context): IntArray =
        runCatching { AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, DayWidget::class.java)) }.getOrDefault(IntArray(0))

    /** Redessine les widgets posés (aucun : rien du tout), hors du fil principal. */
    fun refresh(context: Context) {
        val app = context.applicationContext
        if (ids(app).isEmpty()) return
        Thread { runCatching { refreshNow(app) } }.start()
    }

    fun refreshNow(context: Context) {
        val ids = ids(context)
        if (ids.isNotEmpty()) draw(context, AppWidgetManager.getInstance(context), ids)
    }

    /** Totaux du jour, objectifs, eau : lus une fois pour tous les widgets. */
    private data class Day(val total: Nutrients, val kcalGoal: Int, val p: Int, val g: Int, val l: Int, val water: Int, val meal: Int)

    private fun read(context: Context): Day {
        val app = context.applicationContext as NutrifoodApp
        val today = LocalDate.now()
        val total = app.db.totalsByDay(today, today)[today] ?: Nutrients()
        val goals = app.goals.values.value
        val budget = goals.kcal + app.health.bonusKcal(today)
        return Day(total, budget, goals.proteins, goals.carbs, goals.fat, app.db.water(today), Meals.byHour(LocalTime.now()))
    }

    fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val d = runCatching { read(context) }.getOrNull() ?: return
        for (id in ids) {
            val views = if (Build.VERSION.SDK_INT >= 31) RemoteViews(mapOf(
                SizeF(110f, 100f) to small(context, d),
                SizeF(220f, 100f) to large(context, d),
            )) else {
                val w = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                if (w in 1 until 200) small(context, d) else large(context, d)
            }
            runCatching { manager.updateAppWidget(id, views) }
        }
    }

    private fun ring(v: RemoteViews, d: Day) {
        val kcal = d.total.kcal ?: 0.0
        val over = kcal > d.kcalGoal * 1.1
        v.setProgressBar(R.id.w_ring, 1000, (1000 * kcal / d.kcalGoal).roundToInt().coerceIn(0, 1000), false)
        v.setViewVisibility(R.id.w_ring_over, if (over) View.VISIBLE else View.GONE)
        val left = d.kcalGoal - kcal.roundToInt()
        v.setTextViewText(R.id.w_left, if (left >= 0) "$left" else "+${-left}")
        v.setTextViewText(R.id.w_left_label, if (left >= 0) "kcal restantes" else "kcal en trop")
    }

    private fun small(context: Context, d: Day) = RemoteViews(context.packageName, R.layout.widget_jour_petit).also { v ->
        ring(v, d)
        val p = d.p - (d.total.proteins ?: 0.0).roundToInt()
        v.setTextViewText(R.id.w_p, if (p > 0) "encore $p g de protéines" else "protéines : objectif atteint")
        v.setOnClickPendingIntent(R.id.w_root, open(context, "repas", d.meal))
    }

    private fun large(context: Context, d: Day) = RemoteViews(context.packageName, R.layout.widget_jour).also { v ->
        ring(v, d)
        fun macro(text: Int, bar: Int, name: String, value: Double?, goal: Int) {
            val g = (value ?: 0.0).roundToInt()
            v.setTextViewText(text, "$name  $g / $goal g")
            v.setProgressBar(bar, 1000, if (goal > 0) (1000 * g / goal).coerceIn(0, 1000) else 0, false)
        }
        macro(R.id.w_p, R.id.w_p_bar, "Protéines", d.total.proteins, d.p)
        macro(R.id.w_g, R.id.w_g_bar, "Glucides", d.total.carbs, d.g)
        macro(R.id.w_l, R.id.w_l_bar, "Lipides", d.total.fat, d.l)
        v.setTextViewText(R.id.w_add_text, Meals.short[d.meal])
        v.setTextViewText(R.id.w_water_text, "${d.water}/${Water.GOAL}")
        v.setOnClickPendingIntent(R.id.w_root, open(context, null, d.meal))
        v.setOnClickPendingIntent(R.id.w_add, open(context, "repas", d.meal))
        v.setOnClickPendingIntent(R.id.w_scan, open(context, "scanner", d.meal))
        v.setOnClickPendingIntent(R.id.w_water, PendingIntent.getBroadcast(context, 10,
            Intent(context, DayWidget::class.java).setAction(ACTION_WATER), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
    }

    private fun open(context: Context, what: String?, meal: Int): PendingIntent {
        val i = Intent(context, MainActivity::class.java).setAction("app.nutrifood.WIDGET.${what ?: "journal"}")
            .putExtra(EXTRA_OPEN, what ?: "journal").putExtra("repas", meal)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, (what ?: "journal").hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun midnightIntent(context: Context) = PendingIntent.getBroadcast(context, 11,
        Intent(context, DayWidget::class.java).setAction(ACTION_MIDNIGHT), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Remise à zéro après minuit : alarme RTC (non réveillante), délivrée au prochain réveil du téléphone. */
    fun scheduleMidnight(context: Context) {
        if (ids(context).isEmpty()) return
        val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 60_000
        runCatching { context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC, at, midnightIntent(context)) }
    }

    fun cancelMidnight(context: Context) { runCatching { context.getSystemService(AlarmManager::class.java).cancel(midnightIntent(context)) } }
}
