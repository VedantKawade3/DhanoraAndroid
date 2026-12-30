package com.vedant.dhanora

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import java.io.File
import java.net.URI

/** Start where the Android document picker hands a content URI back to the app.
 * The production importer, submit button, network client and detail sheet run unchanged. */
internal fun AndroidComposeTestRule<*, MainActivity>.verifyInvoiceVision(
    origin: String,
    token: String,
    modelName: String,
    files: List<File>,
    capture: (Int) -> Unit = {}
): JSONArray {
    require(URI(origin).let { it.scheme == "https" && it.host == "127.0.0.1" })
    val client = ConnectedBills(Session(billEndpoint(origin), token))
    val reports = JSONArray()
    val model = runOnIdle { ViewModelProvider(activity)[BillsModel::class.java] }
    fun ready(label: String) = waitUntil(120_000) {
        onAllNodes(hasText(label) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
    }
    // Drive the main looper while IO completes, including in paused Robolectric.
    fun waitForScreen(done: (Screen) -> Boolean) = waitUntil(200_000) {
        runOnIdle { !model.screen.busy && (done(model.screen) || model.screen.failure != null) }
    }
    ready("Ask Dhanora")
    runOnIdle { model.connect(origin, token) }
    waitForScreen { it.connected }
    assertTrue("Could not connect: ${model.screen.failure?.code}", model.screen.connected)
    ready("Budget & bills")
    for ((index, file) in files.withIndex()) {
        android.util.Log.i("DhanoraVisionTest", "Importing synthetic bill ${index + 1}")
        val quote = if (index == 0) "Buyer ref: PO-101" else "Buyer ref: PO-739"
        val local = File(activity.cacheDir, "originals/${file.name}")
        local.parentFile!!.mkdirs()
        if (file != local) file.copyTo(local, overwrite = true)
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.documents", local)
        // Start at the picker callback. Opening the saved draft avoids resizing
        // an empty picker dialog while the emulator decodes the preview.
        runOnIdle { model.import(uri) }
        waitForScreen { it.draft != null }
        assertNotNull("Could not import: ${model.screen.failure?.code}", model.screen.draft)
        onNodeWithContentDescription("Upload bill").assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        ready("Submit bill")
        val submit = onNodeWithText("Submit bill").performScrollTo().assertIsDisplayed()
        android.util.Log.i("DhanoraVisionTest", "Submitting synthetic bill ${index + 1}")
        submit.performSemanticsAction(SemanticsActions.OnClick)
        waitForScreen { it.detail != null }
        val result = runOnIdle { checkNotNull(model.screen.detail) { "Upload failed: ${model.screen.failure?.code}" } }
        val report = client.verifySavedBill(result, index, modelName, quote)
        val invoice = report.getJSONObject("invoice")
        waitUntil(120_000) { onAllNodesWithText(modelName).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText(modelName).performScrollTo().assertIsDisplayed()
        onNodeWithText(quote, substring = true).performScrollTo().assertIsDisplayed()
        onNodeWithText("matched printed evidence", substring = true).assertExists()
        if (files.size == 2) onNodeWithText("Response in ", substring = true).assertExists()
        if (index == 0) onNodeWithText("Approve payment").assertExists()
        else {
            onNodeWithText("approval is unavailable", substring = true).assertExists()
            onNodeWithText("Approve payment").assertDoesNotExist()
        }
        // Keep the supplier and total visible above the model evidence on tall screens.
        if (activity.resources.configuration.screenHeightDp >= 780) {
            onNode(hasText(invoice.getString("supplierName")) and hasAnyAncestor(isDialog())).performScrollTo()
        }
        waitForIdle()
        android.util.Log.i("DhanoraVisionTest", "Checked evidence and decision for synthetic bill ${index + 1}")
        capture(index)
        reports.put(report)
        runOnIdle { model.closeDetail() }
        waitForIdle()
        local.delete()
    }
    return reports
}

/** Apply the same independent HTTPS checks to UI and headless device uploads. */
internal fun ConnectedBills.verifySavedBill(
    result: JSONObject, index: Int, modelName: String, quote: String
): JSONObject {
    assertTrue(result.isNull("sandboxPaymentId"))
    val submitted = result.getJSONObject("invoice")
    val id = submitted.getString("id")
    val report = JSONObject()
    if (index == 1) {
        // Verify the payment rule even when the owner calls the API directly.
        assertEquals("po_mismatch", submitted.getString("reasonCode"))
        val rejection = assertThrows(ServiceError::class.java) {
            review(id, "vision-mismatch-review", JSONObject().put("action", "approve")
                .put("expectedVersion", submitted.getInt("version")))
        }
        assertEquals(422, rejection.status)
        assertEquals("po_mismatch", rejection.code)
        report.put("approvalAttempt", JSONObject().put("status", rejection.status).put("code", rejection.code))
    }
    val saved = detail(id)
    val info = saved.getJSONObject("investigation")
    val invoice = saved.getJSONObject("invoice")
    assertTrue(info.getBoolean("visionConsulted"))
    assertEquals("matched", info.getString("visionOutcome"))
    assertEquals("confirmed", info.getString("visionReason"))
    assertEquals(modelName, info.getString("model"))
    assertTrue(info.getJSONArray("evidence").objects().any {
        it.getString("field") == "purchase order reference" && it.getString("quote") == quote
    })
    assertEquals("held", invoice.getString("status"))
    assertEquals(if (index == 0) "owner_approval_required" else "po_mismatch", invoice.getString("reasonCode"))
    assertTrue(saved.isNull("sandboxPaymentId"))
    val budget = dashboard().budget
    assertEquals(0L, budget.getLong("spentPaise"))
    assertEquals(0L, budget.getLong("reservedPaise"))
    return report.put("invoice", invoice).put("investigation", info)
        .put("sandboxPaymentId", saved.get("sandboxPaymentId")).put("budget", budget)
}
