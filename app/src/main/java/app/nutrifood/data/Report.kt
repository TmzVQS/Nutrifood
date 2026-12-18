package app.nutrifood.data

import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

/** Une journée du relevé : ses totaux et ce qui a été mangé, repas par repas. */
data class ReportDay(val day: LocalDate, val total: Nutrients, val meals: List<Pair<Int, List<JournalEntry>>>) {
    val logged: Boolean get() = (total.kcal ?: 0.0) > 0
}

/** Un aliment sur la période : combien de fois, et ce qu'il a apporté en tout. */
data class ReportFood(val name: String, val times: Int, val kcal: Double)

/** Part de l'énergie apportée par les protéines, glucides et lipides (0..1, total 1). */
data class EnergySplit(val proteins: Double, val carbs: Double, val fat: Double)

/** Relevé alimentaire à montrer à un nutritionniste ou à un diététicien. */
data class Report(
    val from: LocalDate, val to: LocalDate, val made: LocalDate,
    val name: String, val notes: String, val detail: Boolean,
    val profile: Profile, val goals: Goals.Values,
    val stats: PeriodStats,
    /** Chaque jour de la période (jusqu'à aujourd'hui), noté ou non. */
    val days: List<ReportDay>,
    val foods: List<ReportFood>,
    val energy: EnergySplit?,
    /** Pesées de la période, et la dernière d'avant pour situer le départ. */
    val weights: List<Pair<LocalDate, Double>>,
    val weightBefore: Pair<LocalDate, Double>?,
    /** Vitamines et minéraux en moyenne par jour (jours assez notés seulement), et les repères de la personne. */
    val micros: Micros.Intake? = null,
    val microRefs: Map<Micro, Double> = emptyMap(),
    /** Verres d'eau notés par jour sur la période. */
    val water: Map<LocalDate, Int> = emptyMap(),
)

object Reports {
    /** Repères ANSES pour un adulte : part de l'énergie (en %). */
    val proteinRange = 10..20
    val carbsRange = 40..55
    val fatRange = 35..40

    fun build(
        all: List<JournalEntry>, weights: List<Pair<LocalDate, Double>>, from: LocalDate, to: LocalDate, today: LocalDate,
        profile: Profile, goals: Goals.Values, info: (JournalEntry) -> EntryInfo,
        name: String = "", notes: String = "", detail: Boolean = true,
        microsOf: ((JournalEntry) -> Map<Micro, Double>?)? = null, water: Map<LocalDate, Int> = emptyMap(),
    ): Report {
        val end = minOf(to, today)
        // Les barres « par jour » de Stats servent ici quelle que soit la longueur de la période
        val stats = Stats.compute(all, from, to, Period.MONTH, goals, today, info)
        val inRange = all.filter { it.day in from..end }
        val byDay = inRange.groupBy { it.day }
        val days = if (end < from) emptyList() else generateSequence(from) { it.plusDays(1) }.takeWhile { it <= end }.map { d ->
            val list = byDay[d].orEmpty()
            ReportDay(d, list.fold(Nutrients()) { a, e -> a + e.values },
                list.groupBy { it.meal }.toSortedMap().map { (m, l) -> m to l })
        }.toList()
        val foods = inRange.groupBy { Stats.foodName(it).lowercase() }.map { (_, l) ->
            ReportFood(Stats.foodName(l.first()), l.size, l.sumOf { it.values.kcal ?: 0.0 })
        }.sortedWith(compareByDescending<ReportFood> { it.times }.thenByDescending { it.kcal }.thenBy { it.name })
        return Report(from, to, today, name.trim(), notes.trim(), detail, profile, goals, stats, days, foods, energy(stats.avg),
            weights.filter { it.first in from..end }, weights.lastOrNull { it.first < from },
            microsOf?.let { Micros.average(inRange, it) }, Micros.reference(profile), water.filterKeys { it in from..end })
    }

    /** Protéines et glucides : 4 kcal/g ; lipides : 9 kcal/g. */
    fun energy(n: Nutrients): EnergySplit? {
        val p = (n.proteins ?: 0.0) * 4; val g = (n.carbs ?: 0.0) * 4; val l = (n.fat ?: 0.0) * 9
        val t = p + g + l
        return if (t <= 0) null else EnergySplit(p / t, g / t, l / t)
    }

    /** « 150 g » ou « 1,5 portion ». */
    fun amount(e: JournalEntry): String {
        if (e.grams > 0) return "${e.grams.roundToInt()} g"
        val n = EntryEdit.portions(e.name).second
        val t = if (n == Math.rint(n)) n.toLong().toString() else "%.2f".format(Locale.FRENCH, n).trimEnd('0').trimEnd(',')
        return t + if (n >= 2) " portions" else " portion"
    }

    fun fileName(from: LocalDate, to: LocalDate): String = "Nutrifood-releve-$from-au-$to.pdf"

    fun n0(v: Double?): String = if (v == null) "–" else "%,d".format(Locale.FRENCH, v.roundToInt()).replace(' ', ' ').replace(' ', ' ')
    fun n1(v: Double?): String = if (v == null) "–" else "%.1f".format(Locale.FRENCH, v)
    fun pct(v: Double): String = "${(v * 100).roundToInt()} %"
}
