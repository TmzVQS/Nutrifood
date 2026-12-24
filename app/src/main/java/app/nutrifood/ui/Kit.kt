package app.nutrifood.ui

import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.foundation.layout.PaddingValues
import android.net.Uri
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Les couleurs et les petites briques visuelles de NutriFood : une palette à elle (vert frais, carotte,
 * framboise, fond crème) au lieu des couleurs du fond d'écran, des cartes arrondies, des pastilles
 * d'icônes colorées, un anneau de calories et des vrais boutons.
 */

val NutriLight: ColorScheme = lightColorScheme(
    primary = Color(0xFF2B9A57), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEFD8), onPrimaryContainer = Color(0xFF0B3D20),
    secondary = Color(0xFFE2702A), onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3CF), onSecondaryContainer = Color(0xFF4A2200),
    tertiary = Color(0xFFD23F66), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDCE4), onTertiaryContainer = Color(0xFF4E0C20),
    background = Color(0xFFFBF8F2), onBackground = Color(0xFF1E1C18),
    surface = Color(0xFFFBF8F2), onSurface = Color(0xFF1E1C18),
    surfaceVariant = Color(0xFFEDE7DC), onSurfaceVariant = Color(0xFF5E5A52),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF7F3EC),
    surfaceContainer = Color(0xFFF2EDE4), surfaceContainerHigh = Color(0xFFECE6DB),
    surfaceContainerHighest = Color(0xFFE6E0D4),
    outline = Color(0xFF8C867B), outlineVariant = Color(0xFFE3DDD1),
    error = Color(0xFFC62E2E), errorContainer = Color(0xFFFFDAD6),
)

// Sombre : gris-vert doux plutôt que noir, les cartes se détachent du fond (mêmes couleurs que le site)
val NutriDark: ColorScheme = darkColorScheme(
    primary = Color(0xFF72D196), onPrimary = Color(0xFF003A1C),
    primaryContainer = Color(0xFF2A5A3E), onPrimaryContainer = Color(0xFFD2F2DD),
    secondary = Color(0xFFFFB27A), onSecondary = Color(0xFF4A2200),
    secondaryContainer = Color(0xFF5E3A22), onSecondaryContainer = Color(0xFFFFE3CF),
    tertiary = Color(0xFFFF94AE), onTertiary = Color(0xFF4E0C20),
    tertiaryContainer = Color(0xFF5E2A3A), onTertiaryContainer = Color(0xFFFFDCE4),
    background = Color(0xFF1B2320), onBackground = Color(0xFFE7EDE9),
    surface = Color(0xFF1B2320), onSurface = Color(0xFFE7EDE9),
    surfaceVariant = Color(0xFF3A4741), onSurfaceVariant = Color(0xFFB4C2BA),
    surfaceContainerLowest = Color(0xFF222C28), surfaceContainerLow = Color(0xFF25302B),
    surfaceContainer = Color(0xFF29352F), surfaceContainerHigh = Color(0xFF303D37),
    surfaceContainerHighest = Color(0xFF3A4842),
    outline = Color(0xFF8E9B94), outlineVariant = Color(0xFF3A4741),
    error = Color(0xFFFF9F94), errorContainer = Color(0xFF6E1E1A),
)

/** Couleurs fixes des nutriments (les mêmes partout : journal, statistiques, conseils). */
object Nutri {
    @Composable fun proteins() = if (isSystemInDarkTheme()) Color(0xFF86AEF2) else Color(0xFF3D72D6)
    @Composable fun carbs() = if (isSystemInDarkTheme()) Color(0xFFFFB27A) else Color(0xFFE2702A)
    @Composable fun fat() = if (isSystemInDarkTheme()) Color(0xFFF0CB5E) else Color(0xFFD49B00)
    @Composable fun fiber() = if (isSystemInDarkTheme()) Color(0xFF72D196) else Color(0xFF2B9A57)
    @Composable fun berry() = MaterialTheme.colorScheme.tertiary
    @Composable fun violet() = if (isSystemInDarkTheme()) Color(0xFFBBA6F5) else Color(0xFF7457D6)
    @Composable fun teal() = if (isSystemInDarkTheme()) Color(0xFF74D3CF) else Color(0xFF14918D)
}

/** Grand titre d'un onglet, avec ses boutons à droite. */
@Composable
fun ScreenTitle(text: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 16.dp, end = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 30.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        actions()
    }
}

/** Petit titre de section. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp))

/** Carte blanche arrondie (fond crème autour) ; cliquable si [onClick]. */
@Composable
fun NutriCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainerLowest, onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(color)
        .then(if (color == MaterialTheme.colorScheme.surfaceContainerLowest) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(padding), content = content)
}

/** Pastille ronde colorée avec une icône. */
@Composable
fun IconBadge(icon: ImageVector, tint: Color, size: Dp = 42.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

/** Pastille ronde avec un émoji (repas). */
@Composable
fun EmojiBadge(emoji: String, tint: Color, size: Dp = 42.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = (size.value * 0.45f).sp)
    }
}

/** Ligne de menu : pastille, titre, sous-titre, flèche. */
@Composable
fun MenuRow(icon: ImageVector, tint: Color, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        IconBadge(icon, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            if (subtitle != null) Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Anneau de progression (calories du jour), avec un contenu au centre. */
@Composable
fun Ring(progress: Float, color: Color, size: Dp = 128.dp, stroke: Dp = 12.dp, track: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    content: @Composable () -> Unit) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val box = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(track, -90f, 360f, false, tl, box, style = Stroke(s, cap = StrokeCap.Round))
            if (progress > 0f) drawArc(color, -90f, 360f * progress.coerceIn(0f, 1f), false, tl, box, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Barre de progression arrondie et colorée. */
@Composable
fun ColorBar(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(color.copy(alpha = 0.18f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(height).clip(RoundedCornerShape(height)).background(color))
    }
}

/** Bouton qui arrête ou efface quelque chose : bien visible, en rouge, pas une simple ligne de texte. */
@Composable
fun DangerButton(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    OutlinedButton(onClick, modifier, border = BorderStroke(1.dp, c.error.copy(alpha = 0.6f)), shape = RoundedCornerShape(14.dp),
        colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = c.error)) {
        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(text)
    }
}

/**
 * Bouton secondaire : fond teinté et contour, pour qu'on voie qu'on peut appuyer (jamais un simple texte coloré).
 * Remplace le TextButton de Material partout dans l'appli.
 */
@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) {
    val p = MaterialTheme.colorScheme.primary
    val a = if (enabled) 1f else 0.4f
    OutlinedButton(onClick, modifier, enabled, border = BorderStroke(1.dp, p.copy(alpha = 0.4f * a)), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = p.copy(alpha = 0.09f), contentColor = p, disabledContainerColor = p.copy(alpha = 0.04f)), content = content)
}

/** Lien vers un autre site, présenté comme un bouton (l'icône montre qu'il s'ouvre à part). */
@Composable
fun LinkButton(text: String, url: String, modifier: Modifier = Modifier, icon: ImageVector = Icons.AutoMirrored.Rounded.OpenInNew) {
    val context = LocalContext.current
    TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }, modifier = modifier) {
        Icon(icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(text)
    }
}

/** Ligne qu'on peut toucher, dans un cadre avec une icône : source, produit, article à chercher… */
@Composable
fun LinkCard(onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector = Icons.AutoMirrored.Rounded.OpenInNew, content: @Composable RowScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp).clip(shape).background(c.surfaceContainerLowest).border(1.dp, c.outlineVariant, shape)
        .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        content()
        Spacer(Modifier.width(10.dp)); Icon(icon, null, Modifier.size(18.dp), tint = c.primary)
    }
}

/** Petite étiquette colorée (« 450 kcal », « Végétarien »…). */
@Composable
fun Tag(text: String, color: Color) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp))
}

/**
 * Sélecteur à plusieurs choix (« Par nom | Avec mes ingrédients », périodes…) : des parts égales, une seule
 * ligne, et un texte qui rapetisse plutôt que de passer à la ligne (gros texte, écran étroit, pliant fermé).
 */
@Composable
fun <T> Segmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min).clip(RoundedCornerShape(50))
        .background(c.surfaceContainerHigh).padding(3.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50))
                .background(if (on) c.surfaceContainerLowest else Color.Transparent)
                .then(if (on) Modifier.border(1.dp, c.outlineVariant, RoundedCornerShape(50)) else Modifier)
                .clickable { onSelect(value) }.padding(horizontal = 8.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.text.BasicText(label, maxLines = 1, softWrap = false,
                    style = androidx.compose.ui.text.TextStyle(color = if (on) c.primary else c.onSurfaceVariant,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, fontSize = 14.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 14.sp, stepSize = 0.5.sp))
            }
        }
    }
}

/** Texte de bouton sur une seule ligne : rapetisse au lieu de passer à la ligne (gros texte, écran étroit). */
@Composable
fun OneLine(text: String, base: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.labelLarge) = androidx.compose.foundation.text.BasicText(text, maxLines = 1, softWrap = false,
    style = base.copy(color = androidx.compose.material3.LocalContentColor.current),
    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = base.fontSize, stepSize = 0.5.sp))

/** Espace vertical régulier entre cartes. */
val CardGap = Arrangement.spacedBy(12.dp)
