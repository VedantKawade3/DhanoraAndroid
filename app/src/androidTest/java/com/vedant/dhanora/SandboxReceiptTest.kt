package com.vedant.dhanora

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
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
        // A draft restored after an interrupted run has the same filename
        // as this button. Require a new selection before submitting it.
        val model = compose.runOnIdle { ViewModelProvider(compose.activity)[BillsModel::class.java] }
        val previous = compose.runOnIdle { model.screen.draft?.key }
        compose.onNode(hasText("01-grocery.jpg") and hasClickAction())
            .performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(200_000) {
            compose.runOnIdle {
                val draft = model.screen.draft
                !model.screen.busy && draft?.name == "01-grocery.jpg" && draft.key != previous
            }
        }
        compose.waitUntil(120_000) {
            compose.onAllNodes(hasText("Submit bill") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Submit bill").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(120_000) {
            compose.onAllNodesWithText("Sandbox receipt", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle {
            val screen = model.screen
            val invoice = requireNotNull(screen.detail).getJSONObject("invoice")
            assertEquals("paid", invoice.getString("status"))
            assertEquals(1_850_000L, invoice.getLong("amountPaise"))
        }
    }
}
