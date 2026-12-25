package app.nutrifood.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/* La barre d'onglets flottante (téléphone), la colonne de gauche (grand écran), et le verre dépoli qui va avec. */

/** Deux anneaux ouverts : l'icône du Journal, dessinée par nous. */
val RingsIcon: ImageVector by lazy {
    ImageVector.Builder("Anneaux", 24.dp, 24.dp, 24f, 24f).apply {
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) { moveTo(12f, 3f); arcTo(9f, 9f, 0f, true, false, 21f, 12f) }
        path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) { moveTo(12f, 7.5f); arcTo(4.5f, 4.5f, 0f, true, false, 16.5f, 12f) }
    }.build()
}

val Tab.icon: ImageVector get() = when (this) {
    Tab.JOURNAL -> RingsIcon; Tab.RECIPES -> Icons.AutoMirrored.Outlined.MenuBook; Tab.SHOPPING -> Icons.AutoMirrored.Rounded.FormatListBulleted
    Tab.MORE -> Icons.Outlined.AccountCircle; Tab.SCAN -> Icons.Rounded.QrCodeScanner
}

private val canBlur = android.os.Build.VERSION.SDK_INT >= 31

/** Ce qui se voit à travers le verre. */
fun Modifier.glassSource(layer: GraphicsLayer): Modifier = if (!canBlur) this else drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** Verre dépoli : le contenu derrière, flouté (Android 12 et plus), sous un voile de la couleur des cartes. */
@Composable
fun Modifier.glass(source: GraphicsLayer, shape: Shape): Modifier {
    val dark = isDark()
    val veil = if (dark) Color(0xFF28282B) else Color.White
    val blur = rememberGraphicsLayer()
    var at by remember { mutableStateOf(Offset.Zero) }
    return shadow(14.dp, shape, ambientColor = Color.Black.copy(.35f), spotColor = Color.Black.copy(.35f)).clip(shape)
        .onGloballyPositioned { at = it.positionInRoot() }
        .drawBehind {
            if (canBlur) {
                val r = 18.dp.toPx()
                blur.renderEffect = BlurEffect(r, r, TileMode.Clamp)
                blur.record { translate(-at.x, -at.y) { drawLayer(source) } }
                drawRect(if (dark) Color.Black else Color.White); drawLayer(blur)
            }
            drawRect(veil.copy(alpha = if (canBlur) .82f else .97f))
        }
        .border(.5.dp, if (dark) Color.White.copy(alpha = .14f) else Color.Black.copy(alpha = .06f), shape)
}

@Composable
private fun Count(n: Int, modifier: Modifier) {
    if (n <= 0) return
    Box(modifier.heightIn(min = 18.dp).widthIn(min = 18.dp).clip(CircleShape).background(Color(0xFFD70015)).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Text(if (n > 99) "99+" else "$n", color = Color.White, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun RowScope.TabItem(t: Tab, on: Boolean, count: Int, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val src = remember { MutableInteractionSource() }
    val alone = t == Tab.SCAN
    val bg by animateColorAsState(when { !on -> Color.Transparent; alone -> c.primary; else -> Color(0xFF767680).copy(alpha = if (isDark()) .30f else .13f) }, label = "onglet")
    val fg = when { !on -> c.onSurface; alone -> c.onPrimary; else -> c.primary }
    Box(Modifier.weight(1f).fillMaxHeight().press(src).clip(RoundedCornerShape(50)).background(bg)
        .selectable(on, src, null, role = Role.Tab, onClick = onClick)
        .semantics { if (count > 0) contentDescription = "$count à acheter" }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(t.icon, null, Modifier.size(24.dp), tint = fg)
            androidx.compose.foundation.text.BasicText(t.label, maxLines = 1, softWrap = false, style = androidx.compose.ui.text.TextStyle(color = fg, fontWeight = FontWeight.SemiBold),
                autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = 11.sp, stepSize = .5.sp), modifier = Modifier.height(15.dp))
        }
        Count(count, Modifier.align(Alignment.TopCenter).offset(x = 15.dp, y = 4.dp))
    }
}

/** Barre flottante : quatre onglets dans une capsule, le scanner à part. */
@Composable
fun FloatingTabs(vm: AppViewModel, source: GraphicsLayer, modifier: Modifier = Modifier) {
    val left = remember(vm.revision) { vm.shopping().count { !it.checked } }
    Row(modifier.fillMaxWidth().padding(horizontal = 12.dp).widthIn(max = 520.dp).height(62.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).fillMaxHeight().glass(source, RoundedCornerShape(50)).padding(4.dp)) {
            Tab.entries.filter { it != Tab.SCAN }.forEach { t -> TabItem(t, vm.tab == t, if (t == Tab.SHOPPING) left else 0) { vm.selectTab(t) } }
        }
        Row(Modifier.width(72.dp).fillMaxHeight().glass(source, RoundedCornerShape(50)).padding(4.dp)) { TabItem(Tab.SCAN, vm.tab == Tab.SCAN, 0) { vm.selectTab(Tab.SCAN) } }
    }
}

/** Grand écran (tablette, pliant ouvert) : les onglets dans une colonne à gauche. */
@Composable
fun SideTabs(vm: AppViewModel) {
    val c = MaterialTheme.colorScheme
    val left = remember(vm.revision) { vm.shopping().count { !it.checked } }
    Column(Modifier.fillMaxHeight().width(232.dp).background(c.surfaceContainerLow).statusBarsPadding().padding(horizontal = 12.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Nutrifood", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 12.dp, bottom = 12.dp))
        Tab.entries.forEach { t ->
            val on = vm.tab == t
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (on) c.surfaceContainerHigh else Color.Transparent)
                .selectable(on, role = Role.Tab) { vm.stack.clear(); vm.selectTab(t) }.heightIn(min = 46.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(t.icon, null, Modifier.size(23.dp), tint = c.primary); Spacer(Modifier.width(12.dp))
                Text(t.label, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.weight(1f))
                if (t == Tab.SHOPPING && left > 0) Text("$left", color = c.onSurfaceVariant)
            }
        }
    }
}

/** Message court : une capsule posée au-dessus de la barre. */
@Composable
fun Messages(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    SnackbarHost(state, modifier) { data ->
        val v = data.visuals
        Row(Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp).shadow(12.dp, RoundedCornerShape(26.dp)).clip(RoundedCornerShape(26.dp)).background(if (isDark()) c.surfaceContainerHighest else Color.White)
            .heightIn(min = 52.dp).padding(start = 20.dp, end = if (v.actionLabel != null) 8.dp else 20.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(v.message, color = c.onSurface, fontSize = 15.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f, fill = false))
            v.actionLabel?.let { a ->
                Spacer(Modifier.width(12.dp))
                Box(Modifier.clip(RoundedCornerShape(50)).clickable(role = Role.Button) { data.performAction() }.background(c.primary.copy(alpha = .12f)).heightIn(min = 40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                    Text(a, color = c.primary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp)
                }
            }
        }
    }
}
