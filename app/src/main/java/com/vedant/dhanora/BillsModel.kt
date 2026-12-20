package com.vedant.dhanora

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID

internal data class Failure(val code: String, val message: String? = null)
internal data class Screen(
    val dashboard: Dashboard? = null,
    val detail: JSONObject? = null,
    val draft: Draft? = null,
    val desk: JSONObject? = null,
    val operation: JSONObject? = null,
    val queuedDraft: Boolean = false,
    val connected: Boolean = false,
    val shops: ShopDirectory? = null,
    val shop: Shop? = null,
    val workspace: String = "local",
    val busy: Boolean = false,
    val conversation: List<AssistantTurn> = emptyList(),
    val failure: Failure? = null
)

internal class BillsModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("dhanora_workspace", 0)
    private val directory = File(app.noBackupFilesDir, "drafts").also { it.mkdirs() }
    private var session: Session? = null
    private var local: LocalBills? = null
    private fun localRepo() = local ?: LocalBills(app).also { local = it }
    private fun repository() = session?.let(::ConnectedBills) ?: localRepo()
    private fun slot(connected: Boolean) = if (connected) requireNotNull(session).slot else "local"
    var screen by mutableStateOf(Screen(draft = loadDraft(false)))
        private set
    var marathi by mutableStateOf(prefs.getBoolean("marathi", false))
        private set
    var endpoint by mutableStateOf(prefs.getString("endpoint", "").orEmpty())
        private set

    init { refresh() }

    fun language(value: Boolean) {
        marathi = value
        prefs.edit().putBoolean("marathi", value).apply()
    }

    private fun loadDraft(connected: Boolean): Draft? {
        val slot = slot(connected)
        val key = prefs.getString("$slot-key", null) ?: return null
        val file = File(directory, key)
        return if (file.isFile) Draft(prefs.getString("$slot-name", "Bill")!!, prefs.getString("$slot-mime", "")!!, key, file) else null
    }

    private fun saveDraft(connected: Boolean, name: String, mime: String, input: InputStream): Draft {
        if (mime !in setOf("application/pdf", "image/jpeg", "image/png")) throw ServiceError(415, "unsupported_media_type", "")
        val old = loadDraft(connected)
        val key = UUID.randomUUID().toString()
        val file = File(directory, key)
        try {
            file.outputStream().use { output ->
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_BILL_BYTES) throw ServiceError(413, "file_too_large", "")
                    output.write(buffer, 0, count)
                }
                if (total == 0) throw ServiceError(400, "missing_file", "")
            }
            val slot = slot(connected)
            check(prefs.edit().putString("$slot-key", key).putString("$slot-name", name).putString("$slot-mime", mime).commit())
        } catch (error: Exception) {
            file.delete()
            throw error
        }
        old?.file?.delete()
        return Draft(name, mime, key, file)
    }

    private fun clearDraft(connected: Boolean) {
        val old = loadDraft(connected) ?: return
        check(prefs.edit().remove("${slot(connected)}-key").commit())
        old.file.delete()
    }

    private fun launch(networkFailure: String = "network", action: suspend (Screen) -> Screen) {
        if (screen.busy) return
        val previous = screen
        screen = previous.copy(busy = true, failure = null)
        viewModelScope.launch {
            try {
                screen = action(previous).copy(busy = false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: ServiceError) {
                if (error.status == 401 && previous.connected && error.code != "invalid_login") {
                    session = null
                    val dashboard = withContext(Dispatchers.IO) { localRepo().dashboard() }
                    screen = Screen(dashboard = dashboard, draft = loadDraft(false), failure = Failure("session_expired"))
                } else {
                    val code = error.code.takeUnless { it.isBlank() || it == "network" } ?: networkFailure
                    val current = if (code == "shop_paused") previous.shop?.copy(paused = true) else previous.shop
                    screen = previous.copy(shop = current, busy = false, failure = Failure(code, error.message))
                }
            } catch (_: Exception) {
                screen = previous.copy(busy = false, failure = Failure(networkFailure))
            }
        }
    }

    fun ask(message: String, language: String = if (marathi) "mr" else "en") = launch { previous ->
        val client = ConnectedBills(session ?: return@launch previous)
        val context = previous.conversation.lastOrNull()?.reply?.getJSONArray("context") ?: org.json.JSONArray()
        val reply = withContext(Dispatchers.IO) { client.ask(message, language, context) }
        reply.getString("answer")
        reply.getJSONArray("bills").objects()
        reply.getJSONArray("context")
        previous.copy(conversation = previous.conversation.takeLast(11) + AssistantTurn(message, reply), failure = null)
    }

    fun refresh() = launch { previous ->
        val connection = session
        withContext(Dispatchers.IO) {
            val shops = connection?.let { ConnectedBills(it).shops() }
            previous.copy(dashboard = repository().dashboard(), failure = null, shops = shops,
                shop = shops?.items?.first { it.id == connection.shopId })
        }
    }

    fun loadMore() = launch { previous ->
        val dashboard = previous.dashboard ?: return@launch previous
        val connection = session ?: return@launch previous
        previous.copy(dashboard = withContext(Dispatchers.IO) { ConnectedBills(connection).nextPage(dashboard) })
    }

    fun desk(live: Boolean = false) = launch { old ->
        val client = ConnectedBills(requireNotNull(session))
        val data = withContext(Dispatchers.IO) {
            if (!live || old.desk == null) client.desk()
            else JSONObject(old.desk.toString()).apply {
                val rows = client.activity().getJSONArray("items")
                getJSONArray("sections").objects().first { it.getString("title") == "Activity" }.put("rows", rows)
            }
        }
        old.copy(desk = data)
    }

    fun dismissResult() { if (!screen.busy) screen = screen.copy(operation = null, failure = null) }

    fun operate(body: JSONObject, key: String) = launch { old ->
        val client = ConnectedBills(requireNotNull(session))
        val result = withContext(Dispatchers.IO) { client.action(body, key) }
        if (body.optString("action") == "demo") return@launch old.copy(operation = result)
        val changes = withContext(Dispatchers.IO) { runCatching {
            Triple(client.desk(), client.dashboard(), client.shops())
        }.getOrNull() }
        if (changes == null) old.copy(operation = result, failure = Failure("refresh_needed"))
        else old.copy(operation = result, desk = changes.first, dashboard = changes.second, shops = changes.third,
            shop = changes.third.items.single { it.id == old.shop?.id })
    }

    fun exportReport(uri: Uri, format: String, manualCaught: Int? = null) = launch { old ->
        withContext(Dispatchers.IO) {
            val text = if (format == "demo") {
                val report = requireNotNull(old.operation)
                val count = manualCaught?.takeIf { it in 0..report.optInt("threatsTotal", -1) }
                JSONObject(report.toString()).put("manualCaught", count ?: JSONObject.NULL).toString(2)
            } else ConnectedBills(requireNotNull(session)).export(format)
            requireNotNull(app.contentResolver.openOutputStream(uri)).use { it.write(text.toByteArray()) }
        }
        old
    }

    fun connect(url: String, token: String, team: JSONObject? = null) = launch { old ->
        val target = runCatching { billEndpoint(url) }.getOrElse { throw ServiceError(400, "invalid_endpoint", "") }
        if (team == null && token.isBlank()) throw ServiceError(400, "missing_session", "")
        val connected = try {
            val login = team?.let { withContext(Dispatchers.IO) {
                ConnectedBills(Session(target, "")).action(it, UUID.randomUUID().toString())
            } }
            if (login?.optBoolean("recovered") == true)
                return@launch old.copy(failure = Failure("recovered", "Password reset. Sign in with your authenticator."))
            val account = Session(target, login?.getString("token") ?: token.trim())
            openShop(account, prefs.getString("shop-" + account.account, null), allowDefault = true)
        } catch (error: ServiceError) {
            if (error.status == 401) throw ServiceError(401, "invalid_login", "")
            throw error
        }
        endpoint = url.trim()
        prefs.edit().putString("endpoint", endpoint).apply()
        connected
    }

    private suspend fun openShop(account: Session, requested: String?, allowDefault: Boolean = false): Screen {
        val (shops, shop, dashboard) = withContext(Dispatchers.IO) {
            val shops = ConnectedBills(account).shops()
            val shop = shops.items.find { it.id == requested }
                ?: if (allowDefault) shops.items.first() else throw ServiceError(403, "shop_forbidden", "")
            Triple(shops, shop, ConnectedBills(account.copy(shopId = shop.id)).dashboard())
        }
        val selected = account.copy(shopId = shop.id)
        session = selected
        prefs.edit().putString("shop-" + account.account, shop.id).apply()
        val draft = loadDraft(true)
        return Screen(dashboard = dashboard, draft = draft, connected = true,
            queuedDraft = draft != null && prefs.getString(selected.slot + "-inbox", null) == draft.key,
            shop = shop, shops = shops, workspace = selected.slot)
    }

    fun switchShop(id: String) = launch {
        openShop(requireNotNull(session), id)
    }

    fun createShop(name: String, limit: Long, suppliers: List<String>, key: String) = launch {
        val connection = requireNotNull(session)
        val id = withContext(Dispatchers.IO) { ConnectedBills(connection).createShop(name, limit, suppliers, key) }
        openShop(connection, id)
    }

    fun localMode() = launch {
        val dashboard = withContext(Dispatchers.IO) { localRepo().dashboard() }
        session = null
        Screen(dashboard = dashboard, draft = loadDraft(false))
    }

    fun import(uri: Uri, camera: Boolean = false) = launch { previous ->
        val draft = withContext(Dispatchers.IO) {
            val resolver = app.contentResolver
            val name = if (camera) "Camera bill.jpg" else resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Bill"
            val mime = if (camera) "image/jpeg" else resolver.getType(uri).orEmpty()
            resolver.openInputStream(uri)?.use { saveDraft(previous.connected, name, mime, it) }
                ?: throw ServiceError(400, "missing_file", "")
        }
        previous.copy(draft = draft, queuedDraft = false, detail = null, failure = null)
    }

    fun sample(path: String) = launch { previous ->
        if (previous.connected) return@launch previous
        val draft = withContext(Dispatchers.IO) {
            app.assets.open(path).use { saveDraft(false, path.substringAfterLast('/'), if (path.endsWith(".jpg")) "image/jpeg" else "application/pdf", it) }
        }
        previous.copy(draft = draft, queuedDraft = false, detail = null, failure = null)
    }

    fun show(id: String) = launch { previous ->
        val detail = withContext(Dispatchers.IO) { repository().detail(id) }
        val dashboard = if (previous.detail?.getJSONObject("invoice")?.optString("status") == "processing") {
            withContext(Dispatchers.IO) { runCatching { repository().dashboard() }.getOrNull() }
        } else null
        previous.copy(detail = detail, dashboard = dashboard ?: previous.dashboard, failure = null)
    }

    fun openEvidence(id: String, open: (File, String) -> Unit) = presentDocument(open) { file ->
        ConnectedBills(requireNotNull(session)).evidence(id, file)
    }

    fun openOriginal(id: String, open: (File, String) -> Unit) = presentDocument(open) { file ->
        repository().original(id, file)
    }

    fun openDraft(open: (File, String) -> Unit) = presentDocument(open) { file ->
        val draft = requireNotNull(screen.draft)
        draft.file.copyTo(file, overwrite = true)
        draft.mime
    }

    private fun presentDocument(open: (File, String) -> Unit, prepare: (File) -> String) = launch("original_error") { previous ->
        val folder = File(app.cacheDir, "originals").also { it.mkdirs() }
        val file = File.createTempFile("bill-", ".document", folder)
        try {
            val type = withContext(Dispatchers.IO) { prepare(file) }
            open(file, type)
        } catch (error: Exception) {
            file.delete()
            throw error
        }
        previous
    }

    fun saveCopy(file: File, uri: Uri) = viewModelScope.launch {
        try {
            withContext(Dispatchers.IO) {
                requireNotNull(app.contentResolver.openOutputStream(uri, "wt")).use { output ->
                    file.inputStream().use { it.copyTo(output) }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            screen = screen.copy(failure = Failure("original_error"))
        } finally {
            file.delete()
        }
    }

    fun closeDetail() {
        if (!screen.busy) screen = screen.copy(detail = null, failure = null)
    }

    fun queueDraft(enabled: Boolean) {
        val current = screen
        val draft = current.draft ?: return
        if (current.busy || !current.connected || current.shops?.role == "auditor") return
        prefs.edit().putString(current.workspace + "-inbox", if (enabled) draft.key else null).apply()
        screen = current.copy(queuedDraft = enabled, failure = null)
    }

    fun submit() = launch("upload_unknown") { previous ->
        val draft = previous.draft ?: return@launch previous
        if (previous.queuedDraft || previous.shops?.role == "supplier") {
            withContext(Dispatchers.IO) {
                ConnectedBills(requireNotNull(session)).uploadFile(draft, true)
                clearDraft(true)
            }
            return@launch previous.copy(draft = null, queuedDraft = false, failure = Failure("queued", "Queued for review in the inbox."))
        }
        val repo = repository()
        val detail = withContext(Dispatchers.IO) {
            val result = repo.upload(draft)
            val id = result.getJSONObject("invoice").getString("id")
            check(prefs.edit().putString("${slot(previous.connected)}-last", id).commit())
            clearDraft(previous.connected)
            result
        }
        val dashboard = withContext(Dispatchers.IO) { runCatching { repo.dashboard() }.getOrNull() }
        previous.copy(draft = null, detail = detail, dashboard = dashboard ?: previous.dashboard,
            failure = if (dashboard == null) Failure("refresh_needed") else null)
    }

    fun review(action: String, note: String) = launch { previous ->
        val invoice = previous.detail?.getJSONObject("invoice") ?: return@launch previous
        val id = invoice.getString("id")
        val body = JSONObject().put("action", action).put("expectedVersion", invoice.getInt("version")).put("note", note.trim())
        val signature = "$id:${body}"
        val prefix = "${slot(previous.connected)}-review"
        val key = prefs.getString("$prefix-key", null)?.takeIf { prefs.getString("$prefix-signature", "") == signature }
            ?: UUID.randomUUID().toString().also {
                check(prefs.edit().putString("$prefix-key", it).putString("$prefix-signature", signature).commit())
            }
        val repo = repository()
        var stale = false
        val detail = withContext(Dispatchers.IO) {
            try {
                repo.review(id, key, body)
            } catch (error: ServiceError) {
                if (error.code != "stale_review") throw error
                stale = true
                repo.detail(id)
            }
        }
        val dashboard = withContext(Dispatchers.IO) { runCatching { repo.dashboard() }.getOrNull() }
        previous.copy(detail = detail, dashboard = dashboard ?: previous.dashboard,
            failure = when {
                stale -> Failure("stale_review")
                dashboard == null -> Failure("refresh_needed")
                else -> null
            })
    }
}
