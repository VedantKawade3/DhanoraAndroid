package com.vedant.dhanora

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class InvestigationTimelineTest {
    @Test
    fun renderingIsBasedOnRecordedActionsAndQuotedEvidence() {
        val words = Wording(RuntimeEnvironment.getApplication(), false)
        val info = JSONObject().put("reader", "ocr").put("retried", true)
            .put("visionOutcome", "matched").put("model", "Vision")
            .put("visionTrace", JSONObject().put("elapsedMs", 14300).put("generatedTokens", 6))
            .put("evidence", JSONArray().put(JSONObject().put("field", "purchase order reference").put("quote", "Buyer ref: PO-101")))
        val detail = JSONObject().put("investigation", info)
            .put("agents", JSONArray().put(JSONObject().put("agent", "Supervisor").put("message", "Approval required.")))
        val trail = investigationTrail(detail, words)
        assertEquals(5, trail.size)
        assertTrue(trail[0].detail.contains("OCR"))
        assertTrue(trail[1].detail.contains("repeated OCR"))
        assertTrue(trail[2].detail.contains("matched printed evidence"))
        assertTrue(trail[2].detail.contains("14.3 s"))
        assertTrue(trail[3].detail.contains("Buyer ref: PO-101"))
        assertEquals("Approval required.", trail.last().detail)
        detail.put("invoice", JSONObject().put("reasonCode", "po_mismatch"))
        assertTrue(investigationTrail(detail, words)[2].detail.contains("approval is unavailable"))
        val marathi = Wording(RuntimeEnvironment.getApplication(), true)
        assertTrue(investigationTrail(detail, marathi)[2].detail.contains("मंजुरी देता येत नाही"))
        info.remove("evidence")
        assertTrue(investigationTrail(detail, words)[2].detail.contains("could not be verified"))
    }

    @Test
    fun noInventedInferenceOrRetryOnLegacyAndUntrustedDocuments() {
        val words = Wording(RuntimeEnvironment.getApplication(), false)
        val info = JSONObject().put("steps", JSONArray().put("Legacy step"))
        val detail = JSONObject().put("investigation", info)
        assertEquals("Legacy step", investigationTrail(detail, words).single().detail)
        info.put("reader", "pdf_text").put("visionOutcome", "skipped").put("visionReason", "instruction")
        val trail = investigationTrail(detail, words)
        assertEquals(2, trail.size)
        assertTrue(trail.last().detail.contains("Skipped inference"))
        info.put("visionOutcome", "unavailable").put("visionConsulted", true)
        assertTrue(investigationTrail(detail, words).last().detail.contains("No prediction accepted"))
    }

    @Test
    fun exhaustedOrderStopsAtCheckFiveInBothLanguages() {
        val invoice = JSONObject().put("status", "blocked").put("reasonCode", "order_balance_exceeded")
        assertEquals(listOf("pass", "pass", "pass", "pass", "block", "skipped", "skipped"), invoiceTrail(invoice))
        val reason = requireNotNull(reasonResource(invoice.getString("reasonCode")))
        assertTrue(Wording(RuntimeEnvironment.getApplication(), false)(reason).contains("insufficient balance"))
        assertTrue(Wording(RuntimeEnvironment.getApplication(), true)(reason).contains("शिल्लक"))
    }
}
