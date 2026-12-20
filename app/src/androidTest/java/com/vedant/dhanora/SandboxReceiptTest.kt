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
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Run on a disposable English emulator. Only bundled synthetic bills are used. */
class SandboxReceiptTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun opensLocalBillAndChecksReceipt() {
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
