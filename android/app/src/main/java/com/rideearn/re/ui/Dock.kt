package com.rideearn.re.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.R as L
import kotlin.math.abs

/** Floating dock. [position] is the live pager position, so it follows the finger instead of replaying an animation. */
@Composable
fun Dock(position: () -> Float, current: Int, onSelect: (Int) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val c = C
    fun near(page: Int) = (1f - abs(position() - page)).coerceIn(0f, 1f)
    Row(modifier.navigationBarsPadding().padding(bottom = 14.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        DockCircle(L.drawable.lucide_ic_chart_no_axes_column, "Analytics", current == 0, { near(0) }) { onSelect(0) }
        Row(Modifier.shadow(6.dp, CircleShape).background(c.bar, CircleShape).height(46.dp).padding(4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Row(
                Modifier.semantics { selected = current == 1 }.tap(CircleShape) { onSelect(1) }.fillMaxHeight()
                    .drawBehind { drawRoundRect(c.barInner, cornerRadius = CornerRadius(size.height / 2), alpha = near(1)) }
                    .padding(horizontal = 18.dp),
                Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
            ) {
                Glyph(L.drawable.lucide_ic_motorbike, null, Modifier.graphicsLayer { translationX = (1f - near(1)) * -3.dp.toPx() }, tint = Color.White)
                Text("Home", color = Color.White, style = T.strong)
            }
            Box(Modifier.tap(CircleShape, c.barInner, onClick = onAdd).size(38.dp), Alignment.Center) {
                Glyph(L.drawable.lucide_ic_plus, "Log a shift", Modifier.graphicsLayer { rotationZ = (position() - 1f) * 90f }, tint = Color.White)
            }
        }
        DockCircle(L.drawable.lucide_ic_sliders_horizontal, "Goal and settings", current == 2, { near(2) }) { onSelect(2) }
    }
}

@Composable
private fun DockCircle(icon: Int, label: String, isCurrent: Boolean, near: () -> Float, onClick: () -> Unit) {
    val c = C
    Box(
        Modifier.semantics { selected = isCurrent }.shadow(3.dp, CircleShape).tap(CircleShape, onClick = onClick).size(48.dp)
            .drawBehind { drawCircle(lerp(c.card, c.ink, near())) },
        Alignment.Center,
    ) { Icon(painterResource(icon), { lerp(c.ink, c.onInk, near()) }, label, Modifier.size(18.dp)) }
}
