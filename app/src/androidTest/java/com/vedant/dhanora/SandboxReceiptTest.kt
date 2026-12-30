package com.vedant.dhanora

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.test.espresso.IdlingPolicies
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.TimeUnit

/** Run on a disposable English emulator. Only bundled synthetic bills are used. */
class SandboxReceiptTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensLocalBillAndChecksReceipt() {
        // Software rendering can take longer than Espresso's default timeout
        // while the photo preview and upload dialog are being composed.
        val master = IdlingPolicies.getMasterIdlingPolicy()
        val resources = IdlingPolicies.getDynamicIdlingResourceErrorPolicy()
        try {
            IdlingPolicies.setMasterPolicyTimeout(180, TimeUnit.SECONDS)
            IdlingPolicies.setIdlingResourceTimeout(150, TimeUnit.SECONDS)
            submitSampleAndCheckReceipt()
        } finally {
            IdlingPolicies.setMasterPolicyTimeout(master.idleTimeout, master.idleTimeoutUnit)
            IdlingPolicies.setIdlingResourceTimeout(resources.idleTimeout, resources.idleTimeoutUnit)
        }
    }

    private fun submitSampleAndCheckReceipt() {
        compose.waitUntil(120_000) {
            compose.onAllNodesWithText("Supplier bills").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Upload bill").performClick()
        compose.onNodeWithText("Demo samples").performClick()
        compose.onNodeWithText("01-grocery.jpg").performClick()
        compose.waitUntil(120_000) {
            compose.onAllNodes(hasText("Submit bill") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Submit bill").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(120_000) {
            compose.onAllNodesWithText("Sandbox receipt", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle {
            val screen = ViewModelProvider(compose.activity)[BillsModel::class.java].screen
            val invoice = requireNotNull(screen.detail).getJSONObject("invoice")
            assertEquals("paid", invoice.getString("status"))
            assertEquals(1_850_000L, invoice.getLong("amountPaise"))
        }
    }
}
