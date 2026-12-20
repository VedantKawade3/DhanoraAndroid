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
        val annotated = File(app.cacheDir, "evidence.jpg")
        assertEquals("image/jpeg", client.evidence(id, annotated))
        assertTrue(annotated.length() > 1000)
        assertEquals("owner", client.desk().getString("role"))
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
        val blocked = response.getJSONObject("invoice")
        assertEquals("order_balance_exceeded", blocked.getString("reasonCode"))
        assertEquals("blocked", blocked.getString("status"))
        assertEquals("block", invoiceTrail(blocked)[4])
        assertEquals(0L, response.getJSONObject("purchaseOrder").getLong("remainingPaise"))
        assertTrue(response.isNull("sandboxPaymentId"))
        assertEquals(409, assertThrows(ServiceError::class.java) {
            client.review(blocked.getString("id"), "approve-exhausted-order", JSONObject()
                .put("action", "approve").put("expectedVersion", blocked.getInt("version")))
        }.status)
        assertEquals(3_150_000L, client.dashboard().budget.getLong("remainingPaise"))

        val report = client.action(JSONObject().put("action", "demo").put("scenario", "week"), "isolated-week")
        val metrics = report.getJSONObject("labelledMetrics")
        assertEquals(7, metrics.getInt("documents"))
        assertEquals(7, metrics.getInt("compliantDecisions"))
        assertEquals(7, metrics.getInt("matchedOrders"))
        assertEquals(0, metrics.getInt("unsafeApprovals"))
        assertEquals(2, report.getInt("threatsTotal"))
        assertEquals(3_150_000L, client.dashboard().budget.getLong("remainingPaise"))

        val directory = client.shops()
        assertTrue(directory.canCreate)
        assertEquals("Patil Kirana", directory.items.first().name)
        val id2 = client.createShop("नवीन दुकान", 2_000_000L, listOf("supplier-01"), "create-second-shop")
        assertEquals(id2, client.createShop("नवीन दुकान", 2_000_000L, listOf("supplier-01"), "create-second-shop"))
        val second = ConnectedBills(Session(endpoint, token, id2))
        assertEquals(directory.items.size + 1, second.shops().items.size)
        assertTrue(second.dashboard().bills.isEmpty())
        assertEquals(1, second.dashboard().suppliers.size)
        assertTrue(second.ask("किती शिल्लक आहे?", "mr").getString("answer").contains("20,000"))
        assertEquals(404, assertThrows(ServiceError::class.java) { second.detail(id) }.status)
        val file = File(app.cacheDir, "01-grocery.pdf")
        val other = second.upload(Draft(file.name, "application/pdf", "connected-01-grocery.pdf", file))
        assertEquals("paid", other.getJSONObject("invoice").getString("status"))
        val original = File(app.cacheDir, "saved-second.pdf")
        val secondId = other.getJSONObject("invoice").getString("id")
        assertEquals("application/pdf", second.original(secondId, original))
        assertTrue(file.readBytes().contentEquals(original.readBytes()))
        assertEquals(404, assertThrows(ServiceError::class.java) { client.original(secondId, original) }.status)
        assertEquals(150_000L, second.dashboard().budget.getLong("remainingPaise"))
        assertEquals(3_150_000L, client.dashboard().budget.getLong("remainingPaise"))
        assertTrue(Session(endpoint, token, id2).slot != Session(endpoint, token, directory.items.first().id).slot)
        assertTrue(Session(endpoint, token, id2).slot != Session(endpoint, "other", id2).slot)
        val unseen = second.upload(Draft(alternate.name, "application/pdf", "repeat-label-test", alternate))
        assertEquals("purchaseOrderId", unseen.getJSONObject("investigation").getString("answerField"))

        assertTrue(second.export("csv").contains("18500.00"))
        val queued = Draft(file.name, "application/pdf", "only-queue-never-pay", file)
        val job = second.uploadFile(queued, true)
        assertEquals(job.getString("job"), second.uploadFile(queued, true).getString("job"))
        assertEquals(150_000L, second.dashboard().budget.getLong("remainingPaise"))

        // A fresh ledger still accepts the same order and learns an approved correction.
        val freshId = client.createShop("Training", 5_000_000L, listOf("supplier-01"), "training-shop")
        val fresh = ConnectedBills(Session(endpoint, token, freshId))
        val first = fresh.upload(Draft(alternate.name, "application/pdf", "first-label", alternate)).getJSONObject("invoice")
        val clarified = fresh.review(first.getString("id"), "clarify-order-test", JSONObject()
            .put("action", "clarify").put("note", "PO-101").put("expectedVersion", first.getInt("version")))
        assertEquals("owner_approval_required", clarified.getJSONObject("invoice").getString("reasonCode"))
        fresh.review(first.getString("id"), "approve-order-test", JSONObject()
            .put("action", "approve").put("expectedVersion", clarified.getJSONObject("invoice").getInt("version")))
        val learned = fresh.upload(Draft(alternate.name, "application/pdf", "repeat-label-test", alternate))
        assertEquals("buyer ref", learned.getJSONObject("investigation").getJSONObject("memory").getString("label"))
        assertEquals("duplicate_invoice", learned.getJSONObject("invoice").getString("reasonCode"))
        assertEquals(3_150_000L, fresh.dashboard().budget.getLong("remainingPaise"))

        val cashId = client.createShop("Reserve", 5_000_000L, listOf("supplier-01"), "cash-shop")
        val cash = ConnectedBills(Session(endpoint, token, cashId))
        fun change(operation: JSONObject) = cash.action(operation.put("revision", cash.desk().get("revision")),
            "config-" + operation.getString("action"))
        change(JSONObject().put("action", "cash").put("opening", "30000").put("floor", "5000")
            .put("inflow", "0").put("outflow", "0"))
        change(JSONObject().put("action", "repeat").put("name", "Restock").put("confirm", "SCHEDULE")
            .put("supplier", "supplier-01").put("days", "30").put("amount", "10000").put("due", "2026-12-08"))
        val warning = cash.upload(Draft(file.name, "application/pdf", "will-fall-short", file))
        val cashBill = warning.getJSONObject("invoice")
        assertEquals("held", cashBill.getString("status"))
        val projection = warning.getJSONObject("cashProjection")
        assertEquals(350_000L, projection.getLong("shortfallPaise"))
        assertEquals(1_500_000L, projection.getLong("safeToPayPaise"))
        assertEquals("cash_reserve", assertThrows(ServiceError::class.java) {
            cash.review(cashBill.getString("id"), "unsafe-approval", JSONObject().put("action", "approve")
                .put("expectedVersion", cashBill.getInt("version")))
        }.code)
        assertEquals(5_000_000L, cash.dashboard().budget.getLong("remainingPaise"))

        // Apply an admin change on the isolated web server while this Android session stays open.
        val request = URI("$endpoint/admin").toURL().openConnection() as java.net.HttpURLConnection
        try {
            request.requestMethod = "POST"
            request.setRequestProperty("Authorization", "Bearer " + requireNotNull(System.getenv("DHANORA_ADMIN_TOKEN")))
            request.setRequestProperty("X-Dhanora-Shop", id2)
            request.setRequestProperty("Idempotency-Key", "pause-connected-shop")
            request.setRequestProperty("Content-Type", "application/json")
            request.doOutput = true
            val change = JSONObject().put("action", "save").put("id", id2).put("revision", 1)
                .put("name", "नवीन दुकान").put("weeklyLimitPaise", 2_100_000).put("approvalAbovePaise", 0)
                .put("paused", true).put("notice", "Stock check").put("supplierIds", org.json.JSONArray(listOf("supplier-01")))
            request.outputStream.use { it.write(change.toString().toByteArray()) }
            assertEquals(200, request.responseCode)
        } finally { request.disconnect() }
        val paused = second.shops().items.single { it.id == id2 }
        assertTrue(paused.paused)
        assertEquals("Stock check", paused.notice)
        assertEquals(250_000L, second.dashboard().budget.getLong("remainingPaise"))
        assertEquals(423, assertThrows(ServiceError::class.java) {
            second.upload(Draft(file.name, "application/pdf", "new-while-paused", file))
        }.status)
    }
}
