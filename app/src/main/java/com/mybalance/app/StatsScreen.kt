package com.mybalance.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** Durate selezionabili per il grafico. `days` = giorni indietro da oggi (null = da sempre). */
private enum class StatsRange(val days: Int?) {
    H24(1), D7(7), M1(30), M3(90), Y1(365), ALL(null)
}

private fun StatsRange.label(l: L): String = when (this) {
    StatsRange.H24 -> l("Last 24 hours", "Ultime 24 ore")
    StatsRange.D7 -> l("Last 7 days", "Ultimi 7 giorni")
    StatsRange.M1 -> l("Last month", "Ultimo mese")
    StatsRange.M3 -> l("Last season", "Ultima stagione")
    StatsRange.Y1 -> l("Last year", "Ultimo anno")
    StatsRange.ALL -> l("All time", "Sempre")
}

/** Pagina "Andamento": grafico del bilancio, ultimi 5 movimenti, totali. Si apre dal Bilancio. */
@Composable
fun StatsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val l = LocalL.current
    val p = LocalPalette.current
    val locale = LocalLocale.current
    val profile = vm.profile ?: return
    val cur = profile.currency
    val today = LocalDate.now()
    BackHandler { onBack() }

    var rangeIdx by rememberSaveable { mutableStateOf(StatsRange.M1.ordinal) }
    val range = StatsRange.values()[rangeIdx]
    var menuOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Int?>(null) }

    val series = remember(vm.txs, profile, range, today) { balanceSeries(profile, vm.txs, today, range.days) }
    val values = series.map { it.second }
    val sel = selected?.coerceIn(0, series.size - 1)
    val shownIdx = sel ?: (series.size - 1)
    val first = values.first()
    val last = values.last()
    val change = last - first

    // totali "da sempre"
    var incomes = 0L
    var expenses = 0L
    for (t in vm.txs) {
        val n = occurrencesUntil(t, today) * t.cents
        if (t.type == TxType.INCOME) incomes += n else expenses += n
    }
    val net = incomes - expenses
    val lastFive = remember(vm.txs, today) {
        buildHistory(vm.txs, today, 400).filter { !it.cancelled }.take(5)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(p.surface)
                    .clickable { onBack() },
                contentAlignment = Alignment.Center
            ) { AppIcon(Ic.BACK, p.text, iconSize = 20.dp) }
            Text(
                l("Trend", "Andamento"),
                color = p.text, fontSize = 28.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 14.dp)
            )
        }

        // tendina della durata
        Box {
            OutlinedButton(
                onClick = { menuOpen = true },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(range.label(l), color = p.text, modifier = Modifier.weight(1f))
                AppIcon(Ic.CHEVRON_DOWN, p.muted, iconSize = 18.dp)
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                for (r in StatsRange.values()) {
                    DropdownMenuItem(
                        text = { Text(r.label(l)) },
                        onClick = {
                            rangeIdx = r.ordinal
                            selected = null
                            menuOpen = false
                        }
                    )
                }
            }
        }

        // valore in evidenza (quello del punto toccato, oppure il bilancio attuale)
        Column {
            Text(
                formatDay(series[shownIdx].first, locale),
                color = p.muted, fontSize = 13.sp
            )
            Text(
                money(values[shownIdx], cur),
                color = p.text, fontSize = 34.sp, fontWeight = FontWeight.Bold
            )
            val tone = if (change >= 0L) p.positive else p.negative
            Text(
                (if (change >= 0L) "+" else "") + money(change, cur) + l(" in this period", " nel periodo"),
                color = tone, fontSize = 14.sp, fontWeight = FontWeight.SemiBold
            )
        }

        SurfaceCard {
            BalanceChart(
                values = values,
                selected = sel,
                onSelect = { selected = it },
                lineColor = p.accent,
                gridColor = p.outline,
                zeroColor = p.negative,
                background = p.surface
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDay(series.first().first, locale), color = p.muted, fontSize = 12.sp)
                Text(formatDay(series.last().first, locale), color = p.muted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(4.dp))
            Text(
                l("Min ", "Min ") + money(values.min(), cur) + "   ·   " + l("Max ", "Max ") + money(values.max(), cur),
                color = p.muted, fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (range == StatsRange.H24) {
            Text(
                l(
                    "Movements are recorded by day, so 24 hours shows yesterday and today.",
                    "I movimenti sono registrati per giorno, quindi 24 ore mostra ieri e oggi."
                ),
                color = p.muted, fontSize = 12.sp
            )
        }

        Text(
            l("Last 5 transactions", "Ultimi 5 movimenti"),
            color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (lastFive.isEmpty()) {
            Text(l("No transactions yet.", "Ancora nessun movimento."), color = p.muted, fontSize = 14.sp)
        } else {
            for (h in lastFive) {
                val fund = fundNote(h.tx, vm.funds, l)
                TxRow(
                    h.tx, cur,
                    note = formatDay(h.date, locale) + (if (fund != null) " · $fund" else "")
                )
            }
        }

        Text(
            l("Totals (all time)", "Totali (da sempre)"),
            color = p.text, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 4.dp)
        )
        SurfaceCard {
            TotalLine(l("Income", "Incassi"), money(incomes, cur), p.positive)
            TotalLine(l("Expenses", "Spese"), money(expenses, cur), p.negative)
            TotalLine(
                l("Net total", "Netto complessivo"),
                (if (net >= 0L) "+" else "") + money(net, cur),
                if (net >= 0L) p.positive else p.negative,
                bold = true
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun TotalLine(label: String, value: String, tone: Color, bold: Boolean = false) {
    val p = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = if (bold) p.text else p.muted, fontSize = 15.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Spacer(Modifier.width(12.dp))
        Text(value, color = tone, fontSize = if (bold) 18.sp else 15.sp, fontWeight = FontWeight.Bold)
    }
}

/** Grafico a linea del bilancio: si disegna da sinistra a destra, tocca o trascina per leggere un punto. */
@Composable
private fun BalanceChart(
    values: List<Long>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    lineColor: Color,
    gridColor: Color,
    zeroColor: Color,
    background: Color
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(values) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
    }
    var widthPx by remember { mutableStateOf(1) }
    val n = values.size
    val padPx = 10f

    fun indexAt(x: Float): Int {
        if (n <= 1) return 0
        val f = ((x - padPx) / (widthPx - 2 * padPx)).coerceIn(0f, 1f)
        return Math.round(f * (n - 1))
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .onSizeChanged { widthPx = maxOf(1, it.width) }
            .pointerInput(values, selected) {
                detectTapGestures(onTap = { pos ->
                    val i = indexAt(pos.x)
                    onSelect(if (i == selected) null else i)
                })
            }
            .pointerInput(values) {
                detectDragGestures(
                    onDragStart = { pos -> onSelect(indexAt(pos.x)) },
                    onDrag = { change, _ ->
                        change.consume()
                        onSelect(indexAt(change.position.x))
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val pad = padPx
        var lo = values.min().toDouble()
        var hi = values.max().toDouble()
        if (hi - lo < 1.0) {
            lo -= 100.0
            hi += 100.0
        }
        val span = hi - lo
        fun px(i: Int): Float = if (n <= 1) w / 2f else pad + i.toFloat() / (n - 1).toFloat() * (w - 2 * pad)
        fun py(v: Long): Float = (h - pad - ((v - lo) / span).toFloat() * (h - 2 * pad))

        // linee guida
        for (k in 0..2) {
            val y = pad + k * (h - 2 * pad) / 2f
            drawLine(gridColor.copy(alpha = 0.6f), Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }
        // linea dello zero
        if (lo < 0.0 && hi > 0.0) {
            val y0 = py(0L)
            drawLine(
                zeroColor.copy(alpha = 0.6f), Offset(0f, y0), Offset(w, y0),
                strokeWidth = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
            )
        }

        val line = Path()
        val fill = Path()
        for (i in 0 until n) {
            val x = px(i)
            val y = py(values[i])
            if (i == 0) {
                line.moveTo(x, y)
                fill.moveTo(x, h)
                fill.lineTo(x, y)
            } else {
                line.lineTo(x, y)
                fill.lineTo(x, y)
            }
        }
        fill.lineTo(px(n - 1), h)
        fill.close()

        clipRect(left = 0f, top = 0f, right = w * progress.value, bottom = h) {
            drawPath(fill, color = lineColor.copy(alpha = 0.12f))
            drawPath(
                line, color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // punto finale e punto selezionato
        val endI = if (selected != null) selected.coerceIn(0, n - 1) else n - 1
        val ex = px(endI)
        val ey = py(values[endI])
        if (selected != null) {
            drawLine(lineColor.copy(alpha = 0.5f), Offset(ex, 0f), Offset(ex, h), strokeWidth = 1.5.dp.toPx())
        }
        if (progress.value > 0.98f || selected != null) {
            drawCircle(lineColor, radius = 7.dp.toPx(), center = Offset(ex, ey))
            drawCircle(background, radius = 3.dp.toPx(), center = Offset(ex, ey))
        }
    }
}
