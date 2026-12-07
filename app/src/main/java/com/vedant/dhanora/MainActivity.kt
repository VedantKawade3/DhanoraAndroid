package com.vedant.dhanora

import androidx.compose.material3.NavigationBarItem
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.graphics.asImageBitmap
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.repeatOnLifecycle
import java.io.File
import java.text.NumberFormat
import java.util.Locale
import kotlinx.coroutines.delay
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = ViewModelProvider(this)[BillsModel::class.java]
        setContent {
            val bill = model.screen.detail?.getJSONObject("invoice")
            val pendingId = bill?.takeIf { it.optString("status") == "processing" }?.getString("id")
            LaunchedEffect(pendingId) {
                if (pendingId != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    var delayMillis = 1200L
                    repeat(6) {
                        delay(delayMillis)
                        if (model.screen.detail?.getJSONObject("invoice")?.optString("status") == "processing") model.show(pendingId)
                        delayMillis = (delayMillis * 2).coerceAtMost(8000L)
                    }
                }
            }
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF006950), onPrimary = Color.White,
                background = Color(0xFFFAF8F1), onBackground = Color(0xFF102F28),
                surface = Color(0xFFFFFDF7), onSurface = Color(0xFF102F28),
                surfaceVariant = Color(0xFFEDF2EA), onSurfaceVariant = Color(0xFF405449),
                secondaryContainer = Color(0xFFD9EEDF), onSecondaryContainer = Color(0xFF104637)
            )) {
                Workspace(model)
            }
        }
    }
}

private class Wording(context: Context, marathi: Boolean) {
    private val local = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
        setLocale(if (marathi) Locale.forLanguageTag("mr-IN") else Locale.ENGLISH)
    })
    operator fun invoke(id: Int, vararg arguments: Any): String = local.getString(id, *arguments)
}
private val rupee = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).apply {
    minimumFractionDigits = 0
    maximumFractionDigits = 2
}
private fun paise(value: Long) = "₹" + rupee.format(java.math.BigDecimal.valueOf(value, 2))
private fun statusResource(status: String) = when (status) {
    "paid" -> R.string.paid
    "held" -> R.string.held
    "blocked" -> R.string.blocked
    "rejected" -> R.string.rejected
    else -> R.string.processing
}
private fun reasonResource(code: String) = when (code) {
    "verified" -> R.string.verified
    "duplicate_invoice" -> R.string.duplicate_invoice
    "payee_changed" -> R.string.payee_changed
    "po_mismatch" -> R.string.po_mismatch
    "budget_exceeded" -> R.string.budget_exceeded
    "extraction_uncertain" -> R.string.extraction_uncertain
    "unverified_supplier" -> R.string.unverified_supplier
    "owner_approval_required" -> R.string.owner_approval_required
    "owner_rejected" -> R.string.owner_rejected
    "mandate_missing" -> R.string.mandate_missing
    "payment_unconfirmed" -> R.string.payment_unconfirmed
    "payment_failed" -> R.string.payment_failed
    "checks_pending" -> R.string.processing
    else -> null
}
private fun failureText(failure: Failure, words: Wording): String = when (failure.code) {
    "original_error" -> words(R.string.original_error)
    "upload_unknown" -> words(R.string.retry_upload)
    "network" -> words(R.string.network)
    "session_expired", "invalid_login", "unauthenticated", "missing_session", "forbidden" -> words(R.string.session_error)
    "invalid_endpoint" -> words(R.string.endpoint_error)
    "unsupported_media_type", "missing_file" -> words(R.string.file_error)
    "file_too_large" -> words(R.string.file_too_large)
    "stale_review" -> words(R.string.stale_review)
    "refresh_needed" -> words(R.string.refresh_needed)
    "local_unknown_document" -> words(R.string.local_unknown)
    "local_sample_order" -> words(R.string.local_order)
    else -> reasonResource(failure.code)?.let { words(it) } ?: failure.message.orEmpty().ifBlank { words(R.string.network) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Workspace(model: BillsModel) {
    val screen = model.screen
    val context = LocalContext.current
    val words = remember(context, model.marathi) { Wording(context, model.marathi) }
    var page by rememberSaveable { mutableStateOf("home") }
    val settings = page == "settings"
    val review = page == "review"
    val budget = page == "budget"
    val billsTab = page == "bills"
    val showSuppliers = page == "suppliers"
    var capture by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    var samples by rememberSaveable { mutableStateOf(false) }
    fun navigate(destination: String) {
        page = destination
        query = ""
        filter = ""
    }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraError by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(screen.failure, screen.connected) {
        if (screen.failure?.code == "session_expired") {
            capture = false
            navigate("settings")
        }
    }
    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.import(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = cameraPath
        if (ok && path != null) model.import(Uri.parse(path), camera = true)
        cameraPath = null
    }
    LaunchedEffect(screen.detail?.getJSONObject("invoice")?.optString("id")) {
        if (screen.detail != null) capture = false
    }
    BackHandler(capture || screen.detail != null || page != "home") {
        when {
            capture -> capture = false
            screen.detail != null -> model.closeDetail()
            else -> navigate("home")
        }
    }
    val atRoot = !capture && screen.detail == null
    Scaffold(bottomBar = {
        if (!capture) Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp)) {
            if (!settings) Button(onClick = { model.closeDetail(); capture = true }, enabled = !screen.busy, modifier = Modifier.fillMaxWidth()) {
                Text(words(if (screen.draft == null) R.string.add_bill else R.string.open_draft))
            }
            if (atRoot) androidx.compose.material3.NavigationBar(containerColor = MaterialTheme.colorScheme.surface,
                windowInsets = androidx.compose.foundation.layout.WindowInsets(0)) {
                val current = when { settings -> 3; showSuppliers -> 2; billsTab || review -> 1; else -> 0 }
                val tabs = listOf(R.string.home to R.drawable.nav_home, R.string.short_bills to R.drawable.nav_bills,
                    R.string.suppliers to R.drawable.nav_suppliers, R.string.settings to R.drawable.nav_settings)
                tabs.forEachIndexed { index, (label, icon) ->
                    NavigationBarItem(selected = current == index, onClick = {
                        navigate(listOf("home", "bills", "suppliers", "settings")[index])
                    }, label = { Text(words(label)) }, icon = {
                        androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(icon), contentDescription = null)
                    })
                }
            }
        }
    }) { padding ->
        val listState = androidx.compose.foundation.lazy.rememberLazyListState()
        LaunchedEffect(page, capture, screen.detail?.getJSONObject("invoice")?.optString("id")) { listState.scrollToItem(0) }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Dhanora", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text("Patil Kirana", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { model.language(!model.marathi) }) { Text(if (model.marathi) "English" else "मराठी") }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(words(if (screen.connected) R.string.connected else R.string.local), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    
                }
                if (screen.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                screen.failure?.let { Text(failureText(it, words), color = MaterialTheme.colorScheme.error) }
                if (cameraError) Text(words(R.string.camera_unavailable), color = MaterialTheme.colorScheme.error)
                if (settings) {
                    Text(words(R.string.settings), style = MaterialTheme.typography.headlineSmall)
                    ConnectionForm(model, words) { navigate("home") }
                }
            }
            if (settings) {
                item { HorizontalDivider() }
            } else if (capture) {
                item {
                    Text(words(R.string.add_bill), style = MaterialTheme.typography.headlineSmall)
                    TextButton(enabled = !screen.busy, onClick = { capture = false }) { Text(words(R.string.cancel)) }
                    Text(words(R.string.types))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        OutlinedButton(enabled = !screen.busy, onClick = {
                            document.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
                        }) { Text(words(R.string.choose)) }
                        OutlinedButton(enabled = !screen.busy, onClick = {
                            val folder = File(context.cacheDir, "camera").also { it.mkdirs() }
                            val image = File.createTempFile("bill-", ".jpg", folder)
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.documents", image)
                            cameraPath = uri.toString()
                            cameraError = runCatching { camera.launch(uri) }.isFailure
                        }) { Text(words(R.string.camera)) }
                    }
                    screen.draft?.let { draft ->
                        DraftPreview(draft, words)
                        TextButton(enabled = !screen.busy, onClick = {
                            model.openDraft { file, type ->
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.documents", file)
                                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW)
                                    .setDataAndType(uri, type).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
                            }
                        }) { Text(words(R.string.full_preview)) }
                        Text("Patil Kirana · " + words(if (screen.connected) R.string.connected else R.string.local))
                        Text(words(R.string.eligible))
                        Text(draft.name, fontWeight = FontWeight.SemiBold)
                        Button(enabled = !screen.busy, onClick = model::submit) { Text(words(R.string.submit)) }
                    }
                    if (!screen.connected) {
                        TextButton(onClick = { samples = !samples }) { Text(words(R.string.samples)) }
                        if (samples) Text(words(R.string.local_order))
                    }
                }
                if (!screen.connected && samples) {
                    items(listOf("01-grocery.jpg", "02-dairy.pdf", "03-duplicate.pdf", "04-changed-payee.pdf", "05-amount-difference.pdf", "06-budget.pdf")) { sample ->
                        TextButton(enabled = !screen.busy, onClick = { model.sample("samples/$sample") }) { Text(sample) }
                    }
                }
            } else if (screen.detail != null) {
                item { BillDetails(screen.detail, screen.dashboard, words, model) }
            } else if (showSuppliers) {
                item {
                    Text(words(R.string.suppliers), style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = { navigate("home") }) { Text(words(R.string.back)) }
                }
                items(screen.dashboard?.suppliers.orEmpty(), key = { it.getString("id") }) { supplier ->
                    Text(supplier.getString("name"), fontWeight = FontWeight.SemiBold)
                    Text(supplier.optString("maskedDestination"))
                    HorizontalDivider()
                }
            } else {
                item {
                    Text(words(when (page) {
                        "bills" -> R.string.bills
                        "review" -> R.string.review_queue
                        "budget" -> R.string.weekly_budget
                        else -> R.string.home
                    }), style = MaterialTheme.typography.headlineSmall)
                    if (page == "home" || budget) screen.dashboard?.budget?.let { BudgetCard(it, words) }
                    FlowRow {
                        if (page == "home") TextButton(onClick = { navigate("budget") }) { Text(words(R.string.weekly_budget)) }
                        if (page == "home" || billsTab) TextButton(onClick = { navigate("review") }) {
                            Text(words(R.string.review_queue) + " · " + screen.dashboard?.bills.orEmpty().count { it.optString("status") == "held" })
                        }
                        TextButton(enabled = !screen.busy, onClick = model::refresh) { Text(words(R.string.refresh)) }
                    }
                }
                val bills = screen.dashboard?.bills.orEmpty()
                if (page == "home") {
                    val held = bills.filter { it.optString("status") == "held" }
                    if (held.isNotEmpty()) {
                        item { Text(words(R.string.held), style = MaterialTheme.typography.titleMedium) }
                        items(held, key = { it.getString("id") }) { row -> BillRow(row, words, model) }
                    }
                    item { Text(words(R.string.recent), style = MaterialTheme.typography.titleMedium) }
                }
                if (!budget) {
                    item {
                        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text(words(R.string.search_bill)) }, modifier = Modifier.fillMaxWidth())
                        if (!review) FlowRow { listOf("", "held", "paid", "blocked", "processing", "rejected").forEach { value ->
                            TextButton(onClick = { filter = value }) { Text((if (value == filter) "✓ " else "") + words(if (value.isEmpty()) R.string.all else statusResource(value))) }
                        } }
                    }
                    val rows = bills.filter {
                        val status = it.optString("status")
                        (!review || status == "held") && (page != "home" || status != "held") &&
                            (filter.isEmpty() || status == filter) &&
                            (it.optString("supplierName") + " " + it.optString("invoiceNumber")).contains(query.trim(), ignoreCase = true)
                    }
                    if (rows.isEmpty() && !screen.busy) item { Text(words(R.string.no_matches)) }
                    items(rows, key = { it.getString("id") }) { row -> BillRow(row, words, model) }
                    if (screen.dashboard?.nextCursor != null) item {
                        OutlinedButton(enabled = !screen.busy, onClick = model::loadMore) { Text(words(R.string.more)) }
                    }
                }
            }
            item { Text(words(R.string.sandbox_only), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 18.dp)) }
        }
    }
}

@Composable
private fun BillRow(row: JSONObject, words: Wording, model: BillsModel) {
    Card(
        onClick = { model.show(row.getString("id")) },
        enabled = !model.screen.busy,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = if (row.optString("status") == "held") Color(0xFFFFF6DF) else Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFDCE1D8))
    ) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(row.optionalString("supplierName") ?: words(R.string.unknown), fontWeight = FontWeight.SemiBold)
            if (row.optString("status") == "held") {
                val expected = row.optionalLong("expectedPaise")
                val total = row.optionalLong("amountPaise")
                if (row.optString("reasonCode") == "po_mismatch" && expected != null && total != null && expected != total) {
                    Text(words(if (total > expected) R.string.over_order else R.string.under_order, paise(kotlin.math.abs(total - expected))))
                } else reasonResource(row.optString("reasonCode"))?.let { Text(words(it)) }
            }
            Text(listOfNotNull(row.optionalString("invoiceNumber"), row.optionalLong("amountPaise")?.let(::paise), words(statusResource(row.optString("status")))).joinToString(" · "))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionForm(model: BillsModel, words: Wording, close: () -> Unit) {
    var url by rememberSaveable { mutableStateOf(model.endpoint) }
    var token by remember { mutableStateOf("") }
    val connected = model.screen.connected
    LaunchedEffect(connected) { if (connected) token = "" }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text(words(R.string.endpoint)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text(words(R.string.bearer)) }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Button(enabled = !model.screen.busy, onClick = { model.connect(url, token) }) { Text(words(R.string.connect)) }
            if (connected) OutlinedButton(enabled = !model.screen.busy, onClick = { model.localMode(); close() }) { Text(words(R.string.sign_out)) }
        }
    }
}

internal fun budgetPeriod(start: String, endExclusive: String): String {
    val format = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
        isLenient = false
    }
    return runCatching {
        val end = requireNotNull(format.parse(endExclusive))
        "$start – " + format.format(java.util.Date(end.time - 86_400_000L))
    }.getOrDefault(start)
}

@Composable
private fun BudgetCard(budget: JSONObject, words: Wording) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF103E32), contentColor = Color(0xFFF4FBF6)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(words(R.string.remaining))
            Text(paise(budget.getLong("remainingPaise")), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(words(R.string.budget_paid, paise(budget.getLong("spentPaise")), paise(budget.getLong("limitPaise"))))
            val limit = budget.getLong("limitPaise")
            val usage = (budget.getLong("spentPaise").toDouble() / maxOf(1L, limit)).coerceIn(0.0, 1.0)
            LinearProgressIndicator(progress = { usage.toFloat() }, modifier = Modifier.fillMaxWidth())
            Text(words(R.string.percent_used, Math.round(usage * 100)))
            val period = remember(budget) { budgetPeriod(budget.optString("weekStart"), budget.optString("weekEndExclusive")) }
            Text("$period  ·  ${budget.optString("timezone")}", style = MaterialTheme.typography.bodySmall)
            Text(words(R.string.reserved, paise(budget.getLong("reservedPaise"))))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BillDetails(detail: JSONObject, dashboard: Dashboard?, words: Wording, model: BillsModel) {
    val context = LocalContext.current
    val bill = detail.getJSONObject("invoice")
    val id = bill.getString("id")
    val status = bill.getString("status")
    var downloadPath by rememberSaveable(id) { mutableStateOf<String?>(null) }
    val saveDocument = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        downloadPath?.let { path ->
            val file = File(path)
            val uri = result.data?.data
            if (result.resultCode == android.app.Activity.RESULT_OK && uri != null) model.saveCopy(file, uri)
            else file.delete()
        }
        downloadPath = null
    }
    var action by rememberSaveable(id, bill.optInt("version")) { mutableStateOf<String?>(null) }
    var expanded by rememberSaveable(id) { mutableStateOf(false) }
    var note by rememberSaveable(id) { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        TextButton(enabled = !model.screen.busy, onClick = model::closeDetail) { Text(words(R.string.back)) }
        Text(bill.optionalString("supplierName") ?: words(R.string.unknown), style = MaterialTheme.typography.headlineSmall)
        bill.optionalLong("amountPaise")?.let { Text(paise(it), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold) }
        if (status == "processing") OutlinedButton(enabled = !model.screen.busy, onClick = { model.show(id) }) { Text(words(R.string.refresh)) }
        if (status == "held") Text(words(R.string.no_payment))
        detail.optionalString("submittedDestination")?.let { Text(words(R.string.submitted_dest, it)) }
        Text(listOfNotNull(bill.optionalString("invoiceNumber"), words(statusResource(status))).joinToString(" · "), fontWeight = FontWeight.SemiBold)
        val reason = reasonResource(bill.optString("reasonCode"))?.let { words(it) }
        Text(if (model.marathi) reason ?: bill.optString("summary") else bill.optString("summary").ifBlank { reason.orEmpty() })
        detail.optJSONObject("purchaseOrder")?.let { Text(words(R.string.purchase_order, it.getString("id"), paise(it.getLong("expectedPaise")))) }
        dashboard?.suppliers?.find { it.getString("id") == bill.optionalString("supplierId") }?.let {
            Text(words(R.string.verified_payee, it.getString("maskedDestination")))
        }
        detail.optionalString("sandboxPaymentId")?.let { Text(words(R.string.receipt, it)) }
        if (detail.optBoolean("hasSourceDocument")) OutlinedButton(enabled = !model.screen.busy, onClick = {
            model.openOriginal(id) { file, type ->
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.documents", file)
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW)
                    .setDataAndType(uri, type).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
        }) { Text(words(R.string.original)) }
        if (detail.optBoolean("hasSourceDocument")) TextButton(enabled = !model.screen.busy, onClick = {
            model.openOriginal(id) { file, type ->
                downloadPath = file.path
                val extension = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "bin"
                val filename = (bill.optionalString("invoiceNumber") ?: id).replace(Regex("""[^\p{L}\p{N}._-]"""), "_")
                saveDocument.launch(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType(type)
                    .putExtra(android.content.Intent.EXTRA_TITLE, "$filename.$extension"))
            }
        }) { Text(words(R.string.save_original)) }
        detail.optionalString("duplicateOfId")?.let { duplicate ->
            TextButton(enabled = !model.screen.busy, onClick = { model.show(duplicate) }) { Text(words(R.string.earlier)) }
        }
        if (status == "held") {
            OutlinedTextField(value = note, onValueChange = { if (it.length <= 400) note = it }, label = { Text(words(R.string.review_note)) }, modifier = Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                if (model.screen.connected && bill.optString("reasonCode") == "owner_approval_required") {
                    Button(enabled = !model.screen.busy, onClick = { action = "approve" }) { Text(words(R.string.approve)) }
                }
                OutlinedButton(enabled = !model.screen.busy, onClick = { action = "reject" }) { Text(words(R.string.reject)) }
            }
        }
        action?.let { choice ->
            val label = words(if (choice == "approve") R.string.approve else R.string.reject)
            AlertDialog(onDismissRequest = { action = null }, title = { Text(label) }, text = {
                Text(listOfNotNull(bill.optionalString("supplierName"), bill.optionalString("invoiceNumber"), bill.optionalLong("amountPaise")?.let(::paise), words(if (choice == "approve") R.string.approve_info else R.string.reject_info)).joinToString(" · "))
            }, confirmButton = { Button(onClick = { action = null; model.review(choice, note) }) { Text(label) } },
            dismissButton = { TextButton(onClick = { action = null }) { Text(words(R.string.keep)) } })
        }
        TextButton(onClick = { expanded = !expanded }) { Text(words(R.string.checks) + " / " + words(R.string.audit)) }
        if (!expanded) return@Column
        if (model.marathi) Text(words(R.string.evidence_fallback), style = MaterialTheme.typography.bodySmall)
        Text(words(R.string.checks), style = MaterialTheme.typography.titleMedium)
        detail.getJSONArray("checks").objects().forEach { check ->
            val localized = evidenceMr[check.optString("code")]
            val outcome = evidenceMr[check.optString("outcome")]
            Text(if (model.marathi && localized != null && outcome != null) "$localized · $outcome" else check.optString("outcome") + " · " + check.getString("explanation"), style = MaterialTheme.typography.bodyMedium)
        }
        Text(words(R.string.audit), style = MaterialTheme.typography.titleMedium)
        detail.getJSONArray("audit").objects().forEach {
            val event = if (model.marathi) evidenceMr[it.optString("code")] ?: it.getString("message") else it.getString("message")
            Text("$event · ${it.getString("actor")}", style = MaterialTheme.typography.bodyMedium)
            Text(shopTime(it.getString("at"), model.marathi), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DraftPreview(draft: Draft, words: Wording) {
    val bitmap by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, draft.key) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                if (draft.mime == "application/pdf") {
                    android.os.ParcelFileDescriptor.open(draft.file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                        android.graphics.pdf.PdfRenderer(fd).use { pdf ->
                            pdf.openPage(0).use { page ->
                                val scale = 800f / maxOf(page.width, page.height, 1)
                                android.graphics.Bitmap.createBitmap(maxOf(1,(page.width*scale).toInt()), maxOf(1,(page.height*scale).toInt()), android.graphics.Bitmap.Config.ARGB_8888).also {
                                    it.eraseColor(android.graphics.Color.WHITE)
                                    page.render(it, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                }
                            }
                        }
                    }
                } else {
                    val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(draft.file.path, options)
                    options.inSampleSize = Integer.highestOneBit(maxOf(1,maxOf(options.outWidth, options.outHeight)/800))
                    options.inJustDecodeBounds = false
                    android.graphics.BitmapFactory.decodeFile(draft.file.path, options)
                }
            }.getOrNull()
        }
    }
    bitmap?.let { Image(it.asImageBitmap(), words(R.string.preview), Modifier.fillMaxWidth().height(200.dp)) }
}

private fun shopTime(timestamp: String, marathi: Boolean): String = runCatching {
    val pattern = if (timestamp.contains('.')) "yyyy-MM-dd'T'HH:mm:ss.SSSX" else "yyyy-MM-dd'T'HH:mm:ssX"
    val date = requireNotNull(java.text.SimpleDateFormat(pattern, Locale.ROOT).parse(timestamp))
    java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT,
        if (marathi) Locale.forLanguageTag("mr-IN") else Locale.forLanguageTag("en-IN")).apply {
        timeZone = java.util.TimeZone.getTimeZone("Asia/Kolkata")
    }.format(date) + " IST"
}.getOrDefault(timestamp)

private val evidenceMr = mapOf(
    "extraction" to "बिलातील माहिती",
    "supplier" to "पुरवठादार",
    "duplicate" to "दुबार बिल",
    "destination" to "बँक खाते",
    "purchase_order" to "खरेदी आदेश",
    "permission" to "देयकाची परवानगी",
    "budget" to "साप्ताहिक शिल्लक",
    "skipped" to "तपासले नाही",
    "hold" to "तपासणी आवश्यक",
    "block" to "थांबवले",
    "received" to "बिल मिळाले",
    "fields_extracted" to "बिलातील माहिती वाचली",
    "budget_reserved" to "रक्कम राखीव ठेवली",
    "payment_confirmed" to "देयकाची पुष्टी झाली",
    "duplicate_invoice" to "दुबार बिल आढळले",
    "payee_changed" to "खाते जुळले नाही",
    "po_mismatch" to "खरेदी आदेश जुळला नाही",
    "budget_exceeded" to "साप्ताहिक मर्यादा ओलांडली",
    "pass" to "पडताळले",
)
