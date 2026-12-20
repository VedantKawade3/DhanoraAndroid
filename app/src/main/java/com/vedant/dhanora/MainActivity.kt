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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.runtime.mutableIntStateOf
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
            val waiting = model.screen.draft?.key?.takeIf { model.screen.connected && model.screen.queuedDraft }
            LaunchedEffect(waiting) {
                if (waiting != null) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    val networks = getSystemService(android.net.ConnectivityManager::class.java)
                    var backoff = 1000L
                    while (model.screen.queuedDraft && model.screen.draft?.key == waiting) {
                        val online = networks.getNetworkCapabilities(networks.activeNetwork)
                            ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
                        if (online && !model.screen.busy && model.screen.shop?.paused != true) {
                            model.submit()
                            backoff = (backoff * 2).coerceAtMost(60000L)
                        }
                        delay(if (online) backoff else 3000L)
                    }
                }
            }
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
                        else androidx.compose.runtime.key(model.screen.workspace) { Workspace(model) }
                    }
                }
            }
        }
    }
}

internal class Wording(context: Context, val marathi: Boolean) {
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
    "order_balance_exceeded" -> R.string.order_balance_exceeded
    "cash_reserve" -> R.string.cash_reserve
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
    "cash_reserve" -> if (words.marathi || failure.message.isNullOrBlank()) words(R.string.cash_reserve)
        else failure.message + " " + words(R.string.cash_guidance)
    "stale_review" -> words(R.string.stale_review)
    "refresh_needed" -> words(R.string.refresh_needed)
    "local_unknown_document" -> words(R.string.local_unknown)
    "local_sample_order" -> words(R.string.local_order)
    else -> reasonResource(failure.code)?.let { words(it) } ?: failure.message.orEmpty().ifBlank { words(R.string.network) }
}

@OptIn(ExperimentalLayoutApi::class)
// Keep the sandbox footer above the dock when the ledger is shorter than the screen.
private object WorkspaceArrangement : Arrangement.Vertical {
    override fun Density.arrange(totalSize: Int, sizes: IntArray, outPositions: IntArray) {
        with(Arrangement.Top) { arrange(totalSize, sizes, outPositions) }
        if (sizes.isNotEmpty()) outPositions[sizes.lastIndex] = totalSize - sizes.last()
    }
}

@Composable
private fun Workspace(model: BillsModel) {
    val screen = model.screen
    val compact = LocalWindowInfo.current.containerDpSize.width <= 380.dp
    val context = LocalContext.current
    val words = remember(context, model.marathi) { Wording(context, model.marathi) }
    var page by rememberSaveable { mutableStateOf("home") }
    var operations by remember { mutableStateOf<String?>(null) }
    val supplierPortal = screen.shops?.role == "supplier"
    var shopPicker by rememberSaveable { mutableStateOf(false) }
    val shopName = screen.shop?.name ?: "Patil Kirana"
    val switchLabel = if (model.marathi) "दुकान बदला" else "Switch shop"
    fun chooseShop() {
        shopPicker = true
        model.refresh()
    }
    var assistant by rememberSaveable { mutableStateOf(false) }
    var capture by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableStateOf("") }
    var cameraPath by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraError by rememberSaveable { mutableStateOf(false) }
    var submitting by rememberSaveable { mutableStateOf(false) }

    fun navigate(destination: String) {
        sort = if (destination == "home") 0 else 1
        page = destination
        query = ""
        filter = ""
    }

    LaunchedEffect(screen.failure) {
        if (screen.failure?.code == "session_expired") {
            capture = false
            operations = null
            assistant = false
            navigate("settings")
        }
    }
    LaunchedEffect(screen.detail, screen.busy) {
        if (screen.detail != null || screen.failure?.code == "queued") capture = false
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

    Box(Modifier.fillMaxSize().background(Mist)) {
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
                modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(),
                verticalArrangement = WorkspaceArrangement,
                contentPadding = PaddingValues(bottom = 100.dp)
            ) {
                item {
                    Column {
                        Row(Modifier.fillMaxWidth().background(Color.White).heightIn(min = 64.dp).padding(horizontal = if (compact) 12.dp else 18.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            BrandMark(Modifier.size(34.dp))
                            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                                Text(stringResource(R.string.app_name), fontSize = if (compact) 20.sp else 23.sp,
                                    letterSpacing = (-1.4).sp, fontWeight = FontWeight.Bold)
                                Text(if (screen.connected) words(R.string.connected) else mode,
                                    style = MaterialTheme.typography.labelSmall, color = Muted)
                            }
                            LanguageSwitch(model.marathi, model::language)
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                val rotation by animateFloatAsState(if (menu) 180f else 0f, tween(180), label = "Shop menu")
                                Row(Modifier.semantics { contentDescription = words(R.string.account_menu) }
                                    .clickable(role = Role.Button) { menu = true }.heightIn(min = 48.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Avatar(shopName, shop = true)
                                    Icon(painterResource(R.drawable.nav_chevron_down), null,
                                        Modifier.size(16.dp).graphicsLayer { rotationZ = rotation }, tint = Ink)
                                }
                                androidx.compose.material3.DropdownMenu(menu, { menu = false }) {
                                    Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                                        Text(shopName, fontWeight = FontWeight.SemiBold)
                                        Text(mode, style = MaterialTheme.typography.bodySmall, color = Muted)
                                    }
                                    HorizontalDivider(color = Hairline)
                                    if (screen.connected) androidx.compose.material3.DropdownMenuItem(
                                        text = { Text(switchLabel) }, enabled = !screen.busy,
                                        onClick = { menu = false; chooseShop() })
                                    listOf("review" to R.string.review_queue, "settings" to R.string.settings).forEach { (route, label) ->
                                        androidx.compose.material3.DropdownMenuItem(
                                            text = { Text(if (route == "review") "${words(label)} (${held.size})" else words(label)) },
                                            leadingIcon = { WebIcon(if (route == "review") R.drawable.nav_bills else R.drawable.nav_settings, size = 18) },
                                            onClick = { menu = false; navigate(route) })
                                    }
                                }
                            }
                        }
                        screen.shop?.let { shop ->
                            val paused = if (model.marathi) "नवीन पेमेंट थांबवले आहेत" else "New payments paused"
                            Column(Modifier.fillMaxWidth().background(if (shop.paused) Color(0xFFFFE8AA) else Color.White)
                                .clickable(enabled = !screen.busy, role = Role.Button) { chooseShop() }
                                .padding(horizontal = 18.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(shop.name, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                    Text(switchLabel, color = Amber, style = MaterialTheme.typography.labelLarge)
                                }
                                if (shop.paused) Text(paused, color = Red)
                                if (shop.notice.isNotBlank()) Text(shop.notice, color = SecondaryInk)
                            }
                        }
                        if (destination == "settings") Text(title, Modifier.padding(16.dp), style = MaterialTheme.typography.headlineLarge)
                        AnimatedVisibility(screen.busy && !capture && screen.detail == null) {
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                        }
                        if (!capture && screen.detail == null && failure != null) FailureBanner(failure)
                    }
                }
                if (supplierPortal) item {
                    WorkspaceSurface {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Text("Supplier portal", style = MaterialTheme.typography.headlineMedium)
                            Text("Send one bill for review. Only the shop team can approve payments.")
                            Button(enabled = !screen.busy, onClick = { capture = true }) {
                                Text(if (screen.draft != null) "Continue upload" else "Upload bill")
                            }
                            OutlinedButton(enabled = !screen.busy, onClick = { operations = "Inbox" }) {
                                Text("My submissions")
                            }
                            ConnectionForm(model, words)
                        }
                    }
                } else when (destination) {
                    "settings" -> item {
                        WorkspaceSurface {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                ShopHeader(shopName, mode, model.marathi, model::language)
                                Text(words(R.string.sandbox_only), color = SecondaryInk, style = MaterialTheme.typography.bodySmall)
                                ConnectionForm(model, words)
                            }
                        }
                    }
                    "suppliers" -> item {
                        Box {
                            Column(Modifier.padding(horizontal = 18.dp, vertical = 21.dp)) {
                                Text(words(R.string.suppliers), style = MaterialTheme.typography.headlineSmall)
                                screen.dashboard?.suppliers.orEmpty().sortedBy { it.optString("name") }.forEach { supplier ->
                                    HorizontalDivider(color = Hairline)
                                    val name = supplier.getString("name")
                                    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        SupplierSymbol(supplier.optString("id"))
                                        Text(name, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                        if (supplier.optBoolean("verified")) WebIcon(R.drawable.nav_shield, Green, 16)
                                        Text(supplier.optString("maskedDestination"), color = SecondaryInk, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        if (destination == "home" || destination == "budget") item {
                            screen.dashboard?.budget?.let { value ->
                                BudgetCard(value, words)
                                HorizontalDivider(color = Hairline)
                            }
                        }
                        if (destination == "home" || destination == "budget") item {
                            if (screen.connected) Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                TextButton(enabled = !screen.busy, onClick = { operations = if (supplierPortal) "Inbox" else "Activity" }) {
                                    Text(if (supplierPortal) "Supplier portal" else if (model.marathi) "व्यवस्थापन" else "Operations")
                                }
                                if (!supplierPortal) TextButton(enabled = !screen.busy, onClick = { operations = "Simulation" }) {
                                    Text(if (model.marathi) "प्रात्यक्षिक" else "Simulation")
                                }
                            }
                            if (!supplierPortal) AskEntry(model.marathi, screen.connected) {
                                if (screen.connected) assistant = true else navigate("settings")
                            }
                        }
                        if (destination == "budget") item {
                            screen.dashboard?.budget?.let { value ->
                                Column(Modifier.padding(horizontal = 18.dp, vertical = 21.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Text(words(R.string.weekly_budget), style = MaterialTheme.typography.headlineSmall)
                                    listOf(R.string.spent_week to "spentPaise", R.string.reserved_label to "reservedPaise",
                                        R.string.limit_label to "limitPaise").forEach { (label, id) ->
                                        WorkspaceSurface(Modifier.fillMaxWidth(), radius = 12) {
                                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(words(label), color = SecondaryInk)
                                                Money(value.getLong(id), 32)
                                            }
                                        }
                                    }
                                }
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
                                words(if (destination == "review") R.string.review_queue else R.string.bills),
                                bills, when (sort) { 0 -> visible.sortedByDescending { it.optString("status") == "held" }; 2 -> visible.sortedByDescending { it.optLong("amountPaise") }; else -> visible }, words, query, { query = it }, filter, { filter = it }, destination == "review",
                                { sort = it }, screen.busy, screen.dashboard?.nextCursor != null, model::loadMore, model::refresh, model::show,
                                localDemo = !screen.connected, hasDraft = screen.draft != null, addBill = { capture = true }
                            )

                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                        WebIcon(R.drawable.nav_shield, Muted, 14)
                        Text(words(R.string.sandbox_footer), style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter)) {
            if (!supplierPortal) WorkspaceDock(
                when (page) { "review" -> "bills"; else -> page },
                words, screen.busy, ::navigate
            ) { capture = true }
        }
    }

    operations?.let { title ->
        Operations(model, title, failure) { model.dismissResult(); operations = null }
    }
    if (shopPicker && screen.connected) {
        ShopPicker(model, failure) { shopPicker = false }
    }
    if (assistant && screen.connected && screen.detail == null) {
        ShopAssistant(model, failure) { assistant = false }
    }
    if (capture && screen.detail == null && screen.shops?.role != "auditor") {
        UploadDialog(screen.draft, words, screen.connected, screen.shop?.paused == true, screen.busy, submitting,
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
            inbox = if (screen.connected) model::queueDraft else null, queued = screen.queuedDraft,
            submit = { submitting = true; model.submit() }
        )
    }
    screen.detail?.let { detail -> BillDetails(detail, screen.dashboard, words, model, failure) }
}

@Composable
private fun ShopHeader(shopName: String, mode: String, marathi: Boolean, changeLanguage: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Avatar(shopName, shop = true)
        Column(Modifier.weight(1f)) {
            Text(shopName, fontWeight = FontWeight.SemiBold)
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

private fun LazyListScope.billsPanel(
    title: String, all: List<JSONObject>, bills: List<JSONObject>, words: Wording,
    query: String, search: (String) -> Unit, filter: String, changeFilter: (String) -> Unit, heldOnly: Boolean,
    changeSort: (Int) -> Unit, busy: Boolean, hasMore: Boolean, more: () -> Unit, refresh: () -> Unit, open: (String) -> Unit,
    localDemo: Boolean, hasDraft: Boolean, addBill: () -> Unit
) {
    item {
        val narrow = LocalWindowInfo.current.containerDpSize.width <= 380.dp
        Column(Modifier.fillMaxWidth().padding(start = if (narrow) 12.dp else 18.dp, end = if (narrow) 12.dp else 18.dp, top = 21.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)) {
            var searching by rememberSaveable { mutableStateOf(query.isNotBlank()) }
            var sorting by remember { mutableStateOf(false) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontSize = if (narrow) 24.sp else 29.sp)
                LedgerTool(
                    if (searching) R.drawable.nav_close else R.drawable.nav_search,
                    words(if (searching) R.string.close_search else R.string.search_bill)
                ) {
                    searching = !searching
                    if (!searching) search("")
                }
                Box {
                    LedgerTool(R.drawable.ledger_listfilter, words(R.string.sort_bills)) { sorting = true }
                    androidx.compose.material3.DropdownMenu(sorting, { sorting = false }) {
                        listOf(R.string.sort_priority, R.string.sort_recent, R.string.sort_amount).forEachIndexed { index, label ->
                            androidx.compose.material3.DropdownMenuItem(text = { Text(words(label)) }, onClick = { changeSort(index); sorting = false })
                        }
                    }
                }
                LedgerTool(R.drawable.nav_refresh, words(R.string.refresh), !busy, refresh)
            }
            AnimatedVisibility(visible = searching) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                OutlinedTextField(
                    query, search, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).focusRequester(focus),
                    singleLine = true, placeholder = { Text(words(R.string.search_bill), style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { WebIcon(R.drawable.nav_search, size = 17) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { search("") }) {
                            Icon(painterResource(R.drawable.nav_close), words(R.string.clear_search))
                        }
                    }, shape = RoundedCornerShape(10.dp), colors = glassFieldColors()
                )
            }
            if (heldOnly) {
                Text(words(R.string.review_blurb), Modifier.padding(vertical = 10.dp), color = Muted)
            } else {
                BillFilters(words, all, filter, narrow, changeFilter)
            }
        }
    }
    itemsIndexed(bills, key = { _, bill -> bill.getString("id") }) { index, bill ->
        Column(Modifier.animateItem().fillMaxWidth().padding(horizontal = if (LocalWindowInfo.current.containerDpSize.width <= 380.dp) 12.dp else 18.dp)) {
            if (index > 0 || heldOnly) HorizontalDivider(color = Hairline)
            BillRow(bill, words, busy) { open(bill.getString("id")) }
        }
    }
    if (hasMore || bills.isEmpty()) item {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = if (hasMore) 8.dp else 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when {
                hasMore -> TextButton(onClick = more, enabled = !busy) { Text(words(R.string.more)) }
                busy -> Unit
                heldOnly && query.isBlank() -> Text(words(R.string.nothing_held), color = Muted)
                query.isNotBlank() || filter.isNotEmpty() -> {
                    Text(words(R.string.no_matches), color = Muted)
                    TextButton(onClick = { search(""); changeFilter("") }) {
                        Text(words(if (heldOnly) R.string.clear_search else R.string.reset_filters))
                    }
                }
                else -> {
                    if (!hasDraft) {
                        Text(words(if (localDemo) R.string.empty_demo else R.string.empty_shop),
                            style = MaterialTheme.typography.bodyMedium, color = Muted, textAlign = TextAlign.Center)
                    }
                    Button(onClick = addBill, shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Ink)) {
                        WebIcon(R.drawable.nav_plus, Color.White, 18)
                        Text(words(if (hasDraft) R.string.open_draft else R.string.first_bill), Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BillFilters(
    words: Wording, bills: List<JSONObject>, selected: String, narrow: Boolean, select: (String) -> Unit
) {
    val filters = listOf(
        "" to R.string.all, "held" to R.string.filter_review,
        "blocked" to R.string.blocked, "paid" to R.string.filter_paid
    )
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = Hairline)
        Row(
            Modifier.horizontalScroll(rememberScrollState()).widthIn(min = maxWidth),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            filters.forEach { (id, label) ->
                val active = selected == id
                val underline by animateFloatAsState(if (active) 1f else 0f, tween(180), label = "Filter underline")
                val badge by animateColorAsState(if (active) Leaf else Color(0xFFEBE9E2), tween(180), label = "Filter count")
                Row(
                    Modifier.selectable(active, role = Role.Tab, onClick = { select(id) })
                        .heightIn(min = 49.dp).drawBehind {
                            val y = size.height - 1.dp.toPx()
                            val inset = size.width * (1f - underline) / 2
                            drawLine(Ink, Offset(inset, y), Offset(size.width - inset, y), 2.dp.toPx())
                        }.padding(horizontal = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (narrow) 3.dp else 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(words(label), fontSize = if (narrow) 12.sp else 13.sp, color = if (active) Ink else Muted,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                    if (id.isEmpty() || id == "held") {
                        val count = if (id.isEmpty()) bills.size else bills.count { it.optString("status") == id }
                        Text(count.toString(), Modifier.background(badge, RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun LedgerTool(icon: Int, label: String, enabled: Boolean = true, click: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Box(Modifier.size(if (LocalWindowInfo.current.containerDpSize.width <= 380.dp) 38.dp else 42.dp)
        .clip(shape).background(Color.White).border(1.dp, Hairline, shape).clickable(enabled, role = Role.Button, onClick = click),
        contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), label, Modifier.size(18.dp), tint = if (enabled) Ink else Muted)
    }
}

@Composable
private fun BillRow(bill: JSONObject, words: Wording, busy: Boolean, open: () -> Unit) {
    val status = bill.optString("status")
    Row(Modifier.fillMaxWidth().clickable(enabled = !busy, onClick = open).heightIn(min = 69.dp).padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        val name = bill.optionalString("supplierName")
        if (LocalWindowInfo.current.containerDpSize.width > 380.dp) SupplierSymbol(bill.optString("supplierId"))
        Column(Modifier.weight(1f)) {
            Text(name ?: words(R.string.unknown), fontWeight = FontWeight.SemiBold)
            val reference = bill.optionalString("invoiceNumber") ?: bill.getString("id").take(8)
            Text("$reference · ${trailCaption(bill, words)}", style = MaterialTheme.typography.labelMedium, color = Muted)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Money(bill.optionalLong("amountPaise"), 15)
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
    var mode by remember { mutableStateOf("Token") }
    var login by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val connected = model.screen.connected
    LaunchedEffect(connected) { if (connected) token = "" }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text(words(R.string.endpoint)) }, shape = RoundedCornerShape(14.dp), colors = glassFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
        Row {
            listOf("Token", "Team", "Recover").forEach { value ->
                TextButton(onClick = { mode = value; password = ""; token = ""; code = "" }, enabled = mode != value) { Text(value) }
            }
        }
        if (mode != "Token") {
            OutlinedTextField(login, { login = it }, label = { Text("Team username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(password, { password = it }, label = { Text(if (mode == "Team") "Password" else "New password") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(code, { code = it }, label = { Text(if (mode == "Team") "Authenticator code" else "Recovery code") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
        } else OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text(words(R.string.bearer)) }, visualTransformation = PasswordVisualTransformation(), shape = RoundedCornerShape(14.dp), colors = glassFieldColors(), singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(enabled = !model.screen.busy, onClick = {
            val team = if (mode == "Token") null else JSONObject().put("action", "login").put("login", login.trim())
                .put("password", password).put(if (mode == "Team") "otp" else "recovery", code.trim())
            model.connect(url, token, team)
            password = ""; code = ""
        }, modifier = Modifier.fillMaxWidth()) {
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
