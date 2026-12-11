package com.vedant.dhanora

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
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
                primary = Jade, onPrimary = Color.White, background = Mist, onBackground = Ink,
                surface = Mist, onSurface = Ink, error = Red, onSurfaceVariant = SecondaryInk
            ), typography = workspaceTypography()) {
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Ink) {
                    var logoSettled by remember { mutableStateOf(false) }
                    var showBrand by remember { mutableStateOf(savedInstanceState == null) }
                    val hasLoaded = model.screen.dashboard != null || model.screen.failure != null
                    LaunchedEffect(logoSettled, hasLoaded) {
                        if (logoSettled && hasLoaded) showBrand = false
                    }
                    AnimatedContent(
                        targetState = showBrand,
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(160)) },
                        label = "Launch workspace"
                    ) { showingLogo ->
                        if (showingLogo) BrandLaunch { logoSettled = true }
                        else Workspace(model)
                    }
                }
            }
        }
    }
}

internal class Wording(context: Context, marathi: Boolean) {
    private val local = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
        setLocale(if (marathi) Locale.forLanguageTag("mr-IN") else Locale.ENGLISH)
    })
    operator fun invoke(id: Int, vararg arguments: Any): String = local.getString(id, *arguments)
    fun quantity(id: Int, count: Int): String = local.resources.getQuantityString(id, count, count)
}
private val rupee = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN")).apply {
    minimumFractionDigits = 0
    maximumFractionDigits = 2
}
internal fun paise(value: Long) = "₹" + rupee.format(java.math.BigDecimal.valueOf(value, 2))
internal fun statusResource(status: String) = when (status) {
    "paid" -> R.string.paid
    "held" -> R.string.held
    "blocked" -> R.string.blocked
    "rejected" -> R.string.rejected
    else -> R.string.processing
}
internal fun reasonResource(code: String) = when (code) {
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
    var capture by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("") }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraError by rememberSaveable { mutableStateOf(false) }
    var submitting by rememberSaveable { mutableStateOf(false) }

    fun navigate(destination: String) {
        page = destination
        query = ""
        filter = ""
    }

    LaunchedEffect(screen.failure) {
        if (screen.failure?.code == "session_expired") {
            capture = false
            navigate("settings")
        }
    }
    LaunchedEffect(screen.detail, screen.busy) {
        if (screen.detail != null) capture = false
        if (!screen.busy) submitting = false
    }

    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.import(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val path = cameraPath
        if (ok && path != null) model.import(Uri.parse(path), camera = true)
        cameraPath = null
    }

    BackHandler(page != "home" && !capture && screen.detail == null) { navigate("home") }
    val bills = screen.dashboard?.bills.orEmpty()
    val held = bills.filter { it.optString("status") == "held" }
    val mode = words(if (screen.connected) R.string.shop_sandbox else R.string.local)
    val failure = screen.failure?.let { failureText(it, words) }

    Box(Modifier.fillMaxSize().background(Mist).background(Brush.radialGradient(
        listOf(Jade.copy(alpha = .07f), Color.Transparent), center = Offset.Zero, radius = 720f
    ))) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 35 }) togetherWith fadeOut(tween(110))
            },
            label = "Workspace destination"
        ) { destination ->
            val title = words(when (destination) {
                "bills" -> R.string.bills
                "review" -> R.string.review_queue
                "budget" -> R.string.weekly_budget
                "suppliers" -> R.string.suppliers
                "settings" -> R.string.settings
                else -> R.string.workspace_title
            })
            LazyColumn(
                state = rememberLazyListState(),
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 134.dp)
            ) {
                item {
                    Column(Modifier.padding(bottom = 22.dp)) {
                        ShopHeader(mode, model.marathi, model::language)
                        Spacer(Modifier.height(16.dp))
                        Text(title, style = MaterialTheme.typography.headlineLarge)
                        if (destination == "home" || destination == "budget") {
                            screen.dashboard?.budget?.let { value ->
                                val period = budgetPeriod(value.optString("weekStart"), value.optString("weekEndExclusive"), model.marathi)
                                Text(period, color = SecondaryInk, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                            }
                        }
                        if (destination == "review") Text(words(R.string.review_blurb), color = SecondaryInk, style = MaterialTheme.typography.bodySmall)
                        if (destination != "settings") Text(words(R.string.sandbox_only), color = Muted, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(top = 8.dp))
                        AnimatedVisibility(screen.busy && !capture && screen.detail == null) {
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                        if (!capture && screen.detail == null && failure != null) FailureBanner(failure)
                    }
                }
                when (destination) {
                    "settings" -> item {
                        WorkspaceSurface {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                ShopHeader(mode, model.marathi, model::language)
                                Text(words(R.string.sandbox_only), color = SecondaryInk, style = MaterialTheme.typography.bodySmall)
                                ConnectionForm(model, words)
                            }
                        }
                    }
                    "suppliers" -> item {
                        WorkspaceSurface {
                            Column(Modifier.padding(horizontal = 14.dp, vertical = 16.dp)) {
                                Text(words(R.string.suppliers), style = MaterialTheme.typography.headlineSmall)
                                screen.dashboard?.suppliers.orEmpty().sortedBy { it.optString("name") }.forEach { supplier ->
                                    HorizontalDivider(Modifier.padding(top = 8.dp), color = Hairline)
                                    val name = supplier.getString("name")
                                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Avatar(name)
                                        Text(name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                        if (supplier.optBoolean("verified")) WebIcon(R.drawable.nav_shield, Jade, 16)
                                        Text(supplier.optString("maskedDestination"), color = SecondaryInk, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (destination == "home" || destination == "budget") item {
                            screen.dashboard?.budget?.let { value ->
                                Box(Modifier.padding(bottom = 18.dp)) { BudgetCard(value, words) }
                            }
                        }
                        if (destination == "budget") item {
                            screen.dashboard?.budget?.let { value ->
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    listOf(R.string.spent_week to "spentPaise", R.string.reserved_label to "reservedPaise",
                                        R.string.weekly_budget to "limitPaise").forEach { (label, id) ->
                                        WorkspaceSurface(Modifier.fillMaxWidth(), radius = 22) {
                                            Column(Modifier.padding(20.dp)) {
                                                Text(words(label), color = SecondaryInk)
                                                Money(value.getLong(id), 40)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (destination == "home") item {
                            Box(Modifier.padding(bottom = 18.dp)) {
                                NeedsDecision(held, words, screen.busy, { navigate("review") }, model::show)
                            }
                        }
                        if (destination != "budget") {
                            val source = when (destination) {
                                "review" -> held
                                else -> bills
                            }
                            val visible = source.filter { bill ->
                                val status = bill.optString("status")
                                (filter.isEmpty() || status == filter || filter == "blocked" && status == "rejected") &&
                                    listOf(bill.optString("supplierName"), bill.optString("invoiceNumber"), bill.optString("id"))
                                        .joinToString(" ").contains(query.trim(), ignoreCase = true)
                            }
                            billsPanel(
                                words(if (destination == "home") R.string.recent else if (destination == "review") R.string.review_queue else R.string.bills),
                                bills, visible, words, query, { query = it }, filter, { filter = it }, destination == "review",
                                screen.busy, screen.dashboard?.nextCursor != null, model::loadMore, model::refresh, model::show
                            )
                            if (destination == "home") item {
                                TextButton(onClick = { navigate("budget") }) { Text(words(R.string.weekly_budget)) }
                            }
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)) {
            WorkspaceDock(
                when (page) { "review" -> "bills"; "budget" -> "home"; else -> page },
                words, screen.busy, ::navigate
            ) { capture = true }
        }
    }

    if (capture && screen.detail == null) {
        UploadDialog(screen.draft, words, screen.connected, screen.busy, submitting,
            if (cameraError) words(R.string.camera_unavailable) else failure,
            close = { capture = false },
            choose = {
                cameraError = false
                document.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
            },
            takePhoto = {
                cameraError = runCatching {
                    val folder = File(context.cacheDir, "camera").also { it.mkdirs() }
                    val image = File.createTempFile("bill-", ".jpg", folder)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.documents", image)
                    cameraPath = uri.toString()
                    camera.launch(uri)
                }.isFailure
            },
            sample = model::sample,
            openDraft = { model.openDraft { file, type -> openDocument(context, file, type) } },
            submit = { submitting = true; model.submit() }
        )
    }
    screen.detail?.let { detail -> BillDetails(detail, screen.dashboard, words, model, failure) }
}

@Composable
private fun ShopHeader(mode: String, marathi: Boolean, changeLanguage: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Avatar("Patil Kirana", shop = true)
        Column(Modifier.weight(1f)) {
            Text("Patil Kirana", fontWeight = FontWeight.SemiBold)
            Text(mode, color = Muted, style = MaterialTheme.typography.bodySmall)
        }
        LanguageSwitch(marathi, changeLanguage)
    }
}

@Composable
internal fun FailureBanner(message: String) {
    Text(message, color = Red, modifier = Modifier.padding(top = 8.dp).fillMaxWidth()
        .background(Color(0xFFFAE5E1), RoundedCornerShape(12.dp)).padding(12.dp))
}

internal fun openDocument(context: Context, file: File, type: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.documents", file)
    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW)
        .setDataAndType(uri, type).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

@Composable
private fun NeedsDecision(held: List<JSONObject>, words: Wording, busy: Boolean, queue: () -> Unit, open: (String) -> Unit) {
    WorkspaceSurface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(words(R.string.needs_decision), style = MaterialTheme.typography.titleMedium)
                Text(held.size.toString(), style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.background(Hairline, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 3.dp))
                Spacer(Modifier.weight(1f))
                if (held.isNotEmpty()) TextButton(onClick = queue, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(words(R.string.open_queue))
                }
            }
            if (held.isEmpty()) Text(words(R.string.nothing_held), style = MaterialTheme.typography.bodyMedium, color = SecondaryInk, modifier = Modifier.padding(vertical = 10.dp))
            held.take(3).forEach { bill ->
                val shape = RoundedCornerShape(18.dp)
                Surface(
                    onClick = { open(bill.getString("id")) }, enabled = !busy,
                    modifier = Modifier.fillMaxWidth(), color = Color.White.copy(alpha = .74f), shape = shape,
                    border = BorderStroke(1.dp, Ink.copy(alpha = .05f))
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 15.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(34.dp).border(1.dp, Amber.copy(alpha = .22f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                            WebIcon(R.drawable.nav_pause, Amber, 17)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(bill.optionalString("supplierName") ?: words(R.string.unknown), fontWeight = FontWeight.SemiBold)
                            Text(trailCaption(bill, words, queue = true), color = SecondaryInk, style = MaterialTheme.typography.bodySmall)
                            CheckTrail(invoiceTrail(bill), Modifier.padding(top = 18.dp, bottom = 3.dp).widthIn(max = 124.dp))
                        }
                        Money(bill.optionalLong("amountPaise"))
                    }
                }
            }
        }
    }
}

private fun LazyListScope.billsPanel(
    title: String, all: List<JSONObject>, bills: List<JSONObject>, words: Wording,
    query: String, search: (String) -> Unit, filter: String, changeFilter: (String) -> Unit, heldOnly: Boolean,
    busy: Boolean, hasMore: Boolean, more: () -> Unit, refresh: () -> Unit, open: (String) -> Unit
) {
    item {
        val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column(Modifier.fillMaxWidth().background(Glass, shape)
            .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(query, search, modifier = Modifier.fillMaxWidth(), singleLine = true,
                placeholder = { Text(words(R.string.search_bill), style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { WebIcon(R.drawable.nav_search, size = 17) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { search("") }) {
                        Icon(painterResource(R.drawable.nav_close), words(R.string.clear_search))
                    }
                }, shape = RoundedCornerShape(14.dp), colors = glassFieldColors())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (!heldOnly) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Ink.copy(alpha = .06f)).padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("" to R.string.all, "paid" to R.string.paid, "held" to R.string.held, "blocked" to R.string.blocked).forEach { (value, label) ->
                            val active = value == filter
                            val count = if (value.isEmpty()) all.size else all.count { it.optString("status") == value || value == "blocked" && it.optString("status") == "rejected" }
                            val selection by animateColorAsState(if (active) Color.White else Color.Transparent, tween(180), label = "Bill filter")
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(selection)
                                .selectable(active, role = Role.Tab, onClick = { changeFilter(value) }).heightIn(min = 44.dp).padding(horizontal = 2.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center) {
                                Text("${words(label)} $count", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                            }
                        }
                    }
                } else Spacer(Modifier.weight(1f))
                IconButton(onClick = refresh, enabled = !busy) { Icon(painterResource(R.drawable.nav_refresh), words(R.string.refresh)) }
            }
        }
    }
    itemsIndexed(bills, key = { _, bill -> bill.getString("id") }) { index, bill ->
        val shape = if (index == bills.lastIndex && !hasMore) RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
            else androidx.compose.ui.graphics.RectangleShape
        Column(Modifier.animateItem().fillMaxWidth().background(Glass, shape).padding(horizontal = 14.dp)) {
            HorizontalDivider(color = Hairline)
            BillRow(bill, words, busy) { open(bill.getString("id")) }
        }
    }
    if (hasMore || bills.isEmpty()) item {
        Box(Modifier.fillMaxWidth().background(Glass, RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)).padding(8.dp),
            contentAlignment = Alignment.Center) {
            if (hasMore) TextButton(onClick = more, enabled = !busy) { Text(words(R.string.more)) }
            else if (!busy) Text(words(if (heldOnly && query.isBlank()) R.string.nothing_held else R.string.no_matches),
                color = SecondaryInk, modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
private fun BillRow(bill: JSONObject, words: Wording, busy: Boolean, open: () -> Unit) {
    val status = bill.optString("status")
    Row(Modifier.fillMaxWidth().clickable(enabled = !busy, onClick = open).padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        val name = bill.optionalString("supplierName")
        Avatar(name)
        Column(Modifier.weight(1f)) {
            Text(name ?: words(R.string.unknown), fontWeight = FontWeight.SemiBold)
            Text(bill.optionalString("invoiceNumber") ?: bill.getString("id").take(8), style = MaterialTheme.typography.labelMedium, color = Muted)
            Spacer(Modifier.height(6.dp))
            CheckTrail(invoiceTrail(bill))
            Text(trailCaption(bill, words), style = MaterialTheme.typography.labelMedium, color = SecondaryInk, modifier = Modifier.padding(top = 4.dp))
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Money(bill.optionalLong("amountPaise"))
            StatusChip(status, words(statusResource(status)))
        }
    }
}

private fun trailCaption(bill: JSONObject, words: Wording, queue: Boolean = false): String {
    val reason = bill.optString("reasonCode")
    val amount = bill.optionalLong("amountPaise")
    val order = bill.optionalLong("expectedPaise")
    return when {
        bill.optString("status") == "paid" -> words(R.string.all_checks_passed)
        bill.optString("status") == "processing" -> words(R.string.checking)
        reason == "payee_changed" -> words(if (queue) R.string.account_differs else R.string.account_changed)
        reason == "po_mismatch" && amount != null && order != null && amount != order ->
            words(if (amount > order) R.string.over_order else R.string.under_order, paise(kotlin.math.abs(amount - order)))
        else -> reasonResource(reason)?.let { words(it) } ?: bill.optString("summary")
    }
}

@Composable
internal fun glassFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White.copy(alpha = .65f),
    unfocusedBorderColor = Hairline,
    focusedBorderColor = Jade
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectionForm(model: BillsModel, words: Wording) {
    var url by rememberSaveable { mutableStateOf(model.endpoint) }
    var token by remember { mutableStateOf("") }
    val connected = model.screen.connected
    LaunchedEffect(connected) { if (connected) token = "" }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text(words(R.string.endpoint)) }, shape = RoundedCornerShape(14.dp), colors = glassFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text(words(R.string.bearer)) }, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(14.dp), colors = glassFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = !model.screen.busy, onClick = { model.connect(url, token) }, modifier = Modifier.fillMaxWidth()) {
            Text(words(R.string.connect))
        }
        if (connected) OutlinedButton(enabled = !model.screen.busy, onClick = model::localMode, modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, Red.copy(alpha = .28f)), colors = ButtonDefaults.outlinedButtonColors(contentColor = Red)) {
            Text(words(R.string.sign_out))
        }
    }
}

internal fun budgetPeriod(start: String, endExclusive: String, marathi: Boolean? = null): String {
    val format = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
        isLenient = false
    }
    return runCatching {
        val end = requireNotNull(format.parse(endExclusive))
        val lastDay = java.util.Date(end.time - 86_400_000L)
        if (marathi == null) "$start – " + format.format(lastDay) else {
            val firstDay = requireNotNull(format.parse(start))
            val locale = Locale.forLanguageTag(if (marathi) "mr-IN" else "en-IN")
            fun label(pattern: String, date: java.util.Date) = java.text.SimpleDateFormat(pattern, locale).apply {
                timeZone = format.timeZone
            }.format(date)
            val first = if (label("yyyy-MM", firstDay) == label("yyyy-MM", lastDay)) "d" else "d MMM yyyy"
            "${label(first, firstDay)}–${label("d MMM yyyy", lastDay)}"
        }
    }.getOrDefault(start)
}
