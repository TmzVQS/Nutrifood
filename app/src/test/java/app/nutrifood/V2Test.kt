package app.nutrifood

import app.nutrifood.data.Allergen
import app.nutrifood.data.BackupFormat
import app.nutrifood.data.Diet
import app.nutrifood.data.Goals
import app.nutrifood.data.Habit
import app.nutrifood.data.Health
import app.nutrifood.data.JournalEntry
import app.nutrifood.data.Meals
import app.nutrifood.data.MenuPlanner
import app.nutrifood.data.Micro
import app.nutrifood.data.Micros
import app.nutrifood.data.Nutrients
import app.nutrifood.data.Profile
import app.nutrifood.data.RecipeSearch
import app.nutrifood.data.Sex
import app.nutrifood.data.Activity
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.zip.GZIPInputStream

/** Nutrifood 2.0 : vitamines et minéraux, menu composé, repas habituels, Santé Connect, sauvegarde v2. Sur les vraies données. */
class V2Test {
    companion object {
        private fun asset(name: String) = GZIPInputStream(File("src/main/assets/$name").inputStream()).bufferedReader().use { it.readText() }
        val micros: Map<String, Map<Micro, Double>> by lazy { JSONObject(asset("micros.dat")).let { o -> o.keys().asSequence().associateWith { Micros.decodeRow(o.getJSONArray(it)) } } }
        val index by lazy { AuditTest.recipes.map { RecipeSearch.Indexed(it) } }
    }

    private val adult = Profile(sex = Sex.FEMALE, age = 35, heightCm = 168, weightKg = 62.0, activity = Activity.LIGHT)
    private val goals = Goals.Values(2000, 80, 240, 67)

    @Test fun ciqualHasMicros() {
        val f = AuditTest.foods
        assertTrue("aliments avec du fer : ${f.count { Micro.IRON in it.per100.micro }}", f.count { Micro.IRON in it.per100.micro } > 2500)
        val lentils = f.first { it.name.startsWith("Lentille") && it.name.contains("cuite") }
        assertTrue("fer des lentilles ${lentils.per100.micro}", (lentils.per100.micro[Micro.IRON] ?: 0.0) in 1.0..5.0)
        val tomato = f.first { it.name == "Tomate, crue" }
        assertTrue("vitamine C de la tomate", (tomato.per100.micro[Micro.VIT_C] ?: 0.0) in 5.0..40.0)
    }

    @Test fun nutrientsJsonKeepsMicros() {
        val n = Nutrients(kcal = 100.0, proteins = 5.0, micro = mapOf(Micro.IRON to 2.5, Micro.VIT_B12 to 0.12345))
        val back = Nutrients.fromJson(n.toJson())
        assertEquals(2.5, back.micro[Micro.IRON]!!, 1e-9)
        assertEquals(0.1235, back.micro[Micro.VIT_B12]!!, 1e-9)
        assertEquals(5.0, (n.times(200.0)).micro[Micro.IRON]!!, 1e-9)
        assertEquals(5.0, (n + n).micro[Micro.IRON]!!, 1e-9)
        // Un ancien journal (sans « m ») se relit sans vitamines
        assertTrue(Nutrients.fromJson(JSONObject("{\"kcal\":12}")).micro.isEmpty())
    }

    @Test fun microAverageNeedsKnownDays() {
        val d = LocalDate.of(2026, 12, 1)
        fun e(day: LocalDate, kcal: Double, iron: Double?) = JournalEntry(0, day, 1, "x", 100.0, Nutrients(kcal = kcal, micro = iron?.let { mapOf(Micro.IRON to it) }.orEmpty()), null)
        // Jour 1 : tout connu, 10 mg. Jour 2 : 75 % connu (6 mg pour 1 500 sur 2 000 kcal) → 8 mg estimés. Jour 3 : trop peu connu.
        val list = listOf(e(d, 2000.0, 10.0), e(d.plusDays(1), 1500.0, 6.0), e(d.plusDays(1), 500.0, null), e(d.plusDays(2), 800.0, 1.0), e(d.plusDays(2), 1200.0, null))
        val i = Micros.average(list) { null }!!
        assertEquals(2, i.days)
        assertEquals(9.0, i.perDay[Micro.IRON]!!, 1e-9)
        assertNull(Micros.average(listOf(e(d, 300.0, 1.0))) { null })
    }

    @Test fun richFoodsRespectProfile() {
        for ((name, p) in listOf("végétalien" to adult.copy(diet = Diet.VEGAN), "sans poisson" to adult.copy(allergies = setOf(Allergen.FISH, Allergen.MILK)))) {
            for (m in Micro.entries) {
                val list = Micros.richFoods(AuditTest.foods, m, p)
                assertTrue("$name $m vide", list.isNotEmpty() || m == Micro.VIT_B12 || m == Micro.VIT_D)
                list.forEach { (f, _) ->
                    assertTrue("$name : ${f.name}", app.nutrifood.data.Advice.eligible(f, p))
                }
            }
        }
        val iron = Micros.richFoods(AuditTest.foods, Micro.IRON, adult).map { it.first.name }
        assertTrue("fer : $iron", iron.none { Regex("thym|cumin|curry", RegexOption.IGNORE_CASE).containsMatchIn(it) })
    }

    @Test fun recipeMicrosPlausible() {
        assertTrue("recettes avec vitamines : ${micros.size}", micros.size > 3500)
        // Par part : jamais des valeurs absurdes (plus de 10 fois le repère d'un jour, hors vitamine A du foie)
        val refs = Micros.reference(adult)
        val bad = micros.filter { (_, m) -> m.any { (k, v) -> k != Micro.VIT_A && k != Micro.VIT_B12 && v > refs.getValue(k) * 10 } }
        assertTrue("valeurs absurdes : ${bad.keys.take(10)}", bad.size < 15)
    }

    @Test fun menuRespectsProfileAndGoals() {
        val week = LocalDate.of(2026, 12, 21)
        val slots = (0..6).flatMap { d -> listOf(1, 2).map { MenuPlanner.Slot(week.plusDays(d.toLong()), it) } }
        val profiles = listOf("tout" to adult, "végétarien" to adult.copy(diet = Diet.VEGETARIAN), "végétalien" to adult.copy(diet = Diet.VEGAN)) +
            Allergen.entries.map { it.name to adult.copy(allergies = setOf(it)) }
        val refs = Micros.reference(adult)
        for ((name, p) in profiles) {
            val t0 = System.nanoTime()
            val cands = MenuPlanner.candidates(index, AuditTest.facts, micros, p, listOf("riz", "tomate", "oignon"), MenuPlanner.Options(maxMinutes = 45))
            val plan = MenuPlanner.plan(slots, cands, goals, mapOf(Micro.IRON to 0.4), refs, emptyList(), "essai|$name")
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertEquals("$name : repas remplis", slots.size, plan.size)
            assertEquals("$name : jamais deux fois la même", plan.size, plan.values.map { it.recipe.id }.toSet().size)
            plan.forEach { (slot, c) ->
                val f = c.facts
                assertTrue("$name : ${c.recipe.title} allergène", f.allergens.none { it in p.allergies })
                if (p.diet == Diet.VEGETARIAN) assertTrue("$name : ${c.recipe.title}", f.vegetarian)
                if (p.diet == Diet.VEGAN) assertTrue("$name : ${c.recipe.title}", f.vegan)
                assertTrue("$name : ${c.recipe.title} ${c.minutes} min", c.minutes <= 45)
                val target = goals.kcal * MenuPlanner.mealShare.getValue(slot.meal)
                assertTrue("$name : ${c.recipe.title} ${f.kcal} kcal pour $target", f.kcal!! in target * 0.5..target * 1.6)
            }
            // En moyenne près de l'objectif (déjeuner + dîner = 65 % du jour)
            val avg = plan.values.sumOf { it.facts.kcal!! } / 7
            assertTrue("$name : $avg kcal par jour pour les deux repas", avg in goals.kcal * 0.5..goals.kcal * 0.8)
            assertTrue("$name : $ms ms", ms < 3000)
            assertTrue("$name : trop de la même viande ${plan.values.mapNotNull { it.main }}", plan.values.mapNotNull { it.main }.groupingBy { it }.eachCount().values.all { it <= 3 })
        }
        // Une autre graine : un autre menu
        val cands = MenuPlanner.candidates(index, AuditTest.facts, micros, adult, emptyList(), MenuPlanner.Options())
        val a = MenuPlanner.plan(slots, cands, goals, emptyMap(), refs, emptyList(), "a").values.map { it.recipe.id }
        val b = MenuPlanner.plan(slots, cands, goals, emptyMap(), refs, emptyList(), "b").values.map { it.recipe.id }
        assertTrue("menus trop proches", a.intersect(b.toSet()).size < a.size / 2)
    }

    /** Un menu en clair dans app/build/menu.txt (relu à l'œil). */
    @Test fun sampleMenu() {
        val week = LocalDate.of(2026, 12, 21)
        val slots = (0..6).flatMap { d -> listOf(1, 2).map { MenuPlanner.Slot(week.plusDays(d.toLong()), it) } }
        val out = StringBuilder()
        for ((name, p) in listOf("tout" to adult, "végétarien" to adult.copy(diet = Diet.VEGETARIAN))) {
            val cands = MenuPlanner.candidates(index, AuditTest.facts, micros, p, listOf("riz", "tomate", "lentilles"), MenuPlanner.Options(maxMinutes = 45))
            out.appendLine("== $name (${cands.size} recettes possibles)")
            MenuPlanner.plan(slots, cands, goals, mapOf(Micro.IRON to 0.4), Micros.reference(p), emptyList(), "essai").forEach { (s, c) ->
                out.appendLine("${s.day.dayOfWeek} ${Meals.names[s.meal]} : ${c.recipe.title} — ${c.facts.kcal?.toInt()} kcal, ${c.facts.proteins?.toInt()} g prot, ${c.minutes} min, placard ${(c.pantry * 100).toInt()} %, fer ${c.micros[Micro.IRON]}")
            }
        }
        File("build/menu.txt").writeText(out.toString())
    }

    @Test fun pantryShareCounts() {
        val r = index.first { ix -> ix.recipe.ingredients.size >= 4 && ix.recipe.ingredients.any { it.text.contains("riz", true) } }
        val have = RecipeSearch.prepare(listOf("riz"))
        assertTrue(RecipeSearch.pantryShare(r, have) > 0.0)
        assertEquals(0.0, RecipeSearch.pantryShare(r, emptyList()), 0.0)
    }

    @Test fun habitRoundTrip() {
        val items = listOf(JournalEntry(3, LocalDate.now(), 0, "Pain complet", 60.0, Nutrients(kcal = 150.0, micro = mapOf(Micro.IRON to 1.2)), "ciqual:7110"),
            JournalEntry(4, LocalDate.now(), 0, "Café", 0.0, Nutrients(kcal = 2.0), null))
        val back = Habit.decode(Habit.encode(items))
        assertEquals(items.map { it.name to it.grams }, back.map { it.name to it.grams })
        assertEquals(1.2, back[0].values.micro[Micro.IRON]!!, 1e-9)
        assertEquals("ciqual:7110", back[0].source)
        assertEquals(152.0, Habit(1, "x", 0, back).kcal, 1e-9)
    }

    @Test fun mealByHour() {
        assertEquals(0, Meals.byHour(LocalTime.of(7, 30)))
        assertEquals(1, Meals.byHour(LocalTime.of(12, 15)))
        assertEquals(3, Meals.byHour(LocalTime.of(16, 0)))
        assertEquals(2, Meals.byHour(LocalTime.of(20, 0)))
        assertEquals(2, Meals.byHour(LocalTime.of(1, 0)))
    }

    @Test fun activityBonus() {
        // Peu actif : l'activité habituelle est déjà comptée ; une petite marche ne change rien
        assertEquals(0, Health.Activity.bonus(adult, 150, null))
        // Une grosse sortie : la moitié de ce qui dépasse l'habitude
        val b = Health.Activity.bonus(adult, 900, null)
        assertTrue("bonus $b", b in 250..400)
        assertTrue(Health.Activity.bonus(adult, 5000, null) <= 800)
        // Sans mesure des calories : les pas (20 000 pas ≈ 700 kcal pour 62 kg)
        assertTrue(Health.Activity.bonus(adult, null, 20000) > 0)
        // Profil incomplet : rien
        assertEquals(0, Health.Activity.bonus(Profile(), 900, null))
    }

    @Test fun backupV2ReadsV1() {
        val v1 = """{"type":"nutrifood-sauvegarde","version":1,"date":"2026-01-01T10:00:00","tables":{"journal":[{"id":1,"day":"2026-01-01","meal":0,"name":"Pain","grams":50,"json":"{\"kcal\":130}","added":1}]},"reglages":{}}"""
        val c = BackupFormat.decode(v1)
        assertEquals(1, c.tables["journal"]!!.length())
        assertTrue("habit" !in c.tables)
        val v3 = v1.replace("\"version\":1", "\"version\":3")
        assertTrue(runCatching { BackupFormat.decode(v3) }.isFailure)
        assertEquals(2, BackupFormat.VERSION)
        assertTrue("habit" in BackupFormat.TABLES && "water" in BackupFormat.TABLES)
    }

    @Test fun microFormatIsDecimal() {
        org.junit.Assert.assertEquals("1,8 mg", app.nutrifood.data.Micros.format(app.nutrifood.data.Micro.IRON, 1.75))
        org.junit.Assert.assertEquals("0,8 µg", app.nutrifood.data.Micros.format(app.nutrifood.data.Micro.VIT_B12, 0.75))
        org.junit.Assert.assertEquals("15 µg", app.nutrifood.data.Micros.format(app.nutrifood.data.Micro.VIT_D, 15.0))
        org.junit.Assert.assertEquals("950 mg", app.nutrifood.data.Micros.format(app.nutrifood.data.Micro.CALCIUM, 950.0))
        org.junit.Assert.assertEquals("2 mg", app.nutrifood.data.Micros.format(app.nutrifood.data.Micro.IRON, 2.0))
    }
}
