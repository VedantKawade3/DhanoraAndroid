package com.vedant.dhanora

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.URI

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ConnectedPaymentReviewTest {
    @Test
    fun uploadsReviewsAndRetriesAgainstAnEmptyLocalWebSandbox() {
        val origin = System.getenv("DHANORA_TEST_HTTPS_ORIGIN").orEmpty()
        assumeTrue("Set a dedicated local test origin to run the two-repository test.", origin.isNotEmpty())
        require(URI(origin).host in setOf("127.0.0.1", "localhost"))
        val endpoint = billEndpoint(origin)
        val token = requireNotNull(System.getenv("DHANORA_TEST_TOKEN"))
        val client = ConnectedBills(Session(endpoint, token))
        val app = RuntimeEnvironment.getApplication()
        val start = client.dashboard()
        assertTrue(start.bills.isEmpty())
        assertEquals(5_000_000L, start.budget.getLong("remainingPaise"))

        fun upload(name: String): JSONObject {
            val file = File(app.cacheDir, name)
            app.assets.open("samples/$name").use { input -> file.outputStream().use { input.copyTo(it) } }
            return client.upload(Draft(name, "application/pdf", "connected-$name", file))
        }
        val paid = upload("01-grocery.pdf")
        assertEquals("paid", paid.getJSONObject("invoice").getString("status"))
        assertEquals(paid.getString("sandboxPaymentId"), upload("01-grocery.pdf").getString("sandboxPaymentId"))
        val held = upload("04-changed-payee.pdf").getJSONObject("invoice")
        assertEquals("payee_changed", held.getString("reasonCode"))
        val id = held.getString("id")
        assertEquals("Cash flow", paid.getJSONArray("agents").getJSONObject(1).getString("agent"))
        val reviewList = client.ask("Which bills need review?", "en")
        assertEquals(id, reviewList.getJSONArray("context").getString(0))
        val explanation = client.ask("Why?", "en", reviewList.getJSONArray("context"))
        assertTrue(explanation.getString("answer").contains("destination changed"))
        assertTrue(client.ask("किती शिल्लक आहे?", "mr").getString("answer").contains("31,500"))
        assertTrue(client.ask("Can I afford ₹5,000?", "en").getString("answer").contains("26,500"))
        val body = JSONObject().put("expectedVersion", held.getInt("version"))
        assertEquals(422, assertThrows(ServiceError::class.java) {
            client.review(id, "owner-approve", body.put("action", "approve"))
        }.status)
        client.review(id, "owner-reject", body.put("action", "reject"))
        val refreshed = ConnectedBills(Session(endpoint, token))
        val result = refreshed.detail(id)
        assertEquals("rejected", result.getJSONObject("invoice").getString("status"))
        assertTrue(result.isNull("sandboxPaymentId"))
        assertTrue(result.getJSONArray("audit").objects().any { it.getString("code") == "owner_reject" })
        val end = refreshed.dashboard()
        assertEquals(2, end.bills.size)
        assertEquals(3_150_000L, end.budget.getLong("remainingPaise"))

        val alternate = File(requireNotNull(System.getenv("DHANORA_TEST_ORDER_PDF")))
        val question = client.upload(Draft(alternate.name, "application/pdf", "alternate-order-test", alternate))
        assertEquals("purchaseOrderId", question.getJSONObject("investigation").getString("answerField"))
        assertEquals("Dhanora Page v1", question.getJSONObject("investigation").getJSONObject("routing").getString("model"))
        val pending = question.getJSONObject("invoice")
        val response = client.review(pending.getString("id"), "clarify-order-test", JSONObject()
            .put("action", "clarify").put("note", "PO-101").put("expectedVersion", pending.getInt("version")))
        assertEquals("owner_approval_required", response.getJSONObject("invoice").getString("reasonCode"))
        assertEquals(3_150_000L, client.dashboard().budget.getLong("remainingPaise"))
        client.review(pending.getString("id"), "approve-order-test", JSONObject()
            .put("action", "approve").put("expectedVersion", response.getJSONObject("invoice").getInt("version")))
        val learned = client.upload(Draft(alternate.name, "application/pdf", "repeat-label-test", alternate))
        assertEquals("buyer ref", learned.getJSONObject("investigation").getJSONObject("memory").getString("label"))
        assertEquals("duplicate_invoice", learned.getJSONObject("invoice").getString("reasonCode"))
        assertEquals(1_300_000L, client.dashboard().budget.getLong("remainingPaise"))
    }
}
