package com.vedant.dhanora

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w393dp-h852dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OwnerWorkspaceTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun runsIsolatedWeekAndThreatsFromTheConnectedScreen() {
        val url = System.getenv("DHANORA_TEST_HTTPS_ORIGIN").orEmpty()
        org.junit.Assume.assumeTrue(url.isNotEmpty())
        require(java.net.URI(url).host in setOf("localhost", "127.0.0.1"))
        fun waitEnabled(text: String) = compose.waitUntil(25000) {
            compose.onAllNodes(hasText(text) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        waitEnabled("Ask Dhanora")
        compose.runOnIdle {
            val model = androidx.lifecycle.ViewModelProvider(compose.activity)[BillsModel::class.java]
            model.connect(url, requireNotNull(System.getenv("DHANORA_TEST_TOKEN")))
        }
        waitEnabled("Simulation")
        compose.onNodeWithText("Simulation").performSemanticsAction(SemanticsActions.OnClick)
        waitEnabled("Run simulation")
        compose.onNodeWithText("Run simulation").performClick()
        waitEnabled("Expected decisions 12 / 12")
        compose.onNodeWithText("Close").performClick()
    }

    @Test
    fun assistantOpensAndReadsTheConnectedBudget() {
        val url = System.getenv("DHANORA_TEST_HTTPS_ORIGIN").orEmpty()
        org.junit.Assume.assumeTrue(url.isNotEmpty())
        require(java.net.URI(url).host in setOf("localhost", "127.0.0.1"))
        compose.waitUntil(15000) { compose.onAllNodesWithText("Ask Dhanora").fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle {
            val model = androidx.lifecycle.ViewModelProvider(compose.activity)[BillsModel::class.java]
            model.connect(url, requireNotNull(System.getenv("DHANORA_TEST_TOKEN")))
        }
        compose.waitUntil(15000) { compose.onAllNodesWithText("Budget & bills").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Ask Dhanora").performClick()
        compose.onNodeWithText("What’s left?").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("Available ₹", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Close").performClick()
    }

    @Test
    fun createAndSwitchShopsFromTheConnectedScreen() {
        val url = System.getenv("DHANORA_TEST_HTTPS_ORIGIN").orEmpty()
        org.junit.Assume.assumeTrue(url.isNotEmpty())
        require(java.net.URI(url).host in setOf("localhost", "127.0.0.1"))
        val model = compose.runOnIdle {
            androidx.lifecycle.ViewModelProvider(compose.activity)[BillsModel::class.java]
        }
        fun waitForShop(name: String) = compose.waitUntil(15000) {
            compose.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() && model.screen.shop?.name == name && !model.screen.busy
        }
        compose.waitUntil(15000) { compose.onAllNodesWithText("Ask Dhanora").fetchSemanticsNodes().isNotEmpty() }
        compose.runOnIdle { model.connect(url, requireNotNull(System.getenv("DHANORA_TEST_TOKEN"))) }
        waitForShop("Patil Kirana")
        compose.onNodeWithText("Switch shop").performClick()
        compose.waitUntil(15000) {
            compose.onAllNodes(hasText("Add shop") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Add shop").performClick()
        compose.onNodeWithText("Shop name").performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString("Pune Branch")) }
        compose.onNodeWithText("Create shop").performClick()
        waitForShop("Pune Branch")
        org.junit.Assert.assertTrue(model.screen.dashboard!!.bills.isEmpty())
        compose.onNodeWithText("Switch shop").performClick()
        compose.waitUntil(15000) { compose.onAllNodesWithText("Patil Kirana").fetchSemanticsNodes().isNotEmpty() && !model.screen.busy }
        compose.onNodeWithText("Patil Kirana").performClick()
        waitForShop("Patil Kirana")
        org.junit.Assert.assertTrue(model.screen.conversation.isEmpty())
    }

    @Test
    fun ownerCanLaunchChooseASampleAndReadItsPaymentReceipt() {
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("Supplier bills").fetchSemanticsNodes().isNotEmpty()
        }
        val filterLabels = listOf("All bills", "Needs review", "Blocked", "Paid")
        val filterBounds = filterLabels.map { label ->
            compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        }
        filterBounds.zipWithNext().forEach { (first, second) ->
            org.junit.Assert.assertTrue("Filters must fit on one row", first.right <= second.left && first.bottom > second.top)
        }
        compose.onNodeWithText("Budget", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Paid this week").assertExists()
        compose.onNodeWithText("Bills", useUnmergedTree = true).performClick()
        compose.onNodeWithContentDescription("Sort bills").performClick()
        compose.onNodeWithText("Highest amount first").performClick()
        compose.onNodeWithContentDescription("Upload bill").performClick()
        compose.onNodeWithText("Demo samples").performClick()
        compose.onNodeWithText("01-grocery.jpg").performClick()
        compose.waitUntil(15000) {
            compose.onAllNodes(hasText("Submit bill") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Submit bill").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("Sandbox receipt", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
