package com.vedant.dhanora

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
    fun ownerCanLaunchChooseASampleAndReadItsPaymentReceipt() {
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("Needs your decision").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription("Upload bill").performClick()
        compose.onNodeWithText("Demo samples").performClick()
        compose.onNodeWithText("01-grocery.jpg").performClick()
        compose.onNodeWithText("Submit bill").performClick()
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("Sandbox receipt", ignoreCase = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
