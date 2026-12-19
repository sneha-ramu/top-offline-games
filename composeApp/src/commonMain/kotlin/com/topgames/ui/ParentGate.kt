package com.topgames.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.topgames.core.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun ParentGate(store: TopGamesStore, dismiss: () -> Unit, action: String = "Leave kids mode", pass: () -> Unit) {
    if (store.state.value.config.parentPinHash == null) GrownUpGate(dismiss, action, pass)
    else PinDialog(store, PinAction.Unlock, action, dismiss, pass)
}

private enum class PinAction { Unlock, Set, Change, Remove }

@Composable
internal fun PinSettings(store: TopGamesStore, active: Boolean) {
    var dialog by remember { mutableStateOf<PinAction?>(null) }
    LookCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Parent PIN", fontSize = 18.sp, fontWeight = FontWeight.Black)
            Text(if (active) "Your PIN protects parent controls and leaving kids mode."
                else "A maths question is used until you choose a PIN.", color = Look.InkSoft)
            LookButton(if (active) "Change PIN" else "Set PIN", Modifier.fillMaxWidth()) {
                dialog = if (active) PinAction.Change else PinAction.Set
            }
            if (active) TextButton({ dialog = PinAction.Remove }) { Text("Remove PIN") }
        }
    }
    dialog?.let { mode ->
        PinDialog(store, mode, if (mode == PinAction.Remove) "Remove PIN" else "Save PIN", { dialog = null }) {
            dialog = null
            store.showToast(if (mode == PinAction.Remove) "PIN removed" else "PIN saved")
        }
    }
}

@Composable
private fun PinField(value: String, label: String, change: (String) -> Unit) {
    OutlinedTextField(value, { change(it.filter { c -> c in '0'..'9' }.take(8)) },
        label = { Text(label) }, singleLine = true, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
}

@Composable
private fun PinDialog(store: TopGamesStore, mode: PinAction, action: String, dismiss: () -> Unit, done: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var pin by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val entering = mode == PinAction.Set || mode == PinAction.Change
    val scope = rememberCoroutineScope()
    val state by store.state.collectAsState()
    val retry = state.config.parentRetryAfter
    var remaining by remember(retry) { mutableStateOf(retry - currentEpochMillis()) }
    LaunchedEffect(retry) { while (remaining > 0) { delay(500); remaining = retry - currentEpochMillis() } }
    AlertDialog(onDismissRequest = { if (!busy) dismiss() }, containerColor = Look.Cream,
        titleContentColor = Look.Ink, textContentColor = Look.Ink,
        title = { Text("Parent PIN", fontWeight = FontWeight.Black) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mode != PinAction.Set) PinField(current, "Current PIN") { current = it; problem = "" }
                if (entering) {
                    Text("Choose 4 to 8 digits. Keep them somewhere safe. There is no online reset.")
                    PinField(pin, "New PIN") { pin = it; problem = "" }
                    PinField(repeat, "Confirm new PIN") { repeat = it; problem = "" }
                }
                if (remaining > 0) Text("Try again in ${(remaining + 999) / 1000} seconds.")
                else if (problem.isNotEmpty()) Text(problem, color = Look.Berry)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && remaining <= 0, onClick = {
                when {
                    entering && !ParentPin.valid(pin) -> problem = "Use 4 to 8 digits."
                    entering && pin != repeat -> problem = "The new PINs don't match."
                    mode != PinAction.Set && !ParentPin.valid(current) -> problem = "Enter your current PIN."
                    else -> {
                        busy = true
                        scope.launch {
                            try {
                                val ok = if (mode == PinAction.Unlock) store.verifyParent(current)
                                    else store.changeParentPin(current, pin.takeIf { entering })
                                if (ok) done() else { current = ""; problem = if (mode == PinAction.Set) "Could not save the PIN." else "Check the current PIN and try again." }
                            } finally { busy = false }
                        }
                    }
                }
            }) { Text(if (busy) "Checking…" else action) }
        },
        dismissButton = { TextButton(dismiss, enabled = !busy) { Text("Cancel") } })
}
