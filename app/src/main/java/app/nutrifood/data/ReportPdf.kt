package app.nutrifood.data

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Le relevé en PDF (A4) : une première page de synthèse, puis le détail jour par jour.
 * Dessiné avec PdfDocument d'Android : rien ne quitte le téléphone.
 */
class ReportPdf private constructor(private val r: Report) {
    companion object {
        fun write(r: Report, out: OutputStream) = ReportPdf(r).render(out)

        private const val W = 595f
        private const val H = 842f
        private const val M = 42f
        private const val CW = W - 2 * M
        private const val BOTTOM = H - 50f

        private const val INK = 0xFF1C2420.toInt()
        private const val GREY = 0xFF66706B.toInt()
        private const val LIGHT = 0xFFA3ACA8.toInt()
        private const val RULE = 0xFFDCE2DF.toInt()
        private const val ZEBRA = 0xFFF3F6F4.toInt()
        private const val GREEN = 0xFF2B9A57.toInt()
        private const val GREEN_SOFT = 0xFFE5F3EA.toInt()
        private const val PROT = 0xFF3B7DD8.toInt()
        private const val CARB = 0xFF2BA39A.toInt()
        private const val FAT = 0xFFD9822B.toInt()
        private const val WARN = 0xFFC2462E.toInt()

        private val longDate = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)
        private val shortDate = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)
        private val dayName = DateTimeFormatter.ofPattern("EEE d MMM", Locale.FRENCH)
        private val fullDay = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
    }

    private val doc = PdfDocument()
    private var page: PdfDocument.Page? = null
    private lateinit var cv: Canvas
    private var y = 0f
    private var pageNo = 0

    private fun paint(size: Float, bold: Boolean = false, color: Int = INK) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    private fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }

    private val body = paint(9.5f)
    private val bodyBold = paint(9.5f, true)
    private val small = paint(8f, color = GREY)
    private val cell = paint(8.5f)
    private val cellBold = paint(8.5f, true)
    private val cellGrey = paint(8.5f, color = LIGHT)
    private val head = paint(7.5f, true, GREY)

    // ------------------------------------------------------------------ pages

    private fun render(out: OutputStream) {
        try {
            newPage()
            cover()
            averages()
            energy()
            chart()
            weight()
            waterAndMicros()
            quality()
            topFoods()
            notes()
            dayTable()
            if (r.detail) mealDetail()
            closing()
            finishPage()
            doc.writeTo(out)
        } finally { doc.close() }
    }

    private fun periodText(): String {
        val logged = r.days.count { it.logged }
        val span = "Du ${longDate.format(r.from)} au ${longDate.format(r.to)}"
        val cut = if (r.to > r.made) " (noté jusqu'au ${longDate.format(r.made)})" else ""
        return "$span$cut · ${r.days.size} jour${if (r.days.size > 1) "s" else ""}, $logged noté${if (logged > 1) "s" else ""}"
    }

    private fun newPage() {
        finishPage()
        pageNo++
        val p = doc.startPage(PdfDocument.PageInfo.Builder(W.toInt(), H.toInt(), pageNo).create())
        page = p; cv = p.canvas
        y = M
        if (pageNo > 1) {
            cv.drawText("Relevé alimentaire", M, y + 8, paint(8.5f, true, GREEN))
            text(periodText(), W - M, y + 8, small, right = true)
            cv.drawRect(M, y + 14, W - M, y + 14.6f, fill(RULE))
            y += 32
        }
    }

    private fun finishPage() {
        val p = page ?: return
        cv.drawRect(M, H - 34, W - M, H - 33.6f, fill(RULE))
        cv.drawText("Nutrifood · valeurs estimées d'après ce qui a été noté (Ciqual ANSES, Open Food Facts)", M, H - 22, small)
        text("Page $pageNo", W - M, H - 22, small, right = true)
        doc.finishPage(p)
        page = null
    }

    /** Passe à la page suivante si [h] points ne tiennent plus. */
    private fun need(h: Float) { if (y + h > BOTTOM) newPage() }

    // ------------------------------------------------------------------ briques

    private fun text(s: String, x: Float, baseline: Float, p: Paint, right: Boolean = false, maxW: Float = CW) {
        val t = fit(s, p, maxW)
        cv.drawText(t, if (right) x - p.measureText(t) else x, baseline, p)
    }

    private fun fit(s: String, p: Paint, maxW: Float): String {
        if (p.measureText(s) <= maxW) return s
        var n = p.breakText(s, true, maxW - p.measureText("…"), null)
        while (n > 0 && s[n - 1] == ' ') n--
        return s.take(n) + "…"
    }

    private fun wrap(s: String, p: Paint, maxW: Float): List<String> = s.split('\n').flatMap { para ->
        if (para.isBlank()) return@flatMap listOf("")
        val out = ArrayList<String>(); var line = ""
        for (w in para.split(' ').filter { it.isNotEmpty() }) {
            val t = if (line.isEmpty()) w else "$line $w"
            if (p.measureText(t) <= maxW || line.isEmpty()) line = t else { out += line; line = w }
        }
        if (line.isNotEmpty()) out += line
        out
    }

    private fun paragraph(s: String, p: Paint = body, indent: Float = 0f, gap: Float = 4f) {
        val lh = p.textSize * 1.4f
        for (l in wrap(s, p, CW - indent)) { need(lh); y += lh; cv.drawText(l, M + indent, y - lh * 0.28f, p) }
        y += gap
    }

    private fun section(title: String, sub: String? = null, keep: Float = 60f) {
        need(34 + keep)
        y += 18
        val tp = paint(12.5f, true)
        cv.drawRect(M, y - 10, M + 3, y + 2, fill(GREEN))
        cv.drawText(title, M + 9, y, tp)
        if (sub != null) cv.drawText(sub, M + 13 + tp.measureText(title), y, small)
        y += 10
    }

    private class Col(val title: String, val w: Float, val right: Boolean = true)
    private enum class Kind { NORMAL, BOLD, GREY, BAND }
    private class Row(val cells: List<String>, val kind: Kind = Kind.NORMAL, val warn: Set<Int> = emptySet())

    /** Tableau : colonnes en fractions de la largeur ; l'en-tête est répété en haut de chaque page. */
    private fun table(cols: List<Col>, rows: List<Row>, rowH: Float = 15f) {
        val xs = cols.runningFold(M) { x, c -> x + c.w * CW }
        fun header() {
            y += 4
            cols.forEachIndexed { i, c -> text(c.title, if (c.right) xs[i + 1] - 5 else xs[i] + 5, y + 9, head, right = c.right, maxW = c.w * CW - 8) }
            y += 13
            cv.drawRect(M, y - 1, W - M, y - 0.4f, fill(RULE))
        }
        need(rowH * minOf(rows.size, 3) + 18)
        header()
        rows.forEachIndexed { k, row ->
            if (y + rowH > BOTTOM) { newPage(); header() }
            when {
                row.kind == Kind.BAND -> cv.drawRect(M, y, W - M, y + rowH, fill(GREEN_SOFT))
                row.kind == Kind.BOLD -> cv.drawRect(M, y, W - M, y + 0.6f, fill(INK))
                k % 2 == 1 -> cv.drawRect(M, y, W - M, y + rowH, fill(ZEBRA))
            }
            if (row.kind == Kind.BAND) text(row.cells.first(), M + 5, y + rowH - 4.5f, paint(8.5f, true, GREEN), maxW = CW - 10)
            else row.cells.forEachIndexed { i, s ->
                val p = when {
                    i in row.warn -> paint(8.5f, row.kind == Kind.BOLD, WARN)
                    row.kind == Kind.BOLD -> cellBold
                    row.kind == Kind.GREY -> cellGrey
                    else -> cell
                }
                val c = cols[i]
                text(s, if (c.right) xs[i + 1] - 5 else xs[i] + 5, y + rowH - 4.5f, p, right = c.right, maxW = c.w * CW - 8)
            }
            y += rowH
        }
        y += 4
    }

    // ------------------------------------------------------------------ sections

    private fun cover() {
        cv.drawRect(0f, 0f, W, 96f, fill(GREEN))
        cv.drawText("Relevé alimentaire", M, 46f, paint(23f, true, 0xFFFFFFFF.toInt()))
        cv.drawText(periodText(), M, 68f, paint(10f, color = 0xFFE4F4EA.toInt()))
        val whiteSmall = paint(9f, color = 0xFFE4F4EA.toInt())
        if (r.name.isNotEmpty()) text(r.name, W - M, 46f, paint(12f, true, 0xFFFFFFFF.toInt()), right = true, maxW = 200f)
        text("Établi le ${longDate.format(r.made)} avec Nutrifood", W - M, 68f, whiteSmall, right = true, maxW = 200f)
        y = 108f

        val p = r.profile
        val lastWeight = r.weights.lastOrNull() ?: r.weightBefore
        val weightKg = lastWeight?.second ?: p.weightKg
        val bmi = if (weightKg != null && p.heightCm != null) weightKg / (p.heightCm / 100.0).let { it * it } else null
        val items = listOf(
            "Sexe" to (p.sex?.label ?: "non renseigné"),
            "Âge" to (p.age?.let { "$it ans" } ?: "non renseigné"),
            "Taille" to (p.heightCm?.let { "$it cm" } ?: "non renseignée"),
            "Poids" to (weightKg?.let { "${Reports.n1(it)} kg" + (lastWeight?.let { w -> " (${shortDate.format(w.first)})" } ?: "") } ?: "non renseigné"),
            "IMC" to (bmi?.let { Reports.n1(it) } ?: "–"),
            "Activité" to p.activity.label,
            "Objectif" to p.goal.label,
            "Régime" to p.diet.label,
            "Allergies" to (p.allergies.joinToString(", ") { it.label }.ifEmpty { "aucune signalée" }),
        )
        section("La personne", keep = 80f)
        grid(items, 3)
        val g = r.goals
        paragraph("Objectifs du jour ${if (p.autoGoals && p.complete) "calculés à partir du profil (Mifflin-St Jeor)" else "réglés dans l'appli"} : " +
            "${Reports.n0(g.kcal.toDouble())} kcal, ${g.proteins} g de protéines, ${g.carbs} g de glucides, ${g.fat} g de lipides.", small, gap = 0f)
    }

    /** Étiquette en petit au-dessus, valeur en gras, sur [n] colonnes. */
    private fun grid(items: List<Pair<String, String>>, n: Int) {
        val cw = CW / n
        items.chunked(n).forEach { line ->
            need(30f)
            line.forEachIndexed { i, (k, v) ->
                val x = M + i * cw
                cv.drawText(k, x, y + 9, small)
                text(v, x, y + 22, bodyBold, maxW = cw - 10)
            }
            y += 29
        }
    }

    private fun averages() {
        val s = r.stats; val a = s.avg; val g = r.goals
        section("Moyennes par jour noté", if (s.loggedDays > 0) "sur ${s.loggedDays} jour${if (s.loggedDays > 1) "s" else ""}" else null)
        if (s.loggedDays == 0) { paragraph("Aucun repas noté sur cette période."); return }
        fun goalGap(v: Double?, goal: Number): String = if (v == null) "–" else {
            val d = v / goal.toDouble() - 1
            if (abs(d) < 0.05) "dans l'objectif" else (if (d > 0) "+" else "−") + Reports.pct(abs(d))
        }
        fun refGap(v: Double?, ref: Double, atLeast: Boolean): String = when {
            v == null -> "–"
            atLeast -> if (v >= ref) "atteint" else "en dessous"
            else -> if (v <= ref) "respecté" else "au-dessus"
        }
        val perKg = r.profile.weightKg?.let { w -> a.proteins?.let { " (${Reports.n1(it / w)} g/kg)" } }.orEmpty()
        val rows = listOf(
            Row(listOf("Énergie", "${Reports.n0(a.kcal)} kcal", "${Reports.n0(g.kcal.toDouble())} kcal", goalGap(a.kcal, g.kcal))),
            Row(listOf("Protéines", "${Reports.n0(a.proteins)} g$perKg", "${g.proteins} g", goalGap(a.proteins, g.proteins))),
            Row(listOf("Glucides", "${Reports.n0(a.carbs)} g", "${g.carbs} g", goalGap(a.carbs, g.carbs))),
            Row(listOf("   dont sucres", "${Reports.n0(a.sugars)} g", "≤ ${References.SUGARS_MAX.toInt()} g", refGap(a.sugars, References.SUGARS_MAX, false)),
                warn = if ((a.sugars ?: 0.0) > References.SUGARS_MAX) setOf(3) else emptySet()),
            Row(listOf("Lipides", "${Reports.n0(a.fat)} g", "${g.fat} g", goalGap(a.fat, g.fat))),
            Row(listOf("   dont acides gras saturés", "${Reports.n1(a.saturated)} g", "≤ ${References.SATURATED_MAX.toInt()} g", refGap(a.saturated, References.SATURATED_MAX, false)),
                warn = if ((a.saturated ?: 0.0) > References.SATURATED_MAX) setOf(3) else emptySet()),
            Row(listOf("Fibres", "${Reports.n1(a.fiber)} g", "≥ ${References.FIBER_MIN.toInt()} g", refGap(a.fiber, References.FIBER_MIN, true)),
                warn = if (a.fiber != null && a.fiber < References.FIBER_MIN) setOf(3) else emptySet()),
            Row(listOf("Sel", "${Reports.n1(a.salt)} g", "≤ ${References.SALT_MAX.toInt()} g", refGap(a.salt, References.SALT_MAX, false)),
                warn = if ((a.salt ?: 0.0) > References.SALT_MAX) setOf(3) else emptySet()),
            Row(listOf("Fruits et légumes (estimation)", "${Reports.n0(s.fruitVegPerDay)} g", "≥ ${References.FRUIT_VEG_MIN.toInt()} g",
                refGap(s.fruitVegPerDay, References.FRUIT_VEG_MIN, true)), warn = if (s.fruitVegPerDay < References.FRUIT_VEG_MIN) setOf(3) else emptySet()),
        )
        table(listOf(Col("", 0.40f, false), Col("Moyenne / jour", 0.22f), Col("Objectif ou repère", 0.20f), Col("Écart", 0.18f)), rows)
        paragraph("Jours dans l'objectif calorique (à 10 % près) : ${s.daysOnTarget} sur ${s.loggedDays}. " +
            "Jours avec assez de protéines : ${s.proteinDays} sur ${s.loggedDays}. Repères : ANSES et OMS pour un adulte.", small)
    }

    private fun energy() {
        val e = r.energy ?: return
        section("Répartition de l'énergie", "part des calories apportée par chacun", keep = 90f)
        val parts = listOf(Triple("Protéines", e.proteins, PROT), Triple("Glucides", e.carbs, CARB), Triple("Lipides", e.fat, FAT))
        val ranges = listOf(Reports.proteinRange, Reports.carbsRange, Reports.fatRange)
        y += 4
        var x = M
        val rect = RectF()
        parts.forEach { (_, v, col) -> rect.set(x, y, x + CW * v.toFloat(), y + 14); cv.drawRect(rect, fill(col)); x += CW * v.toFloat() }
        y += 14
        val cw = CW / 3
        parts.forEachIndexed { i, (name, v, col) ->
            val lx = M + i * cw
            cv.drawRect(lx, y + 8, lx + 8, y + 16, fill(col))
            val pc = Math.round(v * 100).toInt()
            val out = pc !in ranges[i]
            cv.drawText("$name ${Reports.pct(v)}", lx + 12, y + 16, if (out) paint(9.5f, true, WARN) else bodyBold)
            cv.drawText("repère ${ranges[i].first}–${ranges[i].last} %", lx + 12, y + 27, small)
        }
        y += 34

        val byMeal = r.stats.kcalByMeal
        val total = byMeal.sum()
        if (total > 0 && r.stats.loggedDays > 0) {
            need(70f)
            y += 6
            cv.drawText("Par repas", M, y + 9, bodyBold)
            y += 14
            Meals.names.forEachIndexed { i, name ->
                val share = byMeal[i] / total
                cv.drawText(name, M, y + 9, cell)
                val bx = M + 95; val bw = CW - 95 - 150
                cv.drawRect(bx, y + 2, bx + bw, y + 10, fill(ZEBRA))
                cv.drawRect(bx, y + 2, bx + bw * share.toFloat(), y + 10, fill(GREEN))
                text("${Reports.pct(share)} · ${Reports.n0(byMeal[i] / r.stats.loggedDays)} kcal / jour", W - M, y + 9, cell, right = true)
                y += 14
            }
        }
    }

    /** Calories de chaque jour, avec la ligne de l'objectif. */
    private fun chart() {
        val days = r.days
        if (days.size < 2 || days.size > 62 || days.none { it.logged }) return
        section("Calories jour par jour", keep = 150f)
        val h = 120f; val top = y + 8; val base = top + h
        val goal = r.goals.kcal.toDouble()
        val max = maxOf(days.maxOf { it.total.kcal ?: 0.0 }, goal) * 1.12
        val left = M + 30
        val slot = (W - M - left) / days.size
        val bw = (slot * 0.68f).coerceAtMost(22f)
        // Graduations
        val step = listOf(250.0, 500.0, 1000.0).first { max / it <= 6 }
        var v = 0.0
        while (v <= max) {
            val gy = base - (v / max * h).toFloat()
            cv.drawRect(left, gy, W - M, gy + 0.4f, fill(RULE))
            text(Reports.n0(v), left - 4, gy + 3, small, right = true)
            v += step
        }
        val labelEvery = ceil(days.size / 16.0).toInt()
        days.forEachIndexed { i, d ->
            val cx = left + slot * i + slot / 2
            val k = d.total.kcal ?: 0.0
            if (d.logged) {
                val over = k > goal * 1.1
                cv.drawRoundRect(RectF(cx - bw / 2, base - (k / max * h).toFloat(), cx + bw / 2, base), 2f, 2f, fill(if (over) FAT else GREEN))
            } else cv.drawRect(cx - bw / 2, base - 1.5f, cx + bw / 2, base, fill(LIGHT))
            if (i % labelEvery == 0) {
                val lab = if (days.size <= 10) dayName.format(d.day).replace(".", "") else d.day.dayOfMonth.toString()
                val p = paint(7f, color = GREY)
                cv.drawText(lab, cx - p.measureText(lab) / 2, base + 10, p)
            }
        }
        val gy = base - (goal / max * h).toFloat()
        cv.drawLine(left, gy, W - M, gy, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK; strokeWidth = 0.8f; style = Paint.Style.STROKE; pathEffect = DashPathEffect(floatArrayOf(3f, 2.5f), 0f)
        })
        val gl = "objectif ${Reports.n0(goal)} kcal"
        val gp = paint(7.5f, true)
        cv.drawRect(W - M - gp.measureText(gl) - 6, gy - 11, W - M, gy - 1, fill(0xFFFFFFFF.toInt()))
        text(gl, W - M - 3, gy - 3, gp, right = true)
        y = base + 16
        paragraph("Barres orange : plus de 10 % au-dessus de l'objectif. Trait gris : jour non noté.", small, gap = 0f)
    }

    private fun weight() {
        val w = r.weights
        if (w.isEmpty() && r.weightBefore == null) return
        section("Poids", keep = 30f)
        val start = w.firstOrNull() ?: r.weightBefore!!
        val last = w.lastOrNull() ?: start
        val txt = if (start == last) "${Reports.n1(last.second)} kg le ${longDate.format(last.first)}" +
            (if (w.isEmpty()) " (aucune pesée pendant la période)" else "")
        else {
            val d = last.second - start.second
            "${Reports.n1(start.second)} kg le ${longDate.format(start.first)}, puis ${Reports.n1(last.second)} kg le ${longDate.format(last.first)} : " +
                (if (d > 0) "+" else if (d < 0) "−" else "") + "${Reports.n1(abs(d))} kg."
        }
        paragraph(txt + if (w.size > 1) " ${w.size} pesées sur la période." else "")
    }

    /** Eau notée, puis vitamines et minéraux par rapport aux repères de l'ANSES. */
    private fun waterAndMicros() {
        val w = r.water.values.filter { it > 0 }
        if (w.isNotEmpty()) {
            section("Eau", keep = 30f)
            val avg = w.average()
            paragraph("${w.size} jour${if (w.size > 1) "s" else ""} avec de l'eau notée : ${Reports.n1(avg)} verres de 25 cl en moyenne " +
                "(${Reports.n1(avg * Water.GLASS_ML / 1000)} L), pour un repère d'environ ${Water.GOAL} verres de boissons par jour.")
        }
        val m = r.micros ?: return
        section("Vitamines et minéraux", "moyenne de ${m.days} jour${if (m.days > 1) "s" else ""} assez notés")
        table(listOf(Col("Nutriment", 0.4f, false), Col("Par jour", 0.2f), Col("Repère ANSES", 0.2f), Col("Part", 0.2f)),
            Micros.gaps(m, r.microRefs).map { (x, share) ->
                Row(listOf(x.label, Micros.format(x, m.perDay[x] ?: 0.0), Micros.format(x, r.microRefs.getValue(x)), Reports.pct(share)),
                    warn = if (share < 0.7) setOf(3) else emptySet())
            })
        paragraph("Estimation d'après la table Ciqual : seules les lignes dont la composition est connue comptent, et chaque jour est complété " +
            "dans la même proportion. Les compléments alimentaires et le soleil (vitamine D) ne sont pas comptés.", small)
    }

    private fun quality() {
        val s = r.stats
        if (s.entries == 0) return
        section("Ce qui a été mangé", keep = 60f)
        val lines = ArrayList<String>()
        lines += "${s.entries} aliments ou plats notés, ${s.distinctFoods} différents" +
            (if (s.newFoods.isNotEmpty()) ", dont ${s.newFoods.size} jamais notés avant." else ".")
        if (s.recipes > 0) lines += "${s.recipes} recette${if (s.recipes > 1) "s" else ""} cuisinée${if (s.recipes > 1) "s" else ""}" +
            (if (s.cuisines.isNotEmpty()) " : " + s.cuisines.take(3).joinToString(", ") { "${it.first} (${it.second})" } + "." else ".")
        if (s.products > 0) {
            val ns = listOf("a", "b", "c", "d", "e").mapNotNull { k -> s.nutriScores[k]?.let { "${k.uppercase()} : $it" } }
            lines += "${s.products} produit${if (s.products > 1) "s" else ""} emballé${if (s.products > 1) "s" else ""} scanné${if (s.products > 1) "s" else ""}" +
                (if (ns.isNotEmpty()) ", Nutri-Score ${ns.joinToString(", ")}" else "") +
                ", ${s.ultraProcessed} ultra-transformé${if (s.ultraProcessed > 1) "s" else ""} (NOVA 4)."
        }
        lines.forEach { paragraph("•  $it", gap = 1f) }
        if (s.groups.isNotEmpty()) {
            y += 4
            need(20f)
            cv.drawText("Origine des calories", M, y + 9, bodyBold)
            y += 12
            s.groups.take(7).forEach { (g, share) ->
                need(13f)
                cv.drawText(fit(g, cell, 190f), M, y + 9, cell)
                val bx = M + 200; val bw = CW - 200 - 40
                cv.drawRect(bx, y + 3, bx + bw, y + 9, fill(ZEBRA))
                cv.drawRect(bx, y + 3, bx + bw * share.toFloat(), y + 9, fill(CARB))
                text(Reports.pct(share), W - M, y + 9, cell, right = true)
                y += 13
            }
        }
    }

    private fun topFoods() {
        if (r.foods.isEmpty()) return
        val total = r.foods.sumOf { it.kcal }.takeIf { it > 0 } ?: 1.0
        section("Aliments les plus souvent notés")
        table(listOf(Col("Aliment", 0.55f, false), Col("Fois", 0.12f), Col("kcal en tout", 0.17f), Col("Part des kcal", 0.16f)),
            r.foods.take(15).map { f -> Row(listOf(f.name, "${f.times}", Reports.n0(f.kcal), Reports.pct(f.kcal / total))) })
    }

    private fun notes() {
        if (r.notes.isEmpty()) return
        section("Remarques", keep = 30f)
        paragraph(r.notes)
    }

    private fun dayTable() {
        if (r.days.isEmpty()) return
        section("Jour par jour", keep = 220f)
        val rows = r.days.map { d ->
            val t = d.total
            if (!d.logged) Row(listOf(dayName.format(d.day), "non noté", "", "", "", "", ""), Kind.GREY)
            else Row(listOf(dayName.format(d.day), Reports.n0(t.kcal), Reports.n0(t.proteins), Reports.n0(t.carbs), Reports.n0(t.fat), Reports.n1(t.fiber), Reports.n1(t.salt)),
                warn = if ((t.kcal ?: 0.0) > r.goals.kcal * 1.1) setOf(1) else emptySet())
        }
        val a = r.stats.avg
        val avg = Row(listOf("Moyenne (jours notés)", Reports.n0(a.kcal), Reports.n0(a.proteins), Reports.n0(a.carbs), Reports.n0(a.fat), Reports.n1(a.fiber), Reports.n1(a.salt)), Kind.BOLD)
        table(listOf(Col("Jour", 0.22f, false), Col("kcal", 0.13f), Col("Protéines g", 0.13f), Col("Glucides g", 0.13f), Col("Lipides g", 0.13f),
            Col("Fibres g", 0.13f), Col("Sel g", 0.13f)), rows + avg)
    }

    private fun mealDetail() {
        val logged = r.days.filter { it.logged || it.meals.isNotEmpty() }
        if (logged.isEmpty()) return
        section("Détail des repas", "ce qui a été noté, avec les quantités", keep = 160f)
        logged.forEach { d ->
            need(70f)
            y += 10
            val t = d.total
            cv.drawText(fullDay.format(d.day).replaceFirstChar { it.uppercase() }, M, y + 10, paint(10.5f, true))
            text("${Reports.n0(t.kcal)} kcal · P ${Reports.n0(t.proteins)} g · G ${Reports.n0(t.carbs)} g · L ${Reports.n0(t.fat)} g", W - M, y + 10, small, right = true)
            y += 12
            val rows = d.meals.flatMap { (m, list) ->
                val mk = list.sumOf { it.values.kcal ?: 0.0 }
                listOf(Row(listOf("${Meals.names.getOrElse(m) { "Repas" }} · ${Reports.n0(mk)} kcal"), Kind.BAND)) +
                    list.map { e -> Row(listOf(EntryEdit.baseName(e), Reports.amount(e), Reports.n0(e.values.kcal), Reports.n1(e.values.proteins),
                        Reports.n1(e.values.carbs), Reports.n1(e.values.fat))) }
            }
            table(listOf(Col("Aliment", 0.44f, false), Col("Quantité", 0.16f), Col("kcal", 0.10f), Col("Prot. g", 0.10f), Col("Gluc. g", 0.10f), Col("Lip. g", 0.10f)), rows, rowH = 14f)
        }
    }

    private fun closing() {
        need(40f)
        y += 14
        paragraph("Valeurs estimées à partir de la table Ciqual (ANSES), d'Open Food Facts et des recettes, d'après ce que la personne a noté dans Nutrifood. " +
            "Les jours non notés ne comptent pas dans les moyennes. Ce relevé n'est pas un avis médical.", small)
    }
}
