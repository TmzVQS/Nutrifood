package app.nutrifood.ui

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.data.Advice
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.Goal
import app.nutrifood.data.Nutrients
import app.nutrifood.data.Recipe
import app.nutrifood.data.RecipeFacts
import app.nutrifood.data.Tip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Couleur d'un conseil. */
@Composable
fun tipColor(l: Tip.Level): Color = when (l) {
    Tip.Level.GOOD -> MaterialTheme.colorScheme.primary; Tip.Level.WARN -> Nutri.carbs(); Tip.Level.BAD -> MaterialTheme.colorScheme.error
}

/** Un conseil : petite carte teintée de sa couleur, avec une icône (bien, attention, problème). */
@Composable
fun TipRow(t: Tip) {
    val col = tipColor(t.level)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(col.copy(alpha = 0.12f)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(when (t.level) { Tip.Level.GOOD -> Icons.Rounded.CheckCircle; Tip.Level.WARN -> Icons.Rounded.Info; Tip.Level.BAD -> Icons.Rounded.Warning },
            null, tint = col, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(t.text, fontSize = 14.5.sp, color = MaterialTheme.colorScheme.onSurface,
            fontWeight = if (t.level == Tip.Level.BAD) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** Conseils pour mon objectif : ce qui manque aujourd'hui et cette semaine, idées de repas, aliments à privilégier. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdviceScreen(vm: AppViewModel) {
    val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
    val goals by vm.app.goals.values.collectAsStateWithLifecycle()
    val all by vm.recipes.all.collectAsStateWithLifecycle()
    val facts by vm.app.facts.facts.collectAsStateWithLifecycle()
    val today = remember(vm.revision) { vm.db.entries(LocalDate.now()).fold(Nutrients()) { a, e -> a + e.values } }
    // Les 7 jours d'avant (aujourd'hui n'est pas fini : il fausserait la moyenne)
    val week = remember(vm.revision) { vm.db.totalsByDay(LocalDate.now().minusDays(7), LocalDate.now().minusDays(1)) }
    val c = MaterialTheme.colorScheme
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.app.facts.ensure() }
    val kcalLeft = goals.kcal - (today.kcal ?: 0.0)
    val protLeft = goals.proteins - (today.proteins ?: 0.0)
    val ideas by produceState<List<Pair<Recipe, RecipeFacts>>?>(null, facts, all, profile, vm.openedOn, kcalLeft, protLeft) {
        val f = facts ?: return@produceState; val list = all ?: return@produceState
        value = withContext(Dispatchers.Default) { Advice.recipes(list, f, profile, kcalLeft, protLeft, vm.openedOn, vm.ideasSeed) }
    }
    val foods by produceState<List<CiqualFood>?>(null, profile) { value = withContext(Dispatchers.Default) { Advice.foods(vm.app.foods.all, profile) } }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Conseils pour mon objectif") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } },
            colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = c.surface))
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                // Objectif
                NutriCard(color = c.primaryContainer) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.Flag, c.primary)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Objectif : ${profile.goal.label.lowercase()}", fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = c.onPrimaryContainer)
                            Text("${goals.kcal} kcal et ${goals.proteins} g de protéines par jour", fontSize = 13.5.sp, color = c.onPrimaryContainer)
                        }
                    }
                    if (!profile.complete) Button(onClick = { vm.push(Screen.Profile) }, modifier = Modifier.padding(top = 10.dp)) { Text("Compléter mon profil pour des objectifs précis") }
                }
            }
            item {
                Head("Aujourd'hui")
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stat(Modifier.weight(1f), if (kcalLeft >= 0) "${kcalLeft.roundToInt()}" else "+${(-kcalLeft).roundToInt()}",
                        if (kcalLeft >= 0) "kcal qu'il te reste" else "kcal de plus que l'objectif", if (kcalLeft >= 0) c.primary else c.error,
                        ((today.kcal ?: 0.0) / goals.kcal).toFloat())
                    Stat(Modifier.weight(1f), if (protLeft > 0) "${protLeft.roundToInt()} g" else "✓", if (protLeft > 0) "de protéines à manger" else "protéines : objectif atteint",
                        Nutri.proteins(), ((today.proteins ?: 0.0) / goals.proteins).toFloat())
                }
            }
            item {
                Head("Les 7 derniers jours")
                NutriCard {
                    val gap = Advice.week(week.values, goals)
                    if (gap == null || gap.days < 2) Text("Note tes repas au moins deux jours pour voir ce qui manque en moyenne (la journée en cours n'est pas comptée).",
                        color = c.onSurfaceVariant)
                    else {
                        Text("Moyenne sur ${gap.days} jour${if (gap.days > 1) "s" else ""} notés, par rapport à l'objectif", fontSize = 13.sp, color = c.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        GapRow("Calories", gap.kcal, c.primary); GapRow("Protéines", gap.proteins, Nutri.proteins())
                        GapRow("Glucides", gap.carbs, Nutri.carbs()); GapRow("Lipides", gap.fat, Nutri.fat())
                        weekTip(gap, profile.goal)?.let { Spacer(Modifier.height(6.dp)); TipRow(it) }
                    }
                }
            }
            item {
                Head("Idées de repas pour la suite de ta journée")
                if (ideas == null) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Text("  Calcul des valeurs des recettes…") }
                else if (ideas!!.isEmpty()) Text("Aucune recette ne correspond pour l'instant.", color = c.onSurfaceVariant)
                else Text("De nouvelles idées chaque jour, choisies pour toi.", fontSize = 13.sp, color = c.onSurfaceVariant)
            }
            items(ideas.orEmpty(), key = { "r" + it.first.id }) { (r, f) ->
                NutriCard(onClick = { vm.push(Screen.RecipeView(r.id)) }, padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RecipeThumb(r, 56); Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(r.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                f.kcal?.let { Tag("≈ ${it.roundToInt()} kcal", c.primary) }
                                f.proteins?.let { Tag("${it.roundToInt()} g protéines", Nutri.proteins()) }
                            }
                        }
                    }
                }
            }
            item {
                Head(when (profile.goal) { Goal.MUSCLE -> "Aliments riches en protéines"; Goal.LOSE -> "Aliments rassasiants et peu caloriques"; Goal.MAINTAIN -> "Aliments riches en fibres" })
                Text("À mettre sur ta liste de courses (sans tes allergènes" + (if (profile.diet != app.nutrifood.data.Diet.ALL) " ni ce que ton régime exclut" else "") + ").",
                    fontSize = 13.sp, color = c.onSurfaceVariant)
            }
            items(foods.orEmpty(), key = { "f" + it.code }) { f ->
                NutriCard(padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                f.per100.kcal?.let { Tag("${it.roundToInt()} kcal", c.primary) }
                                f.per100.proteins?.let { Tag("${it.roundToInt()} g prot.", Nutri.proteins()) }
                                f.per100.fiber?.takeIf { it >= 1 }?.let { Tag("${it.roundToInt()} g fibres", Nutri.fiber()) }
                            }
                            Text("pour 100 g", fontSize = 11.5.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        }
                        androidx.compose.material3.FilledTonalButton(onClick = { vm.addShopping(f.name.substringBefore(',')); vm.say("Ajouté aux courses") }) {
                            Icon(Icons.Rounded.AddShoppingCart, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Courses")
                        }
                    }
                }
            }
            item {
                Head("Repères")
                NutriCard {
                    generalTips(profile.goal).forEach {
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = c.primary, modifier = Modifier.size(18.dp).padding(top = 2.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(it, fontSize = 14.sp)
                        }
                    }
                }
                Text("Ces conseils sont des repères généraux, pas un avis médical.", fontSize = 12.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(vertical = 16.dp))
            }
        }
    }
}

/** Un chiffre du jour dans une carte, avec sa barre. */
@Composable
private fun Stat(modifier: Modifier, value: String, label: String, color: Color, progress: Float) {
    NutriCard(modifier) {
        Text(value, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2)
        ColorBar(progress, color, Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun Head(t: String) = Text(t, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
    modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))

/** Écart à l'objectif d'un nutriment : nom, barre (100 % = objectif), pourcentage coloré. */
@Composable
private fun GapRow(label: String, gap: Double, color: Color) {
    val pct = (gap * 100).roundToInt()
    val state = when { abs(pct) <= 10 -> MaterialTheme.colorScheme.primary; abs(pct) <= 25 -> Nutri.carbs(); else -> MaterialTheme.colorScheme.error }
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row {
            Text(label, fontWeight = FontWeight.Medium, color = color, modifier = Modifier.weight(1f))
            Text(when { abs(pct) <= 10 -> "dans l'objectif"; pct < 0 -> "$pct %"; else -> "+$pct %" }, color = state, fontWeight = FontWeight.SemiBold)
        }
        ColorBar(((1 + gap) / 1.5).toFloat(), color, Modifier.padding(top = 4.dp))
    }
}

private fun weekTip(g: Advice.WeekGap, goal: Goal): Tip? = when {
    g.proteins < -0.15 -> Tip(Tip.Level.WARN, "Il te manque des protéines : œufs, poisson, viande blanche, légumineuses, skyr ou fromage blanc à chaque repas.")
    goal == Goal.LOSE && g.kcal > 0.05 -> Tip(Tip.Level.WARN, "Tu dépasses ton objectif calorique en moyenne : regarde les collations et les boissons sucrées.")
    goal == Goal.MUSCLE && g.kcal < -0.1 -> Tip(Tip.Level.WARN, "Tu manges moins que ton objectif : ajoute une collation (fruits secs, laitage, pain complet).")
    g.carbs < -0.25 -> Tip(Tip.Level.WARN, "Peu de glucides : féculents complets, fruits et légumineuses donnent de l'énergie.")
    g.fat > 0.25 -> Tip(Tip.Level.WARN, "Beaucoup de lipides : privilégie les cuissons douces et les huiles végétales en petite quantité.")
    else -> Tip(Tip.Level.GOOD, "Ta semaine est bien équilibrée par rapport à tes objectifs.")
}

private fun generalTips(goal: Goal): List<String> = when (goal) {
    Goal.LOSE -> listOf("Des légumes à chaque repas (la moitié de l'assiette) : volume et fibres pour peu de calories.",
        "Des protéines à chaque repas pour garder le muscle et tenir jusqu'au repas suivant.",
        "Limite les boissons sucrées, l'alcool et les produits ultra-transformés (NOVA 4).",
        "Vise environ 0,5 kg par semaine : plus vite, on perd aussi du muscle.")
    Goal.MUSCLE -> listOf("Des protéines réparties sur 3 à 4 repas (20 à 40 g à chaque fois).",
        "Un repas avec glucides et protéines dans les heures qui suivent l'entraînement.",
        "Des féculents complets et des bonnes graisses (huile d'olive, noix, avocat) pour l'énergie.",
        "Sans musculation régulière, les protéines en plus ne construisent pas de muscle.")
    Goal.MAINTAIN -> listOf("Cinq fruits et légumes par jour, des féculents complets, des légumineuses deux fois par semaine.",
        "Du poisson deux fois par semaine, dont un gras (sardine, maquereau, saumon).",
        "Fais-toi plaisir de temps en temps : c'est l'équilibre sur la semaine qui compte.")
}
