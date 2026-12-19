package com.vedant.dhanora

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal const val MAX_BILL_BYTES = 4_000_000

internal fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
internal fun JSONObject.optionalString(key: String): String? = if (isNull(key)) null else getString(key)
internal fun JSONObject.optionalLong(key: String): Long? = if (isNull(key)) null else getLong(key)

internal data class Draft(val name: String, val mime: String, val key: String, val file: File)
internal data class Session(val endpoint: String, val token: String, val shopId: String? = null) {
    // Do not persist tokens or share pending work between different credentials.
    val account: String = MessageDigest.getInstance("SHA-256")
        .digest((endpoint + "\n" + token).toByteArray()).joinToString("") { "%02x".format(it) }
    val slot get() = "connected-$account-$shopId"
}

internal data class Shop(val id: String, val name: String, val limit: Long, val paused: Boolean, val notice: String)
internal data class ShopDirectory(val items: List<Shop>, val canCreate: Boolean, val suppliers: List<Pair<String, String>>, val role: String)
internal data class Dashboard(val budget: JSONObject, val bills: List<JSONObject>, val suppliers: List<JSONObject>, val nextCursor: String? = null)

internal class ServiceError(val status: Int, val code: String, message: String) : Exception(message)

internal interface BillsRepository {
    fun dashboard(): Dashboard
    fun detail(id: String): JSONObject
    fun original(id: String, output: File): String
    fun upload(draft: Draft): JSONObject
    fun review(id: String, key: String, body: JSONObject): JSONObject
}

internal fun billEndpoint(value: String): String {
    val uri = URI(value.trim())
    require(uri.scheme == "https" && uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null)
    return value.trim().trimEnd('/') + if (uri.path.trimEnd('/').endsWith("/api/v1")) "" else "/api/v1"
}

internal class ConnectedBills(private val session: Session) : BillsRepository {
    private fun request(path: String, method: String = "GET", key: String? = null,
                        type: String? = null, write: ((java.io.OutputStream) -> Unit)? = null): JSONObject {
        val connection = URI(session.endpoint + path).toURL().openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = 10_000
            connection.readTimeout = if (method == "POST") 160_000 else 25_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("X-Dhanora-Android", "2")
            session.shopId?.let { connection.setRequestProperty("X-Dhanora-Shop", it) }
            if (session.token.isNotBlank()) connection.setRequestProperty("Authorization", "Bearer ${session.token}")
            connection.setRequestProperty("Accept", "application/json")
            if (key != null) connection.setRequestProperty("Idempotency-Key", key)
            if (write != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", type)
                connection.setChunkedStreamingMode(16 * 1024)
                connection.outputStream.use(write)
            }
            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() }
            val json = body?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (status !in 200..299 || json == null) {
                throw ServiceError(status, json?.optString("code").orEmpty(), json?.optString("message") ?: "HTTP $status")
            }
            return json
        } finally {
            connection.disconnect()
        }
    }

    fun desk() = request("/desk")
    fun activity() = request("/activity")
    fun action(body: JSONObject, key: String): JSONObject {
        val path = when (body.optString("action")) {
            "run" -> "/run"
            "demo" -> "/demo"
            "login" -> "/login"
            else -> "/desk"
        }
        return request(path, "POST", key, "application/json") { it.write(body.toString().toByteArray()) }
    }

    fun export(format: String): String {
        require(format in listOf("csv", "tally", "zoho"))
        val c = URI(session.endpoint + "/export?format=" + format).toURL().openConnection() as HttpURLConnection
        try {
            c.instanceFollowRedirects = false
            c.connectTimeout = 10000
            c.readTimeout = 30000
            c.setRequestProperty("Authorization", "Bearer " + session.token)
            c.setRequestProperty("X-Dhanora-Shop", requireNotNull(session.shopId))
            c.setRequestProperty("X-Dhanora-Android", "2")
            if (c.responseCode != 200) throw ServiceError(c.responseCode, "export_failed", "Could not save report.")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    fun shops(): ShopDirectory {
        val response = request("/shops")
        return ShopDirectory(
            response.getJSONArray("items").objects().map {
                Shop(it.getString("id"), it.getString("name"), it.getLong("weeklyLimitPaise"),
                    it.getBoolean("paused"), it.getString("notice"))
            }, response.getBoolean("canCreate"),
            response.getJSONArray("supplierOptions").objects().map { it.getString("id") to it.getString("name") }, response.getString("role")
        )
    }

    fun createShop(name: String, limitPaise: Long, suppliers: List<String>, key: String): String {
        val body = JSONObject().put("name", name.trim()).put("weeklyLimitPaise", limitPaise).put("supplierIds", JSONArray(suppliers))
        return request("/shops", "POST", key, "application/json") {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }.getString("id")
    }

    fun ask(message: String, language: String, context: JSONArray = JSONArray()) =
        request("/assistant", "POST", type = "application/json") {
            val body = JSONObject().put("message", message).put("language", language).put("context", context)
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

    override fun dashboard(): Dashboard {
        val budget = request("/budget")
        check(session.shopId == null || budget.getString("merchantId") == session.shopId)
        val suppliers = request("/suppliers").getJSONArray("items").objects()
        val page = request("/invoices")
        return Dashboard(budget, page.getJSONArray("items").objects(), suppliers, page.optionalString("nextCursor"))
    }

    fun nextPage(dashboard: Dashboard): Dashboard {
        val cursor = dashboard.nextCursor ?: return dashboard
        val page = request("/invoices?cursor=" + android.net.Uri.encode(cursor))
        val rows = dashboard.bills + page.getJSONArray("items").objects()
        return dashboard.copy(bills = rows.distinctBy { it.getString("id") }, nextCursor = page.optionalString("nextCursor"))
    }
    override fun detail(id: String) = request("/invoices/${android.net.Uri.encode(id)}")

    override fun original(id: String, output: File) = document(id, output, "document")
    fun evidence(id: String, output: File) = document(id, output, "evidence")

    private fun document(id: String, output: File, kind: String): String {
        val url = URI(session.endpoint + "/invoices/" + android.net.Uri.encode(id) + "/" + kind).toURL()
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 10_000
            connection.readTimeout = 25_000
            connection.setRequestProperty("X-Dhanora-Android", "2")
            session.shopId?.let { connection.setRequestProperty("X-Dhanora-Shop", it) }
            connection.setRequestProperty("Authorization", "Bearer ${session.token}")
            if (connection.responseCode != 200) throw ServiceError(connection.responseCode, "original_error", "")
            val type = connection.contentType.orEmpty().substringBefore(';')
            require(type in listOf("image/jpeg", "image/png", "application/pdf", "text/plain"))
            connection.inputStream.use { input -> output.outputStream().use { stream ->
                val buffer = ByteArray(8192)
                var size = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    size += read
                    require(size <= MAX_BILL_BYTES)
                    stream.write(buffer, 0, read)
                }
            } }
            return type
        } finally { connection.disconnect() }
    }
    override fun upload(draft: Draft) = uploadFile(draft, false)
    fun uploadFile(draft: Draft, inbox: Boolean): JSONObject {
        val boundary = "Dhanora-" + java.util.UUID.randomUUID()
        return request(if (inbox) "/inbox" else "/invoices", "POST", draft.key, "multipart/form-data; boundary=$boundary") { stream ->
            stream.write(("--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"bill\"\r\n" +
                "Content-Type: ${draft.mime}\r\n\r\n").toByteArray())
            draft.file.inputStream().use { it.copyTo(stream) }
            stream.write("\r\n--$boundary--\r\n".toByteArray())
        }
    }
    override fun review(id: String, key: String, body: JSONObject) =
        request("/invoices/${android.net.Uri.encode(id)}/review", "POST", key, "application/json") {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }
}

internal class LocalBills(private val context: Context) : BillsRepository {
    private val prefs = context.getSharedPreferences("dhanora_local", Context.MODE_PRIVATE)
    private val fixture = context.assets.open("demo.json").bufferedReader().use { JSONObject(it.readText()) }
    private val snapshot = fixture.getJSONObject("completedSnapshot")
    private val cases = fixture.getJSONArray("replayCases").objects()
    private val local = JSONObject(prefs.getString("bills", "{}")!!)
    private val requests = JSONObject(prefs.getString("requests", "{}")!!)

    private fun save() {
        check(prefs.edit().putString("bills", local.toString()).putString("requests", requests.toString()).commit())
    }
    override fun dashboard(): Dashboard {
        val bills = local.keys().asSequence().toList().reversed().map { id ->
            val detail = local.getJSONObject(id)
            JSONObject(detail.getJSONObject("invoice").toString()).apply {
                detail.optJSONObject("purchaseOrder")?.let { put("expectedPaise", it.getLong("expectedPaise")) }
            }
        }
        val spent = bills.filter { it.getString("status") == "paid" }.sumOf { it.getLong("amountPaise") }
        val budget = JSONObject(fixture.getJSONObject("initialBudget").toString())
        budget.put("spentPaise", spent).put("remainingPaise", budget.getLong("limitPaise") - spent)
        return Dashboard(budget, bills, snapshot.getJSONObject("suppliers").getJSONArray("items").objects())
    }
    override fun detail(id: String): JSONObject {
        val bill = if (id == fixture.getJSONObject("trustedSeed").getString("historicalPaidInvoiceId")) {
            snapshot.getJSONObject("invoiceDetailsById").getJSONObject(id)
        } else local.getJSONObject(id)
        return JSONObject(bill.toString()).also { result ->
            cases.find { it.optString("resultInvoiceId") == id }?.optJSONObject("extractedFields")
                ?.optionalString("documentDestinationRef")?.let { result.put("submittedDestination", "•••• " + it.takeLast(4)) }
        }
    }
    override fun original(id: String, output: File): String {
        val sample = cases.first { it.getString("resultInvoiceId") == id }.getJSONArray("files").getJSONObject(0)
        context.assets.open(sample.getString("path")).use { input -> output.outputStream().use { input.copyTo(it) } }
        return sample.getString("mediaType")
    }
    override fun upload(draft: Draft): JSONObject {
        requests.optJSONObject(draft.key)?.let { return JSONObject(it.toString()) }
        val hash = MessageDigest.getInstance("SHA-256").digest(draft.file.readBytes()).joinToString("") { "%02x".format(it) }
        val sample = cases.find { item -> item.getJSONArray("files").objects().any { it.getString("sha256") == hash } }
            ?: throw ServiceError(422, "local_unknown_document", "Use a supplied sample for local verification.")
        val id = sample.getString("resultInvoiceId")
        if (local.has(id)) return detail(id)
        if (cases.firstOrNull { !local.has(it.getString("resultInvoiceId")) }?.getString("resultInvoiceId") != id) {
            throw ServiceError(422, "local_sample_order", "Submit the samples in their numbered order.")
        }
        val bill = JSONObject(snapshot.getJSONObject("invoiceDetailsById").getJSONObject(id).toString())
        local.put(id, bill)
        requests.put(draft.key, bill)
        save()
        return detail(id)
    }
    override fun review(id: String, key: String, body: JSONObject): JSONObject {
        requests.optJSONObject(key)?.let { return JSONObject(it.toString()) }
        val row = detail(id)
        val bill = row.getJSONObject("invoice")
        if (bill.getInt("version") != body.getInt("expectedVersion") || bill.getString("status") != "held") {
            throw ServiceError(409, "stale_review", "Reload this bill before reviewing.")
        }
        if (body.getString("action") != "reject") throw ServiceError(422, "local_reject_only", "Use the connected sandbox for approval.")
        bill.put("status", "rejected").put("reasonCode", "owner_rejected")
            .put("summary", "The owner rejected this bill. No payment was sent.")
            .put("version", bill.getInt("version") + 1)
        row.getJSONArray("audit").put(JSONObject().put("id", key).put("code", "owner_reject")
            .put("actor", "local-demo-owner").put("at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.format(Date()))
            .put("message", body.optString("note").ifBlank { "Owner rejected the bill." }))
        local.put(id, row)
        requests.put(key, row)
        save()
        return detail(id)
    }
}
