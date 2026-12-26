package com.mybalance.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

/** Pannello con tutti i dettagli di un movimento periodico, pausa e menu a tre puntini. */
@Composable
fun RecurringDetail(vm: MainViewModel, tx: Tx, onBack: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    val l = LocalL.current
    val p = LocalPalette.current
    val locale = LocalLocale.current
    val cur = vm.profile?.currency ?: "EUR"
    val today = LocalDate.now()
    val income = tx.type == TxType.INCOME
    val tone = if (income) p.positive else p.negative
    var menu by remember { mutableStateOf(false) }
    var pauseDialog by remember { mutableStateOf(false) }

    val count = occurrencesUntil(tx, today)
    val total = count * tx.cents
    var next: LocalDate? = null
    if (!isFinished(tx, today)) {
        var d = today
        for (i in 0..800) {
            val e = d.toEpochDay()
            val hits = rawOccurrences(tx, d) - rawOccurrences(tx, d.minusDays(1)) == 1L
            val laterToday = d != today || tx.timeMin == 0 || currentMinute() < tx.timeMin
            if (hits && !tx.skipped.contains(e) && !inPause(tx, e) && laterToday) { next = d; break }
            d = d.plusDays(1)
        }
    }
    val paused = hasPause(tx) && tx.pauseTo >= today.toEpochDay()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(40.dp).clip(CircleShape).clickable { onBack() },
                contentAlignment = Alignment.Center
            ) { AppIcon(Ic.BACK, p.text, iconSize = 22.dp) }
            Spacer(Modifier.width(8.dp))
            Text(tx.name, color = p.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f))
            Box {
                Box(
                    modifier = Modifier.size(40.dp).clip(CircleShape).clickable { menu = true },
                    contentAlignment = Alignment.Center
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        repeat(3) { Box(Modifier.size(4.dp).clip(CircleShape).background(p.text)) }
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text(l("Edit", "Modifica")) }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text(l("Delete", "Elimina"), color = p.negative) }, onClick = { menu = false; onDelete() })
                }
            }
        }

        SurfaceCard {
            Text(l("Amount each time", "Importo a volta"), color = p.muted, fontSize = 13.sp)
            Text(
                (if (income) "+" else "-") + money(tx.cents, cur),
                color = tone, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1
            )
        }

        SurfaceCard {
            RdRow(l("Type", "Tipo"), if (income) l("Income", "Incasso") else l("Expense", "Spesa"), tone)
            RdRow(l("Period", "Periodo"), scheduleSummary(tx, l, locale))
            RdRow(l("Category", "Categoria"), tx.tag.label(l))
            RdRow(l("Started on", "Iniziata il"), formatDay(maxOf(tx.startDay, tx.fromDay), locale))
            RdRow(l("Next", "Prossima"), next?.let { formatDay(it.toEpochDay(), locale) } ?: l("Ended", "Terminata"))
            RdRow(l("Times so far", "Volte finora"), count.toString())
            RdRow(l("Total so far", "Totale finora"), (if (income) "+" else "-") + money(total, cur), tone)
            fundNote(tx, vm.funds, l)?.let { RdRow(l("Fund", "Fondo"), it) }
            if (tx.skipped.isNotEmpty()) RdRow(l("Cancelled", "Annullate"), tx.skipped.size.toString())
        }

        SurfaceCard {
            Text(l("Pause", "Pausa"), color = p.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            if (hasPause(tx)) {
                Text(
                    l("No payments from ", "Nessun pagamento dal ") + formatDay(tx.pauseFrom, locale) +
                        l(" to ", " al ") + formatDay(tx.pauseTo, locale) +
                        (if (tx.pauseTo < today.toEpochDay()) l(" (over)", " (conclusa)") else ""),
                    color = p.muted, fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { vm.setPause(tx.id, 0L, 0L) }, modifier = Modifier.fillMaxWidth()) {
                    Text(l("Remove pause", "Elimina pausa"), color = p.negative)
                }
            } else {
                Text(
                    l("Stop this payment for a range of days you choose.", "Interrompi questo movimento per un intervallo di giorni a tua scelta."),
                    color = p.muted, fontSize = 14.sp
                )
            }
            Spacer(Modifier.height(10.dp))
            PrimaryButton(
                if (hasPause(tx)) l("Change pause", "Modifica pausa") else l("Pause", "Metti in pausa"),
                onClick = { pauseDialog = true }
            )
        }
        Spacer(Modifier.height(8.dp))
    }

    if (pauseDialog) PauseDialog(tx, onDismiss = { pauseDialog = false }) { a, b ->
        vm.setPause(tx.id, a, b)
        pauseDialog = false
    }
}

@Composable
private fun PauseDialog(tx: Tx, onDismiss: () -> Unit, onConfirm: (Long, Long) -> Unit) {
    val l = LocalL.current
    val p = LocalPalette.current
    val locale = LocalLocale.current
    val today = LocalDate.now().toEpochDay()
    var from by remember { mutableStateOf(if (hasPause(tx)) tx.pauseFrom else today) }
    var to by remember { mutableStateOf(if (hasPause(tx)) tx.pauseTo else today + 7) }
    var pick by remember { mutableStateOf(0) } // 1 = da, 2 = a
    val bad = to < from

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(l("Pause payments", "Pausa dei pagamenti")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(l("From", "Dal"), color = p.muted, fontSize = 13.sp)
                Chip(formatDay(from, locale), true, { pick = 1 })
                Text(l("To (included)", "Al (incluso)"), color = p.muted, fontSize = 13.sp)
                Chip(formatDay(to, locale), true, { pick = 2 })
                if (bad) Text(l("The end date is before the start.", "La fine è prima dell'inizio."), color = p.negative, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = { if (!bad) onConfirm(from, to) }) { Text("OK", color = p.accent, fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(l("Cancel", "Annulla"), color = p.muted) } }
    )
    if (pick != 0) {
        EndDatePicker(
            initialDay = if (pick == 1) from else to,
            onPick = { d ->
                if (pick == 1) { from = d; if (to < d) to = d } else to = d
                pick = 0
            },
            onDismiss = { pick = 0 }
        )
    }
}

@Composable
private fun RdRow(label: String, value: String, color: androidx.compose.ui.graphics.Color? = null) {
    val p = LocalPalette.current
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Text(label, color = p.muted, fontSize = 14.sp, modifier = Modifier.width(120.dp))
        Text(value, color = color ?: p.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}
