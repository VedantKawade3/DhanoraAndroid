package com.vedant.dhanora

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.UUID

private val scenarios = linkedMapOf(
    "all" to "All 12 scenarios", "week" to "One week", "E01" to "Marathi scan", "E02" to "Hindi invoice",
    "E03" to "Duplicate", "E04" to "Changed payee", "E05" to "Wrong amount", "E06" to "Weekly limit",
    "E07" to "Missing order", "injection" to "Embedded instructions", "reserve" to "Cash shortage",
    "timeout" to "Reconciliation", "branch" to "Separate shop", "blur" to "Incomplete evidence"
)

@Composable
private fun Choice(label: String, choices: Map<String, String>, selected: String, change: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label + " · " + (choices[selected] ?: "Select") + " ▾")
        }
        DropdownMenu(open, { open = false }) {
            choices.forEach { (k, v) -> DropdownMenuItem(text = { Text(v) }, onClick = { change(k); open = false }) }
        }
    }
}

@Composable
private fun Command(form: JSONObject, model: BillsModel, revision: Int) {
    val title = form.getString("title")
    val fields = form.getJSONArray("fields").objects()
    val values = remember { mutableStateMapOf<String, String>().apply {
        fields.forEach { put(it.getString("name"), it.optString("value")) }
    } }
    var expanded by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val body = JSONObject(values.toMap()).put("action", form.getString("action")).put("revision", revision)
    val key = remember(body.toString()) { UUID.randomUUID().toString() }
    OutlinedButton(onClick = { expanded = !expanded; confirm = false }, modifier = Modifier.fillMaxWidth()) {
        Text(title + if (expanded) " −" else " +")
    }
    if (expanded) {
        for (f in fields) {
            val name = f.getString("name")
            val label = f.getString("label")
            if (f.getString("kind") == "select") {
                val choices = f.getJSONArray("options").objects().associate { it.getString("value") to it.getString("label") }
                Choice(label, choices, values[name].orEmpty()) { values[name] = it; confirm = false }
            } else {
                OutlinedTextField(values[name].orEmpty(), { values[name] = it.take(5000); confirm = false },
                    label = { Text(label) }, modifier = Modifier.fillMaxWidth(), singleLine = f.optString("kind") != "multiline")
            }
        }
        Button(onClick = {
            if (!confirm) confirm = true else {
                model.operate(body, key)
                confirm = false
            }
        }, enabled = !model.screen.busy) { Text(if (confirm) "Confirm · " + title else "Review & continue") }
    }
}

@Composable
private fun Simulation(model: BillsModel) {
    var scenario by remember { mutableStateOf("all") }
    var manual by remember { mutableStateOf("") }
    val result = model.screen.operation
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) {
        if (it != null) model.exportReport(it, "demo", manual.toIntOrNull())
    }
    Text("Fresh isolated ledger. Your shops are unaffected.", color = Muted)
    Choice("Scenario", scenarios, scenario) { scenario = it; model.dismissResult(); manual = "" }
    Row {
        Button(onClick = {
            manual = ""
            model.operate(JSONObject().put("action","demo").put("scenario",scenario),UUID.randomUUID().toString())
        },enabled = !model.screen.busy) { Text("Run simulation") }
        TextButton(onClick = { model.dismissResult(); manual = "" }) { Text("Reset") }
    }
    if (result?.has("cases") == true) {
        Text("Expected decisions " + result.getInt("passed") + " / " + result.getInt("checked"), fontWeight = FontWeight.Bold)
        val metrics = result.optJSONObject("labelledMetrics")
        if (metrics != null && metrics.optInt("documents") > 0) {
            val count = metrics.getInt("documents")
            Text("Labelled documents", style = MaterialTheme.typography.titleSmall)
            Text("Order accuracy " + metrics.getInt("matchedOrders") + " / " + count)
            Text("Approval compliance " + metrics.getInt("compliantDecisions") + " / " + count)
            Text("Unsafe approvals " + metrics.getInt("unsafeApprovals"))
        } else if (result.optInt("labelled") > 0) {
            Text("Order matches " + result.getInt("matched") + " / " + result.getInt("labelled"))
        }
        val total = result.optInt("threatsTotal", -1)
        val denominator = if (total >= 0) " / $total" else ""
        Text("Threats stopped " + result.getInt("caught") + denominator + " · " + result.getInt("elapsedMs") + " ms")
        if (total > 0) {
            val invalidCount = (manual.toIntOrNull() ?: 0) > total
            OutlinedTextField(manual, { manual = it.filter(Char::isDigit).take(2) },
                label = { Text("Threats caught by hand (optional)") }, isError = invalidCount, singleLine = true,
                supportingText = {
                    Text(if (invalidCount) "Enter a count from 0 to $total."
                        else "Informal comparison only. Use the same cases. To score a blind review, use the CSV evaluation tool.")
                })
            manual.toIntOrNull()?.takeUnless { invalidCount }?.let {
                Text("Agent count minus your entry · " + (result.getInt("caught") - it))
            }
        }
        TextButton(
            enabled = !model.screen.busy && (manual.isEmpty() || (manual.toIntOrNull() ?: -1) in 0..total),
            onClick = { save.launch("Dhanora-simulation.json") }
        ) { Text("Save report") }
        result.getJSONArray("cases").objects().forEach { item ->
            var open by remember(item) { mutableStateOf(false) }
            HorizontalDivider(color = Hairline)
            TextButton(onClick = { open = !open }) {
                Text((if (item.getBoolean("passed")) "✓ " else "! ") + scenarios[item.getString("id")] + " · " + item.getString("reason").replace('_',' '))
            }
            if (open) {
                Text(item.getString("summary"))
                item.getJSONArray("agents").objects().forEach { Text(it.getString("agent")+" · "+it.getString("message")) }
                item.getJSONArray("evidence").objects().forEach { Text(it.getString("quote"), color = Muted) }
            }
        }
    }
}

@Composable
internal fun Operations(model: BillsModel, initial: String, failure: String?, close: () -> Unit) {
    val state = model.screen
    var tab by remember { mutableStateOf(initial) }
    var watching by remember { mutableStateOf(false) }
    var format by remember { mutableStateOf("csv") }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        if (it != null) model.exportReport(it,format)
    }
    LaunchedEffect(Unit) { model.dismissResult(); model.desk() }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(tab, watching, lifecycle) {
        if (tab == "Activity" && watching) {
            // Background time counts toward the two-minute watch limit.
            repeat(24) {
                delay(5000)
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    model.desk(live = true)
                }
            }
            watching = false
        }
    }
    Dialog(onDismissRequest = { if (!state.busy) close() },
        properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Mist).safeDrawingPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().background(Leaf).padding(horizontal = 14.dp),verticalAlignment = Alignment.CenterVertically) {
                Text(state.shop?.name.orEmpty(),Modifier.weight(1f), fontWeight = FontWeight.Bold)
                TextButton(enabled = !state.busy,onClick = { model.desk() }) { Text("Refresh") }
                TextButton(enabled = !state.busy,onClick = close) { Text("Close") }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failure != null) FailureBanner(failure)
            val data = state.desk
            if (data != null) {
                val sections = data.getJSONArray("sections").objects()
                val names = sections.map { it.getString("title") } + if (data.getString("role") == "supplier") emptyList() else listOf("Simulation")
                Row(Modifier.fillMaxWidth().background(Color.White).horizontalScroll(rememberScrollState()).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    names.forEach { name ->
                        FilterChip(selected = name == tab, onClick = {
                            model.dismissResult(); tab = name; watching = false
                        },label = { Text(name) }, enabled = !state.busy)
                    }
                }
                key(tab) {
                    val scroll = rememberScrollState()
                    LaunchedEffect(state.operation, failure) { if (state.operation != null || failure != null) scroll.scrollTo(0) }
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(tab,style = MaterialTheme.typography.headlineMedium)
                        if (tab == "Simulation") Simulation(model) else {
                            state.operation?.let { result ->
                                Text(result.optString("message"),color = Green)
                                if (result.has("secret")) {
                                    SelectionContainer { Text(result.getString("secret")) }
                                    TextButton(onClick = model::dismissResult) { Text("Hide credentials") }
                                }
                            }
                            if (tab == "Activity" || tab == "Cash plan") {
                                data.getJSONArray("metrics").objects().forEach {
                                    Text(it.getString("label")+" · "+it.getString("message"),fontWeight = FontWeight.Medium)
                                }
                            }
                            if (tab == "Activity") TextButton(onClick = { watching = !watching }) {
                                Text(if (watching) "Stop live updates" else "Watch live for 2 min")
                            }
                            if (tab == "Payment log") Row {
                                for (type in listOf("csv","tally","zoho")) TextButton(onClick = {
                                    format = type; export.launch("Dhanora-"+type+".csv")
                                }) { Text(type.uppercase()) }
                            }
                            val current = sections.firstOrNull { it.getString("title") == tab }
                            current?.getJSONArray("forms")?.objects()?.forEach { form ->
                                key(form.getString("action"),data.getInt("revision"),state.operation) { Command(form,model,data.getInt("revision")) }
                            }
                            val rows = current?.getJSONArray("rows")?.objects().orEmpty()
                            if (rows.isEmpty()) Text("No entries yet for this shop.",color = Muted)
                            rows.forEach { item ->
                                HorizontalDivider(color = Hairline)
                                Text(item.getString("label"),fontWeight = FontWeight.SemiBold)
                                Text(item.getString("message"),color = SecondaryInk)
                                item.optionalString("bill")?.let { id ->
                                    TextButton(enabled = !state.busy,onClick = { close(); model.show(id) }) { Text("Open bill ↗") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
