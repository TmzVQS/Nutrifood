package app.nutrifood.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.MealType
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Santé Connect dans les deux sens (chaque sens se coupe à part dans le profil) :
 * - les repas du journal y sont écrits (NutritionRecord), pour que les autres applis de santé les voient ;
 * - l'activité du jour (calories dépensées, sinon les pas) y est lue pour ajouter un « bonus » au budget du jour.
 *
 * Batterie : rien ne tourne en arrière-plan. Les repas partent quelques secondes après un changement, l'appli
 * ouverte, et seuls les jours qui ont changé sont réécrits (empreinte de chaque jour gardée). L'activité est lue
 * à l'ouverture du journal, au plus toutes les 15 minutes ; le widget lit la dernière valeur gardée.
 */
class Health(private val context: Context) {
    private val prefs = context.getSharedPreferences("sante", Context.MODE_PRIVATE)

    var writeMeals: Boolean
        get() = prefs.getBoolean("ecrire", false)
        set(v) { prefs.edit().putBoolean("ecrire", v).apply() }
    var useActivity: Boolean
        get() = prefs.getBoolean("activite", false)
        set(v) { prefs.edit().putBoolean("activite", v).apply() }

    fun available(): Boolean = runCatching { HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE }.getOrDefault(false)
    private fun client() = HealthConnectClient.getOrCreate(context)

    suspend fun granted(): Set<String> = runCatching { client().permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    // ------------------------------------------------------------------ repas → Santé Connect

    /**
     * Réécrit dans Santé Connect les jours récents dont le journal a changé : nos fiches du jour sont effacées
     * (Santé Connect n'efface que celles de Nutrifood), puis les lignes du jour réécrites.
     */
    suspend fun pushMeals(db: Db, days: Int = 7) = withContext(Dispatchers.IO) {
        if (!writeMeals || !available()) return@withContext
        if (WRITE !in granted()) return@withContext
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val c = client()
        for (n in 0 until days) {
            val day = today.minusDays(n.toLong())
            val entries = db.entries(day)
            val stamp = entries.map { listOf(it.id, it.name, it.meal, it.values.toJson().toString()) }.hashCode()
            val key = "j$day"
            if (prefs.contains(key) && prefs.getInt(key, 0) == stamp) continue
            if (!prefs.contains(key) && entries.isEmpty()) { prefs.edit().putInt(key, stamp).apply(); continue }
            val range = TimeRangeFilter.between(day.atStartOfDay(zone).toInstant(), day.plusDays(1).atStartOfDay(zone).toInstant())
            c.deleteRecords(NutritionRecord::class, range)
            if (entries.isNotEmpty()) c.insertRecords(entries.map { record(it, zone) })
            prefs.edit().putInt(key, stamp).apply()
        }
        // Empreintes des jours trop anciens : oubliées
        val old = prefs.all.keys.filter { it.startsWith("j") && runCatching { LocalDate.parse(it.drop(1)) < today.minusDays(days.toLong()) }.getOrDefault(true) }
        if (old.isNotEmpty()) prefs.edit().apply { old.forEach { remove(it) } }.apply()
    }

    /** Une ligne du journal en fiche de Santé Connect (heure : celle de l'ajout le jour même, sinon l'heure habituelle du repas). */
    internal fun record(e: JournalEntry, zone: ZoneId): NutritionRecord {
        val usual = when (e.meal) { 0 -> LocalTime.of(8, 0); 1 -> LocalTime.of(12, 30); 2 -> LocalTime.of(19, 30); else -> LocalTime.of(16, 0) }
        val start = e.day.atTime(usual).atZone(zone).toInstant()
        val v = e.values
        fun g(x: Double?) = x?.takeIf { it > 0 }?.let { Mass.grams(it) }
        fun mg(x: Double?) = x?.takeIf { it > 0 }?.let { Mass.milligrams(it) }
        fun µg(x: Double?) = x?.takeIf { it > 0 }?.let { Mass.micrograms(it) }
        return NutritionRecord(
            startTime = start, startZoneOffset = zone.rules.getOffset(start),
            endTime = start.plusSeconds(15 * 60), endZoneOffset = zone.rules.getOffset(start),
            name = e.name.take(100),
            mealType = when (e.meal) { 0 -> MealType.MEAL_TYPE_BREAKFAST; 1 -> MealType.MEAL_TYPE_LUNCH; 2 -> MealType.MEAL_TYPE_DINNER; else -> MealType.MEAL_TYPE_SNACK },
            energy = v.kcal?.takeIf { it > 0 }?.let { Energy.kilocalories(it) },
            protein = g(v.proteins), totalCarbohydrate = g(v.carbs), sugar = g(v.sugars), totalFat = g(v.fat), saturatedFat = g(v.saturated),
            dietaryFiber = g(v.fiber), sodium = v.salt?.takeIf { it > 0 }?.let { Mass.grams(it / 2.5) },
            iron = mg(v.micro[Micro.IRON]), calcium = mg(v.micro[Micro.CALCIUM]), magnesium = mg(v.micro[Micro.MAGNESIUM]),
            zinc = mg(v.micro[Micro.ZINC]), potassium = mg(v.micro[Micro.POTASSIUM]), vitaminC = mg(v.micro[Micro.VIT_C]),
            vitaminD = µg(v.micro[Micro.VIT_D]), vitaminB12 = µg(v.micro[Micro.VIT_B12]), folate = µg(v.micro[Micro.FOLATE]),
            iodine = µg(v.micro[Micro.IODINE]),
            metadata = Metadata.manualEntry(clientRecordId = "nutrifood-${e.id}"),
        )
    }

    // ------------------------------------------------------------------ activité → budget du jour

    /** Bonus du jour gardé (0 s'il est d'un autre jour ou si l'option est coupée) : lu par le journal et le widget. */
    fun bonusKcal(day: LocalDate): Int = if (useActivity && prefs.getString("bonusJour", null) == day.toString()) prefs.getInt("bonus", 0) else 0
    fun activeKcal(day: LocalDate): Int? = if (prefs.getString("bonusJour", null) == day.toString()) prefs.getInt("actives", -1).takeIf { it >= 0 } else null
    fun steps(day: LocalDate): Int? = if (prefs.getString("bonusJour", null) == day.toString()) prefs.getInt("pas", -1).takeIf { it >= 0 } else null

    /**
     * Lit l'activité du jour et recalcule le bonus. Renvoie true s'il a changé. Au plus une lecture toutes les
     * 15 minutes (sauf [force]).
     */
    suspend fun refreshActivity(profile: Profile, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!useActivity || !available()) return@withContext false
        val now = System.currentTimeMillis()
        val today = LocalDate.now()
        if (!force && prefs.getString("bonusJour", null) == today.toString() && now - prefs.getLong("lu", 0) < 15 * 60_000) return@withContext false
        val g = granted()
        val zone = ZoneId.systemDefault()
        val range = TimeRangeFilter.between(today.atStartOfDay(zone).toInstant(), Instant.now())
        val metrics = buildSet {
            if (READ_ACTIVE in g) add(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)
            if (READ_STEPS in g) add(StepsRecord.COUNT_TOTAL)
        }
        if (metrics.isEmpty()) return@withContext false
        val r = runCatching { client().aggregate(AggregateRequest(metrics, range)) }.getOrNull() ?: return@withContext false
        val active = r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories?.roundToInt()
        val steps = r[StepsRecord.COUNT_TOTAL]?.toInt()
        val bonus = Activity.bonus(profile, active, steps)
        val before = bonusKcal(today)
        prefs.edit().putString("bonusJour", today.toString()).putInt("bonus", bonus).putInt("actives", active ?: -1).putInt("pas", steps ?: -1)
            .putLong("lu", now).apply()
        bonus != before
    }

    companion object {
        val WRITE = HealthPermission.getWritePermission(NutritionRecord::class)
        val READ_ACTIVE = HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        val READ_STEPS = HealthPermission.getReadPermission(StepsRecord::class)
    }

    /** Calcul du bonus (sans Android : testé). */
    object Activity {
        /**
         * Le budget du profil compte déjà l'activité habituelle (facteur d'activité). Seule l'activité EN PLUS de
         * celle-là s'ajoute, et seulement à moitié : montres et téléphones surestiment souvent la dépense.
         * Sans mesure des calories, les pas en donnent une idée (0,04 kcal par pas pour 70 kg). 800 kcal au plus.
         */
        fun bonus(p: Profile, activeKcal: Int?, steps: Int?): Int {
            val bmr = Targets.bmr(p) ?: return 0
            val w = p.weightKg ?: return 0
            val measured = activeKcal?.toDouble() ?: steps?.let { it * 0.04 * w / 70.0 } ?: return 0
            val usual = bmr * (p.activity.factor - 1.1)   // 1,1 : la digestion, comptée dans le facteur
            val extra = (measured - usual) / 2
            return if (extra < 20) 0 else ((extra / 10).roundToInt() * 10).coerceAtMost(800)
        }
    }
}
