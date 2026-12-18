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
abstract class NutriWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = DayWidgets.draw(context, manager, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        DayWidgets.draw(context, manager, intArrayOf(id))

    override fun onEnabled(context: Context) = DayWidgets.scheduleMidnight(context)
    /** Le dernier widget de ce modèle est retiré : l'alarme de minuit ne s'arrête que s'il n'en reste aucun autre. */
    override fun onDisabled(context: Context) { if (DayWidgets.ids(context).isEmpty()) DayWidgets.cancelMidnight(context) }
}

/** « Mon jour » (4 × 2) ; reçoit aussi le verre d'eau, minuit et les changements d'heure pour tous les widgets. */
class DayWidget : NutriWidget() {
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

/** « Eau » (1 × 1 et plus) : toucher = un verre de plus. */
class WaterWidget : NutriWidget()
/** « Calories » (1 × 1 à 2 × 2) : l'anneau des calories restantes. */
class RingWidget : NutriWidget()
/** « Raccourcis » (4 × 1). */
class BarWidget : NutriWidget()
/** « Ma journée » (4 × 4) : « Mon jour », les repas du jour et le repas prévu. */
class BigWidget : NutriWidget()

object DayWidgets {
    const val ACTION_WATER = "app.nutrifood.widget.EAU"
    const val ACTION_MIDNIGHT = "app.nutrifood.widget.MINUIT"
    /** Ce que l'appli doit ouvrir (extra de MainActivity) : « scanner » ou « repas ». */
    const val EXTRA_OPEN = "ouvrir"

    private val kinds = listOf(DayWidget::class.java, WaterWidget::class.java, RingWidget::class.java, BarWidget::class.java, BigWidget::class.java)

    private fun idsOf(context: Context, kind: Class<*>): IntArray =
        runCatching { AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, kind)) }.getOrDefault(IntArray(0))

    /** Tous les widgets posés, quel que soit leur modèle. */
    fun ids(context: Context): IntArray = kinds.fold(IntArray(0)) { acc, k -> acc + idsOf(context, k) }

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
    private data class Day(
        val total: Nutrients, val kcalGoal: Int, val p: Int, val g: Int, val l: Int, val water: Int, val meal: Int,
        /** kcal et nombre d'aliments de chaque repas (« Ma journée » seulement). */
        val meals: List<Pair<Int, Int>> = emptyList(),
        /** Prochain repas prévu dans Ma semaine : (déjeuner ou dîner, id de recette, titre). */
        val next: Triple<Int, String, String>? = null,
    )

    private fun read(context: Context, big: Boolean): Day {
        val app = context.applicationContext as NutrifoodApp
        val today = LocalDate.now()
        val total = app.db.totalsByDay(today, today)[today] ?: Nutrients()
        val goals = app.goals.values.value
        val budget = goals.kcal + app.health.bonusKcal(today)
        val now = LocalTime.now()
        val d = Day(total, budget, goals.proteins, goals.carbs, goals.fat, app.db.water(today), Meals.byHour(now))
        if (!big) return d
        val entries = app.db.entries(today)
        val meals = (0..3).map { m -> entries.filter { it.meal == m }.let { l -> l.sumOf { it.values.kcal ?: 0.0 }.roundToInt() to l.size } }
        // Repas prévu : le déjeuner jusqu'à 14 h s'il n'est pas encore noté, sinon le dîner
        val plans = app.db.plan(today, today)
        val next = listOf(1, 2).filter { m -> (m == 2 || now.hour < 15) && meals[m].second == 0 }
            .firstNotNullOfOrNull { m -> plans.firstOrNull { it.meal == m }?.let { m to it.recipeId } }
            ?.let { (m, id) -> title(context, id)?.let { Triple(m, id, it) } }
        return d.copy(meals = meals, next = next)
    }

    /**
     * Titre d'une recette sans charger les 6 500 recettes : pris dans l'appli si elle les a déjà en mémoire, sinon
     * le dernier titre retenu pour cet id.
     */
    private fun title(context: Context, id: String): String? {
        val app = context.applicationContext as NutrifoodApp
        val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
        val t = app.recipes.get(id)?.title
        if (t != null) { if (prefs.getString(id, null) != t) prefs.edit().clear().putString(id, t).apply(); return t }
        return prefs.getString(id, null)
    }

    fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
        if (ids.isEmpty()) return
        val kindOf = ids.associateWith { runCatching { manager.getAppWidgetInfo(it)?.provider?.className }.getOrNull() }
        val d = runCatching { read(context, kindOf.values.any { it == BigWidget::class.java.name }) }.getOrNull() ?: return
        for (id in ids) {
            fun minWidth() = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            fun minHeight() = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            // Android 12 et plus : une mise en page par taille, le lanceur prend la plus grande qui tient
            fun sized(vararg s: Pair<SizeF, () -> RemoteViews>, old: () -> RemoteViews) =
                if (Build.VERSION.SDK_INT >= 31) RemoteViews(s.associate { it.first to it.second() }) else old()
            val views = when (kindOf[id]) {
                WaterWidget::class.java.name -> water(context, d)
                RingWidget::class.java.name -> sized(SizeF(40f, 40f) to { ringMini(context, d) }, SizeF(100f, 100f) to { small(context, d) }) {
                    if (minWidth() in 1 until 100) ringMini(context, d) else small(context, d)
                }
                BarWidget::class.java.name -> bar(context, d)
                BigWidget::class.java.name -> sized(SizeF(110f, 100f) to { small(context, d) }, SizeF(220f, 100f) to { large(context, d) },
                    SizeF(220f, 300f) to { big(context, d) }) {
                    when { minWidth() in 1 until 200 -> small(context, d); minHeight() in 1 until 280 -> large(context, d); else -> big(context, d) }
                }
                else -> sized(SizeF(40f, 40f) to { ringMini(context, d) }, SizeF(110f, 100f) to { small(context, d) }, SizeF(220f, 100f) to { large(context, d) }) {
                    if (minWidth() in 1 until 200) small(context, d) else large(context, d)
                }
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

    private fun large(context: Context, d: Day) = RemoteViews(context.packageName, R.layout.widget_jour).also { v -> fill(context, v, d) }

    /** Anneau, protéines / glucides / lipides et boutons : communs à « Mon jour » et « Ma journée ». */
    private fun fill(context: Context, v: RemoteViews, d: Day) {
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
        v.setOnClickPendingIntent(R.id.w_water, waterIntent(context))
    }

    private fun waterIntent(context: Context) = PendingIntent.getBroadcast(context, 10,
        Intent(context, DayWidget::class.java).setAction(ACTION_WATER), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun ringMini(context: Context, d: Day) = RemoteViews(context.packageName, R.layout.widget_anneau_mini).also { v ->
        ring(v, d)
        v.setTextViewText(R.id.w_left_label, if (d.kcalGoal - (d.total.kcal ?: 0.0) >= 0) "kcal" else "kcal en trop")
        v.setOnClickPendingIntent(R.id.w_root, open(context, "repas", d.meal))
    }

    private fun water(context: Context, d: Day) = RemoteViews(context.packageName, R.layout.widget_eau).also { v ->
        v.setTextViewText(R.id.w_water_text, "${d.water}/${Water.GOAL}")
        v.setProgressBar(R.id.w_water_bar, 1000, (1000 * d.water / Water.GOAL).coerceIn(0, 1000), false)
        v.setTextViewText(R.id.w_water_label, if (d.water >= Water.GOAL) "objectif atteint" else "+1 verre")
        v.setOnClickPendingIntent(R.id.w_root, waterIntent(context))
    }

    private fun bar(context: Context, d: Day) = RemoteViews(context.packageName, R.layout.widget_barre).also { v ->
        val left = d.kcalGoal - (d.total.kcal ?: 0.0).roundToInt()
        v.setTextViewText(R.id.w_left, if (left >= 0) "$left kcal restantes" else "${-left} kcal en trop")
        val p = d.p - (d.total.proteins ?: 0.0).roundToInt()
        v.setTextViewText(R.id.w_p, if (p > 0) "encore $p g de protéines" else "protéines : objectif atteint")
        v.setTextViewText(R.id.w_water_text, "${d.water}/${Water.GOAL}")
        v.setOnClickPendingIntent(R.id.w_root, open(context, null, d.meal))
        v.setOnClickPendingIntent(R.id.w_add, open(context, "repas", d.meal))
        v.setOnClickPendingIntent(R.id.w_scan, open(context, "scanner", d.meal))
        v.setOnClickPendingIntent(R.id.w_water, waterIntent(context))
    }

    private fun big(context: Context, d: Day) = RemoteViews(context.packageName, R.layout.widget_grand).also { v ->
        fill(context, v, d)
        val rows = listOf(Triple(R.id.w_m0, R.id.w_m0_name, R.id.w_m0_kcal), Triple(R.id.w_m1, R.id.w_m1_name, R.id.w_m1_kcal),
            Triple(R.id.w_m2, R.id.w_m2_name, R.id.w_m2_kcal), Triple(R.id.w_m3, R.id.w_m3_name, R.id.w_m3_kcal))
        rows.forEachIndexed { m, (row, _, kcal) ->
            val (k, n) = d.meals.getOrElse(m) { 0 to 0 }
            v.setTextViewText(kcal, if (n == 0) "—" else "$k kcal")
            v.setOnClickPendingIntent(row, open(context, "repas", m))
        }
        val next = d.next
        v.setViewVisibility(R.id.w_menu, if (next == null) View.GONE else View.VISIBLE)
        if (next != null) {
            v.setTextViewText(R.id.w_menu_label, if (next.first == 1) "Au menu ce midi" else "Au menu ce soir")
            v.setTextViewText(R.id.w_menu_title, next.third)
            v.setOnClickPendingIntent(R.id.w_menu, open(context, "recette", next.first, next.second))
        }
    }

    /**
     * Ce que l'appli ouvre. Chaque (action, repas) a sa propre PendingIntent : sinon Android réutiliserait la
     * même et le bouton d'un repas ouvrirait un autre repas.
     */
    private fun open(context: Context, what: String?, meal: Int, recipe: String? = null): PendingIntent {
        val key = "${what ?: "journal"}.$meal"
        val i = Intent(context, MainActivity::class.java).setAction("app.nutrifood.WIDGET.$key")
            .putExtra(EXTRA_OPEN, what ?: "journal").putExtra("repas", meal).apply { if (recipe != null) putExtra("recette", recipe) }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, key.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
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
