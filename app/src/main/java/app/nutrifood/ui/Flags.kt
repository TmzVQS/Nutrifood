package app.nutrifood.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp

/** Drapeaux dessinés (assets/drapeaux.txt) : les mêmes que sur le site, sans dépendre des émojis du téléphone. */
object Flags {
    private var lines: Map<String, String>? = null
    private val drawn = HashMap<String, List<Pair<Color, Path>>>()

    @Synchronized
    fun of(context: Context, iso: String): List<Pair<Color, Path>> = drawn.getOrPut(iso) {
        val all = lines ?: context.assets.open("drapeaux.txt").bufferedReader().useLines { l -> l.associate { it.substringBefore('\t') to it.substringAfter('\t') } }.also { lines = it }
        all[iso]?.split('\t')?.map { s ->
            val rgb = s.substringBefore(' ').removePrefix("*")
            val path = PathParser().parsePathString(s.substringAfter(' ')).toPath()
            if (s.startsWith('*')) path.fillType = PathFillType.EvenOdd
            Color(0xFF000000 or rgb.toLong(16)) to path
        }.orEmpty()
    }
}

/** Un drapeau de [width] de large ; [edge] : liseré qui le détache du fond. Décoratif : le nom du pays est toujours écrit à côté. */
@Composable
fun Flag(iso: String, width: Dp, modifier: Modifier = Modifier, edge: Color) {
    val context = LocalContext.current
    val shapes = remember(iso) { Flags.of(context, iso) }
    Canvas(modifier.width(width).aspectRatio(36f / 26f)) {
        // Dessins sur une grille de 36, le drapeau occupe les lignes 5 à 31
        val k = size.width / 36f
        withTransform({ scale(k, k, Offset.Zero); translate(0f, -5f) }) { shapes.forEach { (c, p) -> drawPath(p, c) } }
        // Le drapeau du Népal n'est pas un rectangle
        if (iso != "NP") drawRoundRect(edge, cornerRadius = CornerRadius(4f * k), style = Stroke(1.2f * k))
    }
}
