package com.vedant.dhanora

import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.URI

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VisionBoundaryTest {
    @Test fun confirmedOrderReferenceRequiresApprovalOverHttps() {
        val model = System.getenv("DHANORA_TEST_VISION_MODEL").orEmpty()
        org.junit.Assume.assumeTrue(model.isNotBlank())
        val origin = requireNotNull(System.getenv("DHANORA_TEST_HTTPS_ORIGIN"))
        require(URI(origin).host in setOf("127.0.0.1","localhost"))
        val client = ConnectedBills(Session(billEndpoint(origin), requireNotNull(System.getenv("DHANORA_TEST_TOKEN"))))
        val source = File(requireNotNull(System.getenv("DHANORA_TEST_ORDER_PDF")))
        val result = client.upload(Draft(source.name, "application/pdf", "android-live-vision", source))
        val id = result.getJSONObject("invoice").getString("id")
        val saved = client.detail(id)
        val info = saved.getJSONObject("investigation")
        assertTrue(info.getBoolean("visionConsulted"))
        assertEquals("matched", info.getString("visionOutcome"))
        assertEquals(model, info.getString("model"))
        assertTrue(info.getJSONArray("evidence").objects().any { it.getString("quote") == "Buyer ref: PO-101" })
        assertEquals("held", saved.getJSONObject("invoice").getString("status"))
        assertEquals("owner_approval_required",saved.getJSONObject("invoice").getString("reasonCode"))
        assertTrue(saved.isNull("sandboxPaymentId"))
        val budget = client.dashboard().budget
        assertEquals(0L,budget.getLong("spentPaise"))
        assertEquals(0L,budget.getLong("reservedPaise"))
    }
}
