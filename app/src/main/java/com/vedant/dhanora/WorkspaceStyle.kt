@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.vedant.dhanora

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.unit.sp
import org.json.JSONObject

internal val Mist = Color(0xFFEDF1EE)
internal val Ink = Color(0xFF10211B)
internal val SecondaryInk = Color(0xFF4B5D56)
internal val Muted = Color(0xFF687771)
internal val Jade = Color(0xFF0B7A57)
internal val Leaf = Color(0xFF7DE8B6)
internal val Hairline = Ink.copy(alpha = .09f)
internal val Glass = Color.White.copy(alpha = .58f)
internal val Amber = Color(0xFF9A5B00)
internal val Red = Color(0xFFBE3427)
internal val Green = Color(0xFF12825A)

private val workspaceFont = FontFamily(Font(R.font.dhanora_regular), Font(R.font.dhanora_semibold, FontWeight.SemiBold))

internal fun workspaceTypography(): Typography {
    val copy = TextStyle(fontFamily = workspaceFont, fontSize = 15.sp, lineHeight = 22.sp, platformStyle = PlatformTextStyle(includeFontPadding = false))
    return Typography(
        headlineLarge = copy.copy(fontSize = 31.sp, lineHeight = 37.sp, letterSpacing = (-.65).sp, fontWeight = FontWeight.SemiBold, textGeometricTransform = androidx.compose.ui.text.style.TextGeometricTransform(scaleX = 1.025f)),
        headlineSmall = copy.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold),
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
internal fun WorkspaceSurface(modifier: Modifier = Modifier, radius: Int = 28, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(radius.dp)
    Surface(modifier.shadow(9.dp, shape, ambientColor = Ink.copy(alpha = .32f), spotColor = Ink.copy(alpha = .32f)), shape, Glass, Ink, border = BorderStroke(1.dp, Color.White.copy(alpha = .75f)), content = content)
}

@Composable
internal fun WebIcon(@DrawableRes icon: Int, tint: Color = SecondaryInk, size: Int = 21) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(size.dp), tint = tint)
}

@Composable
internal fun LanguageSwitch(marathi: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.clip(CircleShape).background(Ink.copy(alpha = .07f)).padding(3.dp)) {
        listOf(false to "EN", true to "मराठी").forEach { (value, label) ->
            val selected = value == marathi
            Box(
                Modifier.clip(CircleShape).background(if (selected) Color.White else Color.Transparent)
                    .selectable(selected, role = Role.Tab, onClick = { change(value) })
                    .sizeIn(minWidth = 40.dp, minHeight = 30.dp).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) { Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold) }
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
internal fun WorkspaceDock(selected: String, words: Wording, busy: Boolean, navigate: (String) -> Unit, add: () -> Unit) {
    val tabs = listOf(
        DockTab("home", R.string.home, R.drawable.nav_home),
        DockTab("bills", R.string.short_bills, R.drawable.nav_bills),
        DockTab("suppliers", R.string.suppliers, R.drawable.nav_suppliers),
        DockTab("settings", R.string.settings, R.drawable.nav_settings)
    )
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Mist))).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 20.dp, top = 10.dp)) {
        WorkspaceSurface(Modifier.fillMaxWidth()) {
            Row(Modifier.heightIn(min = 68.dp).padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { index, tab ->
                    if (index == 2) {
                        FilledIconButton(
                            onClick = add, enabled = !busy,
                            modifier = Modifier.padding(horizontal = 4.dp).size(48.dp).shadow(5.dp, CircleShape),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Jade, contentColor = Color.White)
                        ) { Icon(painterResource(R.drawable.nav_plus), words(R.string.add_bill), Modifier.size(22.dp)) }
                    }
                    val active = tab.destination == selected
                    val color by animateColorAsState(if (active) Jade else SecondaryInk, tween(180), label = "Navigation selection")
                    Column(
                        Modifier.weight(1f).selectable(active, role = Role.Tab, onClick = { navigate(tab.destination) })
                            .heightIn(min = 48.dp).padding(vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
                    ) {
                        WebIcon(tab.icon, color)
                        Text(words(tab.label), color = color, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
        "po_mismatch" -> 4
        "owner_approval_required", "mandate_missing" -> 5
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
    val (icon, tint, background) = when (status) {
        "paid" -> Triple(R.drawable.nav_check, Green, Color(0xFFE1F2E8))
        "held" -> Triple(R.drawable.nav_pause, Amber, Color(0xFFFBEFD7))
        "processing" -> Triple(R.drawable.nav_clock, Jade, Color(0xFFDCF0E5))
        else -> Triple(R.drawable.nav_close, Red, Color(0xFFFAE5E1))
    }
    Row(
        Modifier.clip(CircleShape).background(background).padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WebIcon(icon, tint, 13)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Ink, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
internal fun Money(value: Long?, size: Int = 17, color: Color = Ink) {
    Text(androidx.compose.ui.text.buildAnnotatedString {
        if (value == null) append("—") else {
            pushStyle(androidx.compose.ui.text.SpanStyle(color = color.copy(alpha = .78f), fontWeight = FontWeight.Normal))
            append("₹")
            pop()
            append(paise(value).removePrefix("₹"))
        }
    }, color = color, fontSize = size.sp, lineHeight = (size + 5).sp,
        letterSpacing = (size * -.021).sp, fontWeight = FontWeight.SemiBold,
        style = LocalTextStyle.current.copy(textGeometricTransform = androidx.compose.ui.text.style.TextGeometricTransform(scaleX = if (size >= 40) 1.12f else 1.04f)))
}

@Composable
internal fun BudgetCard(budget: JSONObject, words: Wording) {
    val limit = budget.getLong("limitPaise")
    val paid = budget.getLong("spentPaise")
    val reserved = budget.getLong("reservedPaise")
    val left = budget.getLong("remainingPaise")
    val fraction = (paid.toDouble() / maxOf(limit, 1)).coerceIn(0.0, 1.0).toFloat()
    var filledTo by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(fraction) { filledTo = fraction }
    val animatedFraction by animateFloatAsState(filledTo, tween(560, easing = FastOutSlowInEasing), label = "Weekly budget used")
    val radius = RoundedCornerShape(28.dp)
    val start = with(LocalDensity.current) { 350.dp.toPx() }
    val pale = Color(0xFFB2C8BF)
    Column(
        Modifier.fillMaxWidth().shadow(19.dp, radius).clip(radius)
            .background(Brush.linearGradient(listOf(Color(0xFF164A3A), Color(0xFF0F2E25)), end = Offset(start * .4f, start * .67f)))
            .background(Brush.radialGradient(listOf(Leaf.copy(alpha = .23f), Color.Transparent), center = Offset(start * .92f, 0f), radius = start * .6f))
            .border(1.dp, Color.White.copy(alpha = .10f), radius).padding(20.dp)
    ) {
        Text(words(R.string.remaining), color = pale)
        Spacer(Modifier.height(8.dp))
        Money(left, 46, Color.White)
        Spacer(Modifier.height(7.dp))
        Text(words(R.string.of_weekly_limit, paise(limit)), color = pale, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(20.dp))
        RatioBar(animatedFraction, track = Color.White.copy(alpha = .12f), fill = Leaf, height = 12)
        Spacer(Modifier.height(15.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(19.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(R.string.paid, paid, Leaf), Triple(R.string.reserved_label, reserved, pale.copy(alpha = .5f)),
                Triple(R.string.left_label, left, Color.White.copy(alpha = .12f))).forEach { (label, amount, tone) ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(8.dp).background(tone, RoundedCornerShape(3.dp)))
                        Text(words(label), color = pale, style = MaterialTheme.typography.bodySmall)
                    }
                    Money(amount, color = Color.White)
                }
            }
        }
    }
}

@Composable
internal fun RatioBar(fraction: Float, track: Color = Hairline, fill: Color = Green, height: Int = 7, extra: Color? = null) {
    Box(Modifier.fillMaxWidth().height(height.dp).clip(CircleShape).background(extra ?: track)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(fill))
    }
}
