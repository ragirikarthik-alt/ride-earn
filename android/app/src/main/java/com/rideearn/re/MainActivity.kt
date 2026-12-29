package com.rideearn.re

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rideearn.re.data.AppIcon
import com.rideearn.re.data.ThemeMode
import com.rideearn.re.logic.Stats
import com.rideearn.re.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.hypot

private const val HOME = 1

class MainActivity : ComponentActivity() {
    private val vm by viewModels<Vm>()
    private var logRequests by mutableIntStateOf(0)
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) { handle(intent); askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
        setContent {
            val stats by vm.stats.collectAsStateWithLifecycle()
            stats?.let { st -> AppTheme(st.settings) { Shell(st) } }
        }
    }

    /** The launcher icon changes as you leave, because some launchers close an app whose icon changes under it. */
    override fun onStop() {
        super.onStop()
        val want = vm.stats.value?.settings?.icon ?: return
        fun set(icon: AppIcon, on: Boolean) {
            val name = ComponentName(packageName, "com.rideearn.re.${icon.alias}")
            val now = when (packageManager.getComponentEnabledSetting(name)) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon == AppIcon.Black
                else -> packageManager.getComponentEnabledSetting(name) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            if (now != on) packageManager.setComponentEnabledSetting(name, if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        set(want, true) // first, so there is never a moment without an icon
        AppIcon.entries.filter { it != want }.forEach { set(it, false) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handle(intent) }

    private fun handle(intent: Intent) { if (intent.getBooleanExtra(LOG, false)) { vm.pickDate(null); logRequests++ } }

    @Composable
    private fun Shell(all: Stats) {
        val c = C; val m = M
        val pager = rememberPagerState(HOME) { 3 }
        val scope = rememberCoroutineScope()
        val focus = LocalFocusManager.current
        var sheet by remember { mutableStateOf(false) }
        // The other two pages are built once Home's entrance is over, so neither the launch nor the first swipe stutters.
        var warm by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { delay(2_100); warm = true }
        var focusLog by remember { mutableIntStateOf(0) }
        fun go(page: Int) { scope.launch { pager.animateScrollToPage(page, animationSpec = m.flat(320f)) } }
        fun log() { scope.launch { pager.animateScrollToPage(HOME, animationSpec = m.flat(320f)); focusLog++ } }

        LaunchedEffect(c.dark) {
            val clear = android.graphics.Color.TRANSPARENT
            val style = if (c.dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
            enableEdgeToEdge(style, style); window.isNavigationBarContrastEnforced = false
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(c.bg.toArgb()))
        }
        LaunchedEffect(logRequests) { if (logRequests > 0) log() }
        LaunchedEffect(pager.targetPage) { if (pager.targetPage != HOME || pager.currentPage != HOME) focus.clearFocus() }
        BackHandler(pager.currentPage != HOME) { go(HOME) }

        // Theme change: freeze the old look in a graphics layer, switch underneath it, then open a growing hole.
        val layer = rememberGraphicsLayer()
        val arm = remember { mutableStateOf(false) }
        var old by remember { mutableStateOf<ImageBitmap?>(null) }
        var from by remember { mutableStateOf(Offset.Zero) }
        val reveal = remember { Animatable(0f) }
        val hole = remember { Path() }
        val dark by rememberUpdatedState(c.dark)
        val flip: (Offset) -> Unit = remember(m) {
            { at ->
                val to = if (dark) ThemeMode.Light else ThemeMode.Dark
                if (!m.on) vm.edit { it.copy(theme = to) } else if (old == null) scope.launch {
                    try {
                        from = at; arm.value = true
                        repeat(2) { withFrameNanos { } }
                        reveal.snapTo(0f)
                        old = layer.toImageBitmap(); arm.value = false
                        val was = dark
                        vm.edit { it.copy(theme = to) }
                        withTimeoutOrNull(500) { snapshotFlow { dark }.first { it != was } }
                        withFrameNanos { }
                        reveal.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
                    } finally { old = null; arm.value = false }
                }
            }
        }
        val stage = remember { Stage() }

        CompositionLocalProvider(LocalThemeFlip provides flip, LocalStage provides stage) {
        Box(Modifier.fillMaxSize().drawWithContent {
            if (arm.value) { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) } else drawContent()
        }.background(c.bg)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = if (warm) 2 else 0) { page ->
                // Neighbours sit back slightly and come forward under the finger.
                Box(Modifier.fillMaxSize().graphicsLayer {
                    val off = abs(pager.currentPage + pager.currentPageOffsetFraction - page).coerceIn(0f, 1f)
                    if (m.on) { scaleX = 1f - .05f * off; scaleY = scaleX; alpha = 1f - .55f * off }
                }) {
                    // Hidden pages take new numbers a moment later, so a save only has one screen to redraw.
                    val live = page == pager.currentPage || page == pager.targetPage
                    var held by remember { mutableStateOf(all) }
                    LaunchedEffect(all, live) { if (!live) delay(1_500); held = all }
                    val st = if (live) all else held
                    when (page) {
                        0 -> AnalyticsScreen(vm, st, pager.currentPage == 0, { sheet = true }) { vm.pickDate(it, editing = true); log() }
                        1 -> HomeScreen(vm, st, focusLog) { sheet = true }
                        else -> SettingsScreen(vm, st) { sheet = true }
                    }
                }
            }
            // The status bar stays fully see-through; only the dock gets a soft fade behind it.
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(120.dp).background(Brush.verticalGradient(0f to c.bg.copy(alpha = 0f), .75f to c.bg.copy(alpha = .94f))))
            Dock({ pager.currentPage + pager.currentPageOffsetFraction }, pager.targetPage, ::go, ::log, Modifier.align(Alignment.BottomCenter))
            ToastPill(Modifier.align(Alignment.BottomCenter))
            Celebration(vm.cheer)
            old?.let { shot ->
                Canvas(Modifier.fillMaxSize()) {
                    hole.rewind(); hole.addOval(Rect(from, hypot(size.width, size.height) * reveal.value))
                    clipPath(hole, ClipOp.Difference) { drawImage(shot) }
                }
            }
        }
        }
        if (sheet) Sheet({ sheet = false }) { LookSheet(vm, all.settings) }
    }

    @Composable
    private fun ToastPill(modifier: Modifier) {
        val c = C; val m = M
        val toast = vm.toast
        var last by remember { mutableStateOf(toast) }
        if (toast != null) last = toast
        LaunchedEffect(toast) { if (toast != null) { delay(if (toast.undo != null) 5_000 else 3_000); if (vm.toast === toast) vm.toast = null } }
        AnimatedVisibility(
            toast != null, modifier.navigationBarsPadding().imePadding().padding(start = 16.dp, end = 16.dp, bottom = 76.dp),
            enter = slideInVertically(m.spring()) { it } + fadeIn(m.flat()), exit = slideOutVertically(m.flat()) { it / 2 } + fadeOut(m.flat()),
        ) {
            val t = last ?: return@AnimatedVisibility
            Row(Modifier.background(c.bar, CircleShape).heightIn(min = 46.dp).padding(start = 18.dp, end = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Text(t.text, Modifier.weight(1f, false).padding(vertical = 8.dp, horizontal = 0.dp).semantics { liveRegion = LiveRegionMode.Polite }, androidx.compose.ui.graphics.Color.White, style = T.label)
                if (t.undo != null) Box(Modifier.tap(CircleShape) { vm.undo(t) }.padding(horizontal = 12.dp, vertical = 12.dp)) { Text("Undo", color = c.accent, style = T.strong) }
                else Spacer(Modifier.width(6.dp))
            }
        }
    }

    companion object {
        private const val LOG = "log"
        fun intent(c: Context, log: Boolean): Intent = Intent(c, MainActivity::class.java)
            .setAction(if (log) "com.rideearn.re.LOG" else Intent.ACTION_MAIN).putExtra(LOG, log)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
}
