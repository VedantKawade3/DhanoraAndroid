package com.vedant.dhanora

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.util.Locale
import org.json.JSONObject

@Composable
private fun WorkspaceModal(
    bottomSheet: Boolean,
    busy: Boolean,
    onClose: () -> Unit,
    content: @Composable (dismiss: () -> Unit, controlsEnabled: Boolean) -> Unit
) {
    val visibility = remember { MutableTransitionState(false).apply { targetState = true } }
    val close by rememberUpdatedState(onClose)
    val dismiss: () -> Unit = { if (!busy) visibility.targetState = false }
    LaunchedEffect(visibility.isIdle, visibility.targetState, busy) {
        if (visibility.isIdle && !visibility.targetState && !busy) close()
    }
    val enter = if (bottomSheet) slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it }
        else scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = .96f)
    val exit = if (bottomSheet) slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it }
        else scaleOut(tween(160), targetScale = .96f)

    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = !bottomSheet)
    ) {
        AnimatedVisibility(visibility, enter = enter + fadeIn(tween(180)), exit = exit + fadeOut(tween(160))) {
            content(dismiss, !busy && visibility.targetState)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UploadDialog(
    draft: Draft?, words: Wording, connected: Boolean, paused: Boolean, busy: Boolean, submitting: Boolean, failure: String?,
    close: () -> Unit, choose: () -> Unit, takePhoto: () -> Unit, sample: (String) -> Unit,
    openDraft: () -> Unit, inbox: ((Boolean) -> Unit)?, queued: Boolean, submit: () -> Unit
) {
    var samples by rememberSaveable { mutableStateOf(false) }
    WorkspaceModal(bottomSheet = false, busy = busy, onClose = close) { dismiss, controlsEnabled ->
        Surface(
            Modifier.widthIn(max = 560.dp).fillMaxWidth(.94f).animateContentSize(tween(220)),
            shape = RoundedCornerShape(16.dp), color = Color.White, tonalElevation = 0.dp,
            border = BorderStroke(1.dp, Color.White)
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    AnimatedContent(
                        targetState = submitting,
                        modifier = Modifier.weight(1f),
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) },
                        label = "Upload phase"
                    ) { checking ->
                        Column {
                            Text(words(if (checking) R.string.checking else R.string.add_bill), style = MaterialTheme.typography.headlineSmall)
                            if (checking) Text(words(R.string.checking_subtitle), color = SecondaryInk, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    CloseButton(words, controlsEnabled, dismiss)
                }
                if (failure != null) FailureBanner(failure)
                if (paused) Text(if (words.marathi) "नवीन पेमेंट थांबवले आहेत" else "New payments paused", color = Amber)
                if (draft == null) {
                    val shape = RoundedCornerShape(10.dp)
                    Column(
                        Modifier.fillMaxWidth().clip(shape).background(Mist)
                            .border(1.dp, Jade.copy(alpha = .3f), shape)
                            .clickable(enabled = controlsEnabled, role = Role.Button, onClick = choose).heightIn(min = 180.dp).padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
                    ) {
                        Box(Modifier.size(48.dp).background(Leaf, CircleShape), contentAlignment = Alignment.Center) {
                            WebIcon(R.drawable.nav_upload, Jade)
                        }
                        Text(words(R.string.choose), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                        Text(words(R.string.types), color = SecondaryInk, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    }
                } else {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Mist).padding(10.dp)) {
                        key(draft.key) { DraftPreview(draft, words) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(draft.name, fontWeight = FontWeight.SemiBold)
                            Text("${((draft.file.length() + 512) / 1024).coerceAtLeast(1)} KB", style = MaterialTheme.typography.labelMedium, color = Muted)
                        }
                        if (!submitting) TextButton(onClick = choose, enabled = controlsEnabled) { Text(words(R.string.replace_file)) }
                    }
                    if (submitting) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        Text(words(R.string.checks), style = MaterialTheme.typography.titleMedium)
                        CheckTrail(listOf("run", "wait", "wait", "wait", "wait", "wait", "wait"), Modifier.fillMaxWidth(), 6)
                    } else {
                        TextButton(onClick = openDraft, enabled = controlsEnabled) { Text(words(R.string.full_preview)) }
                        Text(words(R.string.eligible), style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                    }
                }
                if (!submitting) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled = controlsEnabled, onClick = takePhoto, shape = RoundedCornerShape(10.dp)) { Text(words(R.string.camera)) }
                        if (!connected) TextButton(enabled = controlsEnabled, onClick = { samples = !samples }) { Text(words(R.string.samples)) }
                    }
                    AnimatedVisibility(samples && !connected) {
                        Column {
                            Text(words(R.string.local_order), style = MaterialTheme.typography.bodySmall)
                            listOf("01-grocery.jpg", "02-dairy.pdf", "03-duplicate.pdf", "04-changed-payee.pdf", "05-amount-difference.pdf", "06-budget.pdf").forEach { file ->
                                TextButton(enabled = controlsEnabled, onClick = { samples = false; sample("samples/$file") }) { Text(file) }
                            }
                        }
                    }
                    if (draft != null && inbox != null) {
                        Text(if (queued) "Waiting for the review inbox. Keep this app open and reconnect. No automatic approval."
                            else "Queue for review to retry on reconnect while this app is open.", color = SecondaryInk)
                        OutlinedButton(onClick = { inbox(!queued) }, enabled = controlsEnabled && (queued || !paused)) {
                            Text(if (queued) "Cancel retry" else "Queue for review")
                        }
                    }
                    if (draft != null && !queued) {
                        Button(
                            enabled = controlsEnabled && !paused, onClick = submit, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Ink), shape = RoundedCornerShape(10.dp)
                        ) {
                            WebIcon(R.drawable.nav_upload, Color.White, 17)
                            Text(words(R.string.submit), modifier = Modifier.padding(start = 8.dp))
                        }
                    }
                    HorizontalDivider(color = Hairline)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        WebIcon(R.drawable.nav_shield, Muted, 16)
                        Text(words(R.string.sandbox_only), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloseButton(words: Wording, enabled: Boolean, close: () -> Unit) {
    IconButton(onClick = close, enabled = enabled, modifier = Modifier.background(Glass, CircleShape).border(1.dp, Hairline, CircleShape)) {
        Icon(painterResource(R.drawable.nav_close), contentDescription = words(R.string.cancel), modifier = Modifier.size(18.dp), tint = SecondaryInk)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BillDetails(detail: JSONObject, dashboard: Dashboard?, words: Wording, model: BillsModel, failure: String?) {
    val context = LocalContext.current
    val bill = detail.getJSONObject("invoice")
    val id = bill.getString("id")
    val status = bill.getString("status")
    val reason = bill.optString("reasonCode")
    val amount = bill.optionalLong("amountPaise")
    val supplier = bill.optionalString("supplierName") ?: words(R.string.unknown)
    val destination = dashboard?.suppliers?.find { it.getString("id") == bill.optionalString("supplierId") }?.optionalString("maskedDestination")
    val busy = model.screen.busy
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
    val scroll = key(id) { rememberScrollState() }

    WorkspaceModal(bottomSheet = true, busy = busy, onClose = model::closeDetail) { dismiss, controlsEnabled ->
        Box(Modifier.fillMaxSize().imePadding().statusBarsPadding().navigationBarsPadding()) {
            Surface(Modifier.fillMaxSize(), color = Mist) {
                Column {
                    Row(Modifier.fillMaxWidth().background(Color.White).height(64.dp).padding(horizontal = 18.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        TextButton(enabled = controlsEnabled, onClick = dismiss) {
                            WebIcon(R.drawable.nav_back, Ink, 18)
                            Text(words(R.string.short_bills), Modifier.padding(start = 6.dp), color = Ink)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            BrandMark(Modifier.size(29.dp))
                            Text("Dhanora", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    HorizontalDivider(color = Hairline)
                    Column(
                        Modifier.weight(1f).verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 20.dp)
                            .background(Color.White, RoundedCornerShape(12.dp))
                            .border(1.dp, Hairline, RoundedCornerShape(12.dp))
                            .padding(horizontal = 19.dp, vertical = 23.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusChip(status, words(statusResource(status)))
                            Text(bill.optionalString("invoiceNumber")?.let { words(R.string.bill_reference, it) } ?: id.take(8),
                                style = MaterialTheme.typography.labelMedium, color = Muted, modifier = Modifier.weight(1f))
                        }
                        Column {
                            Text(supplier, style = MaterialTheme.typography.headlineSmall)
                            Money(amount, 40)
                        }
                        if (failure != null) FailureBanner(failure)
                        if (model.screen.shop?.paused == true && status == "held") {
                            Text(if (model.marathi) "नवीन पेमेंट थांबवले आहेत" else "New payments paused. You can still reject this bill.", color = Amber)
                        }
                        DecisionCallout(bill, supplier, words, model.marathi)
                        detail.optJSONArray("agents")?.let { agents ->
                            Text(if (model.marathi) "एजंट तपासणी" else "Agent checks", style = MaterialTheme.typography.titleMedium)
                            agents.objects().forEach { item ->
                                Text(item.getString("agent")+" · "+item.getString("message"), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        detail.optJSONObject("investigation")?.let { investigation ->
                            Text(words(R.string.invoice_investigation), style = MaterialTheme.typography.titleMedium)
                            val steps = investigation.getJSONArray("steps")
                            for (index in 0 until steps.length()) Text(steps.getString(index), style = MaterialTheme.typography.bodySmall)
                            investigation.getJSONArray("evidence").objects().forEach { item ->
                                Text(item.getString("field") + " · " + item.getString("quote"), style = MaterialTheme.typography.bodySmall)
                            }
                            investigation.optionalString("question")?.takeIf { status == "held" }?.let { question ->
                                Text(if (model.marathi) investigation.optionalString("questionMr") ?: question else question)
                                if (investigation.optionalString("answerField") != null) {
                                    var answer by rememberSaveable(id, bill.optInt("version")) { mutableStateOf("") }
                                    OutlinedTextField(answer, { if (it.length <= 100) answer = it }, label = { Text(words(R.string.printed_answer)) })
                                    Button(enabled = controlsEnabled && model.screen.shop?.paused != true && answer.isNotBlank(), onClick = { model.review("clarify", answer.trim()) }) {
                                        Text(words(R.string.check_answer))
                                    }
                                }
                            }
                        }
                        if (status == "processing") OutlinedButton(onClick = { model.show(id) }, enabled = controlsEnabled) { Text(words(R.string.refresh)) }
                        if (reason == "payee_changed") {
                            AccountTile(words(R.string.on_bill), detail.optionalString("submittedDestination"), warning = true)
                            Text("≠", color = Amber, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally))
                            AccountTile(words(R.string.verified_account), destination)
                        } else if (status == "paid" && destination != null) {
                            AccountTile(words(R.string.verified_account), destination)
                        }

                        val purchaseOrder = detail.optJSONObject("purchaseOrder")
                        val orderAmount = purchaseOrder?.optionalLong("expectedPaise")
                        if (reason == "po_mismatch" && orderAmount != null && amount != null) {
                            AmountComparison(words, words(R.string.order_amount), orderAmount, amount)
                        }
                        if (reason == "budget_exceeded" && amount != null) {
                            dashboard?.budget?.optionalLong("remainingPaise")?.let { left ->
                                AmountComparison(words, words(R.string.left_week), left, amount, overBudget = true)
                            }
                        }

                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (purchaseOrder != null) {
                                Metadata(words(R.string.order_label), purchaseOrder.getString("id"))
                                if (orderAmount != null) Metadata(words(R.string.order_amount), paise(orderAmount))
                            }
                            if (detail.optBoolean("hasSourceDocument")) {
                                OutlinedButton(enabled = controlsEnabled, onClick = { model.openOriginal(id) { file, type -> openDocument(context, file, type) } }) {
                                    WebIcon(R.drawable.nav_download, size = 16)
                                    Text(words(R.string.original), modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                            if (model.screen.connected && detail.optBoolean("hasEvidenceImage")) {
                                OutlinedButton(enabled = controlsEnabled, onClick = {
                                    model.openEvidence(id) { file, type -> openDocument(context, file, type) }
                                }) { Text(if (model.marathi) "बिलावर पुरावे पहा" else "View highlighted evidence") }
                            }
                            detail.optionalString("duplicateOfId")?.let { earlier ->
                                OutlinedButton(enabled = controlsEnabled, onClick = { model.show(earlier) }) { Text(words(R.string.earlier)) }
                            }
                        }
                        detail.optionalString("sandboxPaymentId")?.let { receipt ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { Metadata(words(R.string.receipt_label), receipt) }
                                IconButton(enabled = controlsEnabled, onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText(words(R.string.receipt_label), receipt))
                                }) { Icon(painterResource(R.drawable.nav_copy), words(R.string.copy_receipt)) }
                            }
                        }
                        HorizontalDivider(color = Hairline)
                        val checks = detail.getJSONArray("checks").objects()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(words(R.string.checks), style = MaterialTheme.typography.titleMedium)
                            CheckTrail(checks.map { it.optString("outcome") }.ifEmpty { invoiceTrail(bill) }, Modifier.weight(1f), 6)
                            val complete = checks.count { it.optString("outcome") == "pass" }
                            val stop = checks.indexOfFirst { it.optString("outcome") in listOf("hold", "block") }
                            val countLabel = if (stop < 0) words(R.string.checked_count, complete, 7)
                                else words(if (checks[stop].optString("outcome") == "hold") R.string.held_at else R.string.blocked_at, stop + 1, 7)
                            Text(countLabel, color = if (stop < 0) Muted else if (status == "held") Amber else Red,
                                style = MaterialTheme.typography.labelMedium, modifier = Modifier.widthIn(max = 70.dp))
                        }
                        CheckSteps(checks, words, model.marathi)
                        if (detail.optBoolean("hasSourceDocument")) {
                            TextButton(enabled = controlsEnabled, onClick = {
                                model.openOriginal(id) { file, type ->
                                    downloadPath = file.path
                                    val extension = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "bin"
                                    val filename = (bill.optionalString("invoiceNumber") ?: id).replace(Regex("""[^\p{L}\p{N}._-]"""), "_")
                                    saveDocument.launch(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                                        .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType(type)
                                        .putExtra(android.content.Intent.EXTRA_TITLE, "$filename.$extension"))
                                }
                            }) { Text(words(R.string.save_original)) }
                        }
                        HorizontalDivider(color = Hairline)
                        val audit = detail.getJSONArray("audit").objects()
                        TextButton(enabled = controlsEnabled, onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                            WebIcon(R.drawable.nav_clock, size = 16)
                            Text(words(R.string.audit), modifier = Modifier.weight(1f).padding(start = 8.dp))
                            Text("${audit.size} ${if (expanded) "▴" else "▾"}")
                        }
                        AnimatedVisibility(expanded, enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                            exit = shrinkVertically(tween(160)) + fadeOut(tween(160))) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                audit.asReversed().forEach { event ->
                                    val explanation = if (model.marathi) evidenceMr[event.optString("code")] ?: event.getString("message") else event.getString("message")
                                    Column {
                                        Text("$explanation · ${event.getString("actor")}", style = MaterialTheme.typography.bodySmall)
                                        Text(shopTime(event.getString("at"), model.marathi), style = MaterialTheme.typography.labelMedium, color = Muted)
                                    }
                                }
                            }
                        }
                    }
                    if (status == "held" && (!model.screen.connected || model.screen.shops?.role in listOf("admin","owner"))) ReviewFooter(words, supplier, amount?.minus(bill.optLong("paidPaise")), note, { note = it }, action, { action = it }, !controlsEnabled,
                        model.screen.connected && model.screen.shop?.paused != true && reason == "owner_approval_required", bill.optLong("paidPaise") == 0L, model::review)
                }
            }
        }
    }
}

@Composable
private fun DecisionCallout(bill: JSONObject, supplier: String, words: Wording, marathi: Boolean) {
    val status = bill.optString("status")
    val reason = bill.optString("reasonCode")
    val (icon, color, prefix) = when (status) {
        "held" -> Triple(R.drawable.nav_pause, Amber, words(R.string.no_payment))
        "processing" -> Triple(R.drawable.nav_clock, Jade, words(R.string.processing))
        "paid" -> Triple(R.drawable.nav_check, Green, words(R.string.paid))
        else -> Triple(R.drawable.nav_close, Red, words(statusResource(status)))
    }
    val explanation = when {
        reason == "payee_changed" -> words(R.string.changed_explanation, supplier)
        marathi -> reasonResource(reason)?.let { words(it) } ?: bill.optString("summary")
        else -> bill.optString("summary")
    }
    Row(Modifier.fillMaxWidth().background(color.copy(alpha = .08f), RoundedCornerShape(12.dp)).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        WebIcon(icon, color, 16)
        Text(androidx.compose.ui.text.buildAnnotatedString {
            pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold))
            append("$prefix. ")
            pop()
            append(explanation)
        }, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun AccountTile(label: String, value: String?, warning: Boolean = false) {
    val shape = RoundedCornerShape(18.dp)
    Column(Modifier.fillMaxWidth().background(if (warning) Color(0xFFFFFBF3) else Glass, shape)
        .border(1.dp, if (warning) Color(0xFFE39A2D) else Hairline, shape).padding(horizontal = 15.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(value ?: "—", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            if (!warning && value != null) WebIcon(R.drawable.nav_check, Jade, 17)
        }
    }
}

@Composable
private fun AmountComparison(words: Wording, reference: String, expected: Long, actual: Long, overBudget: Boolean = false) {
    val max = maxOf(1L, expected, actual).toFloat()
    Column(Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(14.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(reference); Money(expected) }
        RatioBar(expected / max, extra = if (overBudget && actual > expected) Red else null)
        if (!overBudget) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text(words(R.string.this_bill)); Money(actual) }
            if (actual > expected) RatioBar(expected / max, extra = Color(0xFFE39A2D))
            else RatioBar(actual / max)
        }
        val difference = actual - expected
        if (difference != 0L) {
            val label = when {
                overBudget && difference > 0 -> R.string.over_budget_amount
                overBudget -> R.string.currently_under_budget
                difference > 0 -> R.string.over_order
                else -> R.string.under_order
            }
            Text(words(label, paise(kotlin.math.abs(difference))), color = if (overBudget) Red else Amber, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun Metadata(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun CheckSteps(checks: List<JSONObject>, words: Wording, marathi: Boolean) {
    val labels = mapOf("extraction" to R.string.check_extraction, "supplier" to R.string.suppliers,
        "duplicate" to R.string.check_duplicate, "destination" to R.string.verified_account,
        "purchase_order" to R.string.order_label, "permission" to R.string.check_permission, "budget" to R.string.weekly_budget)
    checks.filter { it.optString("outcome") != "skipped" }.forEach { check ->
        val code = check.optString("code")
        val outcome = check.optString("outcome")
        val color = when (outcome) { "pass" -> Green; "hold" -> Amber; else -> Red }
        val icon = when (outcome) { "pass" -> R.drawable.nav_check; "hold" -> R.drawable.nav_pause; else -> R.drawable.nav_close }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(24.dp).background(color.copy(alpha = .13f), CircleShape), contentAlignment = Alignment.Center) {
                WebIcon(icon, color, 15)
            }
            Column {
                Text(labels[code]?.let { words(it) } ?: code, fontWeight = FontWeight.SemiBold)
                Text(if (marathi) evidenceMr[outcome] ?: check.optString("explanation") else check.optString("explanation"),
                    style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
            }
        }
    }
    val skipped = checks.count { it.optString("outcome") == "skipped" }
    if (skipped > 0) Text(words.quantity(R.plurals.checks_skipped, skipped), color = Muted, style = MaterialTheme.typography.bodySmall)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewFooter(
    words: Wording, supplier: String, amount: Long?, note: String, changeNote: (String) -> Unit,
    action: String?, choose: (String?) -> Unit, busy: Boolean, canApprove: Boolean, canReject: Boolean, review: (String, String) -> Unit
) {
    Column(Modifier.fillMaxWidth().background(Color.White).animateContentSize(tween(200))) {
        HorizontalDivider(color = Hairline)
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (action == null) {
                Text(words(R.string.review_note), style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
                OutlinedTextField(note, { if (it.length <= 400) changeNote(it) }, modifier = Modifier.fillMaxWidth().heightIn(min = 74.dp),
                    placeholder = { Text(words(R.string.note_hint)) }, maxLines = 3,
                    shape = RoundedCornerShape(14.dp), colors = glassFieldColors())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                    if (!canApprove && canReject) Text(words(R.string.reject_footer), color = Muted, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.widthIn(max = 185.dp).padding(top = 7.dp))
                    if (canApprove) Button(onClick = { choose("approve") }, enabled = !busy) { Text(words(R.string.approve)) }
                    if (canReject) OutlinedButton(onClick = { choose("reject") }, enabled = !busy,
                        border = BorderStroke(1.dp, Red.copy(alpha = .28f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Red)) {
                        WebIcon(R.drawable.nav_close, Red, 16)
                        Text(words(R.string.reject), modifier = Modifier.padding(start = 6.dp))
                    }
                }
            } else {
                val approve = action == "approve"
                val label = words(if (approve) R.string.approve else R.string.reject)
                Text("$label · $supplier ${amount?.let(::paise).orEmpty()}")
                Text(words(if (approve) R.string.approve_info else R.string.reject_info), color = SecondaryInk)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    OutlinedButton(onClick = { choose(null) }, enabled = !busy) { Text(words(R.string.cancel)) }
                    Button(onClick = { choose(null); review(action, note) }, enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = if (approve) Jade else Red)) { Text(label) }
                }
            }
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
