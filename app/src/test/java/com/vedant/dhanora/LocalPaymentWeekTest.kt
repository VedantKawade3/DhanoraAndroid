package com.vedant.dhanora

import android.app.Application
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LocalPaymentWeekTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun sample(name: String): Draft {
        val file = File(app.cacheDir, name)
        app.assets.open("samples/$name").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return Draft(name, "application/pdf", "upload-$name", file)
    }

    @Test
    fun sampleWeekPersistsDecisionsAndRejectsChangedPayeeWithoutSpending() {
        val store = LocalBills(app)
        val cases = listOf(
            Triple("01-grocery.pdf", "paid", "verified"),
            Triple("02-dairy.pdf", "paid", "verified"),
            Triple("03-duplicate.pdf", "blocked", "duplicate_invoice"),
            Triple("04-changed-payee.pdf", "held", "payee_changed"),
            Triple("05-amount-difference.pdf", "held", "po_mismatch"),
            Triple("06-budget.pdf", "blocked", "budget_exceeded")
        )
        val details = cases.associate { (name, status, reason) ->
            val draft = sample(name)
            val detail = store.upload(draft)
            val invoice = detail.getJSONObject("invoice")
            assertEquals(status, invoice.getString("status"))
            assertEquals(reason, invoice.getString("reasonCode"))
            assertEquals(status == "paid", !detail.isNull("sandboxPaymentId"))
            val retry = store.upload(draft).getJSONObject("invoice")
            assertEquals(invoice.getString("id"), retry.getString("id"))
            name to invoice
        }

        val reopened = LocalBills(app)
        val dashboard = reopened.dashboard()
        assertEquals(6, dashboard.bills.size)
        assertEquals(3_250_000L, dashboard.budget.getLong("spentPaise"))
        assertEquals(1_750_000L, dashboard.budget.getLong("remainingPaise"))

        val changed = details.getValue("04-changed-payee.pdf")
        val id = changed.getString("id")
        val body = JSONObject().put("expectedVersion", changed.getInt("version"))
        val failure = assertThrows(ServiceError::class.java) {
            reopened.review(id, "held-approve", body.put("action", "approve"))
        }
        assertEquals(422, failure.status)
        body.put("action", "reject").put("note", "Supplier confirmed the original account.")
        reopened.review(id, "held-reject", body)
        val again = LocalBills(app)
        again.review(id, "held-reject", body)
        val result = again.detail(id)
        assertEquals("rejected", result.getJSONObject("invoice").getString("status"))
        assertTrue(result.isNull("sandboxPaymentId"))
        val events = result.getJSONArray("audit").objects().filter { it.getString("code") == "owner_reject" }
        assertEquals(listOf(body.getString("note")), events.map { it.getString("message") })
        assertEquals(1_750_000L, again.dashboard().budget.getLong("remainingPaise"))
    }

    @Test
    fun outOfOrderSampleLeavesTheLedgerEmpty() {
        val store = LocalBills(app)
        val error = assertThrows(ServiceError::class.java) { store.upload(sample("06-budget.pdf")) }
        assertEquals("local_sample_order", error.code)
        assertTrue(LocalBills(app).dashboard().bills.isEmpty())
        assertEquals(5_000_000L, store.dashboard().budget.getLong("remainingPaise"))
    }
}
