package com.vedant.dhanora

import android.app.Application
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.net.URI
import android.util.Base64
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.espresso.IdlingPolicies
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/** Opt-in on a disposable emulator. No new trust roots are installed on the device. */
class LiveInvoiceVisionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun confirmImageEvidenceOnDevice() = withTestShop { input, files ->
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val cache = instrumentation.targetContext.cacheDir
        val master = IdlingPolicies.getMasterIdlingPolicy()
        val resources = IdlingPolicies.getDynamicIdlingResourceErrorPolicy()
        try {
            IdlingPolicies.setMasterPolicyTimeout(180, TimeUnit.SECONDS)
            IdlingPolicies.setIdlingResourceTimeout(150, TimeUnit.SECONDS)
            compose.verifyInvoiceVision(
                input.getString("origin"), input.getString("token"), input.getString("model"), files
            ) { index ->
                val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                File(cache, "vision-$index.png").outputStream().use {
                    check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                screenshot.recycle()
            }
        } finally {
            IdlingPolicies.setMasterPolicyTimeout(master.idleTimeout, master.idleTimeoutUnit)
            IdlingPolicies.setIdlingResourceTimeout(resources.idleTimeout, resources.idleTimeoutUnit)
        }
    }
}

/** Explicit diagnostic for an installed APK when the emulator cannot render windows.
 * Uses the real ViewModel, content provider and Android networking. No UI claims. */
class InstalledInvoiceVisionTest {
    @Test fun verifyInstalledClient() = withTestShop { input, files ->
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext.applicationContext as Application
        val origin = input.getString("origin")
        val token = input.getString("token")
        val modelName = input.getString("model")
        val client = ConnectedBills(Session(billEndpoint(origin), token))
        lateinit var model: BillsModel
        fun step(action: () -> Unit): Screen {
            instrumentation.runOnMainSync { action() }
            val deadline = SystemClock.elapsedRealtime() + 200_000
            while (true) {
                lateinit var current: Screen
                instrumentation.runOnMainSync { current = model.screen }
                check(current.failure == null) { "Client error: ${current.failure?.code}" }
                if (!current.busy) return current
                check(SystemClock.elapsedRealtime() < deadline) { "Android operation timed out" }
                SystemClock.sleep(100)
            }
        }
        step { model = BillsModel(app) }
        check(step { model.connect(origin, token) }.connected)
        val reports = JSONArray()
        for ((index, file) in files.withIndex()) {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.documents", file)
            check(step { model.import(uri) }.draft != null)
            android.util.Log.i("DhanoraVisionTest", "Installed client submitting bill ${index + 1}")
            val result = checkNotNull(step { model.submit() }.detail)
            val quote = if (index == 0) "Buyer ref: PO-101" else "Buyer ref: PO-739"
            val findings = investigationTrail(result, Wording(app, false))
            check(findings.any { it.title == modelName && it.detail.contains("Response in ") })
            check(findings.any { it.detail.contains(quote) })
            if (index == 1) {
                check(findings.any { it.detail.contains("approval is unavailable") })
                check(investigationTrail(result, Wording(app, true)).any { it.detail.contains("मंजुरी देता येत नाही") })
            }
            reports.put(client.verifySavedBill(result, index, modelName, quote))
            step { model.closeDetail() }
        }
        reports
    }
}

private fun withTestShop(run: (JSONObject, List<File>) -> JSONArray) {
    assumeTrue(InstrumentationRegistry.getArguments().getString("dhanoraVision") == "1")
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val cache = instrumentation.targetContext.cacheDir
    val request = File(cache, "vision-input.json")
    val input = JSONObject(request.readText())
    check(request.delete())
    val cert = CertificateFactory.getInstance("X.509")
        .generateCertificate(input.getString("certificate").byteInputStream())
    val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
        load(null)
        setCertificateEntry("dhanora-loopback", cert)
    }
    val tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
    val tls = SSLContext.getInstance("TLS").apply { init(null, tm.trustManagers, null) }
    val original = HttpsURLConnection.getDefaultSSLSocketFactory()
    require(URI(input.getString("origin")).let { it.scheme == "https" && it.host == "127.0.0.1" })
    val originals = File(cache, "originals").also { it.mkdirs() }
    val files = listOf("bill.pdf", "scan.png").map { name ->
        File(originals, name).apply { writeBytes(Base64.decode(input.getString(name), Base64.DEFAULT)) }
    }
    try {
        // Keep the platform hostname verifier. Trust only this test's temporary certificate.
        HttpsURLConnection.setDefaultSSLSocketFactory(tls.socketFactory)
        File(cache, "vision-output.json").writeText(run(input, files).toString(2))
    } finally {
        HttpsURLConnection.setDefaultSSLSocketFactory(original)
        files.forEach { it.delete() }
    }
}
