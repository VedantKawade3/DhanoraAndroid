package com.vedant.dhanora

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.UUID

@Composable
internal fun ShopPicker(model: BillsModel, failure: String?, dismiss: () -> Unit) {
    val state = model.screen
    val directory = state.shops ?: return
    val mr = model.marathi
    val enabled = !state.busy
    var adding by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("50000") }
    var selected by rememberSaveable { mutableStateOf(directory.suppliers.map { it.first }) }
    val limit = amount.toBigDecimalOrNull()?.movePointRight(2)?.let { runCatching { it.longValueExact() }.getOrNull() }
    val valid = limit != null && limit in 100L..10_000_000_000L && selected.isNotEmpty() && name.isNotBlank()
    val key = rememberSaveable(name, amount, selected) { UUID.randomUUID().toString() }
    val add = if (mr) "दुकान जोडा" else "Add shop"
    val switch = if (mr) "दुकान बदला" else "Switch shop"
    androidx.compose.ui.window.Dialog(
        onDismissRequest = { if (enabled) dismiss() },
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(.94f).imePadding(),
            shape = MaterialTheme.shapes.extraLarge, color = Mist
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(if (adding) add else switch, style = MaterialTheme.typography.headlineSmall)
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!enabled) LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (failure != null) Text(failure, color = Red)
                    if (adding) {
                        Text(if (mr) "नवीन दुकानाची बिले आणि बजेट स्वतंत्र असतील." else "Start with an empty ledger and the selected demo suppliers and orders.")
                        OutlinedTextField(name, { if (it.length <= 60) name = it }, singleLine = true, enabled = enabled,
                            label = { Text(if (mr) "दुकानाचे नाव" else "Shop name") })
                        OutlinedTextField(amount, { if (it.matches(Regex("[0-9]{0,9}([.][0-9]{0,2})?"))) amount = it },
                            singleLine = true, enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            label = { Text(if (mr) "साप्ताहिक मर्यादा (₹)" else "Weekly limit (₹)") },
                            supportingText = { Text("₹1 – ₹10,00,00,000") })
                        Text(if (mr) "विश्वसनीय पुरवठादार" else "Trusted demo suppliers", fontWeight = FontWeight.SemiBold)
                        directory.suppliers.forEach { (id, supplier) ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(enabled = enabled) {
                                selected = if (id in selected) selected - id else selected + id
                            }, verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(id in selected, onCheckedChange = null, enabled = enabled)
                                Text(supplier, Modifier.padding(start = 12.dp))
                            }
                        }
                    } else {
                        Text(if (mr) "प्रत्येक दुकानाची बिले आणि बजेट स्वतंत्र आहेत." else "Each shop has its own bills and weekly budget.")
                        directory.items.forEach { shop ->
                            val active = state.shop?.id == shop.id
                            Row(Modifier.fillMaxWidth().clickable(enabled = enabled) {
                                if (active) dismiss() else model.switchShop(shop.id)
                            }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(shop.name, shop = true)
                                Column(Modifier.padding(start = 10.dp).weight(1f)) {
                                    Text(shop.name, fontWeight = FontWeight.SemiBold)
                                    Text(paise(shop.limit) + if (mr) " दर आठवड्याला" else " per week", color = Muted)
                                }
                                RadioButton(active, onClick = null)
                            }
                            HorizontalDivider(color = Hairline)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(enabled = enabled, onClick = { if (adding) adding = false else dismiss() }) {
                        Text(if (adding) (if (mr) "मागे" else "Back") else if (mr) "बंद करा" else "Close")
                    }
                    if (directory.canCreate) Button(enabled = enabled && (!adding || valid), onClick = {
                        if (adding) model.createShop(name, requireNotNull(limit), selected, key) else adding = true
                    }) { Text(if (!adding) add else if (mr) "तयार करा" else "Create shop") }
                }
            }
        }
    }
}
