package com.mybalance.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        ClockTicker.install()
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        FundNotifier.schedule(applicationContext)
        setContent { AppRoot(vm) }
    }
}

@Composable
fun AppRoot(vm: MainViewModel) {
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            val m = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
            if (m != ClockTicker.minute) ClockTicker.minute = m
            try { FundNotifier.check(appCtx) } catch (_: Exception) {}
            kotlinx.coroutines.delay(15_000)
        }
    }
    val systemLang = LocalConfiguration.current.locales[0].language
    val italian = when (vm.langMode) {
        LangMode.IT -> true
        LangMode.EN -> false
        LangMode.SYSTEM -> systemLang == "it"
    }
    val dark = vm.themeMode == ThemeMode.DARK
    val l = remember(italian) { L(italian) }
    val locale = if (italian) Locale.ITALY else Locale.US

    // colore delle icone nelle barre di sistema in base al tema scelto
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }

    CompositionLocalProvider(LocalL provides l, LocalLocale provides locale) {
        MyBalanceTheme(dark) {
            val p = LocalPalette.current
            Box(modifier = Modifier.fillMaxSize()) {
                // l'app vera si costruisce solo a intro finita, cosi' le sue animazioni partono allora
                AnimatedVisibility(visible = vm.introDone, enter = fadeIn(tween(400))) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(p.bg)
                            .safeDrawingPadding()
                    ) {
                        Router(vm)
                    }
                }
                if (!vm.introDone) IntroSplash { vm.finishIntro() }
            }
        }
    }
}

@Composable
private fun Router(vm: MainViewModel) {
    when {
        !vm.loggedIn -> AuthHost(vm)
        vm.profile == null -> OnboardingFlow(vm)
        else -> MainShell(vm)
    }
}

/** Schede: 0 Entrata/Uscita, 1 Cronologia, 2 Bilancio (centro), 3 Fondo cassa, 4 Account. */
@Composable
private fun MainShell(vm: MainViewModel) {
    var tab by rememberSaveable { mutableStateOf(2) }
    var pendingEdit by remember { mutableStateOf<Tx?>(null) }
    var draft by remember { mutableStateOf(false) }
    var stats by rememberSaveable { mutableStateOf(false) }
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier
            .weight(1f)
            .fillMaxWidth()) {
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    val swoosh = CubicBezierEasing(0.2f, 0.9f, 0.2f, 1f)
                    (fadeIn(tween(240)) + slideInHorizontally(tween(430, easing = swoosh)) { w -> w * dir }) togetherWith
                        (fadeOut(tween(200)) + slideOutHorizontally(tween(430, easing = swoosh)) { w -> -w * dir / 3 })
                },
                label = "tab"
            ) { t ->
                when (t) {
                    0 -> TransactionsScreen(vm, pendingEdit, onEditHandled = { pendingEdit = null }, onDraft = { draft = it })
                    1 -> HistoryScreen(vm, onEdit = { tx ->
                        pendingEdit = tx
                        tab = 0
                    })
                    2 -> if (stats) StatsScreen(vm) { stats = false } else HomeScreen(vm, onStats = { stats = true })
                    3 -> FundsScreen(vm)
                    else -> SettingsScreen(vm)
                }
            }
        }
        AnimatedVisibility(visible = !keyboardOpen && !(draft && tab == 0)) {
            NavBar(selected = tab, onSelect = { tab = it; stats = false })
        }
    }
}

@Composable
private fun NavBar(selected: Int, onSelect: (Int) -> Unit) {
    val l = LocalL.current
    val p = LocalPalette.current
    val move = spring<Dp>(dampingRatio = 0.75f, stiffness = 380f)
    BoxWithConstraints(modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 12.dp, bottom = 8.dp, top = 4.dp)) {
        val inner = maxWidth - 12.dp
        val gap = 2.dp
        val unit = (inner - gap * 4) / 6.2f
        val pillX by animateDpAsState(6.dp + (unit + gap) * selected, move, label = "px")
        val pillW by animateDpAsState(unit * 2.2f, move, label = "pw")
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(32.dp))
                .background(p.bar)
        ) {
            // l'"onda" che scivola sotto la voce selezionata
            Box(
                modifier = Modifier
                    .offset(x = pillX)
                    .width(pillW)
                    .fillMaxHeight()
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White.copy(alpha = 0.10f))
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavItem(Ic.SWAP, l("Income/Expense", "Entrata/Uscita"), selected == 0, false) { onSelect(0) }
                NavItem(Ic.HISTORY, l("History", "Cronologia"), selected == 1, false) { onSelect(1) }
                NavItem(Ic.GAUGE, l("Balance", "Bilancio"), selected == 2, true) { onSelect(2) }
                NavItem(Ic.WALLET, l("Cash funds", "Fondo cassa"), selected == 3, false) { onSelect(3) }
                NavItem(Ic.USER, l("Account", "Account"), selected == 4, false) { onSelect(4) }
            }
        }
    }
}

@Composable
private fun RowScope.NavItem(
    icon: Ic,
    label: String,
    selected: Boolean,
    big: Boolean,
    onClick: () -> Unit
) {
    val p = LocalPalette.current
    val w by animateFloatAsState(if (selected) 2.2f else 1f, spring(dampingRatio = 0.75f, stiffness = 380f), label = "w")
    val scale by animateFloatAsState(if (selected) 1.12f else 1f, spring(dampingRatio = 0.55f, stiffness = 400f), label = "s")
    val tint by animateColorAsState(
        if (selected) BarAccent else p.onBar.copy(alpha = 0.65f), tween(250), label = "c"
    )
    val labelAlpha by animateFloatAsState(if (selected) 1f else 0f, tween(250), label = "a")
    Column(
        modifier = Modifier
            .weight(w.coerceAtLeast(0.1f))
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AppIcon(
            icon, tint,
            modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
            iconSize = if (big) 28.dp else 24.dp
        )
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            color = tint.copy(alpha = labelAlpha),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
