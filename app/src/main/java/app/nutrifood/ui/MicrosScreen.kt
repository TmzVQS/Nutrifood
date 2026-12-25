package app.nutrifood.ui

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.nutrifood.data.CiqualFood
import app.nutrifood.data.Micro
import app.nutrifood.data.Micros
import app.nutrifood.data.Recipe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Vitamines et minéraux : moyenne des derniers jours par rapport aux repères de l'ANSES, puis, pour ce qui manque,
 * des aliments et des recettes qui en apportent (dans mon régime, sans mes allergènes). Calculé à l'ouverture seulement.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MicrosScreen(vm: AppViewModel) {
    val profile by vm.app.profile.profile.collectAsStateWithLifecycle()
    val all by vm.recipes.all.collectAsStateWithLifecycle()
    var days by remember { mutableIntStateOf(14) }
    val ref = remember(profile) { Micros.reference(profile) }
    val intake by produceState<Result<Micros.Intake?>?>(null, days, vm.revision) { value = null; value = runCatching { vm.microIntake(days) } }
    var open by remember { mutableStateOf<Micro?>(null) }
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Vitamines et minéraux") }, navigationIcon = { IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") } })
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Segmented(listOf(7 to "7 jours", 14 to "14 jours", 30 to "30 jours"), days) { days = it }
            }
            val i = intake
            when {
                i == null -> item { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Text("  Calcul…") } }
                i.getOrNull() == null -> item {
                    NutriCard { Text("Pas encore assez de repas notés : il faut des journées bien remplies (au moins 600 kcal notées, et des aliments dont on connaît la composition).", color = c.onSurfaceVariant) }
                }
                else -> {
                    val got = i.getOrNull()!!
                    val gaps = Micros.gaps(got, ref)
                    item {
                        Text("Moyenne par jour sur ${got.days} jour${if (got.days > 1) "s" else ""} assez notés, par rapport aux repères de l'ANSES pour ton profil. Touche une ligne pour voir quoi manger.",
                            fontSize = 13.sp, lineHeight = 17.sp, color = c.onSurfaceVariant)
                    }
                    items(gaps, key = { it.first.name }) { (m, share) ->
                        val col = when { share >= 0.9 -> c.primary; share >= 0.7 -> Nutri.carbs(); else -> c.error }
                        NutriCard(padding = 12.dp, onClick = { open = if (open == m) null else m }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Row {
                                        Text(m.label, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                        Text("${(share * 100).roundToInt()} %", color = col, fontWeight = FontWeight.SemiBold)
                                    }
                                    Text("${Micros.format(m, got.perDay[m] ?: 0.0)} sur ${Micros.format(m, ref.getValue(m))} par jour", fontSize = 12.5.sp, lineHeight = 16.sp, color = c.onSurfaceVariant)
                                    ColorBar(share.toFloat(), col, Modifier.padding(top = 6.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = c.onSurfaceVariant)
                            }
                            if (open == m) MicroSources(vm, m, profile, all.orEmpty())
                        }
                    }
                    item {
                        Text("Estimation d'après la table Ciqual (ANSES) : seuls les aliments dont la composition est connue comptent, et chaque jour est complété dans la même proportion. " +
                            "Les compléments et le soleil (vitamine D) ne sont pas comptés. Ce sont des repères, pas un avis médical.",
                            fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                    }
                }
            }
        }
    }
}

/** Aliments et recettes qui apportent [m] (calculés quand on ouvre la ligne). */
@Composable
private fun MicroSources(vm: AppViewModel, m: Micro, profile: app.nutrifood.data.Profile, all: List<Recipe>) {
    val c = MaterialTheme.colorScheme
    val data by produceState<Pair<List<Pair<CiqualFood, Double>>, List<Pair<Recipe, Double>>>?>(null, m, profile, all) {
        value = withContext(Dispatchers.Default) {
            val facts = runCatching { vm.app.facts.ensure() }.getOrNull().orEmpty()
            Micros.richFoods(vm.app.foods.all, m, profile) to Micros.richRecipes(all, facts, vm.app.facts.micros(), m, profile)
        }
    }
    Column(Modifier.padding(top = 10.dp)) {
        Micros.note(m, profile)?.let { Text(it, fontSize = 13.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 6.dp)) }
        val d = data
        if (d == null) { CircularProgressIndicator(Modifier.size(18.dp)); return@Column }
        if (d.first.isNotEmpty()) {
            Text("Aliments qui en apportent (par portion)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
            d.first.forEach { (f, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, lineHeight = 19.sp)
                        Text("${Micros.format(m, v)} pour ${Micros.portion(f).roundToInt()} g", fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant)
                    }
                    IconButton(onClick = { vm.addShopping(f.name.substringBefore(',')); vm.say("Ajouté aux courses") }) {
                        Icon(Icons.Rounded.AddShoppingCart, "Ajouter aux courses", tint = c.primary)
                    }
                }
            }
        }
        if (d.second.isNotEmpty()) {
            Text("Recettes qui en apportent (par part)", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 8.dp))
            d.second.forEach { (r, v) ->
                LinkCard(onClick = { vm.push(Screen.RecipeView(r.id)) }, icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight) {
                    RecipeThumb(r, 40); Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, lineHeight = 19.sp)
                        Text(Micros.format(m, v), fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
