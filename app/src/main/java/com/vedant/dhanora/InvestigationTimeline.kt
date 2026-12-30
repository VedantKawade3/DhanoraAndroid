package com.vedant.dhanora

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/** Report recorded actions only. A call to the model does not imply a verified match. */
internal data class Finding(val title: String, val detail: String)

internal fun investigationTrail(detail: JSONObject, words: Wording): List<Finding> = buildList {
    val info = detail.optJSONObject("investigation")
    if (info != null) {
        val steps = info.optJSONArray("steps")
        val reader = when (info.optionalString("reader")) {
            "ocr" -> words(R.string.read_ocr)
            "typed" -> words(R.string.read_typed)
            "pdf_text" -> words(R.string.read_pdf)
            else -> null
        }
        if (reader == null) {
            // Historical invoices only recorded free-text steps.
            if (steps != null) for (i in 0 until steps.length()) {
                add(Finding(words(R.string.invoice_investigation), steps.getString(i)))
            }
        } else {
            add(Finding(words(R.string.timeline_read), reader))
            if (info.optBoolean("retried")) {
                add(Finding(words(R.string.timeline_retry), words(R.string.retry_ocr)))
            }
            val reason = info.optionalString("visionReason")
            val outcome = when (info.optionalString("visionOutcome")) {
                "matched" -> {
                    val confirmed = info.optJSONArray("evidence")?.objects()?.any {
                        it.optString("field") == "purchase order reference" && it.optString("quote").isNotBlank()
                    } == true
                    when {
                        !confirmed -> R.string.vision_unconfirmed
                        detail.optJSONObject("invoice")?.optString("reasonCode") == "po_mismatch" -> R.string.vision_order_mismatch
                        else -> R.string.vision_matched
                    }
                }
                "unavailable" -> if (reason == "timeout") R.string.vision_timeout else R.string.vision_unavailable
                "unconfirmed" -> R.string.vision_unconfirmed
                "skipped" -> when (reason) {
                    "instruction" -> R.string.vision_unsafe
                    "disabled" -> R.string.vision_disabled
                    "order_present" -> R.string.vision_order_present
                    "conflicts" -> R.string.vision_conflicts
                    "typed" -> R.string.vision_typed
                    else -> null
                }
                else -> null
            }
            if (outcome != null) {
                val trace = info.optJSONObject("visionTrace")
                val duration = if (trace != null && trace.optInt("generatedTokens") > 0 && trace.has("elapsedMs"))
                    " " + words(R.string.vision_time, trace.getLong("elapsedMs") / 1000.0) else ""
                add(Finding(info.optionalString("model") ?: words(R.string.timeline_vision), words(outcome) + duration))
            }
            info.optJSONObject("memory")?.optionalString("label")?.let {
                add(Finding(words(R.string.timeline_memory), words(R.string.memory_used, it)))
            }
        }
        val evidence = info.optJSONArray("evidence")?.objects().orEmpty()
        if (evidence.isNotEmpty()) {
            val quotes = evidence.map { it.getString("quote") }.distinct()
            add(Finding(words(R.string.printed_evidence), quotes.joinToString("\n") { "“$it”" }))
        }
    }
    // These are the server's latest findings. The separate audit retains previous versions.
    detail.optJSONArray("agents")?.objects()?.forEach {
        add(Finding(it.getString("agent"), it.getString("message")))
    }
}

@Composable
internal fun InvestigationTimeline(detail: JSONObject, words: Wording) {
    val trail = investigationTrail(detail, words)
    if (trail.isEmpty()) return
    Text(words(R.string.agent_checks), style = MaterialTheme.typography.titleMedium)
    Column(
        Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        if (words.marathi) Text(words(R.string.evidence_fallback), color = Muted, style = MaterialTheme.typography.labelMedium)
        trail.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(24.dp).background(Leaf.copy(alpha = .32f), CircleShape), contentAlignment = Alignment.Center) {
                    Text((index + 1).toString(), color = Jade, style = MaterialTheme.typography.labelMedium)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(step.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(step.detail, color = SecondaryInk, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
internal fun DecisionBalances(detail: JSONObject, words: Wording) {
    val bill = detail.getJSONObject("invoice")
    val order = detail.optJSONObject("purchaseOrder")
    if (bill.optString("reasonCode") == "order_balance_exceeded" && order != null) {
        order.optionalLong("remainingPaise")?.let { remaining ->
            BalancePanel(words(R.string.order_left, paise(remaining))) {
                order.optionalLong("paidPaise")?.let { Text(words(R.string.order_paid, paise(it))) }
                order.optionalLong("reservedPaise")?.let { Text(words(R.string.reserved, paise(it))) }
            }
        }
    }
    val cash = detail.optJSONObject("cashProjection") ?: return
    val shortfall = cash.optionalLong("shortfallPaise") ?: return
    if (shortfall <= 0) return
    BalancePanel(words(R.string.reserve_gap, paise(shortfall))) {
        cash.optionalLong("requestedPaise")?.let { Text(words(R.string.payment_requested, paise(it))) }
        cash.optionalLong("recurringPaise")?.takeIf { it > 0 }?.let { Text(words(R.string.recurring_amount, paise(it))) }
        cash.optionalLong("otherBillsPaise")?.takeIf { it > 0 }?.let { Text(words(R.string.other_bills, paise(it))) }
        cash.optionalLong("projectedPaise")?.let { Text(words(R.string.cash_projected, paise(it))) }
        cash.optionalLong("floorPaise")?.let { Text(words(R.string.cash_floor, paise(it))) }
        if (bill.optString("status") == "held" && bill.optString("reasonCode") == "owner_approval_required") {
            cash.optionalLong("safeToPayPaise")?.let { Text(words(R.string.cash_limit, paise(it)), fontWeight = FontWeight.SemiBold) }
            Text(words(R.string.cash_guidance), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BalancePanel(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(Leaf.copy(alpha = .13f), RoundedCornerShape(14.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = Amber)
        content()
    }
}
