package app.nutrifood.carnet

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import app.nutrifood.data.Report
import app.nutrifood.ui.NutriDark
import app.nutrifood.ui.NutriLight

/** Ce qui est propre à Nutrifood dans l'envoi à Carnet (le reste est commun aux trois applis). */
object AppInfo {
    const val NAME = "Nutrifood"
    const val TU = true
    const val WHERE = "Profil › Relevé pour un nutritionniste"

    /** Courbes envoyées avec le relevé : un point par jour noté (et par pesée). */
    fun series(r: Report): List<Carnet.Serie> {
        val days = r.days.filter { it.logged }
        fun s(id: String, nom: String, unite: String, dec: Int, goal: Double?, v: (app.nutrifood.data.Nutrients) -> Double?) =
            Carnet.Serie(id, nom, unite, dec, "barres", goal, days.mapNotNull { d -> v(d.total)?.let { d.day to it } }.toMap())
        return listOf(
            s("kcal", "Calories", "kcal", 0, r.goals.kcal.toDouble()) { it.kcal },
            s("proteines", "Protéines", "g", 0, r.goals.proteins.toDouble()) { it.proteins },
            s("glucides", "Glucides", "g", 0, r.goals.carbs.toDouble()) { it.carbs },
            s("lipides", "Lipides", "g", 0, r.goals.fat.toDouble()) { it.fat },
            s("fibres", "Fibres", "g", 0, null) { it.fiber },
            s("sel", "Sel", "g", 1, null) { it.salt },
            Carnet.Serie("eau", "Eau", "L", 1, "barres", app.nutrifood.data.Water.GOAL * app.nutrifood.data.Water.GLASS_ML / 1000.0,
                r.water.filterValues { it > 0 }.mapValues { it.value * app.nutrifood.data.Water.GLASS_ML / 1000.0 }),
            Carnet.Serie("poids", "Poids", "kg", 1, "courbe", null, r.weights.toMap()),
        )
    }
}

@Composable
fun CarnetTheme(content: @Composable () -> Unit) {
    val application = androidx.compose.ui.platform.LocalContext.current.applicationContext as app.nutrifood.NutrifoodApp
    val dark = when (application.prefs.getString("theme", "auto")) { "light" -> false; "dark" -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (dark) NutriDark else NutriLight, typography = app.nutrifood.ui.NutriType, content = content)
}
