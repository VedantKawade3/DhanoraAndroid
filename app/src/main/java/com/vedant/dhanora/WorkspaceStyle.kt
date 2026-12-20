@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vedant.dhanora

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import org.json.JSONObject

internal val Mist = Color(0xFFFAF9F5)
internal val Ink = Color(0xFF211E18)
internal val SecondaryInk = Color(0xFF51483A)
internal val Muted = Color(0xFF6F695F)
internal val Jade = Color(0xFF534323)
internal val Leaf = Color(0xFFFFBF14)
internal val Hairline = Color(0xFFE2DED5)
internal val Glass = Color.White
internal val Amber = Color(0xFF9A5B00)
internal val Red = Color(0xFFBE3427)
internal val Green = Color(0xFF12825A)

internal val headingFont = FontFamily(Font(R.font.source_serif_heading, FontWeight.SemiBold))
private val workspaceFont = FontFamily(Font(R.font.dhanora_regular), Font(R.font.dhanora_semibold, FontWeight.SemiBold))

internal fun workspaceTypography(): Typography {
    val copy = TextStyle(fontFamily = workspaceFont, fontSize = 15.sp, lineHeight = 22.sp, platformStyle = PlatformTextStyle(includeFontPadding = false))
    return Typography(
        headlineLarge = copy.copy(fontSize = 31.sp, lineHeight = 37.sp, letterSpacing = (-.65).sp, fontWeight = FontWeight.SemiBold, textGeometricTransform = androidx.compose.ui.text.style.TextGeometricTransform(scaleX = 1.025f)),
        headlineSmall = copy.copy(fontFamily = headingFont, fontSize = 29.sp, lineHeight = 34.sp, letterSpacing = (-1.4).sp, fontWeight = FontWeight.SemiBold),
        titleMedium = copy.copy(fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = copy,
        bodyMedium = copy.copy(fontSize = 14.sp, lineHeight = 20.sp),
        bodySmall = copy.copy(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = copy.copy(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
        labelMedium = copy.copy(fontSize = 12.sp, lineHeight = 16.sp),
        labelSmall = copy.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold)
    )
}

@Composable
internal fun WorkspaceSurface(modifier: Modifier = Modifier, radius: Int = 12, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(radius.dp)
    Surface(modifier, shape, Glass, Ink, border = BorderStroke(1.dp, Hairline), content = content)
}

@Composable
internal fun WebIcon(@DrawableRes icon: Int, tint: Color = SecondaryInk, size: Int = 21) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(size.dp), tint = tint)
}

@Composable
internal fun LanguageSwitch(marathi: Boolean, change: (Boolean) -> Unit) {
    var expanded by remember { androidx.compose.runtime.mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            WebIcon(R.drawable.ledger_globe, Ink, 16)
            Spacer(Modifier.width(5.dp))
            Text(if (marathi) "मराठी" else "English", color = Ink, style = MaterialTheme.typography.bodySmall)
        }
        DropdownMenu(expanded, { expanded = false }) {
            listOf(false to "English", true to "मराठी").forEach { (value, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { expanded = false; change(value) })
            }
        }
    }
}

@Composable
internal fun Avatar(name: String?, shop: Boolean = false) {
    val initials = name.orEmpty().split(Regex("\\s+")).filter(String::isNotEmpty).take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }.joinToString("").ifEmpty { "?" }
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(if (shop) Color.White else Color(0xFFF2F5F3))
            .border(1.dp, Hairline, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) { Text(initials, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = SecondaryInk) }
}

@Composable
internal fun SupplierSymbol(id: String?) {
    val icon = when (id) {
        "supplier-01" -> R.drawable.ledger_wheat
        "supplier-02" -> R.drawable.ledger_milk
        "supplier-03" -> R.drawable.ledger_shoppingbasket
        "supplier-04" -> R.drawable.ledger_package
        "supplier-05" -> R.drawable.ledger_warehouse
        "supplier-06" -> R.drawable.ledger_truck
        else -> R.drawable.ledger_store
    }
    Box(Modifier.size(38.dp).background(Color(0xFFF0EDE5), RoundedCornerShape(9.dp)), contentAlignment = Alignment.Center) {
        WebIcon(icon, SecondaryInk)
    }
}

@Composable
internal fun WorkspaceDock(selected: String, words: Wording, busy: Boolean, navigate: (String) -> Unit, add: () -> Unit) {
    val tabs = listOf(
        DockTab("home", R.string.home, R.drawable.nav_home),
        DockTab("bills", R.string.short_bills, R.drawable.nav_bills),
        DockTab("upload", R.string.add_short, R.drawable.ledger_fileplus2),
        DockTab("suppliers", R.string.suppliers, R.drawable.nav_suppliers),
        DockTab("budget", R.string.budget_short, R.drawable.ledger_wallet)
    )
    Column(Modifier.fillMaxWidth().background(Color.White).navigationBarsPadding()) {
        HorizontalDivider(color = Hairline)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            val tabWidth = maxWidth / tabs.size
            val index = tabs.indexOfFirst { it.destination == selected }
            val indicator by animateDpAsState(
                tabWidth * (index + .5f) - 18.dp, tween(240), label = "Selected destination"
            )
            if (index >= 0) {
                Box(Modifier.offset { IntOffset(indicator.roundToPx(), 0) }
                    .size(36.dp, 3.dp).background(Leaf, CircleShape))
            }
            Row(Modifier.fillMaxWidth()) {
                tabs.forEach { tab ->
                    val active = selected == tab.destination
                    val upload = tab.destination == "upload"
                    val foreground by animateColorAsState(
                        if (active || upload) Ink else Muted, tween(170), label = "Tab color"
                    )
                    Column(
                        Modifier.weight(1f).selectable(
                            active, enabled = !upload || !busy, role = Role.Tab,
                            onClick = { if (upload) add() else navigate(tab.destination) }
                        ).padding(top = 12.dp, bottom = 15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(painterResource(tab.icon), if (upload) words(R.string.add_bill) else null,
                            Modifier.size(22.dp), tint = if (upload) Color.Unspecified else foreground)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            words(tab.label), fontSize = if (tabWidth < 70.dp) 11.sp else 12.sp,
                            style = MaterialTheme.typography.labelSmall, color = foreground,
                            fontWeight = if (active || upload) FontWeight.SemiBold else FontWeight.Normal,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

private data class DockTab(val destination: String, val label: Int, val icon: Int)

private fun outcomeColor(outcome: String) = when (outcome) {
    "pass" -> Green
    "hold" -> Color(0xFFE39A2D)
    "block" -> Color(0xFFDE5A48)
    "run" -> Jade
    else -> Ink.copy(alpha = .11f)
}

internal fun invoiceTrail(invoice: JSONObject): List<String> {
    if (invoice.optString("status") == "paid" || invoice.optString("reasonCode") == "payment_unconfirmed") return List(7) { "pass" }
    if (invoice.optString("status") == "processing") return listOf("pass", "pass", "run", "wait", "wait", "wait", "wait")
    val reason = invoice.optString("reasonCode")
    val stop = when (reason) {
        "extraction_uncertain" -> 0
        "unverified_supplier" -> 1
        "duplicate_invoice" -> 2
        "payee_changed", "owner_rejected" -> 3
        "po_mismatch", "order_balance_exceeded" -> 4
        "owner_approval_required", "mandate_missing", "scheduled", "suspicious_document" -> 5
        "budget_exceeded" -> 6
        else -> return List(7) { "skipped" }
    }
    val outcome = if (invoice.optString("status") in listOf("blocked", "rejected")) "block" else "hold"
    return List(7) { index -> when {
        index < stop -> "pass"
        index == stop -> outcome
        else -> "skipped"
    } }
}

@Composable
internal fun CheckTrail(outcomes: List<String>, modifier: Modifier = Modifier, height: Int = 4) {
    Row(if (modifier == Modifier) Modifier.widthIn(max = 124.dp) else modifier, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        outcomes.forEachIndexed { index, outcome ->
            val color by animateColorAsState(outcomeColor(outcome), tween(180, delayMillis = index * 22), label = "Check result")
            Box(Modifier.weight(1f).height(height.dp).clip(CircleShape).background(color))
        }
    }
}

@Composable
internal fun StatusChip(status: String, label: String) {
    val (icon, tint) = when (status) {
        "paid" -> R.drawable.ledger_verified to Color(0xFF11724F)
        "held" -> R.drawable.nav_clock to Color(0xFF895700)
        "processing" -> R.drawable.nav_clock to Color(0xFF895700)
        else -> R.drawable.ledger_ban to Color(0xFFAB3E2B)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        WebIcon(icon, tint, 13)
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Money(value: Long?, size: Int = 17, color: Color = Ink, hero: Boolean = false) {
    Text(androidx.compose.ui.text.buildAnnotatedString {
        if (value == null) append("—") else {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = color, fontFamily = workspaceFont, fontSize = (size * .79f).sp, fontWeight = FontWeight.Normal))
            append("₹")
            pop()
            append(paise(value).removePrefix("₹"))
        }
    }, color = color, fontSize = size.sp, lineHeight = (size + 5).sp,
        letterSpacing = (size * if (hero) -.06 else -.021).sp, fontWeight = FontWeight.SemiBold,
        fontFamily = if (hero) headingFont else workspaceFont)
}

@Composable
internal fun BudgetCard(budget: JSONObject, words: Wording) {
    val limit = budget.getLong("limitPaise")
    val paid = budget.getLong("spentPaise")
    val reserved = budget.getLong("reservedPaise")
    val left = budget.getLong("remainingPaise")
    val used = ((paid + reserved).toFloat() / maxOf(limit, 1)).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().background(Color(0xFFFFC52B)).padding(start = 18.dp, end = 18.dp, top = 18.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BoxWithConstraints(Modifier.weight(.49f)) {
                val amountWidth = if (left % 100 == 0L) .25f else .17f
                val amountSize = (maxWidth.value * amountWidth / LocalDensity.current.fontScale)
                    .toInt().coerceIn(20, 54)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(words(R.string.remaining), style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold)
                    Money(left, amountSize, hero = true)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        WebIcon(R.drawable.ledger_calendar, Ink, 14)
                        Text(
                            budgetPeriod(budget.optString("weekStart"), budget.optString("weekEndExclusive"), words.marathi),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
            Image(painterResource(R.drawable.kirana), null, Modifier.weight(.51f).aspectRatio(1440f / 555f))
        }
        Canvas(Modifier.fillMaxWidth().height(32.dp)) {
            val w = size.width
            val h = size.height
            drawPath(Path().apply {
                moveTo(0f, 0f); lineTo(w, 0f); lineTo(w, h * .31f)
                quadraticTo(w * .79f, -h * .15f, w * .52f, h * .54f); quadraticTo(w * .25f, h * 1.24f, 0f, h * .22f); close()
            }, Color(0xFFFFC52B))
        }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(words(R.string.weekly_budget), Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(words(R.string.percent_used, Math.round(used * 100)), style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold)
            }
            val animatedUsed by animateFloatAsState(used, tween(260), label = "Weekly commitments")
            val paidFraction by animateFloatAsState((paid.toFloat() / maxOf(limit, 1)).coerceIn(0f, 1f), tween(260), label = "Paid share")
            Row(Modifier.clip(CircleShape).semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(used, 0f..1f)
            }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(5) { index ->
                    Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFE5E1D5))) {
                        Box(Modifier.fillMaxWidth((animatedUsed * 5 - index).coerceIn(0f, 1f)).fillMaxHeight().background(Color(0xFFFFDA72)))
                        Box(Modifier.fillMaxWidth((paidFraction * 5 - index).coerceIn(0f, 1f)).fillMaxHeight().background(Color(0xFFF9B400)))
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(words(R.string.meter_paid, paise(paid)), style = MaterialTheme.typography.bodySmall)
                Text(words(R.string.meter_limit, paise(limit)), style = MaterialTheme.typography.bodySmall)
            }
            if (reserved > 0) Text(words(R.string.reserved, paise(reserved)), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun RatioBar(fraction: Float, track: Color = Hairline, fill: Color = Green, height: Int = 7, extra: Color? = null) {
    Box(Modifier.fillMaxWidth().height(height.dp).clip(CircleShape).background(extra ?: track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(fill))
    }
}
