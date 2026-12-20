package com.vedant.dhanora

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Verify packaged documents, Android storage and the offline review boundary on a device. */
class SandboxLedgerTest {
    @Test
    fun replaySurvivesReopeningAndCannotPayAChangedAccount() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val slot = "test-" + UUID.randomUUID()
        val context = object : ContextWrapper(app) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                app.getSharedPreferences(slot, Context.MODE_PRIVATE)
        }
        val file = File.createTempFile("sample-", ".pdf", app.cacheDir)
        try {
            val samples = listOf("01-grocery", "02-dairy", "03-duplicate", "04-changed-payee")
            val reasons = listOf("verified", "verified", "duplicate_invoice", "payee_changed")
            for ((index, sample) in samples.withIndex()) {
                app.assets.open("samples/$sample.pdf").use { stream ->
                    file.outputStream().use { stream.copyTo(it) }
                }
                val draft = Draft("$sample.pdf", "application/pdf", sample, file)
                val bill = LocalBills(context).upload(draft).getJSONObject("invoice")
                assertEquals(reasons[index], bill.getString("reasonCode"))
                val again = LocalBills(context).upload(draft)
                assertEquals(bill.getString("id"), again.getJSONObject("invoice").getString("id"))
                if (index == 3) {
                    val body = org.json.JSONObject().put("action", "approve")
                        .put("expectedVersion", bill.getInt("version"))
                    val error = runCatching {
                        LocalBills(context).review(bill.getString("id"), "unsafe", body)
                    }.exceptionOrNull()
                    assertTrue(error is ServiceError && error.status == 422)
                    assertTrue(again.isNull("sandboxPaymentId"))
                }
            }
            val result = LocalBills(context).dashboard()
            assertEquals(4, result.bills.size)
            assertEquals(1_750_000L, result.budget.getLong("remainingPaise"))
        } finally {
            file.delete()
            app.deleteSharedPreferences(slot)
        }
    }
}
