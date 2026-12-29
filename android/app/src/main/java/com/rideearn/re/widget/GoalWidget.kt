package com.rideearn.re.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.graphics.shapes.toPath
import com.composables.icons.lucide.R as L
import com.rideearn.re.App
import com.rideearn.re.MainActivity
import com.rideearn.re.data.ThemeMode
import com.rideearn.re.logic.Stats
import com.rideearn.re.logic.grouped
import com.rideearn.re.logic.rupees
import com.rideearn.re.ui.Sun
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val Slim = DpSize(220.dp, 56.dp)
private val Square = DpSize(130.dp, 130.dp)
private val Wide = DpSize(250.dp, 110.dp)
private val Big = DpSize(310.dp, 150.dp)

/** Colours resolve on the launcher's side, so "System" follows the phone without waking the app. */
private class Tones(private val mode: ThemeMode, val accent: Color) {
    private fun pick(day: Long, night: Long): ColorProvider {
        val d = Color(day); val n = Color(night)
        return when (mode) { ThemeMode.System -> ColorProvider(d, n); ThemeMode.Light -> ColorProvider(d, d); ThemeMode.Dark -> ColorProvider(n, n) }
    }
    val card = pick(0xFFFFFFFF, 0xFF141414)
    val ink = pick(0xFF111111, 0xFFF4F4F4)
    val sub = pick(0xFF626262, 0xFFA6A6A6)
    val dots = pick(0xFFD2D2D2, 0xFF3F3F3F)
    val field = pick(0xFFEFEFEF, 0xFF262626)
    val fill = ColorProvider(accent, accent)
    val black = Color(0xFF111111).let { ColorProvider(it, it) }
}

private fun style(color: ColorProvider, size: Int, weight: FontWeight = FontWeight.Medium) = TextStyle(color = color, fontSize = size.sp, fontWeight = weight)

class GoalWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(Slim, Square, Wide, Big))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as App).repo
        val first = repo.statsNow()
        provideContent {
            val st by repo.stats().collectAsState(first)
            Body(st)
        }
    }
}

@Composable
private fun Body(st: Stats) {
    val t = Tones(st.settings.theme, Color(st.settings.accent.argb))
    val context = LocalContext.current
    val frame = GlanceModifier.fillMaxSize().background(t.card).cornerRadius(26.dp).clickable(actionStartActivity(MainActivity.intent(context, false)))
    val days = st.daysToGo?.let { grouped(it) } ?: "—"
    when (LocalSize.current) {
        Big -> Row(frame.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Gauge(st, t, 156.dp, days, 32)
                Spacer(GlanceModifier.height(12.dp))
                Text("${st.settings.bikeShort} · ${st.percent}%", style = style(t.sub, 13), maxLines = 1)
            }
            Spacer(GlanceModifier.width(16.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text(rupees(st.saved), style = style(t.ink, 24, FontWeight.Bold), maxLines = 1)
                Text("${rupees(st.left)} to go", style = style(t.sub, 13), maxLines = 1)
                Spacer(GlanceModifier.height(10.dp))
                Today(st, t)
                Spacer(GlanceModifier.height(12.dp))
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LogPill(t, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(6.dp))
                    Streak(st, t)
                }
            }
        }
        Wide -> Row(frame.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Gauge(st, t, 128.dp, days, 26)
            Spacer(GlanceModifier.width(14.dp))
            Column(GlanceModifier.defaultWeight()) {
                Text("${st.settings.bikeShort} · ${st.percent}%", style = style(t.sub, 12), maxLines = 1)
                Text(rupees(st.saved), style = style(t.ink, 21, FontWeight.Bold), maxLines = 1)
                Text("${rupees(st.left)} to go", style = style(t.sub, 12), maxLines = 1)
                Spacer(GlanceModifier.height(8.dp))
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LogPill(t, GlanceModifier.defaultWeight())
                    Spacer(GlanceModifier.width(6.dp))
                    Streak(st, t)
                }
            }
        }
        Square -> Column(frame.padding(12.dp), Alignment.CenterVertically, Alignment.CenterHorizontally) {
            Gauge(st, t, 112.dp, days, 22)
            Spacer(GlanceModifier.height(8.dp))
            LogPill(t, GlanceModifier.fillMaxWidth())
        }
        else -> Row(frame.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Text(rupees(st.saved), style = style(t.ink, 18, FontWeight.Bold), maxLines = 1)
                Text("${st.percent}% · $days days to go", style = style(t.sub, 12), maxLines = 1)
            }
            Streak(st, t)
            Spacer(GlanceModifier.width(6.dp))
            LogPill(t, GlanceModifier.width(76.dp))
        }
    }
}

/** Tonight's shift against the daily target. */
@Composable
private fun Today(st: Stats, t: Tones) {
    val shift = st.byDay[st.today]
    val target = st.settings.dailyTarget.coerceAtLeast(1)
    val net = shift?.net ?: 0
    Column(GlanceModifier.fillMaxWidth()) {
        Text(
            when { shift?.rest == true -> "Rest day"; shift == null -> "Not logged yet"; else -> "Today ${rupees(net)}" },
            style = style(t.ink, 12), maxLines = 1,
        )
        Spacer(GlanceModifier.height(4.dp))
        LinearProgressIndicator((net.toFloat() / target).coerceIn(0f, 1f), GlanceModifier.fillMaxWidth().height(6.dp), t.fill, t.field)
    }
}

@Composable
private fun LogPill(t: Tones, modifier: GlanceModifier) {
    val context = LocalContext.current
    Row(
        modifier.height(38.dp).background(t.fill).cornerRadius(19.dp).semantics { contentDescription = "Log a shift" }.clickable(actionStartActivity(MainActivity.intent(context, true))),
        Alignment.CenterHorizontally, Alignment.CenterVertically,
    ) {
        Image(ImageProvider(L.drawable.lucide_ic_plus), null, GlanceModifier.size(15.dp), colorFilter = ColorFilter.tint(t.black))
        Spacer(GlanceModifier.width(4.dp))
        Text("Log", style = style(t.black, 14, FontWeight.Bold), maxLines = 1)
    }
}

@Composable
private fun Streak(st: Stats, t: Tones) = Row(
    GlanceModifier.height(38.dp).background(t.field).cornerRadius(19.dp).padding(horizontal = 10.dp).semantics { contentDescription = "${st.streak} day streak" },
    Alignment.CenterHorizontally, Alignment.CenterVertically,
) {
    Image(ImageProvider(L.drawable.lucide_ic_flame), null, GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(t.ink))
    Spacer(GlanceModifier.width(3.dp))
    Text("${st.streak}", style = style(t.ink, 13, FontWeight.Bold), maxLines = 1)
}

/** The app's gauge. Track and progress are white masks tinted by the launcher, so they follow the theme too. */
@Composable
private fun Gauge(st: Stats, t: Tones, width: Dp, days: String, size: Int) {
    val px = LocalContext.current.resources.displayMetrics.density
    val height = width * .56f
    val box = GlanceModifier.width(width).height(height)
    Box(box.semantics { contentDescription = "${st.percent}% saved, $days days to go" }, Alignment.BottomCenter) {
        Image(ImageProvider(layer(width, height, px) { r, mid -> track(st.progress, r, mid, px) }), null, box, colorFilter = ColorFilter.tint(t.dots))
        Image(ImageProvider(layer(width, height, px) { r, mid -> solid(st.progress, r, mid, px) }), null, box, colorFilter = ColorFilter.tint(t.ink))
        Image(ImageProvider(layer(width, height, px) { r, mid -> thumb(st.progress, r, mid, px, t.accent) }), null, box)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(days, style = style(t.ink, size, FontWeight.Bold), maxLines = 1)
            Text("days to go", style = style(t.sub, 11), maxLines = 1)
        }
    }
}

private fun layer(w: Dp, h: Dp, px: Float, draw: Canvas.(Float, Pair<Float, Float>) -> Unit): Bitmap {
    val bitmap = Bitmap.createBitmap((w.value * px).toInt(), (h.value * px).toInt(), Bitmap.Config.ARGB_8888)
    Canvas(bitmap).draw(bitmap.width / 2f - 9 * px, bitmap.width / 2f to bitmap.height - 5 * px)
    return bitmap
}

private fun line(width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; color = android.graphics.Color.WHITE }
private fun oval(r: Float, mid: Pair<Float, Float>) = RectF(mid.first - r, mid.second - r, mid.first + r, mid.second + r)

private fun Canvas.track(p: Float, r: Float, mid: Pair<Float, Float>, px: Float) {
    if (p >= 1f) return
    drawArc(oval(r, mid), 0f, -180f * (1f - p), false, line(4.5f * px).apply { pathEffect = DashPathEffect(floatArrayOf(2.5f * px, 8f * px), 0f) })
}

private fun Canvas.solid(p: Float, r: Float, mid: Pair<Float, Float>, px: Float) { if (p > 0f) drawArc(oval(r, mid), 180f, 180f * p, false, line(4f * px)) }

private fun Canvas.thumb(p: Float, r: Float, mid: Pair<Float, Float>, px: Float, accent: Color) {
    val a = PI * (1 + p)
    val path = Path(); Sun.toPath(path)
    path.transform(Matrix().apply { setScale(8.5f * px, 8.5f * px); postTranslate(mid.first + r * cos(a).toFloat(), mid.second + r * sin(a).toFloat()) })
    drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent.toArgb() })
}

class GoalWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = GoalWidget() }
