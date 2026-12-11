package com.mybalance.app

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

/** Minuto corrente osservabile da Compose: fa ricalcolare i saldi quando scatta l'ora. */
object ClockTicker {
    var minute by mutableIntStateOf(currentMinute())
    fun install() {
        currentMinuteProvider = { minute }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(timeMin: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val lang = LocalConfiguration.current.locales[0].language
    val is24 = lang != "en"
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(formatTimeMin(timeMin))
    }
    if (open) {
        val st = rememberTimePickerState(timeMin / 60, timeMin % 60, is24)
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    onChange(st.hour * 60 + st.minute)
                    open = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(if (lang == "it") "Annulla" else "Cancel") } },
            text = { TimePicker(state = st) }
        )
    }
}
