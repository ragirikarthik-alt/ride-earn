package com.rideearn.re.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.circle
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath
import kotlinx.coroutines.delay
import kotlin.math.abs

val CardShape = RoundedCornerShape(26.dp)
val FieldShape = RoundedCornerShape(12.dp)

/** Surface that dips under the finger. The scale lives in a graphics layer, so pressing never re-lays out anything. */
@Composable
fun Modifier.tap(shape: Shape, color: Color = Color.Transparent, border: Color? = null, enabled: Boolean = true, label: String? = null, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed) 0.94f else 1f, M.spring(900f), label = "press")
    val haptic = LocalHapticFeedback.current; val haptics = LocalHaptics.current
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
        .clip(shape).background(color)
        .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)
        .clickable(source, null, enabled, label, Role.Button) {
            if (haptics) haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            onClick()
        }
}

@Composable
fun Card(modifier: Modifier = Modifier, color: Color = C.card, outlined: Boolean = true, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.clip(CardShape).background(color).then(if (outlined) Modifier.border(1.dp, C.line, CardShape) else Modifier).padding(16.dp),
    content = content,
)

@Composable
fun Glyph(@DrawableRes icon: Int, label: String?, modifier: Modifier = Modifier, size: Dp = 18.dp, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), label, modifier.size(size), tint)

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = C.sub) = Text(text, modifier, color, style = T.label)

/** Odometer text: each character rolls on its own, lined up from the right so digits keep their place. */
@Composable
fun Rolling(value: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val m = M
    Row(modifier.clipToBounds().clearAndSetSemantics { text = AnnotatedString(value) }) {
        value.forEachIndexed { i, c ->
            key(value.length - i) {
                AnimatedContent(c, transitionSpec = {
                    val up = targetState > initialState
                    (slideInVertically(m.spring()) { if (up) it else -it } + fadeIn(m.flat())) togetherWith
                        (slideOutVertically(m.spring()) { if (up) -it else it } + fadeOut(m.flat(900f))) using SizeTransform(clip = false) { _, _ -> m.flat(900f) }
                }, label = "digit") { Text(it.toString(), color = color, style = style, maxLines = 1, softWrap = false) }
            }
        }
    }
}

/** Equal choices with one highlight that slides, tracked in the draw phase only. */
@Composable
fun Segments(options: List<String>, selected: Int, height: Dp, round: Boolean, modifier: Modifier = Modifier, track: Color = C.field, style: TextStyle = T.label, onSelect: (Int) -> Unit) {
    val at = animateFloatAsState(selected.toFloat(), M.spring(420f), label = "segment")
    val c = C
    val shape = if (round) CircleShape else RoundedCornerShape(10.dp)
    val haptic = LocalHapticFeedback.current; val haptics = LocalHaptics.current
    Row(
        modifier.fillMaxWidth().height(height).clip(shape).background(track).border(1.dp, c.line, shape).padding(4.dp).drawBehind {
            val w = size.width / options.size
            val r = if (round) size.height / 2 else 7.dp.toPx()
            drawRoundRect(c.ink, Offset(at.value * w, 0f), Size(w, size.height), CornerRadius(r))
        },
    ) {
        options.forEachIndexed { i, label ->
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(shape).selectable(i == selected, role = Role.Tab) {
                    if (haptics && i != selected) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelect(i)
                },
                Alignment.Center,
            ) { BasicText(label, style = style, maxLines = 1, color = { lerp(c.sub, c.onInk, (1f - abs(at.value - i)).coerceIn(0f, 1f)) }) }
        }
    }
}

@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val at = animateFloatAsState(if (on) 1f else 0f, M.spring(500f), label = "check")
    val c = C
    Box(Modifier.offset(x = 12.dp).tap(CircleShape, label = label) { onChange(!on) }.size(44.dp).semantics { contentDescription = "$label, ${if (on) "on" else "off"}" }, Alignment.Center) {
        Canvas(Modifier.size(20.dp)) {
            val p = at.value.coerceIn(0f, 1f); val r = CornerRadius(6.dp.toPx())
            drawRoundRect(lerp(c.field, c.ink, p), cornerRadius = r)
            if (p < 1f) drawRoundRect(c.sub.copy(alpha = 1f - p), cornerRadius = r, style = Stroke(1.5.dp.toPx()))
            // The tick draws itself: short leg first, then the long one.
            val a = Offset(size.width * .27f, size.height * .52f); val b = Offset(size.width * .43f, size.height * .68f); val d = Offset(size.width * .74f, size.height * .34f)
            val one = (p / .4f).coerceIn(0f, 1f); val two = ((p - .4f) / .6f).coerceIn(0f, 1f); val w = 2.2.dp.toPx()
            if (one > 0f) drawLine(c.onInk, a, a + (b - a) * one, w, StrokeCap.Round)
            if (two > 0f) drawLine(c.onInk, b, b + (d - b) * two, w, StrokeCap.Round)
        }
    }
}

/** Plain field on a grey tile. [prefix] is the rupee sign for money. */
@Composable
fun Field(
    value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, height: Dp = 46.dp, style: TextStyle = T.monoMid,
    prefix: String? = null, number: Boolean = false, singleLine: Boolean = true, ime: ImeAction = ImeAction.Done, onIme: (() -> Unit)? = null, onFocus: (Boolean) -> Unit = {},
) {
    val c = C
    var focused by remember { mutableStateOf(false) }
    val glow = animateFloatAsState(if (focused) 1f else 0f, M.flat(500f), label = "focus")
    val focus = LocalFocusManager.current
    BasicTextField(
        value, { if (!number) onChange(it) else if (it.length <= 8 && it.all { ch -> ch in '0'..'9' }) onChange(it) },
        modifier.semantics { contentDescription = label }.onFocusChanged { focused = it.isFocused; onFocus(it.isFocused) },
        textStyle = style.copy(color = c.ink), singleLine = singleLine, cursorBrush = SolidColor(c.ink),
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text, imeAction = if (singleLine) ime else ImeAction.Default),
        keyboardActions = KeyboardActions(onDone = { onIme?.invoke(); focus.clearFocus() }, onNext = { onIme?.invoke() }),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().then(if (singleLine) Modifier.height(height) else Modifier).clip(FieldShape).background(c.field).drawBehind {
                    drawRoundRect(lerp(c.line, c.ink, glow.value), cornerRadius = CornerRadius(12.dp.toPx()), style = Stroke((1f + glow.value).dp.toPx() * 2))
                }.padding(horizontal = 12.dp, vertical = if (singleLine) 0.dp else 12.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                if (prefix != null) Text(prefix, color = c.sub, style = style)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty() && number) Text("0", color = c.sub.copy(alpha = .5f), style = style)
                    inner()
                }
            }
        },
    )
}

/** Field that saves itself shortly after typing stops, and at once when it loses focus. */
@Composable
fun AutoField(saved: String, label: String, modifier: Modifier = Modifier, height: Dp = 48.dp, style: TextStyle = T.monoMid, prefix: String? = null, number: Boolean = false, singleLine: Boolean = true, valid: (String) -> Boolean = { true }, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(saved) }
    var focused by remember { mutableStateOf(false) }
    val save by rememberUpdatedState { if (text != saved && valid(text)) onSave(text) }
    // A value changed elsewhere (a restore, say) always wins over what this field was showing.
    LaunchedEffect(saved) { if (!focused) text = saved }
    LaunchedEffect(text) { if (focused) { delay(500); save() } }
    Field(text, { text = it }, label, modifier, height, style, prefix, number, singleLine, onFocus = { now -> if (focused && !now) { if (valid(text)) save() else text = saved }; focused = now })
}

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, filled: Boolean = true, @DrawableRes icon: Int? = null, enabled: Boolean = true, height: Dp = 44.dp, onClick: () -> Unit) {
    val c = C
    val fg = if (filled) c.onInk else c.ink
    Row(
        modifier.graphicsLayer { alpha = if (enabled) 1f else .4f }
            .tap(CircleShape, if (filled) c.ink else c.field, if (filled) null else c.line, enabled, onClick = onClick).height(height).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Glyph(icon, null, size = 16.dp, tint = fg)
        Text(text, color = fg, style = T.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---- Jetpack graphics-shapes: a disc that morphs into a scalloped sun ----

internal val Disc = RoundedPolygon.circle(numVertices = 9)
internal val Sun = RoundedPolygon.star(9, innerRadius = .72f, rounding = CornerRounding(.22f), innerRounding = CornerRounding(.22f))
private val Spark = RoundedPolygon.star(4, innerRadius = .38f, rounding = CornerRounding(.12f), innerRounding = CornerRounding(.1f))

/** Holds one reusable path, so drawing a morph frame allocates nothing on the way. */
class MorphShape(from: RoundedPolygon, to: RoundedPolygon) {
    private val morph = Morph(from, to)
    private val raw = android.graphics.Path()
    private val path: Path = raw.asComposePath()
    fun draw(scope: DrawScope, at: Offset, radius: Float, progress: Float, turn: Float, color: Color) = with(scope) {
        raw.rewind(); morph.toPath(progress, raw)
        withTransform({ translate(at.x, at.y); rotate(turn, Offset.Zero); scale(radius, radius, Offset.Zero) }) { drawPath(path, color) }
    }
    companion object { fun sun() = MorphShape(Disc, Sun); fun spark() = MorphShape(Spark, Disc) }
}
